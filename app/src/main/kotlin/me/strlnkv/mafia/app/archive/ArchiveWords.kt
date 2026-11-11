package me.strlnkv.mafia.app.archive

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import java.util.Locale
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.countingResources
import me.strlnkv.mafia.app.common.refusalReasonUnknown
import me.strlnkv.mafia.app.common.resourceLocale
import me.strlnkv.mafia.app.common.seatUnnamedTemplate
import me.strlnkv.mafia.engine.FoulReason

/**
 * Every word `ArchiveScreen.kt`, `ArchiveText.kt`, `ArchiveViewModel` and `GameCard.kt` need,
 * resolved once. One object rather than several: the plain functions in
 * `ArchiveText.kt` and `GameCard.kt` have no `Context` of their own, `ArchiveViewModel` has
 * none either, and `ArchiveScreen`/`GameCardScreen` read the same words the plain functions
 * do — splitting them would mean threading several parameters everywhere one already goes.
 *
 * A field keeps its `%1$d`/`%1$s` placeholder unresolved where the value is not known until
 * the archive is read — a count, a night, a name — and `String.format` fills it at the call
 * site, the same text `stringResource(id, ...)` would have produced.
 *
 * The ten-entry ordinal lists ([nightOrdinals], [dayOrdinals]) replace `ArchiveText.kt`'s old
 * `FEMININE`/`MASCULINE` arrays word for word. [dayOrdinals] carries the Russian preposition,
 * whose form changes before some ordinals, baked into each entry rather than choosing it in
 * code: the choice is Russian's own (a consonant clash before the second), English never
 * needs it, and baking it into the resource
 * keeps the arity — one placeholder per locale — that `lint`'s `StringFormatMatches` checks,
 * rather than branching on language to decide whether to pass it at all.
 */
