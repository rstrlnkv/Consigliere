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

/**
 * Роль состава, которую ведущий записывает в ночь знакомства, и число мест под ней.
 *
 * Это не шаг мастера: шаг знает места, а здесь их ещё нет — их-то ведущий и узнаёт.
 */
data class IntroSlot(val roleId: RoleId, val count: Int)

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

    /**
     * Единственный в движке порядок пробуждения: `wakeOrder`, а при равенстве — идентификатор,
     * чтобы две роли с одним порядком не менялись местами от ночи к ночи.
     *
     * Им сортируется и ночной план, и ночь знакомства. Двух копий этого сравнения быть не
     * должно: разойдясь, они заставят ведущего записывать роли в одном порядке, а будить
     * в другом, и заметить это можно будет только за столом.
     */
    private val byWakeOrder: Comparator<Role> = compareBy({ it.wakeOrder }, { it.id.value })

    /**
     * Кого будят ночью знакомства и в каком порядке — по одному составу стола, без единой
     * розданной роли. [plan] здесь не годится: он читает роли из мест, а ручной режим их
     * не знает — карты розданы физически, и ведущий узнаёт расклад как раз этой ночью.
     *
     * Роль без единой ночной способности в список не попадает: её носители ночью не встают,
     * ведущий их не видит, и спрашивать о них некого. Мест под ними остаётся ровно остаток.
     */
    fun introOrder(config: TableConfig, catalog: RoleCatalog): List<IntroSlot> =
        config.roster
            .filterValues { it > 0 }
            .keys
            .map(catalog::role)
            .filter { it.abilities.isNotEmpty() }
            .sortedWith(byWakeOrder)
            .map { IntroSlot(it.id, config.roster.getValue(it.id)) }

    fun plan(state: GameState, catalog: RoleCatalog): List<NightStep> {
        // Спрашивать план не ночью — ошибка вызывающего, а не пустая ночь.
        // Пустой список здесь означает ровно одно: ночь есть, действий в ней нет.
        val night = (state.phase as? Phase.Night)?.n
            ?: throw IllegalStateException("The night plan is asked for at night; the phase is ${state.phase}")

        if (night == 1 && state.config.firstNightIsIntro) return emptyList()

        val slots = state.alivePlayers
            .filter { it.roleId != null }
            .flatMap { player ->
                val role = catalog.role(player.roleId!!)
                role.abilities.mapIndexedNotNull { index, ability ->
                    val spent = ability.cadence == Cadence.ONCE_PER_GAME && index in player.usedAbilities
                    // Ведомая способность (`sharesTargetWith`) своего шага не имеет: цель ей
                    // назовут на шаге ведущей. Красотка указывает на одного, и вопрос у неё
                    // один — спросить дважды значило бы разрешить назвать разные места,
                    // чего за столом не бывает. Из ночи способность при этом не исчезает:
                    // её достраивает `NightResolver`, на своей стадии.
                    if (spent || ability.sharesTargetWith != null) null else Slot(role, index, ability, player.seat)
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
        val byWake = compareBy<Slot, Role>(byWakeOrder) { it.role }.thenBy { it.abilityIndex }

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
            .sortedWith(compareBy<NightStep, Role>(byWakeOrder) { catalog.role(it.roleId) }.thenBy { it.abilityIndex })
    }

    /**
     * Заявка коллективной атаки в своего, которой этот стол не разрешал.
     *
     * Одна функция на два места нарочно. Список целей подсказывает экрану, отказывает
     * `Game.commitNight`, и разойдись эти двое — экран показывал бы одно, а фасад требовал
     * другого. Тем же соображением в этом файле держится один `byWakeOrder` на ночной план
     * и на ночь знакомства. Правило стола читается здесь же, а не у зовущих, — иначе
     * `state.config` спрашивали бы в двух местах и однажды спросили бы по-разному.
     *
     * Правило берётся из `state.config`, то есть из события `TableSet` этой партии:
     * стол доигрывается теми правилами, с которыми его собрали.
     *
     * Только `ATTACK` и только `FACTION`. Коллективная проверка или блокировка своего
     * бессмысленна, но безвредна, и запрещать её движку не за что: самодельная роль вправе
     * её завести. У одиночной атаки стреляет игрок, а не фракция, и отвечает он сам.
     *
     * Нейтралы сюда не попадают не оговоркой, а по правилу: нейтрал враг всем, включая
     * другого нейтрала, — «своих» у него нет и вычёркивать из целей нечего.
     */
    fun isForbiddenOwnShot(
        state: GameState,
        catalog: RoleCatalog,
        roleId: RoleId,
        abilityIndex: Int,
        target: SeatNo,
    ): Boolean {
        if (state.config.factionMayShootItsOwn) return false

        val role = catalog.role(roleId)
        val ability = role.abilities[abilityIndex]
        if (ability.actor != Actor.FACTION || ability.action != ActionKind.ATTACK) return false
        if (role.faction == Faction.NEUTRAL) return false

        // Место не за столом своей фракции не имеет: пусть о нём судит тот, чьё это дело.
        val targetRole = state.players.firstOrNull { it.seat == target }?.roleId ?: return false
        return catalog.role(targetRole).faction == role.faction
    }

    /**
     * Места, по которым ведущему разрешено тапнуть на этом шаге.
     *
     * У коллективного шага «себя» не существует: заявку подаёт фракция, а не игрок,
     * и правило `NOT_SELF` к ней неприменимо. Считать его от места подающего значило бы
     * выдавать разные списки на один и тот же шаг в зависимости от того, чьё место
     * подставил экран. Поэтому личные правила цели здесь не считаются вовсе.
     *
     * Вместо них на коллективной атаке стоит [isForbiddenOwnShot]: пока стол не разрешил
     * стрелять в своих, свои живые места недоступны так же, как мёртвые. Разрешит —
     * список снова станет всеми живыми.
     */
    fun allowedTargets(
        state: GameState,
        catalog: RoleCatalog,
        step: NightStep,
        actorSeat: SeatNo,
    ): List<SeatNo> {
        require(actorSeat in step.actorSeats) {
            "Seat ${actorSeat.value} takes no part in this step"
        }

        val alive = state.alivePlayers.map { it.seat }
        if (step.actor == Actor.FACTION) {
            return alive
                .filterNot { isForbiddenOwnShot(state, catalog, step.roleId, step.abilityIndex, it) }
                .sorted()
        }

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
