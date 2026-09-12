package me.strlnkv.mafia.app.archive

import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.engine.FoulReason

/**
 * `ArchiveWords`, read from `values-ru/strings.xml` by key — the shared fixture
 * `ArchiveDeleteTest`, `GameCardTest`, `ArchiveViewModelTest`, `ArchiveRowTest`,
 * `night/BoardVotesTest` and the root `NicknameTest` all need, since a plain-JVM test has no
 * `Context` to resolve `archiveWords()` with. One object, not six copies of the same
 * ninety-field literal: the same shape `night/NightTestWords.kt`'s `testNightWords` already
 * draws.
 *
 * Task 19, Stage 4, part A: [ArchiveWords.playerCount]/[ArchiveWords.gameCount]/
 * [ArchiveWords.seatCount]/[ArchiveWords.nightCount]/[ArchiveWords.eventCount]/
 * [ArchiveWords.voteCount] are each read a category at a time from a `<plurals>` element
 * ([AppSourceTree.russianPlural]) rather than as three fixed strings —
 * [AppSourceTree.russianQuantity] picks the category for a given count the same way the
 * platform's own rule does.
 */
internal fun testArchiveWords(): ArchiveWords = ArchiveWords(
    locale = AppSourceTree.russianLocale,
    title = AppSourceTree.russianString("archive_title"),
    openCardLabel = AppSourceTree.russianString("archive_open_card_label"),
    emptyTitle = AppSourceTree.russianString("archive_empty_title"),
    emptyHint = AppSourceTree.russianString("archive_empty_hint"),
    deleteAction = AppSourceTree.russianString("archive_delete_action"),
    resumeAction = AppSourceTree.russianString("archive_resume_action"),
    cancelAction = AppSourceTree.russianString("archive_cancel_action"),
    interruptedTemplate = AppSourceTree.russianString("archive_interrupted_template"),
    recordedNewerBuild = AppSourceTree.russianString("archive_recorded_newer_build"),
    recordUnreadable = AppSourceTree.russianString("archive_record_unreadable"),
    hintUpdateApp = AppSourceTree.russianString("archive_hint_update_app"),
    hintDataIntact = AppSourceTree.russianString("archive_hint_data_intact"),
    causeParityTemplate = AppSourceTree.russianString("archive_cause_parity_template"),
    causeTableCleared = AppSourceTree.russianString("archive_cause_table_cleared"),
    causeLastNeutral = AppSourceTree.russianString("archive_cause_last_neutral"),
    causeNoOneAlive = AppSourceTree.russianString("archive_cause_no_one_alive"),
    phaseSetup = AppSourceTree.russianString("archive_phase_setup"),
    phaseRoleAssignment = AppSourceTree.russianString("archive_phase_role_assignment"),
    atNightTemplate = AppSourceTree.russianString("archive_at_night_template"),
    nightOrdinals = listOf(
        AppSourceTree.russianString("archive_night_ordinal_1"),
        AppSourceTree.russianString("archive_night_ordinal_2"),
        AppSourceTree.russianString("archive_night_ordinal_3"),
        AppSourceTree.russianString("archive_night_ordinal_4"),
        AppSourceTree.russianString("archive_night_ordinal_5"),
        AppSourceTree.russianString("archive_night_ordinal_6"),
        AppSourceTree.russianString("archive_night_ordinal_7"),
        AppSourceTree.russianString("archive_night_ordinal_8"),
        AppSourceTree.russianString("archive_night_ordinal_9"),
        AppSourceTree.russianString("archive_night_ordinal_10"),
    ),
    nightOrdinalOverflowTemplate = AppSourceTree.russianString("archive_night_ordinal_overflow"),
    atDayTemplate = AppSourceTree.russianString("archive_at_day_template"),
    dayOrdinals = listOf(
        AppSourceTree.russianString("archive_day_ordinal_1"),
        AppSourceTree.russianString("archive_day_ordinal_2"),
        AppSourceTree.russianString("archive_day_ordinal_3"),
        AppSourceTree.russianString("archive_day_ordinal_4"),
        AppSourceTree.russianString("archive_day_ordinal_5"),
        AppSourceTree.russianString("archive_day_ordinal_6"),
        AppSourceTree.russianString("archive_day_ordinal_7"),
        AppSourceTree.russianString("archive_day_ordinal_8"),
        AppSourceTree.russianString("archive_day_ordinal_9"),
        AppSourceTree.russianString("archive_day_ordinal_10"),
    ),
    dayOrdinalOverflowTemplate = AppSourceTree.russianString("archive_day_ordinal_overflow"),
    phaseFinished = AppSourceTree.russianString("archive_phase_finished"),
    deleteTitleUnfinished = AppSourceTree.russianString("archive_delete_title_unfinished"),
    deleteTitle = AppSourceTree.russianString("archive_delete_title"),
    deleteUnfinishedNote = AppSourceTree.russianString("archive_delete_unfinished_note"),
    deleteFinalNote = AppSourceTree.russianString("archive_delete_final_note"),
    winnerRed = AppSourceTree.russianString("archive_winner_red"),
    winnerBlack = AppSourceTree.russianString("archive_winner_black"),
    winnerNeutral = AppSourceTree.russianString("archive_winner_neutral"),
    draw = AppSourceTree.russianString("archive_draw"),
    markUnfinished = AppSourceTree.russianString("archive_mark_unfinished"),
    markUnreadable = AppSourceTree.russianString("archive_mark_unreadable"),
    playerCount = { n -> AppSourceTree.russianPlural("archive_player_count", AppSourceTree.russianQuantity(n)).format(n) },
    gameCount = { n -> AppSourceTree.russianPlural("archive_game_count", AppSourceTree.russianQuantity(n)).format(n) },
    oneUnreadableTemplate = AppSourceTree.russianString("archive_one_unreadable_template"),
    unreadableCount = { n -> AppSourceTree.russianPlural("archive_unreadable", AppSourceTree.russianQuantity(n)).format(n) },
    seatCount = { n -> AppSourceTree.russianPlural("archive_seat_count", AppSourceTree.russianQuantity(n)).format(n) },
    nightCount = { n -> AppSourceTree.russianPlural("archive_night_count", AppSourceTree.russianQuantity(n)).format(n) },
    eventCount = { n -> AppSourceTree.russianPlural("archive_event_count", AppSourceTree.russianQuantity(n)).format(n) },
    today = AppSourceTree.russianString("archive_today"),
    yesterday = AppSourceTree.russianString("archive_yesterday"),
    seatLineTemplate = AppSourceTree.russianString("archive_seat_line_template"),
    phaseTitleSeating = AppSourceTree.russianString("archive_phase_title_seating"),
    phaseTitleIntroNight = AppSourceTree.russianString("archive_phase_title_intro_night"),
    phaseTitleNightTemplate = AppSourceTree.russianString("archive_phase_title_night_template"),
    sectionClaims = AppSourceTree.russianString("archive_section_claims"),
    phaseTitleRemoval = AppSourceTree.russianString("archive_phase_title_removal"),
    phaseTitleFoul = AppSourceTree.russianString("archive_phase_title_foul"),
    phaseTitleHostRemoved = AppSourceTree.russianString("archive_phase_title_host_removed"),
    phaseTitleLeftTable = AppSourceTree.russianString("archive_phase_title_left_table"),
    phaseTitleGameFinished = AppSourceTree.russianString("archive_phase_title_game_finished"),
    readFailedTemplate = AppSourceTree.russianString("archive_read_failed_template"),
    refusalReasonUnknown = AppSourceTree.russianString("common_refusal_reason_unknown"),
    gameNotFound = AppSourceTree.russianString("archive_game_not_found"),
    noWinnerLabel = AppSourceTree.russianString("archive_no_winner_label"),
    allRolesSection = AppSourceTree.russianString("archive_all_roles_section"),
    leftOffNote = AppSourceTree.russianString("archive_left_off_note"),
    dayPhaseTitleTemplate = AppSourceTree.russianString("archive_day_phase_title_template"),
    sectionVoting = AppSourceTree.russianString("archive_section_voting"),
    sectionDayOutcome = AppSourceTree.russianString("archive_section_day_outcome"),
    nobodyEliminated = AppSourceTree.russianString("archive_nobody_eliminated"),
    eliminatedTemplate = AppSourceTree.russianString("archive_eliminated_template"),
    eliminatedNominalTemplate = AppSourceTree.russianString("archive_eliminated_nominal_template"),
    cityRefusedVote = AppSourceTree.russianString("archive_city_refused_vote"),
    refusalVotesTemplate = AppSourceTree.russianString("archive_refusal_votes_template"),
    roundTemplate = AppSourceTree.russianString("archive_round_template"),
    noHandsRaised = AppSourceTree.russianString("archive_no_hands_raised"),
    seatVotesTemplate = AppSourceTree.russianString("archive_seat_votes_template"),
    raisedAll = AppSourceTree.russianString("archive_raised_all"),
    didNotRaiseAll = AppSourceTree.russianString("archive_did_not_raise_all"),
    firstDayNoVoteNote = AppSourceTree.russianString("archive_first_day_no_vote_note"),
    noVoteNote = AppSourceTree.russianString("archive_no_vote_note"),
    voteCount = { n -> AppSourceTree.russianPlural("archive_vote_count", AppSourceTree.russianQuantity(n)).format(n) },
    seatUnnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
    foulReasonLabels = FoulReason.entries.associateWith {
        AppSourceTree.russianString("common_foul_reason_${it.name.lowercase()}")
    },
)
