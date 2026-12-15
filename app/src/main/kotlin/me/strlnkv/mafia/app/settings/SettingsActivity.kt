package me.strlnkv.mafia.app.settings

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.DebugDoor
import me.strlnkv.mafia.app.common.REASON_LENGTH_CAP
import me.strlnkv.mafia.app.common.countingResources
import me.strlnkv.mafia.app.common.reasonOf
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.MafiaWindowFrame
import me.strlnkv.mafia.app.common.applyMafiaWindow
import me.strlnkv.mafia.app.theme.MafiaTheme
import me.strlnkv.mafia.data.DataImport
import me.strlnkv.mafia.data.MafiaData

/**
 * Words the export/import result callbacks below need.
 *
 * Resolved once by the composable, not by `context.getString` inside the callback itself:
 * `LocalContext.current` read from a launcher callback is not configuration-aware (lint's
 * `LocalContextGetResourceValueCall`), because the callback can run long after the composition
 * that captured `context` — the file's picked, the read finishes, and the configuration the
 * host is holding the phone in by then may not be the one composition saw. `String.format`
 * fills the two templates' placeholders at the call site, the same split `VoteWords`/`ArchiveWords`
 * already draw for a value not known until the callback runs.
 *
 * `internal`, not `private`: `ExportImportWordsTest` needs the type to build a fixture from
 * `values-ru/` by key, the same shape `archive/ArchiveTestWords.kt`'s `testArchiveWords`
 * already draws for `ArchiveWords`.
 */
internal data class ExportImportWords(
    val exportWriteFailed: String,
    /** "Exported: %d characters" — already agreeing with the count it is given, the noun in
     * Russian's own copy. */
    val exportSuccess: (Int) -> String,
    val exportFailedTemplate: String,
    val exportGenericFailure: String,
    val importReadFailed: String,
    val importFailedTemplate: String,
    val importHiddenRolesFailed: String,
    val importCorrupted: String,
    /**
     * [cappedForDisplay]'s own fallback for a value the file's author left blank — empty or
     * whitespace only: the same hole
     * [me.strlnkv.mafia.app.common.reasonOf] already closes for a caught [Throwable]'s message,
     * closed here for every other value that passes through [cappedForDisplay] instead.
     */
    val importValueBlank: String,
    /** "Added %d records" — already agreeing with the count it is given, the verb as well as
     * the noun in Russian's own copy: settings_record, the word-only <plurals> this one
     * absorbed, could not say the verb changes too. */
    val importAdded: (Int) -> String,
    val importGenericFailure: String,
    /**
     * The eight [DataImport.ImportProblem] shapes, one localized template each — see
     * [importProblemText]. [DataImport.ImportProblem.Unreadable], `.BrokenGame` and `.BrokenRole`
     * carry a [Throwable] and never a `String`: `:data`
     * stopped gluing a sentence out of a caught message, so the sentence is built here, through
     * [reasonOf], and nowhere else. [DataImport.ImportProblem.UnknownGender] carries no
     * [Throwable] at all: the gender value the file named is data,
     * not a caught failure, so it reaches text through [cappedForDisplay] like every other plain
     * field of the file. [DataImport.ImportProblem.NothingToRestore] takes no template at all —
     * it carries no field to format, so [importNothingToRestore] is a plain sentence.
     */
    val importUnreadableTemplate: String,
    val importNewerVersionTemplate: String,
    val importDuplicateIdTemplate: String,
    val importUnknownGenderTemplate: String,
    val importBrokenGameTemplate: String,
    val importBrokenRoleTemplate: String,
    /** [DataImport.ImportProblem.NothingToRestore]'s whole sentence — no `%`, nothing to fill. */
    val importNothingToRestore: String,
    /**
     * [DataImport.ImportProblem.WouldOnlyErase]'s sentence, one per [DataImport.RowKind] —
     * `(Int) -> String` because the phone's own count agrees with its own numeral, the shape
     * [importAdded] already reads (form `(n) -> resources.getQuantityString(…, n, n)`).
     */
    val importWouldEraseGames: (Int) -> String,
    val importWouldErasePlayers: (Int) -> String,
    val importWouldEraseRoles: (Int) -> String,
    /**
     * The noun [importDuplicateIdTemplate]'s first slot takes, one per
     * [DataImport.RowKind] constant, resolved here rather than named by the constant
     * itself — the word is `:app`'s own
     * visible text, and `RowKind.PLAYER.name` is an English identifier, not a sentence.
     */
    val importDuplicateKindPlayer: String,
    val importDuplicateKindGame: String,
    val importDuplicateKindRole: String,
)

