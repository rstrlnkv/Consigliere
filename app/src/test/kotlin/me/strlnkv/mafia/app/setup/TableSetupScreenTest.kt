package me.strlnkv.mafia.app.setup

import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.factionLabel
import me.strlnkv.mafia.app.common.mafiaButtonTextStyle
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId

/**
 * Состав стола против макета 03 — **словами и разметкой макета, а не пересказом**.
 *
 * Читается тот же `screens.html`, что и на рассадке, и по той же причине: пересказанное
 * требование живёт до первой правки макета, а обе редакции — «знак на строке» и «знак
 * в заголовке» — на скриншоте выглядят одинаково осмысленно.
 */
class TableSetupScreenTest {

    private val root: File = run {
        AppSourceTree.repoRoot()
    }

    private val mockups: String by lazy { File(root, SCREENS).readText() }

    private val source: String by lazy { File(root, SOURCE).readText() }

    /** Счётчик живёт в общем: его зовут два экрана. */
    private val stepperSource: String by lazy { File(root, STEPPER).readText() }

    // Task 19, Stage 3: a font-metric test measures the actual Russian resource, by key —
    // never a second, hand-typed copy of the word (the same shape SeatingScreenTest draws).
    private val resetToSuggestionLabel = AppSourceTree.russianString("setup_reset_to_suggestion")

    /** Плита макета целиком: от её `<div class="plate" id="…">` до следующей плиты. */
    private fun plate(id: String): String {
        val from = mockups.indexOf("""<div class="plate" id="$id">""")
        assertTrue(from >= 0, "в $SCREENS не нашлась плита «$id» — проверка смотрит в пустоту")
        val to = mockups.indexOf("""<div class="plate""", from + 1).takeIf { it > from } ?: mockups.length
        return mockups.substring(from, to)
    }

