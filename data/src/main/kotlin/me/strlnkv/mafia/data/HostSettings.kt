package me.strlnkv.mafia.data

import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.RoleId

/** То, что ведущий не должен вводить заново каждую партию. */
data class HostSettings(
    val lastPlayerCount: Int = 10,
    val dealMode: DealMode = DealMode.MANUAL,
    val firstNightIsIntro: Boolean = true,
    val firstDayNoVote: Boolean = false,
    val raiseAllOnTie: Boolean = true,
    val skipVoteOnMajority: Boolean = false,
    /** Команда может стрелять в своих. Как и у стола, умолчание — «нельзя». */
    val factionMayShootItsOwn: Boolean = false,
    val keepScreenOn: Boolean = true,
    /**
     * Яркость окна, пока лампы погашены: доля полной яркости экрана, от [MIN_GAME_BRIGHTNESS]
     * до [MAX_GAME_BRIGHTNESS].
     *
     * Умолчание 0.4 из §9 направления: понижение `screenBrightness` при входе в партию «может
     * дать этому брифу больше, чем любое решение о палитре». Ручка нужна потому, что комнаты
     * разные: комната со свечами и комната с потолочной лампой различаются вдвое, и одно
     * число на обе не подходит.
     *
     * Это **доля полной яркости, а не скидка с системной**: `screenBrightness` окна задаётся
     * абсолютным числом, а действующую системную яркость приложение узнать не может (при
     * автояркости сохранённая настройка и то, что реально светит, расходятся). Поэтому
     * подпись на экране говорит про долю, а не про «ниже системной на столько-то».
     */
    val gameBrightness: Float = 0.4f,
    /**
     * Разрешает мастеру ночи, раздаче и голосованию игнорировать системный масштаб шрифта.
     *
     * Закреплённые слоты игровых экранов заданы в dp, а текст в них — в sp: реплика 34 sp
     * требует 76 dp при масштабе 1.0 и 98 при 1.3. Приложение объявляет этот предел вслух
     * одним переключателем вместо того, чтобы молча резать строку.
     */
    val ignoreSystemFontScaleInGame: Boolean = false,
    /** Последний собранный состав стола — самое утомительное, что вбивают заново каждую партию. */
    val lastRoster: Map<RoleId, Int> = emptyMap(),
)

/**
 * Нижний край ручки яркости.
 *
 * Ноль у Android означает не «тускло», а «погасить экран»
 * (`WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF`), и отдавать его ведущему нельзя:
 * настройка, выключающая экран посреди партии, чинится только перезапуском приложения.
 */
const val MIN_GAME_BRIGHTNESS = 0.1f

/** Верхний край: экран светит как обычно. Комната бывает и светлая. */
const val MAX_GAME_BRIGHTNESS = 1f

/**
 * Яркость, пришедшая снаружи, приведённая к допустимому.
 *
 * `null` — ключа в файле нет; `NaN` — файл записан не нами или испорчен. Оба случая
 * возвращают умолчание, а не роняют настройки: остальные ключи в том же файле ни при чём.
 */
fun gameBrightnessOrDefault(value: Float?): Float =
    if (value == null || value.isNaN()) HostSettings().gameBrightness
    else value.coerceIn(MIN_GAME_BRIGHTNESS, MAX_GAME_BRIGHTNESS)
