package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.app.common.FactionWords
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.factionActorNoun
import me.strlnkv.mafia.app.common.roleNameFor
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.CheckResult
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.SeatNo

/**
 * The night in words. Lives apart from the screen that shows it, because the breakdown has two
 * readers: `NightSummaryScreen` right after the night, and the game card in the archive.
 *
 * A second copy of these lines would drift from the first on the very first edit — and drift
 * silently, in the archive, where there is nothing to check it against: the host sees the
 * breakdown once a game, and opens the card a month later.
 */

/**
 * A title and the lines under it. An empty section is never printed at all.
 *
 * [asides] — notes standing **under** the line of the same number. The line speaks about a
 * move; the aside speaks about the game: the move was honest, and what came of it is not what
 * the line shows. The key is the line's own index in [lines], not a seat — the aside is tied to
 * what got printed and is built in the same pass over the same data, so the two cannot drift
 * apart.
 *
 * The field carries a default because an aside belongs to one section of six: with no default
 * the other five would have to say "no" as well — and the game card along with them — for a
 * field their own sections never carry.
 */
data class Section(
    val title: String,
    val lines: List<String>,
    val asides: Map<Int, String> = emptyMap(),
)

/**
 * The claim line: "Mafia shoots at Lena", "Sheriff checks Bob".
 *
 * One for the board, where the claim is still being edited, and for the game card, read years
 * later. `Actor.FACTION` is named by the faction, `SOLO` by its own role: a collective shot has
 * no one hand, however many mafiosi filed the claim.
 *
 * **One claim — one line, even when it carries two consequences.** A following ability
 * (`Ability.sharesTargetWith`) does not choose its own target, but takes the leading one's, and
 * stands next to it in the line: "Beauty blocks and protects Bob". Two lines on the same seat
 * would read as two coinciding moves, and there was one.
 *
 * **Except where the line has already been named by a heading.** The board lays the night out by
 * pipeline stage, and a claim with two consequences stands in two stages at once — otherwise
 * "Night protection" would write "nobody to protect" on the very night protection happened
 * (`NightPipeline.actionsOf`). The full phrase printed there twice word for word, and one claim
 * looked like two moves — exactly what the rule above refuses. [only] narrows the line to its
 * own stage's verb: "Beauty blocks Bob" under "Blockages" and "Beauty protects Bob" under "Night
 * protection". Where there is no stage — the game card — [only] is not passed, and the
 * consequences still stand side by side.
 *
 * The list is built from the role's own data, not from the name "Beauty": a custom role built
 * the same way will be named the same way.
 */
internal fun claimText(
    roleId: RoleId,
    abilityIndex: Int,
    target: SeatNo,
    catalog: RoleCatalog,
    names: SeatNames,
    words: NightWords,
    factionWords: FactionWords,
    only: ActionKind? = null,
): String {
    val role = catalog.role(roleId)
    val ability = role.abilities[abilityIndex]
    val actions = (
        listOf(ability.action) +
            role.abilities.filter { it.sharesTargetWith == abilityIndex }.map { it.action }
        ).let { all -> if (only == null) all else all.filter { it == only }.ifEmpty { all } }
    return if (ability.actor == Actor.FACTION) {
        factionClaim(role.faction, actions, target, names, words, factionWords)
    } else {
        words.claimSoloTemplate.format(role.name, actionPhraseWithTargetSingular(actions, target, names, words))
    }
}

/**
 * The full night breakdown — not only who died. Empty sections are never returned at all: a
 * quiet night must look quiet, not like six lines of "none".
 *
 * This is the "For yourself" ([[what-the-room-decides#The truth on the screen and the truth said aloud differ]]): roles and causes of death live here, not above the divider.
 * The ready phrase for the table is built by [nightAloud], and it knows exactly this night's
 * tally.
 *
 * @param genders gender by seat, only where it is really known (`gendersBySeat`). No default on
 *   purpose, exactly as with `seatFates`: `emptyMap()` would mean "the whole table with no
 *   gender" and would pass silently, on the very first call that forgot the club.
 */
