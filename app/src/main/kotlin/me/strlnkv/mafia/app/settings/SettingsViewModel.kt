package me.strlnkv.mafia.app.settings

import kotlinx.coroutines.flow.Flow
import me.strlnkv.mafia.data.HostSettings
import me.strlnkv.mafia.data.MAX_SPEECH_SECONDS
import me.strlnkv.mafia.data.SettingsRepository
import me.strlnkv.mafia.data.gameBrightnessOrDefault
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.RoleId

/**
 * Экран настроек. Модель тонкая намеренно: настройки — это и есть [HostSettings],
 * и переписывать их в отдельное состояние экрана значило бы завести второе место правды
 * ровно там, где правда одна.
 *
 * Читается подпиской, а не снимком, как в остальных моделях: «не гасить экран» применяет
 * `MainActivity`, тоже подпиской, и снимок здесь означал бы, что переключатель на экране
 * и флаг на окне расходятся до следующего входа.
 *
 * Каждая правка идёт **трансформацией**, а не целыми настройками. Это не стилистика:
 * в том же файле лежит стол, запомненный прошлой партией, и запись целиком стёрла бы его
 * при первом же нажатии на любой переключатель этого экрана.
 */
class SettingsViewModel(private val settings: SettingsRepository) {

    val state: Flow<HostSettings> = settings.observe()

    suspend fun setKeepScreenOn(on: Boolean) {
        settings.update { it.copy(keepScreenOn = on) }
    }

    /**
     * Яркость окна в партии.
     *
     * Значение зажимается здесь, а не только на чтении с диска: ползунок отдаёт долю от своего
     * диапазона, и диапазон этот меняется правкой одной строки на экране. Настройка, которой
     * ведущий может погасить себе экран посреди ночи, чинится перезапуском приложения.
     */
    suspend fun setGameBrightness(value: Float) {
        settings.update { it.copy(gameBrightness = gameBrightnessOrDefault(value)) }
    }

    suspend fun setIgnoreSystemFontScaleInGame(on: Boolean) {
        settings.update { it.copy(ignoreSystemFontScaleInGame = on) }
    }

    /**
     * Предложение «Не беспокоить» показано. Оба ответа ведущего — «открыл настройки»
     * и «не сейчас» — пишут сюда одно и то же: спрашивать второй раз не о чем (§9в).
     */
    suspend fun markDoNotDisturbOffered() {
        settings.update { it.copy(doNotDisturbOffered = true) }
    }

    /**
     * Длина речи. Ноль — часов на экране дня нет вовсе, и это законный выбор: клуб может
     * не давать минуту по часам.
     */
    suspend fun setSpeechSeconds(seconds: Int) {
        settings.update { it.copy(speechSeconds = seconds.coerceIn(0, MAX_SPEECH_SECONDS)) }
    }

    suspend fun setDealMode(mode: DealMode) {
        settings.update { it.copy(dealMode = mode) }
    }

    /**
     * Спрятать роль из состава стола или вернуть её туда.
     *
     * **Скрытая роль не удалена.** Встроенную роль удалить нельзя вовсе, а клубу, играющему
     * без ясновидящего, полтора десятка чужих ролей в списке составе стола мешают каждый
     * раз. Скрытие — это ответ на «мы такими не играем», а не на «этой роли не существует»:
     * партии, где роль стоит, продолжают её знать, и вернуть её обратно можно одним знаком.
     *
     * Живёт в настройках, а не в библиотеке ролей: это свойство **клуба**, а не роли.
     * Роль одна и та же у всех, а играют ей не все.
     */
    suspend fun setRoleHidden(role: RoleId, hidden: Boolean) {
        settings.update {
            it.copy(hiddenRoles = if (hidden) it.hiddenRoles + role else it.hiddenRoles - role)
        }
    }

    /** Как ведущий собирает круг: поимённо или счётом. Свойство клуба, а не стола. */
    /** «Меньше движения»: снимает группу B, группа A остаётся (MOTION_SPEC §3). */
    suspend fun setLessMotion(on: Boolean) {
        settings.update { it.copy(lessMotion = on) }
    }

    suspend fun setVoteByCount(on: Boolean) {
        settings.update { it.copy(voteByCount = on) }
    }

}