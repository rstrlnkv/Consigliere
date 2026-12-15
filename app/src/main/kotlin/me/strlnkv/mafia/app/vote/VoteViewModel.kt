package me.strlnkv.mafia.app.vote

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.VoteStep

/**
 * Круг голосования, каким его видит экран, — неизменяемый снимок [VoteController].
 *
 * Контроллер намеренно остаётся чистым Kotlin и о Compose ничего не знает, а изменения
 * внутри его карт перерисовку бы не вызвали. Поэтому модель после каждого хода
 * выкладывает новый снимок, и экран читает данные, а не живой объект.
 */
data class VoteUiState(
    val round: Int,
    val runoff: Boolean,
    /** Кто выставлен: все живые в первом круге, только лидеры в перестрелке. */
    val standing: List<SeatNo>,
    val alive: List<SeatNo>,
    /** Взвешенный счёт по кандидатам. Мест без голосов здесь нет. */
    val tally: Map<SeatNo, Int>,
    /** Кто за кого: бюллетени этого круга. */
    val ballots: Map<SeatNo, SeatNo>,
    val remainingVoters: List<SeatNo>,
    /** Вес голоса каждого живого места: у мэра два. Экран печатает «×2» у голосующего. */
    val weights: Map<SeatNo, Int>,
    /** Лидеры последнего подведённого круга — кого прикрыл адвокат, `Decided` не говорит. */
    val leaders: List<SeatNo>,
    /** Непусто, пока город не ответил «поднимать всех» да или нет. */
    val raiseAllCandidates: List<SeatNo>,
    /** Стол разрешил отказываться от голосования — только тогда экран показывает кнопку. */
    val skipOffered: Boolean,
    /** Сколько голов нужно за пропуск: экран называет это число рядом с поднятыми руками. */
    val skipNeeded: Int,
    /** Чем кончилось: решение резолвера, отказ города или `null`, пока круг идёт. */
    val outcome: VoteOutcome?,
    /** Круг собирается счётом, а не поимённо: тап по месту ставит число, а не открывает список. */
    val byCount: Boolean,
    /** Сколько рук поднято головами. В поимённом это число бюллетеней, в счёте — сумма. */
    val handsRaised: Int,
    /**
     * Город спрошен «поднимать всех» — сейчас или уже отвечено.
     *
     * Отдельно от [raiseAllCandidates], который пустеет вместе с ответом: лента кругов
     * обязана показать «Поднимать всех» пройденным и на экране исхода, а по опустевшему
     * списку кандидатов «спрашивали и ответили» неотличимо от «не спрашивали вовсе».
     */
    val raiseAllAsked: Boolean = false,
    /**
     * The city's last attempt to skip the day, or `null` before any attempt — see [SkipAttempt].
     * The screen reads this to learn whether a skip carried instead of a value handed back by
     * `move`'s block: `move` runs asynchronously, so that value is read before the model writes
     * it.
     */
    val lastSkipAttempt: SkipAttempt? = null,
) {
    val finished: Boolean get() = outcome != null

    /** Исход в терминах резолвера. У отказа города его нет — см. `VoteController.result`. */
    val result: VoteStep.Decided? get() = (outcome as? VoteOutcome.Decided)?.step
    val awaitingRaiseAll: Boolean get() = raiseAllCandidates.isNotEmpty()
    val votesCast: Int get() = tally.values.sum()

    fun votersFor(candidate: SeatNo): List<SeatNo> =
        ballots.filterValues { it == candidate }.keys.sorted()

    /**
     * Последняя записанная рука — голосующий и кандидат, — или `null`, пока круг пуст.
     *
     * Держится **порядком** [ballots], а не отдельным полем: контроллер копит бюллетени
     * в `LinkedHashMap`, и «последний» там — свойство самой карты, а не второе её описание,
     * которое можно забыть обновить (`VoteController.ballots`).
     */
    val lastBallot: Pair<SeatNo, SeatNo>?
        get() = ballots.entries.lastOrNull()?.let { it.key to it.value }
}

/**
 * Words [VoteViewModel] needs but has no `Context` to resolve: a plain
 * class takes the resolved word from whichever caller does have a scope, the same shape
 * [me.strlnkv.mafia.app.main.MainViewModel.unreadable] already draws. [controller] is handed
 * straight to every [VoteController] this model builds — restoring, syncing to the game or
 * cancelling all recreate one — so the words travel with it rather than being resolved twice.
 */
data class VoteViewModelWords(
    /** "Voting opens only in the daytime; it is now %1$s." */
    val dayOnly: String,
    val alreadyCommitted: String,
    val notDecided: String,
    val controller: VoteControllerWords,
)

/**
 * Дневное голосование на экране: один [VoteController] и одна кнопка фиксации.
 *
 * Модель намеренно тонкая — правила круга живут в контроллере, правила голосования
 * в `VoteResolver`. Здесь остаётся ровно то, чего контроллер знать не должен: какой
 * сейчас день, как зовут места, когда голосование пора записать в партию и как
 * пачка поднятых рук превращается в бюллетени ([setVoters]).
 *
 * Контроллер держит состояние партии неизменным на всё голосование (см. его KDoc).
 * Поэтому смена состояния снаружи обрабатывается пересозданием — [syncToGame], —
 * а не подсовыванием нового состояния в живой контроллер: круг, посчитанный наполовину
 * по одному столу и наполовину по другому, врал бы тихо.
 */
