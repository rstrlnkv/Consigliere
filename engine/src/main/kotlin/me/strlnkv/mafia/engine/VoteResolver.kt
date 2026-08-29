package me.strlnkv.mafia.engine

object VoteResolver {

    /**
     * Голосование пошаговое: на вход уже сыгранные круги, на выход — что делать дальше.
     *
     * Кругов не бывает больше двух: первый, при равенстве перестрелка, при повторном
     * равенстве либо «поднимать всех», либо не уходит никто. Явная граница, а не
     * `raiseAllOnTie` в `when`, — иначе третий круг снова вернул бы `RaiseAll`,
     * и вызывающий крутился бы вечно.
     */
    fun next(state: GameState, rounds: List<VoteRound>): VoteStep {
        val last = rounds.lastOrNull() ?: return VoteStep.Decided(emptyList())
        val best = last.votes.values.maxOrNull() ?: return VoteStep.Decided(emptyList())
        val leaders = last.votes.filterValues { it == best }.keys.sorted()

        if (leaders.size == 1) return decide(state, leaders)

        return when {
            rounds.size == 1 -> VoteStep.Runoff(leaders)
            rounds.size == 2 && state.config.raiseAllOnTie -> VoteStep.RaiseAll(leaders)
            else -> VoteStep.Decided(emptyList())
        }
    }

    /** «Поднимать всех» защиту адвоката не отменяет — иначе она обходится одним равенством. */
    fun afterRaiseAll(state: GameState, candidates: List<SeatNo>, raiseAll: Boolean): VoteStep =
        if (raiseAll) decide(state, candidates.sorted()) else VoteStep.Decided(emptyList())

    /** Вес голоса игрока: мэр голосует за двоих. Место без роли весит как обычное. */
    fun weightOf(seat: SeatNo, state: GameState, catalog: RoleCatalog): Int {
        val passive = state.player(seat).roleId?.let { catalog.role(it).passive }
        return if (passive == Passive.DOUBLE_VOTE) 2 else 1
    }

    fun warnings(state: GameState, round: VoteRound): List<VoteWarning> =
        if (round.votes.values.sum() > state.alivePlayers.size) listOf(VoteWarning.MoreVotesThanPlayers)
        else emptyList()

    private fun decide(state: GameState, leaders: List<SeatNo>): VoteStep =
        VoteStep.Decided(leaders.filterNot { it in state.voteProtected })
}