@Composable
private fun exportImportWords(): ExportImportWords {
    // Resources.getQuantityString needs a Context this composable's own callbacks do not have
    // (LocalContextGetResourceValueCall) — grabbed once here and closed over, the same way
    // the rest of this class reads Context.
    // `countingResources()`, not `LocalContext.current.resources`: `getQuantityText` picks
    // the `<item quantity="…">` by the configuration's own locale, which on a phone matching
    // neither pack is a language none of these words is written in (common/ResourceLanguage.kt).
    val resources = countingResources()
    return ExportImportWords(
        exportWriteFailed = stringResource(R.string.settings_export_write_failed),
        exportSuccess = { n -> resources.getQuantityString(R.plurals.settings_export_success, n, n) },
        exportFailedTemplate = stringResource(R.string.settings_export_failed_template),
        exportGenericFailure = stringResource(R.string.settings_export_generic_failure),
        importReadFailed = stringResource(R.string.settings_import_read_failed),
        importFailedTemplate = stringResource(R.string.settings_import_failed_template),
        importHiddenRolesFailed = stringResource(R.string.settings_import_hidden_roles_failed),
        importCorrupted = stringResource(R.string.settings_import_corrupted),
        importValueBlank = stringResource(R.string.settings_import_value_blank),
        importAdded = { n -> resources.getQuantityString(R.plurals.settings_import_added, n, n) },
        importGenericFailure = stringResource(R.string.settings_import_generic_failure),
        importUnreadableTemplate = stringResource(R.string.settings_import_unreadable_template),
        importNewerVersionTemplate = stringResource(R.string.settings_import_newer_version_template),
        importDuplicateIdTemplate = stringResource(R.string.settings_import_duplicate_id_template),
        importUnknownGenderTemplate = stringResource(R.string.settings_import_unknown_gender_template),
        importBrokenGameTemplate = stringResource(R.string.settings_import_broken_game_template),
        importBrokenRoleTemplate = stringResource(R.string.settings_import_broken_role_template),
        importNothingToRestore = stringResource(R.string.settings_import_empty),
        importWouldEraseGames = { n ->
            resources.getQuantityString(R.plurals.settings_import_would_erase_games, n, n)
        },
        importWouldErasePlayers = { n ->
            resources.getQuantityString(R.plurals.settings_import_would_erase_players, n, n)
        },
        importWouldEraseRoles = { n ->
            resources.getQuantityString(R.plurals.settings_import_would_erase_roles, n, n)
        },
        importDuplicateKindPlayer = stringResource(R.string.settings_import_duplicate_kind_player),
        importDuplicateKindGame = stringResource(R.string.settings_import_duplicate_kind_game),
        importDuplicateKindRole = stringResource(R.string.settings_import_duplicate_kind_role),
    )
}

/** "Exported: %d characters" — the export result line, already agreeing with [characters]. */
internal fun exportSuccessText(characters: Int, words: ExportImportWords): String =
    words.exportSuccess(characters)

/**
 * Caps and single-lines one value the imported file's own author chose — a player's name, a
 * game or role id, a gender value, or the ids [DataImport.ImportProblem.DuplicateId] lists —
 * before [importProblemText] formats it into a template. [reasonOf] already does this for a
 * caught [Throwable]'s own message; this is the same discipline for every other field of [DataImport.ImportProblem] that is plain
 * data straight from the file rather than a caught exception, so the host is never shown a name
 * or an id running the length of a file whoever wrote it chose to make long. Shares
 * [REASON_LENGTH_CAP]'s ground with [reasonOf] rather than a second `200`.
 *
 * [blank] is [reasonOf]'s own rule, brought here: a field the
 * file's author left empty or whitespace-only is checked by type, [String.isNotBlank], and
 * never against a particular blank value, because [reasonOf] found the same "blank is not the
 * same absence as null" hole and this is the sibling of that fix rather than a second one.
 */
private fun cappedForDisplay(value: String, blank: String): String =
    value.takeIf(String::isNotBlank)
        ?.replace(Regex("\\s*\\n+\\s*"), " ")
        ?.take(REASON_LENGTH_CAP)
        ?: blank

/**
 * The noun [ExportImportWords.importDuplicateIdTemplate]'s first slot takes for [kind] — resolved
 * from resources and never from [kind]'s own English constant name.
 */
