package me.strlnkv.mafia.app.night

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.countingResources
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.RoleId

/**
 * Every word `NightText.kt`, `NightBreakdown.kt`, `NightPipeline.kt` and `NightQuestions.kt`
 * need, resolved once — Task 19, Stage 3, part A. One object rather than several: these are
 * plain functions with no `Context` of their own, and most of them call each other (`nightCopy`
 * calls `wakeVerb`/`actionLabel`/`nightQuestion`, `buildSections` calls `deed` and
 * `checkVerdict`) — splitting the words by file would mean threading two or three parameters
 * everywhere one already goes.
 *
 * `NightScreen.kt:151`, `NightBoard.kt:118`, `NightSummaryScreen.kt:81` and
 * `ArchiveActivity.kt:56` each resolve [nightWords] once themselves, where there is a
 * composition, and pass it down to the plain functions in these four files (`boardStages`,
 * `claimText`, `nightQuestion`, `buildSections`, `nightAloud`, `checkVerdict`) — that is the
 * whole of part A's wiring in those callers. `NightViewModel` has no composition of its own
 * (Task 19, Stage 3, part C): its caller resolves [nightWords] once and passes it to the
 * constructor, the same shape every other caller already uses. A field this type does not yet
 * carry is added when that file's own commit needs it, not before, so a field with no reader
 * never sits in this type on trust.
 *
 * `AbilityWords` (`common/AbilityText.kt`) stays a separate parameter throughout: it is shared
 * vocabulary three screens already read (deal, roles, night), and folding it into this type
 * would duplicate words this package does not own. The list conjunction is the one exception,
 * borrowed back as [andConjunction] from `R.string.ability_and_conjunction` rather than declared
 * a second time (`ArchitectureTest.kt`: a word lives where it was first written).
 *
 * A field keeps its `%1$s`/`%1$d` placeholder unresolved where the value is not known until the
 * host acts — a seat number, a role's own name, a count — and a plain `String.format` fills it
 * at the call site, the same text `stringResource(id, ...)` would have produced.
 */