internal fun buildSections(
    outcome: NightOutcome,
    actions: List<NightAction>,
    players: List<PlayerState>,
    catalog: RoleCatalog,
    names: SeatNames,
    genders: Map<SeatNo, Gender>,
    words: NightWords,
    factionWords: FactionWords,
): List<Section> {
    /**
     * A player's role, agreed with the player themselves: "The silent one checked", "Lena ·
     * civilian". Adjectives that follow from the role's own nature agree with the person, not
     * the role ([[how-the-words-are-chosen#The name of a role agrees with the player]]), and the second form is carried by the catalogue itself —
     * `Role.nameFeminine`, not a list of inflected words on the screen.
     */
    fun roleOf(seat: SeatNo): String? =
        players.firstOrNull { it.seat == seat }?.roleId
            ?.let(catalog::role)
            ?.let { roleNameFor(it.name, it.nameFeminine, genders[seat]) }

    fun roleNameOf(seat: SeatNo): String = roleOf(seat) ?: "?"

    /** Claims of this action on this target — blocks and vote protection carry only the target
     * in `NightOutcome`, and a death carries no shooter at all. Anything missing from the
     * outcome is looked up in the claims themselves. */
    fun claimsOn(action: ActionKind, target: SeatNo): List<NightAction> =
        actions.filter { a ->
            a.target == target && catalog.role(a.roleId).abilities[a.abilityIndex].action == action
        }

    fun actorFor(action: ActionKind, target: SeatNo): SeatNo? =
        claimsOn(action, target).firstOrNull()?.actorSeat

    /**
     * Who shot this target — by ability, not by `Death.by`: a collective shot has no one hand,
     * and the engine no longer invents one. `FACTION` is named by the faction, `SOLO` by its own
     * role. Three mafia claims are one shooter, "Mafia".
     */
    fun attackersOn(target: SeatNo): List<String> =
        claimsOn(ActionKind.ATTACK, target).map { a ->
            val role = catalog.role(a.roleId)
            if (role.abilities[a.abilityIndex].actor == Actor.FACTION) {
                factionActorNoun(role.faction, factionWords)
            } else {
                role.name
            }
        }.distinct()

    val sections = mutableListOf<Section>()

    if (outcome.deaths.isNotEmpty()) {
        sections += Section(
            words.sectionDeaths,
            // Order by seat number, as the engine hands it over. Not by time and not by
            // importance: simultaneous attacks have no order, and the screen has nothing to
            // invent one from.
            outcome.deaths.sortedBy { it.seat.value }.map { death ->
                // The shooters are named, not the seat. Attacks are simultaneous — if there
                // were several, nobody knows whose landed, so all are listed rather than one
                // chosen.
                //
                // The line opens with the name and stops there about the deceased: "Died: seat
                // 6 — Lena" named the person twice, by number and by name, and the section's
                // own title already says "Deaths". The verb did not return here either:
                // "Lena died" is the headline ([nightAloud]), and it is not needed twice.
                //
                // **The cause of death stays nominal, and that is a decision, not an oversight.**
                // "Killed by the mafia" asks for the instrumental case from whoever shot, and the
                // shooter is a `Role.name` from the role editor: it has a second form (feminine
                // nominative) and no third. The screen cannot decline "Beauty" into the
                // instrumental, and bending only the faction would mean printing the same fact
                // two different ways in one list.
                val attackers = attackersOn(death.seat)
                val by = when (attackers.size) {
                    0 -> null
                    1 -> words.shotByTemplate.format(attackers.single())
                    else -> words.shotsByTemplate.format(attackers.joinToString(", "))
                }
                listOfNotNull(names.nominative(death.seat), roleOf(death.seat), by).joinToString(" · ")
            },
        )
    }

    if (outcome.checks.isNotEmpty()) {
        sections += Section(
            title = words.stageCheck,
            lines = outcome.checks.map { check ->
                // A colon instead of a dash: a check's answer is its result, not the target's
                // second name. The dictionary is the same one the night's master uses, and this
                // is not a saving of a line: one fact has one name, or the host would have to
                // reconcile "no mafia" from the master with "red" from here ([[how-the-words-are-chosen#One fact has one name, and a verdict is not a colour]]).
                words.checkLineTemplate.format(
                    deed(
                        who = roleNameOf(check.checkerSeat),
                        masculine = words.deedCheckM,
                        feminine = words.deedCheckF,
                        noun = words.deedCheckNoun,
                        target = check.target,
                        names = names,
                        gender = genders[check.checkerSeat],
                        words = words,
                    ),
                    checkVerdict(check.revealed, catalog, words, factionWords),
                )
            },
            // The aside is built in the same pass over the same list: a check's own index and a
            // line's own index are the same number, and the link between them is not stored, it
            // is derived. A separate pass over `outcome.checks` would give the same link only
            // until the first edit that assembled the line list differently — and they would
            // drift apart silently.
            asides = outcome.checks.withIndex().mapNotNull { (index, check) ->
                maskedCheckAside(check, players, catalog, names, genders, words)?.let { index to it }
            }.toMap(),
        )
    }

    if (outcome.absorbed.isNotEmpty()) {
        sections += Section(
            words.sectionAbsorbedAttacks,
            outcome.absorbed.map { a ->
                deed(
                    who = roleNameOf(a.by),
                    masculine = words.deedAbsorbM,
                    feminine = words.deedAbsorbF,
                    noun = words.deedAbsorbNoun,
                    target = a.target,
                    names = names,
                    gender = genders[a.by],
                    words = words,
                )
            },
        )
    }

    if (outcome.blocked.isNotEmpty()) {
        sections += Section(
            words.stageBlock,
            outcome.blocked.sortedBy { it.value }.map { target ->
                val actor = actorFor(ActionKind.BLOCK, target)
                val who = actor?.let { roleNameOf(it) } ?: words.someone
                // "Blocked", not "went to": with a name this would be Russian's dative, and a
                // player has no third form of a name besides the accusative (see `SeatNames`).
                // Gender is now taken from the player, not the role's own name: "the courtesan"
                // is a feminine word in Russian, "the thief" masculine, and agreeing the verb
                // with them would speak about the role, not the person. No actor found — no
                // gender either, and the line falls back to the nominal construction on its own.
                deed(
                    who = who,
                    masculine = words.deedBlockM,
                    feminine = words.deedBlockF,
                    noun = words.deedBlockNoun,
                    target = target,
                    names = names,
                    gender = actor?.let { genders[it] },
                    words = words,
                )
            },
        )
    }

    if (outcome.immortalitySpent.isNotEmpty()) {
        sections += Section(
            words.sectionSpentImmortality,
            // One name in the line: a possessive form would be a case the name does not have,
            // and the section's own title already says what burned.
            outcome.immortalitySpent.sortedBy { it.value }.map { seat -> names.nominative(seat) },
        )
    }

    if (outcome.voteProtected.isNotEmpty()) {
        sections += Section(
            words.stageProtectVote,
            outcome.voteProtected.sortedBy { it.value }.map { target ->
                val actor = actorFor(ActionKind.PROTECT_VOTE, target)
                val who = actor?.let { roleNameOf(it) } ?: words.someone
                deed(
                    who = who,
                    masculine = words.deedShieldM,
                    feminine = words.deedShieldF,
                    noun = words.deedShieldNoun,
                    target = target,
                    names = names,
                    gender = actor?.let { genders[it] },
                    words = words,
                    tail = words.shieldTail,
                )
            },
        )
    }

    return sections
}

