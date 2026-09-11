package me.strlnkv.mafia.engine.play

import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.RemovalReason
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteResolver
import me.strlnkv.mafia.engine.VoteRound
import me.strlnkv.mafia.engine.VoteStep
import me.strlnkv.mafia.engine.WinState

/**
 * **Стол, за которым партию можно сыграть в одну строку — без экрана, без устройства,
 * без ожидания сборки.**
 *
 * Движок и без того чист (`:engine` не знает `android.*`, и это проверяет `PurityTest`),
 * то есть проверяется он за секунды. Не хватало другого: чтобы **партию было видно**.
 * Голый фасад заставляет собирать `TableConfig`, `Seat`, список ролей, считать
 * `abilityIndex` руками и разбирать `NightOutcome` полями — на один вопрос о правилах
 * уходило тридцать строк подготовки, и вопрос успевал забыться.
 *
 * Здесь стол собирается перечислением «место — роль», ночь пишется словами того, что
 * происходит за столом («третий стреляет в пятого»), а состояние читается расшифровкой
 * ([transcript]). Цена рассуждения о правиле падает с тридцати строк до одной, и в этом
 * весь смысл: правила игры проверяют перебором случаев, а перебор стоит ровно столько,
 * сколько стоит один случай.
 *
 * **Стенд живёт в тестах, а не в основном коде.** Он ничего не добавляет движку и ничего
 * в нём не подменяет: каждый ход идёт через тот же фасад `Game`, которым ходит приложение.
 * Стенд, обходящий фасад, показывал бы не ту игру, которую играют.
 */