data class NightWords(
    // ── The wake line (NightText.wakeVerb) ──────────────────────────────────────
    val wakeVerbSingular: String,
    val wakeVerbPlural: String,
    // ── The plain question by action kind, for a role with no phrase bank ──────
    val questionAttack: String,
    val questionCheck: String,
    val questionBlock: String,
    val questionProtectNight: String,
    val questionProtectVote: String,
    // ── The step's own verb, no case (NightText.actionVerbSingular/Plural) ─────
    val verbSingularAttack: String,
    val verbSingularCheck: String,
    val verbSingularBlock: String,
    val verbSingularProtectNight: String,
    val verbSingularProtectVote: String,
    val verbPluralAttack: String,
    val verbPluralCheck: String,
    val verbPluralBlock: String,
    val verbPluralProtectNight: String,
    val verbPluralProtectVote: String,
    // ── The claim verb on the board and in the breakdown, with case ─────────────
    val claimVerbSingularAttack: String,
    val claimVerbSingularCheck: String,
    val claimVerbSingularBlock: String,
    val claimVerbSingularProtectNight: String,
    val claimVerbSingularProtectVote: String,
    val claimVerbPluralAttack: String,
    val claimVerbPluralCheck: String,
    val claimVerbPluralBlock: String,
    val claimVerbPluralProtectNight: String,
    val claimVerbPluralProtectVote: String,
    /** "%1$s, target: %2$s" — a nicknamed target has no accusative at all. */
    val claimNoCaseTemplate: String,
    /** "%1$s %2$s" — a SOLO role's own name plus its claim phrase. */
    val claimSoloTemplate: String,
    /** "%1$s %2$s" — the FACTION twin of [claimSoloTemplate]: the faction's own noun plus its
     * claim phrase (`factionClaim`). */
    val claimFactionTemplate: String,
    /** "%1$s %2$s" — the claim's cased verbs plus both forms of the target's name (%2$s
     * nominative, %3$s accusative, always both — English reads %2$s, Russian's own copy reads
     * %3$s), where the target has an accusative at all ([phrase]'s cased branch; the nameless
     * branch is [claimNoCaseTemplate]). */
    val claimCasedTemplate: String,
    /** English reads a role's own name verbatim; Russian reads it with its first letter lowered
     * — both forms of a role's own name, computed at the call site and passed in the same order
     * always, see [roleVerdict]. */
    val verdictNotTemplate: String,
    /** Borrowed from `ability_and_conjunction`, not declared twice. */
    val andConjunction: String,
    // ── NightBreakdown.kt's section titles ──────────────────────────────────────
    val sectionDeaths: String,
    val sectionAbsorbedAttacks: String,
    val sectionSpentImmortality: String,
    // ── deed()'s three forms per kind of action ─────────────────────────────────
    val deedCheckM: String,
    val deedCheckF: String,
    val deedCheckNoun: String,
    val deedAbsorbM: String,
    val deedAbsorbF: String,
    val deedAbsorbNoun: String,
    val deedBlockM: String,
    val deedBlockF: String,
    val deedBlockNoun: String,
    val deedShieldM: String,
    val deedShieldF: String,
    val deedShieldNoun: String,
    /** `night_shield_tail` — its own leading space, quoted in the resource so aapt2 keeps it:
     * the templates below append it directly, with no space of their own. */
    val shieldTail: String,
    val someone: String,
    /** "%1$s %2$s %3$s%5$s" — [deed]'s cased line: who, the gendered verb, both forms of the
     * target's name (%3$s nominative, %4$s accusative — English reads %3$s, Russian's own copy
     * reads %4$s), and the tail appended directly after the name — %5$s is "" where the caller
     * passes none, and [shieldTail] where it does (only the shield deed). */
    val deedCasedTemplate: String,
    /** "%1$s, %2$s%4$s — %3$s" — [deed]'s nominal fallback: who, the noun with the tail appended
     * directly after it, the target's nominative name; used where gender is not known or the
     * target has no accusative. */
    val deedNominalTemplate: String,
    /** "shot: %1$s" */
    val shotByTemplate: String,
    /** "shots: %1$s" */
    val shotsByTemplate: String,
    /** "%1$s: %2$s" — a check's line in the breakdown: the claim ([deed]) and the verdict
     * ([checkVerdict]) side by side. */
    val checkLineTemplate: String,
    /** "%1$s — %2$s. The check showed something else." */
    val maskedCheckAsideTemplate: String,
    val headlineQuiet: String,
    /** "%1$s died" (masculine) */
    val headlineDiedMTemplate: String,
    /** "%1$s died" (feminine) */
    val headlineDiedFTemplate: String,
    /** "The night took %1$s" — %1$s nominative, %2$s accusative, both always, in that order;
     * English reads %1$s, Russian's own copy reads %2$s. */
    val tookTemplate: String,
    /** "The night took: %1$s" — nominal fallback, a nicknamed target. */
    val tookNominalTemplate: String,
    /** Collective numerals 2..10, nominative — see the resource comment. */
    val collective: List<String>,
    /** "%1$s died" — %1$s is one of [collective]. */
    val headlineDiedCollectiveTemplate: String,
    /** "%1$d died" — past ten, the rare case [collective] has no entry for. */
    val headlineDiedOverflowTemplate: String,
    val aloudNoDeaths: String,
    /** "The city lost %1$s tonight." */
    val aloudLostTemplate: String,
    /** "The city lost tonight: %1$s." — a nicknamed victim with no accusative. */
    val aloudLostNominalTemplate: String,
    /** "dead %1$d · alive %2$d" */
    val countsTemplate: String,
    // ── NightPipeline.kt's stage titles — some shared with the section titles above ─
    val stageBlock: String,
    val stageCheck: String,
    val stageProtectNight: String,
    val stageProtectVote: String,
    val stageAttack: String,
    val nobodyBlock: String,
    val nobodyCheck: String,
    val nobodyProtectNight: String,
    val nobodyProtectVote: String,
    val nobodyAttack: String,
    val stepNotReached: String,
    val stepNoClaim: String,
    val outOfGame: String,
    /** "%1$d · %2$s · %3$s" — seat, role name, reason. */
    val idleSeatTemplate: String,
    val abilitySpent: String,
    val notActingTonight: String,
    /** "%1$s — %2$s" — a generic dash join: a solo claim and the check verdict appended to it
     * on the pipeline. `NightBoard.kt`'s seat list reads the same key back (part B) rather
     * than declaring its own copy. */
    val dashJoinTemplate: String,
    // ── NightQuestions.kt's phrase banks, moved verbatim ────────────────────────
    val questionBanks: Map<RoleId, List<String>>,
    // ── NightBoard.kt's own words (Task 19, Stage 3, part B) ────────────────────
    /** "Night %1$d" — the sheet's own heading, above the segment row. */
    val boardTitleTemplate: String,
    /** The header's second line once every step of the night has an answer. */
    val boardAllStepsDone: String,
    val boardTabNight: String,
    val boardTabVotes: String,
    val boardTabSeats: String,
    /** The "Votes" segment before the first day: printed, never a silent empty list. */
    val boardNoVotesYet: String,
    /** Why the protect-vote stage stands apart from the pipeline's spine. */
    val boardAsideNote: String,
    /** "Alive · %1$s" — %1$s is the seats fraction ([aliveOf]), which carries no language of
     * its own. */
    val aliveFractionTemplate: String,
    // ── NightScreen.kt's own words (Task 19, Stage 3, part C) ───────────────────
    val scaleRefusalTitle: String,
    val scaleRefusalFallback: String,
    val scaleRefusalCueSlotName: String,
    val scaleRefusalActionSlotName: String,
    val scaleRefusalQuestionSlotName: String,
    val openBoardLabel: String,
    val next: String,
    val finish: String,
    /** "%1$d of %2$d" — the holder count tail of the action label, "1 of 2". */
    val positionOfTemplate: String,
    val emptyWho: String,
    val emptyQuestion: String,
    val doneWho: String,
    val doneQuestion: String,
    // ── NightSummaryScreen.kt's own words (Task 19, Stage 3, part C) ────────────
    /** "Night breakdown · Night %1$d" */
    val summaryTitleTemplate: String,
    val summaryAloudCaption: String,
    val summaryAloudEnd: String,
    val summaryPrivateCaption: String,
    val summaryNothingChanged: String,
    val summaryCancelLabel: String,
    // ── NightViewModel.kt's own words (Task 19, Stage 3, part C) ────────────────
    /** "The night wizard opens only at night, currently %1$s" */
    val wrongPhaseTemplate: String,
    /** "3 steps left" — the whole "count + word" phrase, one `<plurals>` resource with `%d`
     * (Task 19, Stage 4, part B). Russian's own verb ending splits on the same category as
     * the noun, which is why the phrase is one resource item and not two. */
    val waitingForCount: (Int) -> String,
)

