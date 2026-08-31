package me.strlnkv.mafia.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * **Враждебный перебор: фасаду подсовывают то, чего быть не может.**
 *
 * `GameFuzzTest` играет тысячи партий и строит ночи **из плана**, то есть проверяет только
 * законный вход. Это его работа, и по построению он не может увидеть ни одной дыры фасада:
 * все четыре, найденные разбором, лежали ровно там, куда он не ходит.
 *
 * Здесь наоборот. Заявки собираются нарочно кривыми: чужая роль, чужое место, потраченная
 * способность, цель вне правил, номер способности за краем списка, две заявки одной
 * способностью. От фасада требуется **ровно одно поведение** — отказать, назвав причину,
 * и ничего не записать.
 *
 * Разница между «отказал» и «упал» здесь не педантизм. Отказ ведущий видит строкой и
 * исправляет; падение уносит экран посреди ночи, а `IndexOutOfBoundsException` из глубины
 * резолвера вдобавок не говорит, что именно ведущий сделал не так.
 */
class FacadeFuzzTest {

    /**
     * **Кривая заявка отказывается, а не роняет ночь, и партия остаётся нетронутой.**
     *
     * Проверяется тройка: тип исключения (`IllegalArgumentException` — «так нельзя»,
     * а не `IndexOutOfBounds` — «мы посчитали не глядя»), непустая причина и то, что
     * лента событий не выросла.
     */
    @Test
    fun `кривая ночная заявка получает отказ, а не падение`() {
        var refused = 0

        repeat(SEEDS) { seed ->
            val random = Random(seed)
            val game = startedGame(random)
            if (game.state.phase !is Phase.Night) return@repeat

            val before = game.events.size
            val bad = malformedNight(game.state, random) ?: return@repeat

            val thrown = runCatching { game.commitNight(bad) }.exceptionOrNull()
            if (thrown == null) return@repeat        // заявка случайно оказалась законной

            assertTrue(
                thrown is IllegalArgumentException || thrown is IllegalStateException,
                "seed $seed: фасад упал вместо отказа на заявке $bad — $thrown",
            )
            assertTrue(
                !thrown.message.isNullOrBlank(),
                "seed $seed: отказ без причины — ведущему нечего прочитать",
            )
            assertEquals(before, game.events.size, "seed $seed: отказанная ночь всё же записалась")
            refused++
        }

        assertTrue(refused > SEEDS / 4, "перебор почти не строит кривых заявок: отказов всего $refused")
    }

    /** Незаконченный день записать нельзя, и отказ об этом говорит. */
    @Test
    fun `незаконченный день не записывается`() {
        val game = startedGame(Random(7))
        while (game.state.phase !is Phase.Day && game.winState() == WinState.Continue) {
            game.commitNight(legalNight(game.state, Random(7)))
        }
        if (game.state.phase !is Phase.Day) return

        val alive = game.state.alivePlayers.map { it.seat }
        if (alive.size < 4) return
        val before = game.events.size

        // Голоса поровну между двумя — это перестрелка, а не итог дня.
        val tie = VoteRound(listOf(alive[0], alive[1]), mapOf(alive[0] to 1, alive[1] to 1))
        val thrown = runCatching { game.commitVote(listOf(tie)) }.exceptionOrNull()

        assertTrue(thrown is IllegalStateException, "незаконченный день записался: $thrown")
        assertEquals(before, game.events.size)
    }

    // ── Как строится кривой вход ─────────────────────────────────────────────────

    /**
     * Одна испорченная заявка из законного плана. Портится **ровно одним способом за раз**:
     * иначе отказ ничего не скажет о том, какую именно проверку он сработал.
     */
    private fun malformedNight(state: GameState, random: Random): List<NightAction>? {
        val plan = NightPlanner.plan(state, catalog)
        if (plan.isEmpty()) return null
        val step = plan.random(random)
        val actor = step.actorSeats.random(random)
        val targets = NightPlanner.allowedTargets(state, catalog, step, actor)
        if (targets.isEmpty()) return null
        val legal = NightAction(actor, step.roleId, step.abilityIndex, targets.random(random))
        val alive = state.alivePlayers.map { it.seat }

        return when (random.nextInt(6)) {
            // Чужое место: заявка от того, кто этой роли не носит.
            0 -> listOf(legal.copy(actorSeat = (alive - step.actorSeats.toSet()).randomOrNull(random) ?: return null))
            // Чужая роль: место есть, роль подставлена другая.
            1 -> listOf(legal.copy(roleId = catalog.all.map { it.id }.filterNot { it == step.roleId }.random(random)))
            // Номер способности за краем списка.
            2 -> listOf(legal.copy(abilityIndex = catalog.role(step.roleId).abilities.size + random.nextInt(1, 4)))
            // Цель вне правил: мёртвый или сам себе, если правило это запрещает.
            3 -> listOf(legal.copy(target = (alive - targets.toSet()).randomOrNull(random) ?: return null))
            // Две заявки одной способностью, разные цели.
            4 -> if (targets.size < 2) null else listOf(legal, legal.copy(target = targets.last()))
            // Место, которого за столом нет вовсе.
            else -> listOf(legal.copy(target = SeatNo(state.players.size + random.nextInt(1, 5))))
        }
    }

    private fun legalNight(state: GameState, random: Random): List<NightAction> =
        NightPlanner.plan(state, catalog).mapNotNull { step ->
            val actor = step.actorSeats.random(random)
            val targets = NightPlanner.allowedTargets(state, catalog, step, actor)
            if (targets.isEmpty()) null else NightAction(actor, step.roleId, step.abilityIndex, targets.random(random))
        }

    private fun startedGame(random: Random): Game {
        val playerCount = random.nextInt(6, 15)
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
            config = TableConfig(roster),
            seats = roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "И${i + 1}") },
            roles = roster.keys.map { catalog.role(it) },
        )
        game.assignRoles(roles.mapIndexed { i, r -> SeatNo(i + 1) to r }.toMap())
        return game
    }

    private val catalog = RoleCatalog.builtIn()

    private companion object {
        const val SEEDS = 500
    }
}
