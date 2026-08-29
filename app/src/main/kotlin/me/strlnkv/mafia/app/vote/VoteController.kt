package me.strlnkv.mafia.app.vote

import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.VoteEnd
import me.strlnkv.mafia.engine.VoteResolver
import me.strlnkv.mafia.engine.VoteRound
import me.strlnkv.mafia.engine.VoteStep
import me.strlnkv.mafia.engine.VoteWarning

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
 * `GameState` берётся один раз, при создании, и держится неизменным на всё голосование:
 * вес голоса каждого места вычисляется от него в момент ввода. Если игрок выбывает
 * между кругами одного и того же голосования — редкий, но не исключённый случай, —
 * контроллер этого не заметит: у него нет способа увидеть более свежее состояние,
 * и это осознанный выбор, а не недосмотр. Голосование целиком читает игру такой,
 * какой она была в начале дня, — ровно так же, как сам `VoteResolver.next` принимает
 * один и тот же `state` на каждый круг, а не пересчитывает его между ними.
 */
class VoteController(
    private val state: GameState,
    private val catalog: RoleCatalog,
) {

    /** Круги, уже подведённые резолвером. Второй раунд — последний: третьего протокол не знает. */
    private val playedRounds = mutableListOf<VoteRound>()

    /** Явные кандидаты текущего круга; пусто значит «все живые», как того просит протокол круга 1. */
    private var roundCandidates: List<SeatNo> = emptyList()

    private var votes: MutableMap<SeatNo, Int> = mutableMapOf()

    private var awaitingRaiseAllCandidates: List<SeatNo>? = null

    var result: VoteStep.Decided? = null
        private set

    /** Голосование окончено: экран показывает исход, а не собирает круг. */
    val finished: Boolean get() = result != null

    /** Город спрошен «поднимать всех» и ждёт ответа да/нет. */
    val awaitingRaiseAll: Boolean get() = awaitingRaiseAllCandidates != null

    /** Кто стоит в текущем круге: все живые в первом, только лидеры в перестрелке. */
    val standing: List<SeatNo>
        get() = roundCandidates.ifEmpty { state.alivePlayers.map { it.seat }.sorted() }

    /** Уже введённые в этом круге голоса — взвешенные, как их и хранит `VoteRound`. */
    val tally: Map<SeatNo, Int> get() = votes.toMap()

    /**
     * Голос одного места за другое. Вес применяется здесь же, при вводе — мэр
     * голосует за двоих, и `VoteRound` хранит уже взвешенные итоги, а не бюллетени.
     * Без этого применения мэр как роль перестаёт что-либо значить.
     */
    fun castVote(voter: SeatNo, target: SeatNo) {
        check(!finished && !awaitingRaiseAll) { "голосование уже закрыто" }
        val weight = VoteResolver.weightOf(state, catalog, voter)
        votes[target] = (votes[target] ?: 0) + weight
    }

    /** Предупреждения о текущем, ещё не подведённом круге — не блокируют подведение. */
    fun warnings(): List<VoteWarning> =
        VoteResolver.warnings(state, catalog, VoteRound(roundCandidates, votes.toMap()))

    /**
     * Подводит текущий круг и спрашивает резолвер, что дальше.
     *
     * Третий круг в протокол не входит: `VoteResolver.next` требует один или два круга
     * и падает на большем числе. Гарантия здесь в том, что после второго круга контроллер
     * переходит либо в `finished`, либо в `awaitingRaiseAll` — оба состояния запрещают
     * `finishRound`, и вызвать резолвер в третий раз попросту неоткуда: экран в эти
     * состояния уже не предложит кнопку «подвести круг», а если всё же попробует —
     * получит `IllegalStateException` раньше, чем дойдёт до `VoteResolver.next`.
     */
    fun finishRound(): VoteStep {
        check(!finished) { "голосование уже завершено" }
        check(!awaitingRaiseAll) { "город ещё не ответил на «поднимать всех»" }

        val round = VoteRound(roundCandidates, votes.toMap())
        playedRounds += round
        val step = VoteResolver.next(state, playedRounds)

        when (step) {
            is VoteStep.Runoff -> {
                roundCandidates = step.candidates
                votes = mutableMapOf()
            }
            is VoteStep.RaiseAll -> {
                awaitingRaiseAllCandidates = step.candidates
            }
            is VoteStep.Decided -> {
                result = step
            }
        }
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
    fun answerRaiseAll(raiseAll: Boolean): VoteStep.Decided {
        val candidates = checkNotNull(awaitingRaiseAllCandidates) {
            "город не спрашивают, если равенство не повторилось"
        }
        val eliminated = VoteResolver.afterRaiseAll(state, candidates, raiseAll)
        val reason = when {
            eliminated.isNotEmpty() -> VoteEnd.ELIMINATED
            raiseAll -> VoteEnd.PROTECTED
            else -> VoteEnd.TIE_UNRESOLVED
        }
        val decided = VoteStep.Decided(eliminated, reason)
        awaitingRaiseAllCandidates = null
        result = decided
        return decided
    }
}
