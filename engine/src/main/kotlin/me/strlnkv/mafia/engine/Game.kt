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
        version++
    }

    /**
     * Собрать стол: состав, места, роли — снимок, которым партия будет читаться и годы спустя.
     *
     * **The table is checked here, not on the first night.** Before this check `start` guarded
     * one thing — "the table is already set" — and `RosterValidator` was called **only from the
     * setup screen**, meaning the layout held the rule. A `CHECK` role without `reveals` passed
     * silently and dropped the engine mid-first-night (`NightResolver`: "A check without
     * reveals"); a roster not matching the seat count survived to the deal; two seats under one
     * number survived to the first access to a seat.
     *
     * Живой путь спасало то, что и состав, и роли берутся из одного каталога — то есть
     * согласованность двух экранов, а не тип. Механизм был построен, проводки не было.
     *
     * **Каталог берётся из `roles`, а не из каталога ведущего.** Партия проверяется теми
     * ролями, с которыми её записали: правка роли в редакторе не должна задним числом
     * делать собранный стол незаконным.
     */
    fun start(config: TableConfig, seats: List<Seat>, roles: List<Role>) {
        check(events.isEmpty()) { "The table is already set" }
        require(seats.isNotEmpty()) { "A table without a single seat" }
        // Роли стола обязаны быть ролями каталога, которым эта партия считает ночи: архив
        // переигрывается по `TableSet.roles`, живая партия — по `catalog`, и разойтись им
        // нельзя дать молча.
        val foreign = roles.filter { !catalog.contains(it.id) || catalog.role(it.id) != it }
        require(foreign.isEmpty()) {
            "The table's roles do not match the game's catalogue: ${foreign.joinToString { it.id.value }}"
        }

        val numbers = seats.map { it.no }
        require(numbers.size == numbers.toSet().size) {
            val twice = numbers.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
            "Seat numbers repeat: ${twice.map { it.value }.sorted()}"
        }

        // **Места приходят в своём порядке, и это обещание, а не пожелание.**
        //
        // Порядок мест — не украшение списка, а то, чем стол читается: ведущий ищет место
        // не по имени, а по номеру, и место держится на его ряду до конца партии ([[the-game-screens-on-any-phone#A seat keeps its place from step to step and from game to game]]). Свёртка
        // порядок сохраняет — она только `map` по списку, — значит обещание, данное здесь,
        // держится всю партию, и `GameState.players` можно читать как есть.
        //
        // Пока обещания не было, восстанавливали его читатели: четыре экрана сортировали
        // список на каждой перерисовке, а доска ночи успела прочитать его **обоими
        // способами разом** — ширину колонки номеров по несортированному, строки
        // по сортированному. Одно правило, записанное в пяти местах, — это пять мест,
        // где его можно забыть.
        require(numbers == numbers.sortedBy { it.value }) {
            "Seats arrived out of order: ${numbers.map { it.value }}"
        }

        // **Фасад отказывает в невозможном, а не в неразумном** — и `RosterError` смешивает
        // то и другое. `UnknownRole`, `UnusableRole` и `CountMismatch` делают партию
        // несчитаемой: первая роняет каталог, вторая — резолвер посреди ночи, третья
        // не даёт раздать роли. `NoBlack` и `NoRed` — совет ведущему: стол без чёрных
        // движок считает честно и доводит до `NO_ONE_ALIVE`, и такая партия проверкой
        // описана (`GameEndingTest`). Запретить её здесь значило бы отнять у движка
        // законный исход ради правила, место которому — экран настройки.
        val fatal = setOf(RosterError.UnknownRole, RosterError.UnusableRole, RosterError.CountMismatch)
        // Одна и та же роль, поданная дважды, — не конфликт, а повтор; конфликт (два разных
        // описания под одним id) ловит сам каталог.
        val errors = RosterValidator.validate(config.roster, seats.size, RoleCatalog.of(roles.distinct()))
            .errors.filter { it in fatal }
        require(errors.isEmpty()) { "This table cannot be played: ${errors.joinToString()}" }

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
        check(state.phase == Phase.RoleAssignment) { "Roles are dealt before the first night; the phase is ${state.phase}" }

        val tableSeats = state.players.map { it.seat }.toSet()
        val dealtSeats = bySeat.keys
        require(dealtSeats == tableSeats) {
            val missing = (tableSeats - dealtSeats).map { it.value }.sorted()
            val extra = (dealtSeats - tableSeats).map { it.value }.sorted()
            "The deal does not cover the table: missing seats $missing, extra seats $extra"
        }

        val dealtRoster = bySeat.values.groupingBy { it }.eachCount()
        require(dealtRoster == state.config.roster) {
            fun render(roster: Map<RoleId, Int>) = roster.entries.associate { it.key.value to it.value }
            "The deal does not match the table's roster: dealt ${render(dealtRoster)}, while the table calls for ${render(state.config.roster)}"
        }

        apply(GameEvent.RolesAssigned(bySeat))
    }

    /**
     * Игрок выбывает вне ночи и голосования: решение ведущего или уход со стола.
     *
     * **Место обязано быть за этим столом и живым.** Свёртка на несуществующем месте
     * не делает ничего, на мёртвом — тоже, и это её законная терпимость: она обязана
     * переиграть любую записанную историю. Но событие при этом записывалось, и в архиве
     * оставалось удаление, которого не было, — карточка партии его показывала.
     */
    fun removePlayer(seat: SeatNo, reason: RemovalReason) {
        requireOpenTable()
        val player = state.players.firstOrNull { it.seat == seat }
        requireNotNull(player) { "There is no seat ${seat.value} at this table" }
        require(player.alive) { "Seat ${seat.value} is already out" }
        apply(GameEvent.PlayerRemoved(seat, reason))
    }

    /**
     * Ведущий даёт фол.
     *
     * **Фасад отказывает в невозможном, а не в спорном.** За что давать фол, решает ведущий
     * за столом, и приложению об этом судить нечем: список причин — справка регламента,
     * а не проверка. Отказывает фасад только в том, чего не бывает: фол мёртвому, фол
     * на закрытой партии, счётный фол за столом, где фолов не считают.
     *
     * **Дисквалифицирующая причина работает и при выключенном счёте.** Ноль в
     * [TableConfig.foulLimit] значит «фолы за этим столом не копят», а не «за подглядывание
     * ничего не будет»: первое — правило клуба, второе было бы дырой в игре.
     *
     * Удаление по порогу считает свёртка — здесь пишется одно событие на одно нажатие.
     *
     * @return место выбыло этим фолом.
     */
    fun giveFoul(seat: SeatNo, reason: FoulReason): Boolean {
        requireOpenTable()
        val player = state.players.firstOrNull { it.seat == seat }
        requireNotNull(player) { "There is no seat ${seat.value} at this table" }
        require(player.alive) { "Seat ${seat.value} is already out" }
        require(reason.disqualifying || state.config.foulLimit > 0) {
            "Fouls are not counted at this table: the limit is zero"
        }

        apply(GameEvent.FoulGiven(seat, reason))
        return !state.player(seat).alive
    }

    /** Отменяется только последнее событие: всё, что после, посчитано по несуществующей истории. */
    fun undo() {
        if (log.isEmpty()) return
        log.removeAt(log.lastIndex)
        state = GameReducer.fold(log, catalog)
        version++
    }

    /**
     * Круги, пришедшие с экрана, обязаны быть такими, какие резолвер мог бы породить сам:
     * места живые, руки не больше, чем голов за столом, голоса только за выставленных, и
     * второй круг — ровно та перестрелка, которую дал первый. Экран строит их так и сегодня
     * (`VoteController`), но фасад — последняя дверь перед архивом, и невозможное состояние
     * в него попадать не должно.
     */
    private fun requireRoundsAreLegal(rounds: List<VoteRound>) {
        val alive = state.alivePlayers.map { it.seat }.toSet()
        val hands = state.alivePlayers.sumOf { VoteResolver.weightOf(state, catalog, it.seat) }
        rounds.forEachIndexed { index, round ->
            val no = index + 1
            val strangers = (round.candidates + round.votes.keys).filterNot { it in alive }.distinct()
            require(strangers.isEmpty()) {
                "Round $no: seats not among the living stand or receive votes: ${strangers.map { it.value }.sorted()}"
            }
            require(round.votes.values.all { it >= 0 }) { "Round $no: a negative vote count" }
            require(round.votes.values.sum() <= hands) {
                "Round $no: ${round.votes.values.sum()} votes, while the table has $hands hands"
            }
            val outside = round.votes.filterValues { it > 0 }.keys
                .filterNot { round.candidates.isEmpty() || it in round.candidates }
            require(outside.isEmpty()) {
                "Round $no: votes for seats not standing: ${outside.map { it.value }.sorted()}"
            }
        }
        if (rounds.size == 2) {
            val first = VoteResolver.next(state, listOf(rounds[0]))
            require(first is VoteStep.Runoff && rounds[1].candidates.toSet() == first.candidates.toSet()) {
                "The second round does not follow from the first: the first gave $first, the second put up ${rounds[1].candidates.map { it.value }}"
            }
        }
    }

    /**
     * Партия, у которой уже есть победитель, дальше не играется.
     *
     * `winState()` — запрос, и сам по себе он ничего не останавливает: забудь приложение
     * его опросить, и фасад свёл бы ещё одну ночь в законченной игре. Поэтому каждый ход
     * начинается с этой проверки, а закрыть партию можно только событием `GameFinished`.
     */
    /**
     * Фол и удаление принимаются **с раздачи и до закрытия партии** — в том числе когда роли
     * ещё раздают и когда ночь уже решила исход. Игрок, обматерившийся во время раздачи, или
     * разговаривавший в решающую ночь, получает то же, что получил бы днём: иначе ни
     * статистика, ни разбор об этом не узнают. Отказывают только `Setup` (стола нет)
     * и `Finished` (партия закрыта).
     */
    private fun requireOpenTable() {
        check(state.phase != Phase.Setup) { "The table is not set yet" }
        check(state.phase != Phase.Finished) { "The game is already closed" }
    }

    private fun requirePlayable() {
        check(state.phase != Phase.Finished) { "The game is already closed" }
        val win = winState()
        check(win == WinState.Continue) { "The game is decided ($win); only GameFinished remains to be recorded" }
    }

    /** Черновик ночи превращается в одно событие. До этого вызова история не менялась. */
    fun commitNight(actions: List<NightAction>): NightOutcome {
        requirePlayable()
        val night = (state.phase as? Phase.Night)?.n
            ?: throw IllegalStateException("A night can only be resolved in the night phase; the phase is ${state.phase}")

        // Ночь знакомства действий не содержит, и резолвер об этом не знает — он посчитает
        // любые заявки, которые ему дадут. Осмысленность последовательности стережёт фасад.
        require(actions.isEmpty() || NightPlanner.plan(state, catalog).isNotEmpty()) {
            "Nobody acts this night, so there can be no claims"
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
            "A team does not shoot its own: ${ownFire.joinToString { it.target.value.toString() }}"
        }

        // **Заявки уезжают в архив в каноническом порядке, а не в том, в каком их ввели.**
        //
        // Ночь одновременна по построению: живые снимаются один раз до конвейера, и «сперва
        // выстрел, потом проверка» в ней не значит ничего. Порядок ввода — шум ведущего:
        // он зависит от того, в каком углу экрана палец оказался первым.
        //
        // Множества исхода канонизируются внутри резолвера ровно по этому доводу, а список
        // заявок его не получал — и две записи одной и той же ночи расходились побайтово.
        // Нашёл перебор инвариантов; ни одного читателя, зависящего от порядка, нет:
        // свёртка агрегирует множествами, карточка партии печатает заявки списком
        // и всё равно зовёт `distinct`.
        val canonical = actions.sortedWith(
            compareBy({ it.actorSeat.value }, { it.roleId.value }, { it.abilityIndex }, { it.target.value }),
        )
        val outcome = NightResolver.resolve(state, catalog, canonical)
        apply(GameEvent.NightResolved(night, canonical, outcome))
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

        val claims = actions.map { action ->
            val step = plan[action.roleId to action.abilityIndex]
            requireNotNull(step) {
                "Role ${action.roleId.value} does not act with ability ${action.abilityIndex} this night"
            }
            require(action.actorSeat in step.actorSeats) {
                "Seat ${action.actorSeat.value} does not hold role ${action.roleId.value} at this step"
            }
            require(action.target in NightPlanner.allowedTargets(state, catalog, step, action.actorSeat)) {
                "Seat ${action.target.value} is not a legal target for ${action.roleId.value}"
            }
            action to step
        }

        // Единственность считается **по шагу плана**, а не по месту: фракция ходит за ночь один
        // раз, кто бы из её членов ни подал заявку, а одиночная способность — один раз на место
        // и на пару «роль, способность». Прежний ключ «место, номер способности» пропускал два
        // выстрела фракции от разных мест и отвергал самодельную роль, у которой своя проверка
        // и чужой выстрел делят номер.
        val twice = claims.groupingBy<Pair<NightAction, NightStep>, NightClaim> { (action, step) ->
            if (step.actor == Actor.FACTION) {
                FactionClaim(step.roleId, step.abilityIndex)
            } else {
                SoloClaim(action.actorSeat, action.roleId, action.abilityIndex)
            }
        }.eachCount().filterValues { it > 1 }.keys
        require(twice.isEmpty()) {
            twice.joinToString { claim ->
                when (claim) {
                    is FactionClaim -> "a faction acts once a night: role ${claim.roleId.value}, ability ${claim.abilityIndex}"
                    is SoloClaim -> "one ability acts once a night: seat ${claim.seat.value}, ability ${claim.abilityIndex}"
                }
            }.replaceFirstChar { it.uppercase() }
        }
    }

    /**
     * Итог голосования считает движок. Раньше список изгнанных приходил снаружи, и любой,
     * кто забыл про защиту адвоката, писал в архив изгнание, которого по правилам не было.
     */
    fun commitVote(rounds: List<VoteRound>, raiseAllAnswer: Boolean? = null): VoteStep {
        requirePlayable()
        val day = (state.phase as? Phase.Day)?.n
            ?: throw IllegalStateException("A vote is only possible by day; the phase is ${state.phase}")
        require(!(day == 1 && state.config.firstDayNoVote)) {
            "The first day has no vote: that is how the table is set"
        }

        requireRoundsAreLegal(rounds)
        val step = VoteResolver.next(state, rounds)

        // **Ответ пишется только на заданный вопрос.** Ветки разбирались по порядку, и когда
        // голосование решалось само, а `raiseAllAnswer` приходил непустым, в архив всё равно
        // уезжал ответ — прямо против того, что обещает поле события: «null, если до вопроса
        // не дошло». Архив утверждал, что город отвечал на «поднимать всех», хотя его никто
        // не спрашивал.
        require(raiseAllAnswer == null || step is VoteStep.RaiseAll) {
            "The city was not asked whether to raise everyone: the vote decided itself ($step)"
        }

        // **Возвращается то, чем день кончился, а не то, о чём спрашивали.** В ветке
        // «поднимать всех» отсюда уезжал сам вопрос — уже после того, как ответ на него
        // записан в архив. Сегодня возврат никто не читал, и только это скрывало
        // несоответствие; живая партия на стенде показала его первой же перестрелкой.
        val decided = when {
            raiseAllAnswer != null && step is VoteStep.RaiseAll ->
                VoteResolver.afterRaiseAll(state, step.candidates, raiseAllAnswer)
            step is VoteStep.Decided -> step
            else -> throw IllegalStateException("The vote is not finished: $step")
        }

        apply(GameEvent.VoteResolved(day, rounds, decided.eliminated, raiseAllAnswer))
        return decided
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
            ?: throw IllegalStateException("A day can only be skipped by day; the phase is ${state.phase}")
        require(!(day == 1 && state.config.firstDayNoVote)) {
            "The first day has no vote: that is how the table is set"
        }
        require(state.config.skipVoteOnMajority) { "Skipping the day is switched off in this table's setup" }
        require(rounds.size <= 2) {
            "There are at most two voting rounds before a refusal, got ${rounds.size}"
        }
        requireRoundsAreLegal(rounds)
        require(votesFor in 0..state.alivePlayers.size) {
            "$votesFor votes to skip with ${state.alivePlayers.size} alive"
        }
        require(VoteResolver.skipCarries(state, votesFor)) {
            "$votesFor of ${state.alivePlayers.size} to skip: strictly more than half is needed"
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
            ?: throw IllegalStateException("A day can only be ended by day; the phase is ${state.phase}")
        apply(GameEvent.DayEnded(day))
    }

    /** Закрыть партию. Единственный выход из состояния, которое запрещает `requirePlayable`. */
    fun finish() {
        check(state.phase != Phase.Finished) { "The game is already closed" }
        // Нерозданный стол `WinChecker` читает как победу красных (ни чёрных, ни нейтралов), и
        // `ending()` от этого защищён флагом раздачи. Закрытие обязано быть защищено так же:
        // партия, в которой роли не раздавали, не может кончиться ничьей победой.
        check(state.phase is Phase.Night || state.phase is Phase.Day) {
            "Only a played game can be closed; the phase is ${state.phase}"
        }
        val win = winState()
        check(win != WinState.Continue) { "The game is not decided yet" }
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
        endingCache?.let { (at, ending) -> if (at == version) return ending }
        val ending = computeEnding()
        endingCache = version to ending
        return ending
    }

    /**
     * Исход считается свёрткой всей ленты — работа, линейная по партии, а экраны зовут
     * `ending()` на каждой перерисовке. Кэш живёт, пока лента не изменилась; ключ — счётчик
     * правок, а не длина ленты: после `undo` и нового хода длина совпадёт, а лента — нет.
     */
    private var version = 0
    private var endingCache: Pair<Int, GameEnding?>? = null

    private fun computeEnding(): GameEnding? {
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
                ?: throw IllegalArgumentException("A game without a TableSet event")
            val game = Game(RoleCatalog.of(start.roles.distinct()))
            for (event in events) game.apply(event)
            return game
        }
    }
}

/** Ключ единственности ночной заявки — см. `requireNightIsPlayable`. */
private sealed interface NightClaim

/** Фракция ходит один раз за ночь, кто бы из неё ни подал. */
private data class FactionClaim(val roleId: RoleId, val abilityIndex: Int) : NightClaim

/** Одиночная способность — один раз на место. */
private data class SoloClaim(val seat: SeatNo, val roleId: RoleId, val abilityIndex: Int) : NightClaim
