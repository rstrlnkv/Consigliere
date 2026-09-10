package me.strlnkv.mafia.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * **Что обязано быть верно в любой партии, на любом шаге.**
 *
 * `GameFuzzTest` уже играет тысячи партий и проверяет две вещи: партия кончается, мертвец
 * имеет причину смерти. Обе — про исход. Здесь проверяется **ход**: свойства, которые
 * нарушить можно посреди партии, а заметить — только если смотреть на каждый шаг.
 *
 * Инвариант отличается от правила тем, что его не нужно знать заранее. «Шериф проверяет
 * дона и видит чёрного» — правило, и оно живёт в своём тесте. «Мёртвый не оживает» —
 * инвариант: он верен при любых правилах, и его нарушение всегда дефект, чем бы его
 * ни объясняли.
 *
 * Партии воспроизводимы по зерну: упавший инвариант перезапускается той же командой
 * и той же партией, а не «иногда красным».
 */
class InvariantFuzzTest {

    /**
     * The properties checked **after every phase** of a thousand games are the numbered comments in `checkStep` — count them, do not read a number here.
     *
     * Проверять их в конце бессмысленно: партия, в которой мертвец ожил на третьей ночи
     * и снова умер на пятой, в конце выглядит безупречно.
     */
    @Test
    fun `invariants hold at every step of every game`() {
        repeat(GAMES) { seed ->
            val random = Random(seed)
            val game = startedGame(random)
            var previous = game.state
            var phases = 0

            while (game.winState() == WinState.Continue) {
                if (++phases > MAX_PHASES) fail("зерно $seed: партия не кончилась за $MAX_PHASES фаз")
                step(game, random)
                checkStep(seed, previous, game.state)
                previous = game.state
            }

            // Победа не отменяется: досчитав ту же ленту ещё раз, получаем тот же ответ.
            val replayed = Game.from(game.events)
            assertEquals(game.winState(), replayed.winState(), "зерно $seed: победитель зависит от того, кто считает")
            assertEquals(game.state, replayed.state, "зерно $seed: повторная свёртка дала другое состояние")
        }
    }

    private fun checkStep(seed: Int, before: GameState, after: GameState) {
        // 1. Мёртвый не оживает. Обратное — не «странность», а испорченная партия:
        //    ведущий уже объявил человека выбывшим вслух.
        val revived = before.players.filter { !it.alive }
            .filter { p -> after.players.first { it.seat == p.seat }.alive }
        assertTrue(revived.isEmpty(), "зерно $seed: ожили места ${revived.map { it.seat.value }}")

        // 2. Причина смерти не переписывается. Раз объявлена — так и останется в архиве.
        for (p in before.players.filter { it.death != null }) {
            val now = after.players.first { it.seat == p.seat }
            assertEquals(p.death, now.death, "зерно $seed: причина смерти места ${p.seat.value} изменилась")
        }

        // 3. Роль не меняется после раздачи. Партия читается ролями, с которыми её сдали.
        for (p in before.players) {
            val now = after.players.first { it.seat == p.seat }
            assertEquals(p.roleId, now.roleId, "зерно $seed: у места ${p.seat.value} сменилась роль")
        }

        // 4. Живых не становится больше.
        assertTrue(
            after.alivePlayers.size <= before.alivePlayers.size,
            "зерно $seed: живых стало больше — было ${before.alivePlayers.size}, стало ${after.alivePlayers.size}",
        )

        // 5. Потраченная способность не возвращается: `usedAbilities` только растёт.
        for (p in before.players) {
            val now = after.players.first { it.seat == p.seat }
            assertTrue(
                now.usedAbilities.containsAll(p.usedAbilities),
                "зерно $seed: у места ${p.seat.value} вернулась потраченная способность",
            )
        }

        // 6. Состав стола не меняется: мест столько же и те же самые.
        assertEquals(
            before.players.map { it.seat },
            after.players.map { it.seat },
            "зерно $seed: за столом сменились места",
        )

        // 8. Фол не забывается: счёт места только растёт. Забытый фол — это порог,
        //    до которого место не дойдёт никогда, то есть выключенное правило стола.
        for ((seat, count) in before.fouls) {
            assertTrue(
                after.foulsOf(seat) >= count,
                "зерно $seed: у места ${seat.value} счёт фолов упал с $count до ${after.foulsOf(seat)}",
            )
        }

        // 9. Порог стола не переступают: живого места с фолами не меньше порога не бывает.
        if (after.config.foulLimit > 0) {
            val over = after.players.filter { it.alive && after.foulsOf(it.seat) >= after.config.foulLimit }
            assertTrue(
                over.isEmpty(),
                "зерно $seed: места ${over.map { it.seat.value }} живы, набрав порог ${after.config.foulLimit}",
            )
        }

        // 7. Мертвец имеет причину, живой — не имеет. Второе не менее важно: причина
        //    смерти у живого означает, что кто-то записал её раньше самой смерти.
        for (p in after.players) {
            assertEquals(
                !p.alive,
                p.death != null,
                "зерно $seed: место ${p.seat.value} — жив=${p.alive}, причина=${p.death}",
            )
        }
    }

