package me.strlnkv.mafia.app.roles

import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.factionLabel
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics
import me.strlnkv.mafia.engine.Faction

/**
 * Редактор ролей против макета 16 — по разметке макета, а не по пересказу.
 *
 * **Слова макета сюда не переносятся.** Пилюли фракции он подписывает «Красные · Чёрные ·
 * Нейтрал» — тем самым единственным числом, из-за которого ряд однажды уже разъехался
 * и которое `FactionLabelTest` запрещает. Макет — источник правды по устройству экрана,
 * а не по словарю; словарь один, и он в `FactionText.kt`.
 */
class RoleEditorScreenTest {

    private val root: File = run {
        AppSourceTree.repoRoot()
    }

    private val mockups: String by lazy { File(root, SCREENS).readText() }

    private val source: String by lazy { File(root, SOURCE).readText() }

    private val pillSource: String by lazy { File(root, PILL).readText() }

    private fun plate(id: String): String {
        val from = mockups.indexOf("""<div class="plate" id="$id">""")
        assertTrue(from >= 0, "в $SCREENS не нашлась плита «$id» — проверка смотрит в пустоту")
        val to = mockups.indexOf("""<div class="plate""", from + 1).takeIf { it > from } ?: mockups.length
        return mockups.substring(from, to)
    }

    private fun body(declaration: String): String {
        val from = source.indexOf(declaration)
        assertTrue(from >= 0, "в экране не нашлось «$declaration» — проверка смотрит в пустоту")
        val rest = source.substring(from + declaration.length)
        val to = NEXT_DECLARATION.find(rest)?.range?.first ?: rest.length
        return rest.substring(0, to)
    }

    @Test
    fun `проверка правда видит макет и экран`() {
        assertTrue(mockups.length > 10_000, "макеты не прочитались")
        assertTrue("fun RoleEditorScreen(" in source, "не нашёлся RoleEditorScreen — проверять нечего")
    }

    // ── Фракция выбирается пилюлями со знаком ────────────────────────────────────

    /**
     * **Довод макета написан прямым текстом, и он не про красоту.** Редактор — одна из трёх
     * поверхностей, где знак роли учат (`ARCHITECTURE.md § Where a role sign may stand`), и выбор фракции примитивом показывает, из чего
     * знак собирается: примитив от фракции, модификатор от способности.
     */
    @Test
    fun `макет 16 выбирает фракцию пилюлями со знаком`() {
        val redaktor = plate("redaktor")

        assertTrue(
            "Фракция выбирается пилюлями со знаком" in redaktor,
            "макет 16 перестал требовать пилюли со знаком — сверьте довод руками",
        )

        val pills = PILL_TAG.findAll(redaktor).map { it.value }.toList()
        assertEquals(
            Faction.entries.size,
            pills.size,
            "пилюль фракции в макете 16 стало ${pills.size}",
        )
        assertTrue(pills.all { "<svg" in it }, "пилюля фракции в макете 16 осталась без знака")
    }

    /**
     * То же самое на экране. Проверяется, что выбор фракции идёт **через общую пилюлю
     * и общий примитив**: своя пилюля разошлась бы с чужой молча, а свой примитив
     * разошёлся бы с общим (`ARCHITECTURE.md § Primitives are equalised by emitted light`) — фигура в приложении одна.
     */
    @Test
    fun `фракция выбирается общей пилюлей и общим примитивом`() {
        val choice = body("private fun FactionChoice(")

        assertTrue("ChoicePill(" in choice, "выбор фракции перестал быть пилюлей")
        assertTrue("FactionGlyph(" in choice, "пилюля фракции осталась без примитива")
        assertTrue(
            "factionLabel(faction, factionWords)" in choice,
            "пилюля фракции перестала брать слово из общего словаря",
        )
        assertTrue(
            "Faction.entries" in choice,
            "порядок фракций выписан рядом — это копия порядка, а не сам порядок",
        )
    }

    /**
     * **Радио-точка на выбор фракции не возвращается.** Правка обратно — одна строка,
     * и в диффе она выглядит как «привели к остальным полям формы».
     *
     * Общий `Choices` с точками при этом остаётся: у «Особенности» и полей способности свой
     * разговор с макетом, и он здесь не решается.
     */
    @Test
    fun `выбор фракции больше не радио-точка`() {
        val choice = body("private fun FactionChoice(")

        assertTrue("CircleShape" !in choice, "точка радиокнопки вернулась в выбор фракции")
        assertTrue(
            """Choices(
            label = "Фракция",""" !in source,
            "фракция снова выбирается общим списком с точками",
        )
        assertTrue(
            "private fun <T> Choices(" in source,
            "общий выбор из нескольких исчез — проверка сравнивает не то",
        )
    }

    /**
     * **Слот знака заведён в самой пилюле, а не рядом с ней**, и пилюль в приложении
     * по-прежнему одна.
     */
    @Test
    fun `знак живёт слотом общей пилюли`() {
        assertTrue(
            "leading: (@Composable () -> Unit)? = null," in pillSource,
            "у пилюли пропал слот знака",
        )
        assertTrue(
            "fun ChoicePill(" in pillSource,
            "не нашлась сама пилюля — проверка смотрит в пустоту",
        )
        val copies = sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { "fun ChoicePill(" in it.readText() }
            .map { it.name }
            .toList()
        assertEquals(listOf("ChoicePill.kt"), copies, "пилюля завелась второй копией: $copies")
    }

    // ── Ряд пилюль переносится, потому что не помещается ─────────────────────────