/**
 * **The game's own reckoning, not a footnote: the one place the app explains why a check lied.**
 *
 * The sheriff checked the godfather and heard "no mafia". The player never learns this, and the
 * host must understand what happened — or tomorrow's day will make no sense, with the sheriff
 * confidently defending a black seat and the table confidently believing him.
 *
 * **The fact is computed here because `NightOutcome` does not carry it.** The engine puts an
 * already-masked answer into the check (`RevealedInfo.OfFaction` from its own `shownFaction`)
 * and does not write the truth alongside it — rightly so: it would leak into the night's master,
 * where the answer is read aloud at the table. The discrepancy is built from the two things the
 * breakdown does have: what the check **showed** and who the target **was**.
 *
 * Hence three "no"s, none of them an edge case:
 *
 * - **An exact-role check cannot lie.** `RevealedInfo.OfRole` names the very id the target
 *   carries: the masking lives in the faction, not in the role's name.
 * - **The aside speaks about this night, not the catalogue.** A godfather at the table is not
 *   yet a reason — while nobody checked him, there was nothing to lie about. This compares one
 *   specific check's answer with its one specific target's role.
 * - **The masking itself is also not a reason.** A role marked `SHOWS_AS_RED` that is red by
 *   faction shows exactly what is there; there is no discrepancy, and no aside. So what is
 *   counted is the difference between the answer and the truth, not the presence of a passive
 *   trait: the trait is the cause, the aside is about the consequence, and the consequence is
 *   sometimes empty.
 *
 * **The mock-up wrote "The sheriff saw something other than the truth", and the verb does not
 * fit there.** Russian's past tense has no genderless form, and the app does not always know the
 * checker's gender — the same wall [deed] runs into. The subject became the check itself: a word
 * of known gender, nothing to agree it with. This also dropped a repeat: who checked is written
 * one line up, and the aside stands right under it.
 */
