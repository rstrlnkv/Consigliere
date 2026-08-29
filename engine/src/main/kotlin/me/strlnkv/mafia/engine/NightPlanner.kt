package me.strlnkv.mafia.engine

/**
 * Шаг мастера ночи.
 *
 * Для коллективной способности `roleId` — роль-представитель: та из носителей,
 * что просыпается раньше всех. Мафия, дон и крёстный стреляют одним выстрелом,
 * и шаг у них общий.
 *
 * Представитель не закреплён на всю партию: умрёт носитель — представителем станет
 * следующий. Опираться на `roleId` как на устойчивый ключ шага между ночами нельзя.
 *
 * `actorSeats` значит разное в зависимости от `actor`. Для `FACTION` это все живые
 * участники одного общего действия, для `SOLO` — несколько носителей одной роли,
 * каждого из которых ведущий спрашивает отдельно.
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

    /**
     * Места, по которым ведущему разрешено тапнуть на этом шаге.
     *
     * У коллективного шага «себя» не существует: заявку подаёт фракция, а не игрок,
     * и правило `NOT_SELF` к ней неприменимо. Считать его от места подающего значило бы
     * выдавать разные списки на один и тот же шаг в зависимости от того, чьё место
     * подставил экран. Поэтому команда может стрелять в кого угодно живого, включая
     * своих: это редкий, но законный ход, и делать его нерегистрируемым движок не вправе.
     */
    fun allowedTargets(
        state: GameState,
        catalog: RoleCatalog,
        step: NightStep,
        actorSeat: SeatNo,
    ): List<SeatNo> {
        require(actorSeat in step.actorSeats) {
            "Место ${actorSeat.value} не участвует в этом шаге"
        }

        val alive = state.alivePlayers.map { it.seat }
        if (step.actor == Actor.FACTION) return alive.sorted()

        val ability = catalog.role(step.roleId).abilities[step.abilityIndex]
        return alive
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
