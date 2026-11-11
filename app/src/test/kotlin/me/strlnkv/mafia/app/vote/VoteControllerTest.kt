package me.strlnkv.mafia.app.vote

import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteEnd
import me.strlnkv.mafia.engine.VoteResolver
import me.strlnkv.mafia.engine.VoteRound
import me.strlnkv.mafia.engine.VoteStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoteControllerTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3: words read from values-ru/ by key — the same shape
    // ClubRecordTest already draws, never a second, hand-typed copy of the words. The shadow
    // `VoteController` below keeps every existing two-argument call site unchanged: it takes
    // the same shape AbilityTextTest's `roleBriefing(role, catalog)` already draws for a
    // production function grown a caller-supplied parameter.
    private val words = VoteControllerWords(
        closed = AppSourceTree.russianString("vote_error_closed"),
        inputLocked = AppSourceTree.russianString("vote_error_input_locked"),
        notCountable = AppSourceTree.russianString("vote_error_not_countable"),
        voterNotAlive = AppSourceTree.russianString("vote_error_voter_not_alive"),
        voterAlreadyCast = AppSourceTree.russianString("vote_error_voter_already_cast"),
        notStanding = AppSourceTree.russianString("vote_error_not_standing"),
        roundByName = AppSourceTree.russianString("vote_error_round_by_name"),
        negativeHands = AppSourceTree.russianString("vote_error_negative_hands"),
        handsExceedAlive = AppSourceTree.russianString("vote_error_hands_exceed_alive"),
        alreadyFinished = AppSourceTree.russianString("vote_error_already_finished"),
        awaitingRaiseAll = AppSourceTree.russianString("vote_error_awaiting_raise_all"),
        raiseAllNotAsked = AppSourceTree.russianString("vote_error_raise_all_not_asked"),
        skipNotOffered = AppSourceTree.russianString("vote_error_skip_not_offered"),
        skipStrangers = AppSourceTree.russianString("vote_error_skip_strangers"),
    )

    private fun VoteController(state: GameState, catalog: RoleCatalog) = VoteController(state, catalog, words)

    private fun state(
        players: List<PlayerState>,
        raiseAllOnTie: Boolean = true,
        skipVoteOnMajority: Boolean = false,
        voteProtected: Set<SeatNo> = emptySet(),
    ) = GameState(
        config = TableConfig(
            roster = emptyMap(),
            raiseAllOnTie = raiseAllOnTie,
            skipVoteOnMajority = skipVoteOnMajority,
        ),
        players = players,
        phase = Phase.Day(1),
        voteProtected = voteProtected,
    )

    private fun civilians(n: Int): List<PlayerState> =
        (1..n).map { PlayerState(SeatNo(it), "И$it", roleId = BuiltInRoles.CIVILIAN) }

    /**
     * **Доказательство, а не наблюдение: с экрана `MoreVotesThanPlayers` недостижимо.**
     *
     * Оно недостижимо по построению, и построение это такое:
     * - `castVote` отказывает месту, которого нет среди живых, и месту, уже голосовавшему
     *   в этом круге, — то есть `cast.keys` это подмножество `alive`, каждое место однажды;
     * - `tally` складывает `weightOf` по этим самым ключам;
     * - потолок в `VoteResolver.warnings` — сумма `weightOf` по **всем** живым.
     *
     * Сумма по подмножеству не превосходит суммы по множеству, и равенство наступает
     * ровно тогда, когда проголосовали все. Мэр ничего не ломает: его двойной вес входит
     * в обе суммы одинаково — потолок считается по весам, а не по головам.
     *
     * Проверка перебирает **все** законные раскладки голосов на столе с мэром, включая
     * неполные, а не одну удобную: недостижимость — утверждение про все входы сразу.
     *
     * Это не значит, что проверку можно снять с движка. Там она жива: `Game` читает историю,
     * которую мог записать кто угодно, и редьюсер обязан терпеть кривой ввод, чтобы отмена
     * могла переиграть партию. Снимается **слот на экране**, а не защита под ним.
     */
    @Test
    fun `no legal sequence of votes from the screen can outweigh the table`() {
        val mayorTable = listOf(PlayerState(SeatNo(1), "Мэр", roleId = BuiltInRoles.MAYOR)) +
            (2..5).map { PlayerState(SeatNo(it), "И$it", roleId = BuiltInRoles.CIVILIAN) }

        val seats = (1..5).map { SeatNo(it) }
        val ceiling = VoteController(state(mayorTable), catalog).let { c -> seats.sumOf(c::weightOf) }
        assertEquals(6, ceiling, "мэр весит два — иначе перебор ниже проверяет не то")

        var checked = 0
        // Каждое место либо молчит, либо голосует за одно из пяти: шесть исходов на место.
        for (code in 0 until 6 * 6 * 6 * 6 * 6) {
            val controller = VoteController(state(mayorTable), catalog)
            var rest = code
            for (voter in seats) {
                val choice = rest % 6
                rest /= 6
                if (choice > 0) controller.castVote(voter, seats[choice - 1])
            }
            assertTrue(
                VoteResolver.warnings(state(mayorTable), catalog, VoteRound(controller.standing, controller.tally))
                    .isEmpty(),
                "раскладка $code подала больше веса, чем стол несёт: ${controller.tally}",
            )
            assertTrue(controller.tally.values.sum() <= ceiling)
            checked++
        }
        assertEquals(7776, checked, "перебор сжался — проверка смотрит уже не на все раскладки")
    }

    @Test
    fun `the first round starts with all alive standing and nothing voted`() {
        val controller = VoteController(state(civilians(5)), catalog)

        assertEquals(listOf(1, 2, 3, 4, 5).map { SeatNo(it) }, controller.standing)
        assertTrue(controller.tally.isEmpty())
        assertEquals(listOf(1, 2, 3, 4, 5).map { SeatNo(it) }, controller.remainingVoters)
    }

    @Test
    fun `casting votes tallies them by candidate`() {
        val controller = VoteController(state(civilians(5)), catalog)

        controller.castVote(voter = SeatNo(1), target = SeatNo(3))
        controller.castVote(voter = SeatNo(2), target = SeatNo(3))
        controller.castVote(voter = SeatNo(4), target = SeatNo(5))

        assertEquals(mapOf(SeatNo(3) to 2, SeatNo(5) to 1), controller.tally)
    }

    @Test
    fun `a ballot names its voter, and the voter leaves the remaining list`() {
        val controller = VoteController(state(civilians(5)), catalog)

        controller.castVote(voter = SeatNo(1), target = SeatNo(3))
        controller.castVote(voter = SeatNo(4), target = SeatNo(3))

        assertEquals(mapOf(SeatNo(1) to SeatNo(3), SeatNo(4) to SeatNo(3)), controller.ballots)
        assertEquals(listOf(SeatNo(1), SeatNo(4)), controller.votersFor(SeatNo(3)))
        assertEquals(listOf(2, 3, 5).map { SeatNo(it) }, controller.remainingVoters)
    }

    @Test
    fun `one voter, one vote per round`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(voter = SeatNo(1), target = SeatNo(3))

        assertFailsWith<IllegalStateException> { controller.castVote(voter = SeatNo(1), target = SeatNo(4)) }
        assertFailsWith<IllegalStateException> { controller.castVote(voter = SeatNo(1), target = SeatNo(3)) }
        assertEquals(mapOf(SeatNo(3) to 1), controller.tally)
    }

    @Test
    fun `only the living vote`() {
        val players = civilians(4) + PlayerState(SeatNo(5), "И5", roleId = BuiltInRoles.CIVILIAN, alive = false)
        val controller = VoteController(state(players), catalog)

        assertEquals(listOf(1, 2, 3, 4).map { SeatNo(it) }, controller.remainingVoters)
        assertFailsWith<IllegalStateException> { controller.castVote(voter = SeatNo(5), target = SeatNo(1)) }
    }

    @Test
    fun `retracting a vote returns the voter to the list and takes the weight back`() {
        val players = civilians(4) + PlayerState(SeatNo(5), "И5", roleId = BuiltInRoles.MAYOR)
        val controller = VoteController(state(players), catalog)
        controller.castVote(voter = SeatNo(5), target = SeatNo(2))
        controller.castVote(voter = SeatNo(1), target = SeatNo(2))

        controller.retractVote(SeatNo(5))

        assertEquals(mapOf(SeatNo(2) to 1), controller.tally, "с голосом мэра ушли оба его голоса")
        assertTrue(SeatNo(5) in controller.remainingVoters)
        assertEquals(listOf(SeatNo(1)), controller.votersFor(SeatNo(2)))
    }

    @Test
    fun `a clear leader is decided and eliminated`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(3))
        controller.castVote(SeatNo(4), SeatNo(5))

        val step = controller.finishRound()

        assertEquals(VoteStep.Decided(listOf(SeatNo(3)), VoteEnd.ELIMINATED), step)
        assertTrue(controller.finished)
    }

    @Test
    fun `a tie sends only the leaders into a runoff`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))

        val step = controller.finishRound()

        assertEquals(VoteStep.Runoff(listOf(SeatNo(3), SeatNo(4))), step)
        assertEquals(listOf(SeatNo(3), SeatNo(4)), controller.standing)
        assertTrue(controller.tally.isEmpty(), "новый круг начинается с чистого счёта")
        assertTrue(controller.ballots.isEmpty(), "бюллетени первого круга в перестрелку не переезжают")
        assertEquals(
            listOf(1, 2, 3, 4, 5).map { SeatNo(it) },
            controller.remainingVoters,
            "кандидаты сузились до лидеров, а голосуют снова все живые",
        )
    }

    @Test
    fun `in a runoff a vote for someone not standing is refused, not silently dropped`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()

        // `VoteResolver.next` такой голос молча отбрасывает — на экране он выглядел бы
        // поданным и пропал бы при подведении круга. Здесь он не проходит вовсе.
        assertFailsWith<IllegalStateException> { controller.castVote(SeatNo(1), SeatNo(5)) }
        assertTrue(controller.tally.isEmpty())
    }

    @Test
    fun `a second tie with raise-all enabled asks the city`() {
        val controller = VoteController(state(civilians(5), raiseAllOnTie = true), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()

        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        val step = controller.finishRound()

        assertEquals(VoteStep.RaiseAll(listOf(SeatNo(3), SeatNo(4))), step)
        assertTrue(controller.awaitingRaiseAll)
        assertTrue(!controller.finished, "вопрос городу — ещё не решение")
    }

    @Test
    fun `the city declining leaves nobody eliminated with a tie reason`() {
        val controller = VoteController(state(civilians(5), raiseAllOnTie = true), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()

        val step = controller.answerRaiseAll(false)

        assertEquals(VoteStep.Decided(emptyList(), VoteEnd.TIE_UNRESOLVED), step)
        assertTrue(controller.finished)
    }

    @Test
    fun `a lawyer's client stays seated with a protected reason, not a tie reason`() {
        val protected = SeatNo(3)
        val controller = VoteController(state(civilians(5), voteProtected = setOf(protected)), catalog)
        controller.castVote(SeatNo(1), protected)
        controller.castVote(SeatNo(2), protected)
        controller.castVote(SeatNo(4), SeatNo(5))

        val step = controller.finishRound()

        assertEquals(VoteStep.Decided(emptyList(), VoteEnd.PROTECTED), step)
        assertTrue(
            step is VoteStep.Decided && step.reason != VoteEnd.TIE_UNRESOLVED,
            "«город не поднял» и «адвокат прикрыл» — разные причины, экран не должен их путать",
        )
        assertEquals(
            listOf(protected),
            controller.leaders,
            "`Decided` не называет прикрытого — экран берёт его отсюда, чтобы сказать «3 прикрыт»",
        )
    }

    /**
     * Раньше здесь лишний голос подделывался повторным `castVote` от того же места —
     * при счётчиках так и выглядел просчёт ведущего. Поимённый ввод такой круг построить
     * не даёт: голосующих не больше, чем живых, каждый голосует не больше раза, и сумма
     * весов по построению не превышает потолок `VoteResolver.warnings`. Предупреждение
     * остаётся живым правилом движка (оно проверено в `VoteResolverTest`), но этот экран
     * его больше не может нарушить — запрет сильнее предупреждения, и тест держит именно
     * запрет, а не его былую диагностику.
     */
    @Test
    fun `a full table of named ballots still fits under the ceiling, warning free`() {
        val players = civilians(2) + PlayerState(SeatNo(3), "И3", roleId = BuiltInRoles.MAYOR)
        val controller = VoteController(state(players), catalog)
        controller.castVote(SeatNo(1), SeatNo(2))
        controller.castVote(SeatNo(2), SeatNo(3))
        controller.castVote(SeatNo(3), SeatNo(2))

        assertTrue(controller.remainingVoters.isEmpty(), "проголосовали все, больше некому")
        assertTrue(
            VoteResolver.warnings(state(players), catalog, VoteRound(controller.standing, controller.tally)).isEmpty(),
        )

        val step = controller.finishRound()
        assertTrue(step is VoteStep.Decided, "предупреждения не блокируют подведение круга")
    }

    @Test
    fun `not everyone has to vote — abstentions do not hold up the round`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))

        assertEquals(listOf(2, 3, 4, 5).map { SeatNo(it) }, controller.remainingVoters)

        val step = controller.finishRound()
        assertEquals(VoteStep.Decided(listOf(SeatNo(3)), VoteEnd.ELIMINATED), step)
    }

    @Test
    fun `the rounds handed on for the archive are the ones that were played, weighted`() {
        val players = civilians(4) + PlayerState(SeatNo(5), "И5", roleId = BuiltInRoles.MAYOR)
        val controller = VoteController(state(players, raiseAllOnTie = true), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()
        controller.castVote(SeatNo(5), SeatNo(3))
        controller.castVote(SeatNo(1), SeatNo(4))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()
        controller.answerRaiseAll(true)

        assertEquals(
            listOf(
                VoteRound(emptyList(), mapOf(SeatNo(3) to 1, SeatNo(4) to 1)),
                VoteRound(listOf(SeatNo(3), SeatNo(4)), mapOf(SeatNo(3) to 2, SeatNo(4) to 2)),
            ),
            controller.rounds,
        )
        assertEquals(true, controller.raiseAllAnswer)
    }

    @Test
    fun `the mayor's vote counts as two, applied when it is cast`() {
        val players = civilians(4) + PlayerState(SeatNo(5), "И5", roleId = BuiltInRoles.MAYOR)
        val controller = VoteController(state(players), catalog)

        controller.castVote(voter = SeatNo(5), target = SeatNo(2))

        assertEquals(2, controller.tally[SeatNo(2)], "голос мэра весит дважды уже в момент ввода")
    }

    @Test
    fun `a third round never reaches the resolver`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(3))
        val step = controller.finishRound()

        assertTrue(controller.finished)

        // The resolver never sees a third round — but not because a repeat kills the game:
        // it answers the same step again, untouched.
        val again = controller.finishRound()

        assertEquals(step, again, "a repeated tap finished the round again — the resolver got a third one")
        assertEquals(2, controller.round, "the repeat started a new round")
        assertEquals(VoteOutcome.Decided(step as VoteStep.Decided), controller.outcome, "the repeat rewrote the outcome")
    }

    // --- Город отказывается голосовать ([[what-computes-what#The town may refuse to vote]]) ---

    @Test
    fun `the skip is not on offer unless the table enabled it`() {
        val controller = VoteController(state(civilians(6), skipVoteOnMajority = false), catalog)

        assertFalse(controller.skipOffered, "стол правило не включал — кнопке неоткуда взяться")
        assertFalse(controller.canPutSkipToCity)
        assertFailsWith<IllegalStateException> {
            controller.putSkipToTheCity(setOf(1, 2, 3, 4, 5, 6).map(::SeatNo).toSet())
        }
    }

    /**
     * Тот самый тест, ради которого пропуск считается отдельно от круга: мэр здесь одна
     * голова, хотя в том же голосовании его рука стоит двух. Если кто-то позже «унифицирует»
     * подсчёт и применит `weightOf`, три головы превратятся в четыре голоса и пропуск
     * пройдёт там, где по правилам не проходит.
     */
    @Test
    fun `the mayor is one head in the skip, not two`() {
        val players = civilians(5) + PlayerState(SeatNo(6), "И6", roleId = BuiltInRoles.MAYOR)
        val controller = VoteController(state(players, skipVoteOnMajority = true), catalog)

        val carried = controller.putSkipToTheCity(setOf(SeatNo(1), SeatNo(2), SeatNo(6)))

        assertFalse(carried, "трое из шести — половина, а не большинство, даже если один из них мэр")
        assertFalse(controller.finished)
        assertEquals(2, controller.weightOf(SeatNo(6)), "в обычном круге тот же мэр по-прежнему весит два")
    }

    @Test
    fun `a skip that misses the majority leaves the round exactly where it stood`() {
        val controller = VoteController(state(civilians(6), skipVoteOnMajority = true), catalog)
        controller.castVote(voter = SeatNo(1), target = SeatNo(4))
        controller.castVote(voter = SeatNo(2), target = SeatNo(4))

        val carried = controller.putSkipToTheCity(setOf(SeatNo(1), SeatNo(3), SeatNo(5)))

        assertFalse(carried)
        assertFalse(controller.finished, "не набралось — голосование продолжается")
        assertEquals(mapOf(SeatNo(1) to SeatNo(4), SeatNo(2) to SeatNo(4)), controller.ballots)
        assertEquals(mapOf(SeatNo(4) to 2), controller.tally)
        assertEquals(listOf(3, 4, 5, 6).map { SeatNo(it) }, controller.remainingVoters)
        assertEquals(1, controller.round)
        assertTrue(controller.canPutSkipToCity, "вопрос можно задать снова")
    }

    @Test
    fun `a carried skip decides the vote with an outcome no VoteEnd has`() {
        val controller = VoteController(state(civilians(6), skipVoteOnMajority = true), catalog)
        controller.castVote(voter = SeatNo(1), target = SeatNo(4))

        val carried = controller.putSkipToTheCity(setOf(SeatNo(1), SeatNo(2), SeatNo(3), SeatNo(5)))

        assertTrue(carried, "четверо из шести — большинство")
        assertTrue(controller.finished)
        assertEquals(VoteOutcome.Skipped(votesFor = 4), controller.outcome)
        assertNull(
            controller.result,
            "«город отказался» — пятый исход: ни одна из четырёх причин VoteEnd его не описывает",
        )
        assertFalse(controller.canPutSkipToCity, "исход уже есть, спрашивать больше нечего")
        assertNull(controller.finishRound(), "there was no round — nothing to finish, but nothing to crash on either")
    }

    @Test
    fun `only the living raise a hand for the skip`() {
        val players = civilians(5) + PlayerState(SeatNo(6), "И6", roleId = BuiltInRoles.CIVILIAN, alive = false)
        val controller = VoteController(state(players, skipVoteOnMajority = true), catalog)

        assertFailsWith<IllegalStateException> {
            controller.putSkipToTheCity(setOf(SeatNo(1), SeatNo(2), SeatNo(3), SeatNo(6)))
        }
    }

    /**
     * Экран печатает «нужно K» своим числом, а проходит пропуск по порогу движка. Два
     * места, где живёт одно правило, обязаны сходиться — иначе экран пообещает то,
     * чего резолвер не подтвердит.
     */
    @Test
    fun `the number the screen names is exactly the number that carries`() {
        for (size in 3..12) {
            val table = state(civilians(size), skipVoteOnMajority = true)
            val needed = VoteController(table, catalog).skipNeeded

            assertTrue(VoteResolver.skipCarries(table, needed), "при $size живых $needed должно проходить")
            assertFalse(VoteResolver.skipCarries(table, needed - 1), "при $size живых ${needed - 1} проходить не должно")
        }
    }

    @Test
    fun `the skip is not on offer while the city is answering raise-all`() {
        val controller = VoteController(state(civilians(6), raiseAllOnTie = true, skipVoteOnMajority = true), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()

        assertTrue(controller.awaitingRaiseAll)
        assertFalse(controller.canPutSkipToCity, "город отвечает на другой вопрос — этот ждёт")
    }
    /**
     * **Порядок бюллетеней — договор, а не случайность реализации.** На нём стоит кнопка
     * «Отменить голос»: она снимает **последнюю записанную** руку, и «последняя» берётся
     * из порядка [VoteController.ballots], а не из второго списка рядом.
     *
     * Проверяется и то, что снятие с повторной подачей ставит место в конец: ведущий,
     * исправивший голос, ждёт, что следующее «отменить» снимет именно это исправление.
     */
    @Test
    fun `ballots keep the order the hands were recorded in`() {
        val controller = VoteController(state(civilians(6)), catalog)

        controller.castVote(SeatNo(4), SeatNo(1))
        controller.castVote(SeatNo(2), SeatNo(3))
        controller.castVote(SeatNo(6), SeatNo(1))

        assertEquals(
            listOf(SeatNo(4), SeatNo(2), SeatNo(6)),
            controller.ballots.keys.toList(),
            "порядок бюллетеней не порядок подачи — «отменить голос» снимет не ту руку",
        )

        controller.retractVote(SeatNo(2))
        controller.castVote(SeatNo(2), SeatNo(5))

        assertEquals(
            listOf(SeatNo(4), SeatNo(6), SeatNo(2)),
            controller.ballots.keys.toList(),
            "переподанный голос обязан встать в конец: он и есть последний записанный",
        )
        assertEquals(SeatNo(5), controller.ballots.values.last(), "снялась не та рука")
    }

    /**
     * Голоса **взвешены**, а рук — столько, сколько людей. Мэр отдаёт один голос весом два,
     * и две строки экрана обязаны разойтись: «подано 2» при «отдано 1 из 4».
     */
    @Test
    fun `a cast hand is one hand even when its vote weighs two`() {
        val mayor = listOf(PlayerState(SeatNo(1), "Мэр", roleId = BuiltInRoles.MAYOR)) +
            (2..4).map { PlayerState(SeatNo(it), "И$it", roleId = BuiltInRoles.CIVILIAN) }
        val controller = VoteController(state(mayor), catalog)

        controller.castVote(SeatNo(1), SeatNo(3))

        assertEquals(2, controller.votesCast, "вес мэра обязан считаться в поданных")
        assertEquals(1, controller.ballots.size, "рука у мэра одна, сколько бы ни весил его голос")
    }

    // ── Ввод счётом ──────────────────────────────────────────────────────────────

    /**
     * **Счёт вводится там, где голос весит один, и нигде больше.**
     *
     * Мэр голосует за двоих, и приложение знает об этом ровно пока знает, **кто** голосовал.
     * В счёте головы неотличимы, и вес пришлось бы перекладывать на ведущего — то есть
     * возвращать ему ту самую арифметику, ради которой пульт и заведён.
     */
    @Test
    fun `счётом собирают только стол, где голос весит один`() {
        val plain = VoteController(state(civilians(5)), catalog)
        assertTrue(plain.countableTable, "стол из мирных вдруг перестал считаться головами")
        plain.setByCount(true)
        assertTrue(plain.byCount)

        val withMayor = VoteController(
            state(
                listOf(PlayerState(SeatNo(1), "Мэр", roleId = BuiltInRoles.MAYOR)) +
                    (2..5).map { PlayerState(SeatNo(it), "И$it", roleId = BuiltInRoles.CIVILIAN) },
            ),
            catalog,
        )
        assertFalse(withMayor.countableTable, "стол с мэром предлагает счёт, которым его не собрать")
        assertFailsWith<IllegalStateException> { withMayor.setByCount(true) }
    }

    /**
     * **Способ ввода не меняют посреди круга.** Половина голосов поимённо и половина
     * счётом — это счёт, который никто не сможет проверить, и разойдётся он молча:
     * оба хранилища по отдельности верны.
     */
    @Test
    fun `способ ввода не меняется посреди круга`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(SeatNo(1), SeatNo(2))

        assertFailsWith<IllegalStateException> { controller.setByCount(true) }
    }

    /**
     * **Потолок счёта — число живых, и он единственный.** Поимённый ввод держит это
     * по построению (место голосует один раз), а счёт держать нечем, кроме проверки:
     * ведущий, промахнувшийся по «+», иначе увёл бы со стола не того.
     */
    @Test
    fun `поднятых рук не бывает больше, чем живых`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.setByCount(true)

        controller.setVotes(SeatNo(2), 3)
        controller.setVotes(SeatNo(3), 2)
        assertEquals(5, controller.handsRaised)

        assertFailsWith<IllegalArgumentException> { controller.setVotes(SeatNo(4), 1) }
        // Свой же голос переставить можно: потолок считает соседей, а не прежнее значение.
        controller.setVotes(SeatNo(3), 1)
        assertEquals(4, controller.handsRaised)
    }

    /**
     * **Круг, собранный счётом, решается тем же резолвером и тем же способом.** Это и есть
     * довод за то, что режим — способ ввода, а не правило игры: `VoteRound` хранит счёт
     * по кандидатам, а не список поднявших руку, и записанная партия от режима не отличается.
     */
    @Test
    fun `круг счётом решается так же, как поимённый`() {
        val byName = VoteController(state(civilians(5)), catalog)
        listOf(SeatNo(1), SeatNo(3), SeatNo(4)).forEach { byName.castVote(it, SeatNo(2)) }
        val byNameStep = byName.finishRound()

        val byCount = VoteController(state(civilians(5)), catalog)
        byCount.setByCount(true)
        byCount.setVotes(SeatNo(2), 3)
        val byCountStep = byCount.finishRound()

        assertEquals(byNameStep, byCountStep, "один и тот же круг решился по-разному")
    }

    /**
     * **Счёт про имена ничего не знает, и список ждущих в нём пуст не от полноты.**
     * Экран обязан различать одно от другого по режиму, а не по пустоте списка, — иначе
     * он скажет «все проголосовали» там, где не знает вовсе.
     */
    @Test
    fun `в режиме счёта имён нет`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.setByCount(true)
        controller.setVotes(SeatNo(2), 2)

        assertTrue(controller.remainingVoters.isEmpty(), "счёт вдруг знает, кто ещё не голосовал")
        assertTrue(controller.votersFor(SeatNo(2)).isEmpty(), "счёт вдруг знает, кто голосовал")
        assertEquals(2, controller.tally[SeatNo(2)], "счёт не доехал до итога круга")
    }

    // --- A repeated tap (rule: a repeat answers what the first tap answered) ---

    /**
     * **A control's disabled state lags the redraw that would show it.**
     *
     * A frame or two passes between a tap and the next frame, and while the outgoing node
     * still finishes its own motion it also sits on top of the incoming one. Both taps reach
     * the controller, and the second one used to meet a `check` — that is, kill the game
     * mid-day. The tests below hold the one rule that closes it: a repeated call changes
     * nothing and answers what the first one answered.
     */
    @Test
    fun `a second finishRound answers with the same step`() {
        val controller = VoteController(state(civilians(5), raiseAllOnTie = true), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        val first = controller.finishRound()

        val second = controller.finishRound()

        assertEquals(VoteStep.RaiseAll(listOf(SeatNo(3), SeatNo(4))), first)
        assertEquals(first, second, "the second tap did not answer with the same step")
        assertTrue(controller.awaitingRaiseAll, "the second tap moved the vote off the question to the city")
        assertEquals(3, controller.round, "the second tap started an extra round")
    }

    @Test
    fun `a second answer to the city does not replay the first`() {
        val controller = VoteController(state(civilians(5), raiseAllOnTie = true), catalog)
        repeat(2) {
            controller.castVote(SeatNo(1), SeatNo(3))
            controller.castVote(SeatNo(2), SeatNo(4))
            controller.finishRound()
        }
        val answered = controller.answerRaiseAll(false)

        // A tap on the opposite button: both sit next to each other on screen, and the
        // fading question caught a finger that was already aimed at the verdict.
        val again = controller.answerRaiseAll(true)

        assertEquals(VoteStep.Decided(emptyList(), VoteEnd.TIE_UNRESOLVED), answered)
        assertEquals(answered, again, "the second answer rewrote the outcome — the city answered twice")
        assertEquals(false, controller.raiseAllAnswer, "the second tap became the city's answer, not the table's vote")
    }

    @Test
    fun `answering a question nobody asked breaks nothing`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))

        assertNull(controller.answerRaiseAll(true), "there was no question — no answer to come from it")
        assertNull(controller.outcome, "an answer to a question never asked decided the vote")
        assertNull(controller.raiseAllAnswer)
    }

    @Test
    fun `a second skip answers with the same thing the first one did`() {
        val controller = VoteController(state(civilians(6), skipVoteOnMajority = true), catalog)
        val voters = setOf(SeatNo(1), SeatNo(2), SeatNo(3), SeatNo(5))
        val carried = controller.putSkipToTheCity(voters)

        val again = controller.putSkipToTheCity(voters)

        assertTrue(carried)
        assertTrue(again, "the second tap said the skip did not carry — it did")
        assertEquals(VoteOutcome.Skipped(votesFor = 4), controller.outcome, "the second tap rewrote the outcome")
    }

    @Test
    fun `a skip after a decided vote does not kill the game`() {
        val controller = VoteController(state(civilians(6), skipVoteOnMajority = true), catalog)
        controller.castVote(SeatNo(1), SeatNo(4))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()
        val decided = controller.outcome

        assertFalse(
            controller.putSkipToTheCity(setOf(SeatNo(1), SeatNo(2), SeatNo(3), SeatNo(5))),
            "the vote ended with a round, not a refusal to vote",
        )
        assertEquals(decided, controller.outcome, "a late skip tap rewrote the outcome")
    }

    @Test
    fun `votes after the outcome are neither accepted nor a crash`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(3))
        controller.finishRound()
        val settled = controller.tally

        controller.castVote(SeatNo(4), SeatNo(5))

        assertEquals(settled, controller.tally, "a vote past the outcome changed the tally it should not reach")
    }

    // --- Inputs the repeat fix was never fed ---

    /**
     * A third tap is a repeat of a repeat. The second-tap tests above hold the second one; a door
     * that kept a flag of "answered once already" would pass them and fail here.
     */
    @Test
    fun `a third tap on each closing door answers what the first one answered`() {
        val decided = VoteController(state(civilians(5)), catalog)
        decided.castVote(SeatNo(1), SeatNo(3))
        decided.castVote(SeatNo(2), SeatNo(3))
        val step = decided.finishRound()
        assertTrue(decided.finished, "precondition: the round did not close the vote — the probe looks at nothing")
        val played = decided.rounds
        repeat(2) { assertEquals(step, decided.finishRound(), "a repeated finishRound answered something else") }
        assertEquals(played, decided.rounds, "a repeat reached the resolver as another round")

        val asked = VoteController(state(civilians(5), raiseAllOnTie = true), catalog)
        repeat(2) {
            asked.castVote(SeatNo(1), SeatNo(3))
            asked.castVote(SeatNo(2), SeatNo(4))
            asked.finishRound()
        }
        val answer = asked.answerRaiseAll(false)
        assertTrue(asked.finished, "precondition: the city's answer did not close the vote — the probe looks at nothing")
        repeat(2) { assertEquals(answer, asked.answerRaiseAll(true), "a repeated answer to the city rewrote the first") }
        assertEquals(false, asked.raiseAllAnswer, "a repeat became the city's answer")

        val skipped = VoteController(state(civilians(6), skipVoteOnMajority = true), catalog)
        val hands = setOf(SeatNo(1), SeatNo(2), SeatNo(3), SeatNo(5))
        assertTrue(skipped.putSkipToTheCity(hands), "precondition: the skip did not carry — the probe looks at nothing")
        val outcome = skipped.outcome
        repeat(2) { assertTrue(skipped.putSkipToTheCity(hands), "a repeated skip said the skip did not carry") }
        assertEquals(outcome, skipped.outcome, "a repeated skip rewrote the outcome")
    }

    /**
     * Every other control of the vote screen can still fire into a closed vote — a sheet confirmed
     * in the frame the outcome replaced it, the undo row, the host's input mode arriving late — and
     * a repeat of the closing tap can land between them. None of it may reach what the vote records.
     */
    @Test
    fun `a repeat interleaved with the other controls of a closed vote changes nothing`() {
        val controller = VoteController(state(civilians(6), skipVoteOnMajority = true), catalog)
        controller.castVote(SeatNo(1), SeatNo(4))
        controller.castVote(SeatNo(2), SeatNo(4))
        val step = controller.finishRound()
        assertTrue(controller.finished, "precondition: the round did not close the vote — the probe looks at nothing")
        fun recorded() = listOf(
            controller.rounds, controller.ballots, controller.tally, controller.outcome,
            controller.raiseAllAnswer, controller.skipVoters, controller.byCount,
        )
        val closed = recorded()

        controller.castVote(SeatNo(3), SeatNo(5))
        assertEquals(step, controller.finishRound(), "a repeat after a stale ballot answered something else")
        controller.retractVote(SeatNo(1))
        controller.setByCount(true)
        controller.setVotes(SeatNo(4), 1)
        assertEquals(step, controller.finishRound(), "a repeat after a stale count answered something else")
        assertFalse(controller.putSkipToTheCity(setOf(SeatNo(1), SeatNo(2), SeatNo(3), SeatNo(5))), "a skip after the verdict carried")
        assertEquals(step, controller.answerRaiseAll(true), "an answer nobody was asked for rewrote the verdict")

        assertEquals(closed, recorded(), "a control fired into the closed vote changed what it records")
    }
}
