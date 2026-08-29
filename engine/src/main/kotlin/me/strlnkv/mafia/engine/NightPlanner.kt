package me.strlnkv.mafia.engine

/**
 * Шаг мастера ночи.
 *
 * Для коллективной способности `roleId` — роль-представитель: та из носителей,
 * что просыпается раньше всех. Мафия, дон и крёстный стреляют одним выстрелом,
 * и шаг у них общий.
 */
data class NightStep(
    val roleId: RoleId,
    val abilityIndex: Int,
    val actor: Actor,
    val actorSeats: List<SeatNo>,
)

private sealed interface StepKey
private data class FactionKey(val faction: Faction, val action: ActionKind) : StepKey
private data class SoloKey(val roleId: RoleId, val abilityIndex: Int) : StepKey

private data class Slot(
    val role: Role,
    val abilityIndex: Int,
    val ability: Ability,
    val seat: SeatNo,
)

object NightPlanner {

    fun plan(state: GameState, catalog: RoleCatalog): List<NightStep> {
        // Спрашивать план не ночью — ошибка вызывающего, а не пустая ночь.
        // Пустой список здесь означает ровно одно: ночь есть, действий в ней нет.
        val night = (state.phase as? Phase.Night)?.n
            ?: throw IllegalStateException("План ночи спрашивают ночью, сейчас ${state.phase}")

        if (night == 1 && state.config.firstNightIsIntro) return emptyList()

        val slots = state.alivePlayers
            .filter { it.roleId != null }
            .flatMap { player ->
                val role = catalog.role(player.roleId!!)
                role.abilities.mapIndexedNotNull { index, ability ->
                    val spent = ability.cadence == Cadence.ONCE_PER_GAME && index in player.usedAbilities
                    if (spent) null else Slot(role, index, ability, player.seat)
                }
            }

        // Коллективная способность — одна на фракцию, даже если её носят разные роли.
        val groups = slots.groupBy { slot ->
            if (slot.ability.actor == Actor.FACTION) {
                FactionKey(slot.role.faction, slot.ability.action)
            } else {
                SoloKey(slot.role.id, slot.abilityIndex)
            }
        }

        // Порядок и представитель определены полностью: wakeOrder, затем id, затем номер способности.
        val byWake = compareBy<Slot>({ it.role.wakeOrder }, { it.role.id.value }, { it.abilityIndex })

        return groups.values
            .map { group ->
                val lead = group.minWith(byWake)
                NightStep(
                    roleId = lead.role.id,
                    abilityIndex = lead.abilityIndex,
                    actor = lead.ability.actor,
                    actorSeats = group.map { it.seat }.distinct().sorted(),
                )
            }
            .sortedWith(
                compareBy(
                    { catalog.role(it.roleId).wakeOrder },
                    { it.roleId.value },
                    { it.abilityIndex },
                )
            )
    }

    fun allowedTargets(
        state: GameState,
        catalog: RoleCatalog,
        step: NightStep,
        actorSeat: SeatNo,
    ): List<SeatNo> {
        val ability = catalog.role(step.roleId).abilities[step.abilityIndex]
        return state.alivePlayers.map { it.seat }
            .filter { target ->
                when (ability.target) {
                    TargetRule.ANY_ALIVE -> true
                    TargetRule.NOT_SELF -> target != actorSeat
                    TargetRule.NOT_SAME_AS_LAST_NIGHT ->
                        target != actorSeat && state.lastNightTargets[actorSeat] != target
                }
            }
            .sorted()
    }
}
