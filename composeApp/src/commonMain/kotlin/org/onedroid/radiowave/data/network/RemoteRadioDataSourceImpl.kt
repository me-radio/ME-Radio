package org.onedroid.radiowave.data.network

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.datetime.Clock
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.onedroid.radiowave.app.utils.DataError
import org.onedroid.radiowave.app.utils.RADIO_BROWSER_BASE_URL_SERVER1
import org.onedroid.radiowave.app.utils.RADIO_BROWSER_BASE_URL_SERVER2
import org.onedroid.radiowave.app.utils.RADIO_BROWSER_BASE_URL_SERVER3
import org.onedroid.radiowave.app.utils.Result
import org.onedroid.radiowave.app.utils.USER_AGENT
import org.onedroid.radiowave.app.utils.safeCall
import org.onedroid.radiowave.data.dto.MEStationDto
import org.onedroid.radiowave.data.dto.MasperoStreamDto
import org.onedroid.radiowave.data.dto.RadioSearchResponseDto
import radiowave.composeapp.generated.resources.Res

class RemoteRadioDataSourceImpl(
    private val httpClient: HttpClient,
    private val appPreferences: org.onedroid.radiowave.app.utils.AppPreferences,
) : RemoteRadioDataSource {

    private val radioBrowserBaseUrls = listOf(
        RADIO_BROWSER_BASE_URL_SERVER1,
        RADIO_BROWSER_BASE_URL_SERVER2,
        RADIO_BROWSER_BASE_URL_SERVER3,
    )

    override suspend fun searchRadio(
        query: String,
        resultLimit: Int?
    ): Result<List<RadioSearchResponseDto>, DataError.Remote> {
        return fetchFromMirrors { baseUrl ->
            safeCall<List<RadioSearchResponseDto>> {
                httpClient.get("$baseUrl/stations/search") {
                    header("User-Agent", USER_AGENT)
                    parameter("name", query)
                    parameter("limit", resultLimit)
                    parameter("hidebroken", "true")
                    parameter("order", "clickcount")
                }
            }
        }
    }

    override suspend fun fetchRadios(
        offset: Int,
        limit: Int
    ): Result<List<RadioSearchResponseDto>, DataError.Remote> {
        return fetchFromMirrors { baseUrl ->
            safeCall<List<RadioSearchResponseDto>> {
                httpClient.get("$baseUrl/stations") {
                    header("User-Agent", USER_AGENT)
                    parameter("limit", limit)
                    parameter("offset", offset)
                    parameter("hidebroken", "true")
                    parameter("order", "clickcount")
                    parameter("reverse", "true")
                }
            }
        }
    }

    @OptIn(ExperimentalResourceApi::class)
    override suspend fun fetchMEStations(
        forceRefresh: Boolean
    ): Result<List<MEStationDto>, DataError.Remote> = coroutineScope {
        val json = Json { ignoreUnknownKeys = true }
        val nowMs = Clock.System.now().toEpochMilliseconds()

        // The GitHub catalog changes rarely, so reuse the on-device copy for
        // up to CATALOG_TTL_MS instead of downloading it on every launch.
        // forceRefresh (manual refresh / playback retry) always goes remote.
        val cachedText = appPreferences.getCachedStationCatalog()
        val cachedStations = cachedText?.let { text ->
            try {
                json.decodeFromString<List<MEStationDto>>(text)
            } catch (_: Exception) {
                null
            }
        }
        val cacheIsFresh = cachedStations != null && isCatalogCacheFresh(
            fetchedAtMs = appPreferences.getCachedStationCatalogFetchedAt(),
            nowMs = nowMs,
            ttlMs = CATALOG_TTL_MS,
            forceRefresh = forceRefresh,
        )

        // Catalog and Maspero are independent: fetch them in parallel.
        // Maspero URLs are signed and may expire, so that feed is always
        // fetched fresh with cache-busting, exactly as before.
        val catalogDeferred = async {
            if (cacheIsFresh) {
                null
            } else {
                safeCall<String> {
                    httpClient.get(ME_RADIO_CATALOG_URL) {
                        if (forceRefresh) {
                            // Bypass HTTP caches so a manual refresh sees
                            // stations.json edits immediately.
                            parameter("_refresh", nowMs)
                            header("Cache-Control", "no-cache, no-store")
                            header("Pragma", "no-cache")
                        }
                        header("Accept", "application/json, text/plain, */*")
                    }
                }
            }
        }
        val masperoDeferred = async {
            safeCall<String> {
                httpClient.get(MASPERO_STREAMS_URL) {
                    // Maspero publishes short-lived signed CDN URLs. A unique
                    // query parameter and no-cache headers force a fresh
                    // snapshot on launch.
                    parameter("_refresh", nowMs)
                    header("User-Agent", "ME-Radio/1.0 Android Radio Player")
                    header("Accept", "application/json, text/plain, */*")
                    header("Cache-Control", "no-cache, no-store")
                    header("Pragma", "no-cache")
                }
            }
        }

        val remoteCatalog = catalogDeferred.await()
        val remoteText = (remoteCatalog as? Result.Success)?.data
        val remoteStations = remoteText?.let { text ->
            try {
                json.decodeFromString<List<MEStationDto>>(text)
            } catch (_: Exception) {
                null
            }
        }

        // Save only a successfully decoded remote catalog, with its fetch
        // time for the TTL check. If GitHub is unavailable or returns
        // invalid JSON, use the last valid local copy.
        if (remoteStations != null && remoteText != null) {
            appPreferences.saveCachedStationCatalog(remoteText, nowMs)
        }

        val catalog = remoteStations
            ?: cachedStations
            ?: try {
                json.decodeFromString<List<MEStationDto>>(
                    Res.readBytes("files/stations.json").decodeToString()
                )
            } catch (_: Exception) {
                return@coroutineScope when (remoteCatalog) {
                    is Result.Error -> remoteCatalog
                    else -> Result.Error(DataError.Remote.UNKNOWN)
                }
            }

        // GitHub raw may serve JSON files as text/plain. Read the response
        // as text first, then decode explicitly so Ktor content-type
        // negotiation cannot reject the Maspero feed. When offline, retain
        // any stream URL already present in the catalog.
        val liveStreams = when (val masperoTextResult = masperoDeferred.await()) {
            is Result.Success -> try {
                Json { ignoreUnknownKeys = true }
                    .decodeFromString<List<MasperoStreamDto>>(masperoTextResult.data)
            } catch (_: Exception) {
                emptyList()
            }
            is Result.Error -> emptyList()
        }

        Result.Success(
            catalog.map { station ->
                val expectedName = station.masperoName?.trim()
                val liveStation = expectedName?.let { name ->
                    liveStreams.firstOrNull {
                        normalizeStationName(it.name) == normalizeStationName(name)
                    }
                }
                val liveUrl = liveStation?.url
                    ?.trim()
                    ?.takeIf { isValidLiveStreamUrl(it) }

                station.copy(
                    stream = liveUrl ?: station.stream,
                    streamReferer = liveStation?.source ?: station.streamReferer
                )
            }
        )
    }

    private suspend fun <T> fetchFromMirrors(
        attempt: suspend (String) -> Result<T, DataError.Remote>
    ): Result<T, DataError.Remote> {
        val errors = mutableListOf<DataError.Remote>()
        for (baseUrl in radioBrowserBaseUrls) {
            when (val result = attempt(baseUrl)) {
                is Result.Success -> return result
                is Result.Error -> errors.add(result.error)
            }
        }

        return Result.Error(errors.lastOrNull() ?: DataError.Remote.UNKNOWN)
    }

    private companion object {
        const val ME_RADIO_CATALOG_URL =
            "https://raw.githubusercontent.com/me-radio/ME-Radio/main/composeApp/src/commonMain/composeResources/files/stations.json"
        // How long a downloaded station catalog is reused before the next
        // launch downloads it again. Manual refresh bypasses this.
        const val CATALOG_TTL_MS = 6L * 60 * 60 * 1000
        const val MASPERO_STREAMS_URL =
            "https://raw.githubusercontent.com/me-radio/maspero-stream-finder/main/maspero-streams.json"
    }
}

