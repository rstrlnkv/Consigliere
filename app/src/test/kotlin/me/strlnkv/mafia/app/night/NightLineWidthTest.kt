package me.strlnkv.mafia.app.night

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.GameTypeScale
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.theme.MafiaPalette
import me.strlnkv.mafia.app.theme.TypeMetrics
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.Priority
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TargetRule

/**
 * **Закреплённая строка меряется по обеим осям, а не по одной.**
 *
 * Слоты шапки мастера ночи мерились по высоте с самого начала, и мерились честно — настоящим
 * `TextMeasurer`, а не кеглем, умноженным на масштаб. По ширине не мерилось ничего: строка
 * рисовалась `maxLines = 1` с обрезкой по умолчанию, то есть «сколько тут будет строк»
 * подразумевалось единицей. Подразумеваемая единица — это и есть молчаливая обрезка,
 * запрещённая прямо ([[the-game-screens-on-any-phone#Nothing is clipped in silence]]).
 *
 * Числа здесь сняты с самих файлов шрифтов ([TypeMetrics]), тем же двум гарнитурам, которыми
 * приложение и набрано, и с трекингом ступени: у `label` он +2 %, и на подписи из тридцати
 * знаков это восемь dp — ровно та величина, на которой строка либо влезает в 320 dp, либо нет.
 *
 * Экран приёмки — **320 dp**: 272 dp под строку после полей 24. Масштабы 1.0 и 1.5 — края
 * шкалы, на которых слот и принимается ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]).
 */
class NightLineWidthTest {

    // Task 19, Stage 3: nightCopy needs AbilityWords and NightWords, neither of which has a
    // Context — read from values-ru/ by key, the same shape ClubRecordTest already
    // draws.
    private val words = testNightWords()
    private val factionWords = testFactionWords()

    private fun nightCopy(prompt: NightPrompt, catalog: RoleCatalog, gameId: String, night: Int) =
        nightCopy(prompt, catalog, gameId, night, testAbilityWords(), words, factionWords)

    /**
     * Самая длинная подпись ночи приходит от **самодельной роли**: редактор ролей отдан
     * ведущему, и «Прикрывает · один раз за партию» он собирает двумя касаниями из готовых
     * значений. Слот обязан держать то, что ведущий в нём напишет, — либо приложение скажет,
     * что не держит.
     */
    private val keeper = Role(
        id = RoleId("keeper"),
        name = "Хранитель",
        faction = Faction.RED,
        abilities = listOf(
            Ability(
                action = ActionKind.PROTECT_VOTE,
                target = TargetRule.NOT_SELF,
                cadence = Cadence.ONCE_PER_GAME,
                actor = Actor.SOLO,
                priority = Priority.PROTECT,
            ),
        ),
        passive = Passive.NONE,
        wakeOrder = 62,
        builtIn = false,
    )

    private val catalog = RoleCatalog.builtIn().withCustom(listOf(keeper))
    private val colors = MafiaPalette

    /** Экран приёмки и то, что от него достаётся строке: поля 24 с обеих сторон. */
    private val room = 320.dp - NightRhythm.SIDE_PAD * 2

    /**
     * Стол на десять: коробочный состав плюс адвокат, который приносит самый длинный вопрос
     * ночи. Роли берутся настоящие — набор строк собирает `nightSteps` по составу, и стол,
     * выписанный ради удобства, проверял бы удобство.
     */
    private val players = listOf(
        BuiltInRoles.DON,
        BuiltInRoles.MAFIA,
        BuiltInRoles.MAFIA,
        BuiltInRoles.SHERIFF,
        BuiltInRoles.DOCTOR,
        BuiltInRoles.DEFENDER,
        BuiltInRoles.MANIAC,
        BuiltInRoles.CIVILIAN,
        BuiltInRoles.CIVILIAN,
        keeper.id,
    ).mapIndexed { index, roleId -> PlayerState(SeatNo(index + 1), "Игрок", roleId = roleId) }

    private val prompts = nightSteps(catalog, players)

    // ── Подпись действия: числа замера ───────────────────────────────────────────

