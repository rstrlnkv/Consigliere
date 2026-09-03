package me.strlnkv.mafia.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.RoleId

interface SettingsRepository {
    fun observe(): Flow<HostSettings>
    suspend fun update(settings: HostSettings)

    /**
     * Правит настройки внутри одной транзакции DataStore: чтение и запись не пересекают
     * границу модуля, так что два одновременных переключателя не затирают друг друга,
     * как затёрли бы через `observe().first()` и `update(settings)` порознь.
     */
    suspend fun update(transform: (HostSettings) -> HostSettings)
}

/**
 * Своя сериализация ростера, в стиле `RoleJson` — без конверта и версии, которые
 * держит `EventCodec` для партии. `RoleId` — value class над строкой, сериализуется
 * как голое значение, поэтому карта ложится обычным JSON-объектом.
 */
private object RosterJson {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(roster: Map<RoleId, Int>): String = json.encodeToString(roster)

    /** Скрытые роли — тем же способом, что и ростер: голый список идентификаторов. */
    fun encodeHidden(hidden: Set<RoleId>): String = json.encodeToString(hidden.map { it.value })

    fun decodeHidden(raw: String?): Set<RoleId> = raw
        ?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }
        ?.map { RoleId(it) }
        ?.toSet()
        .orEmpty()

    fun decode(payload: String): Map<RoleId, Int> = json.decodeFromString(payload)
}

internal class DataStoreSettingsRepository(
    private val store: DataStore<Preferences>,
) : SettingsRepository {

    private val playerCount = intPreferencesKey("last_player_count")
    private val dealMode = stringPreferencesKey("deal_mode")
    private val introNight = booleanPreferencesKey("first_night_is_intro")
    private val noFirstVote = booleanPreferencesKey("first_day_no_vote")
    private val raiseAll = booleanPreferencesKey("raise_all_on_tie")
    private val skipVote = booleanPreferencesKey("skip_vote_on_majority")
    private val ownFire = booleanPreferencesKey("faction_may_shoot_its_own")
    private val foulLimit = intPreferencesKey("foul_limit")
    private val speechSeconds = intPreferencesKey("speech_seconds")
    private val keepScreenOn = booleanPreferencesKey("keep_screen_on")
    private val gameBrightness = floatPreferencesKey("game_brightness")
    private val ignoreFontScale = booleanPreferencesKey("ignore_system_font_scale_in_game")
    private val lastRoster = stringPreferencesKey("last_roster")
    private val hiddenRoles = stringPreferencesKey("hidden_roles")
    private val voteByCount = booleanPreferencesKey("vote_by_count")
    private val dndOffered = booleanPreferencesKey("do_not_disturb_offered")
    private val lessMotion = booleanPreferencesKey("less_motion")

    override fun observe(): Flow<HostSettings> = store.data.map(::toHostSettings)

    override suspend fun update(settings: HostSettings) {
        store.edit { prefs -> writeInto(prefs, settings) }
    }

    override suspend fun update(transform: (HostSettings) -> HostSettings) {
        store.edit { prefs -> writeInto(prefs, transform(toHostSettings(prefs))) }
    }

    private fun toHostSettings(prefs: Preferences): HostSettings {
        val defaults = HostSettings()
        return HostSettings(
            lastPlayerCount = prefs[playerCount] ?: defaults.lastPlayerCount,
            dealMode = enumOrNull<DealMode>(prefs[dealMode]) ?: defaults.dealMode,
            firstNightIsIntro = prefs[introNight] ?: defaults.firstNightIsIntro,
            firstDayNoVote = prefs[noFirstVote] ?: defaults.firstDayNoVote,
            raiseAllOnTie = prefs[raiseAll] ?: defaults.raiseAllOnTie,
            skipVoteOnMajority = prefs[skipVote] ?: defaults.skipVoteOnMajority,
            factionMayShootItsOwn = prefs[ownFire] ?: defaults.factionMayShootItsOwn,
            // Порог зажимается здесь, как и яркость: по нему выводят человека из партии,
            // и число из чужой записи не должно удалить его на первом же фоле.
            foulLimit = (prefs[foulLimit] ?: defaults.foulLimit).coerceIn(0, MAX_FOUL_LIMIT),
            speechSeconds = (prefs[speechSeconds] ?: defaults.speechSeconds).coerceIn(0, MAX_SPEECH_SECONDS),
            keepScreenOn = prefs[keepScreenOn] ?: defaults.keepScreenOn,
            // Число из файла зажимается здесь, а не на экране: окно светит по нему, и
            // единица с чужой запятой означала бы полную яркость в тёмной комнате.
            gameBrightness = gameBrightnessOrDefault(prefs[gameBrightness]),
            ignoreSystemFontScaleInGame = prefs[ignoreFontScale] ?: defaults.ignoreSystemFontScaleInGame,
            // Испорченный или записанный будущей сборкой ростер — не повод уронить настройки:
            // они и так регенерируются (9.2), лучше начать пресет заново, чем упасть.
            lastRoster = prefs[lastRoster]?.let { runCatching { RosterJson.decode(it) }.getOrNull() }
                ?: defaults.lastRoster,
            // Испорченный список скрытых ролей значит «ничего не скрыто»: показать лишнее
            // безопаснее, чем спрятать нужное и заставить искать пропажу.
            hiddenRoles = RosterJson.decodeHidden(prefs[hiddenRoles]),
            voteByCount = prefs[voteByCount] ?: defaults.voteByCount,
            doNotDisturbOffered = prefs[dndOffered] ?: defaults.doNotDisturbOffered,
            lessMotion = prefs[lessMotion] ?: defaults.lessMotion,
        )
    }

    private fun writeInto(prefs: MutablePreferences, settings: HostSettings) {
        prefs[playerCount] = settings.lastPlayerCount
        prefs[dealMode] = settings.dealMode.name
        prefs[introNight] = settings.firstNightIsIntro
        prefs[noFirstVote] = settings.firstDayNoVote
        prefs[raiseAll] = settings.raiseAllOnTie
        prefs[skipVote] = settings.skipVoteOnMajority
        prefs[ownFire] = settings.factionMayShootItsOwn
        prefs[foulLimit] = settings.foulLimit
        prefs[speechSeconds] = settings.speechSeconds
        prefs[keepScreenOn] = settings.keepScreenOn
        prefs[gameBrightness] = settings.gameBrightness
        prefs[ignoreFontScale] = settings.ignoreSystemFontScaleInGame
        prefs[lastRoster] = RosterJson.encode(settings.lastRoster)
        prefs[hiddenRoles] = RosterJson.encodeHidden(settings.hiddenRoles)
        prefs[lessMotion] = settings.lessMotion
        prefs[voteByCount] = settings.voteByCount
        prefs[dndOffered] = settings.doNotDisturbOffered
    }
}
