package me.strlnkv.mafia.engine

val catalog: RoleCatalog = RoleCatalog.builtIn()

fun seat(n: Int) = SeatNo(n)

fun config(
    roster: Map<RoleId, Int>,
    firstNightIsIntro: Boolean = false,
    firstDayNoVote: Boolean = false,
    raiseAllOnTie: Boolean = true,
    skipVoteOnMajority: Boolean = false,
    factionMayShootItsOwn: Boolean = false,
    dealMode: DealMode = DealMode.MANUAL,
) = TableConfig(
    roster, dealMode, firstNightIsIntro, firstDayNoVote, raiseAllOnTie, skipVoteOnMajority, factionMayShootItsOwn,
)

/** Стол из тех же ролей, но с правилом, которое ведущий включил сам. */
fun tableAllowingOwnFire(roles: List<RoleId>): TableConfig =
    config(roles.groupingBy { it }.eachCount(), factionMayShootItsOwn = true)

/** Партия с ролями, розданными по порядку мест. Первое место — место 1. */
fun gameWith(roles: List<RoleId>, table: TableConfig? = null): GameState {
    val roster = roles.groupingBy { it }.eachCount()
    val seats = roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "Игрок ${i + 1}") }
    val events = listOf(
        tableSet(roster, seats, table),
        GameEvent.RolesAssigned(roles.mapIndexed { i, r -> SeatNo(i + 1) to r }.toMap()),
    )
    return GameReducer.fold(events, catalog)
}

/** Событие сборки стола со снимком ролей, которыми играют. */
fun tableSet(
    roster: Map<RoleId, Int>,
    seats: List<Seat>,
    table: TableConfig? = null,
    from: RoleCatalog = catalog,
) = GameEvent.TableSet(table ?: config(roster), seats, roster.keys.map { from.role(it) })

fun GameState.kill(seats: List<SeatNo>): GameState =
    seats.fold(this) { acc, s ->
        GameReducer.reduce(acc, GameEvent.PlayerRemoved(s, RemovalReason.HOST_DECISION), catalog)
    }

fun GameState.kill(seat: SeatNo): GameState = kill(listOf(seat))

/**
 * Шаг коллективной атаки — единственный, которого касается запрет стрелять в своего.
 * Ищется по способности, а не по роли: чёрные стреляют одним шагом на всех, и кто из них
 * оказался представителем, зависит от того, кто этой ночью жив.
 */
fun factionAttack(state: GameState, from: RoleCatalog = catalog): NightStep =
    NightPlanner.plan(state, from).single { step ->
        val ability = from.role(step.roleId).abilities[step.abilityIndex]
        ability.actor == Actor.FACTION && ability.action == ActionKind.ATTACK
    }
