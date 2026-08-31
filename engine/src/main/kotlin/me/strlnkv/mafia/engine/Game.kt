package me.strlnkv.mafia.engine

class Game(private val catalog: RoleCatalog) {

    private val log = mutableListOf<GameEvent>()

    val events: List<GameEvent> get() = log.toList()

    var state: GameState = GameReducer.fold(emptyList(), catalog)
        private set

    /**
     * Записать событие как есть, без проверок. Это дверь для воспроизведения архива;
     * ход в живой партии делается именованным методом, который сначала проверит, что ход законен.
     */
    fun apply(event: GameEvent) {
        log += event
        state = GameReducer.reduce(state, event, catalog)
    }

    /** Собрать стол: состав, места, роли — снимок, которым партия будет читаться и годы спустя. */
    fun start(config: TableConfig, seats: List<Seat>, roles: List<Role>) {
        check(events.isEmpty()) { "Стол уже собран" }
        apply(GameEvent.TableSet(config, seats, roles))
    }

    /**
     * Раздать роли по местам, вручную или через `RoleDealer`.
     *
     * Редьюсер терпит частичную и кривую раздачу — это его цена за отмену; фасад её терпеть
     * не должен. Здесь раздача проверяется дважды: сначала что она покрывает ровно те места,
     * что есть на столе, потом что роздана именно та колода, которую стол заказал в `roster`.
     */
    fun assignRoles(bySeat: Map<SeatNo, RoleId>) {
        check(state.phase == Phase.RoleAssignment) { "Роли раздают до первой ночи, сейчас ${state.phase}" }

        val tableSeats = state.players.map { it.seat }.toSet()
        val dealtSeats = bySeat.keys
        require(dealtSeats == tableSeats) {
            val missing = (tableSeats - dealtSeats).map { it.value }.sorted()
            val extra = (dealtSeats - tableSeats).map { it.value }.sorted()
            "Раздача не покрывает стол: не хватает мест $missing, лишние места $extra"
        }

        val dealtRoster = bySeat.values.groupingBy { it }.eachCount()
        require(dealtRoster == state.config.roster) {
            fun render(roster: Map<RoleId, Int>) = roster.entries.associate { it.key.value to it.value }
            "Раздача не совпадает с составом стола: роздано ${render(dealtRoster)}, а по столу должно быть ${render(state.config.roster)}"
        }

        apply(GameEvent.RolesAssigned(bySeat))
    }

    /** Игрок выбывает вне ночи и голосования: решение ведущего или уход со стола. */
    fun removePlayer(seat: SeatNo, reason: RemovalReason) {
        requirePlayable()
        apply(GameEvent.PlayerRemoved(seat, reason))
    }

    /** Отменяется только последнее событие: всё, что после, посчитано по несуществующей истории. */
    fun undo() {
        if (log.isEmpty()) return
        log.removeAt(log.lastIndex)
        state = GameReducer.fold(log, catalog)
    }

    /**
     * Партия, у которой уже есть победитель, дальше не играется.
     *
     * `winState()` — запрос, и сам по себе он ничего не останавливает: забудь приложение
     * его опросить, и фасад свёл бы ещё одну ночь в законченной игре. Поэтому каждый ход
     * начинается с этой проверки, а закрыть партию можно только событием `GameFinished`.
     */
    private fun requirePlayable() {
        check(state.phase != Phase.Finished) { "Партия уже закрыта" }
        val win = winState()
        check(win == WinState.Continue) { "Партия решена ($win), осталось записать GameFinished" }
    }

    /** Черновик ночи превращается в одно событие. До этого вызова история не менялась. */
    fun commitNight(actions: List<NightAction>): NightOutcome {
        requirePlayable()
        val night = (state.phase as? Phase.Night)?.n
            ?: throw IllegalStateException("Свести ночь можно только в ночной фазе, сейчас ${state.phase}")

        // Ночь знакомства действий не содержит, и резолвер об этом не знает — он посчитает
        // любые заявки, которые ему дадут. Осмысленность последовательности стережёт фасад.
        require(actions.isEmpty() || NightPlanner.plan(state, catalog).isNotEmpty()) {
            "В эту ночь никто не ходит, заявок быть не может"
        }

        // Пока стол не разрешил, команда не стреляет в своих. Список целей уже сказал это
        // экрану, но экран может ошибиться, а черновик — устареть между сборкой и «Закончить
        // ночь»; поэтому здесь не повтор проверки, а вторая дверь. Свёртке запрет не передан
        // нарочно и ни при каком положении переключателя: в архиве уже лежат ночи, сыгранные
        // по старому правилу, и открываться они обязаны.
        // **Порядок здесь значит.** Сверка со столом идёт первой, потому что запрет выстрела
        // в своего читает способность по номеру: на кривом номере он падал бы
        // `IndexOutOfBoundsException` раньше, чем фасад успел бы отказать словами.
        requireNightIsPlayable(actions)

        val ownFire = actions.filter {
            NightPlanner.isForbiddenOwnShot(state, catalog, it.roleId, it.abilityIndex, it.target)
        }
        require(ownFire.isEmpty()) {
            "Команда не стреляет в своих: ${ownFire.joinToString { it.target.value.toString() }}"
        }

        val outcome = NightResolver.resolve(state, catalog, actions)
        apply(GameEvent.NightResolved(night, actions, outcome))
        return outcome
    }

