package org.onedroid.radiowave.app.player

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import org.onedroid.radiowave.app.utils.Result
import org.onedroid.radiowave.domain.Radio
import org.onedroid.radiowave.domain.RadioRepository
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant


/**
 * Headers for stream requests. The Maspero Origin is only sent when the
 * station's referer actually belongs to Maspero; other stations that carry
 * a referer get just that referer, not a spoofed Maspero origin.
 */
internal fun playbackRequestHeaders(sourceReferer: String?): Map<String, String> {
    if (sourceReferer == null) return mapOf("Accept" to "*/*")
    val host = sourceReferer
        .substringAfter("://", "")
        .substringBefore("/")
        .substringBefore(":")
        .lowercase()
    return if (host == "maspero.eg" || host.endsWith(".maspero.eg")) {
        mapOf(
            "Referer" to sourceReferer,
            "Origin" to "https://www.maspero.eg",
            "Accept" to "*/*"
        )
    } else {
        mapOf(
            "Referer" to sourceReferer,
            "Accept" to "*/*"
        )
    }
}

internal object RadioPlaybackConfig {
    @Volatile
    var referer: String? = null
}

/**
 * Nogoum FM publishes short-lived signed HLS URLs from a public endpoint.
 * Media3 opens the master playlist, child playlists and media segments through
 * this resolver, so the same fresh signature is applied to every HLS resource.
 */
@UnstableApi
private object NogoumStreamResolver {
    private const val API_URL = "https://www.nogoumfm.net/wp-json/nogoum/v1/stream"
    private const val STREAM_HOST = "live-audio.nogoumfm.net"
    private const val STREAM_PATH_PREFIX = "/nogoumfm/audio/"
    private const val REFRESH_BEFORE_EXPIRY_MS = 180_000L

    @Volatile private var signedAudioUri: Uri? = null
    @Volatile private var expiresAtMs: Long = 0L
    private var lastRefreshAttemptMs: Long = 0L
    private const val REFRESH_RETRY_INTERVAL_MS = 30_000L

    @Synchronized
    fun resolve(dataSpec: DataSpec): DataSpec {
        val requestUri = dataSpec.uri
        if (!isNogoumResource(requestUri)) return dataSpec

        val signedUri = getFreshSignedAudioUri()
        val resolvedUri = if (requestUri.path == "/nogoumfm/audio/live.m3u8") {
            signedUri
        } else {
            applySignature(requestUri, signedUri)
        }

        return if (resolvedUri == requestUri) dataSpec
        else dataSpec.buildUpon().setUri(resolvedUri).build()
    }

    private fun isNogoumResource(uri: Uri): Boolean =
        uri.scheme == "https" &&
            uri.host.equals(STREAM_HOST, ignoreCase = true) &&
            uri.path.orEmpty().startsWith(STREAM_PATH_PREFIX)

    private fun getFreshSignedAudioUri(): Uri {
        val now = System.currentTimeMillis()
        val cached = signedAudioUri
        if (cached != null && expiresAtMs > now) {
            if (expiresAtMs - now > REFRESH_BEFORE_EXPIRY_MS ||
                now - lastRefreshAttemptMs < REFRESH_RETRY_INTERVAL_MS
            ) {
                return cached
            }
        }

        lastRefreshAttemptMs = now
        val connection = (URL(API_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache, no-store")
            setRequestProperty("Referer", "https://www.nogoumfm.net/live-radio-stream/")
            setRequestProperty("Origin", "https://www.nogoumfm.net")
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36"
            )
        }

        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val errorBody = connection.errorStream?.bufferedReader()?.use { it.readText() }
                    ?.take(500)
                throw IOException(
                    "Nogoum stream API returned HTTP $status" +
                        (errorBody?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
                )
            }

            val response = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(response)
            val audioUrl = json.getString("audio")
            val expiryValue = json.get("expiresAt")
            val expiry = when (expiryValue) {
                is Number -> expiryValue.toLong() * 1000L
                is String -> expiryValue.toLongOrNull()?.times(1000L)
                    ?: try {
                        Instant.parse(expiryValue).toEpochMilli()
                    } catch (error: Exception) {
                        throw IOException("Nogoum stream API returned an invalid expiry date", error)
                    }
                else -> throw IOException("Nogoum stream API did not provide an expiry date")
            }
            val freshUri = Uri.parse(audioUrl)

            if (!isNogoumResource(freshUri) || expiry <= System.currentTimeMillis()) {
                throw IOException("Nogoum stream API returned an invalid or expired audio URL")
            }

            signedAudioUri = freshUri
            expiresAtMs = expiry
            return freshUri
        } catch (error: Exception) {
            val stillValid = signedAudioUri
            if (stillValid != null && expiresAtMs > System.currentTimeMillis()) {
                return stillValid
            }
            if (error is IOException) throw error
            throw IOException("Unable to refresh Nogoum FM stream URL", error)
        } finally {
            connection.disconnect()
        }
    }

    private fun applySignature(resourceUri: Uri, signedUri: Uri): Uri {
        val signedKeys = signedUri.queryParameterNames
        val builder = resourceUri.buildUpon().clearQuery()

        resourceUri.queryParameterNames
            .filterNot { it in signedKeys }
            .forEach { key ->
                resourceUri.getQueryParameters(key).forEach { value ->
                    builder.appendQueryParameter(key, value)
                }
            }

        signedKeys.forEach { key ->
            signedUri.getQueryParameters(key).forEach { value ->
                builder.appendQueryParameter(key, value)
            }
        }

        return builder.build()
    }
}