class VoteViewModel(private val session: GameSession, private val words: VoteViewModelWords) {

    /** Состояние партии, от которого считается текущее голосование. */
    private var basis: GameState = session.state.value

    val day: Int = checkNotNull((basis.phase as? Phase.Day)?.n) {
        String.format(words.dayOnly, basis.phase)
    }

    var controller: VoteController = VoteController(basis, session.catalog, words.controller)
        private set

    var ui: VoteUiState by mutableStateOf(snapshot())
        private set

    /** Голосование уже записано в партию — второй раз его фиксировать нельзя. */
    var committed: Boolean = false
        private set

    /** Места стола такими, какими их видит это голосование: имена, роли, кто жив. */
    val players: List<PlayerState> get() = basis.players

    fun name(seat: SeatNo): String = basis.players.firstOrNull { it.seat == seat }?.name.orEmpty()

    /**
     * Круги, поднятые из сохранённого состояния после пересоздания активности, **переигрываются**
     * контроллером заново, бюллетень за бюллетенем: так восстановленный день проходит те же
     * проверки, что и живой, и невозможное состояние не поднимается. Бюллетень, который
     * контроллер отверг (стол успел измениться), пропускается.
     *
     * A round counted by hand has nothing in its [rounds] entry — `VoteController.castVote`
     * never sees a name in that mode — and [roundCounts] carries it instead; the two are never
     * both non-empty for the same index. The round still open works the same way, between
     * [current] and [currentCounts], with [byCount] saying which one to trust when neither has
     * a single vote yet.
     */
    fun restore(
        rounds: List<Map<SeatNo, SeatNo>>,
        roundCounts: List<Map<SeatNo, Int>>,
        current: Map<SeatNo, SeatNo>,
        currentCounts: Map<SeatNo, Int>,
        byCount: Boolean,
        raiseAllAnswer: Boolean?,
        skipVoters: Set<SeatNo>?,
    ) {
        if (committed) return
        controller = VoteController(basis, session.catalog, words.controller)
        rounds.indices.forEach { index ->
            val counts = roundCounts.getOrElse(index) { emptyMap() }
            // An empty final round closes immediately. Once closed, its mode is locked.
            val emptyFinal = index == rounds.lastIndex && rounds[index].isEmpty() && counts.isEmpty()
            runCatching { controller.setByCount(counts.isNotEmpty() || (emptyFinal && byCount)) }
            if (counts.isNotEmpty()) {
                counts.forEach { (candidate, votes) -> runCatching { controller.setVotes(candidate, votes) } }
            } else {
                rounds[index].forEach { (voter, target) -> runCatching { controller.castVote(voter, target) } }
            }
            controller.finishRound()
        }
        runCatching { controller.setByCount(byCount) }
        if (byCount) {
            currentCounts.forEach { (candidate, votes) -> runCatching { controller.setVotes(candidate, votes) } }
        } else {
            current.forEach { (voter, target) -> runCatching { controller.castVote(voter, target) } }
        }
        if (raiseAllAnswer != null && controller.awaitingRaiseAll) controller.answerRaiseAll(raiseAllAnswer)
        if (skipVoters != null) runCatching { controller.putSkipToTheCity(skipVoters) }
        ui = snapshot()
    }

    /**
     * Кто голосует за этого кандидата — списком целиком, а не по одному человеку.
     *
     * За столом руки поднимаются пачкой, и ведущий отмечает их одним заходом: всё, чего
     * нет в `voters`, снимается, всё новое — записывается. Отсюда же берётся и снятие
     * ошибочного голоса: место, убранное из списка, возвращается к тем, кто ещё не голосовал.
     */
    fun setVoters(candidate: SeatNo, voters: Set<SeatNo>) {
        controller.setVoters(candidate, voters)
        ui = snapshot()
    }

    /**
     * Сколько рук за кандидата — ввод счётом.
     *
     * Отдельный путь рядом с [setVoters], а не ветка внутри: способы не смешиваются даже
     * на уровне вызова, и экран, позвавший не тот, упадёт сразу, а не запишет половину
     * круга мимо.
     */
    fun setVotes(candidate: SeatNo, votes: Int) {
        controller.setVotes(candidate, votes)
        ui = snapshot()
    }

    /** Поставить способ ввода. Зовётся один раз на круг, из настроек ведущего. */
    fun setByCount(on: Boolean) {
        if (controller.byCount == on || !controller.countableTable && on) return
        controller.setByCount(on)
        ui = snapshot()
    }

    /** Можно ли собирать этот стол счётом — за столом с мэром нельзя. */
    val countableTable: Boolean get() = controller.countableTable