    /**
     * **Три пилюли фракции в одну строку не встают** — и это замер, а не опасение.
     *
     * Считается самая длинная строка, какую слот может показать: набор здесь конечный
     * и известен целиком — три значения `Faction`, — так что «самая длинная» не оценка.
     * Знак в пилюлю входит своей рамкой 10 dp и промежутком 7; от системного шрифта он
     * не растёт, и в замер поэтому входит постоянной.
     */
    @Test
    fun `три пилюли фракции не помещаются в одну строку`() {
        assertDp(100.4f, pill(Faction.RED))
        assertDp(92.7f, pill(Faction.BLACK))
        assertDp(108.5f, pill(Faction.NEUTRAL), "самая длинная пилюля фракции")

        val row = Faction.entries.sumOf { pill(it).toDouble() } + (Faction.entries.size - 1) * GAP
        assertDp(317.7f, row.toFloat(), "три пилюли и два зазора")
        assertTrue(row > inner(360f), "замер обязан показать, что в 312 dp это не влезает")
    }

    /** Раз не помещается — ряд обязан **переноситься**, а не обрезаться с края. */
    @Test
    fun `ряд пилюль фракции переносится, а не обрезается`() {
        assertTrue(
            "FlowRow(" in body("private fun FactionChoice("),
            "ряд пилюль фракции перестал переноситься",
        )
    }

    /**
     * **Перенос лечит до конца.** Самая длинная пилюля помещается в строку одна на самом
     * узком телефоне проекта (320 dp) даже при системном шрифте вдвое — иначе перенос был бы
     * отсрочкой, а подпись всё равно уехала бы за край.
     */
    @Test
    fun `самая длинная пилюля фракции помещается в строку одна при шрифте вдвое`() {
        assertDp(176.0f, pill(Faction.NEUTRAL, fontScale = 2f), "«Нейтралы» при масштабе 2")
        assertTrue(
            pill(Faction.NEUTRAL, fontScale = 2f) < inner(320f),
            "самая длинная пилюля не помещается даже одна — перенос ничего не решает",
        )
    }

    /** Ширина пилюли фракции: знак, промежуток, подпись стилем `label` и поля по 12 dp. */
    private fun pill(faction: Faction, fontScale: Float = 1f): Float =
        GLYPH_FRAME + GLYPH_GAP +
            TypeMetrics.width(factionLabel(faction, testFactionWords()), MafiaType.label, fontScale).value +
            2 * PILL_PAD

    private fun inner(screenWidth: Float): Float = screenWidth - 2 * SCREEN_PAD

    private fun assertDp(expected: Float, actual: Float, hint: String = "") {
        assertTrue(abs(expected - actual) < 0.1f, "$hint: ожидалось $expected dp, замер дал $actual")
    }

    /**
     * **Группы способности свёрнуты до строки со значением.**
     *
     * Раскрытыми были все шесть сразу, и форма роли шла в три экрана: у «Что делает» пять
     * вариантов по 48 dp, у «Кого выбирает» три — 260 dp на группу, которая отвечает одним
     * словом. Ведущий при этом читал сверху вниз **невыбранное**.
     *
     * Проверка считает по замеру, а не по мнению: свёрнутые шесть групп обязаны помещаться
     * на один экран самого узкого телефона проекта, раскрытые шесть — нет. Разойдись это,
     * и довод за свёртку пропал бы вместе с числом.
     */
    @Test
    fun `свёрнутая форма способности помещается на экран`() {
        val группы = listOf(5, 2, 3, 2, 2, 2) // «Что делает», «Что показывает», «Кого выбирает», …
        val свёрнутая = группы.size * (SLOT + GROUP_GAP)
        val раскрытая = свёрнутая + группы.sumOf { it * SLOT }

        assertTrue(свёрнутая <= SHORT_SCREEN, "свёрнутая форма просит $свёрнутая при $SHORT_SCREEN")
        assertTrue(раскрытая > SHORT_SCREEN * 2, "раскрытая форма перестала быть длинной — довод за свёртку пропал")
    }

    /** Свёртка живёт в самом `Choices`: второй такой же группы в форме нет. */
    @Test
    fun `выбор свёрнут и закрывается ответом`() {
        val выбор = source.substringAfter("private fun <T> Choices(").substringBefore("\n}")

        assertTrue("var open by remember" in выбор, "группа перестала сворачиваться")
        assertTrue("if (open) {" in выбор, "варианты рисуются мимо состояния группы")
        assertTrue("open = false" in выбор, "выбор перестал закрывать группу")
    }


    /** Рост строки-цели касания и зазор между группами — из тех же чисел, что в форме. */
    private val SLOT = 48
    private val GROUP_GAP = 12

    /** Полезная высота самого узкого телефона проекта за вычетом полей и шапки формы. */
    private val SHORT_SCREEN = 480 - 24 * 2 - 56

    private val sourceRoot: File = File(root, SOURCE_PATH)

    private companion object {
        const val SCREENS = "docs/design/screens.html"
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"
        const val SOURCE = "$SOURCE_PATH/roles/RoleEditorScreen.kt"
        const val PILL = "$SOURCE_PATH/common/ChoicePill.kt"

        /** `FACTION_GLYPH_FRAME` и `GLYPH_GAP` пилюли. */
        const val GLYPH_FRAME = 10f
        const val GLYPH_GAP = 7f

        /** Поля пилюли (`ChoicePill.PAD`) и зазор между ними. */
        const val PILL_PAD = 12f
        const val GAP = 8f

        const val SCREEN_PAD = 24f

        val PILL_TAG = Regex("""<span class="pill"[^>]*>.*?</span>\s*$""", RegexOption.MULTILINE)
        val NEXT_DECLARATION = Regex("""\n(?:@Composable\n)?(?:private |internal )?(?:fun|val) """)
    }
}