package org.onedroid.radiowave.app.player

import android.content.ComponentName
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.Context
import android.app.Activity
import android.content.ContextWrapper
import android.app.UiModeManager
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import android.view.View
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil3.compose.rememberAsyncImagePainter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor
import org.jetbrains.compose.resources.stringResource
import org.onedroid.radiowave.app.theme.small
import org.onedroid.radiowave.app.theme.thin
import org.onedroid.radiowave.domain.Radio
import org.onedroid.radiowave.presentation.home.components.BookingwepRadioConsole
import org.onedroid.radiowave.presentation.home.components.AnimatedRadioCoverImage
import org.onedroid.radiowave.presentation.home.components.PlayerFullWidthView
import org.onedroid.radiowave.presentation.home.components.RadioActionButtons
import org.onedroid.radiowave.presentation.home.components.RadioDetails
import radiowave.composeapp.generated.resources.Res
import radiowave.composeapp.generated.resources.broken_image_radio
import radiowave.composeapp.generated.resources.detecting
import radiowave.composeapp.generated.resources.now_playing
import radiowave.composeapp.generated.resources.station_error
import radiowave.composeapp.generated.resources.station_loading
import radiowave.composeapp.generated.resources.station_retry
import radiowave.composeapp.generated.resources.unable_to_detect

