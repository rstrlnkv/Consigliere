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
     * Семь свойств, проверяемых **после каждой фазы** тысячи партий.
     *
     * Проверять их в конце бессмысленно: партия, в которой мертвец ожил на третьей ночи
     * и снова умер на пятой, в конце выглядит безупречно.
     */
    @Test
    fun `в любой партии на любом шаге держатся семь свойств`() {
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
        when (game.state.phase) {
            is Phase.Night -> game.commitNight(legalNight(game.state, random))
            is Phase.Day -> {
                val alive = game.state.alivePlayers.map { it.seat }
                if (random.nextInt(5) == 0) {
                    game.endDay()
                } else {
                    val victim = alive.random(random)
                    game.commitVote(listOf(VoteRound(listOf(victim), mapOf(victim to alive.size))))
                }
            }
            else -> fail("неожиданная фаза ${game.state.phase}")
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
            config = TableConfig(roster, raiseAllOnTie = random.nextBoolean()),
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
