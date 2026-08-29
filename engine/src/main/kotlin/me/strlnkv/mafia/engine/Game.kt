package me.strlnkv.mafia.engine

class Game(private val catalog: RoleCatalog) {

    private val log = mutableListOf<GameEvent>()

    val events: List<GameEvent> get() = log.toList()

    var state: GameState = GameReducer.fold(emptyList(), catalog)
        private set

    fun apply(event: GameEvent) {
        log += event
        state = GameReducer.reduce(state, event, catalog)
    }

    /** Отменяется только последнее событие: всё, что после, посчитано по несуществующей истории. */
    fun undo() {
        if (log.isEmpty()) return
        log.removeAt(log.lastIndex)
        state = GameReducer.fold(log, catalog)
    }

    /** Черновик ночи превращается в одно событие. До этого вызова история не менялась. */
    fun commitNight(actions: List<NightAction>): NightOutcome {
        val night = (state.phase as? Phase.Night)?.n
            ?: throw IllegalStateException("Свести ночь можно только в ночной фазе, сейчас ${state.phase}")

        // Ночь знакомства действий не содержит, и резолвер об этом не знает — он посчитает
        // любые заявки, которые ему дадут. Осмысленность последовательности стережёт фасад.
        require(actions.isEmpty() || NightPlanner.plan(state, catalog).isNotEmpty()) {
            "В эту ночь никто не ходит, заявок быть не может"
        }

        val outcome = NightResolver.resolve(state, catalog, actions)
        apply(GameEvent.NightResolved(night, actions, outcome))
        return outcome
    }

    fun commitVote(rounds: List<VoteRound>, eliminated: List<SeatNo>, raiseAllAnswer: Boolean? = null) {
        val day = (state.phase as? Phase.Day)?.n
            ?: throw IllegalStateException("Голосование возможно только днём, сейчас ${state.phase}")
        apply(GameEvent.VoteResolved(day, rounds, eliminated, raiseAllAnswer))
    }

    /**
     * День закончился без голосования: firstDayNoVote или решение ведущего.
     * Отдельное событие, а не пустое голосование, — иначе в архиве «не голосовали»
     * не отличить от «голосовали и никого не увели».
     */
    fun endDay() {
        val day = (state.phase as? Phase.Day)?.n
            ?: throw IllegalStateException("Закончить день можно только днём, сейчас ${state.phase}")
        apply(GameEvent.DayEnded(day))
    }

    fun winState(): WinState = WinChecker.check(state, catalog)

    companion object {
        /**
         * Партия восстанавливается из собственных событий. Каталог берётся из `TableSet`,
         * а не снаружи: роли могли с тех пор поменяться, а архив должен читаться как записан.
         */
        fun from(events: List<GameEvent>): Game {
            val start = events.filterIsInstance<GameEvent.TableSet>().firstOrNull()
                ?: throw IllegalArgumentException("Партия без события TableSet")
            val game = Game(RoleCatalog.of(start.roles))
            for (event in events) game.apply(event)
            return game
        }
    }
}
