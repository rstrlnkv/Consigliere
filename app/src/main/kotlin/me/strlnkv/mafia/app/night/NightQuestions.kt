package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.RoleId

/**
 * Night's phrase banks.
 *
 * **The line is two parts, and the parts live by different rules.** "The doctor wakes up" is a
 * signal: eyes open on it, and it must never be wrong, so it never changes. The second row is
 * what the host says while the player sits up and looks for it — and that is where there is
 * room to play.
 *
 * Over one evening the host walks through about twenty night steps, and one role wakes four
 * times. An app that hands out "Who are you checking?" every night makes the host play
 * **against** the screen rather than by it.
 *
 * Each bank's zeroth phrase is the plain question: the first night gets it, while the table is
 * still learning who is who and playing with words would be too soon.
 *
 * The banks themselves live in [NightWords.questionBanks] (Task 19, Stage 3) — the Russian
 * column below is unchanged character for character; the English column is a free translation,
 * not literal, since Stage 4 reshapes these prompts' gender agreement, not this commit.
 *
 * Analysis — [[2026-08-31-phrasebook]]; the rule — [[how-the-words-are-chosen#The wake signal is fixed and the question varies]].
 */

/**
 * The phrase length floor: the question slot, 20 sp at 312 dp wide, holds 27 characters in a row.
 *
 * A longer phrase is not forbidden, but wraps to a second row and **costs the grid 26 dp of
 * height for the whole night**: the slot is measured by the night's longest phrase, exactly as
 * the cue's slot is ([[the-game-screens-on-any-phone#A pinned slot reserves the most it will ever show]]).
 */
const val NIGHT_QUESTION_LIMIT = 27

/**
 * The night step's question.
 *
 * **The first night gets the bank's zeroth phrase** — the plain question. From the second night
 * on, a choice from the bank, seeded by the game, the night, the role and the holder's position.
 *
 * **The randomness is seeded, not drawn from the air**, and this is not pedantry: a night can be
 * replayed. "Undo the resolution" rolls it back whole and redraws the step — an unseeded random
 * would swap the text, and the host would see not a rollback but a glitch. The same seed means a
 * different game gives a different phrase on the same night, and two holders of one role on one
 * night get different phrases too: position feeds the seed.
 *
 * A role with no bank (and the host's own custom roles) answers with the plain question by
 * action kind — the same one that stood here before the banks existed.
 *
 * @param yesterday this role's phrase last night; excluded from the choice. With an eight-phrase
 *   bank and a four-night game a repeat is impossible anyway — the rule only bites from the
 *   fifth night on.
 */
fun nightQuestion(
    role: RoleId,
    action: ActionKind,
    night: Int,
    gameId: String,
    seat: Int,
    words: NightWords,
    yesterday: String? = null,
): String {
    val bank = words.questionBanks[role] ?: return questionFor(action, words)
    if (night <= 1) return bank.first()

    val choices = bank.filter { it != yesterday }.ifEmpty { bank }
    val seed = listOf(gameId, night.toString(), role.value, seat.toString()).joinToString("|")
    return choices[Math.floorMod(seed.hashCode(), choices.size)]
}
