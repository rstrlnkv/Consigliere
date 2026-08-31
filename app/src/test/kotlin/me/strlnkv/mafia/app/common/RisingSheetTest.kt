package me.strlnkv.mafia.app.common

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * Лист, поднимающийся снизу: чем он отличается от экрана и почему это видно только в коде.
 *
 * Доска подменяла мастера ночи целиком — открыв её, ведущий терял из виду то, куда вернётся.
 * Теперь она слой: приезжает снизу, оставляет полоску экрана над собой и уезжает обратно.
 * Разница между «подменил» и «лёг поверх» на неподвижном кадре не видна ничем.
 */
class RisingSheetTest {

    private val sheet: String by lazy { code(AppSourceTree.file(SHEET)) }

    @Test
    fun `the test is actually looking at the sheet`() {
        assertTrue("fun BoxScope.RisingSheet" in sheet, "лист не нашёлся — проверка смотрит в пустоту")
    }

    // ── Слой, а не экран ────────────────────────────────────────────────────────

    /**
     * **Полоска экрана над листом — ответ на «куда я вернусь».** Лист во всю высоту ничем
     * не отличался бы от смены экрана, кроме движения, а движение кончается за 212 мс.
     */
    @Test
    fun `над листом остаётся видна полоска экрана`() {
        assertTrue("peek" in sheet, "у листа больше нет полоски: он снова подменяет экран целиком")
        assertTrue(
            "padding(top = topInset + peek)" in sheet,
            "полоска отсчитывается не от полос системы: съеденная часами, она ничего не показывает:\n$sheet",
        )
    }

    /**
     * Подложка закрывает лист касанием: полоска над ним — самая близкая к большому пальцу
     * цель, когда лист уже не нужен.
     */
    @Test
    fun `касание мимо листа его закрывает`() {
        assertTrue("onClick = onDismiss" in sheet, "подложка перестала закрывать лист")
        assertTrue("indication = null" in sheet, "подложка отвечает рябью — она не кнопка, а край листа")
    }

    // ── Поверхность ─────────────────────────────────────────────────────────────

    /**
     * **Фон доходит до нижнего края экрана, отступает содержимое.** Тот же довод, что у §7б
     * на верхнем крае: лист, отступивший вместе с фоном, оставляет под собой полосу `ground`.
     */
    @Test
    fun `лист не отступает вместе с фоном`() {
        val background = sheet.indexOf(".background(colors.raised)")
        assertTrue(background >= 0, "у листа больше нет поверхности")
        assertTrue(
            ".safeDrawingPadding()" !in sheet,
            "лист отступает по всем полосам — его фон перестанет доходить до нижнего края",
        )
    }

    /** Нижних скруглений нет: там край экрана, и скруглить его значит показать под листом фон. */
    @Test
    fun `скруглены только верхние углы`() {
        assertTrue("topStart = 16.dp, topEnd = 16.dp" in sheet, "скругление листа изменилось")
        assertTrue("bottomStart" !in sheet && "bottomEnd" !in sheet, "низ листа скруглён — под ним покажется фон")
    }

    // ── Движение ────────────────────────────────────────────────────────────────

    /**
     * **Положение и прозрачность едут разными пружинами.** Так устроена сама схема
     * `MotionScheme.expressive()`: подложка гаснет эффектной, лист едет пространственной.
     * Одна пружина на оба дала бы либо подложку, гаснущую полсекунды, либо лист, приехавший
     * за время моргания, — и второе уже случилось: 212 мс на весь экран читались срезом,
     * а не приездом.
     *
     * Перелёт здесь законен и назван в `MotionTest`: правило про его запрет написано
     * о движении, которого ведущий не звал, а доску он вызывает пальцем.
     */
    @Test
    fun `лист едет пространственной пружиной, подложка — эффектной`() {
        val used = Regex("MafiaSpring\\.(\\w+)").findAll(sheet).map { it.groupValues[1] }.distinct().toList()

        assertEquals(
            listOf("DEFAULT_EFFECTS", "DEFAULT_SPATIAL"),
            used.sorted(),
            "пружины листа изменились: $used",
        )
        assertTrue(
            "val slide = motionSpec<IntOffset>(MafiaSpring.DEFAULT_SPATIAL)" in sheet,
            "лист поехал не пространственной пружиной — самое длинное движение приложения " +
                "снова встанет за время моргания",
        )
        assertTrue(
            "val fade = motionSpec<Float>(MafiaSpring.DEFAULT_EFFECTS)" in sheet,
            "подложка гаснет пространственной пружиной — полсекунды на прозрачность",
        )
        assertTrue(
            "motionSpec" in sheet,
            "пружину зовут мимо ворот `motionSpec` — при выключенных анимациях лист всё равно поедет",
        )
    }

    /** При выключенных анимациях лист появляется на месте: расстояние сдвига обнуляется. */
    @Test
    fun `при выключенных анимациях лист не едет`() {
        assertTrue(
            "if (reduced) 0 else it" in sheet,
            "лист едет через весь экран и при выключенных анимациях — это самое длинное " +
                "движение приложения:\n$sheet",
        )
    }

    private fun code(file: File): String = file.readText()
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
        .lines()
        .joinToString("\n") { it.substringBefore("//") }

    private companion object {
        const val SHEET = "app/src/main/kotlin/me/strlnkv/mafia/app/common/RisingSheet.kt"
    }
}