@Composable
fun nightWords(): NightWords {
    // Resources.getQuantityString needs a Context NightViewModel.kt's plain waitingFor
    // getter does not have; grabbed once here and closed over, the same shape
    // archive/ArchiveWords.kt's archiveWords() already draws (Task 19, Stage 4, part B).
    // `countingResources()`, not `LocalContext.current.resources`: `getQuantityText` picks
    // the `<item quantity="…">` by the configuration's own locale, which on a phone matching
    // neither pack is a language none of these words is written in (common/ResourceLanguage.kt).
    val resources = countingResources()
    return NightWords(
    wakeVerbSingular = stringResource(R.string.night_wake_verb_singular),
    wakeVerbPlural = stringResource(R.string.night_wake_verb_plural),
    questionAttack = stringResource(R.string.night_question_attack),
    questionCheck = stringResource(R.string.night_question_check),
    questionBlock = stringResource(R.string.night_question_block),
    questionProtectNight = stringResource(R.string.night_question_protect_night),
    questionProtectVote = stringResource(R.string.night_question_protect_vote),
    verbSingularAttack = stringResource(R.string.night_verb_singular_attack),
    verbSingularCheck = stringResource(R.string.night_verb_singular_check),
    verbSingularBlock = stringResource(R.string.night_verb_singular_block),
    verbSingularProtectNight = stringResource(R.string.night_verb_singular_protect_night),
    verbSingularProtectVote = stringResource(R.string.night_verb_singular_protect_vote),
    verbPluralAttack = stringResource(R.string.night_verb_plural_attack),
    verbPluralCheck = stringResource(R.string.night_verb_plural_check),
    verbPluralBlock = stringResource(R.string.night_verb_plural_block),
    verbPluralProtectNight = stringResource(R.string.night_verb_plural_protect_night),
    verbPluralProtectVote = stringResource(R.string.night_verb_plural_protect_vote),
    claimVerbSingularAttack = stringResource(R.string.night_claim_verb_singular_attack),
    claimVerbSingularCheck = stringResource(R.string.night_claim_verb_singular_check),
    claimVerbSingularBlock = stringResource(R.string.night_claim_verb_singular_block),
    claimVerbSingularProtectNight = stringResource(R.string.night_claim_verb_singular_protect_night),
    claimVerbSingularProtectVote = stringResource(R.string.night_claim_verb_singular_protect_vote),
    claimVerbPluralAttack = stringResource(R.string.night_claim_verb_plural_attack),
    claimVerbPluralCheck = stringResource(R.string.night_claim_verb_plural_check),
    claimVerbPluralBlock = stringResource(R.string.night_claim_verb_plural_block),
    claimVerbPluralProtectNight = stringResource(R.string.night_claim_verb_plural_protect_night),
    claimVerbPluralProtectVote = stringResource(R.string.night_claim_verb_plural_protect_vote),
    claimNoCaseTemplate = stringResource(R.string.night_claim_no_case_template),
    claimSoloTemplate = stringResource(R.string.night_claim_solo_template),
    claimFactionTemplate = stringResource(R.string.night_claim_faction_template),
    claimCasedTemplate = stringResource(R.string.night_claim_cased_template),
    verdictNotTemplate = stringResource(R.string.night_verdict_not_template),
    andConjunction = stringResource(R.string.ability_and_conjunction),
    sectionDeaths = stringResource(R.string.night_section_deaths),
    sectionAbsorbedAttacks = stringResource(R.string.night_section_absorbed_attacks),
    sectionSpentImmortality = stringResource(R.string.night_section_spent_immortality),
    deedCheckM = stringResource(R.string.night_deed_check_m),
    deedCheckF = stringResource(R.string.night_deed_check_f),
    deedCheckNoun = stringResource(R.string.night_deed_check_noun),
    deedAbsorbM = stringResource(R.string.night_deed_absorb_m),
    deedAbsorbF = stringResource(R.string.night_deed_absorb_f),
    deedAbsorbNoun = stringResource(R.string.night_deed_absorb_noun),
    deedBlockM = stringResource(R.string.night_deed_block_m),
    deedBlockF = stringResource(R.string.night_deed_block_f),
    deedBlockNoun = stringResource(R.string.night_deed_block_noun),
    deedShieldM = stringResource(R.string.night_deed_shield_m),
    deedShieldF = stringResource(R.string.night_deed_shield_f),
    deedShieldNoun = stringResource(R.string.night_deed_shield_noun),
    shieldTail = stringResource(R.string.night_shield_tail),
    someone = stringResource(R.string.night_someone),
    deedCasedTemplate = stringResource(R.string.night_deed_cased_template),
    deedNominalTemplate = stringResource(R.string.night_deed_nominal_template),
    shotByTemplate = stringResource(R.string.night_shot_by_template),
    shotsByTemplate = stringResource(R.string.night_shots_by_template),
    checkLineTemplate = stringResource(R.string.night_check_line_template),
    maskedCheckAsideTemplate = stringResource(R.string.night_masked_check_aside_template),
    headlineQuiet = stringResource(R.string.night_headline_quiet),
    headlineDiedMTemplate = stringResource(R.string.night_headline_died_m_template),
    headlineDiedFTemplate = stringResource(R.string.night_headline_died_f_template),
    tookTemplate = stringResource(R.string.night_took_template),
    tookNominalTemplate = stringResource(R.string.night_took_nominal_template),
    collective = listOf(
        stringResource(R.string.night_collective_2),
        stringResource(R.string.night_collective_3),
        stringResource(R.string.night_collective_4),
        stringResource(R.string.night_collective_5),
        stringResource(R.string.night_collective_6),
        stringResource(R.string.night_collective_7),
        stringResource(R.string.night_collective_8),
        stringResource(R.string.night_collective_9),
        stringResource(R.string.night_collective_10),
    ),
    headlineDiedCollectiveTemplate = stringResource(R.string.night_headline_died_collective_template),
    headlineDiedOverflowTemplate = stringResource(R.string.night_headline_died_overflow_template),
    aloudNoDeaths = stringResource(R.string.night_aloud_no_deaths),
    aloudLostTemplate = stringResource(R.string.night_aloud_lost_template),
    aloudLostNominalTemplate = stringResource(R.string.night_aloud_lost_nominal_template),
    countsTemplate = stringResource(R.string.night_counts_template),
    stageBlock = stringResource(R.string.night_stage_block),
    stageCheck = stringResource(R.string.night_stage_check),
    stageProtectNight = stringResource(R.string.night_stage_protect_night),
    stageProtectVote = stringResource(R.string.night_stage_protect_vote),
    stageAttack = stringResource(R.string.night_stage_attack),
    nobodyBlock = stringResource(R.string.night_nobody_block),
    nobodyCheck = stringResource(R.string.night_nobody_check),
    nobodyProtectNight = stringResource(R.string.night_nobody_protect_night),
    nobodyProtectVote = stringResource(R.string.night_nobody_protect_vote),
    nobodyAttack = stringResource(R.string.night_nobody_attack),
    stepNotReached = stringResource(R.string.night_step_not_reached),
    stepNoClaim = stringResource(R.string.night_step_no_claim),
    outOfGame = stringResource(R.string.night_out_of_game),
    idleSeatTemplate = stringResource(R.string.night_idle_seat_template),
    abilitySpent = stringResource(R.string.night_ability_spent),
    notActingTonight = stringResource(R.string.night_not_acting_tonight),
    dashJoinTemplate = stringResource(R.string.night_dash_join_template),
    questionBanks = mapOf(
        BuiltInRoles.DOCTOR to listOf(
            stringResource(R.string.night_bank_doctor_01),
            stringResource(R.string.night_bank_doctor_02),
            stringResource(R.string.night_bank_doctor_03),
            stringResource(R.string.night_bank_doctor_04),
            stringResource(R.string.night_bank_doctor_05),
            stringResource(R.string.night_bank_doctor_06),
            stringResource(R.string.night_bank_doctor_07),
            stringResource(R.string.night_bank_doctor_08),
            stringResource(R.string.night_bank_doctor_09),
            stringResource(R.string.night_bank_doctor_10),
            stringResource(R.string.night_bank_doctor_11),
            stringResource(R.string.night_bank_doctor_12),
        ),
        BuiltInRoles.BODYGUARD to listOf(
            stringResource(R.string.night_bank_bodyguard_01),
            stringResource(R.string.night_bank_bodyguard_02),
            stringResource(R.string.night_bank_bodyguard_03),
            stringResource(R.string.night_bank_bodyguard_04),
            stringResource(R.string.night_bank_bodyguard_05),
            stringResource(R.string.night_bank_bodyguard_06),
            stringResource(R.string.night_bank_bodyguard_07),
            stringResource(R.string.night_bank_bodyguard_08),
            stringResource(R.string.night_bank_bodyguard_09),
            stringResource(R.string.night_bank_bodyguard_10),
            stringResource(R.string.night_bank_bodyguard_11),
        ),
        BuiltInRoles.BEAUTY to listOf(
            stringResource(R.string.night_bank_beauty_01),
            stringResource(R.string.night_bank_beauty_02),
            stringResource(R.string.night_bank_beauty_03),
            stringResource(R.string.night_bank_beauty_04),
            stringResource(R.string.night_bank_beauty_05),
            stringResource(R.string.night_bank_beauty_06),
            stringResource(R.string.night_bank_beauty_07),
            stringResource(R.string.night_bank_beauty_08),
            stringResource(R.string.night_bank_beauty_09),
            stringResource(R.string.night_bank_beauty_10),
            stringResource(R.string.night_bank_beauty_11),
            stringResource(R.string.night_bank_beauty_12),
        ),
        BuiltInRoles.COURTESAN to listOf(
            stringResource(R.string.night_bank_courtesan_01),
            stringResource(R.string.night_bank_courtesan_02),
            stringResource(R.string.night_bank_courtesan_03),
            stringResource(R.string.night_bank_courtesan_04),
            stringResource(R.string.night_bank_courtesan_05),
            stringResource(R.string.night_bank_courtesan_06),
            stringResource(R.string.night_bank_courtesan_07),
            stringResource(R.string.night_bank_courtesan_08),
            stringResource(R.string.night_bank_courtesan_09),
            stringResource(R.string.night_bank_courtesan_10),
        ),
        BuiltInRoles.THIEF to listOf(
            stringResource(R.string.night_bank_thief_01),
            stringResource(R.string.night_bank_thief_02),
            stringResource(R.string.night_bank_thief_03),
            stringResource(R.string.night_bank_thief_04),
            stringResource(R.string.night_bank_thief_05),
            stringResource(R.string.night_bank_thief_06),
            stringResource(R.string.night_bank_thief_07),
            stringResource(R.string.night_bank_thief_08),
            stringResource(R.string.night_bank_thief_09),
            stringResource(R.string.night_bank_thief_10),
        ),
        BuiltInRoles.SHERIFF to listOf(
            stringResource(R.string.night_bank_sheriff_01),
            stringResource(R.string.night_bank_sheriff_02),
            stringResource(R.string.night_bank_sheriff_03),
            stringResource(R.string.night_bank_sheriff_04),
            stringResource(R.string.night_bank_sheriff_05),
            stringResource(R.string.night_bank_sheriff_06),
            stringResource(R.string.night_bank_sheriff_07),
            stringResource(R.string.night_bank_sheriff_08),
            stringResource(R.string.night_bank_sheriff_09),
            stringResource(R.string.night_bank_sheriff_10),
            stringResource(R.string.night_bank_sheriff_11),
            stringResource(R.string.night_bank_sheriff_12),
        ),
        BuiltInRoles.SEER to listOf(
            stringResource(R.string.night_bank_seer_01),
            stringResource(R.string.night_bank_seer_02),
            stringResource(R.string.night_bank_seer_03),
            stringResource(R.string.night_bank_seer_04),
            stringResource(R.string.night_bank_seer_05),
            stringResource(R.string.night_bank_seer_06),
            stringResource(R.string.night_bank_seer_07),
            stringResource(R.string.night_bank_seer_08),
            stringResource(R.string.night_bank_seer_09),
            stringResource(R.string.night_bank_seer_10),
        ),
        BuiltInRoles.JUDGE to listOf(
            stringResource(R.string.night_bank_judge_01),
            stringResource(R.string.night_bank_judge_02),
            stringResource(R.string.night_bank_judge_03),
            stringResource(R.string.night_bank_judge_04),
            stringResource(R.string.night_bank_judge_05),
            stringResource(R.string.night_bank_judge_06),
            stringResource(R.string.night_bank_judge_07),
            stringResource(R.string.night_bank_judge_08),
            stringResource(R.string.night_bank_judge_09),
        ),
        BuiltInRoles.LAWYER_CHECKER to listOf(
            stringResource(R.string.night_bank_lawyer_checker_01),
            stringResource(R.string.night_bank_lawyer_checker_02),
            stringResource(R.string.night_bank_lawyer_checker_03),
            stringResource(R.string.night_bank_lawyer_checker_04),
            stringResource(R.string.night_bank_lawyer_checker_05),
            stringResource(R.string.night_bank_lawyer_checker_06),
            stringResource(R.string.night_bank_lawyer_checker_07),
            stringResource(R.string.night_bank_lawyer_checker_08),
        ),
        BuiltInRoles.MAFIA to listOf(
            stringResource(R.string.night_bank_mafia_01),
            stringResource(R.string.night_bank_mafia_02),
            stringResource(R.string.night_bank_mafia_03),
            stringResource(R.string.night_bank_mafia_04),
            stringResource(R.string.night_bank_mafia_05),
            stringResource(R.string.night_bank_mafia_06),
            stringResource(R.string.night_bank_mafia_07),
            stringResource(R.string.night_bank_mafia_08),
            stringResource(R.string.night_bank_mafia_09),
            stringResource(R.string.night_bank_mafia_10),
            stringResource(R.string.night_bank_mafia_11),
        ),
        BuiltInRoles.MANIAC to listOf(
            stringResource(R.string.night_bank_maniac_01),
            stringResource(R.string.night_bank_maniac_02),
            stringResource(R.string.night_bank_maniac_03),
            stringResource(R.string.night_bank_maniac_04),
            stringResource(R.string.night_bank_maniac_05),
            stringResource(R.string.night_bank_maniac_06),
            stringResource(R.string.night_bank_maniac_07),
            stringResource(R.string.night_bank_maniac_08),
            stringResource(R.string.night_bank_maniac_09),
            stringResource(R.string.night_bank_maniac_10),
            stringResource(R.string.night_bank_maniac_11),
        ),
        BuiltInRoles.GUNMAN to listOf(
            stringResource(R.string.night_bank_gunman_01),
            stringResource(R.string.night_bank_gunman_02),
            stringResource(R.string.night_bank_gunman_03),
            stringResource(R.string.night_bank_gunman_04),
            stringResource(R.string.night_bank_gunman_05),
            stringResource(R.string.night_bank_gunman_06),
            stringResource(R.string.night_bank_gunman_07),
            stringResource(R.string.night_bank_gunman_08),
            stringResource(R.string.night_bank_gunman_09),
            stringResource(R.string.night_bank_gunman_10),
        ),
        BuiltInRoles.SHERIFF_SHOOTER to listOf(
            stringResource(R.string.night_bank_sheriff_shooter_01),
            stringResource(R.string.night_bank_sheriff_shooter_02),
            stringResource(R.string.night_bank_sheriff_shooter_03),
            stringResource(R.string.night_bank_sheriff_shooter_04),
            stringResource(R.string.night_bank_sheriff_shooter_05),
            stringResource(R.string.night_bank_sheriff_shooter_06),
            stringResource(R.string.night_bank_sheriff_shooter_07),
            stringResource(R.string.night_bank_sheriff_shooter_08),
        ),
        BuiltInRoles.LAWYER to listOf(
            stringResource(R.string.night_bank_lawyer_01),
            stringResource(R.string.night_bank_lawyer_02),
            stringResource(R.string.night_bank_lawyer_03),
            stringResource(R.string.night_bank_lawyer_04),
            stringResource(R.string.night_bank_lawyer_05),
            stringResource(R.string.night_bank_lawyer_06),
            stringResource(R.string.night_bank_lawyer_07),
            stringResource(R.string.night_bank_lawyer_08),
            stringResource(R.string.night_bank_lawyer_09),
        ),
        BuiltInRoles.DEFENDER to listOf(
            stringResource(R.string.night_bank_defender_01),
            stringResource(R.string.night_bank_defender_02),
            stringResource(R.string.night_bank_defender_03),
            stringResource(R.string.night_bank_defender_04),
            stringResource(R.string.night_bank_defender_05),
            stringResource(R.string.night_bank_defender_06),
            stringResource(R.string.night_bank_defender_07),
            stringResource(R.string.night_bank_defender_08),
            stringResource(R.string.night_bank_defender_09),
        ),
    ),
    boardTitleTemplate = stringResource(R.string.night_board_title_template),
    boardAllStepsDone = stringResource(R.string.night_board_all_steps_done),
    boardTabNight = stringResource(R.string.night_board_tab_night),
    boardTabVotes = stringResource(R.string.night_board_tab_votes),
    boardTabSeats = stringResource(R.string.night_board_tab_seats),
    boardNoVotesYet = stringResource(R.string.night_board_no_votes_yet),
    boardAsideNote = stringResource(R.string.night_board_aside_note),
    aliveFractionTemplate = stringResource(R.string.night_alive_fraction_template),
    scaleRefusalTitle = stringResource(R.string.night_scale_refusal_title),
    scaleRefusalFallback = stringResource(R.string.night_scale_refusal_fallback),
    scaleRefusalCueSlotName = stringResource(R.string.night_scale_refusal_cue_slot_name),
    scaleRefusalActionSlotName = stringResource(R.string.night_scale_refusal_action_slot_name),
    scaleRefusalQuestionSlotName = stringResource(R.string.night_scale_refusal_question_slot_name),
    openBoardLabel = stringResource(R.string.night_open_board_label),
    next = stringResource(R.string.night_next),
    finish = stringResource(R.string.night_finish),
    positionOfTemplate = stringResource(R.string.night_position_of_template),
    emptyWho = stringResource(R.string.night_empty_who),
    emptyQuestion = stringResource(R.string.night_empty_question),
    doneWho = stringResource(R.string.night_done_who),
    doneQuestion = stringResource(R.string.night_done_question),
    summaryTitleTemplate = stringResource(R.string.night_summary_title_template),
    summaryAloudCaption = stringResource(R.string.night_summary_aloud_caption),
    summaryAloudEnd = stringResource(R.string.night_summary_aloud_end),
    summaryPrivateCaption = stringResource(R.string.night_summary_private_caption),
    summaryNothingChanged = stringResource(R.string.night_summary_nothing_changed),
    summaryCancelLabel = stringResource(R.string.night_summary_cancel_label),
    wrongPhaseTemplate = stringResource(R.string.night_wrong_phase_template),
    waitingForCount = { n -> resources.getQuantityString(R.plurals.night_waiting_for, n, n) },
    )
}
