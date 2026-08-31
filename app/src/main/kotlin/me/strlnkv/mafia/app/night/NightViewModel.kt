package me.strlnkv.mafia.app.night

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.NightResolver
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.SeatNo

/**
 * Что показывать на текущем шаге мастера. Две ветки, а не одна с полем «роль или фракция» —
 * структура сама запрещает то, что запрещает спека §8а: у `Collective` нет поля `roleId`
 * или имени роли вовсе, экрану неоткуда напечатать «Дон просыпается», даже по ошибке.
 * Роль-представитель шага (`NightStep.roleId`) в `Collective` не читается никогда.
 */
sealed interface NightPrompt {

    /**
     * Спрашивать некого: ночь знакомства либо стол, где не просыпается никто. Это
     * **не** то же, что пройденный мастер, хотя шага нет ни там, ни там: здесь ночь
     * и правда пуста, а там она полна заявок, которые ведущий только что ввёл (§8а).
     */
    data object Empty : NightPrompt

    /** Мастер пройден до конца: заявки собраны и ждут доски. */
    data object Done : NightPrompt

    /** «Мафия стреляет»: подписано фракцией и действием, ниже — кто встаёт (`wakingSeats`). */
    data class Collective(
        val step: NightStep,
        val faction: Faction,
        val action: ActionKind,
        val wakingSeats: List<SeatNo>,
        val allowedTargets: List<SeatNo>,
        val chosen: SeatNo?,
    ) : NightPrompt

    /**
     * Шаг `SOLO`. `position`/`total` — 1-based место текущего носителя среди `step.actorSeats»:
     * у двух докторов это «1 из 2» и «2 из 2», два разных вопроса, не один.
     * `checkResult` — только для действия `CHECK`, и только после того как цель выбрана.
     */
    data class Individual(
        val step: NightStep,
        val roleName: String,
        val actorSeat: SeatNo,
        val position: Int,
        val total: Int,
        val allowedTargets: List<SeatNo>,
        val chosen: SeatNo?,
        val checkResult: RevealedInfo?,
    ) : NightPrompt
}

/**
 * Что стало со строкой ленты фаз. `SPENT` — не разновидность `PAST`: пройденный шаг вернётся
 * следующей ночью, а потраченный `ONCE_PER_GAME` не вернётся уже никогда, и ведущему это
 * надо видеть до конца партии, а не гадать, почему роль перестала просыпаться.
 */
enum class WakeStatus { PAST, CURRENT, FUTURE, SPENT }

/**
 * Одна строка ленты фаз — порядок пробуждения этой ночи. Как и `NightPrompt`,
 * `faction`/`roleName` взаимоисключающи по той же причине: коллективный шаг не хранит
 * роль-представителя, экрану неоткуда её напечатать.
 *
 * `wakeOrder` едет сюда, потому что колонку ленты задаёт он и только он: десятки — фаза,
 * единицы — порядок внутри неё. Экран не пересчитывает это правило и не знает второго.
 */
data class WakeItem(
    val faction: Faction?,
    val roleName: String?,
    val wakeOrder: Int,
    val status: WakeStatus,
)

/**
 * Мастер ночи: ведёт `NightDraft` по шагам `NightPlanner`, шаг за шагом, носитель за
 * носителем внутри шага `SOLO`.
 *
 * Держит `NightDraft` как чистые данные — сама модель не знает про Compose-навигацию
 * экрана, только про то, где в плане ночи сейчас стоит ведущий. Пары (индекс шага,
 * индекс носителя внутри шага) достаточно, чтобы всегда иметь верный `actorSeat`
 * для `GameSession.allowedTargets` — он берётся из `step.actorSeats[actorIndex]`,
 * то есть по построению состоит в шаге, и `require` движка никогда не сработает
 * из-за этого экрана.
 *
 * Модель живёт в `remember` на уровне `MafiaApp`, и всё, что рисуется поверх экрана,
 * ничего не размонтирует, — поэтому черновик шага переживает любой такой слой сам по себе,
 * без специального кода здесь. (Прежде эту роль исполняла ширма; её вырезали, а свойство
 * осталось и держит теперь открытую доску.)
 */
class NightViewModel(private val session: GameSession) {

    private val catalog = session.catalog

    /** Снимок плана на момент открытия мастера — тот самый, что отдаёт движок, не свой. */
    val steps: List<NightStep> = session.nightPlan()