class RadioPlaybackService : MediaLibraryService() {

    private lateinit var player: ExoPlayer
    private lateinit var mediaLibrarySession: MediaLibrarySession
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var retryCount = 0
    private var retryRunnable: Runnable? = null
    @Volatile private var libraryStations: List<Radio> = emptyList()
    @Volatile private var savedStationIds: Set<String> = emptySet()

    private val categories = listOf("اغاني", "منوعات", "رياضة", "دراما", "قرآن", "اخبار")
    private val rootId = "me-radio-root"
    private val favoritesId = "me-radio-favorites"
    private val allStationsId = "category:all"

    private val libraryCallback = object : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ) = Futures.immediateFuture(
            LibraryResult.ofItem(browsableItem(rootId, "ME Radio"), params)
        )

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ) = Futures.immediateFuture(
            LibraryResult.ofItemList(
                ImmutableList.copyOf(childrenFor(parentId).drop(page * pageSize).take(pageSize)),
                params
            )
        )

        @UnstableApi
        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ) = Futures.immediateFuture(
            findLibraryItem(mediaId)?.let { LibraryResult.ofItem(it, null) }
                ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            RadioPlaybackConfig.referer = mediaItem?.mediaMetadata?.extras
                ?.getString("me_radio_referer")
                ?.takeIf { it.startsWith("https://") }
            retryCount = 0
            retryRunnable?.let(mainHandler::removeCallbacks)
            retryRunnable = null
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                retryCount = 0
                retryRunnable?.let(mainHandler::removeCallbacks)
                retryRunnable = null
            }
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            scheduleReconnect()
        }
    }

    @UnstableApi
    override fun onCreate() {
        super.onCreate()

        val upstreamDataSourceFactory = DataSource.Factory {
            val sourceReferer = RadioPlaybackConfig.referer?.takeIf { it.startsWith("https://") }
            val headers = playbackRequestHeaders(sourceReferer)

            DefaultHttpDataSource.Factory()
                .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                // All catalog/Maspero/Nogoum streams are HTTPS. Refuse
                // cross-protocol redirects so an HTTPS stream can never be
                // downgraded to cleartext HTTP by a redirect.
                .setAllowCrossProtocolRedirects(false)
                .setDefaultRequestProperties(headers)
                .createDataSource()
        }

        // Resolve Nogoum FM's short-lived CloudFront signature only for its
        // own HLS host. Every other station keeps the original data source path.
        val dataSourceFactory = ResolvingDataSource.Factory(upstreamDataSourceFactory) { dataSpec ->
            NogoumStreamResolver.resolve(dataSpec)
        }

        // ME Radio is an audio-only app. Some radio HLS manifests expose a
        // tiny AVC video rendition; never initialize a video decoder for radio.
        val trackSelector = DefaultTrackSelector(this).apply {
            parameters = buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .build()
        }

        player = ExoPlayer.Builder(this)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true
                )
                setHandleAudioBecomingNoisy(true)
                repeatMode = Player.REPEAT_MODE_ALL
                addListener(playerListener)
            }

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, libraryCallback).build()
        loadLibrary()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession =
        mediaLibrarySession

    private fun loadLibrary() {
        serviceScope.launch(Dispatchers.IO) {
            try {
                val repository = GlobalContext.get().get<RadioRepository>()
                val result = repository.getMEStations()
                val stations = (result as? Result.Success)?.data.orEmpty()
                val saved = repository.getSavedRadios().first()
                val savedById = saved.associateBy { it.id }

                libraryStations = stations.map { station ->
                    val savedUrl = savedById[station.id]?.playableUrl?.takeIf { it.isNotBlank() }
                    val streamUrl = station.playableUrl.takeIf { it.isNotBlank() } ?: savedUrl
                    if (streamUrl == null) station
                    else station.copy(url = streamUrl, urlResolved = streamUrl)
                }.filter { it.playableUrl.isNotBlank() }
                savedStationIds = saved.mapTo(mutableSetOf()) { it.id }

                launch(Dispatchers.Main) {
                    if (::mediaLibrarySession.isInitialized) {
                        mediaLibrarySession.notifyChildrenChanged(rootId, categories.size + 2, null)
                        mediaLibrarySession.notifyChildrenChanged(allStationsId, libraryStations.size, null)
                        categories.forEach { category ->
                            val count = libraryStations.count { it.category == category }
                            mediaLibrarySession.notifyChildrenChanged(categoryId(category), count, null)
                        }
                        mediaLibrarySession.notifyChildrenChanged(favoritesId, savedStationIds.size, null)
                    }
                }
            } catch (_: Exception) {
                // Keep the session available so the car can retry browsing.
            }
        }
    }

    private fun childrenFor(parentId: String): List<MediaItem> = when {
        parentId == rootId -> listOf(browsableItem(allStationsId, "كل المحطات")) +
            categories.map { browsableItem(categoryId(it), it) } + browsableItem(favoritesId, "المفضلة")
        parentId == allStationsId -> libraryStations.map(::playableItem)
        parentId == favoritesId -> libraryStations
            .filter { it.id in savedStationIds }
            .map(::playableItem)
        parentId.startsWith("category:") -> {
            val category = categories.firstOrNull { categoryId(it) == parentId }
            libraryStations.filter { it.category == category }.map(::playableItem)
        }
        else -> emptyList()
    }

    private fun findLibraryItem(mediaId: String): MediaItem? {
        if (mediaId == rootId) return browsableItem(rootId, "ME Radio")
        if (mediaId == favoritesId) return browsableItem(favoritesId, "المفضلة")
        if (mediaId == allStationsId) return browsableItem(allStationsId, "كل المحطات")
        categories.firstOrNull { categoryId(it) == mediaId }?.let {
            return browsableItem(mediaId, it)
        }
        return libraryStations.firstOrNull { it.id == mediaId }?.let(::playableItem)
    }

    private fun categoryId(category: String) = "category:$category"

    private fun browsableItem(id: String, title: String) = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build()
        )
        .build()

    private fun playableItem(radio: Radio) = MediaItem.Builder()
        .setMediaId(radio.id)
        .setUri(radio.playableUrl)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(radio.name)
                .setArtist("ME Radio")
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setExtras(android.os.Bundle().apply {
                    putString("me_radio_referer", radio.streamReferer)
                })
                .build()
        )
        .build()

    private fun scheduleReconnect() {
        if (!::player.isInitialized || !player.playWhenReady || player.mediaItemCount == 0) return
        if (retryCount >= RETRY_DELAYS_MS.size) return

        retryRunnable?.let(mainHandler::removeCallbacks)
        val waitMs = RETRY_DELAYS_MS[retryCount]
        retryCount++

        retryRunnable = Runnable {
            if (player.playWhenReady && player.mediaItemCount > 0) {
                player.prepare()
                player.play()
            }
        }.also { mainHandler.postDelayed(it, waitMs) }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        retryRunnable?.let(mainHandler::removeCallbacks)
        if (::mediaLibrarySession.isInitialized) mediaLibrarySession.release()
        if (::player.isInitialized) {
            player.removeListener(playerListener)
            player.release()
        }
        super.onDestroy()
    }

    private companion object {
        val RETRY_DELAYS_MS = longArrayOf(2_000L, 4_000L, 8_000L, 15_000L, 30_000L)
    }
}