    /**
     * Сама находка. «Прикрывает · один раз за партию» — самая длинная подпись ночи, и приходит
     * она от самодельной роли: 228.7 dp при доступных 272.
     *
     * На 320 dp при масштабе 1.0 она в строку встаёт, при 1.5 — нет. Именно поэтому дефект
     * и был тихим: на нарисованных 360 dp его не видно вовсе.
     */
    @Test
    fun `подпись действия влезает в строку при 1_0 и не влезает при 1_5`() {
        assertDp(228.7f, widestAction(GameTypeScale.FULL, 1f), "обычная шкала, масштаб 1.0")
        assertDp(343.1f, widestAction(GameTypeScale.FULL, 1.5f), "обычная шкала, масштаб 1.5")
        assertDp(211.1f, widestAction(GameTypeScale.COMPACT, 1f), "компактная шкала, масштаб 1.0")
        assertDp(316.7f, widestAction(GameTypeScale.COMPACT, 1.5f), "компактная шкала, масштаб 1.5")

        for (scale in GameTypeScale.entries) {
            assertTrue(widestAction(scale, 1f) <= room, "$scale: на 1.0 подпись обязана вставать в строку")
            assertTrue(
                widestAction(scale, 1.5f) > room,
                "$scale: на 1.5 подпись в $room не влезает — и резать её молча нельзя",
            )
        }
    }

    /**
     * **Соседние строки больны тем же, и двое из них — уже при масштабе 1.0.**
     *
     * Реплика: «Действий этой ночью нет» просит 441 dp на обычной шкале — больше, чем даёт
     * даже нарисованный экран в 360 dp (312 под строку). Самый длинный вопрос стоит в конце
     * каждой ночи. Ни одна из них не влезала в строку никогда, ни на каком экране и ни при
     * каком масштабе.
     *
     * Тест не требует, чтобы они влезли: **он требует, чтобы про них знал замер.** Слоту
     * реплики отведено два ряда ([[the-game-screens-on-any-phone#A pinned slot reserves the most it will ever show]]), и второй ряд свободен ровно там, где глагола нет; вопрос
     * получает столько рядов, сколько просит самый высокий из шагов.
     */
    @Test
    fun `реплика и вопрос не влезают в строку и при масштабе 1_0`() {
        assertDp(441.3f, widest(cues(), GameTypeScale.FULL.cue, 1f), "«Действий этой ночью нет»")
        assertTrue(
            widest(questions(), GameTypeScale.FULL.question, 1f) > 312.dp,
            "самый длинный вопрос ночи вдруг стал влезать в строку — слот можно пересчитать",
        )

        assertTrue(widest(cues(), GameTypeScale.FULL.cue, 1f) > 360.dp - NightRhythm.SIDE_PAD * 2)
        assertTrue(widest(questions(), GameTypeScale.FULL.question, 1f) > 360.dp - NightRhythm.SIDE_PAD * 2)
    }

    // ── Монотонность ─────────────────────────────────────────────────────────────

    /**
     * **Проверка против починки, подогнанной под один случай.** Ширина строки обязана расти
     * с масштабом и с кеглем ступени, и расти у всех трёх строк одинаково — иначе «влезает»
     * становится свойством одной подобранной строки, а не свойством расчёта.
     *
     * Шаги масштаба взяты те же, на которых принимается слот ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]).
     */
    @Test
    fun `ширина растёт с масштабом и со ступенью, а не только у подобранной строки`() {
        val scales = listOf(1f, 1.15f, 1.3f, 1.5f)

        for ((name, lines, style) in measured) {
            val widths = scales.map { widest(lines, style(GameTypeScale.FULL), it) }
            assertEquals(
                widths.sortedBy { it.value },
                widths,
                "$name: ширина обязана расти с масштабом, а вышло $widths",
            )
            for (fontScale in scales) {
                assertTrue(
                    widest(lines, style(GameTypeScale.COMPACT), fontScale) <
                        widest(lines, style(GameTypeScale.FULL), fontScale),
                    "$name: компактная ступень обязана быть уже обычной на $fontScale",
                )
            }
        }
    }

