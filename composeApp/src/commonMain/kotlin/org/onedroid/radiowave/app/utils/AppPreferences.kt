package org.onedroid.radiowave.app.utils

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class AppPreferences(
    private val dataStore: DataStore<Preferences>
) {
    private val stationCatalogKey = stringPreferencesKey("me_radio_station_catalog")
    private val stationCatalogFetchedAtKey = longPreferencesKey("me_radio_station_catalog_fetched_at")
    private val newsSpeechVoiceKey = stringPreferencesKey("me_radio_news_speech_voice")

    // Keep the last valid GitHub catalog on-device for offline startup.
    suspend fun getCachedStationCatalog(): String? =
        dataStore.data.map { preferences -> preferences[stationCatalogKey] }.first()

    suspend fun saveCachedStationCatalog(json: String, fetchedAtMs: Long) {
        dataStore.edit { preferences ->
            preferences[stationCatalogKey] = json
            preferences[stationCatalogFetchedAtKey] = fetchedAtMs
        }
    }

    // Epoch millis of the last successful catalog download; 0 when unknown
    // (e.g. cache written by an older app version), which counts as stale.
    suspend fun getCachedStationCatalogFetchedAt(): Long =
        dataStore.data.map { preferences -> preferences[stationCatalogFetchedAtKey] ?: 0L }.first()

    suspend fun getNewsSpeechVoice(): String = dataStore.data.map { preferences ->
        preferences[newsSpeechVoiceKey] ?: "nf2"
    }.first()


    suspend fun changeNewsSpeechVoice(value: String) = dataStore.edit { preferences ->
        preferences[newsSpeechVoiceKey] = if (value == "nm2") "nm2" else "nf2"
    }
}