    /**
     * **Заявка отвечает столу, а не себе самой.**
     *
     * До этой проверки фасад сторожил ровно две вещи — что ночь не пустая и что нет
     * запрещённого выстрела в своего. Всё остальное держал `NightPlanner.allowedTargets`,
     * то есть **подсказка экрану**. Подсказка умирает вместе с экраном: заявка, пришедшая
     * из архива, из другой сборки или из ошибки вёрстки, проходила насквозь и меняла исход
     * партии. Стенд движка показал каждый случай отдельной сыгранной ночью
     * (`play/HolesTest.kt`): стрелок с одной разовой способностью убивал двоих, доктор лечил
     * себя вопреки `NOT_SELF`, мирный стрелял от имени мафии, а кривой номер способности
     * ронял ночь голым `IndexOutOfBoundsException`.
     *
     * Правило проекта требует обратного и записано дословно: «умирает подсказка
     * пользователю, а не проверка фасада… невозможное состояние в архив попадать не должно».
     *
     * **В свёртку это не переносится ни при каких условиях.** В архиве лежат ночи, сыгранные
     * по прежним правилам, и открываться они обязаны — тот же довод, по которому запрет
     * выстрела в своего живёт здесь, а не в `GameReducer`.
     */
    private fun requireNightIsPlayable(actions: List<NightAction>) {
        if (actions.isEmpty()) return
        val plan = NightPlanner.plan(state, catalog).associateBy { it.roleId to it.abilityIndex }

        val twice = actions.groupingBy { it.actorSeat to it.abilityIndex }.eachCount()
            .filterValues { it > 1 }.keys
        require(twice.isEmpty()) {
            val who = twice.joinToString { "место ${it.first.value}, способность ${it.second}" }
            "Одна способность ходит за ночь один раз: $who"
        }

        for (action in actions) {
            val step = plan[action.roleId to action.abilityIndex]
            requireNotNull(step) {
                "Этой ночью роль ${action.roleId.value} способностью ${action.abilityIndex} не ходит"
            }
            require(action.actorSeat in step.actorSeats) {
                "Место ${action.actorSeat.value} не носит роль ${action.roleId.value} на этом шаге"
            }
            require(action.target in NightPlanner.allowedTargets(state, catalog, step, action.actorSeat)) {
                "Место ${action.target.value} — недопустимая цель для ${action.roleId.value}"
            }
        }
    }

    /**
     * Итог голосования считает движок. Раньше список изгнанных приходил снаружи, и любой,
     * кто забыл про защиту адвоката, писал в архив изгнание, которого по правилам не было.
     */
    fun commitVote(rounds: List<VoteRound>, raiseAllAnswer: Boolean? = null): VoteStep {
        requirePlayable()
        val day = (state.phase as? Phase.Day)?.n
            ?: throw IllegalStateException("Голосование возможно только днём, сейчас ${state.phase}")
        require(!(day == 1 && state.config.firstDayNoVote)) {
            "Первый день без голосования — так настроен стол"
        }

        val step = VoteResolver.next(state, rounds)
        val eliminated = when {
            raiseAllAnswer != null && step is VoteStep.RaiseAll ->
                VoteResolver.afterRaiseAll(state, step.candidates, raiseAllAnswer)
            step is VoteStep.Decided -> step.eliminated
            else -> throw IllegalStateException("Голосование не закончено: $step")
        }

        apply(GameEvent.VoteResolved(day, rounds, eliminated, raiseAllAnswer))
        return step
    }