    val night: Int = requireNotNull((session.state.value.phase as? Phase.Night)?.n) {
        "Мастер ночи открывают только ночью, сейчас ${session.state.value.phase}"
    }

    var draft: NightDraft by mutableStateOf(NightDraft(steps))
        private set

    /** Индекс носителя внутри текущего шага `SOLO`. У `FACTION` всегда 0 и не используется. */
    var actorIndex: Int by mutableStateOf(0)
        private set

    /** Ночь уже была сведена в этом же посещении мастера — `cancel()` знает, что откатывать. */
    private var committed = false

    val finished: Boolean get() = draft.finished

    /**
     * Чего ждёт «Закончить ночь», пока она недоступна, — или `null`, когда ждать нечего.
     *
     * Условие само по себе верное: непройденный шаг значит, что роль не будили, и это
     * решение ведущего, а не мелочь. Но серая кнопка без слов — тупик за живым столом,
     * поэтому причина называет **что именно** осталось, а не «пройдите мастер».
     *
     * Коллективный шаг называется фракцией, а не ролью-представителем, — по той же
     * причине, что и в `wakeStack` и в самом `NightPrompt`: «Дон просыпается» на общем
     * выстреле было бы враньём. Слово берётся из `NightText`, а не пишется заново.
     */
    val waitingFor: String?
        get() {
            if (finished) return null
            val names = steps.drop(draft.index).map { step ->
                val role = catalog.role(step.roleId)
                if (step.actor == Actor.FACTION) factionActorNoun(role.faction) else role.name
            }
            return "остались шаги: " + names.joinToString(", ")
        }

    /**
     * Бывают ли этой ночью шаги проверки. Раскладка обязана знать это **до** того, как шаг
     * проверки придёт: слот ответа занимает 96 dp, и решать по текущему шагу значило бы
     * перестраивать шапку посреди ночи, то есть двигать сетку (спека §7а).
     */
    val hasCheckStep: Boolean
        get() = steps.any { step ->
            catalog.role(step.roleId).abilities[step.abilityIndex].action == ActionKind.CHECK
        }

    /** Можно ли шагнуть назад — со самого первого носителя самого первого шага некуда. */
    val canGoBack: Boolean get() = draft.index > 0 || actorIndex > 0

    /**
     * Лента фаз — форма всей ночи, а не только то, что осталось (спека §7).
     *
     * План движка отвечает на «кого ещё будить», и этого мало. `NightPlanner` **молча убирает
     * исчерпанный `ONCE_PER_GAME` из плана** — ясновидящий, посмотревший свою одну проверку,
     * просто перестаёт существовать для мастера. Лента обязана помнить его до конца партии
     * зачёркнутым: исчезнувшая строка заставляет ведущего гадать, не потерял ли он шаг.
     *
     * Поэтому строк две породы: шаги плана и потраченные роли, которых в плане уже нет.
     * Правило «потрачено» не переписывается здесь — оно читается из состояния партии
     * (`usedAbilities` плюс `Cadence.ONCE_PER_GAME`), тем же условием, каким его читает
     * сам планировщик.
     */
    val wakeStack: List<WakeItem>
        get() {
            val planned = steps.mapIndexed { i, step ->
                val role = catalog.role(step.roleId)
                val status = when {
                    i < draft.index -> WakeStatus.PAST
                    i == draft.index -> WakeStatus.CURRENT
                    else -> WakeStatus.FUTURE
                }
                if (step.actor == Actor.FACTION) {
                    WakeItem(role.faction, roleName = null, wakeOrder = role.wakeOrder, status = status)
                } else {
                    WakeItem(faction = null, roleName = role.name, wakeOrder = role.wakeOrder, status = status)
                }
            }

            val stillWaking = steps.map { it.roleId }.toSet()
            val spent = session.state.value.players
                .filter { it.alive && it.roleId != null }
                .map { catalog.role(it.roleId!!) to it.usedAbilities }
                .filter { (role, used) ->
                    role.id !in stillWaking && role.abilities.withIndex().any { (i, ability) ->
                        ability.cadence == Cadence.ONCE_PER_GAME && i in used
                    }
                }
                .map { (role, _) -> role }
                .distinctBy { it.id }
                .map {
                    WakeItem(faction = null, roleName = it.name, wakeOrder = it.wakeOrder, status = WakeStatus.SPENT)
                }

            return planned + spent
        }

