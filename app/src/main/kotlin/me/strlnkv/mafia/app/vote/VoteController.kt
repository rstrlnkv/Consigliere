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
 */
class VoteController(
    private val state: GameState,
    private val catalog: RoleCatalog,
) {

    /** Круги, уже подведённые резолвером. Второй раунд — последний: третьего протокол не знает. */
    private val playedRounds = mutableListOf<VoteRound>()

    /** Явные кандидаты текущего круга; пусто значит «все живые», как того просит протокол круга 1. */
    private var roundCandidates: List<SeatNo> = emptyList()

    /** Бюллетени текущего круга: голосующий → за кого. Каждый живой попадает сюда не более раза. */
    private val cast = linkedMapOf<SeatNo, SeatNo>()

    private var awaitingRaiseAllCandidates: List<SeatNo>? = null

    var result: VoteStep.Decided? = null
        private set

    /** Ответ города на «поднимать всех», если его вообще спрашивали, — для `commitVote`. */
    var raiseAllAnswer: Boolean? = null
        private set

    /** Голосование окончено: экран показывает исход, а не собирает круг. */
    val finished: Boolean get() = result != null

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

    /** Кто за кого проголосовал в этом круге, только на чтение. */
    val ballots: Map<SeatNo, SeatNo> get() = cast.toMap()

    /** Живые, ещё не проголосовавшие в этом круге. Воздержавшиеся так и останутся здесь. */
    val remainingVoters: List<SeatNo> get() = alive.filterNot { it in cast }

    /** Кто голосует за это место — поимённо, по возрастанию, для списка под кандидатом. */
    fun votersFor(candidate: SeatNo): List<SeatNo> =
        cast.filterValues { it == candidate }.keys.sorted()

    /**
     * Итог круга — взвешенный, как его и хранит `VoteRound`. Вес мэра применяется здесь,
     * при подсчёте бюллетеней: без него мэр как роль перестаёт что-либо значить.
     */
    val tally: Map<SeatNo, Int>
        get() = cast.entries
            .groupBy({ it.value }, { weightOf(it.key) })
            .mapValues { (_, weights) -> weights.sum() }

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
        check(!finished && !awaitingRaiseAll) { "голосование уже закрыто" }
        check(voter in alive) { "место ${voter.value} не голосует: его нет среди живых" }
        check(voter !in cast) { "место ${voter.value} уже голосовало в этом круге" }
        // Голос мимо выставленных `VoteResolver.next` молча отбросит: на экране он выглядел
        // бы поданным и пропал бы при подведении круга. Лучше не принять его вовсе.
        check(target in standing) { "место ${target.value} не выставлено в этом круге" }
        cast[voter] = target
    }

    /** Снять голос: ведущий ошибся списком, и место возвращается к тем, кто ещё не голосовал. */
    fun retractVote(voter: SeatNo) {
        check(!finished && !awaitingRaiseAll) { "голосование уже закрыто" }
        cast.remove(voter)
    }

    /** Предупреждения о текущем, ещё не подведённом круге — не блокируют подведение. */
    fun warnings(): List<VoteWarning> =
        VoteResolver.warnings(state, catalog, VoteRound(roundCandidates, tally))

    /**
     * Подводит текущий круг и спрашивает резолвер, что дальше.
     *
     * Проголосовать обязаны не все: воздержавшиеся есть всегда, и непустой
     * `remainingVoters` подведению круга не мешает.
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

        val round = VoteRound(roundCandidates, tally)
        playedRounds += round
        val step = VoteResolver.next(state, playedRounds)

        when (step) {
            is VoteStep.Runoff -> {
                // Кандидаты сужаются до лидеров, а голосуют снова все живые: перестрелка —
                // это новый круг, а не продолжение старого, и руки в нём поднимают заново.
                roundCandidates = step.candidates
                cast.clear()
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
        raiseAllAnswer = raiseAll
        result = decided
        return decided
    }
}
