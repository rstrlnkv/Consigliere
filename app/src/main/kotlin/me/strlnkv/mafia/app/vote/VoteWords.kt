package me.strlnkv.mafia.app.vote

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.countingResources
import me.strlnkv.mafia.engine.Faction

/**
 * Every word [VoteRhythm] and `VoteScreen.kt` need, resolved once — Task 19, Stage 3.
 *
 * One object rather than two: `VoteRhythm`'s functions build the strings the layout measures,
 * `VoteScreen.kt` draws them and adds the words it owns outright (buttons, dialogs, the seat
 * card), and both are read together at every call site below. Splitting them would mean
 * threading two parameters everywhere one already goes.
 *
 * A field keeps its `%1$s`/`%1$d` placeholder unresolved where the value is not known until
 * the host acts — a seat number, a count, a name — and a plain `String.format` fills it at the
 * call site, the same text `stringResource(id, ...)` would have produced.
 */
data class VoteWords(
    // ── Лента кругов ─────────────────────────────────────────────────────────
    val roundOne: String,
    val runoff: String,
    val raiseAll: String,
    // ── Заголовок круга ──────────────────────────────────────────────────────
    val voting: String,
    /** "Runoff · %1$d standing." */
    val runoffTitleTemplate: String,
    // ── Строка счёта ─────────────────────────────────────────────────────────
    /** "cast %1$s" */
    val scoreCastTemplate: String,
    /** "alive %1$s" */
    val scoreAliveTemplate: String,
    /** "silent %1$s" */
    val scoreNotVotedTemplate: String,
    // ── Вопрос круга ─────────────────────────────────────────────────────────
    val question: String,
    // ── Строка отданных голосов ──────────────────────────────────────────────
    /** "Cast %1$s of %2$s" */
    val castLineTemplate: String,
    /** "3 hands" — the whole "count + word" phrase, one `<plurals>` resource with `%d`
     * (Task 19, Stage 4, part B). */
    val handsCount: (Int) -> String,
    // ── Строка предупреждения круга ──────────────────────────────────────────
    /** "The city did not decline to vote: %1$s of %2$s to skip, %3$s needed." */
    val missedSkipTemplate: String,
    // ── Лист выбора голосующих ───────────────────────────────────────────────
    /** "Who votes for %1$s" */
    val voterPickerTitleTemplate: String,
    /** "Who votes — candidate %1$s" */
    val voterPickerTitleNominalTemplate: String,
    val markAllHandsHint: String,
    /** "Done · %1$s" */
    val confirmCountTemplate: String,
    // ── Отказ города голосовать ──────────────────────────────────────────────
    /** "to skip %1$s · alive %2$s · needed %3$s" */
    val skipScoreTemplate: String,
    val skipRule: String,
    val skipQuestionTitle: String,
    /** "Finish · %1$s" */
    val finishRoundCountTemplate: String,
    // ── Ряд дня ───────────────────────────────────────────────────────────────
    /** "Day %1$s · voting" */
    val dayLineTemplate: String,
    // ── Кнопки круга и листов ────────────────────────────────────────────────
    val finishRound: String,
    val declineToVote: String,
    val cancel: String,
    val done: String,
    // ── Отказ по системному масштабу ─────────────────────────────────────────
    val scaleRefusalTitle: String,
    val scaleRefusalFallback: String,
    /** Names the pinned title slot in [me.strlnkv.mafia.app.common.gameSlotRefusal]'s report. */
    val scaleRefusalTitleSlotName: String,
    /** Names the pinned seat-tile slot in the same report. */
    val scaleRefusalSeatTileName: String,
    // ── Вопрос о повторном равенстве ─────────────────────────────────────────
    val tieAgainTitle: String,
    val yes: String,
    val no: String,
    // ── Исход круга ───────────────────────────────────────────────────────────
    val next: String,
    /**
     * The bare conjunction — "и"/"and" — joining a list of names, **without** the spaces
     * around it: aapt2 trims unquoted leading/trailing whitespace off a plain string
     * resource (the defect already sitting in `common/AbilityText.kt`'s
     * `ability_and_conjunction`, Open). The call spaces it itself: `" ${words.andConjunction} "`.
     */
    val andConjunction: String,
    /** "The city raises everyone: %1$s?" */
    val raiseAllQuestionTemplate: String,
    val skippedTitle: String,
    /** "%1$s leaves" */
    val leavesSingularTemplate: String,
    /** "%1$s leave" */
    val leavesPluralTemplate: String,
    val nobodyRaisedHands: String,
    val tieUnresolvedTitle: String,
    /** "Protected: %1$s" */
    val protectedTemplate: String,
    /** "to skip %1$s of %2$s · the day is closed, nobody leaves" */
    val skippedAsideTemplate: String,
    val asideProtected: String,
    val asideNobodyVoted: String,
    val asideTieUnresolved: String,
    // ── Карточка места ────────────────────────────────────────────────────────
    val closeSeatCard: String,
    val roleNotAssigned: String,
    val giveFoul: String,
    /**
     * Фракция классифицирующим словом в форме, которую просит **эта** фраза — строчными
     * в русском, с заглавной посреди предложения в английском. Не [me.strlnkv.mafia.app.
     * common.factionLabel]: тот словарь общий на три ещё не переехавших экрана (archive,
     * roles, night), и одно исправление регистра под них молча заставило бы менять форму
     * там, где никто ничего не просил. Слово впервые понадобилось в этой форме здесь —
     * значит, здесь оно и живёт.
     */
    val factionRed: String,
    val factionBlack: String,
    val factionNeutral: String,
    // ── Счётчик рук ───────────────────────────────────────────────────────────
    val handsRaisedHint: String,
)

