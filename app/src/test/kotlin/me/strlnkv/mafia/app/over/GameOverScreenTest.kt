package me.strlnkv.mafia.app.over

import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.mafiaButtonTextStyle
import me.strlnkv.mafia.app.theme.TypeMetrics
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.RemovalReason
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteRound
import me.strlnkv.mafia.engine.WinState

/**
 * Экран конца партии проверяется на настоящих партиях, а не на собранном руками состоянии:
 * судьбы он читает из событий, и подделанный список событий проверил бы только сам себя.
 */
class GameOverScreenTest {

    private val catalog = RoleCatalog.builtIn()

    // ── Task 19, Stage 3: words read from values-ru/ by key, never a second,
    // hand-typed copy of the word (AppSourceTree.russianString). ──────────────────────────

    private val winWords = WinnerWords(
        wonRed = AppSourceTree.russianString("over_won_red"),
        wonBlack = AppSourceTree.russianString("over_won_black"),
        wonNeutral = AppSourceTree.russianString("over_won_neutral"),
        draw = AppSourceTree.russianString("over_draw"),
        notFinished = AppSourceTree.russianString("over_not_finished"),
    )

    private val fateWords = SeatFateWords(
        alive = GenderedPhrase(
            AppSourceTree.russianString("over_alive_m"),
            AppSourceTree.russianString("over_alive_f"),
            AppSourceTree.russianString("over_alive_genderless"),
        ),
        gone = GenderedPhrase(
            AppSourceTree.russianString("over_gone_m"),
            AppSourceTree.russianString("over_gone_f"),
            AppSourceTree.russianString("over_gone_genderless"),
        ),
        hostRemoved = GenderedPhrase(
            AppSourceTree.russianString("over_host_removed_m"),
            AppSourceTree.russianString("over_host_removed_f"),
            AppSourceTree.russianString("over_host_removed_genderless"),
        ),
        leftTable = GenderedPhrase(
            AppSourceTree.russianString("over_left_table_m"),
            AppSourceTree.russianString("over_left_table_f"),
            AppSourceTree.russianString("over_left_table_genderless"),
        ),
        killedAtTemplate = GenderedPhrase(
            AppSourceTree.russianString("over_killed_at_m"),
            AppSourceTree.russianString("over_killed_at_f"),
            AppSourceTree.russianString("over_killed_at_genderless"),
        ),
        votedOutAtTemplate = GenderedPhrase(
            AppSourceTree.russianString("over_voted_out_at_m"),
            AppSourceTree.russianString("over_voted_out_at_f"),
            AppSourceTree.russianString("over_voted_out_at_genderless"),
        ),
    )

    private val ALIVE_LINE = fateWords.alive.genderless
    private val GONE_LINE = fateWords.gone.genderless
    private val HOST_REMOVED_LINE = fateWords.hostRemoved.genderless
    private val LEFT_TABLE_LINE = fateWords.leftTable.genderless
    private fun killedLine(night: Int) = fateWords.killedAtTemplate.genderless.format(night)
    private fun votedOutLine(day: Int) = fateWords.votedOutAtTemplate.genderless.format(day)

    private val ARCHIVE = AppSourceTree.russianString("over_archive")
    private val NEW_GAME = AppSourceTree.russianString("over_new_game")

    /** How each door's label reads in the screen's own source, since it is a resource call now and not a literal. */
    private val ARCHIVE_TEXT = """text = stringResource(R.string.over_archive),"""
    private val NEW_GAME_TEXT = """text = stringResource(R.string.over_new_game),"""

