package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.app.common.FactionWords
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.factionActorNoun
import me.strlnkv.mafia.app.common.factionVerdict
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

/**
 * Night's own captions in one place — the board, the master and the breakdown all read from
 * here, so that "Mafia shoots" on the step and "Mafia shoots at Lena" on the board never drift
 * apart as two independently written strings.
 *
 * Every word below comes from [NightWords] (Task 19, Stage 3): these are plain functions with
 * no `Context` of their own, so a caller resolves the words once and passes them down.
 */

/**
 * Does the faction word agree with a singular verb. Public because the master's line is split
 * across two rows ([[the-game-screens-on-any-phone#The night's line is laid out as it is spoken]]): the wake verb stands apart from the group's own name, and agreeing them
 * inside one function is no longer possible.
 */
fun factionActorIsSingular(faction: Faction): Boolean = when (faction) {
    Faction.BLACK -> true
    Faction.RED, Faction.NEUTRAL -> false
}

/**
 * The line's top row — spoken first. Quieter and smaller than the group's name below it: the
 * host looks up mid-phrase and must catch the name, not this word ([[the-game-screens-on-any-phone#The night's line is laid out as it is spoken]]).
 */
fun wakeVerb(singular: Boolean, words: NightWords): String =
    if (singular) words.wakeVerbSingular else words.wakeVerbPlural

/**
 * The action label under the line: "Shoots", "Treats". Capitalised and with no target — the
 * target is asked a row below, not by this label.
 */
fun actionLabel(action: ActionKind, singular: Boolean, words: NightWords): String {
    val verb = if (singular) actionVerbSingular(action, words) else actionVerbPlural(action, words)
    return verb.replaceFirstChar { it.uppercase() }
}

/** The same line with a target — the collective claim row on the board. */
fun factionClaim(
    faction: Faction,
    action: ActionKind,
    target: SeatNo,
    names: SeatNames,
    words: NightWords,
    factionWords: FactionWords,
): String = factionClaim(faction, listOf(action), target, names, words, factionWords)

/** The same row, when one claim carries several consequences (see [actionPhraseWithTargetSingular]). */
fun factionClaim(
    faction: Faction,
    actions: List<ActionKind>,
    target: SeatNo,
    names: SeatNames,
    words: NightWords,
    factionWords: FactionWords,
): String {
    val phrase = if (factionActorIsSingular(faction)) {
        actionPhraseWithTargetSingular(actions, target, names, words)
    } else {
        actionPhraseWithTargetPlural(actions, target, names, words)
    }
    return words.claimFactionTemplate.format(factionActorNoun(faction, factionWords), phrase)
}

/** The host's own question on the step — singular, addressed to the one holding the role. */
fun questionFor(action: ActionKind, words: NightWords): String = when (action) {
    ActionKind.ATTACK -> words.questionAttack
    ActionKind.CHECK -> words.questionCheck
    ActionKind.BLOCK -> words.questionBlock
    ActionKind.PROTECT_NIGHT -> words.questionProtectNight
    ActionKind.PROTECT_VOTE -> words.questionProtectVote
}

/** The collective step's own line — plural, faction plus action. */
fun actionVerbPlural(action: ActionKind, words: NightWords): String = when (action) {
    ActionKind.ATTACK -> words.verbPluralAttack
    ActionKind.CHECK -> words.verbPluralCheck
    ActionKind.BLOCK -> words.verbPluralBlock
    ActionKind.PROTECT_NIGHT -> words.verbPluralProtectNight
    ActionKind.PROTECT_VOTE -> words.verbPluralProtectVote
}

/** The same, singular — for a faction named by a singular word. */
fun actionVerbSingular(action: ActionKind, words: NightWords): String = when (action) {
    ActionKind.ATTACK -> words.verbSingularAttack
    ActionKind.CHECK -> words.verbSingularCheck
    ActionKind.BLOCK -> words.verbSingularBlock
    ActionKind.PROTECT_NIGHT -> words.verbSingularProtectNight
    ActionKind.PROTECT_VOTE -> words.verbSingularProtectVote
}

/**
 * The board's claim row, plural — a collective step with a target.
 *
 * The target is named, not numbered, and the number stands only where a name does not ([[how-the-words-are-chosen#A name stands where a seat number would]]).
 * Russian's target sits in the accusative, since four of five verbs govern it.
 *
 * The fifth, `BLOCK`, is the one whose verb had to change: "goes to seat 3" with a name becomes
 * Russian's dative, and a player has no third form of a name to draw on the spot. The claim
 * says "blocks" instead — the very word the role library uses for this ability.
 *
 * The step's own line and the host's own question stay with "goes": spoken aloud at the table,
 * where "the courtesan goes" is simply the role's name and carries no target at all, no case is
 * needed. What differs here is not two words for one thing, but a conversation with a player
 * against a record for the host.
 */
fun actionPhraseWithTargetPlural(action: ActionKind, target: SeatNo, names: SeatNames, words: NightWords): String =
    actionPhraseWithTargetPlural(listOf(action), target, names, words)

/** The same, singular — a `SOLO` step with a target. */
fun actionPhraseWithTargetSingular(action: ActionKind, target: SeatNo, names: SeatNames, words: NightWords): String =
    actionPhraseWithTargetSingular(listOf(action), target, names, words)

/**
 * **One claim, several consequences — one line:** "blocks and protects Bob".
 *
 * This is how the beauty moves: she points at one player, and whoever is chosen that night
 * neither uses their own ability nor can be killed. Two lines on the same seat would read as
 * two coinciding moves, and there was only one.
 *
 * The name stands once and serves every verb at once — their case is shared, the accusative.
 * The verb with a preposition ("shoots at") goes last: the name must stand right after it, or
 * the line collects as "shoots at and checks Bob". The order of the verbs in the line says
 * nothing about the order the stages resolve in — the engine knows that, not this phrase.
 */
