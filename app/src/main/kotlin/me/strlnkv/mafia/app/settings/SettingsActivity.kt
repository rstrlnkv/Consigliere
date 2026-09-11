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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.DebugDoor
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.MafiaWindowFrame
import me.strlnkv.mafia.app.common.applyMafiaWindow
import me.strlnkv.mafia.app.theme.MafiaTheme
import me.strlnkv.mafia.data.MafiaData

/**
 * Words the export/import result callbacks below need — Task 19, Stage 3.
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
 * `values-ru/strings.xml` by key, the same shape `archive/ArchiveTestWords.kt`'s `testArchiveWords`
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
    val importCorrupted: String,
    /** "Added %d records" — already agreeing with the count it is given, the verb as well as
     * the noun in Russian's own copy: settings_record, the word-only <plurals> this one
     * absorbed, could not say the verb changes too. */
    val importAdded: (Int) -> String,
    val importGenericFailure: String,
)

@Composable
private fun exportImportWords(): ExportImportWords {
    // Resources.getQuantityString needs a Context this composable's own callbacks do not have
    // (LocalContextGetResourceValueCall) — grabbed once here and closed over, the same shape
    // the rest of this class already reads Context by (Task 19, Stage 4, part B).
    val resources = LocalContext.current.resources
    return ExportImportWords(
        exportWriteFailed = stringResource(R.string.settings_export_write_failed),
        exportSuccess = { n -> resources.getQuantityString(R.plurals.settings_export_success, n, n) },
        exportFailedTemplate = stringResource(R.string.settings_export_failed_template),
        exportGenericFailure = stringResource(R.string.settings_export_generic_failure),
        importReadFailed = stringResource(R.string.settings_import_read_failed),
        importFailedTemplate = stringResource(R.string.settings_import_failed_template),
        importCorrupted = stringResource(R.string.settings_import_corrupted),
        importAdded = { n -> resources.getQuantityString(R.plurals.settings_import_added, n, n) },
        importGenericFailure = stringResource(R.string.settings_import_generic_failure),
    )
}

/** "Exported: %d characters" — the export result line, already agreeing with [characters]. */
internal fun exportSuccessText(characters: Int, words: ExportImportWords): String =
    words.exportSuccess(characters)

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
 * редакций подряд приложение пыталось нарисовать это руками и ломалось (`MOTION_SPEC.md` §10);
 * шестая — отдать системе то, что она умеет.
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
                // Низ отдан экрану: настройки уходит под жестовый индикатор (§7б).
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
                            String.format(words.exportFailedTemplate, failure.message ?: words.exportGenericFailure)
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
                            val report = data.import.fromJson(text)
                            if (report.rejected > 0) {
                                String.format(
                                    words.importFailedTemplate,
                                    report.problems.firstOrNull() ?: words.importCorrupted,
                                )
                            } else {
                                importAddedText(report.added, words)
                            }
                        }.getOrElse { failure ->
                            String.format(words.importFailedTemplate, failure.message ?: words.importGenericFailure)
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