    /**
     * Город отказался голосовать. Порог движок не уступает: подвести пропуск,
     * не набравший большинства, нельзя — это правило игры, а не совет ведущему.
     *
     * `rounds` — круги, сыгранные до отказа, если голосование уже шло: они были,
     * и в архиве им место. Их не больше двух: третьего круга протокол не знает
     * (`VoteResolver.next` на нём падает), и расклад, которого законная игра не
     * производит, в архив попадать не должен — читатели архива вправе рассчитывать
     * на два круга. Терпимость к кривому вводу оставлена свёртке, которой нужно
     * уметь переиграть любую записанную историю.
     */
    fun skipVote(votesFor: Int, rounds: List<VoteRound> = emptyList()) {
        requirePlayable()
        val day = (state.phase as? Phase.Day)?.n
            ?: throw IllegalStateException("Пропустить день можно только днём, сейчас ${state.phase}")
        require(!(day == 1 && state.config.firstDayNoVote)) {
            "Первый день без голосования — так настроен стол"
        }
        require(state.config.skipVoteOnMajority) { "Пропуск дня выключен в составе стола" }
        require(rounds.size <= 2) {
            "Кругов голосования до отказа бывает не больше двух, пришло ${rounds.size}"
        }
        require(votesFor in 0..state.alivePlayers.size) {
            "За пропуск $votesFor голосов при ${state.alivePlayers.size} живых"
        }
        require(VoteResolver.skipCarries(state, votesFor)) {
            "За пропуск $votesFor из ${state.alivePlayers.size} — нужно строго больше половины"
        }
        apply(GameEvent.VoteSkipped(day, rounds, votesFor))
    }

    /**
     * День закончился без голосования: firstDayNoVote или решение ведущего.
     * Отдельное событие, а не пустое голосование, — иначе в архиве «не голосовали»
     * не отличить от «голосовали и никого не увели».
     */
    fun endDay() {
        requirePlayable()
        val day = (state.phase as? Phase.Day)?.n
            ?: throw IllegalStateException("Закончить день можно только днём, сейчас ${state.phase}")
        apply(GameEvent.DayEnded(day))
    }

    /** Закрыть партию. Единственный выход из состояния, которое запрещает `requirePlayable`. */
    fun finish() {
        val win = winState()
        check(win != WinState.Continue) { "Партия ещё не решена" }
        apply(GameEvent.GameFinished((win as? WinState.Won)?.faction))
    }

    fun winState(): WinState = WinChecker.check(state, catalog)

    /**
     * Чем и когда кончилась партия, или null — если она ещё идёт.
     *
     * Итог не заводит своих правил: причина — это сработавшее правило `WinChecker`,
     * и других причин движок не знает. Ищется он переигрыванием собственных событий,
     * потому что фазу конца из текущего состояния не достать: ночь, сведясь, уже
     * перевела часы на день, а `finish()` — на `Finished`. Отсюда `at` — фаза
     * **перед** решившим событием, то есть та, в которой сделан решивший ход.
     *
     * Пока роли не розданы, итога нет, даже если `WinChecker` уже что-то отвечает:
     * место без роли он считает «прочим», и нерозданный стол читается как «чёрных
     * ноль, нейтралов ноль» — победа красных. Это его терпимость к недораздаче,
     * а не итог партии, которая не начиналась.
     */
    fun ending(): GameEnding? {
        var state = GameReducer.fold(emptyList(), catalog)
        var dealt = false
        for (event in log) {
            val before = state
            state = GameReducer.reduce(state, event, catalog)
            dealt = dealt || event is GameEvent.RolesAssigned
            if (!dealt) continue
            val win = WinChecker.check(state, catalog)
            val cause = causeOf(win) ?: continue
            return GameEnding((win as? WinState.Won)?.faction, cause, before.phase)
        }
        return null
    }

    /**
     * Причина — имя сработавшего правила, а не отдельное суждение о партии:
     * порядок проверки живёт в `WinChecker`, и второго его экземпляра здесь нет.
     * null — правило не сработало, на этом событии партия продолжалась.
     */
    private fun causeOf(win: WinState): EndingCause? = when (win) {
        WinState.Continue -> null
        WinState.Draw -> EndingCause.NO_ONE_ALIVE
        is WinState.Won -> when (win.faction) {
            Faction.BLACK -> EndingCause.PARITY
            Faction.RED -> EndingCause.TABLE_CLEARED
            Faction.NEUTRAL -> EndingCause.LAST_NEUTRAL
        }
    }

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
