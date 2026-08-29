package me.strlnkv.mafia.engine

object NightResolver {

    fun resolve(state: GameState, catalog: RoleCatalog, actions: List<NightAction>): NightOutcome {
        val aliveSeats = state.alivePlayers.map { it.seat }.toSet()
        val live = actions.filter { it.actorSeat in aliveSeats }

        val protectedBy: Map<SeatNo, SeatNo> = live
            .filter { ability(it, catalog).action == ActionKind.PROTECT_NIGHT }
            .associate { it.target to it.actorSeat }

        val attacks = live.filter { ability(it, catalog).action == ActionKind.ATTACK }

        val deaths = mutableListOf<Death>()
        val saves = mutableListOf<Save>()
        val immortalitySpent = mutableSetOf<SeatNo>()

        for ((target, hits) in attacks.groupingBy { it.target }.eachCount()) {
            var remaining = hits

            protectedBy[target]?.let { guard ->
                remaining--
                saves += Save(target, guard)
            }

            val victim = state.player(target)
            val passive = victim.roleId?.let { catalog.role(it).passive }
            if (remaining > 0 && passive == Passive.SURVIVES_FIRST_ATTACK && !victim.immortalityUsed) {
                remaining--
                immortalitySpent += target
            }

            if (remaining > 0) deaths += Death(target, DeathCause.NIGHT_ATTACK)
        }

        return NightOutcome(
            deaths = deaths.sortedBy { it.seat },
            checks = emptyList(),
            blocked = emptyList(),
            saves = saves.sortedBy { it.seat },
            immortalitySpent = immortalitySpent,
            voteProtected = emptySet(),
        )
    }

    internal fun ability(action: NightAction, catalog: RoleCatalog): Ability =
        catalog.role(action.roleId).abilities[action.abilityIndex]
}
