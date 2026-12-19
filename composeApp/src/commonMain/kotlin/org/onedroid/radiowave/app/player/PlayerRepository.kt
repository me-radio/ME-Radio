package org.onedroid.radiowave.app.player

import androidx.compose.runtime.Composable
import org.onedroid.radiowave.domain.Radio

interface PlayerRepository {
    fun play(audioUrl: String, referer: String? = null, stationName: String? = null)
    fun updateStationQueue(stations: List<Radio>, currentStationId: String?)
    fun pauseForAnnouncement(): Boolean
    fun resumeAfterAnnouncement(shouldResume: Boolean)

    @Composable
    fun PLayerUI(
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
    )

    fun onCleared()
}