class Table private constructor(
    private val game: Game,
    private val catalog: RoleCatalog,
    private val roleBySeat: Map<Int, RoleId>,
) {

    val state: GameState get() = game.state

    /** Кто ещё жив — номерами мест, по порядку. */
    val alive: List<Int> get() = state.players.filter { it.alive }.map { it.seat.value }.sorted()

    /** Чем кончилась партия, если кончилась. */
    val winner: WinState get() = game.winState()

    /** Чем кончилась партия целиком: победитель, причина и фаза. */
    fun ending() = game.ending()

    /** Последний разбор ночи — то, что ведущий объявляет утром. */
    var lastNight: NightOutcome? = null
        private set

    /** Последний ответ голосования. */
    var lastVote: VoteStep? = null
        private set

    // ── Ночь ─────────────────────────────────────────────────────────────────────

    /**
     * Ночь целиком: заявки перечисляются так, как они звучат за столом.
     *
     * `abilityIndex` считает стенд, а не вызывающий: у роли с двумя способностями (дон
     * стреляет и проверяет) он выводится из вида действия. Заставлять вызывающего помнить
     * номер способности значило бы прятать вопрос о правиле за арифметикой.
     */
    fun night(vararg claims: Claim): NightOutcome {
        val outcome = game.commitNight(claims.map { it.toAction() })
        lastNight = outcome
        return outcome
    }

    /** То же, но без проверки фасада — чтобы стенд мог **показать**, что фасад пропускает. */
    fun nightRaw(vararg actions: NightAction): NightOutcome {
        val outcome = game.commitNight(actions.toList())
        lastNight = outcome
        return outcome
    }

    /** Заявка: кто, что делает и с кем. */
    data class Claim(val by: Int, val action: ActionKind, val at: Int)

    fun shoots(by: Int, at: Int) = Claim(by, ActionKind.ATTACK, at)
    fun checks(by: Int, at: Int) = Claim(by, ActionKind.CHECK, at)
    fun heals(by: Int, at: Int) = Claim(by, ActionKind.PROTECT_NIGHT, at)
    fun blocks(by: Int, at: Int) = Claim(by, ActionKind.BLOCK, at)
    fun defends(by: Int, at: Int) = Claim(by, ActionKind.PROTECT_VOTE, at)

    /**
     * Заявка собирается **из плана ночи**, как её собирает приложение, а не из роли места.
     *
     * Разница не косметическая: коллективная способность — одна на фракцию, даже если её
     * носят разные роли, и шаг у неё записан на **ведущую** роль (наименьший `wakeOrder`).
     * Дон, стреляющий вместе с мафией, подаёт заявку от имени мафии — так устроен `NightStep`,
     * и так его читает фасад. Стенд, собиравший заявку от роли места, показывал бы игру,
     * в которую приложение не играет.
     */
    private fun Claim.toAction(): NightAction {
        val plan = NightPlanner.plan(game.state, catalog)
        val step = plan.firstOrNull { step ->
            SeatNo(by) in step.actorSeats &&
                catalog.role(step.roleId).abilities[step.abilityIndex].action == action
        }
        requireNotNull(step) { "этой ночью место $by действием $action не ходит" }
        return NightAction(SeatNo(by), step.roleId, step.abilityIndex, SeatNo(at))
    }

    /** Тот же ход, но с номером способности, выбранным вручную, — для проверок движка. */
    fun claimRaw(by: Int, ability: Int, at: Int): NightAction =
        NightAction(SeatNo(by), roleBySeat.getValue(by), ability, SeatNo(at))

    // ── День ─────────────────────────────────────────────────────────────────────

    /** Один круг: за кого сколько рук. */
    fun vote(vararg votes: Pair<Int, Int>, raiseAll: Boolean? = null): VoteStep {
        val round = VoteRound(
            candidates = votes.map { SeatNo(it.first) },
            votes = votes.associate { SeatNo(it.first) to it.second },
        )
        val step = game.commitVote(listOf(round), raiseAll)
        lastVote = step
        return step
    }

    /** Игрок ушёл из-за стола или снят ведущим. */
    fun remove(seat: Int, reason: RemovalReason = RemovalReason.LEFT_TABLE) =
        game.removePlayer(SeatNo(seat), reason)

    /**
     * **Ask how the day ended without recording it.**
     *
     * The day is recorded as one event once it is **finished**: the facade refuses on an
     * unfinished vote ("The vote is not finished: Runoff"). A runoff is not a separate event
     * but an intermediate answer, and it is asked of the resolver. The host at the table does
     * exactly this: announces the runoff, plays the second round, and only then records the
     * whole day.
     */
    fun dayStep(vararg rounds: List<Pair<Int, Int>>): VoteStep =
        VoteResolver.next(state, rounds.map(::round))

    /** Записать день целиком: все сыгранные круги и, если до него дошло, ответ на «поднимать всех». */
    fun commitDay(vararg rounds: List<Pair<Int, Int>>, raiseAll: Boolean? = null): VoteStep {
        val step = game.commitVote(rounds.map(::round), raiseAll)
        lastVote = step
        return step
    }

    private fun round(votes: List<Pair<Int, Int>>) = VoteRound(
        candidates = votes.map { SeatNo(it.first) },
        votes = votes.associate { SeatNo(it.first) to it.second },
    )

    /** День без голосования — город разошёлся или его не спрашивали. */
    fun endDay() = game.endDay()

    // ── Расшифровка ──────────────────────────────────────────────────────────────

    /**
     * Партия одной строкой на место плюс итог. Читается вслух, и в этом её работа:
     * расшифровка, которую надо разбирать глазами, не отвечает на вопрос быстрее,
     * чем сам код.
     */
    fun transcript(): String = buildString {
        appendLine("фаза: ${state.phase}")
        state.players.sortedBy { it.seat.value }.forEach { p ->
            val role = p.roleId?.let { catalog.role(it).name } ?: "без роли"
            val mark = if (p.alive) "жив " else "мёртв"
            val death = p.death?.let { " (${it.cause})" } ?: ""
            appendLine("  ${p.seat.value.toString().padStart(2)}  $mark  $role$death")
        }
        lastNight?.let { n ->
            appendLine("ночь: убиты ${n.deaths.map { it.seat.value }}, " +
                "заблокированы ${n.blocked.map { it.value }}, " +
                "проверки ${n.checks.map { "${it.checkerSeat.value}→${it.target.value}: ${it.revealed}" }}")
        }
        lastVote?.let { appendLine("день: $it") }
        appendLine("итог: $winner")
    }

    companion object {

        /**
         * Стол из перечисления «место — роль». Роли берутся встроенные, места зовутся
         * номерами: имён у стенда нет намеренно — вопрос всегда про место, а не про Лену.
         */
        fun of(vararg seats: Pair<Int, RoleId>, config: TableConfig? = null): Table {
            val catalog = RoleCatalog.builtIn()
            val roleBySeat = seats.toMap()
            val roster = roleBySeat.values.groupingBy { it }.eachCount()
            val game = Game(catalog)
            game.start(
                config = config ?: TableConfig(roster = roster),
                seats = roleBySeat.keys.sorted().map { Seat(SeatNo(it), "Место $it") },
                roles = roster.keys.map { catalog.role(it) },
            )
            game.assignRoles(roleBySeat.mapKeys { SeatNo(it.key) })
            return Table(game, catalog, roleBySeat)
        }

        /** Классическая десятка: три чёрных с доном, шериф, доктор, пятеро мирных. */
        fun classicTen(): Table = of(
            1 to BuiltInRoles.DON,
            2 to BuiltInRoles.MAFIA,
            3 to BuiltInRoles.MAFIA,
            4 to BuiltInRoles.SHERIFF,
            5 to BuiltInRoles.DOCTOR,
            6 to BuiltInRoles.CIVILIAN,
            7 to BuiltInRoles.CIVILIAN,
            8 to BuiltInRoles.CIVILIAN,
            9 to BuiltInRoles.CIVILIAN,
            10 to BuiltInRoles.CIVILIAN,
        )
    }
}
