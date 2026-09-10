package me.strlnkv.mafia.app.main

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.engine.Phase

/**
 * Где партия стояла — для карточки продолжения на главном экране.
 *
 * Архив называет фазу иначе («на четвёртой ночи»): там фраза стоит в конце предложения
 * про законченную партию, и падеж ей достаётся от предлога. Здесь она **заголовок
 * карточки** и стоит первой, поэтому именительный и с числом цифрой: «Ночь 3» читается
 * за один взгляд, «на третьей ночи» — нет.
 *
 * **Task 19, Stage 3.** [standingPhase] stays a plain function a JVM test can call directly:
 * it names which resource answers a phase, and the number where the phase has one, but does
 * not resolve either to text itself — that needs `stringResource`, which needs a composable
 * scope this function does not have. A test asserts the resource id and the number
 * ([StandingPhase] is a plain data class), not the rendered word — the same "structure, not a
 * value" rule this tree already applies to its other checks.
 */
sealed interface StandingPhase {
    val res: Int

    /** A phase with nothing to fill in — "the table is being seated", say. */
    data class Named(override val res: Int) : StandingPhase

    /** A phase that counts itself — the night or the day's own number. */
    data class Numbered(override val res: Int, val n: Int) : StandingPhase
}

fun standingPhase(phase: Phase): StandingPhase = when (phase) {
    Phase.Setup -> StandingPhase.Named(R.string.main_standing_setup)
    Phase.RoleAssignment -> StandingPhase.Named(R.string.main_standing_role_assignment)
    is Phase.Night -> StandingPhase.Numbered(R.string.main_standing_night, phase.n)
    is Phase.Day -> StandingPhase.Numbered(R.string.main_standing_day, phase.n)
    Phase.Finished -> StandingPhase.Named(R.string.main_standing_finished)
}

/** Resolves [standingPhase] to the word the host actually reads — the one place with `stringResource` in scope. */
@Composable
fun standingPhaseText(phase: Phase): String = when (val standing = standingPhase(phase)) {
    is StandingPhase.Named -> stringResource(standing.res)
    is StandingPhase.Numbered -> stringResource(standing.res, standing.n)
}

/**
 * Сколько человек ещё в игре. **Дробью, а не числом:** «живых 7» не говорит, много это
 * или мало, а «7 из 10» называет заодно и то, сколько партия уже стоила.
 *
 * No branching here, unlike [standingPhase]: every language takes the same two numbers in the
 * same order, so the resource id is the whole decision, and `ResumeCard` resolves it directly —
 * `stringResource(standingAliveRes, alive, total)` — rather than through a wrapper this file
 * would be the only caller of.
 */
val standingAliveRes: Int = R.string.main_standing_alive

/** The static "game in progress" line above the phase — no branching, just a name. */
val cardInProgressRes: Int = R.string.main_card_in_progress

/** "started at %1$s" — the one-argument template for the timestamp under the phase line. */
val cardStartedAtRes: Int = R.string.main_card_started_at