    /**
     * **Одна и та же ночь, введённая в разном порядке, даёт побайтово равный архив.**
     *
     * Это свойство дороже, чем кажется: на нём держится и повторяемость разбора, и то,
     * что две записи одного вечера сравнимы. Ломается оно молча — множества исхода
     * канонизируются внутри резолвера, и достаточно одному из них потерять сортировку.
     */
    @Test
    fun `порядок ввода ночи не меняет архив`() {
        repeat(200) { seed ->
            val random = Random(seed)
            val direct = startedGame(random)
            if (direct.state.phase !is Phase.Night) return@repeat

            val actions = legalNight(direct.state, Random(seed))
            if (actions.size < 2) return@repeat

            val shuffled = startedGame(Random(seed))
            direct.commitNight(actions)
            shuffled.commitNight(actions.shuffled(Random(seed + 1)))

            assertEquals(
                EventCodec.encode(direct.events),
                EventCodec.encode(shuffled.events),
                "зерно $seed: порядок ввода заявок изменил архив",
            )
        }
    }

    // ── Ход партии ───────────────────────────────────────────────────────────────

    private fun step(game: Game, random: Random) {
        giveSomeFouls(game, random)
        // Фол мог вывести последнее место чужой команды — партия решена, и дальше ходить
        // некуда. Фасад такой ход не примет, и правильно сделает.
        if (game.winState() != WinState.Continue) return
        when (game.state.phase) {
            is Phase.Night -> game.commitNight(legalNight(game.state, random))
            is Phase.Day -> playDay(game, random)
            else -> fail("неожиданная фаза ${game.state.phase}")
        }
    }

    /**
     * **Фолы даются посреди партии, а не отдельным сюжетом.**
     *
     * Так они и случаются за столом: ведущий даёт фол в любой момент — во время речи,
     * во время голосования, ночью за разговор. Перебор, дающий их только днём, проверял бы
     * не механику, а собственное расписание.
     *
     * Жребий редкий намеренно: партия, где каждое место выбывает по фолам, не доходит
     * ни до одной ночи и проверяет только сами фолы.
     */
    private fun giveSomeFouls(game: Game, random: Random) {
        if (random.nextInt(4) != 0) return
        val alive = game.state.alivePlayers.map { it.seat }
        if (alive.isEmpty()) return
        val seat = alive.random(random)
        // Дисквалифицирующие реже: иначе стол пустеет раньше, чем случается вторая ночь.
        val reason = if (random.nextInt(12) == 0) {
            FoulReason.disqualifying.random(random)
        } else {
            FoulReason.counted.random(random)
        }
        if (reason.disqualifying || game.state.config.foulLimit > 0) game.giveFoul(seat, reason)
    }