internal fun maskedCheckAside(
    check: CheckResult,
    players: List<PlayerState>,
    catalog: RoleCatalog,
    names: SeatNames,
    genders: Map<SeatNo, Gender>,
    words: NightWords,
): String? {
    val shown = (check.revealed as? RevealedInfo.OfFaction)?.faction ?: return null
    val roleId = players.firstOrNull { it.seat == check.target }?.roleId ?: return null
    if (!catalog.contains(roleId)) return null
    val role = catalog.role(roleId)
    if (shown == role.faction) return null

    // The role is agreed with the person, not with itself: "Lena — Godmother", "Bob — Godfather".
    // The second form is carried by the catalogue, as everywhere in the breakdown.
    //
    // The dash is apposition, "this is that": the definition, one of the lawful cases ([[how-the-words-are-chosen#Where a dash is lawful]]). Nothing else
    // fits: a colon would promise a list, a comma an appositive clause.
    //
    // The colour is not named, and not out of caution: naming the role says more than naming the
    // faction, and the host already read the check's answer, in the same dictionary, a line up.
    val name = names.nominative(check.target)
    val roleName = roleNameFor(role.name, role.nameFeminine, genders[check.target])
    return words.maskedCheckAsideTemplate.format(name, roleName)
}

/**
 * "Sheriff checked Bob" — a line about what one player did to another.
 *
 * Three forms, and the third is not "masculine, just in case". Russian's past-tense verb never
 * lacks gender, so where gender is not asked, the verb gives way to a verbal noun and the target
 * stands in the nominative: "Sheriff, a check — Bob". The same trick a fate uses in
 * `over/Reveal.kt` ("vote, day 4"), and one rule for both places: **if a phrase asks for data the
 * app may not have, the phrase is rewritten** ([[how-the-words-are-chosen#A phrase that needs data the application may lack is rewritten]]).
 *
 * There is no possessive case here and there could not be: a name has exactly two forms,
 * nominative and accusative (see `SeatNames`). "A check on Bob" would assemble correctly, and "a
 * check on Lena-'s" would not — on the very first feminine name — and they would drift apart
 * silently.
 *
 * [tail] — a tail that, on the cased form, stands after the name, and on the nominal form after
 * the noun: "shielded Bob **for tomorrow**" against "shield **for tomorrow** — Bob".
 *
 * **A nickname reaches here as the third form, not a fourth.** A seat named by a nickname has no
 * second form at all (`SeatNames.accusative` returns `null`), and there is nothing to build a
 * cased branch from — but there is no need to: the nominal construction is already here for the
 * unknown-gender case and puts the target in the nominative. One wall, one workaround: if a
 * phrase asks for data the app may not have, the phrase is rewritten ([[how-the-words-are-chosen#A phrase that needs data the application may lack is rewritten]]).
 */
