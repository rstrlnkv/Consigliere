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
        val claimed = withSharedTargets(actions, catalog)
        val live = claimed.filter { it.actorSeat in aliveSeats && it.target in aliveSeats }

        // 10 — блокировка.
        //
        // Множество считается из `live`, а не из `effective`, и в этой строке всё правило:
        // блок нельзя заблокировать. Блокировки одновременны — иначе взаимную блокировку
        // пришлось бы разрешать произвольным правилом вроде «выигрывает меньший номер
        // места», ровно той зависимостью от порядка, которую запрещает комментарий
        // к `resolve`.
        val blocked = live
            .filter { ability(it, catalog).action == ActionKind.BLOCK }
            .map { it.target }
            .filter { target ->
                // Неблокируемая цель из отчёта выпадает целиком: ведущий не увидит,
                // что блок был и не сработал. Осознанная потеря — расширять NightOutcome
                // ради одного пассива дороже, чем она стоит.
                state.player(target).roleId?.let { catalog.role(it).passive } != Passive.IMMUNE_TO_BLOCK
            }
            .distinct()
            .sorted()
            .toSet()

        // Блок снимает личные заявки. Коллективный ход он снимает **только когда
        // заблокированы все, кто его делает**: стреляет вся фракция, а не один игрок.
        //
        // **Считается по живым носителям, а не по автору заявки.** У коллективного шага
        // заявка одна на фракцию, и место в ней — представителя (`NightPlanner`, `actorSeats`);
        // судить по нему значило бы снимать выстрел троих мафиози из-за блока того одного,
        // чьим именем он записан, и оставлять выстрел там, где стрелять уже некому.
        //
        // Найдено владельцем: «красотка блокирует действие только одной мафии». Так и было —
        // и в столе с единственным мафиози заблокированный стрелял по-прежнему. Ни одни
        // правила такого не знают: если отвлекли всех, кто стреляет, выстрела нет.
        val effective = live.filter { action ->
            val ability = ability(action, catalog)
            if (ability.actor != Actor.FACTION) return@filter action.actorSeat !in blocked
            factionActors(state, catalog, action, ability).any { it !in blocked }
        }

        val byKind = effective.groupBy { ability(it, catalog).action }

        // 20 — проверки. Список канонизируется здесь же, а не в `return`: порядок ввода
        // на исход не влияет, и это единственное место, где об этом легко забыть.
        val checks = byKind[ActionKind.CHECK].orEmpty()
            .mapNotNull { action ->
                // Место без роли соседние стадии переживают молча — блок и атака читают
                // роль через `?.`. Проверка ведёт себя так же, а не роняет всю ночь.
                val targetRole = state.player(action.target).roleId?.let { catalog.role(it) }
                    ?: return@mapNotNull null
                val ability = ability(action, catalog)
                val revealed = when (ability.reveals) {
                    Reveals.FACTION -> RevealedInfo.OfFaction(shownFaction(targetRole))
                    Reveals.EXACT_ROLE -> RevealedInfo.OfRole(targetRole.id)
                    // Ответ «да или нет» об одной роли. Пассивы, врущие про фракцию,
                    // сюда не вмешиваются нарочно: они подменяют **цвет**, а не роль,
                    // и крёстный, показывающийся красным, всё равно не шериф.
                    Reveals.ROLE_MATCH -> RevealedInfo.Match(
                        sought = ability.seeks
                            ?: throw IllegalStateException("A role check without `seeks`: ${action.roleId.value}"),
                        matched = targetRole.id == ability.seeks,
                    )
                    null -> throw IllegalStateException("A check without reveals: ${action.roleId.value}")
                }
                CheckResult(action.actorSeat, action.target, revealed)
            }
            .distinct()
            .sortedWith(compareBy({ it.checkerSeat }, { it.target }))

        // PROTECT_VOTE в ночном конвейере не участвует — его читает VoteResolver назавтра.
        // Как и blocked чуть выше, множество канонизируется здесь: иначе две одинаковые
        // ночи, сведённые в разном порядке ввода, дают разные архивы.
        val voteProtected = byKind[ActionKind.PROTECT_VOTE].orEmpty()
            .map { it.target }
            .distinct()
            .sorted()
            .toSet()

        // 30 — защита
        val protectors: Map<SeatNo, List<SeatNo>> = byKind[ActionKind.PROTECT_NIGHT].orEmpty()
            .groupBy({ it.target }, { it.actorSeat })
            .mapValues { (_, guards) -> guards.distinct().sorted() }

        // 40 — атаки, одновременные. Коллективный выстрел фракции считается один раз,
        // сколько бы её членов ни подало заявку на одну и ту же цель.
        val attacksOn: Map<SeatNo, List<NightAction>> = byKind[ActionKind.ATTACK].orEmpty()
            .distinctBy { shotKey(it, catalog) }
            .groupBy { it.target }
        val hitsByTarget: Map<SeatNo, Int> = attacksOn.mapValues { it.value.size }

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

            if (remaining > 0) {
                // Рука ставится, только когда она настоящая: единственная атака,
                // и та — одиночной роли. Коллективный выстрел подаёт вся фракция,
                // и любое выбранное из её заявок место было бы выдумкой; при
                // нескольких атаках неизвестно, чья долетела. Ведущий читает разбор
                // вслух — пусть лучше руки не будет, чем будет придуманная.
                val lone = attacksOn.getValue(target).singleOrNull()
                val killer = lone?.takeIf { ability(it, catalog).actor == Actor.SOLO }?.actorSeat
                deaths += Death(target, DeathCause.NIGHT_ATTACK, killer)
            }
        }

        return NightOutcome(
            deaths = deaths.sortedBy { it.seat },
            checks = checks,
            blocked = blocked,
            absorbed = absorbed.sortedWith(compareBy({ it.target }, { it.by })),
            immortalitySpent = immortalitySpent.sorted().toSet(),
            voteProtected = voteProtected,
        )
    }

    /**
     * Заявки, достроенные до полного хода. Способность с `sharesTargetWith` цель не
     * выбирает — её называют один раз, на шаге ведущей, — поэтому вторую половину хода
     * красотки резолвер собирает здесь, из данных роли, а не из второго вопроса ведущему.
     *
     * Достроенная заявка отличается от ведущей только номером способности: и место
     * подающего, и цель у них общие. Дальше она идёт обычным путём — и блок её снимет
     * вместе с ведущей, и стадию она займёт свою, по своему приоритету.
     *
     * `distinct` здесь не про аккуратность, а про архив: в партиях, записанных до этого
     * правила, красотка стоит **двумя** заявками, и вторая совпадает с достроенной
     * до последнего поля. Старая форма и новая сходятся в один и тот же список —
     * свёртка терпима к прошлому.
     */
    private fun withSharedTargets(actions: List<NightAction>, catalog: RoleCatalog): List<NightAction> =
        actions
            .flatMap { action ->
                val abilities = if (catalog.contains(action.roleId)) {
                    catalog.role(action.roleId).abilities
                } else {
                    emptyList()
                }
                listOf(action) + abilities.mapIndexedNotNull { index, ability ->
                    if (ability.sharesTargetWith == action.abilityIndex) action.copy(abilityIndex = index) else null
                }
            }
            .distinct()

    /**
     * Живые места, которые делают этот коллективный ход.
     *
     * Не автор заявки, а все, кто ей соответствует: фракция та же, действие то же,
     * способность коллективная. Пустое множество означает, что ходить некому, — и такой
     * ход снимается блоком целиком.
     *
     * Роль в расчёт не берётся: коллективный выстрел мафии подаёт и дон, и мафия, и любая
     * чёрная роль с тем же действием. Ровно так их и группирует `NightPlanner`.
     */
    private fun factionActors(
        state: GameState,
        catalog: RoleCatalog,
        action: NightAction,
        ability: Ability,
    ): List<SeatNo> {
        val faction = catalog.role(action.roleId).faction
        return state.alivePlayers.mapNotNull { player ->
            val role = player.roleId?.let(catalog::role) ?: return@mapNotNull null
            val makes = role.faction == faction &&
                role.abilities.any { it.actor == Actor.FACTION && it.action == ability.action }
            player.seat.takeIf { makes }
        }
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

    /** Без `else`: новый пассив-маскировка должен ломать сборку, а не проходить мимо. */
    private fun shownFaction(role: Role): Faction = when (role.passive) {
        Passive.SHOWS_AS_RED -> Faction.RED
        Passive.SHOWS_AS_BLACK -> Faction.BLACK
        Passive.NONE,
        Passive.SURVIVES_FIRST_ATTACK,
        Passive.IMMUNE_TO_BLOCK,
        Passive.DOUBLE_VOTE -> role.faction
    }
}

private data class FactionShot(val faction: Faction, val target: SeatNo)

private data class SoloShot(
    val seat: SeatNo,
    val roleId: RoleId,
    val abilityIndex: Int,
    val target: SeatNo,
)
