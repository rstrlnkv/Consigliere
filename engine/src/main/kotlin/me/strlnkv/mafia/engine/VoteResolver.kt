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
        // Пустой список — не «день кончился ничем», а вопрос не по адресу.
        // Возвращать на него Decided значило бы выдать два разных факта одним значением.
        require(rounds.isNotEmpty()) { "Спрашивать резолвер до первого круга нечего" }

        val last = rounds.last()
        val best = last.votes.values.maxOrNull() ?: 0

        // Круг, в котором не поднялась ни одна рука, никого не уводит. Иначе перестрелка
        // шла бы между теми, за кого не проголосовал ни один человек.
        if (best == 0) return VoteStep.Decided(emptyList())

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

    /**
     * Потолок считается по весам, а не по головам: за столом с мэром пятеро живых
     * законно дают шесть голосов, и сравнение с `alivePlayers.size` ругалось бы зря.
     */
    fun warnings(state: GameState, catalog: RoleCatalog, round: VoteRound): List<VoteWarning> {
        val ceiling = state.alivePlayers.sumOf { weightOf(it.seat, state, catalog) }
        return if (round.votes.values.sum() > ceiling) listOf(VoteWarning.MoreVotesThanPlayers)
        else emptyList()
    }

    private fun decide(state: GameState, leaders: List<SeatNo>): VoteStep =
        VoteStep.Decided(leaders.filterNot { it in state.voteProtected })
}