private fun deed(
    who: String,
    masculine: String,
    feminine: String,
    noun: String,
    target: SeatNo,
    names: SeatNames,
    gender: Gender?,
    words: NightWords,
    tail: String = "",
): String {
    // The tail is its own argument, appended by the template directly onto whichever word stands
    // last in its own branch — the noun here, the target's name in the cased branch below — with
    // no space of the template's own: the tail's own leading space, where one is passed (only the
    // shield deed does), lives in the resource, not here.
    //
    // The cased branch passes both the nominative and the accusative, in that order, always:
    // English's own copy reads the nominative, Russian's the accusative — the same rule as
    // GameCard.kt's eliminatedTemplate (every form is passed, the locale picks).
    val nominative = names.nominative(target)
    val nominal = words.deedNominalTemplate.format(who, noun, nominative, tail)
    val whom = names.accusative(target) ?: return nominal
    fun cased(verb: String) = words.deedCasedTemplate.format(who, verb, nominative, whom, tail)
    return GenderedPhrase(
        masculine = cased(masculine),
        feminine = cased(feminine),
        genderless = nominal,
    ).forGender(gender)
}

/**
 * "Aloud" — what the host reads to the table, and the caption it is read under.
 *
 * Lives next to "For yourself" ([buildSections]) and apart from the screen for the same reason:
 * the night's breakdown and the game card are two readers of the same facts, and a second copy
 * of these rules would drift from the first silently.
 *
 * The split is the whole point of the screen ([[what-the-room-decides#The truth on the screen and the truth said aloud differ]]): **the screen's truth and the spoken truth
 * differ.** Roles and causes of death never land here — above the divider stand only the headline and the
 * tally, or the layout itself would invite reading them out whole.
 */
data class NightAloud(
    /** The headline: "This night passed quietly", "Lena died", "Two died". */
    val headline: String,
    /** "dead 1 · alive 8" — the only thing above the divider besides the headline. */
    val counts: String,
    /** The ready phrase for the table, readable without a second thought. */
    val phrase: String,
)

/**
 * The night for the table. [players] arrive already resolved: the count of the living is taken
 * from the state after the night, not before it.
 *
 * @param genders gender by seat (`gendersBySeat`) — the headline on a single death agrees with
 *   it. No default, for the same reason as [buildSections].
 */
internal fun nightAloud(
    outcome: NightOutcome,
    players: List<PlayerState>,
    names: SeatNames,
    genders: Map<SeatNo, Gender>,
    words: NightWords,
): NightAloud {
    val deaths = outcome.deaths.sortedBy { it.seat.value }
    return NightAloud(
        headline = headline(deaths.map { it.seat }, names, genders, words),
        counts = words.countsTemplate.format(deaths.size, players.count { it.alive }),
        phrase = phrase(deaths.map { it.seat }, names, words),
    )
}

