package me.strlnkv.mafia.engine

object GameReducer {

    fun fold(events: List<GameEvent>, catalog: RoleCatalog): GameState =
        events.fold(empty()) { state, event -> reduce(state, event, catalog) }

    /**
     * Свёртка тотальна по построению: любое событие применяется к любому состоянию,
     * а заявка на несуществующую способность просто не учитывается.
     *
     * За осмысленность последовательности отвечает фасад `Game`, за целостность
     * архива — кодек. Бросок отсюда сделал бы отмену невозможной: она пересчитывает
     * партию с начала, и одно кривое событие похоронило бы всю запись.
     */
    fun reduce(state: GameState, event: GameEvent, catalog: RoleCatalog): GameState = when (event) {

        is GameEvent.TableSet -> GameState(
            config = event.config,
            // Имя игрока — то, каким его зовут за столом, вместе с припиской тёзки
            // (`Seat.spokenName`). Плитки берут имя отсюда, и без приписки на голосовании
            // снова стояли два «Никиты», хотя ночь уже звала их «Никита К.» и «Никита В.».
            players = event.seats.map { PlayerState(seat = it.no, name = it.spokenName) },
            phase = Phase.RoleAssignment,
        )

        is GameEvent.RolesAssigned -> state.copy(
            players = state.players.map { it.copy(roleId = event.bySeat[it.seat] ?: it.roleId) },
            phase = Phase.Night(1),
        )

        is GameEvent.NightResolved -> state.copy(
            players = state.players.map { applyNight(it, event, catalog) },
            lastNightTargets = repeatBarredTargets(event.actions, catalog),
            voteProtected = event.outcome.voteProtected,
            phase = Phase.Day(event.night),
        )

        is GameEvent.VoteResolved -> state.copy(
            players = state.players.map { p ->
                if (p.seat in event.eliminated) kill(p, DeathCause.VOTE) else p
            },
            voteProtected = emptySet(),
            phase = Phase.Night(event.day + 1),
        )

        // Действие на состояние совпадает с `DayEnded` — и это не повод их сливать:
        // `VoteSkipped` существует ради архива и статистики, где «город отказался
        // голосовать» обязано отличаться от «ведущий закрыл день». Объединить ветки
        // значит молча уничтожить это различие.
        is GameEvent.VoteSkipped -> state.copy(
            voteProtected = emptySet(),
            phase = Phase.Night(event.day + 1),
        )

        is GameEvent.DayEnded -> state.copy(
            voteProtected = emptySet(),
            phase = Phase.Night(event.day + 1),
        )

        // **Одно нажатие ведущего — одно событие.** Порог стола лежит в этой же ленте
        // (`TableSet`), поэтому свёртка вправе досчитать удаление сама: партия переиграется
        // по тому порогу, по которому шла, а не по сегодняшнему. Второе событие следом
        // сломало бы отмену — `undo` снимает одно, и фол вернул бы игрока, оставшись сам.
        is GameEvent.FoulGiven -> {
            val count = state.foulsOf(event.seat) + 1
            val out = event.reason.disqualifying ||
                (state.config.foulLimit > 0 && count >= state.config.foulLimit)
            state.copy(
                fouls = state.fouls + (event.seat to count),
                players = if (!out) state.players else state.players.map { p ->
                    if (p.seat == event.seat) kill(p, DeathCause.FOULED_OUT) else p
                },
            )
        }

        is GameEvent.PlayerRemoved -> state.copy(
            players = state.players.map { p ->
                if (p.seat == event.seat) kill(p, DeathCause.HOST_REMOVED) else p
            },
        )

        is GameEvent.GameFinished -> state.copy(winner = event.winner, phase = Phase.Finished)
    }

    private fun applyNight(player: PlayerState, event: GameEvent.NightResolved, catalog: RoleCatalog): PlayerState {
        val death = event.outcome.deaths.firstOrNull { it.seat == player.seat }
        val killed = if (death != null) kill(player, death.cause, death.by) else player
        return killed.copy(
            usedAbilities = player.usedAbilities + spentBy(player.seat, event.actions, catalog),
            immortalityUsed = player.immortalityUsed || player.seat in event.outcome.immortalitySpent,
        )
    }

    /** Игрок умирает один раз: первая причина смерти и остаётся настоящей. */
    private fun kill(player: PlayerState, cause: DeathCause, by: SeatNo? = null): PlayerState =
        if (!player.alive) player else player.copy(alive = false, death = Death(player.seat, cause, by))

    /**
     * Карта нужна ровно одному правилу — NOT_SAME_AS_LAST_NIGHT, поэтому пишем в неё
     * только заявки таких способностей. Заблокированная заявка сюда всё равно попадает:
     * доктор считается лечившим, даже если путана сняла его ход.
     */
    private fun repeatBarredTargets(actions: List<NightAction>, catalog: RoleCatalog): Map<SeatNo, SeatNo> =
        actions.filter { ability(it, catalog)?.target == TargetRule.NOT_SAME_AS_LAST_NIGHT }
            .associate { it.actorSeat to it.target }

    /** ONCE_PER_GAME тратится в момент подачи заявки, даже если её снял блок. */
    private fun spentBy(seat: SeatNo, actions: List<NightAction>, catalog: RoleCatalog): Set<Int> =
        actions.filter { it.actorSeat == seat }
            .filter { ability(it, catalog)?.cadence == Cadence.ONCE_PER_GAME }
            .map { it.abilityIndex }
            .toSet()

    /** null — заявка ссылается на роль или способность, которых в этой партии нет. */
    private fun ability(action: NightAction, catalog: RoleCatalog): Ability? =
        if (!catalog.contains(action.roleId)) null
        else catalog.role(action.roleId).abilities.getOrNull(action.abilityIndex)

    private fun empty() = GameState(
        config = TableConfig(emptyMap()),
        players = emptyList(),
        phase = Phase.Setup,
    )
}
