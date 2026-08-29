package me.strlnkv.mafia.engine

object NightResolver {

    /**
     * Ночь — чистая функция: состояние на начало ночи плюс заявки дают исход.
     *
     * `aliveSeats` снимается один раз и внутри цикла не пересчитывается. На этом держится
     * одновременность: стрелок, погибший этой же ночью, свой выстрел всё равно доносит,
     * а порядок ввода заявок на исход не влияет. Не «чинить» фильтрацией живых внутри цикла.
     *
     * Приоритеты из `Priority` описательные: порядок стадий задан здесь порядком кода,
     * потому что стадии отличаются смыслом, а не только очерёдностью.
     *
     * Отказ от хода отдельного представления не имеет — ведущий просто не подаёт заявку.
     */
    fun resolve(state: GameState, catalog: RoleCatalog, actions: List<NightAction>): NightOutcome {
        val aliveSeats = state.alivePlayers.map { it.seat }.toSet()
        val live = actions.filter { it.actorSeat in aliveSeats && it.target in aliveSeats }

        // 10 — блокировка
        val blocked = live
            .filter { ability(it, catalog).action == ActionKind.BLOCK }
            .map { it.target }
            .filter { target ->
                // Неблокируемая цель из отчёта выпадает целиком: ведущий не увидит,
                // что блок был и не сработал. Осознанная потеря — расширять NightOutcome
                // ради одного пассива дороже, чем она стоит.
                state.player(target).roleId?.let { catalog.role(it).passive } != Passive.IMMUNE_TO_BLOCK
            }
            .toSet()

        // Блок снимает личные заявки, но у правила два исключения.
        //
        // Коллективный выстрел он не снимает: стреляет вся фракция, а не один
        // заблокированный игрок. И блок не снимает другой блок — блокировки
        // происходят одновременно; иначе взаимную блокировку пришлось бы разрешать
        // произвольным правилом вроде «выигрывает меньший номер места», а это ровно
        // та зависимость от порядка, которую запрещает комментарий к `resolve`.
        val effective = live.filter { action ->
            val ability = ability(action, catalog)
            ability.action == ActionKind.BLOCK ||
                ability.actor == Actor.FACTION ||
                action.actorSeat !in blocked
        }

        val byKind = effective.groupBy { ability(it, catalog).action }

        // 30 — защита
        val protectors: Map<SeatNo, List<SeatNo>> = byKind[ActionKind.PROTECT_NIGHT].orEmpty()
            .groupBy({ it.target }, { it.actorSeat })
            .mapValues { (_, guards) -> guards.distinct().sorted() }

        // 40 — атаки, одновременные. Коллективный выстрел фракции считается один раз,
        // сколько бы её членов ни подало заявку на одну и ту же цель.
        val hitsByTarget: Map<SeatNo, Int> = byKind[ActionKind.ATTACK].orEmpty()
            .distinctBy { shotKey(it, catalog) }
            .groupingBy { it.target }
            .eachCount()

        val deaths = mutableListOf<Death>()
        val absorbed = mutableListOf<AttackAbsorbed>()
        val immortalitySpent = mutableListOf<SeatNo>()

        for ((target, hits) in hitsByTarget) {
            var remaining = hits

            // Каждая защита снимает одну атаку. Защитники перебираются в порядке мест,
            // чтобы исход не зависел от того, в каком порядке ведущий вводил заявки.
            for (guard in protectors[target].orEmpty()) {
                if (remaining == 0) break
                remaining--
                absorbed += AttackAbsorbed(target, guard)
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
            blocked = blocked,
            absorbed = absorbed.sortedWith(compareBy({ it.target }, { it.by })),
            immortalitySpent = immortalitySpent.sorted().toSet(),
            voteProtected = emptySet(),
        )
    }

    private fun shotKey(action: NightAction, catalog: RoleCatalog): Any {
        val ability = ability(action, catalog)
        return if (ability.actor == Actor.FACTION) {
            FactionShot(catalog.role(action.roleId).faction, action.target)
        } else {
            SoloShot(action.actorSeat, action.roleId, action.abilityIndex, action.target)
        }
    }

    private fun ability(action: NightAction, catalog: RoleCatalog): Ability =
        catalog.role(action.roleId).abilities[action.abilityIndex]
}

private data class FactionShot(val faction: Faction, val target: SeatNo)

private data class SoloShot(
    val seat: SeatNo,
    val roleId: RoleId,
    val abilityIndex: Int,
    val target: SeatNo,
)
