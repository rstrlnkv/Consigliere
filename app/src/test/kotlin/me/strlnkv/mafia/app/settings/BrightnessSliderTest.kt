package me.strlnkv.mafia.app.settings

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.GAME_BRIGHTNESS_STEPS

/**
 * Отметки ползунка яркости.
 *
 * Material рисует точку на каждый шаг **и на обе границы**: при семнадцати промежуточных
 * шагах это девятнадцать точек по 4 dp. На полосе шириной с экран они встают через два
 * десятка dp и читаются пунктиром, а не шкалой — и говорят ровно то, что уже сказано
 * числом справа от ползунка.
 *
 * Шаг при этом остаётся: ведущий получает круглые пять процентов, а не «где-то сорок два».
 * Убрана краска отметок, а не их шаг, и разводить эти две вещи приходится вслух, потому
 * что на экране они выглядят одним.
 */
class BrightnessSliderTest {

    /** Точек столько, сколько отметок плюс обе границы. Число названо, а не подразумевается. */
    @Test
    fun `точек на полосе было бы девятнадцать`() {
        assertEquals(17, GAME_BRIGHTNESS_STEPS, "шаг ползунка поменялся — пересчитай пунктир")
        assertEquals(19, GAME_BRIGHTNESS_STEPS + 2, "Material рисует обе границы вдобавок к шагам")
    }

    @Test
    fun `ползунок шагает по пяти процентам и не рисует отметок`() {
        val text = File(sourceRoot, "settings/SettingsScreen.kt").readText()
        val slider = text.substringAfter("Slider(", "").substringBefore("\n        )")

        assertTrue(slider.isNotEmpty(), "не найден ползунок яркости — проверка смотрит в пустоту")
        assertTrue(
            "steps = GAME_BRIGHTNESS_STEPS" in slider,
            "шаг ползунка пропал: убраны были отметки, а не круглые пять процентов",
        )
        // Взгляд назад по букве обязателен: «inactiveTickColor» кончается на «activeTickColor»,
        // и без него проверка проходила бы, пока жива хоть одна из двух красок. Найдено мутацией.
        for (tick in listOf("activeTickColor", "inactiveTickColor")) {
            assertTrue(
                Regex("""(?<![A-Za-z])$tick\s*=\s*Color\.Transparent""").containsMatchIn(slider),
                "$tick снова рисуется: девятнадцать точек вернулись на полосу",
            )
        }
    }

    private val sourceRoot: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, SOURCE_PATH).isDirectory) {
            dir = dir.parentFile
        }
        File(dir ?: File("."), SOURCE_PATH)
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }
}
