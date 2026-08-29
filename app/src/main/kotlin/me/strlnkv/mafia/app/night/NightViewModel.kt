package me.strlnkv.mafia.app.night

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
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

    /** Ночь знакомства без шагов или мастер, дошедший до конца, — доске решать, что дальше. */
    data object None : NightPrompt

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

enum class WakeStatus { PAST, CURRENT, FUTURE }

/**
 * Одна строка «стопки реплик» (спека §1, «подпись проекта») — порядок пробуждения
 * этой ночи. Как и `NightPrompt`, `faction`/`roleName` взаимоисключающи по той же причине:
 * коллективный шаг не хранит роль-представителя, экрану неоткуда её напечатать.
 *
 * Упрощение против полной спеки: строка существует, только пока способность не потрачена
 * навсегда — `NightPlanner` сам убирает исчерпанный `ONCE_PER_GAME` из плана, и стопка
 * здесь следует за планом, а не хранит полную историю ролей партии, чтобы показать их
 * зачёркнутыми и после исчерпания. Отмечено как хвост работы, не как забытое требование.
 */
data class WakeItem(
    val step: NightStep,
    val faction: Faction?,
    val roleName: String?,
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
 * Ширма не пересобирает это дерево — `NightViewModel` живёт в `remember` на уровне
 * `MafiaApp`, ширма рисуется поверх, ничего не размонтируя, — поэтому черновик
 * переживает поднятие и опускание ширмы сам по себе, без специального кода здесь.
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

    /** Можно ли шагнуть назад — со самого первого носителя самого первого шага некуда. */
    val canGoBack: Boolean get() = draft.index > 0 || actorIndex > 0

    /** «Стопка реплик» — порядок пробуждения этой ночи, левый жёлоб экрана (спека §1, §3). */
    val wakeStack: List<WakeItem>
        get() = steps.mapIndexed { i, step ->
            val role = catalog.role(step.roleId)
            val status = when {
                i < draft.index -> WakeStatus.PAST
                i == draft.index -> WakeStatus.CURRENT
                else -> WakeStatus.FUTURE
            }
            if (step.actor == Actor.FACTION) {
                WakeItem(step, faction = role.faction, roleName = null, status = status)
            } else {
                WakeItem(step, faction = null, roleName = role.name, status = status)
            }
        }

    private val currentStep: NightStep? get() = draft.current

    /** Место, которое сейчас спрашивают. Для `FACTION` — любой участник, ответ от этого не зависит. */
    private val currentActorSeat: SeatNo?
        get() = currentStep?.let { step ->
            if (step.actor == Actor.FACTION) step.actorSeats.first() else step.actorSeats[actorIndex]
        }

    val prompt: NightPrompt
        get() {
            val step = currentStep ?: return NightPrompt.None
            val actorSeat = currentActorSeat ?: return NightPrompt.None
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
