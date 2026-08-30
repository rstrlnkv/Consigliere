package me.strlnkv.mafia.app.common

import kotlin.math.roundToInt
import me.strlnkv.mafia.app.Screen
import me.strlnkv.mafia.data.HostSettings
import me.strlnkv.mafia.data.MAX_GAME_BRIGHTNESS
import me.strlnkv.mafia.data.MIN_GAME_BRIGHTNESS
import me.strlnkv.mafia.data.gameBrightnessOrDefault

/**
 * «Не трогать»: у окна остаётся системная яркость.
 *
 * То же число, что `WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE` (закреплено тестом).
 * Своя константа, а не платформенная, потому что это значение считает и проверяет чистый код,
 * а платформенный класс на стенде без Android недоступен.
 */
const val SYSTEM_SCREEN_BRIGHTNESS = -1f

/** Шаг ручки: 5 %. Мельче ведущий не различит на глаз, крупнее не хватит для комнаты. */
const val GAME_BRIGHTNESS_STEP = 0.05f

/**
 * Отметки внутри ползунка, без крайних: `Slider` считает именно промежуточные.
 *
 * Число выводится из шага, а не пишется руками: иначе шаг и ползунок разъедутся молча, и
 * ведущий получит значения, которых нет в диапазоне.
 */
val GAME_BRIGHTNESS_STEPS: Int =
    ((MAX_GAME_BRIGHTNESS - MIN_GAME_BRIGHTNESS) / GAME_BRIGHTNESS_STEP).roundToInt() - 1

/**
 * Сколько света отдаёт окно на экране [screen] при настройках [settings] — §9б.
 *
 * Понижение `screenBrightness` при входе в партию §9 направления ставит выше любого решения
 * о палитре: экран ведущего это самый яркий предмет за тёмным столом, и убавить его дешевле,
 * чем перекрасить.
 *
 * **Границу света держит [dimmed], а не `AppState.inGame`.** Партия начинается позже раздачи,
 * а лампы гасят раньше: карточки роли показывают уже в темноте, и там же стоит кроссфейд
 * (`ScreenMotion.INTO_DARK`). Второго места правды про «где темно» не заводится: яркость и
 * движение обязаны переключаться на одном экране, иначе окно потемнеет раньше или позже
 * кроссфейда, и это будет видно.
 *
 * Значение чистое и потому проверяемое: применение к окну живёт одним эффектом в `MafiaApp`,
 * а вопрос «сколько» решается здесь.
 *
 * `settings == null` — настройки ещё не прочитаны с диска. Гасить окно наугад нельзя:
 * умолчание, применённое на кадр раньше настоящего ответа, ведущий увидит как мигание.
 */
fun screenBrightnessFor(screen: Screen, settings: HostSettings?): Float =
    if (screen.dimmed && settings != null) gameBrightnessOrDefault(settings.gameBrightness)
    else SYSTEM_SCREEN_BRIGHTNESS

/**
 * Настройка, названная числом.
 *
 * Ползунок без числа не настраивается, а угадывается: «где-то чуть левее середины» нельзя
 * ни повторить завтра, ни назвать вслух другому ведущему.
 */
fun brightnessPercent(value: Float): Int = (value * 100).roundToInt()
