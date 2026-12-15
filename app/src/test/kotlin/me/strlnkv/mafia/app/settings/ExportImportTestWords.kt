package me.strlnkv.mafia.app.settings

import me.strlnkv.mafia.app.AppSourceTree

/**
 * [ExportImportWords] built from the string pack itself, one language at a time — the shape
 * `archive/ArchiveTestWords.kt`'s `testArchiveWords` already draws for `ArchiveWords`.
 *
 * It lives in its own file because two checks now need it — `ExportImportWordsTest`, which was
 * where it was first written, and `ImportProblemCapTest` — and twenty fields resolved by key are
 * exactly the duplicate named in «What makes a check»: all copies correct, all copies drifting the moment a
 * field is added, with the first missed copy staying green while looking at the wrong words.
 *
 * [words] resolves a `<string>` and [plural] a `<plurals>` item already agreeing with its count,
 * so the caller below names the language once and nothing here knows which one it got.
 */
internal fun testExportImportWords(
    words: (String) -> String,
    plural: (String, Int) -> String,
): ExportImportWords = ExportImportWords(
    exportWriteFailed = words("settings_export_write_failed"),
    exportSuccess = { n -> plural("settings_export_success", n) },
    exportFailedTemplate = words("settings_export_failed_template"),
    exportGenericFailure = words("settings_export_generic_failure"),
    importReadFailed = words("settings_import_read_failed"),
    importFailedTemplate = words("settings_import_failed_template"),
    importHiddenRolesFailed = words("settings_import_hidden_roles_failed"),
    importCorrupted = words("settings_import_corrupted"),
    importValueBlank = words("settings_import_value_blank"),
    importAdded = { n -> plural("settings_import_added", n) },
    importGenericFailure = words("settings_import_generic_failure"),
    importUnreadableTemplate = words("settings_import_unreadable_template"),
    importNewerVersionTemplate = words("settings_import_newer_version_template"),
    importDuplicateIdTemplate = words("settings_import_duplicate_id_template"),
    importUnknownGenderTemplate = words("settings_import_unknown_gender_template"),
    importBrokenGameTemplate = words("settings_import_broken_game_template"),
    importBrokenRoleTemplate = words("settings_import_broken_role_template"),
    importNothingToRestore = words("settings_import_empty"),
    importWouldEraseGames = { n -> plural("settings_import_would_erase_games", n) },
    importWouldErasePlayers = { n -> plural("settings_import_would_erase_players", n) },
    importWouldEraseRoles = { n -> plural("settings_import_would_erase_roles", n) },
    importDuplicateKindPlayer = words("settings_import_duplicate_kind_player"),
    importDuplicateKindGame = words("settings_import_duplicate_kind_game"),
    importDuplicateKindRole = words("settings_import_duplicate_kind_role"),
)

/** The words a Russian phone resolves — `values-ru/`, read by key. */
internal fun russianExportImportWords(): ExportImportWords = testExportImportWords(
    words = AppSourceTree::russianString,
    plural = { key, n -> AppSourceTree.russianPlural(key, AppSourceTree.russianQuantity(n)).format(n) },
)

/** The words every other phone resolves — the default pack, `values/`. */
internal fun englishExportImportWords(): ExportImportWords = testExportImportWords(
    words = AppSourceTree::englishString,
    plural = { key, n -> AppSourceTree.englishPlural(key, AppSourceTree.englishQuantity(n)).format(n) },
)
