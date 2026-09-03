package me.strlnkv.mafia.app.common

import android.view.WindowManager
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.AppState
import me.strlnkv.mafia.app.Screen
import me.strlnkv.mafia.data.HostSettings

/**
 * §9б: на входе в партию понижается `screenBrightness`.
 *
 * Проверяется **число, которое поедет в окно**, а не то, как оно выглядит: как именно светит
 * экран при 40 %, не покажет ни один тест — это приёмка глазами в тёмной комнате. Тест держит
 * другое: где граница света, что за ней, и что настройка вообще доезжает до значения.
 */
class GameBrightnessTest {

    private val settings = HostSettings(gameBrightness = 0.4f)

    /**
     * **Границу держит раздача, а не `inGame`.** Ровно та же граница, что у кроссфейда
     * (`ScreenMotionTest`), и то же обоснование: карточки роли показывают уже в темноте.
     * Считать по `inGame` значило бы понизить яркость на экран позже, чем гасят лампу, —
     * и раздача, самый интимный экран партии, светила бы в лицо на полную.
     */
    @Test
    fun `окно темнеет на раздаче, а не когда началась партия`() {
        val dealing = AppState().go(Screen.TableSetup).go(Screen.Seating).go(Screen.Dealing)

        assertEquals(false, dealing.inGame, "партия ещё не началась")
        assertEquals(0.4f, screenBrightnessFor(dealing.screen, settings))
    }

    /**
     * Список экранов выписан целиком нарочно: новый экран обязан попасть сюда рукой, вместе
     * с ответом на вопрос «в темноте он или нет». Перечисление по `dimmed` проверяло бы
     * предикат сам собой.
     */
    @Test
    fun `в темноте окно берёт настройку, при свете не трогается вовсе`() {
        val dark = listOf(
            Screen.Dealing, Screen.Night, Screen.NightSummary, Screen.Vote, Screen.GameOver,
        )
        // Справочных экранов в списке нет: они отдельные активности, и яркость окна
        // к ним не относится — своё окно приложение не гасит нигде, кроме партии.
        val lit = listOf(
            Screen.Main, Screen.TableSetup, Screen.Seating,
        )

        for (screen in dark) {
            assertEquals(0.4f, screenBrightnessFor(screen, settings), "$screen: лампы погашены")
        }
        for (screen in lit) {
            assertEquals(
                SYSTEM_SCREEN_BRIGHTNESS,
                screenBrightnessFor(screen, settings),
                "$screen: лампы горят, яркость экрана не наша забота",
            )
        }
        assertEquals(
            declaredScreens,
            (dark + lit).map { it.toString().substringAfterLast('.') }.toSortedSet(),
            "экран, которого нет в списке: реши, горит на нём свет или погашен, и допиши его",
        )
    }

    /**
     * Имена экранов, снятые с `AppState.kt`.
     *
     * Отражением их не перебрать: `Screen` — запечатанный интерфейс, а `sealedSubclasses`
     * требует `kotlin-reflect`, которого на пути классов тестов нет. Читается исходный текст,
     * как в `ArchitectureTest`: список экранов — свойство текста, и отставать от него он
     * не может.
     */
    private val declaredScreens: Set<String> by lazy {
        val file = AppSourceTree.file(APP_STATE)
        assertTrue(file.isFile, "не найден $APP_STATE — проверка смотрит в пустоту")
        Regex("""data object ([A-Za-z]+) : Screen""")
            .findAll(file.readText())
            .map { it.groupValues[1] }
            .toSortedSet()
            // Восемь: справочные экраны переехали отдельными активностями, и `Screen`
            // описывает только экраны `MainActivity`.
            .also { assertTrue(it.size >= 8, "экранов нашлось ${it.size} — разбор сломался") }
    }

    /**
     * Пока настройки не прочитаны с диска, окно не трогается. Понизить яркость умолчанием
     * и переставить её через кадр — то же мигание, из-за которого на этом экране не рисуются
     * строки до первого значения.
     */
    @Test
    fun `до первого значения с диска окно остаётся системным`() {
        assertEquals(SYSTEM_SCREEN_BRIGHTNESS, screenBrightnessFor(Screen.Night, null))
    }

    /**
     * Значение из файла, записанного не нами, не должно доезжать до окна как есть: единица
     * означала бы полную яркость в тёмной комнате, ноль у Android — погашенный экран.
     */
    @Test
    fun `значение вне диапазона зажимается до окна, а не в окне`() {
        assertEquals(1f, screenBrightnessFor(Screen.Night, HostSettings(gameBrightness = 9f)))
        assertEquals(0.1f, screenBrightnessFor(Screen.Night, HostSettings(gameBrightness = 0f)))
        assertEquals(
            0.4f,
            screenBrightnessFor(Screen.Night, HostSettings(gameBrightness = Float.NaN)),
            "испорченное число возвращает умолчание, а не гасит экран",
        )
    }

    /**
     * Своя константа обязана совпадать с платформенной. Расхождение здесь не видно ни в диффе,
     * ни на экране: окно молча взяло бы «яркость 0», то есть погасло.
     */
    @Test
    fun `системная яркость — это то же число, что у платформы`() {
        assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE, SYSTEM_SCREEN_BRIGHTNESS)
    }

    /** Ползунок ходит по шагу в 5 %, и отметок у него столько, сколько помещается в диапазон. */
    @Test
    fun `отметки ползунка выведены из шага, а не написаны руками`() {
        assertEquals(17, GAME_BRIGHTNESS_STEPS)

        val values = (0..GAME_BRIGHTNESS_STEPS + 1).map { 0.1f + it * GAME_BRIGHTNESS_STEP }
        assertEquals(19, values.size)
        assertTrue(values.last() in 0.999f..1.001f, "последняя отметка ползунка не край диапазона")
        assertTrue(values.any { brightnessPercent(it) == 40 }, "умолчание недостижимо ползунком")
    }

    /** Настройка, которую нельзя назвать вслух, не настраивается, а угадывается. */
    @Test
    fun `яркость называется числом процентов`() {
        assertEquals(40, brightnessPercent(0.4f))
        assertEquals(10, brightnessPercent(0.1f))
        assertEquals(100, brightnessPercent(1f))
        assertEquals(45, brightnessPercent(0.44999998f), "шаг ползунка не попадает в точное число")
    }

    private companion object {
        const val APP_STATE = "app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt"
    }
}