    /**
     * И обратная сторона той же монотонности: **длинная строка не может просить меньше
     * короткой.** Проверка ловит замер, потерявший часть строки, — например тот, что мерил
     * бы у подписи только первое слово, а хвост считал бы нулём.
     */
    @Test
    fun `хвост подписи прибавляет к ширине, а не пропадает из замера`() {
        for (scale in GameTypeScale.entries) {
            for (fontScale in listOf(1f, 1.5f)) {
                val lines = actionLines()
                val head = lines.first { it.text == "Стреляет" || it.text.startsWith("Стреляет ·") }
                val bare = TypeMetrics.width("Стреляет", scale.label, fontScale)
                assertTrue(
                    width(head, scale.label, fontScale) > bare,
                    "$scale × $fontScale: подпись с хвостом обязана быть шире одного глагола",
                )
            }
        }
    }

    // ── Замер доходит до слота ───────────────────────────────────────────────────

    /**
     * **Ритм задаёт пол, замер — рост.** Строка, вставшая в два ряда, обязана получить два
     * ряда слота: иначе замер посчитан и выброшен, а на экране всё та же обрезка.
     *
     * Проверяется мутацией: вернуть любому из трёх слотов нарисованное число вместо
     * `maxOf(нарисованное, замер)` обязано уронить именно этот тест.
     */
    @Test
    fun `слот растёт за замером и никогда не садится ниже нарисованного`() {
        val grown = listOf(
            "реплика" to { rows: NightRhythm.SlotRows -> rows.cueTwoRows },
            "реплика без глагола" to { rows: NightRhythm.SlotRows -> rows.cueOneRow },
            "подпись действия" to { rows: NightRhythm.SlotRows -> rows.actionSlot },
            "вопрос" to { rows: NightRhythm.SlotRows -> rows.questionSlot },
        )
        val huge = 200.dp
        val tiny = 2.dp

        for ((name, slot) in grown) {
            assertEquals(huge, slot(measuredAs(huge)), "$name: замер выше пола — слот обязан вырасти")
            assertEquals(
                slot(NightRhythm.SlotRows()),
                slot(measuredAs(tiny)),
                "$name: замер ниже пола ритм не опускает",
            )
        }
    }

    /**
     * Та же монотонность, но по всей шкале замера: слот не вправе уменьшиться от того, что
     * строке понадобилось больше. Проверка ловит починку, подогнанную под один случай, —
     * например пол, посчитанный вычитанием, который на соседнем значении уходит вниз.
     */
    @Test
    fun `слот не уменьшается, когда замер растёт`() {
        val measures = listOf(2.dp, 16.dp, 18.dp, 26.dp, 40.dp, 76.dp, 120.dp, 200.dp)
        val slots = listOf<Pair<String, (NightRhythm.SlotRows) -> Dp>>(
            "реплика" to { it.cueTwoRows },
            "реплика без глагола" to { it.cueOneRow },
            "подпись действия" to { it.actionSlot },
            "вопрос" to { it.questionSlot },
        )

        for (scale in GameTypeScale.entries) {
            for ((name, slot) in slots) {
                val grown = measures.map { slot(measuredAs(it, scale)) }
                assertEquals(
                    grown.sortedBy { it.value },
                    grown,
                    "$name на $scale: слот поехал вниз при растущем замере — $grown",
                )
            }
        }
    }

    /** Все четыре величины замера разом: слот берут по одной, а меняются они вместе. */
    private fun measuredAs(measured: Dp, scale: GameTypeScale = GameTypeScale.FULL) =
        NightRhythm.SlotRows(
            scale = scale,
            cueRow = measured,
            action = measured,
            question = measured,
            cue = measured,
            cueNoVerb = measured,
        )

    // ── Замер стоит в самом экране, а не только здесь ────────────────────────────

    /**
     * Числа выше меряет тест, а раскладку строит экран. Утверждение потеряет силу молча,
     * если экран вернётся к образцу ряда: замер по ширине виден только тем, что в него
     * передана ширина и настоящий текст шага.
     */
    @Test
    fun `экран меряет строки на своей ширине, а не образец ряда`() {
        val body = source("night/NightScreen.kt").readText()
            .lineSequence().map { it.substringBefore("//") }.joinToString("\n")

        assertTrue("val room = width - NightRhythm.SIDE_PAD * 2" in body, "ширина строки — это ширина за полями")
        assertTrue("nightSteps(catalog, players)" in body, "меряется набор шагов этой ночи, а не образец")
    }

