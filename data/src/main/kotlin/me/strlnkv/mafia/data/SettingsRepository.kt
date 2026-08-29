package me.strlnkv.mafia.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import me.strlnkv.mafia.engine.DealMode

interface SettingsRepository {
    fun observe(): Flow<HostSettings>
    suspend fun update(settings: HostSettings)
}

internal class DataStoreSettingsRepository(
    private val store: DataStore<Preferences>,
) : SettingsRepository {

    private val playerCount = intPreferencesKey("last_player_count")
    private val dealMode = stringPreferencesKey("deal_mode")
    private val introNight = booleanPreferencesKey("first_night_is_intro")
    private val noFirstVote = booleanPreferencesKey("first_day_no_vote")
    private val raiseAll = booleanPreferencesKey("raise_all_on_tie")
    private val keepScreenOn = booleanPreferencesKey("keep_screen_on")

    override fun observe(): Flow<HostSettings> = store.data.map { prefs ->
        val defaults = HostSettings()
        HostSettings(
            lastPlayerCount = prefs[playerCount] ?: defaults.lastPlayerCount,
            dealMode = prefs[dealMode]?.let { DealMode.valueOf(it) } ?: defaults.dealMode,
            firstNightIsIntro = prefs[introNight] ?: defaults.firstNightIsIntro,
            firstDayNoVote = prefs[noFirstVote] ?: defaults.firstDayNoVote,
            raiseAllOnTie = prefs[raiseAll] ?: defaults.raiseAllOnTie,
            keepScreenOn = prefs[keepScreenOn] ?: defaults.keepScreenOn,
        )
    }

    override suspend fun update(settings: HostSettings) {
        store.edit { prefs ->
            prefs[playerCount] = settings.lastPlayerCount
            prefs[dealMode] = settings.dealMode.name
            prefs[introNight] = settings.firstNightIsIntro
            prefs[noFirstVote] = settings.firstDayNoVote
            prefs[raiseAll] = settings.raiseAllOnTie
            prefs[keepScreenOn] = settings.keepScreenOn
        }
    }
}