    private fun game(roles: List<RoleId>): Game {
        val roster = roles.groupingBy { it }.eachCount()
        val seats = roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "Игрок ${i + 1}") }
        val game = Game(catalog)
        game.start(TableConfig(roster), seats, roster.keys.map(catalog::role))
        game.assignRoles(roles.mapIndexed { i, r -> SeatNo(i + 1) to r }.toMap())
        return game
    }

    private fun shot(actor: Int, role: RoleId, target: Int) =
        NightAction(SeatNo(actor), role, abilityIndex = 0, target = SeatNo(target))

    /**
     * Стол здесь набран **гостями**: у мест нет `playerId`, а значит нет и записи в клубе,
     * а значит нет и рода. Это не упрощение теста, а самый частый стол приложения — и ровно
     * то состояние, в котором фраза обязана обходиться без рода.
     */
    private fun fatesOf(game: Game, genders: Map<SeatNo, Gender> = emptyMap()) =
        seatFates(game.state.players, game.events, catalog, genders, fateWords)

    private fun fateOf(game: Game, seat: Int, genders: Map<SeatNo, Gender> = emptyMap()) =
        fatesOf(game, genders).first { it.seat == SeatNo(seat) }.fate

    @Test
    fun `winner lines name the side, not the rule`() {
        assertEquals(winWords.wonRed, winnerLine(WinState.Won(Faction.RED), winWords))
        assertEquals(winWords.wonBlack, winnerLine(WinState.Won(Faction.BLACK), winWords))
        assertEquals(winWords.wonNeutral, winnerLine(WinState.Won(Faction.NEUTRAL), winWords))
        assertEquals(winWords.draw, winnerLine(WinState.Draw, winWords))
    }

    @Test
    fun `reveal covers every seat with place, name, role and fate`() {
        val game = game(listOf(BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN))
        val fates = fatesOf(game)

        assertEquals(listOf(1, 2, 3), fates.map { it.seat.value })
        assertEquals(listOf("Игрок 1", "Игрок 2", "Игрок 3"), fates.map { it.name })
        assertEquals(listOf("Mafia", "Sheriff", "Civilian"), fates.map { it.roleName })
        assertEquals(listOf(Faction.BLACK, Faction.RED, Faction.RED), fates.map { it.faction })
        assertEquals(listOf(ALIVE_LINE, ALIVE_LINE, ALIVE_LINE), fates.map { it.fate })
    }

    /** Ночь, голосование и рука ведущего — три разные строки, а не общее «мёртв». */
    @Test
    fun `each way out of the game gets its own line`() {
        val game = game(
            listOf(
                BuiltInRoles.MAFIA,
                BuiltInRoles.MAFIA,
                BuiltInRoles.SHERIFF,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
            )
        )
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 4)))
        game.commitVote(listOf(VoteRound(candidates = listOf(SeatNo(5)), votes = mapOf(SeatNo(5) to 3))))
        game.removePlayer(SeatNo(6), RemovalReason.LEFT_TABLE)
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 3)))

        assertEquals(killedLine(1), fateOf(game, 4))
        assertEquals(votedOutLine(1), fateOf(game, 5))
        assertEquals(LEFT_TABLE_LINE, fateOf(game, 6))
        assertEquals(killedLine(2), fateOf(game, 3))
        assertEquals(ALIVE_LINE, fateOf(game, 1))
    }

    /**
     * **Ведомость не склоняется даже там, где род известен.**
     *
     * Согласованная судьба ставила в один столбец «жива» и «в игре», «изгнана в день 3»
     * и «голосование, день 1»: род спрошен у части стола, и колонка получала два словаря
     * на одно состояние — друг под другом, где разницу видно сразу. Читается это не как
     * забота о роде, а как разные состояния.
     *
     * Формы по роду никуда не делись — их произносит разбор («Погибла Ann»). Ведомость
     * не произносят, её читают глазами по столбцу.
     */
    @Test
    fun `ведомость не склоняется, даже когда род известен`() {
        val game = game(
            listOf(
                BuiltInRoles.MAFIA,
                BuiltInRoles.MAFIA,
                BuiltInRoles.SHERIFF,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
            )
        )
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 4)))
        game.commitVote(listOf(VoteRound(candidates = listOf(SeatNo(5)), votes = mapOf(SeatNo(5) to 3))))
        game.removePlayer(SeatNo(6), RemovalReason.LEFT_TABLE)
        game.removePlayer(SeatNo(7), RemovalReason.HOST_DECISION)

        val women = (1..8).associate { SeatNo(it) to Gender.FEMALE }
        val men = (1..8).associate { SeatNo(it) to Gender.MALE }

        for (genders in listOf(women, men, emptyMap())) {
            assertEquals(killedLine(1), fateOf(game, 4, genders))
            assertEquals(votedOutLine(1), fateOf(game, 5, genders))
            assertEquals(LEFT_TABLE_LINE, fateOf(game, 6, genders))
            assertEquals(HOST_REMOVED_LINE, fateOf(game, 7, genders))
            assertEquals(ALIVE_LINE, fateOf(game, 1, genders))
        }
    }

    /**
     * Один стол, где род спрошен не у всех: клубная женщина, клубный мужчина, старая запись
     * без рода и гость, которого в клубе нет вовсе. Это и есть настоящий вечер, а не
     * тестовый, — и именно он показал, зачем колонке однородность: четыре строки подряд
     * говорили о четырёх состояниях, хотя состояний было два.
     */
    @Test
    fun `стол со смешанным родом даёт одну колонку, а не четыре словаря`() {
        val game = game(
            listOf(BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)
        )
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 3)))

        // 1 — женщина из клуба, 2 — мужчина из клуба, 3 — старая запись клуба без ответа
        // про род, 4 — гость, которого в клубе нет вовсе.
        val genders = mapOf(SeatNo(1) to Gender.FEMALE, SeatNo(2) to Gender.MALE)

        assertEquals(ALIVE_LINE, fateOf(game, 1, genders), "клубная женщина")
        assertEquals(ALIVE_LINE, fateOf(game, 2, genders), "клубный мужчина")
        assertEquals(killedLine(1), fateOf(game, 3, genders), "старая запись без рода")
        assertEquals(ALIVE_LINE, fateOf(game, 4, genders), "гость, которого в клубе нет")
    }

    /**
     * Роль рядом с именем тоже склоняется. Пустая `nameFeminine` — это «заполнять нечего»
     * (у «шерифа» женского рода нет), и тогда остаётся первая форма: несогласованный
     * «шериф» лучше выдуманной «шерифки».
     */
    @Test
    fun `the role agrees with the player, and keeps its only form when there is no other`() {
        val game = game(listOf(BuiltInRoles.CIVILIAN, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN))
        val genders = mapOf(SeatNo(1) to Gender.FEMALE, SeatNo(2) to Gender.FEMALE, SeatNo(3) to Gender.MALE)

        val roles = fatesOf(game, genders).map { it.roleName }

        assertEquals(listOf("Civilian", "Sheriff", "Civilian"), roles)
    }

    @Test
    fun `the host removing a player reads differently from a player leaving`() {
        val game = game(
            listOf(BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)
        )
        game.removePlayer(SeatNo(4), RemovalReason.HOST_DECISION)

        assertEquals(HOST_REMOVED_LINE, fateOf(game, 4))
    }

    /**
     * Расклад из правила победы (`ARCHITECTURE.md § The win conditions and their order`): на трёх живых стоят 1 нейтрал + 1 чёрный + 1 красный —
     * паритета нет, идёт ночь. Мафия убивает мирного, маньяк — мафию, живым остаётся
     * один маньяк. Экран обязан назвать нейтрала победителем и при этом рассказать,
     * что случилось с каждым.
     */
    @Test
    fun `the neutral wins alone and the reveal still tells the whole table`() {
        val game = game(
            listOf(
                BuiltInRoles.MAFIA,
                BuiltInRoles.MANIAC,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
            )
        )
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 3), shot(2, BuiltInRoles.MANIAC, 4)))
        // 1 чёрный, 1 нейтрал, 1 красный — по порядку условий победы это ещё не победа никому.
        assertEquals(WinState.Continue, game.winState())
        game.endDay()
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 5), shot(2, BuiltInRoles.MANIAC, 1)))

        assertEquals(WinState.Won(Faction.NEUTRAL), game.winState())
        game.finish()

        val fates = fatesOf(game)
        assertEquals(
            listOf(killedLine(2), ALIVE_LINE, killedLine(1), killedLine(1), killedLine(2)),
            fates.map { it.fate },
        )
        assertEquals(
            listOf("Mafia", "Maniac", "Civilian", "Civilian", "Civilian"),
            fates.map { it.roleName },
        )
    }

    /**
     * `GameReducer` держит первую причину смерти настоящей — раскрытие обязано держать ту же.
     * Рука ведущего на уже изгнанном месте не переписывает «изгнан» на «снят ведущим».
     *
     * **The event is placed by the reducer, not the facade, and this is not a bypass but a
     * different door.** The facade now refuses such a call ("Seat 5 is already out"): removing
     * the dead is an impossible move that must not reach the archive. The reducer, though, must
     * replay **any recorded history**, including one recorded by a past build — and that
     * tolerance is what is checked here. Calling the facade here would test the wrong layer.
     */
    @Test
    fun `a later removal does not rewrite an already recorded fate`() {
        val game = game(
            listOf(
                BuiltInRoles.MAFIA,
                BuiltInRoles.MAFIA,
                BuiltInRoles.SHERIFF,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
            )
        )
        game.commitNight(actions = emptyList())
        game.commitVote(listOf(VoteRound(candidates = listOf(SeatNo(5)), votes = mapOf(SeatNo(5) to 3))))
        game.apply(GameEvent.PlayerRemoved(SeatNo(5), RemovalReason.HOST_DECISION))

        assertEquals(votedOutLine(1), fateOf(game, 5))
    }

    // ── Две двери внизу ──────────────────────────────────────────────────────────

    /**
     * **Дверей две, и обе названы макетом 13.** Одна кнопка «В начало» отвечала не на тот
     * вопрос: ведущий после партии идёт либо за следующей, либо в архив, а «в начало» —
     * это то, что он сделает по дороге, а не то, зачем он туда идёт.
     *
     * Проверка читает макет, а не пересказывает его: подпись, переписанная в тесте руками,
     * живёт ровно до первой правки макета.
     */
    @Test
    fun `обе двери названы словами макета`() {
        val plate = plate("konec")

        assertTrue(
            """<button class="b o b-m" style="flex:1;padding:0">$ARCHIVE</button>""" in plate,
            "макет 13 перестал называть контурную дверь — сверьте подпись руками",
        )
        assertTrue(
            """<button class="b b-m" style="flex:1;padding:0">$NEW_GAME</button>""" in plate,
            "макет 13 перестал называть залитую дверь — сверьте подпись руками",
        )

        assertTrue(ARCHIVE_TEXT in source, "экран потерял дверь в архив")
        assertTrue(NEW_GAME_TEXT in source, "экран потерял дверь в следующую партию")
        assertTrue(""""В начало"""" !in source, "«В начало» вернулось на экран конца партии")
    }

    /**
     * **Залита ровно одна, и это «Ещё партия»** (`ARCHITECTURE.md § At most one filled button on a screen`). Обе двери равноправны по частоте,
     * но не по весу: за столом ждут следующую партию, а разбор смотрят, когда все разойдутся.
     *
     * Счёт залитых на экран держит `ButtonRegistryTest`; здесь проверяется, **какая именно**
     * из двух её получила — перепутать их местами он не заметит.
     */
    @Test
    fun `залита дверь в следующую партию, а не в архив`() {
        val archive = source.indexOf(ARCHIVE_TEXT)
        val again = source.indexOf(NEW_GAME_TEXT)

        assertTrue(archive > 0 && again > 0, "дверей на экране больше нет — проверять нечего")
        assertEquals(
            "MafiaOutlinedButton",
            callBefore(archive),
            "«В архив» залилась — на экране стало два главных действия, а залитая кнопка на экране не больше одной",
        )
        assertEquals(
            "MafiaButton",
            callBefore(again),
            "«Ещё партия» перестала быть главным действием экрана",
        )
    }

    /**
     * **Ряд из двух дверей не встаёт, и это замер, а не вкус.**
     *
     * Макет 13 рисует их рядом на 360 dp: половина ряда — 150 dp, «Ещё партия» просит 143.3
     * вместе с полями ступени M. Запас 6.7 dp кончается на первом же щелчке системного
     * шрифта — при 1.15 подпись просит 157.6, — а на самом узком телефоне проекта, 320,
     * ряд не встаёт и при масштабе 1: половина там 130 dp.
     *
     * Меряется самая длинная подпись пары, а не образец: подписей ровно две и обе известны.
     */
    @Test
    fun `ряд из двух дверей не помещается ни на 320, ни на выросшем шрифте`() {
        assertDp(143.3f, button(NEW_GAME, filled = true), "«Ещё партия» ступенью M")
        assertDp(110.4f, button(ARCHIVE, filled = false), "«В архив» ступенью M")

        assertDp(130f, half(320f), "половина ряда на 320 dp")
        assertTrue(
            button(NEW_GAME, filled = true) > half(320f),
            "замер обязан показать, что на 320 dp ряд не встаёт",
        )
        assertDp(150f, half(360f), "половина ряда на нарисованных 360")
        assertTrue(
            button(NEW_GAME, filled = true, fontScale = 1.15f) > half(360f),
            "ряд перестал ломаться на выросшем шрифте — замер смотрит не туда",
        )
    }

    /**
     * Раз ряд не встаёт — двери стоят **столбцом на всю ширину**, а не ужимаются. Кнопка,
     * обрезающая собственную подпись, — дефект, а не аккуратность (тот же довод, по которому
     * `MafiaButton` держит высоту минимумом, а не жёсткой).
     */
    @Test
    fun `двери стоят столбцом на всю ширину`() {
        val doors = source.substringAfter(ARCHIVE_TEXT).substringBefore("internal object GameOver")

        assertTrue(doors.isNotEmpty(), "не нашлись двери — проверка смотрит в пустоту")
        assertTrue("Row(" !in doors, "двери снова стоят рядом — на 320 dp подпись обрежется")
        assertEquals(
            2,
            Regex("fillMaxWidth\\(\\)").findAll(doors).count(),
            "дверь перестала занимать всю ширину",
        )
    }

    /** Кнопка, стоящая перед [at]: залитая она или контурная, видно только по вызову. */
    private fun callBefore(at: Int): String =
        Regex("(Mafia(?:Outlined)?Button)\\($", RegexOption.MULTILINE)
            .findAll(source.substring(0, at))
            .last()
            .groupValues[1]

    /** Ширина кнопки ступени M: подпись плюс поля ступени с обеих сторон. */
    private fun button(text: String, filled: Boolean, fontScale: Float = 1f): Float =
        TypeMetrics.width(text, mafiaButtonTextStyle(MafiaButtonSize.M, filled), fontScale).value +
            2 * MafiaButtonSize.M.padding.value

    /** Что досталось бы одной двери в ряду: экран без полей 24, минус зазор, пополам. */
    private fun half(screenWidth: Float): Float = (screenWidth - 2 * SCREEN_PAD - GameOver.GAP.value) / 2

    private fun assertDp(expected: Float, actual: Float, hint: String = "") {
        assertTrue(abs(expected - actual) < 0.1f, "$hint: ожидалось $expected dp, замер дал $actual")
    }

    /** Плита макета целиком: от её `<div class="plate" id="…">` до следующей плиты. */
    private fun plate(id: String): String {
        val from = mockups.indexOf("""<div class="plate" id="$id">""")
        assertTrue(from >= 0, "в $SCREENS не нашлась плита «$id» — проверка смотрит в пустоту")
        val to = mockups.indexOf("""<div class="plate""", from + 1).takeIf { it > from } ?: mockups.length
        return mockups.substring(from, to)
    }

    private val root: File = run {
        AppSourceTree.repoRoot()
    }

    private val mockups: String by lazy { File(root, SCREENS).readText() }

    private val source: String by lazy {
        File(root, "app/src/main/kotlin/me/strlnkv/mafia/app/over/GameOverScreen.kt").readText()
    }

    private companion object {
        const val SCREENS = "docs/design/screens.html"

        /** Поля экрана конца партии — 24 dp, и двери стоят внутри них. */
        const val SCREEN_PAD = 24f
    }

    /**
     * **Игрок стоит перед ролью, и у колонок есть заголовки.**
     *
     * Прежде роль была первой строкой, а имя — второй мелким, и раскрытие отвечало
     * на «кем он был» раньше, чем на «кто он». За столом ищут человека.
     *
     * Заголовки нужны по той же причине, по какой они нужны любой таблице из двух
     * колонок текста: «Шериф» и «убит в ночь 1» различаются только смыслом слов,
     * и различие это кончается на первой роли, названной как судьба.
     */
    @Test
    fun `в раскрытии сперва игрок, потом роль, и колонки названы`() {
        val строка = reveal.substringAfter("fun FateRow(").substringBefore("\n}")

        assertTrue(строка.isNotEmpty(), "не нашлась строка раскрытия — проверка смотрит в пустоту")
        assertTrue(
            строка.indexOf("fate.name") < строка.indexOf("fate.roleName"),
            "роль снова стоит перед именем игрока",
        )
        assertTrue("fun FateHeader(" in reveal, "у таблицы раскрытия пропали заголовки")
        for (заголовок in listOf(
            "R.string.over_col_number",
            "R.string.over_col_player",
            "R.string.over_col_role",
            "R.string.over_col_fate",
        )) {
            assertTrue(заголовок in reveal, "заголовок $заголовок пропал")
        }
    }

    /**
     * **Ширины колонок замеряются, а не назначаются.**
     *
     * Роли называет ведущий сам, а судьбы растут вместе с номером ночи: число, снятое
     * с одного набора ролей, разъедется на первой же своей роли с длинным именем —
     * и разъедется молча, наездом подписи на цифру. Ровно на это владелец и жаловался.
     */
    @Test
    fun `колонки раскрытия меряются по содержимому`() {
        assertTrue("fun rememberFateColumns(" in reveal, "замер колонок раскрытия пропал")
        assertTrue("measurer.measure(" in reveal, "ширины колонок перестали сниматься замером")
    }

    /**
     * **Отступ ставится до ширины, а не после.**
     *
     * `Modifier.width(w).padding(start = gap)` задаёт ширину `w` вместе с отступом, то есть
     * отдаёт тексту `w − gap`. Роль выходила на экран как «Красот», а судьба как
     * «голосование, день». Замер при этом сходился: он мерил текст, а рисовалось уже.
     *
     * Найдено на телефоне. В числах этого не видно вовсе — обе половины верны по отдельности,
     * и поймать разошедшееся можно только порядком модификаторов в самом тексте.
     */
    @Test
    fun `отступ колонки не съедает её ширину`() {
        assertTrue(
            "width(columns.role).padding" !in reveal && "width(columns.fate).padding" !in reveal,
            "отступ снова стоит после ширины — колонка отдаёт тексту меньше, чем ей замерили",
        )
        assertTrue(
            reveal.count("padding(start = SeatColumn.GAP).width(columns.") == 4,
            "не все колонки раскрытия отступают до ширины: шапка и строка обязаны совпадать",
        )
        // Обрезка, если она всё-таки случится, обязана быть видимой (`ARCHITECTURE.md § Nothing is clipped in silence`).
        assertEquals(
            2,
            reveal.split("overflow = TextOverflow.Ellipsis").size - 1 - reveal.count("fate.name"),
            "у колонок раскрытия пропала видимая обрезка",
        )
    }

    private fun String.count(sub: String): Int = split(sub).size - 1

    /**
     * Переключатель вида стоит в строке победителя. Своей строкой он растянулся бы
     * по ширине экрана и весил бы как раздел, хотя переключает вид одного списка.
     */
    @Test
    fun `итог партии переключается между списком и столом`() {
        assertTrue("ViewToggle(" in source, "на итоге партии нет переключателя вида")
        assertTrue("SeatGrid(" in source, "вид «Стол» на итоге партии ничего не рисует")
        assertTrue("SeatView.TABLE ->" in source, "у переключателя нет ветки стола")
        assertTrue(
            source.indexOf("ViewToggle(") < source.indexOf("SeatView.LIST ->"),
            "переключатель уехал из шапки под список",
        )
    }

    /**
     * Сетка после партии стоит вверху остатка. Прижатие к низу — правило экранов, где
     * по плиткам попадают пальцем; на итоге по ним не попадают, и низ рамки оставлял
     * под заголовком полтысячи dp пустоты (411 × 891). Разница видна только в вызове:
     * рамка ушла во внешний `Box`, а сетка выравнивается по верху.
     */
    @Test
    fun `стол на итоге партии встаёт под заголовок`() {
        val table = source.substringAfter("SeatView.TABLE ->").substringBefore("MafiaOutlinedButton")
        assertTrue("Modifier.align(Alignment.TopCenter)" in table, "стол на итоге не выровнен по верху")
        assertFalse("SeatGrid(" in table && "weight(1f).padding" in table.substringAfter("SeatGrid("),
            "сетка снова получила рамку весом и прижалась к низу")
    }

    private val reveal: String =
        AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/over/Reveal.kt").readText()
}
