package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.SeatNo

/**
 * Заявки на ночь, ещё не отправленные движку.
 *
 * Ничего не считается до «Закончить ночь»: `NightDraft` никогда не зовёт `NightResolver`
 * и хранит только выбор ведущего. Поэтому мастер можно листать назад и вперёд свободно —
 * до отправки в движок ничего не произошло, и шаг, на который вернулись, застаёт себя
 * ровно таким, каким его оставили.
 *
 * Ключ заявки зависит от `NightStep.actor`, а не выбирается произвольно:
 * - `Actor.FACTION` — заявку подаёт фракция, а не игрок за столом. Ключ — сам шаг,
 *   без места подающего, поэтому неважно, кто из фракции тапнул: последний тап и есть
 *   единственная заявка. Если бы ключ включал место подающего, каждый тапнувший член
 *   фракции завёл бы свою запись, и `actions()` вернул бы выстрел за каждого из них —
 *   ровно то, что тест «мафия стреляет один раз, а не два» и «коллективный шаг — одна
 *   заявка на фракцию» запрещают.
 * - `Actor.SOLO` — у каждого носителя роли (два доктора) свой вопрос, и ключ включает
 *   его место: иначе второй доктор тихо стёр бы выбор первого.
 */
class NightDraft private constructor(
    val steps: List<NightStep>,
    val index: Int,
    private val choices: Map<ChoiceKey, SeatNo>,
) {

    constructor(steps: List<NightStep>) : this(steps, index = 0, choices = emptyMap())

    // `private constructor` above keeps this type out of NightDraft's public surface:
    // a data class here would have generated a public `copy()` exposing `ChoiceKey`,
    // which is exactly the leak this class exists to prevent.
    private sealed interface ChoiceKey {
        data class Faction(val step: NightStep) : ChoiceKey
        data class Solo(val step: NightStep, val actorSeat: SeatNo) : ChoiceKey
    }

    val current: NightStep?
        get() = steps.getOrNull(index)

    val finished: Boolean
        get() = index >= steps.size

    private fun keyFor(step: NightStep, actorSeat: SeatNo): ChoiceKey =
        if (step.actor == Actor.FACTION) ChoiceKey.Faction(step) else ChoiceKey.Solo(step, actorSeat)

    fun choiceFor(step: NightStep, actorSeat: SeatNo): SeatNo? = choices[keyFor(step, actorSeat)]

    fun choose(step: NightStep, actorSeat: SeatNo, target: SeatNo): NightDraft =
        NightDraft(steps, index, choices + (keyFor(step, actorSeat) to target))

    fun clear(step: NightStep, actorSeat: SeatNo): NightDraft =
        NightDraft(steps, index, choices - keyFor(step, actorSeat))

    fun next(): NightDraft = NightDraft(steps, (index + 1).coerceAtMost(steps.size), choices)

    fun previous(): NightDraft = NightDraft(steps, (index - 1).coerceAtLeast(0), choices)

    /**
     * Заявки, собранные из выбора ведущего. Отказ от хода — не заявка, а её отсутствие:
     * пропущенный шаг просто не вносит ничего.
     */
    fun actions(): List<NightAction> = steps.flatMap { step ->
        when (step.actor) {
            Actor.FACTION -> {
                val target = choices[ChoiceKey.Faction(step)]
                if (target == null) emptyList() else listOf(
                    NightAction(
                        actorSeat = step.actorSeats.first(),
                        roleId = step.roleId,
                        abilityIndex = step.abilityIndex,
                        target = target,
                    )
                )
            }
            Actor.SOLO -> step.actorSeats.mapNotNull { actorSeat ->
                val target = choices[ChoiceKey.Solo(step, actorSeat)] ?: return@mapNotNull null
                NightAction(
                    actorSeat = actorSeat,
                    roleId = step.roleId,
                    abilityIndex = step.abilityIndex,
                    target = target,
                )
            }
        }
    }
}
