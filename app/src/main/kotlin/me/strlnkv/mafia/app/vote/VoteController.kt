package me.strlnkv.mafia.app.vote

import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.VoteEnd
import me.strlnkv.mafia.engine.VoteResolver
import me.strlnkv.mafia.engine.VoteRound
import me.strlnkv.mafia.engine.VoteStep

/**
 * Чем кончилось голосование, каким его показывает экран.
 *
 * Причин у голосования четыре — их перечисляет `VoteEnd`, — но исходов пять: город
 * может отказаться голосовать вовсе, и это не «никого не увели» ([[what-computes-what#The town may refuse to vote]]). Пятый
 * исход не втискивается в `VoteEnd` намеренно: движок пишет его отдельным событием
 * `VoteSkipped`, а не голосованием с пустым результатом, и экран обязан говорить
 * о нём отдельными словами.
 */
sealed interface VoteOutcome {

    /** Голосование состоялось: резолвер сказал, кто уходит и почему. */
    data class Decided(val step: VoteStep.Decided) : VoteOutcome

    /** Город отказался голосовать: [votesFor] голов из живых подняли руку за пропуск. */
    data class Skipped(val votesFor: Int) : VoteOutcome
}

/**
 * The city's last attempt to put the skip to a vote, published for the screen to read.
 *
 * `MafiaApp.move` runs [VoteController.putSkipToTheCity] asynchronously — `rememberCoroutineScope`
 * is backed by `AndroidUiDispatcher`, which always posts rather than running its block before
 * `launch` returns — so a caller that reads the call's return value right after `move` reads it
 * before the model has written anything (finding F1, `MafiaApp.kt`). A carried skip is visible
 * afterwards through [VoteUiState.outcome]; a missed one leaves nothing else behind, since
 * nothing about the table changes when it does not carry (`VoteController.putSkipToTheCity`'s
 * KDoc).
 *
 * [ask] tells two misses with the same [votes] apart without counting calls: it names which
 * opening of the ask-skip sheet a call was made from, and only `VoteScreen`'s `skipAsk` advances
 * it, once per opening of the sheet — a double tap on the sheet's own confirm button reuses the
 * same opening and therefore the same [ask], so both taps publish an equal [SkipAttempt] and
 * `VoteScreen`'s effect, keyed on it, does not relaunch on the second one. A call made without the
 * sheet at all — a restore replaying a saved skip, every direct call in
 * `VoteControllerTest`/`VoteViewModelTest` — passes no [ask] and gets the parameter's default
 * instead, on every such call and not because it repeats anything: `VoteViewModelTest`'s restore
 * tests save a skip with the default and replay it with the default, so `back.ui` matches `vm.ui`
 * there for comparing the same default to itself, not for repeating a live [ask]. A live repeat
 * through the screen after a restore would carry a nonzero [ask] the replay never had, and that
 * difference answers for nothing: [skipVoters] is set only when a skip carries, so a restore only
 * ever replays a carried skip, and `VoteScreen`'s effect above only writes on a miss. A counter
 * incremented on every call was tried here once and dropped: it changed on a repeat of the same
 * tap too, which broke the sheet's own rule above.
 */
data class SkipAttempt(val votes: Int, val carried: Boolean, val ask: Int = 0)

/**
 * Words [VoteController]'s `check`/`require` refusals need but have no `Context` to resolve —
 * Task 19, Stage 3: a plain class takes the resolved word from whichever caller does have
 * a scope, the same shape [me.strlnkv.mafia.app.main.MainViewModel.unreadable] already draws.
 * These refusals fire only on a programmer error — a caller ignoring [VoteController]'s own
 * state — so a host never reads them, but they are Cyrillic literals in `:app` all the same.
 */
data class VoteControllerWords(
    val closed: String,
    val inputLocked: String,
    val notCountable: String,
    /** "Seat %1$d does not vote: it is not among the living." */
    val voterNotAlive: String,
    /** "Seat %1$d has already voted in this round." */
    val voterAlreadyCast: String,
    /** "Seat %1$d is not standing in this round." */
    val notStanding: String,
    val roundByName: String,
    val negativeHands: String,
    /** "%1$d hands raised against %2$d alive." */
    val handsExceedAlive: String,
    val alreadyFinished: String,
    val awaitingRaiseAll: String,
    val raiseAllNotAsked: String,
    val skipNotOffered: String,
    /** "The living vote to skip, and %1$s do not." */
    val skipStrangers: String,
)

