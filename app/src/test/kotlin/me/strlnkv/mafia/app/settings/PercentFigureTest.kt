package me.strlnkv.mafia.app.settings

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.theme.Golos
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * Провал между числом и знаком процента.
 *
 * Ширина неразрывного пробела — не вкусовщина и не «кажется, великовато»: в моноширинной
 * гарнитуре у него **ровно та же ширина, что у цифры**, потому что у всех знаков она одна.
 * Именно это и проверяется числом, а не глазами.
 *
 * Замер идёт по самим файлам шрифтов ([TypeMetrics]) — тем же двум, которыми набрано
 * приложение.
 */
class PercentFigureTest {

    /** Моноширинная ступень §3 и она же со знаком, отданным языковой гарнитуре. */
    private val figure = MafiaType.count
    private val sign = MafiaType.count.copy(fontFamily = Golos)

    @Test
    fun `в моноширине неразрывный пробел шириной с цифру`() {
        assertEquals(
            TypeMetrics.width("0", figure),
            TypeMetrics.width("\u00A0", figure),
            "у IBM Plex Mono ширина одна на все знаки — пробел занимает клетку цифры",
        )
    }

    @Test
    fun `знак процента набран языковой гарнитурой, число — моноширинной`() {
        val text = percentFigure(40)

        assertEquals("40\u00A0%", text.text, "неразрывный пробел перед процентом остаётся")

        val spans = text.spanStyles
        assertEquals(1, spans.size, "стиль меняется ровно один раз — на пробеле со знаком")
        assertEquals(2, spans[0].start, "цифры остаются моноширинными: колонка не пляшет под пальцем")
        assertEquals(4, spans[0].end)
        assertEquals(Golos, spans[0].item.fontFamily, "пробел и знак — не цифры, им табличная ширина не нужна")
    }

    /**
     * Тот самый провал, который видно на снимке, — числом.
     *
     * 13.2 dp против 5.6: пробел ужимается больше чем вдвое, и это ровно разница между
     * клеткой моноширинного знака и пробелом Golos на 22 sp.
     */
    @Test
    fun `пробел перед знаком ужимается больше чем вдвое`() {
        val was = TypeMetrics.width("\u00A0", figure)
        val now = TypeMetrics.width("\u00A0", sign)

        assertTrue(now < was / 2, "пробел был $was, стал $now — ужаться он обязан вдвое, не на волос")
    }

    /** Строка целиком от этого не растёт: знак в Golos шире, пробел уже, итог короче. */
    @Test
    fun `надпись целиком не стала длиннее`() {
        val was = TypeMetrics.width("100\u00A0%", figure)
        val now = TypeMetrics.width("100", figure) + TypeMetrics.width("\u00A0%", sign)

        assertTrue(now < was, "было $was, стало $now")
    }

    /**
     * Экран обязан звать [percentFigure], а не собирать строку заново: разница между
     * одной гарнитурой и двумя живёт в вызове, и на неподвижном снимке её видно только
     * тем, кто знает, куда смотреть.
     */
    @Test
    fun `экран настроек не собирает число процентов сам`() {
        val text = File(sourceRoot, "settings/SettingsScreen.kt").readText()

        assertTrue(text.isNotEmpty(), "не найден экран настроек — проверка смотрит в пустоту")
        assertTrue("percentFigure(" in text, "экран собирает надпись мимо `percentFigure`")
        assertTrue(
            !Regex("""\{brightnessPercent\([a-z]+\)}\\u00A0""").containsMatchIn(text),
            "надпись снова набрана одной моноширинной строкой",
        )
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