data class ArchiveWords(
    /**
     * The language every field below is written in — the pack's own, from
     * `common/ResourceLanguage.kt`'s `resourceLocale()`, never the phone's.
     *
     * It travels with the words because it belongs to them: `ArchiveText.kt`'s calendar
     * formatters decorate these very strings, and a date in one language beside a heading in
     * another is the defect. Carried rather than defaulted — which language a caller is drawing
     * is exactly what a default argument cannot know.
     */
    val locale: Locale,
    // ── Screen chrome (ArchiveScreen.kt) ────────────────────────────────────────
    val title: String,
    /** Accessibility label for tapping a row open. */
    val openCardLabel: String,
    val emptyTitle: String,
    val emptyHint: String,
    val deleteAction: String,
    val resumeAction: String,
    val cancelAction: String,
    // ── Second line of a game (outcomeLine/causeLine) ───────────────────────────
    /** "interrupted %1$s" — %1$s is a [phasePhrase]. */
    val interruptedTemplate: String,
    val recordedNewerBuild: String,
    val recordUnreadable: String,
    val hintUpdateApp: String,
    val hintDataIntact: String,
    /** "parity %1$s" — %1$s is a [phasePhrase]. */
    val causeParityTemplate: String,
    val causeTableCleared: String,
    val causeLastNeutral: String,
    val causeNoOneAlive: String,
    // ── Where in the game (phasePhrase/nightOrdinal/dayOrdinal) ─────────────────
    val phaseSetup: String,
    val phaseRoleAssignment: String,
    /** "on the %1$s night" — %1$s is one of [nightOrdinals] or [nightOrdinalOverflowTemplate]. */
    val atNightTemplate: String,
    /** Locative feminine in Russian, plain ordinal in English: "на первой".."на десятой". */
    val nightOrdinals: List<String>,
    /** "%1$dth" — the rare night past the tenth. */
    val nightOrdinalOverflowTemplate: String,
    /** "%1$s day" — %1$s is one of [dayOrdinals] or [dayOrdinalOverflowTemplate], already
     * carrying its own preposition ("в первый", "the first"). */
    val atDayTemplate: String,
    val dayOrdinals: List<String>,
    /** "the %1$dth" — the rare day past the tenth, preposition included. */
    val dayOrdinalOverflowTemplate: String,
    val phaseFinished: String,
    // ── Delete question (deleteTitle/deleteBody) ────────────────────────────────
    val deleteTitleUnfinished: String,
    val deleteTitle: String,
    val deleteUnfinishedNote: String,
    val deleteFinalNote: String,
    // ── Who won (winnerText/markLabel) ───────────────────────────────────────────
    val winnerRed: String,
    val winnerBlack: String,
    val winnerNeutral: String,
    val draw: String,
    val markUnfinished: String,
    val markUnreadable: String,
    // ── Counting (playersText/archiveCount/cardCounters/votesText): [playerCount], [gameCount],
    // [unreadableCount], [seatCount], [nightCount] and [eventCount] are each the whole
    // "count + word" phrase, one `<plurals>` resource with `%d`, resolved through
    // `Resources.getQuantityString` on the resources of [locale]'s own pack, so the rule that
    // picks the form is the rule of the language the phrase is written in.
    // [oneUnreadableTemplate] is a plain string template instead — the count it wraps has
    // already picked its plural form inside [gameCount], and this one only wraps that phrase.
    // ───────────────────────────────────────────────────────────────────────────────
    /** "14 players". */
    val playerCount: (Int) -> String,
    /** "18 games" — shared by [archiveCount] and [eveningHeading], the same word, the same count. */
    val gameCount: (Int) -> String,
    /** "%1$s · one cannot be read" — %1$s is the games count [archiveCount] already built. */
    val oneUnreadableTemplate: String,
    /** "%d cannot be read" — already agreeing with the count it is given, the verb as well as
     * the noun in Russian's own copy. */
    val unreadableCount: (Int) -> String,
    val seatCount: (Int) -> String,
    val nightCount: (Int) -> String,
    val eventCount: (Int) -> String,
    // ── Evening heading (eveningTitle) ──────────────────────────────────────────
    val today: String,
    val yesterday: String,
    // ── The game card's phases (GameCard.kt) ────────────────────────────────────
    /** "%1$d — %2$s" — the seating phase's dash-joined seat number and name. */
    val seatLineTemplate: String,
    val phaseTitleSeating: String,
    val phaseTitleIntroNight: String,
    /** "Night %1$d" */
    val phaseTitleNightTemplate: String,
    val sectionClaims: String,
    val phaseTitleRemoval: String,
    val phaseTitleFoul: String,
    val phaseTitleHostRemoved: String,
    val phaseTitleLeftTable: String,
    val phaseTitleGameFinished: String,
    // ── ArchiveViewModel's refusals ──────────────────────────────────────────────
    /** "Could not read the game: %1$s" — %1$s is the engine's own message, untouched. */
    val readFailedTemplate: String,
    /** What [readFailedTemplate] falls back to when the caught exception's own `message` is
     * `null` — `resume`/`open` reach here through
     * `GameSession.restore`/`archive.loadEvents`, a `:data` seam whose refusal is a legal
     * instance with none. Borrowed back from `common/Refusal.kt` ([[the-interface#Visible text and its language]]). */
    val refusalReasonUnknown: String,
    val gameNotFound: String,
    // ── GameCardScreen.kt's own words ────────────────────────────────────────────
    /** The header's fallback when a game has no winner yet. */
    val noWinnerLabel: String,
    val allRolesSection: String,
    val leftOffNote: String,
    // ── The day/vote phase (voteDayPhase/roundLines/raiseAllLines/votesText),
    // borrowed back by night/NightBoard.kt's "Votes" segment ([[the-interface#Visible text and its language]]) ──
    /** "Day %1$d" */
    val dayPhaseTitleTemplate: String,
    val sectionVoting: String,
    val sectionDayOutcome: String,
    val nobodyEliminated: String,
    /** "Eliminated %1$s" — %1$s nominative, %2$s accusative, always both, in that order; English
     * reads %1$s, Russian's own copy reads %2$s (every form is passed, the locale picks). */
    val eliminatedTemplate: String,
    /** "Eliminated: %1$s" — the nominal fallback for a nicknamed seat with no accusative. */
    val eliminatedNominalTemplate: String,
    val cityRefusedVote: String,
    /** "for the refusal — %1$s" — %1$s is [votesText]'s own count phrase. */
    val refusalVotesTemplate: String,
    /** "round %1$d: %2$s" — %2$s is the joined per-seat vote counts, or [noHandsRaised]. */
    val roundTemplate: String,
    val noHandsRaised: String,
    /** "%1$s — %2$s" — a candidate's name and [votesText]'s count, dash-joined. */
    val seatVotesTemplate: String,
    val raisedAll: String,
    val didNotRaiseAll: String,
    val firstDayNoVoteNote: String,
    val noVoteNote: String,
    /** "3 votes" — one `<plurals>` resource with `%d`. */
    val voteCount: (Int) -> String,
    /** `common/SeatNames.kt`'s own fallback for a seat with no known name, borrowed back so
     * `gameCard()` can build one without a composition of its own. */
    val seatUnnamedTemplate: String,
    /** The same reasons as they read after "Name · ": a key of their own per language. */
    val foulReasonMidLabels: Map<FoulReason, String>,
)