/**
 * Ход одного дневного голосования, круг за кругом.
 *
 * `VoteResolver.next` — пошаговый: ему нужны уже сыгранные круги, и он говорит, что делать
 * дальше. Круги здесь и накапливаются, пока ведущий проводит перестрелку или «поднимает всех»,
 * и только когда голосование решено — `GameSession.commitVote` фиксирует их в архиве одним
 * событием. До этого момента ничего не записано: как и `NightDraft`, контроллер даёт увидеть
 * исход раньше, чем он станет частью партии, но здесь, в отличие от ночи, самого исхода
 * не узнать, не спросив резолвер, — раунды голосования решают, будет ли следующий круг.
 *
 * **Голоса вводятся поимённо.** Контроллер держит бюллетени — кто за кого, — а не счётчики,
 * и из них выводит взвешенный итог круга. Это сильнее счётчиков ровно в одном месте, и место
 * это важное: двойной голос становится невозможен по построению, а не ловится предупреждением
 * после. Наружу, в `VoteRound`, по-прежнему уходят **взвешенные** итоги без имён: движок
 * бюллетеней не видит и видеть не должен (см. KDoc `VoteRound`).
 *
 * `GameState` берётся один раз, при создании, и держится неизменным на всё голосование:
 * вес голоса каждого места вычисляется от него в момент подсчёта. Если игрок выбывает
 * между кругами одного и того же голосования — редкий, но не исключённый случай, —
 * контроллер этого не заметит: у него нет способа увидеть более свежее состояние,
 * и это осознанный выбор, а не недосмотр. Голосование целиком читает игру такой,
 * какой она была в начале дня, — ровно так же, как сам `VoteResolver.next` принимает
 * один и тот же `state` на каждый круг, а не пересчитывает его между ними. Экрану,
 * увидевшему новое состояние партии, полагается создать новый контроллер, а не менять этот.
 *
 * **A repeated tap answers what the first one answered.** A control's disabled state lags
 * the redraw that would show it: a frame or two passes between a tap and the screen's next
 * frame, so a second tap — ordinary, not rare — lands here after the action already applied.
 * It used to meet a `check` and kill the game mid-day. Now such a call changes nothing and
 * returns the previous answer; the only checks left hard are the ones behind a host's own
 * mistake — a vote past the standing candidates, a second vote from one seat, a count at
 * a table with a mayor. The difference is who the refusal is for: a host's mistake he must
 * see, a repeat of his own tap he must not.
 */