private fun duplicateKindText(kind: DataImport.RowKind, words: ExportImportWords): String =
    when (kind) {
        DataImport.RowKind.PLAYER -> words.importDuplicateKindPlayer
        DataImport.RowKind.GAME -> words.importDuplicateKindGame
        DataImport.RowKind.ROLE -> words.importDuplicateKindRole
    }

/**
 * [DataImport.ImportProblem.WouldOnlyErase]'s sentence — [duplicateKindText]'s neighbour,
 * one [when] per [DataImport.RowKind] the same way, and the same reason: the word is `:app`'s
 * own visible text, resolved from resources rather than from the constant's English name.
 */
private fun wouldOnlyEraseText(kind: DataImport.RowKind, onPhone: Int, words: ExportImportWords): String =
    when (kind) {
        DataImport.RowKind.GAME -> words.importWouldEraseGames(onPhone)
        DataImport.RowKind.PLAYER -> words.importWouldErasePlayers(onPhone)
        DataImport.RowKind.ROLE -> words.importWouldEraseRoles(onPhone)
    }

/**
 * One [DataImport.ImportProblem] as the sentence [importFailedTemplate][ExportImportWords
 * .importFailedTemplate] frames — the door named in [ExportImportWords.importUnreadableTemplate]'s
 * own KDoc. A record's own identifier (a game id, a role id, a player's name, a gender value) is
 * plain data by the time it reaches here, never a caught message, and passes through
 * [cappedForDisplay] because it is chosen by whoever wrote the file the host picked and not by
 * this app; a caught [Throwable]'s own words reach text only through [reasonOf], which is also
 * where they are capped (`common/Refusal.kt`).
 */
internal fun importProblemText(problem: DataImport.ImportProblem, words: ExportImportWords): String =
    when (problem) {
        is DataImport.ImportProblem.Unreadable ->
            words.importUnreadableTemplate.format(reasonOf(problem.cause, words.importGenericFailure))
        is DataImport.ImportProblem.NewerVersion ->
            words.importNewerVersionTemplate.format(problem.version)
        is DataImport.ImportProblem.DuplicateId ->
            words.importDuplicateIdTemplate.format(
                duplicateKindText(problem.kind, words),
                cappedForDisplay(problem.ids.joinToString(), words.importValueBlank),
            )
        DataImport.ImportProblem.NothingToRestore -> words.importNothingToRestore
        is DataImport.ImportProblem.WouldOnlyErase ->
            wouldOnlyEraseText(problem.kind, problem.onPhone, words)
        is DataImport.ImportProblem.UnknownGender ->
            words.importUnknownGenderTemplate.format(
                cappedForDisplay(problem.playerName, words.importValueBlank),
                cappedForDisplay(problem.gender, words.importValueBlank),
            )
        is DataImport.ImportProblem.BrokenGame ->
            words.importBrokenGameTemplate.format(
                cappedForDisplay(problem.gameId, words.importValueBlank),
                reasonOf(problem.cause, words.importGenericFailure),
            )
        is DataImport.ImportProblem.BrokenRole ->
            words.importBrokenRoleTemplate.format(
                cappedForDisplay(problem.roleId, words.importValueBlank),
                reasonOf(problem.cause, words.importGenericFailure),
            )
    }

internal fun importFailureText(failure: Throwable, words: ExportImportWords): String =
    when (failure) {
        is CancellationException -> throw failure
        is DataImport.HiddenRolesNotRestored -> words.importHiddenRolesFailed
        is Exception -> words.importFailedTemplate.format(reasonOf(failure, words.importGenericFailure))
        else -> throw failure
    }

/** "Added %d records" — the import result line, already agreeing with [added]. */
internal fun importAddedText(added: Int, words: ExportImportWords): String =
    words.importAdded(added)

/**
 * **«Настройки» — отдельная активность, и это решение про движение, а не про архитектуру.**
 *
 * Переход между активностями рисует система: cross-activity анимации Android 16 включены
 * по умолчанию, а жест «назад» она ведёт сама — уходящее окно уменьшается в карточку
 * со скруглёнными углами, из-под него выходит предыдущее. Внутри одной активности такого
 * перехода **не существует**: с точки зрения системы окно одно и оно не меняется. Пять
 * редакций подряд приложение пыталось нарисовать это руками и ломалось
 * («What was handed to the system»); шестая — отдать системе то, что она умеет.
 *
 * Справочные экраны для этого и подходят: они не часть партии, состояния между ними
 * не переносится, и каждый читает свой снимок при открытии.
 *
 * **Обработчика «назад» здесь нет ни одного.** Любой включённый `BackHandler` глушит
 * системную анимацию — это прямой текст документации. Закрывает окно стрелка вызовом
 * `finish()`, жест закрывает его сам.
 */