/**
 * The headline by the death count: 0 is a fixed line, 1 is a name, 2 and up is the count in
 * words ([[what-the-room-decides#The truth on the screen and the truth said aloud differ]]).
 *
 * **Two deaths broke a headline built for exactly one.** "Lena and Kirill died" agrees with
 * nothing; from the second death the headline switches to the count, and the names move into
 * [phrase], where they belong and are not repeated at 44 sp above it.
 *
 * On a single death, gender is taken from the deceased. Where it was never asked — **the phrase
 * changes its subject rather than falling silent**: "The night took Leo". The verb agrees with
 * the night, not the deceased, and needs no gender asked of it; both forms of the name travel to
 * the template, and Russian's own copy is the one that reads the accusative — English reads the
 * nominative, so a Cyrillic name stays undeclined on an English phone.
 *
 * A bare name once stood here — a "nominal sentence", as it was called. On the owner's phone it
 * read: "NIGHT BREAKDOWN · NIGHT 2", large "Leo" under it, the tally under that. A headline that
 * says exactly nothing, with the very next night saying "Rostislav died" — that reads as
 * unfinished work, not as a device.
 *
 * A nickname has no accusative at all, and the same trick as the rest of the phrases applies: the
 * cased construction gives way to a nominal one — "The night took: Noise".
 *
 * The earlier condition was different and lied silently: "This night passed quietly" stood on an
 * empty breakdown — that is, a night in which **nothing at all** happened. A night with checks
 * and no deaths got no headline at all, though it was quiet in exactly the sense the table hears.
 */
private fun headline(deaths: List<SeatNo>, names: SeatNames, genders: Map<SeatNo, Gender>, words: NightWords): String =
    when (deaths.size) {
        0 -> words.headlineQuiet
        1 -> deaths.single().let { seat ->
            val name = names.nominative(seat)
            val gender = genders[seat]
            when {
                gender != null -> GenderedPhrase(
                    words.headlineDiedMTemplate.format(name),
                    words.headlineDiedFTemplate.format(name),
                    name,
                ).forGender(gender)
                // Both forms travel to the template, in the same order, always: English's own
                // copy reads the nominative (%1$s), Russian's the accusative (%2$s) — the same
                // rule as deed()'s cased branch above.
                else -> names.accusative(seat)?.let { words.tookTemplate.format(name, it) }
                    ?: words.tookNominalTemplate.format(name)
            }
        }
        else -> words.collective.getOrNull(deaths.size - 2)?.let { words.headlineDiedCollectiveTemplate.format(it) }
            ?: words.headlineDiedOverflowTemplate.format(deaths.size)
    }

/**
 * Ready phrase for the table. The subject "the city" is singular **and so solves two problems
 * at once**: the verb never changes with the death count and never asks for their gender. This
 * is written as a rule, not a stroke of luck: if a phrase asks for data the app may not have, the
 * phrase is rewritten ([[how-the-words-are-chosen#A phrase that needs data the application may lack is rewritten]]).
 *
 * Names stand in the accusative, joined by the conjunction between the last two and commas
 * between the rest. A non-Russian name is not declined at all, and that is the rule's own concern
 * (`club/Accusative.kt`): "The city lost Eva" is a normal phrase, and "Evaa" does not exist in
 * any case.
 *
 * **A nickname has no second form, and the phrase switches to a list:** "Tonight the city lost:
 * Noise and Lena." The colon is lawful here exactly where it is unlawful in a definition
 * ([maskedCheckAside]): it promises a list — and a list, in the nominative for all of them,
 * follows it.
 *
 * **All of them at once — and that is not a small thing.** One nickname among four would be
 * enough to send the list into two cases at once: "lost: Lena and Noise". One evening's list must
 * be in one case, or the host reads it aloud and stumbles halfway through.
 */
private fun phrase(deaths: List<SeatNo>, names: SeatNames, words: NightWords): String {
    if (deaths.isEmpty()) return words.aloudNoDeaths
    val declinable = deaths.all { names.declinable(it) }
    val spoken = deaths.map { if (declinable) checkNotNull(names.accusative(it)) else names.nominative(it) }
    val listed = if (spoken.size == 1) {
        spoken.single()
    } else {
        spoken.dropLast(1).joinToString(", ") + words.andConjunction + spoken.last()
    }
    return if (declinable) words.aloudLostTemplate.format(listed) else words.aloudLostNominalTemplate.format(listed)
}