/**
 * Normalizes a station name for matching catalog entries against the live
 * Maspero feed: strips tatweel and Arabic diacritics, removes all
 * whitespace, and lowercases. Extracted for unit testing; behavior is
 * unchanged from the previous private implementation.
 */
internal fun normalizeStationName(value: String): String =
    value.trim()
        .replace("ـ", "")
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace(Regex("\\s+"), "")
        .lowercase()

/**
 * A live stream URL from the Maspero feed is accepted only when it is an
 * HTTPS HLS playlist. Extracted for unit testing; behavior is unchanged
 * from the previous inline check in fetchMEStations.
 */
internal fun isValidLiveStreamUrl(url: String?): Boolean {
    val trimmed = url?.trim().orEmpty()
    return trimmed.startsWith("https://") && trimmed.contains(".m3u8", ignoreCase = true)
}

/**
 * Decides whether the on-device station catalog is fresh enough to skip the
 * network. A missing/unknown fetch time (0) or a clock that moved backwards
 * counts as stale, and forceRefresh always bypasses the cache. Extracted
 * for unit testing.
 */
internal fun isCatalogCacheFresh(
    fetchedAtMs: Long,
    nowMs: Long,
    ttlMs: Long,
    forceRefresh: Boolean,
): Boolean {
    if (forceRefresh || fetchedAtMs <= 0L) return false
    val ageMs = nowMs - fetchedAtMs
    return ageMs in 0 until ttlMs
}