    /** Тело композабла: от объявления до следующего верхнеуровневого объявления. */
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
        assertTrue("fun TableSetupScreen(" in source, "не нашёлся TableSetupScreen — проверять нечего")
    }

    // ── Число игроков приходит с рассадки ────────────────────────────────────────

    /**
     * **Число игроков этот экран показывает, а не задаёт.** Партия начинается с людей:
     * ведущий сперва рассаживает тех, кто пришёл, и уже на них собирает состав ролей.
     * Степпера «Игроков» здесь поэтому нет — контрол стоит там, где кончается его власть,
     * а власть над числом мест кончилась на рассадке.
     *
     * Макет 03 просил ровно этого и до перестановки экранов: «Игроков **10**» стоит в нём
     * строкой текста рядом с «По умолчанию», а не парой знаков со счётом. Экран рисовал
     * степпер вопреки макету — и вместе с ним держал тот порядок, при котором ведущий обязан
     * назвать число игроков раньше, чем он их посчитал.
     */
    @Test
    fun `число игроков стоит строкой, а не счётчиком`() {
        val row = plate("stol").substringAfter("Игроков").substringBefore("</div>")
        assertTrue("mono" in row, "макет 03 перестал писать число игроков рядом со словом")
        assertTrue("stepper" !in row, "в макете 03 у числа игроков появился счётчик")

        assertTrue(
            "onPlayerCountChange" !in source,
            "число игроков снова правится на этом экране — а его назвала рассадка",
        )
        assertTrue(
            "MIN_PLAYER_COUNT" !in source && "MAX_PLAYER_COUNT" !in source,
            "границы стола вернулись сюда: их держит рассадка, там же, где заводят места",
        )
        assertTrue(
            """text = state.playerCount.toString(),""" in source,
            "экран перестал показывать число игроков вовсе",
        )
    }

    /**
     * **Кнопка называет, куда ведёт.** За составом стола стоит раздача ролей: подпись приехала
     * сюда с рассадки, которая теперь идёт первой. Макет 03 подписывает её «Дальше» — так же,
     * как макеты рассадки всё ещё обещают на ней раздачу ролей: оба описывают прежний порядок
     * экранов, и правит их владелец.
     */
    @Test
    fun `кнопка внизу состава стола называет, куда ведёт`() {
        assertTrue(
            "text = stringResource(R.string.setup_deal_roles)," in source,
            "состав стола перестал называть, куда ведёт",
        )
        assertTrue(""""Дальше"""" !in source, "«Дальше» верно на любом экране и потому не говорит ничего")
    }

    // ── Знак и счёт живут в заголовке фракции ────────────────────────────────────

    /**
     * **Макет держит знак и счёт в заголовке группы, а не в строке роли.** Ведущий собирает
     * стол по фракциям и следит за числом на фракцию; знак, повторённый в каждой из
     * шестнадцати строк, перестаёт называть и становится колонкой одинаковых фигур.
     *
     * Слово в заголовке берётся из [factionLabel], а не переписывается сюда: тест, повторивший
     * слово, стал бы той самой второй копией, из-за которой ряд однажды уже разъехался.
     */
    @Test
    fun `макет 03 ставит знак и счёт в заголовок фракции`() {
        val stol = plate("stol")

        val factionWords = testFactionWords()
        for ((faction, count) in listOf(Faction.BLACK to 3, Faction.RED to 7)) {
            assertTrue(
                "${factionLabel(faction, factionWords)} · $count" in stol,
                "макет 03 перестал писать в заголовке «${factionLabel(faction, factionWords)} · $count»",
            )
        }

        val heads = SECHEAD.findAll(stol).map { it.value }.toList()
        assertEquals(2, heads.size, "фракционных заголовков в плите 03 стало ${heads.size}")
        assertTrue(heads.all { "<svg" in it }, "заголовок фракции в макете 03 остался без знака")
    }

    /** **Строка роли в макете знака не несёт** — только название и счётчик. */
    @Test
    fun `макет 03 не ставит знак в строку роли`() {
        val rows = ROW.findAll(plate("stol")).map { it.value }.toList()
        assertTrue(rows.size >= 7, "строк ролей в плите 03 нашлось ${rows.size} — разбор сломался")

        val withGlyph = rows.filter { "<svg" in it }
        assertEquals(emptyList(), withGlyph, "макет 03 вернул знак в строку роли: $withGlyph")
    }

    /**
     * То же самое на экране: знак зовёт заголовок и **только** он.
     *
     * Проверяется исходный текст, потому что обратная правка — одна строка, и в диффе она
     * выглядит как «вернули фракцию туда, где её видно».
     *
     * Сам заголовок живёт теперь в общем (`common/FactionHeadline.kt`): его позвал второй
     * экран — доска, где та же группа отвечает на тот же вопрос уже в партии. Здесь остаётся
     * проверить, что состав стола зовёт его и не рисует знак сам.
     */
    @Test
    fun `знак фракции зовёт заголовок, а не строка роли`() {
        val headline = File(root, HEADLINE).readText()
        assertTrue("FactionGlyph(" in headline, "заголовок фракции перестал рисовать знак")
        assertTrue(
            """text = "${'$'}{factionLabel(faction, factionWords())} · ${'$'}count",""" in headline,
            "заголовок фракции перестал называть счёт — ведущий снова складывает столбец глазами",
        )
        assertTrue(
            "FactionGlyph(" !in body("private fun RoleCounterRow("),
            "знак фракции вернулся в строку роли: он повторяется вдоль экрана и там не называет",
        )
        assertEquals(
            0,
            Regex("FactionGlyph\\(").findAll(source).count(),
            "состав стола снова рисует знак фракции сам, минуя общий заголовок",
        )
        assertTrue("FactionHeadline(" in source, "состав стола перестал звать общий заголовок фракции")
    }

    /**
     * **Счёт — это состав, а не число ролей в каталоге.** Роль с нулём в заголовок не идёт,
     * роль, взятая четырежды, идёт четырьмя.
     */
    @Test
    fun `счёт фракции складывает состав, а не строки`() {
        val catalog = RoleCatalog.builtIn()
        val black = catalog.all.filter { it.faction == Faction.BLACK }
        assertTrue(black.size >= 3, "чёрных ролей в каталоге ${black.size} — проверять нечего")

        val roster = mapOf(black[0].id to 4, black[1].id to 1)

        assertEquals(5, factionCount(black, roster), "счёт заголовка не сложил состав")
        assertEquals(0, factionCount(black, emptyMap()), "пустой состав дал не ноль")
        assertEquals(
            0,
            factionCount(black, mapOf(RoleId("no-such-role") to 9)),
            "в счёт фракции попала роль не из неё",
        )
    }

    // ── Заголовок помещается в строку ────────────────────────────────────────────

    /**
     * **Меряется самая длинная строка, какую слот может показать**, а не образец с макета.
     *
     * Длиннее всех «Нейтралы»: слово из восьми знаков плюс счёт, а счёт этой группы ограничен
     * потолком счётчика (20 на роль) и числом нейтральных ролей каталога. Число берётся
     * оттуда же, а не вписывается сюда: каталог пополнится — вырастет и замер.
     */
    @Test
    fun `самый длинный заголовок фракции помещается в строку`() {
        val catalog = RoleCatalog.builtIn()
        val neutrals = catalog.all.count { it.faction == Faction.NEUTRAL }
        assertTrue(neutrals >= 1, "нейтральных ролей в каталоге нет — мерить нечего")

        val factionWords = testFactionWords()
        val longest = "${factionLabel(Faction.NEUTRAL, factionWords)} · ${neutrals * ROLE_COUNT_MAX}"
        assertTrue(
            longest.length >= Faction.entries.maxOf { factionLabel(it, factionWords).length },
            "самой длинной оказалась не эта строка — замер сравнивает не то",
        )

        assertDp(113.3f, headline(longest), "самый длинный заголовок")
        assertTrue(headline(longest) < inner(360f), "заголовок фракции не встал в строку на 360")
        assertTrue(
            headline(longest, fontScale = 2f) < inner(320f),
            "заголовок фракции не встал в строку на самом узком телефоне при шрифте вдвое",
        )
    }

    // ── Знак счётчика шириной с рисунок, а не с минимум Material ─────────────────

    /**
     * **`ButtonDefaults.MinWidth` у Material — 58 dp, и знак счётчика в него не упирается,
     * а растягивается.** Замер: «−» ступени XS просит 31.9 dp вместе с полями, то есть
     * без явной ширины кнопка выезжает почти вдвое шире собственного рисунка.
     *
     * Разница не в кнопке, а в строке роли: два знака и число отбирали у названия 60 dp,
     * которых у него на телефоне 360 нет.
     */
    @Test
    fun `знак счётчика уже минимума Material и потому задан явно`() {
        assertDp(31.9f, button("−"), "«−» ступени XS")
        assertDp(31.9f, button("+"), "«+» ступени XS")
        assertTrue(button("−") < MATERIAL_MIN_WIDTH, "замер обязан показать, что минимум Material шире")

        // Счётчик переехал в общее: его зовёт и настройка стола, и настройки ведущего
        // (длина речи). Проверка осталась здесь, потому что мерит она **строку роли** —
        // то, ради чего знаку и задана ширина.
        val stepper = stepperSource
        assertEquals(
            2,
            Regex("modifier = Modifier\\.width\\(STEP_SIGN\\),").findAll(stepper).count(),
            "у знаков счётчика снова не задана ширина — оба растянутся до 58 dp",
        )
        assertTrue(
            "private val STEP_SIGN = MafiaButtonSize.XS.height" in stepperSource,
            "ширина знака счётчика перестала браться с высоты ступени и стала вторым числом",
        )
    }

    /**
     * **А «По умолчанию» в этот минимум не упирается вовсе, и явная ширина ей только повредит.**
     *
     * Замер: подпись просит 102.5 dp, с полями ступени — 126.5, то есть вдвое больше минимума.
     * Утверждение стоит здесь затем, что «задать ширину всем кнопкам заодно» — правка на одну
     * строку, и она бы обрезала подпись при крупном системном шрифте, где та просит 229 dp.
     */
    @Test
    fun `подпись «По умолчанию» шире минимума Material и ширины не получает`() {
        assertDp(126.5f, button(resetToSuggestionLabel), "«По умолчанию» ступени XS")
        assertTrue(
            button(resetToSuggestionLabel) > MATERIAL_MIN_WIDTH,
            "минимум Material перестал быть безразличен этой кнопке",
        )
        assertDp(229.1f, button(resetToSuggestionLabel, fontScale = 2f), "она же при системном шрифте вдвое")

        val reset = source.substringAfter("text = stringResource(R.string.setup_reset_to_suggestion),").take(200)
        assertTrue(
            "Modifier.width(" !in reset,
            "«По умолчанию» получила жёсткую ширину — при крупном шрифте подпись обрежется",
        )
    }

    /** Ширина кнопки ступени XS: подпись её кеглем плюс поля по 12 dp с каждой стороны. */
    private fun button(text: String, fontScale: Float = 1f): Float =
        TypeMetrics.width(text, mafiaButtonTextStyle(MafiaButtonSize.XS, filled = false), fontScale).value +
            2 * MafiaButtonSize.XS.padding.value

    /** Ширина заголовка фракции: знак 10 dp, промежуток 8 и слово стилем `label`. */
    private fun headline(text: String, fontScale: Float = 1f): Float =
        GLYPH_FRAME + HEADLINE_GAP + TypeMetrics.width(text, MafiaType.label, fontScale).value

    /** Что остаётся строке внутри полей экрана 24 dp. */
    private fun inner(screenWidth: Float): Float = screenWidth - 2 * SCREEN_PAD

    private fun assertDp(expected: Float, actual: Float, hint: String = "") {
        assertTrue(abs(expected - actual) < 0.1f, "$hint: ожидалось $expected dp, замер дал $actual")
    }

    private companion object {
        const val SCREENS = "docs/design/screens.html"
        const val SOURCE = "app/src/main/kotlin/me/strlnkv/mafia/app/setup/TableSetupScreen.kt"
        const val STEPPER = "app/src/main/kotlin/me/strlnkv/mafia/app/common/Stepper.kt"
        const val HEADLINE = "app/src/main/kotlin/me/strlnkv/mafia/app/common/FactionHeadline.kt"

        /** Потолок счётчика роли в составе стола. */
        const val ROLE_COUNT_MAX = 20

        /** `ButtonDefaults.MinWidth` Material 3. Вписан числом: он не наш и меняться не должен. */
        const val MATERIAL_MIN_WIDTH = 58f

        /** `FACTION_GLYPH_FRAME` и `HEADLINE_GAP` экрана. */
        const val GLYPH_FRAME = 10f
        const val HEADLINE_GAP = 8f

        const val SCREEN_PAD = 24f

        val SECHEAD = Regex("""<div class="sechead"[^>]*>.*?</div>""", RegexOption.DOT_MATCHES_ALL)
        val ROW = Regex("""<div class="row">.*?<div class="stepper">.*?</div></div>""")
        val NEXT_DECLARATION = Regex("""\n(?:@Composable\n)?(?:private |internal )?(?:fun|val) """)
    }
}