    /**
     * Finish the round named by [forRound], defaulting to whichever round is open now.
     *
     * A repeat, or a tap that names a round already closed, answers what that round decided —
     * see `VoteController.finishRound` — rather than `null`: the screen has the same nothing
     * new to do with either, but the value itself is the round's real answer, not an absence.
     */
    fun finishRound(forRound: Int = controller.round): VoteStep? =
        controller.finishRound(forRound).also { ui = snapshot() }

    /** The city's answer. A repeat answers with the outcome the first answer already decided. */
    fun answerRaiseAll(raiseAll: Boolean): VoteStep.Decided? =
        controller.answerRaiseAll(raiseAll).also { ui = snapshot() }

    /**
     * Город отвечает на вопрос о пропуске: поднятые руки пачкой, как и в круге.
     * Возвращает `true`, если отказ прошёл; `false` оставляет круг нетронутым,
     * и экрану остаётся сказать об этом словами.
     *
     * [ask] passes straight through to [VoteController.putSkipToTheCity] — see its KDoc and
     * [SkipAttempt] for what it names and why a caller that does not track it can leave it
     * at its default.
     */
    fun putSkipToTheCity(voters: Set<SeatNo>, ask: Int = 0): Boolean =
        controller.putSkipToTheCity(voters, ask).also { ui = snapshot() }

    /**
     * Партия изменилась под голосованием (ведущий убрал игрока, отменил ход) — начать
     * круг заново от нового состояния. Возвращает `true`, если контроллер пересоздан.
     *
     * После фиксации не делает ничего: состояние там меняется как раз из-за самого
     * голосования, и «обновляться» на собственный результат было бы кругом.
     *
     * A foul that removes nobody only moves `GameState.fouls`, which nothing this controller
     * reads depends on — rebuilding on it would throw away every hand raised so far, and the
     * host's chosen input mode with them, for a fact the vote does not use. The comparison
     * below is the table itself, not the whole state: a seat leaving or a role turning over
     * still rebuilds, same as before.
     *
     * The rebuild carries the host's input mode over to the fresh controller: a
     * new [VoteController] always starts by name, and nothing else re-applies the setting once
     * the round it would key on is already the one open — see `MafiaApp.kt`'s effect on
     * `hostSettings?.voteByCount`. `runCatching` covers the one table that can no longer take
     * the mode it had — a removal that leaves a mayor where there was none — in which case the
     * fresh controller just stays by name, same as it starts.
     */
    fun syncToGame(): Boolean {
        if (committed) return false
        val current = session.state.value
        if (current == basis) return false
        if ((current.phase as? Phase.Day)?.n != day) return false
        if (current.players == basis.players) return false
        val wasByCount = controller.byCount
        basis = current
        controller = VoteController(current, session.catalog, words.controller)
        runCatching { controller.setByCount(wasByCount) }
        ui = snapshot()
        return true
    }

    /**
     * Записать голосование в партию одним событием. Дальше этот экран уже не нужен.
     *
     * Событий два, по исходу: голосование уезжает в `commitVote`, отказ города —
     * в `skipVote`, и круги, сыгранные до отказа, едут вместе с ним: они были.
     */
    suspend fun commit() {
        check(!committed) { words.alreadyCommitted }
        when (val outcome = controller.outcome) {
            null -> error(words.notDecided)
            is VoteOutcome.Decided -> session.commitVote(controller.rounds, controller.raiseAllAnswer)
            is VoteOutcome.Skipped -> session.skipVote(outcome.votesFor, controller.rounds)
        }
        committed = true
    }

    /**
     * Отменить голосование: если оно уже записано — снять событие с партии
     * (`GameSession.undo`), а не только сбросить круг. Круг в любом случае возвращается
     * к пустому: «отмена» здесь означает «пересчитать этот день заново».
     *
     * Оба исхода снимаются одинаково, хотя события разные — `VoteResolved` у голосования
     * и `VoteSkipped` у отказа города: отменяется последнее событие партии, а какое оно,
     * решил `commit`, и знать это здесь не нужно.
     *
     * After a cancel the model is fit for use again: `committed` is reset, and the controller
     * is built from whatever state the game returned to — the same path as [syncToGame],
     * including the input mode carried over the same way.
     */
    suspend fun cancel() {
        if (committed) {
            session.undo()
            committed = false
        }
        val wasByCount = controller.byCount
        basis = session.state.value
        controller = VoteController(basis, session.catalog, words.controller)
        runCatching { controller.setByCount(wasByCount) }
        ui = snapshot()
    }

    private fun snapshot(): VoteUiState = VoteUiState(
        round = controller.round,
        runoff = controller.runoff,
        standing = controller.standing,
        alive = controller.alive,
        tally = controller.tally,
        ballots = controller.ballots,
        remainingVoters = controller.remainingVoters,
        weights = controller.alive.associateWith(controller::weightOf),
        leaders = controller.leaders,
        raiseAllCandidates = controller.raiseAllCandidates,
        skipOffered = controller.skipOffered,
        skipNeeded = controller.skipNeeded,
        outcome = controller.outcome,
        byCount = controller.byCount,
        handsRaised = controller.handsRaised,
        raiseAllAsked = controller.awaitingRaiseAll || controller.raiseAllAnswer != null,
        lastSkipAttempt = controller.lastSkipAttempt,
    )
}