fun actionPhraseWithTargetSingular(actions: List<ActionKind>, target: SeatNo, names: SeatNames, words: NightWords): String =
    phrase(actions, target, names, plural = false, words = words)

/** The same for the plural — a collective claim with several consequences. */
fun actionPhraseWithTargetPlural(actions: List<ActionKind>, target: SeatNo, names: SeatNames, words: NightWords): String =
    phrase(actions, target, names, plural = true, words = words)

/**
 * **A seat named by a nickname turns the line nominal:** "Mafia shoots, target: Noise".
 *
 * A nickname has no second form (`SeatNames.accusative` returns `null`), and inventing one here
 * would mean inventing it everywhere. The trick is the same one the breakdown uses to sidestep
 * an unknown gender (`NightBreakdown.deed`): the cased construction gives way to a nominal one,
 * and the target stands in the nominative.
 *
 * The word "target" is named, not implied by a mark: "Mafia shoots — Noise" on a board read one
 * line at a time and fast would read as "Noise shoots". The verbs stay the same, and the
 * dictionary of the line is one.
 */
private fun phrase(
    actions: List<ActionKind>,
    target: SeatNo,
    names: SeatNames,
    plural: Boolean,
    words: NightWords,
): String {
    val ordered = actions.sortedBy { needsPreposition(it) }
    val whom = names.accusative(target)
        ?: return words.claimNoCaseTemplate.format(
            ordered.joinToString(words.andConjunction) { nominalVerb(it, plural, words) },
            names.nominative(target),
        )
    val verbs = ordered.joinToString(words.andConjunction) {
        if (plural) claimVerbPlural(it, words) else claimVerbSingular(it, words)
    }
    // Both forms travel to the template, in the same order, always: English's own copy reads the
    // nominative (%2$s), Russian's the accusative (%3$s) — the same rule as deed()'s cased branch
    // in NightBreakdown.kt.
    return words.claimCasedTemplate.format(verbs, names.nominative(target), whom)
}

/**
 * The same verb with no preposition. A preposition governs a case, and a nominal construction
 * has no case at all: "shoots at, target: Noise" collects into nothing. The dictionary stays
 * one — for the one verb that carries a preposition, the nominal form is exactly the step's own
 * case-free verb ([actionVerbSingular]/[actionVerbPlural]); for the rest, the claim verb was
 * already case-free.
 */
private fun nominalVerb(action: ActionKind, plural: Boolean, words: NightWords): String =
    if (needsPreposition(action)) {
        if (plural) actionVerbPlural(action, words) else actionVerbSingular(action, words)
    } else {
        if (plural) claimVerbPlural(action, words) else claimVerbSingular(action, words)
    }

/** The one claim verb that needs more than the accusative: "shoots **at** Bob". */
private fun needsPreposition(action: ActionKind): Boolean = action == ActionKind.ATTACK

private fun claimVerbSingular(action: ActionKind, words: NightWords): String = when (action) {
    ActionKind.ATTACK -> words.claimVerbSingularAttack
    ActionKind.CHECK -> words.claimVerbSingularCheck
    ActionKind.BLOCK -> words.claimVerbSingularBlock
    ActionKind.PROTECT_NIGHT -> words.claimVerbSingularProtectNight
    ActionKind.PROTECT_VOTE -> words.claimVerbSingularProtectVote
}

private fun claimVerbPlural(action: ActionKind, words: NightWords): String = when (action) {
    ActionKind.ATTACK -> words.claimVerbPluralAttack
    ActionKind.CHECK -> words.claimVerbPluralCheck
    ActionKind.BLOCK -> words.claimVerbPluralBlock
    ActionKind.PROTECT_NIGHT -> words.claimVerbPluralProtectNight
    ActionKind.PROTECT_VOTE -> words.claimVerbPluralProtectVote
}

/**
 * **How a player's faction is named — one dictionary for the whole app.** What the sheriff or
 * the don sees on a check step is exactly what stands in the night's breakdown and the game
 * card.
 *
 * The dictionary answers **with a verdict, not a colour** ([[how-the-words-are-chosen#One fact has one name, and a verdict is not a colour]]): "Mafia", "No mafia", "Neutral".
 *
 * `checkVerdict` reaches [factionVerdict] (`common/FactionText.kt`) through [factionWords]
 * (Task 19, Stage 3): that vocabulary is shared by archive, roles and night, and lives in
 * `common` for the same reason every one of them borrows it back rather than declaring
 * its own copy.
 *
 * An exact-role check does not land here: `RevealedInfo.OfRole` names the role by its own name
 * and never touches colour — there is nothing to translate there.
 */
fun checkVerdict(revealed: RevealedInfo, catalog: RoleCatalog, words: NightWords, factionWords: FactionWords): String =
    when (revealed) {
        is RevealedInfo.OfFaction -> factionVerdict(revealed.faction, factionWords)
        is RevealedInfo.OfRole -> catalog.role(revealed.roleId).name
        is RevealedInfo.Match -> roleVerdict(catalog.role(revealed.sought).name, revealed.matched, words)
    }

/**
 * The answer to a question about one role: **"Sheriff" or "Not sheriff"**.
 *
 * The role's name is host data — possibly a custom role's own name — and English needs it
 * verbatim while Russian needs it with its first letter lowered. Both forms are computed here,
 * from the name itself rather than from a resource, and passed to the template in the same
 * order always; the template is what picks the one its own grammar needs, never a branch on
 * language.
 */
fun roleVerdict(roleName: String, matched: Boolean, words: NightWords): String =
    if (matched) roleName else words.verdictNotTemplate.format(roleName, roleName.replaceFirstChar(Char::lowercase))