class VoteController(
    private val state: GameState,
    private val catalog: RoleCatalog,
    private val words: VoteControllerWords,
) {

    /** Круги, уже подведённые резолвером. Второй раунд — последний: третьего протокол не знает. */
    private val playedRounds = mutableListOf<VoteRound>()

    /** Бюллетени сыгранных кругов — кто за кого. Круг хранит только счёт, а восстановить можно только руки. */
    private val playedBallots = mutableListOf<Map<SeatNo, SeatNo>>()

    /** Явные кандидаты текущего круга; пусто значит «все живые», как того просит протокол круга 1. */
    private var roundCandidates: List<SeatNo> = emptyList()

    /** Бюллетени текущего круга: голосующий → за кого. Каждый живой попадает сюда не более раза. */
    private val cast = linkedMapOf<SeatNo, SeatNo>()

    /**
     * Голоса, введённые **счётом**: кандидат → сколько рук за него подняли.
     *
     * Второе хранилище, а не поле в первом, потому что это два разных знания. Поимённый
     * ввод знает, **кто** голосовал, и из этого выводит счёт; ввод счётом знает только
     * счёт и вывести из него имена не может. Слить их в одно значило бы завести
     * полузаполненные бюллетени без голосующих — и `votersFor` начал бы врать молча.
     *
     * Оба хранилища одновременно не заполняются: режим выбран до круга и на круге не
     * меняется ([byCount]).
     */
    private val counted = linkedMapOf<SeatNo, Int>()

    private var awaitingRaiseAllCandidates: List<SeatNo>? = null

    /**
     * What the resolver answered on the last finished round — the answer for a repeated tap.
     *
     * `null` means "no round has been finished yet": voting is either still open, or it ended
     * by the city's refusal to vote rather than by a round.
     */
    private var lastStep: VoteStep? = null

    /**
     * What each round decided, keyed by its own number — the answer for a tap that names a
     * round already closed.
     *
     * A double tap on "finish round" is two taps of one gesture: the control's disabled state
     * lags a frame behind the model, so both taps can reach [finishRound] before the screen
     * ever shows the round has moved on. The second tap and a genuine empty runoff look
     * identical to a call that does not say which round it was for — `cast`/`counted` are
     * already cleared either way — so the call has to carry the round, and this is where an
     * answer for a round that is not the current one is looked up instead of computed again.
     */
    private val closedRounds = mutableMapOf<Int, VoteStep>()

    /** Исход голосования, когда он есть: решение резолвера или отказ города голосовать. */
    var outcome: VoteOutcome? = null
        private set

    /**
     * Исход в терминах резолвера — то, что уедет в `commitVote`. У отказа города такого
     * исхода нет: `null` здесь означает не «ещё не решено», а «решено не голосованием»,
     * и экран отличает одно от другого по [outcome], а не по этому полю.
     */
    val result: VoteStep.Decided? get() = (outcome as? VoteOutcome.Decided)?.step

    /** Ответ города на «поднимать всех», если его вообще спрашивали, — для `commitVote`. */
    var raiseAllAnswer: Boolean? = null
        private set

    /** Голосование окончено: экран показывает исход, а не собирает круг. */
    val finished: Boolean get() = outcome != null

    /** Город спрошен «поднимать всех» и ждёт ответа да/нет. */
    val awaitingRaiseAll: Boolean get() = awaitingRaiseAllCandidates != null

    /** Кого спрашивают «поднимать всех» — экран называет их вслух вместе с вопросом. */
    val raiseAllCandidates: List<SeatNo> get() = awaitingRaiseAllCandidates.orEmpty()

    /** Живые места по возрастанию — и те, кто голосует, и те, из кого выбирают. */
    val alive: List<SeatNo> get() = state.alivePlayers.map { it.seat }.sorted()

    /** Кто стоит в текущем круге: все живые в первом, только лидеры в перестрелке. */
    val standing: List<SeatNo> get() = roundCandidates.ifEmpty { alive }

    /** Перестрелка: круг не первый, кандидаты сужены до вчерашних лидеров. */
    val runoff: Boolean get() = roundCandidates.isNotEmpty()

    /** Номер текущего круга, 1 или 2. */
    val round: Int get() = playedRounds.size + 1

    /** Сыгранные круги — то, что уедет в архив через `GameSession.commitVote`. */
    val rounds: List<VoteRound> get() = playedRounds.toList()

    val ballotRounds: List<Map<SeatNo, SeatNo>> get() = playedBallots.toList()

    /**
     * Raised-hand counts of each closed round, candidate to votes — the counted twin of
     * [ballotRounds]. A round counted by hand leaves [ballotRounds] empty for its index, since
     * `cast` never receives a name in that mode; here the round's own recorded tally
     * ([VoteRound.votes]) stands in for the raw count instead, which is the same number in
     * count mode by construction ([countableTable] bars the one case — a weighted vote — where
     * it would not be. A round with nobody voting at all is empty on both sides, which is the
     * correct answer for either mode.
     */
    val countedRounds: List<Map<SeatNo, Int>>
        get() = playedRounds.mapIndexed { i, round -> if (playedBallots[i].isEmpty()) round.votes else emptyMap() }

    /** Кто поднял руку за пропуск дня, если его ставили городу; иначе `null`. */
    var skipVoters: Set<SeatNo>? = null
        private set

    /** The most recent [putSkipToTheCity] call, published for the screen — see [SkipAttempt]. */
    var lastSkipAttempt: SkipAttempt? = null
        private set

    /**
     * Лидеры последнего подведённого круга. `VoteStep.Decided` их не называет — при
     * `PROTECTED` он отдаёт пустой список изгнанных, — а экрану нужно сказать вслух,
     * кого именно прикрыл адвокат. Считается по уже отфильтрованному кругу: в `tally`
     * попадают только живые кандидаты этого круга, поэтому отбор здесь — просто максимум,
     * а не второе издание правил `VoteResolver.next`.
     */
    val leaders: List<SeatNo>
        get() {
            val votes = playedRounds.lastOrNull()?.votes ?: return emptyList()
            val best = votes.values.maxOrNull() ?: 0
            if (best <= 0) return emptyList()
            return votes.filterValues { it == best }.keys.sorted()
        }

    /**
     * Кто за кого проголосовал в этом круге, только на чтение.
     *
     * **Порядок — это порядок подачи, и он часть договора, а не следствие реализации.**
     * `cast` — `LinkedHashMap`, `toMap` его порядок сохраняет, снятие голоса убирает место
     * из середины, а поданный заново встаёт в конец. На этом стоит кнопка «Отменить голос»
     * на экране круга: снимается **последняя записанная** рука, а не «какая-нибудь».
     * Заменить карту на несортированную — значит сломать эту кнопку, ничего не сказав
     * ни компилятору, ни экрану; за этим следит `VoteControllerTest`.
     */
    val ballots: Map<SeatNo, SeatNo> get() = cast.toMap()

    /**
     * Raised-hand counts of the round still open — the counted twin of [ballots], for a draft
     * that has to survive activity recreation. Always empty unless [byCount], since [counted]
     * only ever receives an entry through [setVotes], which requires it.
     */
    val countedBallots: Map<SeatNo, Int> get() = counted.toMap()

    /** Живые, ещё не проголосовавшие в этом круге. Воздержавшиеся так и останутся здесь. */
    /**
     * Кто ещё не голосовал. В режиме счёта имён нет вовсе, и список пуст — не потому,
     * что все проголосовали, а потому, что счёт про имена ничего не знает. Экран это
     * различает по [byCount], а не по пустоте списка.
     */
    val remainingVoters: List<SeatNo> get() = if (byCount) emptyList() else alive.filterNot { it in cast }

    /** Сколько рук поднято всего — головами, а не весами. Верхняя строка круга. */
    val handsRaised: Int get() = if (byCount) counted.values.sum() else cast.size

    /** Кто голосует за это место — поимённо, по возрастанию, для списка под кандидатом. */
    fun votersFor(candidate: SeatNo): List<SeatNo> =
        cast.filterValues { it == candidate }.keys.sorted()

    /**
     * **Голоса вводятся счётом, а не поимённо.**
     *
     * Способ ввода, а не правило игры: `VoteRound` и без того хранит счёт по кандидатам,
     * а не список поднявших руку, — значит записанная партия от режима не отличается ничем
     * и формат событий не трогается.
     *
     * Ставится он на весь круг и внутри круга не меняется: половина голосов поимённо
     * и половина счётом — это счёт, который никто не сможет проверить.
     */
    var byCount: Boolean = false
        private set

    /**
     * Можно ли считать этот стол головами.
     *
     * **Нельзя там, где голос весит больше одного.** Мэр голосует за двоих, и приложение
     * знает об этом только пока знает, **кто** голосовал: в счёте головы неотличимы,
     * и вес пришлось бы перекладывать на ведущего — то есть возвращать ему ровно ту
     * арифметику, ради которой пульт и заведён.
     *
     * Поэтому режим не прячется, а становится недоступным: спрятанный контрол молчит,
     * а недоступный объясняет причину ([[buttons-and-shapes#A dead button instead of an error]]).
     */
    val countableTable: Boolean get() = alive.none { weightOf(it) > 1 }

    /** Переключить режим ввода. До первого голоса круга — иначе счёт собран двумя способами. */
    fun setByCount(on: Boolean) {
        if (finished || awaitingRaiseAll) return
        check(cast.isEmpty() && counted.isEmpty()) { words.inputLocked }
        check(!on || countableTable) { words.notCountable }
        byCount = on
    }

    /**
     * Итог круга — взвешенный, как его и хранит `VoteRound`. Вес мэра применяется здесь,
     * при подсчёте бюллетеней: без него мэр как роль перестаёт что-либо значить.
     *
     * В режиме счёта весов нет по построению: он и разрешён только там, где все голоса
     * весят по одному ([countableTable]).
     */
    val tally: Map<SeatNo, Int>
        get() = if (byCount) {
            counted.filterValues { it > 0 }
        } else {
            cast.entries
                .groupBy({ it.value }, { weightOf(it.key) })
                .mapValues { (_, weights) -> weights.sum() }
        }

    /** Сколько голосов подано с учётом весов — верхняя строка экрана. */
    val votesCast: Int get() = tally.values.sum()

    /** Голос мэра весит два. Экран показывает это рядом с именем голосующего, а не кандидата. */
    fun weightOf(voter: SeatNo): Int = VoteResolver.weightOf(state, catalog, voter)

    /**
     * Голос одного места за другое.
     *
     * Второй голос от того же места — не предупреждение, а запрет: за столом рука
     * поднимается один раз, и ведущий, промахнувшийся мимо списка, должен узнать
     * об этом сразу, а не увидеть лишнюю единицу в счёте.
     */
    fun castVote(voter: SeatNo, target: SeatNo) {
        if (finished || awaitingRaiseAll) return
        check(voter in alive) { String.format(words.voterNotAlive, voter.value) }
        check(voter !in cast) { String.format(words.voterAlreadyCast, voter.value) }
        // Голос мимо выставленных `VoteResolver.next` молча отбросит: на экране он выглядел
        // бы поданным и пропал бы при подведении круга. Лучше не принять его вовсе.
        check(target in standing) { String.format(words.notStanding, target.value) }
        cast[voter] = target
    }

    /**
     * Сколько рук подняли за [candidate] — ввод счётом.
     *
     * Потолок здесь настоящий и он же единственный: сумма поднятых рук не может превысить
     * число живых. Поимённый ввод держит это по построению — место голосует один раз, —
     * а счёт держать нечем, кроме проверки: ведущий, промахнувшийся по «+», иначе увёл бы
     * со стола не того.
     */
    fun setVotes(candidate: SeatNo, votes: Int) {
        if (finished || awaitingRaiseAll) return
        check(byCount) { words.roundByName }
        check(candidate in standing) { String.format(words.notStanding, candidate.value) }
        require(votes >= 0) { words.negativeHands }

        val others = counted.filterKeys { it != candidate }.values.sum()
        require(others + votes <= alive.size) {
            String.format(words.handsExceedAlive, others + votes, alive.size)
        }
        if (votes == 0) counted.remove(candidate) else counted[candidate] = votes
    }

    /** Снять голос: ведущий ошибся списком, и место возвращается к тем, кто ещё не голосовал. */
    fun retractVote(voter: SeatNo) {
        if (finished || awaitingRaiseAll) return
        cast.remove(voter)
    }

    /**
     * Подводит текущий круг и спрашивает резолвер, что дальше.
     *
     * Проголосовать обязаны не все: воздержавшиеся есть всегда, и непустой
     * `remainingVoters` подведению круга не мешает.
     *
     * A third round never reaches the protocol: `VoteResolver.next` takes one or two
     * rounds and fails on more. The guarantee here is that after the second round the
     * controller moves into either `finished` or `awaitingRaiseAll`, and in both states
     * this call returns the same answer as before, never reaching the resolver.
     *
     * Returns `null` where there was no round at all: the city refused to vote, and there
     * is nothing to finish. The screen does not read the return value — it reads the
     * controller's state — but a caller does need the difference between "here is that
     * same step again" and "there was no step", and it must not be hidden.
     *
     * [forRound] is the round the tap was drawn for, defaulting to whichever round is open
     * now — a caller that is not defending against a double tap can just say "now". A tap
     * naming a round that has since closed is a repeat by construction, whatever it carries
     * for hands: it answers what [closedRounds] already holds for that round and never
     * touches the round actually open, which a bare "were there any votes" check cannot tell
     * apart from a deliberate empty runoff (see the KDoc on [closedRounds]).
     */
    fun finishRound(forRound: Int = round): VoteStep? {
        if (finished || awaitingRaiseAll) return lastStep
        if (forRound != round) return closedRounds[forRound]

        val closingRound = round
        val voteRound = VoteRound(roundCandidates, tally)
        playedRounds += voteRound
        playedBallots += cast.toMap()
        val step = VoteResolver.next(state, playedRounds)

        when (step) {
            is VoteStep.Runoff -> {
                // Кандидаты сужаются до лидеров, а голосуют снова все живые: перестрелка —
                // это новый круг, а не продолжение старого, и руки в нём поднимают заново.
                roundCandidates = step.candidates
                cast.clear()
                counted.clear()
            }
            is VoteStep.RaiseAll -> {
                awaitingRaiseAllCandidates = step.candidates
            }
            is VoteStep.Decided -> {
                outcome = VoteOutcome.Decided(step)
            }
        }
        lastStep = step
        closedRounds[closingRound] = step
        return step
    }

    /**
     * Ответ города на «поднимать всех». `VoteResolver.afterRaiseAll` отдаёт список
     * уходящих, а не шаг — это уже итог, и здесь он оборачивается в `Decided`
     * с той причиной, которую увидит экран: «нет» — это `TIE_UNRESOLVED`, а «да»,
     * упёршееся в защиту адвоката, — это `PROTECTED`. Экрану нельзя показать
     * одно и то же слово в обоих случаях: «город не поднял» и «адвокат прикрыл» —
     * разные события для стола.
     */
    fun answerRaiseAll(raiseAll: Boolean): VoteStep.Decided? {
        // Nothing left to ask: either the city already answered — in which case this returns
        // its own outcome, and a second tap of "yes"/"no" replays nothing, the first answer
        // stays the answer — or the tie never repeated and there was no question at all.
        val candidates = awaitingRaiseAllCandidates ?: return result
        // Причину исхода считает движок, а не экран: пустой список при «да» — это
        // защита адвоката, при «нет» — неразрешённое равенство, и различить их может
        // только тот, кто знает правило. Пока это правило жило здесь, оно жило в модуле,
        // который при переносе на другую платформу будет переписан заново.
        val decided = VoteResolver.afterRaiseAll(state, candidates, raiseAll)
        awaitingRaiseAllCandidates = null
        raiseAllAnswer = raiseAll
        outcome = VoteOutcome.Decided(decided)
        return decided
    }

    /**
     * Стол разрешил городу отказываться от голосования. Экран показывает кнопку только
     * тогда: правила, которого нет за этим столом, ведущий видеть не должен.
     */
    val skipOffered: Boolean get() = state.config.skipVoteOnMajority

    /**
     * Вопрос о пропуске можно задать прямо сейчас. Пока город отвечает на «поднимать
     * всех», нельзя: там уже задан другой вопрос, и два ответа разом стол не даёт.
     */
    val canPutSkipToCity: Boolean get() = skipOffered && !finished && !awaitingRaiseAll

    /**
     * Сколько голов нужно за пропуск — то же «строго больше половины», записанное
     * числом для экрана. Порог остаётся один, в `VoteResolver.skipCarries`; здесь
     * только имя того же порога, и тест держит эти две записи вместе.
     */
    val skipNeeded: Int get() = alive.size / 2 + 1

    /**
     * Город отвечает на вопрос о пропуске. Возвращает `true`, если отказ прошёл.
     *
     * Считаются **головы**: `weightOf` здесь не применяется, и это не забытая строка.
     * Голос мэра весит два, когда город выбирает жертву, — а состоится ли выбор вообще,
     * это вопрос процедуры, и в нём мэр такой же, как все ([[what-computes-what#The town may refuse to vote]]).
     *
     * Не набралось — не меняется ничего: круг стоит там, где стоял, бюллетени целы,
     * и вопрос можно задать снова. Отказ города голосовать — не круг голосования,
     * он не сбрасывает поднятые руки и не сгорает от одной попытки.
     *
     * [ask] is the opening of the ask-skip sheet the call came from — see [SkipAttempt] — and it
     * is carried into [lastSkipAttempt] unchanged, never read here otherwise: whether the skip
     * carries depends only on [voters].
     */
    fun putSkipToTheCity(voters: Set<SeatNo>, ask: Int = 0): Boolean {
        check(skipOffered) { words.skipNotOffered }
        // Nothing left to ask: answer what the first tap answered. `false` here means
        // "the skip did not carry" — and it did not, voting ended some other way.
        if (finished || awaitingRaiseAll) {
            val carried = outcome is VoteOutcome.Skipped
            lastSkipAttempt = SkipAttempt(voters.size, carried, ask)
            return carried
        }
        val strangers = voters - alive.toSet()
        check(strangers.isEmpty()) {
            String.format(words.skipStrangers, strangers.joinToString { it.value.toString() })
        }

        val carried = VoteResolver.skipCarries(state, voters.size)
        if (carried) {
            skipVoters = voters
            outcome = VoteOutcome.Skipped(voters.size)
        }
        lastSkipAttempt = SkipAttempt(voters.size, carried, ask)
        return carried
    }
}
