package me.strlnkv.mafia.app.archive

import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightResolver
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteRound
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Карточка партии проверяется на настоящих партиях, а не на собранном руками списке событий:
 * она читает ровно то, что движок записал, и подделанная история проверила бы сам тест.
 *
 * Главное, что здесь пришпилено, — три вещи, которые ломаются молча:
 *
 * 1. Фраза про конец партии берётся из `ArchiveText`, и только оттуда. Дизайн-сессия поймала
 *    карточку с шапкой «ночь 4» при строке архива «паритет на четвёртой ночи»: короткая
 *    формулировка выбросила не длину, а причину — то единственное, ради чего `GameEnding`
 *    заводился.
 * 2. Пропуск дня отличается от «голосовали и никого не увели». Ради этого различия и заведено
 *    отдельное событие `VoteSkipped`; карточка — единственное место, где различие видно глазом.
 * 3. Незакрытая партия открывается и не притворяется доигранной.
 */
class GameCardTest {

    private val catalog = RoleCatalog.builtIn()

    private fun game(
        roles: List<RoleId>,
        firstDayNoVote: Boolean = false,
        skipVoteOnMajority: Boolean = false,
    ): Game {
        val roster = roles.groupingBy { it }.eachCount()
        val game = Game(catalog)
        game.start(
            TableConfig(
                roster = roster,
                firstDayNoVote = firstDayNoVote,
                skipVoteOnMajority = skipVoteOnMajority,
            ),
            // Имена, а не «Игрок N»: карточка называет игроков по именам (§9г), и вторая
            // форма («увели Борю») выводится правилом из первой. Все десять кончаются
            // на гласную, где правило точно, — крупность правила проверяет `AccusativeTest`,
            // а не этот тест.
            roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), NAMES[i]) },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(roles.mapIndexed { i, role -> SeatNo(i + 1) to role }.toMap())
        return game
    }

    private fun act(seat: Int, role: RoleId, target: Int, ability: Int = 0) =
        NightAction(SeatNo(seat), role, abilityIndex = ability, target = SeatNo(target))

    private fun round(votes: Map<Int, Int>, candidates: List<Int> = emptyList()) = VoteRound(
        candidates = candidates.map(::SeatNo),
        votes = votes.entries.associate { SeatNo(it.key) to it.value },
    )

    /**
     * Партия, доигранная до конца, — с ней и сверяется всё остальное.
     *
     * Клуб пуст: места стола здесь без `playerId`, то есть гости, и рода у них нет.
     * Раскрытие внизу карточки говорит о них формами без рода — см. `GameOverScreenTest`.
     */
    private fun ended(game: Game) =
        gameCard(game.events, ArchiveOutcome.Ended(checkNotNull(game.ending())), club = emptyList())

    private fun interrupted(game: Game) =
        gameCard(game.events, ArchiveOutcome.Interrupted(game.state.phase), club = emptyList())

    private fun phase(card: GameCard, title: String): CardPhase =
        card.phases.first { it.title == title }

    private fun linesOf(phase: CardPhase, section: String): List<String> =
        phase.sections.first { it.title == section }.lines

    /**
     * Стол на десятерых с тремя ночами: мафия на десятом месте, город уводит её на третий день.
     * По дороге — обычное голосование, отказ города голосовать и ещё одна ночь.
     */
    private fun tenSeatsThreeNights(): Game {
        val game = game(List(9) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA, skipVoteOnMajority = true)
        game.commitNight(listOf(act(10, BuiltInRoles.MAFIA, target = 1)))
        game.commitVote(listOf(round(mapOf(2 to 5))))
        game.commitNight(listOf(act(10, BuiltInRoles.MAFIA, target = 3)))
        game.skipVote(votesFor = 4)
        game.commitNight(listOf(act(10, BuiltInRoles.MAFIA, target = 4)))
        game.commitVote(listOf(round(mapOf(10 to 4))))
        game.finish()
        return game
    }

    @Test
    fun `a ten seat game unrolls into its phases in order`() {
        val card = ended(tenSeatsThreeNights())

        assertEquals(
            listOf("Рассадка", "Ночь 1", "День 1", "Ночь 2", "День 2", "Ночь 3", "День 3", "Конец партии"),
            card.phases.map { it.title },
        )
        assertTrue(card.finished, "партия доиграна — карточка обязана это знать")
        assertEquals("10 мест · 3 ночи · 9 событий", card.counters)
    }

    /** Пустая точка на спине — фаза без выбывших. Заполненная — кто-то ушёл со стола. */
    @Test
    fun `a phase knows whether anyone left the table in it`() {
        val card = ended(tenSeatsThreeNights())

        assertEquals(listOf(SeatNo(1)), phase(card, "Ночь 1").gone)
        assertEquals(listOf(SeatNo(2)), phase(card, "День 1").gone)
        assertEquals(emptyList(), phase(card, "День 2").gone, "город отказался голосовать — никто не выбыл")
        assertEquals(emptyList(), phase(card, "Рассадка").gone)
    }

    /** Ночь без заявок читается как пересказ смертей; заявки — половина того, что вспоминают. */
    @Test
    fun `a night shows both the claims and what came of them`() {
        val game = game(listOf(BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF) + List(4) { BuiltInRoles.CIVILIAN })
        game.commitNight(
            listOf(
                act(1, BuiltInRoles.MAFIA, target = 3),
                act(2, BuiltInRoles.SHERIFF, target = 1),
            ),
        )
        val night = phase(interrupted(game), "Ночь 1")

        assertEquals(
            listOf("Мафия стреляет в Вову", "Sheriff проверяет Аню"),
            linesOf(night, "Заявки"),
        )
        // Клуба у этой карточки нет, значит нет и рода: разбор говорит назывной
        // конструкцией, а не мужской формой на всякий случай (см. `NightGenderTest`).
        assertEquals(listOf("Вова · Civilian · выстрел: Мафия"), linesOf(night, "Погибшие"))
        assertEquals(listOf("Sheriff, проверка — Аня: Мафия"), linesOf(night, "Проверки"))
    }

    /**
     * Одна заявка на строку, а не одна на стрелявшего: троих мафиози увела бы в три «Мафия стреляет».
     *
     * Фасад с 2026-09-02 такую ночь не принимает (фракция ходит один раз), но в архивах,
     * записанных раньше, две руки одной фракции лежат, и карточка обязана их читать. Событие
     * поэтому кладётся в ленту напрямую, минуя фасад — как оно лежит в старой записи.
     */
    @Test
    fun `one collective shot is one claim, however many hands it had`() {
        val game = game(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MAFIA) + List(4) { BuiltInRoles.CIVILIAN })
        val hands = listOf(
            act(1, BuiltInRoles.MAFIA, target = 5),
            act(2, BuiltInRoles.MAFIA, target = 5),
        )
        game.apply(GameEvent.NightResolved(1, hands, NightResolver.resolve(game.state, catalog, hands)))

        assertEquals(
            listOf("Мафия стреляет в Диму"),
            linesOf(phase(interrupted(game), "Ночь 1"), "Заявки"),
        )
    }

    @Test
    fun `a day shows the rounds it took and who was taken away`() {
        val game = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA)
        game.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = 5)))
        game.commitVote(
            listOf(
                round(mapOf(2 to 2, 3 to 2)),
                round(mapOf(2 to 3), candidates = listOf(2, 3)),
            ),
        )
        val day = phase(interrupted(game), "День 1")

        assertEquals(
            listOf(
                "круг 1: Боря — 2 голоса, Вова — 2 голоса",
                "круг 2: Боря — 3 голоса, Вова — 0 голосов",
            ),
            linesOf(day, "Голосование"),
        )
        assertEquals(listOf("Увели Борю"), linesOf(day, "Итог дня"))
    }

    /**
     * То самое различие, ради которого заведено `VoteSkipped`. Голосование, никого не уведшее,
     * и день, в который город голосовать отказался, — разные дни, и в карточке они разные.
     */
    @Test
    fun `a skipped day does not read like a vote that took nobody`() {
        val skipped = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA, skipVoteOnMajority = true)
        skipped.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = 5)))
        skipped.skipVote(votesFor = 3)

        val voted = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA)
        voted.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = 5)))
        voted.commitVote(listOf(round(emptyMap())))

        val skippedDay = phase(interrupted(skipped), "День 1")
        val votedDay = phase(interrupted(voted), "День 1")

        assertEquals(listOf("Город отказался голосовать"), skippedDay.sections.map { it.title })
        assertEquals(listOf("за отказ — 3 голоса"), linesOf(skippedDay, "Город отказался голосовать"))

        assertEquals(listOf("Голосование", "Итог дня"), votedDay.sections.map { it.title })
        assertEquals(listOf("Никого не увели"), linesOf(votedDay, "Итог дня"))
    }

    /** Третий вид дня: голосования не было вовсе — так собран стол или так решил ведущий. */
    @Test
    fun `a day that never came to a vote says so in its own words`() {
        val game = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA, firstDayNoVote = true)
        game.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = 5)))
        game.endDay()

        val day = phase(interrupted(game), "День 1")
        assertEquals(emptyList(), day.sections.map { it.title })
        assertEquals(listOf("первый день без голосования: так собран стол"), day.lines)
    }

    /**
     * Фраза одна на все экраны. Строка архива для этой же партии — «паритет на четвёртой ночи»,
     * и карточка обязана сказать ровно то же самое: своя формулировка выбросила бы причину.
     */
    @Test
    fun `the card says why the game ended in the archive's own words`() {
        val game = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA)
        for (target in listOf(1, 2, 3)) {
            game.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = target)))
            game.endDay()
        }
        game.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = 4)))
        game.finish()

        val outcome = ArchiveOutcome.Ended(checkNotNull(game.ending()))
        val card = gameCard(game.events, outcome, club = emptyList())

        assertEquals(outcomeLine(outcome), card.outcome)
        assertEquals("паритет на четвёртой ночи", card.outcome)
        assertEquals("победила мафия", card.winner)
    }

    /** Роли раскрыты внизу карточки — партия кончилась, скрывать нечего. */
    @Test
    fun `the card reveals every seat with its role and fate`() {
        val card = ended(tenSeatsThreeNights())

        assertEquals((1..10).toList(), card.fates.map { it.seat.value })
        assertEquals("Mafia", card.fates.first { it.seat == SeatNo(10) }.roleName)
        // Стол из гостей: рода нет ни у кого, и судьба называется без рода.
        assertEquals("выстрел, ночь 1", card.fates.first { it.seat == SeatNo(1) }.fate)
        assertEquals("голосование, день 1", card.fates.first { it.seat == SeatNo(2) }.fate)
        assertEquals("голосование, день 3", card.fates.first { it.seat == SeatNo(10) }.fate)
        assertEquals("в игре", card.fates.first { it.seat == SeatNo(9) }.fate)
    }

    /**
     * Незакрытая партия открывается тоже. Она показывает то, что успело случиться, и не
     * дописывает конца: ни «Конца партии» на спине, ни победителя в шапке.
     */
    @Test
    fun `an unfinished game opens and does not pretend to be finished`() {
        val game = game(List(3) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA)
        game.commitNight(listOf(act(4, BuiltInRoles.MAFIA, target = 1)))
        game.endDay()

        val card = interrupted(game)

        assertEquals(listOf("Рассадка", "Ночь 1", "День 1"), card.phases.map { it.title })
        assertFalse(card.finished, "партия не доиграна — карточка не имеет права это скрывать")
        assertEquals(null, card.winner)
        assertEquals("прервана на второй ночи", card.outcome)
        assertEquals(listOf(SeatNo(1)), phase(card, "Ночь 1").gone)
    }

    /** Рассадка — первая фаза, и она называет, кто где сидел: карточку читают по местам. */
    @Test
    fun `the seating phase names who sat where`() {
        val card = ended(tenSeatsThreeNights())
        val seating = card.phases.first()

        assertEquals("Рассадка", seating.title)
        // Рассадка — та самая фаза, где место и есть предмет разговора: номер тут остаётся.
        assertEquals("1 — Аня", seating.lines.first())
        assertEquals(10, seating.lines.size)
    }

    private companion object {
        val NAMES = listOf("Аня", "Боря", "Вова", "Гена", "Дима", "Женя", "Зина", "Клава", "Лена", "Мила")
    }
}
