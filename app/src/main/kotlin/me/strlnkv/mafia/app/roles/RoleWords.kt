package me.strlnkv.mafia.app.roles

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.refusalReasonUnknown

/**
 * Every word `RoleDraft.kt`, `RoleEditorViewModel.kt`, `RoleEditorScreen.kt` and
 * `RoleListScreen.kt` need, resolved once — Task 19, Stage 3. One object rather than several:
 * `RoleDraft.problem`/`consequenceOf`/`nightChain` and `RoleListScreen`'s `actionLabel`/
 * `passiveLabel`/`describe` are plain functions with no `Context` of their own,
 * `RoleEditorViewModel` has none either, and both screens read the same words the plain
 * functions do — the same shape `ArchiveWords` already draws for one package with a view
 * model and several plain functions.
 *
 * A field keeps its `%1$s`/`%1$d` placeholder unresolved where the value is not known until
 * a role or a draft is at hand — a role's own name, a count, an enum's own name for the one
 * fallback line that is not meant to be read aloud — and `String.format` fills it at the call
 * site, the same text `stringResource(id, ...)` would have produced.
 */
data class RoleWords(
    // ── RoleListScreen.kt: chrome ────────────────────────────────────────────────
    val title: String,
    val customSection: String,
    val builtinSection: String,
    /** "Hidden · %1$d" */
    val hiddenSectionTemplate: String,
    val createAction: String,
    val emptyCustomNote: String,
    /** Accessibility label for tapping a row open. */
    val editLabel: String,
    /** "What the role does: %1$s" */
    val explainLabelTemplate: String,
    val revertAction: String,
    /** "Delete role: %1$s" */
    val deleteLabelTemplate: String,
    /** "Hide role: %1$s" */
    val hideLabelTemplate: String,
    /** "Restore role: %1$s" */
    val showLabelTemplate: String,
    /** The idle reason line under a custom role whose id a built-in role already holds. */
    val idleReasonTemplate: String,
    val changedMarker: String,
    // ── RoleListScreen.kt: actionLabel/passiveLabel/describe's own words ────────
    val actionBlock: String,
    val actionCheck: String,
    val actionProtectNight: String,
    val actionProtectVote: String,
    val actionAttack: String,
    val passiveSurvives: String,
    val passiveImmuneBlock: String,
    /** "a check will show %1$s" — %1$s is [me.strlnkv.mafia.app.common.factionVerdict]'s word. */
    val passiveShowsTemplate: String,
    val passiveDoubleVote: String,
    val hiddenNote: String,
    val briefTonightLabel: String,
    val briefExtraLabel: String,
    val briefKnowLabel: String,
    val deleteDialogTitle: String,
    val deleteDialogWarning: String,
    val deleteConfirmAction: String,
    // ── RoleEditorScreen.kt ───────────────────────────────────────────────────────
    val editorTitleNew: String,
    val editorTitleExisting: String,
    val nameFieldLabel: String,
    val idFieldLabel: String,
    val idHintBuiltin: String,
    val idHintCustom: String,
    val passiveFieldLabel: String,
    /** "none" — the feminine field's empty placeholder and the passive field's empty option,
     * borrowed back rather than declared twice: both say the same "there is nothing here". */
    val none: String,
    val addAbilityFirst: String,
    val addAbilitySecond: String,
    val abilityLimitNote: String,
    val duplicateAction: String,
    val formCancelAction: String,
    val saveAction: String,
    val feminineHint: String,
    /** "Ability %1$d" */
    val abilityNumberTemplate: String,
    val removeAction: String,
    val actionFieldLabel: String,
    val revealsFieldLabel: String,
    val revealsFaction: String,
    val revealsExactRole: String,
    val targetFieldLabel: String,
    val targetAnyAlive: String,
    val targetNotSelf: String,
    val targetNotSameAsLastNight: String,
    val cadenceFieldLabel: String,
    val actorFieldLabel: String,
    val actorSolo: String,
    val actorFaction: String,
    val factionFieldLabel: String,
    /** "Select: %1$s" — the collapsed [Choices] row's own click label. */
    val choiceSelectLabelTemplate: String,
    val choiceUnselected: String,
    val wakeOrderLabel: String,
    /** "after: %1$s" */
    val wakeAfterTemplate: String,
    /** "before: %1$s" */
    val wakeBeforeTemplate: String,
    val wakeFirstNote: String,
    // ── RoleDraft.kt: problem/consequenceOf/nightChain ───────────────────────────
    val problemBlankName: String,
    val problemBlankId: String,
    /** "The service name %1$s is taken by a built-in role" — %1$s is the id itself
     * (Task 19, Stage 5, part B); ru is verbatim what a Russian phone showed before this
     * fault had a field of its own, RoleEditorViewModel.kt's old `:data` refusal. */
    val problemIdTakenTemplate: String,
    val problemCheckWithoutReveals: String,
    val problemRoleMatchWithoutSeeks: String,
    val problemSeeksWithoutRoleMatch: String,
    val problemCollectiveOncePerGame: String,
    val problemCollectiveRepeatRule: String,
    /** "The role is broken: %1$s" — not meant to be read aloud (see `RoleDraft.wordFor`'s KDoc):
     * %1$s is [me.strlnkv.mafia.engine.RoleProblem]'s own `toString()`, an English identifier
     * in every locale. */
    val problemBrokenTemplate: String,
    val consequenceBlock: String,
    val consequenceCheck: String,
    val consequenceProtectNight: String,
    val consequenceProtectVote: String,
    val consequenceAttack: String,
    val stageBlock: String,
    val stageCheck: String,
    val stageProtect: String,
    val stageAttack: String,
    // ── RoleEditorViewModel.kt ────────────────────────────────────────────────────
    /** "Could not save the role: %1$s" — %1$s is the `:data` refusal `RoleEditorViewModel`
     * did not anticipate, whole and untranslated (Task 19, Stage 5, part B). */
    val roleSaveFailedTemplate: String,
    /** What [roleSaveFailedTemplate] falls back to when the caught exception's own `message`
     * is `null` (Stage 5, part B, tester's second round) — borrowed back from
     * `common/Refusal.kt`, the same total fallback every other display site of the family
     * reads (`ArchitectureTest.kt`: a word lives where it was first written). */
    val refusalReasonUnknown: String,
    val revertHint: String,
    val editOrCopyHint: String,
    /** "%1$s is a built-in role and cannot be deleted. %2$s" — %1$s is the role's own name
     * (the host's data, in whatever language he typed or the catalogue shipped), %2$s is
     * [revertHint] or [editOrCopyHint]. */
    val builtInDeleteRefusalTemplate: String,
)