@Composable
fun archiveWords(): ArchiveWords {
    // Resources.getQuantityString needs a Context the plain functions above do not have;
    // grabbed once here and closed over, the same shape
    // club/ClubText.kt's clubWords() already draws.
    // `countingResources()`, not `LocalContext.current.resources`: `getQuantityText` picks
    // the `<item quantity="…">` by the configuration's own locale, which on a phone matching
    // neither pack is a language none of these words is written in (common/ResourceLanguage.kt).
    val resources = countingResources()
    return ArchiveWords(
        locale = resourceLocale(),
        title = stringResource(R.string.archive_title),
        openCardLabel = stringResource(R.string.archive_open_card_label),
        emptyTitle = stringResource(R.string.archive_empty_title),
        emptyHint = stringResource(R.string.archive_empty_hint),
        deleteAction = stringResource(R.string.archive_delete_action),
        resumeAction = stringResource(R.string.archive_resume_action),
        cancelAction = stringResource(R.string.archive_cancel_action),
        interruptedTemplate = stringResource(R.string.archive_interrupted_template),
        recordedNewerBuild = stringResource(R.string.archive_recorded_newer_build),
        recordUnreadable = stringResource(R.string.archive_record_unreadable),
        hintUpdateApp = stringResource(R.string.archive_hint_update_app),
        hintDataIntact = stringResource(R.string.archive_hint_data_intact),
        causeParityTemplate = stringResource(R.string.archive_cause_parity_template),
        causeTableCleared = stringResource(R.string.archive_cause_table_cleared),
        causeLastNeutral = stringResource(R.string.archive_cause_last_neutral),
        causeNoOneAlive = stringResource(R.string.archive_cause_no_one_alive),
        phaseSetup = stringResource(R.string.archive_phase_setup),
        phaseRoleAssignment = stringResource(R.string.archive_phase_role_assignment),
        atNightTemplate = stringResource(R.string.archive_at_night_template),
        nightOrdinals = listOf(
            stringResource(R.string.archive_night_ordinal_1),
            stringResource(R.string.archive_night_ordinal_2),
            stringResource(R.string.archive_night_ordinal_3),
            stringResource(R.string.archive_night_ordinal_4),
            stringResource(R.string.archive_night_ordinal_5),
            stringResource(R.string.archive_night_ordinal_6),
            stringResource(R.string.archive_night_ordinal_7),
            stringResource(R.string.archive_night_ordinal_8),
            stringResource(R.string.archive_night_ordinal_9),
            stringResource(R.string.archive_night_ordinal_10),
        ),
        nightOrdinalOverflowTemplate = stringResource(R.string.archive_night_ordinal_overflow),
        atDayTemplate = stringResource(R.string.archive_at_day_template),
        dayOrdinals = listOf(
            stringResource(R.string.archive_day_ordinal_1),
            stringResource(R.string.archive_day_ordinal_2),
            stringResource(R.string.archive_day_ordinal_3),
            stringResource(R.string.archive_day_ordinal_4),
            stringResource(R.string.archive_day_ordinal_5),
            stringResource(R.string.archive_day_ordinal_6),
            stringResource(R.string.archive_day_ordinal_7),
            stringResource(R.string.archive_day_ordinal_8),
            stringResource(R.string.archive_day_ordinal_9),
            stringResource(R.string.archive_day_ordinal_10),
        ),
        dayOrdinalOverflowTemplate = stringResource(R.string.archive_day_ordinal_overflow),
        phaseFinished = stringResource(R.string.archive_phase_finished),
        deleteTitleUnfinished = stringResource(R.string.archive_delete_title_unfinished),
        deleteTitle = stringResource(R.string.archive_delete_title),
        deleteUnfinishedNote = stringResource(R.string.archive_delete_unfinished_note),
        deleteFinalNote = stringResource(R.string.archive_delete_final_note),
        winnerRed = stringResource(R.string.archive_winner_red),
        winnerBlack = stringResource(R.string.archive_winner_black),
        winnerNeutral = stringResource(R.string.archive_winner_neutral),
        draw = stringResource(R.string.archive_draw),
        markUnfinished = stringResource(R.string.archive_mark_unfinished),
        markUnreadable = stringResource(R.string.archive_mark_unreadable),
        playerCount = { n -> resources.getQuantityString(R.plurals.archive_player_count, n, n) },
        gameCount = { n -> resources.getQuantityString(R.plurals.archive_game_count, n, n) },
        oneUnreadableTemplate = stringResource(R.string.archive_one_unreadable_template),
        unreadableCount = { n -> resources.getQuantityString(R.plurals.archive_unreadable, n, n) },
        seatCount = { n -> resources.getQuantityString(R.plurals.archive_seat_count, n, n) },
        nightCount = { n -> resources.getQuantityString(R.plurals.archive_night_count, n, n) },
        eventCount = { n -> resources.getQuantityString(R.plurals.archive_event_count, n, n) },
        today = stringResource(R.string.archive_today),
        yesterday = stringResource(R.string.archive_yesterday),
        seatLineTemplate = stringResource(R.string.archive_seat_line_template),
        phaseTitleSeating = stringResource(R.string.archive_phase_title_seating),
        phaseTitleIntroNight = stringResource(R.string.archive_phase_title_intro_night),
        phaseTitleNightTemplate = stringResource(R.string.archive_phase_title_night_template),
        sectionClaims = stringResource(R.string.archive_section_claims),
        phaseTitleRemoval = stringResource(R.string.archive_phase_title_removal),
        phaseTitleFoul = stringResource(R.string.archive_phase_title_foul),
        phaseTitleHostRemoved = stringResource(R.string.archive_phase_title_host_removed),
        phaseTitleLeftTable = stringResource(R.string.archive_phase_title_left_table),
        phaseTitleGameFinished = stringResource(R.string.archive_phase_title_game_finished),
        readFailedTemplate = stringResource(R.string.archive_read_failed_template),
        refusalReasonUnknown = refusalReasonUnknown(),
        gameNotFound = stringResource(R.string.archive_game_not_found),
        noWinnerLabel = stringResource(R.string.archive_no_winner_label),
        allRolesSection = stringResource(R.string.archive_all_roles_section),
        leftOffNote = stringResource(R.string.archive_left_off_note),
        dayPhaseTitleTemplate = stringResource(R.string.archive_day_phase_title_template),
        sectionVoting = stringResource(R.string.archive_section_voting),
        sectionDayOutcome = stringResource(R.string.archive_section_day_outcome),
        nobodyEliminated = stringResource(R.string.archive_nobody_eliminated),
        eliminatedTemplate = stringResource(R.string.archive_eliminated_template),
        eliminatedNominalTemplate = stringResource(R.string.archive_eliminated_nominal_template),
        cityRefusedVote = stringResource(R.string.archive_city_refused_vote),
        refusalVotesTemplate = stringResource(R.string.archive_refusal_votes_template),
        roundTemplate = stringResource(R.string.archive_round_template),
        noHandsRaised = stringResource(R.string.archive_no_hands_raised),
        seatVotesTemplate = stringResource(R.string.archive_seat_votes_template),
        raisedAll = stringResource(R.string.archive_raised_all),
        didNotRaiseAll = stringResource(R.string.archive_did_not_raise_all),
        firstDayNoVoteNote = stringResource(R.string.archive_first_day_no_vote_note),
        noVoteNote = stringResource(R.string.archive_no_vote_note),
        voteCount = { n -> resources.getQuantityString(R.plurals.archive_vote_count, n, n) },
        seatUnnamedTemplate = seatUnnamedTemplate(),
        foulReasonMidLabels = FoulReason.entries.associateWith { stringResource(foulReasonMid(it)) },
    )
}