class SettingsActivity : ComponentActivity() {

    private val data by lazy { MafiaData.create(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyMafiaWindow()

        setContent {
            MafiaTheme {
                // Низ отдан экрану: список настроек уходит под жестовый индикатор.
                MafiaWindowFrame(bottomInset = false) {
                val scope = rememberCoroutineScope()
                val context = LocalContext.current
                val words = exportImportWords()
                val viewModel = remember { SettingsViewModel(data.settings) }
                val settings by remember { data.settings.observe() }.collectAsStateWithLifecycle(null)

                // Файл выбирает система, а не приложение: `CreateDocument` открывает
                // системный выбор места, и разрешений приложению не нужно ни одного.
                var exportNote: String? by remember { mutableStateOf<String?>(null) }
                val saveTo = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument(EXPORT_MIME),
                ) { target ->
                    // Отмена выбора — не отказ: ведущий передумал, и говорить ему нечего.
                    if (target == null) return@rememberLauncherForActivityResult
                    scope.launch {
                        exportNote = runCatching {
                            val text = data.export.json(System.currentTimeMillis())
                            context.contentResolver.openOutputStream(target)?.use { out ->
                                out.write(text.toByteArray())
                            } ?: error(words.exportWriteFailed)
                            exportSuccessText(text.length, words)
                        }.getOrElse { failure ->
                            // Отказ называется словами: молчащая выгрузка неотличима
                            // от выгрузки, которой не было.
                            words.exportFailedTemplate.format(reasonOf(failure, words.exportGenericFailure))
                        }
                    }
                }

                // Читает файл, выбранный системой, до конца перед разбором — той же
                // дисциплиной, что и выгрузка: там текст целиком собирают до открытия
                // потока записи, здесь его целиком читают до разбора.
                var importNote: String? by remember { mutableStateOf<String?>(null) }
                val readFrom = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument(),
                ) { source ->
                    if (source == null) return@rememberLauncherForActivityResult
                    scope.launch {
                        importNote = runCatching {
                            val text = context.contentResolver.openInputStream(source)
                                ?.bufferedReader()?.use { it.readText() }
                                ?: error(words.importReadFailed)
                            val report = data.import.fromJson(text) {
                                me.strlnkv.mafia.app.VoteDraftStore(context.noBackupFilesDir).clearAll()
                            }
                            if (report.rejected > 0) {
                                words.importFailedTemplate.format(
                                    report.problems.firstOrNull()?.let { importProblemText(it, words) }
                                        ?: words.importCorrupted,
                                )
                            } else {
                                importAddedText(report.added, words)
                            }
                        }.getOrElse { failure ->
                            importFailureText(failure, words)
                        }
                    }
                }

                SettingsScreen(
                    onBack = ::finish,
                    settings = settings,
                    onKeepScreenOnChange = { on -> scope.launch { viewModel.setKeepScreenOn(on) } },
                    onGameBrightnessChange = { value -> scope.launch { viewModel.setGameBrightness(value) } },
                    onIgnoreSystemFontScaleChange = { on ->
                        scope.launch { viewModel.setIgnoreSystemFontScaleInGame(on) }
                    },
                    onDealModeChange = { mode -> scope.launch { viewModel.setDealMode(mode) } },
                    onSpeechSecondsChange = { seconds -> scope.launch { viewModel.setSpeechSeconds(seconds) } },
                    onAbout = { startActivity(Intent(this@SettingsActivity, AboutActivity::class.java)) },
                    onVoteByCountChange = { on -> scope.launch { viewModel.setVoteByCount(on) } },
                    onExport = { saveTo.launch(EXPORT_NAME) },
                    exportNote = exportNote,
                    onImport = { readFrom.launch(arrayOf(EXPORT_MIME)) },
                    importNote = importNote,
                    onDebug = DebugDoor.entry?.let { entry -> { entry.open(this@SettingsActivity) } },
                    )
                }
            }
        }
    }
}
/** Тип выгружаемого файла. JSON, потому что его открывают глазами и читают программами. */
internal const val EXPORT_MIME = "application/json"

/**
 * Имя, которое система предложит по умолчанию.
 *
 * Без даты: дату приложению взять неоткуда, кроме часов телефона, а системный выбор файла
 * и так покажет, что имя занято. Придуманная дата хуже отсутствующей — она выглядит фактом.
 */
internal const val EXPORT_NAME = "consigliere.json"