    private val currentStep: NightStep? get() = draft.current

    /** Место, которое сейчас спрашивают. Для `FACTION` — любой участник, ответ от этого не зависит. */
    private val currentActorSeat: SeatNo?
        get() = currentStep?.let { step ->
            if (step.actor == Actor.FACTION) step.actorSeats.first() else step.actorSeats[actorIndex]
        }

    /**
     * Спрашивать некого — но по двум разным причинам, и экран обязан сказать про них разное.
     * Пуст **план**, а не черновик: ночь знакомства и стол без единой ночной роли шагов
     * не имели вовсе, а мастер, дошедший до конца, оставил после себя заявки.
     */
    private fun noStep(): NightPrompt =
        if (steps.isEmpty()) NightPrompt.Empty else NightPrompt.Done

    val prompt: NightPrompt
        get() {
            val step = currentStep ?: return noStep()
            val actorSeat = currentActorSeat ?: return noStep()
            val allowed = session.allowedTargets(step, actorSeat)
            val chosen = draft.choiceFor(step, actorSeat)

            return if (step.actor == Actor.FACTION) {
                val role = catalog.role(step.roleId)
                NightPrompt.Collective(
                    step = step,
                    faction = role.faction,
                    action = role.abilities[step.abilityIndex].action,
                    wakingSeats = step.actorSeats,
                    allowedTargets = allowed,
                    chosen = chosen,
                )
            } else {
                val role = catalog.role(step.roleId)
                val ability = role.abilities[step.abilityIndex]
                val checkResult = if (ability.action == ActionKind.CHECK && chosen != null) {
                    // Не пересчитывать правило показа самим экраном — оно уже посчитано
                    // `NightResolver`. Заявки черновика собраны за все шаги, но резолвер
                    // не зависит от порядка ввода (см. его собственный KDoc), поэтому
                    // предварительный подсчёт здесь безопасен и не дублирует ни одно правило.
                    NightResolver.resolve(session.state.value, catalog, draft.actions())
                        .checks
                        .firstOrNull { it.checkerSeat == actorSeat && it.target == chosen }
                        ?.revealed
                } else {
                    null
                }
                NightPrompt.Individual(
                    step = step,
                    roleName = role.name,
                    actorSeat = actorSeat,
                    position = actorIndex + 1,
                    total = step.actorSeats.size,
                    allowedTargets = allowed,
                    chosen = chosen,
                    checkResult = checkResult,
                )
            }
        }

    fun choose(target: SeatNo) {
        val step = currentStep ?: return
        val actorSeat = currentActorSeat ?: return
        val allowed = session.allowedTargets(step, actorSeat)
        require(target in allowed) { "Место ${target.value} недопустимо на этом шаге" }
        draft = draft.choose(step, actorSeat, target)
    }

    fun clear() {
        val step = currentStep ?: return
        val actorSeat = currentActorSeat ?: return
        draft = draft.clear(step, actorSeat)
    }

    /** Дальше: следующий носитель внутри шага `SOLO`, иначе следующий шаг плана. */
    fun next() {
        val step = currentStep
        if (step != null && step.actor == Actor.SOLO && actorIndex < step.actorSeats.lastIndex) {
            actorIndex += 1
        } else {
            draft = draft.next()
            actorIndex = 0
        }
    }

    /** Назад: предыдущий носитель, а с первого носителя — на последнего носителя шага раньше. */
    fun previous() {
        if (actorIndex > 0) {
            actorIndex -= 1
            return
        }
        if (draft.index == 0) return
        draft = draft.previous()
        val landedOn = draft.current
        actorIndex = if (landedOn != null && landedOn.actor == Actor.SOLO) landedOn.actorSeats.lastIndex else 0
    }

    /** Свести ночь. Живёт на доске, не в шагах мастера (спека §6, момент 3) — экран это решает, не модель. */
    suspend fun commit(): NightOutcome {
        val outcome = session.commitNight(draft.actions())
        committed = true
        return outcome
    }

    /**
     * Отменить: если ночь уже была сведена этим посещением мастера — откатить и партию
     * (`GameSession.undo`), а не только черновик. Черновик в любом случае возвращается
     * к чистому состоянию на первом шаге — «отмена» всегда означает «начать эту ночь заново».
     */
    suspend fun cancel() {
        if (committed) {
            session.undo()
            committed = false
        }
        draft = NightDraft(steps)
        actorIndex = 0
    }
}