@Composable
fun roleWords(): RoleWords = RoleWords(
    title = stringResource(R.string.roles_title),
    customSection = stringResource(R.string.roles_custom_section),
    builtinSection = stringResource(R.string.roles_builtin_section),
    hiddenSectionTemplate = stringResource(R.string.roles_hidden_section_template),
    createAction = stringResource(R.string.roles_create_action),
    emptyCustomNote = stringResource(R.string.roles_empty_custom_note),
    editLabel = stringResource(R.string.roles_edit_label),
    explainLabelTemplate = stringResource(R.string.roles_explain_label_template),
    revertAction = stringResource(R.string.roles_revert_action),
    deleteLabelTemplate = stringResource(R.string.roles_delete_label_template),
    hideLabelTemplate = stringResource(R.string.roles_hide_label_template),
    showLabelTemplate = stringResource(R.string.roles_show_label_template),
    idleReasonTemplate = stringResource(R.string.roles_idle_reason_template),
    changedMarker = stringResource(R.string.roles_changed_marker),
    actionBlock = stringResource(R.string.roles_action_block),
    actionCheck = stringResource(R.string.roles_action_check),
    actionProtectNight = stringResource(R.string.roles_action_protect_night),
    actionProtectVote = stringResource(R.string.roles_action_protect_vote),
    actionAttack = stringResource(R.string.roles_action_attack),
    passiveSurvives = stringResource(R.string.roles_passive_survives),
    passiveImmuneBlock = stringResource(R.string.roles_passive_immune_block),
    passiveShowsTemplate = stringResource(R.string.roles_passive_shows_template),
    passiveDoubleVote = stringResource(R.string.roles_passive_double_vote),
    hiddenNote = stringResource(R.string.roles_hidden_note),
    briefTonightLabel = stringResource(R.string.roles_brief_tonight_label),
    briefExtraLabel = stringResource(R.string.roles_brief_extra_label),
    briefKnowLabel = stringResource(R.string.roles_brief_know_label),
    deleteDialogTitle = stringResource(R.string.roles_delete_dialog_title),
    deleteDialogWarning = stringResource(R.string.roles_delete_dialog_warning),
    deleteConfirmAction = stringResource(R.string.roles_delete_confirm_action),
    editorTitleNew = stringResource(R.string.roles_editor_title_new),
    editorTitleExisting = stringResource(R.string.roles_editor_title_existing),
    nameFieldLabel = stringResource(R.string.roles_name_field_label),
    idFieldLabel = stringResource(R.string.roles_id_field_label),
    idHintBuiltin = stringResource(R.string.roles_id_hint_builtin),
    idHintCustom = stringResource(R.string.roles_id_hint_custom),
    passiveFieldLabel = stringResource(R.string.roles_passive_field_label),
    none = stringResource(R.string.roles_none),
    addAbilityFirst = stringResource(R.string.roles_add_ability_first),
    addAbilitySecond = stringResource(R.string.roles_add_ability_second),
    abilityLimitNote = stringResource(R.string.roles_ability_limit_note),
    duplicateAction = stringResource(R.string.roles_duplicate_action),
    formCancelAction = stringResource(R.string.roles_form_cancel_action),
    saveAction = stringResource(R.string.roles_save_action),
    feminineHint = stringResource(R.string.roles_feminine_hint),
    abilityNumberTemplate = stringResource(R.string.roles_ability_number_template),
    removeAction = stringResource(R.string.roles_remove_action),
    actionFieldLabel = stringResource(R.string.roles_action_field_label),
    revealsFieldLabel = stringResource(R.string.roles_reveals_field_label),
    revealsFaction = stringResource(R.string.roles_reveals_faction),
    revealsExactRole = stringResource(R.string.roles_reveals_exact_role),
    targetFieldLabel = stringResource(R.string.roles_target_field_label),
    targetAnyAlive = stringResource(R.string.roles_target_any_alive),
    targetNotSelf = stringResource(R.string.roles_target_not_self),
    targetNotSameAsLastNight = stringResource(R.string.roles_target_not_same_as_last_night),
    cadenceFieldLabel = stringResource(R.string.roles_cadence_field_label),
    actorFieldLabel = stringResource(R.string.roles_actor_field_label),
    actorSolo = stringResource(R.string.roles_actor_solo),
    actorFaction = stringResource(R.string.roles_actor_faction),
    factionFieldLabel = stringResource(R.string.roles_faction_field_label),
    choiceSelectLabelTemplate = stringResource(R.string.roles_choice_select_label_template),
    choiceUnselected = stringResource(R.string.roles_choice_unselected),
    wakeOrderLabel = stringResource(R.string.roles_wake_order_label),
    wakeAfterTemplate = stringResource(R.string.roles_wake_after_template),
    wakeBeforeTemplate = stringResource(R.string.roles_wake_before_template),
    wakeFirstNote = stringResource(R.string.roles_wake_first_note),
    problemBlankName = stringResource(R.string.roles_problem_blank_name),
    problemBlankId = stringResource(R.string.roles_problem_blank_id),
    problemIdTakenTemplate = stringResource(R.string.roles_problem_id_taken_template),
    problemCheckWithoutReveals = stringResource(R.string.roles_problem_check_without_reveals),
    problemRoleMatchWithoutSeeks = stringResource(R.string.roles_problem_role_match_without_seeks),
    problemSeeksWithoutRoleMatch = stringResource(R.string.roles_problem_seeks_without_role_match),
    problemCollectiveOncePerGame = stringResource(R.string.roles_problem_collective_once_per_game),
    problemCollectiveRepeatRule = stringResource(R.string.roles_problem_collective_repeat_rule),
    problemBrokenTemplate = stringResource(R.string.roles_problem_broken_template),
    consequenceBlock = stringResource(R.string.roles_consequence_block),
    consequenceCheck = stringResource(R.string.roles_consequence_check),
    consequenceProtectNight = stringResource(R.string.roles_consequence_protect_night),
    consequenceProtectVote = stringResource(R.string.roles_consequence_protect_vote),
    consequenceAttack = stringResource(R.string.roles_consequence_attack),
    stageBlock = stringResource(R.string.roles_stage_block),
    stageCheck = stringResource(R.string.roles_stage_check),
    stageProtect = stringResource(R.string.roles_stage_protect),
    stageAttack = stringResource(R.string.roles_stage_attack),
    roleSaveFailedTemplate = stringResource(R.string.roles_save_failed_template),
    refusalReasonUnknown = refusalReasonUnknown(),
    revertHint = stringResource(R.string.roles_revert_hint),
    editOrCopyHint = stringResource(R.string.roles_edit_or_copy_hint),
    builtInDeleteRefusalTemplate = stringResource(R.string.roles_builtin_delete_refusal_template),
)