/**
 * The resource holding [reason] as it reads mid-sentence. It lives here, not in `FoulSheet.kt`,
 * because `FoulSheetTest.REASON_DICTIONARY` counts the `R.string.common_foul_reason_*` branches there.
 * A key of its own per language, never the label lowered in code.
 */
private fun foulReasonMid(reason: FoulReason): Int = when (reason) {
    FoulReason.SPOKE_OUT_OF_TURN -> R.string.common_foul_reason_spoke_out_of_turn_mid
    FoulReason.GESTURES -> R.string.common_foul_reason_gestures_mid
    FoulReason.DAYTIME_TOUCH -> R.string.common_foul_reason_daytime_touch_mid
    FoulReason.TABLE_KNOCK -> R.string.common_foul_reason_table_knock_mid
    FoulReason.UNETHICAL -> R.string.common_foul_reason_unethical_mid
    FoulReason.ARGUED_WITH_HOST -> R.string.common_foul_reason_argued_with_host_mid
    FoulReason.PULLED_HAND -> R.string.common_foul_reason_pulled_hand_mid
    FoulReason.VOTE_SIGNALS -> R.string.common_foul_reason_vote_signals_mid
    FoulReason.VOTE_ORDER -> R.string.common_foul_reason_vote_order_mid
    FoulReason.PEEKED -> R.string.common_foul_reason_peeked_mid
    FoulReason.NIGHT_CONTACT -> R.string.common_foul_reason_night_contact_mid
    FoulReason.ABUSE -> R.string.common_foul_reason_abuse_mid
    FoulReason.LEFT_TABLE -> R.string.common_foul_reason_left_table_mid
    FoulReason.OUTSIDE_GAME -> R.string.common_foul_reason_outside_game_mid
}