    // ── Замер ────────────────────────────────────────────────────────────────────

    private val measured: List<Triple<String, List<AnnotatedString>, (GameTypeScale) -> TextStyle>> = listOf(
        Triple("реплика", cues(), { scale: GameTypeScale -> scale.cue }),
        Triple("подпись действия", actionLines(), { scale: GameTypeScale -> scale.label }),
        Triple("вопрос", questions(), { scale: GameTypeScale -> scale.question }),
    )

    private fun cues(): List<AnnotatedString> =
        prompts.flatMap { prompt ->
            val copy = nightCopy(prompt, catalog, gameId = "тест", night = 1)
            listOfNotNull(copy.wakeVerb, copy.who).map(::AnnotatedString)
        }.distinctBy { it.text }

    private fun actionLines(): List<AnnotatedString> =
        prompts.mapNotNull { actionLine(nightCopy(it, catalog, gameId = "тест", night = 1), colors) }.distinctBy { it.text }

    private fun questions(): List<AnnotatedString> =
        prompts.map { prompt ->
            val copy = nightCopy(prompt, catalog, gameId = "тест", night = 1)
            AnnotatedString(checkAnswer(prompt, copy, catalog, words, factionWords)?.text ?: copy.question)
        }.distinctBy { it.text }

    private fun widestAction(scale: GameTypeScale, fontScale: Float): Dp =
        widest(actionLines(), scale.label, fontScale)

    private fun widest(lines: List<AnnotatedString>, style: TextStyle, fontScale: Float): Dp =
        lines.maxOf { width(it, style, fontScale).value }.dp

    /**
     * Ширина строки, набранной **не одним начертанием**: подпись действия — это «Проверяет»
     * полужирным и «· один раз за партию» тише, и каждый кусок надо мерить своим весом.
     * Мерить её целиком одним весом значило бы проверить строку, которой на экране нет.
     */
    private fun width(line: AnnotatedString, base: TextStyle, fontScale: Float): Dp {
        if (line.spanStyles.isEmpty()) return TypeMetrics.width(line.text, base, fontScale)
        assertEquals(
            line.text.length,
            line.spanStyles.sumOf { it.end - it.start },
            "куски строки обязаны покрывать её целиком, иначе замер теряет хвост: ${line.text}",
        )
        return line.spanStyles.fold(0.dp) { total, part ->
            total + TypeMetrics.width(
                line.text.substring(part.start, part.end),
                base.copy(fontWeight = part.item.fontWeight ?: base.fontWeight),
                fontScale,
            )
        }
    }

    /** Десятая доля dp: числа сняты с файла шрифта, а не выписаны из макета. */
    private fun assertDp(expected: Float, actual: Dp, what: String) {
        assertTrue(
            abs(actual.value - expected) < 0.1f,
            "$what: ожидалось $expected dp, намерено ${actual.value} dp",
        )
    }

    private fun source(path: String): File = File(sourceRoot, path).also {
        assertTrue(it.isFile, "не найден ${it.path} — проверка смотрит в пустоту")
    }

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }

    /**
     * **Строка действия не кончается висячим разделителем.**
     *
     * `buildString` отдаёт пустую строку, а не `null`, и подпись печатала «Идёт ·» на
     * каждом шаге роли, которая ходит каждую ночь и ходит одна, — то есть на большинстве
     * шагов вечера. Найдено на телефоне: в числах разницы между «» и `null` не видно,
     * а на кадре она — половина строки.
     */
    @Test
    fun `подпись действия не кончается разделителем`() {
        val строки = listOf(
            NightCopy("Просыпается", "Красотка", "Идёт", "", "Кому повезло?", false),
            NightCopy("Просыпается", "Красотка", "Идёт", null, "Кому повезло?", false),
            NightCopy("Просыпается", "Шериф", "Проверяет", "   ", "Кого?", true),
        )

        for (copy in строки) {
            val line = actionLine(copy, colors)?.text
            assertTrue(line != null, "подпись действия пропала вовсе")
            assertFalse(
                line!!.trimEnd().endsWith("·"),
                "подпись кончается висячим разделителем: «$line»",
            )
        }
    }

}