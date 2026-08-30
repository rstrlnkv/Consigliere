package me.strlnkv.mafia.app.setup

import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * Экран рассадки против макетов 04–04d — **словами макета, а не пересказом**.
 *
 * Проверка читает `screens.html` и сверяет с исходником экрана. Так написано потому, что
 * пересказанное требование живёт ровно до первой правки макета: строка «рассажено» простояла
 * в коде рядом с макетом, который просит «занято», и заметить это было нечем — обе редакции
 * читаются осмысленно, и снимок экрана врёт про обе одинаково.
 */
class SeatingScreenTest {

    private val root: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, SCREENS).isFile) dir = dir.parentFile
        dir ?: File(".")
    }

    private val mockups: String by lazy { File(root, SCREENS).readText() }

    private val source: String by lazy {
        File(root, "app/src/main/kotlin/me/strlnkv/mafia/app/setup/SeatingScreen.kt").readText()
    }

    /** Плита макета целиком: от её `<div class="plate" id="…">` до следующей плиты. */
    private fun plate(id: String): String {
        val from = mockups.indexOf("""<div class="plate" id="$id">""")
        assertTrue(from >= 0, "в $SCREENS не нашлась плита «$id» — проверка смотрит в пустоту")
        val to = mockups.indexOf("""<div class="plate""", from + 1).takeIf { it > from } ?: mockups.length
        return mockups.substring(from, to)
    }

    @Test
    fun `проверка правда видит макет и экран`() {
        assertTrue(mockups.length > 10_000, "макеты не прочитались")
        assertTrue("fun SeatingScreen(" in source, "не нашёлся SeatingScreen — проверять нечего")
    }

    /**
     * **Счётчик отвечает на «всех ли посадили», и слово у него макетное.** «Рассажено» —
     * причастие от действия, которое ведущий как раз и совершает, и потому читается как
     * отчёт о работе; «занято» отвечает про **места**, то есть про то, о чём спрашивают.
     */
    @Test
    fun `счётчик рассадки говорит словом макета`() {
        assertTrue(
            "занято <span class=\"mono\">5</span> из <span class=\"mono\">10</span>" in plate("rassadka"),
            "макет 04 перестал называть счётчик — сверьте слово руками",
        )
        assertTrue(
            """text = "занято ${'$'}{state.seatedCount} из ${'$'}{state.requiredCount}",""" in source,
            "экран называет счётчик не так, как макет 04",
        )
        assertTrue("рассажено " !in source, "«рассажено» вернулось в экран")
    }

    /**
     * **Кнопка называет, куда ведёт, а не то, что она следующая.** «Дальше» верно на любом
     * экране и потому не говорит ничего; за рассадкой стоит раздача ролей, и все четыре
     * плиты макета подписывают кнопку ею.
     */
    @Test
    fun `кнопка внизу рассадки названа макетом`() {
        for (id in listOf("rassadka", "table", "drag", "round")) {
            assertTrue(
                """<button class="b b-m b-full">Раздать роли</button>""" in plate(id),
                "макет «$id» перестал подписывать кнопку «Раздать роли»",
            )
        }
        assertTrue("""text = "Раздать роли",""" in source, "кнопка рассадки названа не по макету")
        assertTrue(""""Дальше"""" !in source, "«Дальше» вернулось на рассадку")
    }

    // ── Переключатель формы ──────────────────────────────────────────────────────

    /**
     * **Форма из ряда не пропадает.** Довод макета 04d написан про опции круглого стола:
     * выключены, а не спрятаны, иначе при возврате к длинному столу ведущий не найдёт, куда
     * они делись. Экран делал ту же ошибку ступенью выше — прятал весь ряд, когда несущая
     * форма оставалась одна, — и лечится она тем же: ряд стоит всегда, гаснут сегменты.
     */
    @Test
    fun `ряд форм не прячется, когда несущая форма остаётся одна`() {
        assertTrue(
            "Выключены, а не спрятаны" in plate("round"),
            "макет 04d перестал требовать выключать вместо прятать",
        )
        assertTrue(
            "state.tableShapes.size > 1" !in source,
            "ряд форм снова прячется по числу вариантов",
        )
        assertTrue(
            "options = TableShape.OFFERED.map" in source,
            "переключатель показывает не все формы, а подмножество",
        )
        assertTrue(
            "enabled = { it in state.tableShapes }" in source,
            "непроходящие формы перестали гаснуть — либо исчезли, либо стали нажимаемыми",
        )
    }

    /**
     * **Четыре формы в одну строку не встают ни на одном телефоне** — и это замер, а не
     * опасение. Самая длинная подпись «Только напротив» просит 139 dp вместе с полями пилюли,
     * все четыре с зазорами — 394, а внутри полей 24 dp на телефоне 360 остаётся 312.
     *
     * Меряется самая длинная строка, какую слот может показать, а не образец: набор подписей
     * тут конечный и известен целиком, так что «самая длинная» — не оценка.
     */
    @Test
    fun `четыре формы не помещаются в одну строку`() {
        assertDp(139.4f, pill("Только напротив"), "самая длинная подпись формы")
        assertDp(94.6f, pill("С торцами"))
        assertDp(80.3f, pill("Квадрат"))
        assertDp(56.0f, pill("Круг"))

        val row = TableShape.OFFERED.sumOf { pill(shapeTitle(it)).toDouble() } + 3 * GAP
        assertDp(394.3f, row.toFloat(), "четыре пилюли и три зазора")
        assertTrue(row > inner(360f), "замер обязан показать, что в 312 dp это не влезает")
        assertTrue(row > inner(427.6f), "не влезает и на телефоне владельца")
    }

    /**
     * Раз не помещается — ряд обязан **переноситься**, а не обрезаться с края. `Row` в этом
     * месте не ужимает и не переносит: он рисует за пределом и молчит.
     */
    @Test
    fun `ряд форм переносится, а не обрезается`() {
        val segmented = source.substringAfter("private fun <T> Segmented(")
        assertTrue(segmented.isNotEmpty(), "не нашёлся Segmented — проверка смотрит в пустоту")
        assertTrue("FlowRow(" in segmented.take(600), "ряд пилюль перестал переноситься")
    }

    /**
     * **Перенос лечит до конца.** Одной пилюли на строке хватает на самом узком телефоне
     * проекта (320 dp) даже при системном шрифте вдвое: 255 dp против 272. Иначе перенос был
     * бы отсрочкой, а не решением, и подпись всё равно уехала бы за край.
     */
    @Test
    fun `самая длинная подпись помещается в строку одна — даже при шрифте вдвое`() {
        assertDp(254.8f, pill("Только напротив", fontScale = 2f), "«Только напротив» при масштабе 2")
        assertTrue(
            pill("Только напротив", fontScale = 2f) < inner(320f),
            "самая длинная подпись не помещается даже одна — перенос ничего не решает",
        )
    }

    /** Ширина пилюли: подпись стилем `label` плюс поля по 12 dp с каждой стороны. */
    private fun pill(text: String, fontScale: Float = 1f): Float =
        TypeMetrics.width(text, MafiaType.label, fontScale).value + 2 * PILL_PAD

    /** Что остаётся ряду внутри полей экрана 24 dp. */
    private fun inner(screenWidth: Float): Float = screenWidth - 2 * SCREEN_PAD

    private fun assertDp(expected: Float, actual: Float, hint: String = "") {
        assertTrue(
            abs(expected - actual) < 0.1f,
            "$hint: ожидалось $expected dp, замер дал $actual",
        )
    }

    private companion object {
        const val SCREENS = "docs/design/screens.html"

        /** Поля пилюли (`ChoicePill.PAD`) и зазор между ними в `Segmented`. */
        const val PILL_PAD = 12f
        const val GAP = 8f

        /** Поля экрана — 24 dp, и переключатель формы стоит внутри них. */
        const val SCREEN_PAD = 24f
    }
}