    /**
     * **День всеми путями, а не одним.**
     *
     * Прежде перебор выставлял одного кандидата и вешал его: замер покрытия показал, что
     * из четырёх исходов дня случались два (`ELIMINATED`, `PROTECTED`), а перестрелка,
     * «поднимать всех», неразрешённое равенство и отказ города не случались **никогда**.
     * Весь `VoteResolver` проверялся штучными тестами и одной партией, сыгранной руками.
     *
     * Пути выбираются жребием, но каждый доигрывается до конца: день записывается одним
     * событием, когда он дописан, и фасад незаконченный не принимает.
     */
    private fun playDay(game: Game, random: Random) {
        val alive = game.state.alivePlayers.map { it.seat }
        when {
            // Город расходится, не голосуя.
            random.nextInt(8) == 0 -> game.endDay()

            // Кандидата выставили, а рук не подняли ни одной — нулевой круг. Четвёртый
            // и последний исход дня; без него `NOBODY_VOTED` не случался в переборе ни разу.
            random.nextInt(7) == 0 -> {
                val victim = alive.random(random)
                game.commitVote(listOf(VoteRound(listOf(victim), mapOf(victim to 0))))
            }

            // Город отказывается голосовать — путь, которого перебор не знал вовсе.
            game.state.config.skipVoteOnMajority && random.nextInt(6) == 0 ->
                game.skipVote(votesFor = alive.size)

            // Равенство: двое кандидатов, голоса поровну. Дальше перестрелка, потом
            // «поднимать всех» — и ответ города жребием, чтобы обе ветки случались.
            alive.size >= 4 && random.nextInt(3) == 0 -> {
                val pair = alive.shuffled(random).take(2)
                val tie = VoteRound(pair, pair.associateWith { 1 })
                val rounds = mutableListOf(tie)
                var step = VoteResolver.next(game.state, rounds)
                var guard = 0
                while (step is VoteStep.Runoff && guard++ < 3) {
                    rounds += VoteRound(step.candidates, step.candidates.associateWith { 1 })
                    step = VoteResolver.next(game.state, rounds)
                }
                when (step) {
                    is VoteStep.RaiseAll -> game.commitVote(rounds, raiseAllAnswer = random.nextBoolean())
                    is VoteStep.Decided -> game.commitVote(rounds)
                    // Перестрелка не сошлась за три круга — день доигрывается обычным
                    // кругом, а не бросается: незаконченный день фасад не примет.
                    is VoteStep.Runoff -> {
                        val victim = alive.random(random)
                        game.commitVote(listOf(VoteRound(listOf(victim), mapOf(victim to alive.size))))
                    }
                }
            }

            else -> {
                val victim = alive.random(random)
                game.commitVote(listOf(VoteRound(listOf(victim), mapOf(victim to alive.size))))
            }
        }
    }

    private fun legalNight(state: GameState, random: Random): List<NightAction> =
        NightPlanner.plan(state, catalog).mapNotNull { step ->
            val actor = step.actorSeats.random(random)
            val targets = NightPlanner.allowedTargets(state, catalog, step, actor)
            if (targets.isEmpty()) null else NightAction(actor, step.roleId, step.abilityIndex, targets.random(random))
        }

    private fun startedGame(random: Random): Game {
        val playerCount = random.nextInt(5, 17)
        // Половина партий идёт подсказанным составом (так играют за столом), половина —
        // случайным из всего каталога: подсказчик знает восемь ролей из двадцати одной,
        // и без второй половины тринадцать механик не проверялись бы никогда.
        val (roster, roles) = if (random.nextBoolean()) {
            val suggested = RosterSuggester.suggest(playerCount)
            suggested to suggested.flatMap { (id, n) -> List(n) { id } }.shuffled(random)
        } else {
            RandomRoster.seats(playerCount, random)
        }
        val game = Game(catalog)
        game.start(
            config = TableConfig(
                roster,
                raiseAllOnTie = random.nextBoolean(),
                skipVoteOnMajority = random.nextBoolean(),
                // Порог берётся из тех, по которым играют: регламентные четыре, клубные три
                // и ноль — «фолы не считаем». Ноль обязателен: при нём счётный фол вообще
                // не принимается, и путь этот проверяется только тут.
                foulLimit = listOf(0, 3, 4).random(random),
            ),
            seats = roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "И${i + 1}") },
            roles = roster.keys.map { catalog.role(it) },
        )
        game.assignRoles(roles.mapIndexed { i, r -> SeatNo(i + 1) to r }.toMap())
        return game
    }

    private val catalog = RoleCatalog.builtIn()

    private companion object {
        const val GAMES = 1000
        const val MAX_PHASES = 200
    }
}
