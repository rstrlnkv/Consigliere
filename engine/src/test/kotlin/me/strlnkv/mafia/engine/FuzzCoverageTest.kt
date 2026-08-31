package me.strlnkv.mafia.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **Перебор обязан разыграть всё, что движок умеет.**
 *
 * Слой, которого не хватало больше прочих, и найден он был не рассуждением. Инвариант
 * «потраченная способность не возвращается» прошёл мутацию **зелёным**: в переборе
 * не оказалось ни одной разовой способности, и проверять было нечего. **Пустая проверка
 * выглядит точно так же, как выполненная**, и отличить их может только замер.
 *
 * Замер нашёл две дыры подряд:
 *
 * 1. Столы строились через `RosterSuggester`, а тот знает **восемь ролей из двадцати одной**.
 *    Тринадцать не играли никогда: все разовые способности, все пассивы, адвокат, судья,
 *    красотка с общей целью.
 * 2. День шёл одним путём — выставить одного и повесить. Из четырёх исходов дня случались
 *    два; перестрелка, «поднимать всех», неразрешённое равенство, нулевой круг и отказ
 *    города не случались **ни разу**, и весь `VoteResolver` держался штучными тестами.
 *
 * Поэтому покрытие здесь не отчёт, а **утверждение**: перестанет перебор доходить до какой-то
 * механики — тест покраснеет, и это будет видно сразу, а не через полгода, когда мутация
 * случайно спросит.
 */
class FuzzCoverageTest {

    @Test
    fun `перебор разыгрывает каждую роль, каждое действие и каждый исход дня`() {
        val playedRoles = mutableSetOf<RoleId>()
        val firedActions = mutableSetOf<ActionKind>()
        val voteEnds = mutableSetOf<VoteEnd>()
        var skips = 0
        val foulsGiven = mutableSetOf<FoulReason>()
        var fouledOutByLimit = 0
        var disqualified = 0

        repeat(GAMES) { seed ->
            val random = Random(seed)
            val playerCount = random.nextInt(5, 17)
            val (roster, roles) = if (random.nextBoolean()) {
                val suggested = RosterSuggester.suggest(playerCount)
                suggested to suggested.flatMap { (id, n) -> List(n) { id } }.shuffled(random)
            } else {
                RandomRoster.seats(playerCount, random)
            }
            playedRoles += roles

            val game = Game(catalog)
            game.start(
                config = TableConfig(
                    roster,
                    raiseAllOnTie = random.nextBoolean(),
                    skipVoteOnMajority = random.nextBoolean(),
                    foulLimit = listOf(0, 3, 4).random(random),
                ),
                seats = roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "И${i + 1}") },
                roles = roster.keys.map { catalog.role(it) },
            )
            game.assignRoles(roles.mapIndexed { i, r -> SeatNo(i + 1) to r }.toMap())

            var guard = 0
            while (game.winState() == WinState.Continue && guard++ < MAX_PHASES) {
                if (random.nextInt(4) == 0) {
                    val alive = game.state.alivePlayers.map { it.seat }
                    if (alive.isNotEmpty()) {
                        val seat = alive.random(random)
                        val reason = if (random.nextInt(12) == 0) {
                            FoulReason.disqualifying.random(random)
                        } else {
                            FoulReason.counted.random(random)
                        }
                        if (reason.disqualifying || game.state.config.foulLimit > 0) {
                            foulsGiven += reason
                            if (game.giveFoul(seat, reason)) {
                                if (reason.disqualifying) disqualified++ else fouledOutByLimit++
                            }
                        }
                    }
                }
                if (game.winState() != WinState.Continue) break
                when (game.state.phase) {
                    is Phase.Night -> {
                        val actions = NightPlanner.plan(game.state, catalog).mapNotNull { step ->
                            val actor = step.actorSeats.random(random)
                            val targets = NightPlanner.allowedTargets(game.state, catalog, step, actor)
                            if (targets.isEmpty()) null
                            else NightAction(actor, step.roleId, step.abilityIndex, targets.random(random))
                        }
                        actions.forEach { firedActions += catalog.role(it.roleId).abilities[it.abilityIndex].action }
                        game.commitNight(actions)
                    }
                    is Phase.Day -> {
                        val alive = game.state.alivePlayers.map { it.seat }
                        when {
                            random.nextInt(8) == 0 -> game.endDay()
                            random.nextInt(7) == 0 -> {
                                val victim = alive.random(random)
                                voteEnds += decided(game.commitVote(listOf(VoteRound(listOf(victim), mapOf(victim to 0)))))
                            }
                            game.state.config.skipVoteOnMajority && random.nextInt(6) == 0 -> {
                                game.skipVote(votesFor = alive.size)
                                skips++
                            }
                            alive.size >= 4 && random.nextInt(3) == 0 -> {
                                val pair = alive.shuffled(random).take(2)
                                val rounds = mutableListOf(VoteRound(pair, pair.associateWith { 1 }))
                                var step = VoteResolver.next(game.state, rounds)
                                var runoffs = 0
                                while (step is VoteStep.Runoff && runoffs++ < 3) {
                                    rounds += VoteRound(step.candidates, step.candidates.associateWith { 1 })
                                    step = VoteResolver.next(game.state, rounds)
                                }
                                voteEnds += when (step) {
                                    is VoteStep.RaiseAll -> decided(game.commitVote(rounds, random.nextBoolean()))
                                    is VoteStep.Decided -> decided(game.commitVote(rounds))
                                    is VoteStep.Runoff -> {
                                        val victim = alive.random(random)
                                        decided(game.commitVote(listOf(VoteRound(listOf(victim), mapOf(victim to alive.size)))))
                                    }
                                }
                            }
                            else -> {
                                val victim = alive.random(random)
                                voteEnds += decided(game.commitVote(listOf(VoteRound(listOf(victim), mapOf(victim to alive.size)))))
                            }
                        }
                    }
                    else -> break
                }
            }
        }

        assertEquals(
            emptyList(),
            catalog.all.map { it.id }.filterNot { it in playedRoles }.map { it.value },
            "эти роли перебор не разыграл ни разу — механика за ними не проверяется",
        )
        assertEquals(
            emptySet(),
            ActionKind.entries.toSet() - firedActions,
            "эти действия не сработали ни разу",
        )
        assertEquals(
            emptySet(),
            VoteEnd.entries.toSet() - voteEnds,
            "эти исходы дня не случились ни разу — путь голосования не проверяется",
        )
        assertTrue(skips > 0, "город ни разу не отказался голосовать — путь VoteSkipped мёртв в переборе")

        assertEquals(
            emptySet(),
            FoulReason.entries.toSet() - foulsGiven,
            "эти причины фола перебор не давал ни разу",
        )
        assertTrue(
            fouledOutByLimit > 0,
            "порог стола ни разу не вывел место из партии — правило, ради которого он и заведён, " +
                "в переборе мёртвое",
        )
        assertTrue(
            disqualified > 0,
            "дисквалифицирующий фол ни разу не сработал — вторая половина механики не проверяется",
        )
    }

    /** Только решённый день несёт исход; вопрос его не несёт по построению. */
    private fun decided(step: VoteStep): VoteEnd =
        (step as? VoteStep.Decided)?.reason
            ?: error("фасад вернул вопрос вместо исхода: $step")

    private val catalog = RoleCatalog.builtIn()

    private companion object {
        const val GAMES = 800
        const val MAX_PHASES = 200
    }
}
