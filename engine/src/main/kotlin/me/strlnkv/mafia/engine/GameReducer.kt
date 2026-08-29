package me.strlnkv.mafia.engine

object GameReducer {

    fun fold(events: List<GameEvent>, catalog: RoleCatalog): GameState =
        events.fold(empty()) { state, event -> reduce(state, event, catalog) }

    fun reduce(state: GameState, event: GameEvent, catalog: RoleCatalog): GameState = when (event) {

        is GameEvent.TableSet -> GameState(
            config = event.config,
            players = event.seats.map { PlayerState(seat = it.no, name = it.name) },
            phase = Phase.RoleAssignment,
        )

        is GameEvent.RolesAssigned -> state.copy(
            players = state.players.map { it.copy(roleId = event.bySeat[it.seat] ?: it.roleId) },
            phase = Phase.Night(1),
        )

        is GameEvent.NightResolved -> {
            val dead = event.outcome.deaths.associateBy { it.seat }
            state.copy(
                players = state.players.map { p ->
                    val death = dead[p.seat]
                    p.copy(
                        alive = p.alive && death == null,
                        death = death ?: p.death,
                        usedAbilities = p.usedAbilities + spentBy(p.seat, event.actions, catalog),
                        immortalityUsed = p.immortalityUsed || p.seat in event.outcome.immortalitySpent,
                    )
                },
                lastNightTargets = event.actions.associate { it.actorSeat to it.target },
                voteProtected = event.outcome.voteProtected,
                phase = Phase.Day(event.night),
            )
        }

        is GameEvent.VoteResolved -> state.copy(
            players = state.players.map { p ->
                if (p.seat in event.eliminated) {
                    p.copy(alive = false, death = Death(p.seat, DeathCause.VOTE))
                } else {
                    p
                }
            },
            voteProtected = emptySet(),
            phase = Phase.Night(event.day + 1),
        )

        is GameEvent.PlayerRemoved -> state.copy(
            players = state.players.map { p ->
                if (p.seat == event.seat) p.copy(alive = false, death = Death(p.seat, DeathCause.HOST_REMOVED)) else p
            },
        )

        is GameEvent.GameFinished -> state.copy(winner = event.winner, phase = Phase.Finished)
    }

    /** ONCE_PER_GAME тратится в момент подачи заявки, даже если её снял блок. */
    private fun spentBy(seat: SeatNo, actions: List<NightAction>, catalog: RoleCatalog): Set<Int> =
        actions.filter { it.actorSeat == seat }
            .filter { catalog.role(it.roleId).abilities[it.abilityIndex].cadence == Cadence.ONCE_PER_GAME }
            .map { it.abilityIndex }
            .toSet()

    private fun empty() = GameState(
        config = TableConfig(emptyMap()),
        players = emptyList(),
        phase = Phase.Setup,
    )
}