@Composable
fun voteWords(): VoteWords {
    // Resources.getQuantityString needs a Context the plain functions in VoteRhythm.kt do not
    // have; grabbed once here and closed over (Task 19, Stage 4, part B), the same shape
    // archive/ArchiveWords.kt's archiveWords() already draws.
    // `countingResources()`, not `LocalContext.current.resources`: `getQuantityText` picks
    // the `<item quantity="…">` by the configuration's own locale, which on a phone matching
    // neither pack is a language none of these words is written in (common/ResourceLanguage.kt).
    val resources = countingResources()
    return VoteWords(
        roundOne = stringResource(R.string.vote_round_one),
        runoff = stringResource(R.string.vote_runoff),
        raiseAll = stringResource(R.string.vote_raise_all),
        voting = stringResource(R.string.vote_voting),
        runoffTitleTemplate = stringResource(R.string.vote_runoff_title_template),
        scoreCastTemplate = stringResource(R.string.vote_score_cast_template),
        scoreAliveTemplate = stringResource(R.string.vote_score_alive_template),
        scoreNotVotedTemplate = stringResource(R.string.vote_score_not_voted_template),
        question = stringResource(R.string.vote_question),
        castLineTemplate = stringResource(R.string.vote_cast_line_template),
        handsCount = { n -> resources.getQuantityString(R.plurals.vote_hands_count, n, n) },
        missedSkipTemplate = stringResource(R.string.vote_missed_skip_template),
        voterPickerTitleTemplate = stringResource(R.string.vote_voter_picker_title_template),
        voterPickerTitleNominalTemplate = stringResource(R.string.vote_voter_picker_title_nominal_template),
        markAllHandsHint = stringResource(R.string.vote_mark_all_hands_hint),
        confirmCountTemplate = stringResource(R.string.vote_confirm_count_template),
        skipScoreTemplate = stringResource(R.string.vote_skip_score_template),
        skipRule = stringResource(R.string.vote_skip_rule),
        skipQuestionTitle = stringResource(R.string.vote_skip_question_title),
        finishRoundCountTemplate = stringResource(R.string.vote_finish_round_count_template),
        dayLineTemplate = stringResource(R.string.vote_day_line_template),
        finishRound = stringResource(R.string.vote_finish_round),
        declineToVote = stringResource(R.string.vote_decline_to_vote),
        cancel = stringResource(R.string.vote_cancel),
        done = stringResource(R.string.vote_done),
        scaleRefusalTitle = stringResource(R.string.vote_scale_refusal_title),
        scaleRefusalFallback = stringResource(R.string.vote_scale_refusal_fallback),
        scaleRefusalTitleSlotName = stringResource(R.string.vote_scale_refusal_title_slot_name),
        scaleRefusalSeatTileName = stringResource(R.string.vote_scale_refusal_seat_tile_name),
        tieAgainTitle = stringResource(R.string.vote_tie_again_title),
        yes = stringResource(R.string.vote_yes),
        no = stringResource(R.string.vote_no),
        next = stringResource(R.string.vote_next),
        andConjunction = stringResource(R.string.vote_and_conjunction),
        raiseAllQuestionTemplate = stringResource(R.string.vote_raise_all_question_template),
        skippedTitle = stringResource(R.string.vote_skipped_title),
        leavesSingularTemplate = stringResource(R.string.vote_leaves_singular_template),
        leavesPluralTemplate = stringResource(R.string.vote_leaves_plural_template),
        nobodyRaisedHands = stringResource(R.string.vote_nobody_raised_hands),
        tieUnresolvedTitle = stringResource(R.string.vote_tie_unresolved_title),
        protectedTemplate = stringResource(R.string.vote_protected_template),
        skippedAsideTemplate = stringResource(R.string.vote_skipped_aside_template),
        asideProtected = stringResource(R.string.vote_aside_protected),
        asideNobodyVoted = stringResource(R.string.vote_aside_nobody_voted),
        asideTieUnresolved = stringResource(R.string.vote_aside_tie_unresolved),
        closeSeatCard = stringResource(R.string.vote_close_seat_card),
        roleNotAssigned = stringResource(R.string.vote_role_not_assigned),
        giveFoul = stringResource(R.string.vote_give_foul),
        factionRed = stringResource(R.string.vote_faction_red),
        factionBlack = stringResource(R.string.vote_faction_black),
        factionNeutral = stringResource(R.string.vote_faction_neutral),
        handsRaisedHint = stringResource(R.string.vote_hands_raised_hint),
    )
}

/**
 * The faction word for [VoteWords.factionRed]/[VoteWords.factionBlack]/[VoteWords.factionNeutral]
 * — the form the seat card's own sentence needs, not [me.strlnkv.mafia.app.common.factionLabel]'s.
 */
fun voteFactionWord(faction: Faction, words: VoteWords): String = when (faction) {
    Faction.RED -> words.factionRed
    Faction.BLACK -> words.factionBlack
    Faction.NEUTRAL -> words.factionNeutral
}