actual class PlayerController(private val context: Context) : PlayerRepository {

    private data class PendingPlayback(
        val url: String,
        val referer: String?,
        val stationName: String?
    )

    // The actual ExoPlayer lives in RadioPlaybackService. This controller is
    // only the UI connection and can be released without stopping the audio.
    private var player: MediaController? = null
    private var playerFuture: ListenableFuture<MediaController>? = null
    private var pendingPlayback: PendingPlayback? = null
    private var stationQueue: List<Radio> = emptyList()
    private var currentStationId: String? = null
    private val mainExecutor = Executor { command ->
        Handler(Looper.getMainLooper()).post(command)
    }
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    private val coroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val _metadataState = MutableStateFlow<MetadataState>(MetadataState.Detecting)
    private val _isPlaying = MutableStateFlow(false)
    private val _playbackState = MutableStateFlow(Player.STATE_IDLE)
    private val _playbackError = MutableStateFlow<PlaybackException?>(null)
    private val metadataState = _metadataState.asStateFlow()
    private val isPlaying = _isPlaying.asStateFlow()
    val isPlayingFlow = _isPlaying.asStateFlow()
    private var metadataTimeoutJob: Job? = null

    private val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager =
            context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vibratorManager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    @Composable
    override fun PLayerUI(
        radio: Radio,
        stations: List<Radio>,
        savedStations: List<Radio>,
        categories: List<String>,
        selectedCategory: String,
        isSaved: Boolean,
        isTuning: Boolean,
        playerMessage: String?,
        isAutoSearch: Boolean,
        sleepTimerText: String?,
        onCategoryClick: (String) -> Unit,
        onFavoritesClick: () -> Unit,
        onStationClick: (Radio) -> Unit,
        onStationFavoriteClick: (Radio) -> Unit,
        onPreviousClick: () -> Unit,
        onNextClick: () -> Unit,
        onAutoSearchClick: () -> Unit,
        onSaveClick: () -> Unit,
        onWebpageClick: () -> Unit,
        onShareClick: () -> Unit,
        onRetryClick: () -> Unit,
        onCloseClick: () -> Unit,
        onNewsClick: () -> Unit,
        onMatchesClick: () -> Unit,
        onSettingsClick: () -> Unit
    ) {
        val isPlayingState by isPlaying.collectAsState()
        val useStationGrid = remember { isTvOrCarDevice() }
        var isScreenBlanked by remember { mutableStateOf(false) }
        val screenOffFocusRequester = remember { FocusRequester() }
        LaunchedEffect(isScreenBlanked) {
            if (isScreenBlanked) screenOffFocusRequester.requestFocus()
        }
        val hostView = LocalView.current
        val hostWindow = remember(hostView) { hostView.context.findActivity()?.window }
        val originalScreenBrightness = remember(hostWindow) {
            hostWindow?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        val originalSystemUiVisibility = remember(hostWindow) {
            hostWindow?.decorView?.systemUiVisibility ?: 0
        }
        val originalStatusBarColor = remember(hostWindow) { hostWindow?.statusBarColor ?: android.graphics.Color.BLACK }
        val originalNavigationBarColor = remember(hostWindow) { hostWindow?.navigationBarColor ?: android.graphics.Color.BLACK }

        DisposableEffect(hostWindow, isScreenBlanked) {
            hostWindow?.let { window ->
                if (isScreenBlanked) {
                    window.statusBarColor = android.graphics.Color.BLACK
                    window.navigationBarColor = android.graphics.Color.BLACK
                    window.decorView.systemUiVisibility =
                        View.SYSTEM_UI_FLAG_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    window.attributes = window.attributes.apply {
                        screenBrightness = 0f
                    }
                } else {
                    window.decorView.systemUiVisibility = originalSystemUiVisibility
                    window.statusBarColor = originalStatusBarColor
                    window.navigationBarColor = originalNavigationBarColor
                    window.attributes = window.attributes.apply {
                        screenBrightness = originalScreenBrightness
                    }
                }
            }
            onDispose {
                hostWindow?.let { window ->
                    window.decorView.systemUiVisibility = originalSystemUiVisibility
                    window.statusBarColor = originalStatusBarColor
                    window.navigationBarColor = originalNavigationBarColor
                    window.attributes = window.attributes.apply {
                        screenBrightness = originalScreenBrightness
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
        BookingwepRadioConsole(
            radio = radio,
            stations = stations,
            savedStations = savedStations,
            isSaved = isSaved,
            isPlaying = isPlayingState,
            isTuning = isTuning,
            playerMessage = playerMessage,
            isAutoSearch = isAutoSearch,
            sleepTimerText = sleepTimerText,
            categories = categories,
            selectedCategory = selectedCategory,
            onCategoryClick = onCategoryClick,
            onFavoritesClick = onFavoritesClick,
            onCloseClick = onCloseClick,
            onNewsClick = onNewsClick,
            onMatchesClick = onMatchesClick,
            onSettingsClick = onSettingsClick,
            onPlayPauseClick = { pauseResume() },
            onPreviousClick = onPreviousClick,
            onNextClick = onNextClick,
            onAutoSearchClick = onAutoSearchClick,
            onSaveClick = onSaveClick,
            onStationFavoriteClick = onStationFavoriteClick,
            onStationClick = onStationClick,
            onShareClick = onShareClick,
            onWebpageClick = onWebpageClick,
            statusContent = { PlayerStatusBanner(onRetryClick) },
            useStationGrid = useStationGrid,
            showScreenOffButton = useStationGrid,
            onScreenOffClick = { isScreenBlanked = true }
        )
        if (isScreenBlanked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { isScreenBlanked = false }
                    .focusRequester(screenOffFocusRequester)
                    .onPreviewKeyEvent { event ->
                        // Volume keys must continue changing audio without waking the display.
                        if (event.key == Key.VolumeUp || event.key == Key.VolumeDown) {
                            false
                        } else {
                            if (event.type == KeyEventType.KeyDown) {
                                isScreenBlanked = false
                            }
                            true
                        }
                    }
                    .focusable()
            )
        }
        }
    }

    private fun isTvOrCarDevice(): Boolean {
        val packageManager = context.packageManager
        val isTv = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        val isAutomotive = packageManager.hasSystemFeature("android.hardware.type.automotive")
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isCarMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_CAR
        // Many aftermarket Android head units identify as ordinary Android
        // devices. Their wide, short landscape display is a useful fallback.
        val config = context.resources.configuration
        val isHeadUnitLayout =
            config.orientation == Configuration.ORIENTATION_LANDSCAPE &&
            config.screenWidthDp >= 700 &&
            config.screenHeightDp <= 650
        return isTv || isAutomotive || isCarMode || isHeadUnitLayout
    }

    override fun updateStationQueue(stations: List<Radio>, currentStationId: String?) {
        val playable = stations.filter {
            it.playableUrl.isNotBlank() || !it.masperoName.isNullOrBlank()
        }
        stationQueue = playable

        // Updating a category/favorites filter must never start a station.
        // Only rebuild the notification queue when a stream is already loaded.
        val connected = player ?: return
        val playingItem = connected.currentMediaItem ?: return
        val items = playable.map { station ->
            MediaItem.Builder()
                .setMediaId(station.id)
                .setUri(station.playableUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(station.name)
                        .setArtist("ME Radio")
                        .setExtras(android.os.Bundle().apply {
                            putString("me_radio_referer", station.streamReferer)
                        })
                        .build()
                )
                .build()
        }.toMutableList()

        // Keep the current MediaItem alive. Replacing the complete playlist
        // with setMediaItems() causes live streams to reconnect on every
        // category change, even when the selected station did not change.
        val currentId = playingItem.mediaId
        val targetCurrentIndex = items.indexOfFirst { it.mediaId == currentId }
        val currentQueueIndex = connected.currentMediaItemIndex

        if (targetCurrentIndex < 0) {
            // Keep the playing station as an anchor, then queue the new scope.
            items.add(0, playingItem)
        } else {
            // Preserve the exact active item, including its URL and Referer.
            items[targetCurrentIndex] = playingItem
        }

        val beforeCurrent = items.take(if (targetCurrentIndex < 0) 0 else targetCurrentIndex)
        val afterCurrent = items.drop(if (targetCurrentIndex < 0) 1 else targetCurrentIndex + 1)

        // Remove and insert only the items around the active item. ExoPlayer
        // keeps the current live stream and its playback position untouched.
        connected.removeMediaItems(currentQueueIndex + 1, connected.mediaItemCount)
        connected.removeMediaItems(0, currentQueueIndex)
        if (beforeCurrent.isNotEmpty()) {
            connected.addMediaItems(0, beforeCurrent)
        }
        if (afterCurrent.isNotEmpty()) {
            connected.addMediaItems(beforeCurrent.size + 1, afterCurrent)
        }
    }

    override fun pauseForAnnouncement(): Boolean {
        val connected = player ?: return false

        // Use playWhenReady rather than isPlaying: a live stream can be
        // buffering or recovering from a temporary network interruption
        // while still being intended to play.
        val wasPlaying = connected.playWhenReady && connected.mediaItemCount > 0
        if (wasPlaying) connected.pause()
        return wasPlaying
    }

    override fun resumeAfterAnnouncement(shouldResume: Boolean) {
        if (!shouldResume) return

        val connected = player ?: return
        if (connected.mediaItemCount == 0) return

        // Recover the existing live item if the player became idle/ended
        // while the announcement audio was using the device audio focus.
        if (connected.playbackState == Player.STATE_IDLE ||
            connected.playbackState == Player.STATE_ENDED
        ) {
            connected.prepare()
        }
        connected.play()
    }

    override fun play(audioUrl: String, referer: String?, stationName: String?) {
        if (audioUrl.isBlank()) return
        pendingPlayback = PendingPlayback(audioUrl, referer, stationName)
        _metadataState.value = MetadataState.Detecting
        // Show loading immediately, including while the MediaController
        // connection to the playback service is still being established.
        _playbackError.value = null
        _playbackState.value = Player.STATE_BUFFERING

        val connectedPlayer = player
        if (connectedPlayer != null) {
            pendingPlayback = null
            startPlayback(connectedPlayer, audioUrl, referer, stationName)
        } else {
            connectToPlaybackService()
        }
    }

    private fun connectToPlaybackService() {
        if (player != null || playerFuture != null) return

        try {
            // This is invoked only after the user selects Play, while the app
            // is visible. MediaSessionService promotes itself for playback.
            context.startService(Intent(context, RadioPlaybackService::class.java))

            val token = SessionToken(
                context,
                ComponentName(context, RadioPlaybackService::class.java)
            )
            val future = MediaController.Builder(context, token).buildAsync()
            playerFuture = future

            future.addListener({
                try {
                    val connected = future.get()
                    player = connected
                    connected.addListener(playerListener)
                    _isPlaying.value = connected.isPlaying
                    if (pendingPlayback == null) {
                        _playbackState.value = connected.playbackState
                    }

                    val pending = pendingPlayback
                    if (pending != null) {
                        pendingPlayback = null
                        startPlayback(
                            connected,
                            pending.url,
                            pending.referer,
                            pending.stationName
                        )
                    }
                } catch (_: Exception) {
                    playerFuture = null
                    _isPlaying.value = false
                    _playbackState.value = Player.STATE_IDLE
                }
            }, mainExecutor)
        } catch (_: Exception) {
            playerFuture = null
            _isPlaying.value = false
            _playbackState.value = Player.STATE_IDLE
        }
    }

    private fun startPlayback(
        connectedPlayer: MediaController,
        audioUrl: String,
        referer: String?,
        stationName: String?
    ) {
        // The service's data-source factory reads this value when it creates
        // the next stream request, preserving Maspero's Referer behavior.
        RadioPlaybackConfig.referer = referer?.takeIf { it.startsWith("https://") }

        val queuedItems = stationQueue.map { station ->
            MediaItem.Builder()
                .setMediaId(station.id)
                .setUri(station.playableUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(station.name)
                        .setArtist("ME Radio")
                        .setExtras(android.os.Bundle().apply {
                            putString("me_radio_referer", station.streamReferer)
                        })
                        .build()
                )
                .build()
        }
        val selectedIndex = stationQueue.indexOfFirst { it.id == currentStationId }
            .takeIf { it >= 0 }
            ?: queuedItems.indexOfFirst { it.localConfiguration?.uri?.toString() == audioUrl }
                .takeIf { it >= 0 }
        if (queuedItems.isNotEmpty() && selectedIndex != null) {
            connectedPlayer.setMediaItems(queuedItems, selectedIndex, 0L)
        } else {
            val mediaItem = MediaItem.Builder()
                .setUri(audioUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(stationName?.takeIf { it.isNotBlank() } ?: "ME Radio")
                        .setArtist("ME Radio")
                        .setExtras(android.os.Bundle().apply {
                            putString("me_radio_referer", referer)
                        })
                        .build()
                )
                .build()
            connectedPlayer.setMediaItem(mediaItem)
        }
        _metadataState.value = MetadataState.Detecting
        _playbackError.value = null
        _playbackState.value = Player.STATE_BUFFERING
        connectedPlayer.prepare()
        connectedPlayer.play()
    }

    private fun pauseResume() {
        val connectedPlayer = player ?: return
        if (connectedPlayer.isPlaying) {
            connectedPlayer.pause()
        } else {
            if (connectedPlayer.playbackState != Player.STATE_READY) {
                _playbackError.value = null
                _playbackState.value = Player.STATE_BUFFERING
            }
            connectedPlayer.play()
        }
        vibrateDevice()
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            metadataTimeoutJob?.cancel()

            val artist = mediaMetadata.artist?.toString() ?: ""
            val title = mediaMetadata.title?.toString() ?: ""

            if (title.isNotEmpty()) {
                val content = if (artist.isNotEmpty()) "$artist - $title" else title
                _metadataState.value = MetadataState.Available(content)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _playbackState.value = playbackState
            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING) {
                _playbackError.value = null
            }
            when (playbackState) {
                Player.STATE_IDLE, Player.STATE_ENDED -> {
                    metadataTimeoutJob?.cancel()
                    _metadataState.value = MetadataState.NotAvailable
                }

                Player.STATE_READY -> {
                    if (_metadataState.value is MetadataState.Detecting) {
                        startMetadataTimeout()
                    }
                }

                Player.STATE_BUFFERING -> {
                    _metadataState.value = MetadataState.Detecting
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _playbackError.value = error
            _playbackState.value = Player.STATE_IDLE
        }

        override fun onIsPlayingChanged(isNowPlaying: Boolean) {
            _isPlaying.value = isNowPlaying
            if (isNowPlaying) {
                if (_metadataState.value is MetadataState.Detecting &&
                    (metadataTimeoutJob == null || metadataTimeoutJob?.isCompleted == true)
                ) {
                    startMetadataTimeout()
                }

            }
        }
    }

    private fun startMetadataTimeout() {
        metadataTimeoutJob?.cancel()
        metadataTimeoutJob = coroutineScope.launch {
            delay(5000)
            if (_metadataState.value is MetadataState.Detecting) {
                _metadataState.value = MetadataState.NotAvailable
            }
        }
    }

    @Composable
    private fun NowPlayingIndicator() {
        val state by metadataState.collectAsState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = thin)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(thin)
            ) {
                Text(
                    text = stringResource(Res.string.now_playing),
                    style = MaterialTheme.typography.bodyMedium,
                )
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + expandHorizontally(),
                    exit = fadeOut() + shrinkHorizontally()
                ) {
                    Text(
                        modifier = Modifier.basicMarquee(
                            initialDelayMillis = 0,
                            iterations = Int.MAX_VALUE,
                        ),
                        text = when (state) {
                            is MetadataState.Detecting -> stringResource(Res.string.detecting)
                            is MetadataState.NotAvailable -> stringResource(Res.string.unable_to_detect)
                            is MetadataState.Available -> (state as MetadataState.Available).content
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    private fun volumeUp() {
        val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val newVolume = (currentVolume + 1).coerceAtMost(maxVolume)
        adjustVolumeWithUi(newVolume)
        vibrateDevice()
    }

    private fun volumeDown() {
        val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val newVolume = (currentVolume - 1).coerceAtLeast(0)
        adjustVolumeWithUi(newVolume)
        vibrateDevice()
    }

    private fun adjustVolumeWithUi(newVolume: Int) {
        audioManager.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            newVolume, 0
        )
    }

    private fun vibrateDevice() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(50)
        }
    }

    /**
     * In-screen status banner shown only while the stream is loading or
     * after a playback error. There is no permanent status strip: during
     * normal playback nothing is rendered here.
     */
    @Composable
    private fun PlayerStatusBanner(onRetryClick: () -> Unit) {
        // Collect controller-level state flows instead of attaching a
        // listener here: `player` is a plain var assigned asynchronously
        // when the MediaController connects, so a DisposableEffect(player)
        // composed before connection captured null and never received the
        // STATE_BUFFERING event, and the loading banner never appeared.
        val playbackState by _playbackState.collectAsState()
        val playbackError by _playbackError.collectAsState()
        val hasError = playbackError != null
        val context = LocalContext.current
        val currentItem = player?.currentMediaItem
        val isNogoumStation =
            currentItem?.localConfiguration?.uri?.host.equals("live-audio.nogoumfm.net", ignoreCase = true) ||
                currentItem?.mediaMetadata?.title?.toString()?.contains("نجوم", ignoreCase = true) == true

        val isBuffering = playbackState == Player.STATE_BUFFERING
        if (!hasError && !isBuffering) return

        val loadingText = stringResource(Res.string.station_loading)
        val errorText = stringResource(Res.string.station_error)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .semantics {
                    liveRegion = if (hasError) LiveRegionMode.Assertive else LiveRegionMode.Polite
                    contentDescription = if (hasError) errorText else loadingText
                },
            shape = RoundedCornerShape(10.dp),
            color = if (hasError) Color(0xFF3A1418) else Color(0xFF16263B),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (hasError) Color.Red.copy(alpha = .55f) else Color(0xFFC5A059).copy(alpha = .45f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasError) {
                    Text(
                        text = errorText,
                        color = Color(0xFFFF8A8A),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = onRetryClick) {
                        Text(stringResource(Res.string.station_retry), color = Color(0xFFE8CC8B))
                    }
                    if (isNogoumStation && playbackError != null) {
                        TextButton(onClick = {
                            val error = playbackError
                            val details = buildString {
                                appendLine("ME Radio - Nogoum FM diagnostic")
                                appendLine("Error code: ${error?.errorCode}")
                                appendLine("Error name: ${error?.errorCodeName}")
                                var cause: Throwable? = error
                                val seen = mutableSetOf<Throwable>()
                                var depth = 0
                                while (cause != null && seen.add(cause) && depth < 8) {
                                    val message = cause.message.orEmpty()
                                        .replace(Regex("https?://[^\\s]+"), "[URL hidden]")
                                        .replace(Regex("(?i)(Policy|Signature|Key-Pair-Id)=[^&\\s]+"), "\\$1=[hidden]")
                                    appendLine("Cause ${depth + 1}: ${cause.javaClass.simpleName}: ${message.take(700)}")
                                    cause = cause.cause
                                    depth++
                                }
                            }
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Nogoum FM diagnostic", details))
                        }) {
                            Text("نسخ تقرير الخطأ", color = Color(0xFFE8CC8B))
                        }
                    }
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color(0xFFC5A059)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = loadingText,
                        color = Color(0xFFE8CC8B),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    private fun getCurrentVolume(): Int {
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
    }

    override fun onCleared() {
        // Keep the MediaController connection and its lightweight observers alive.
        // The MediaSessionService owns ExoPlayer and must continue playing after
        // the Compose ViewModel or screen is cleared.
    }
}

@Composable
private fun rememberAppIsForeground(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycle = lifecycleOwner.lifecycle
    var isForeground by remember {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            isForeground = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        isForeground = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        onDispose { lifecycle.removeObserver(observer) }
    }

    return isForeground
}

sealed class MetadataState {
    data object Detecting : MetadataState()
    data object NotAvailable : MetadataState()
    data class Available(val content: String) : MetadataState()
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
