package me.strlnkv.mafia.app.settings

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CancellationException
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.data.DataImport

/**
 * The export/import result lines agree with the count they report.
 *
 * `settings_export_success_template` and `settings_import_added_template` were plain string
 * templates with a fixed word: the export line's noun disagreed with the count for "one" and
 * "few", and the import line's verb disagreed with the count for "one" alone, its noun already
 * agreeing through a separately borrowed `<plurals>`. Both are now one `<plurals>` resource
 * each, the whole phrase per item, and [exportSuccessText]/[importAddedText] resolve the
 * category the same way [AppSourceTree.russianQuantity] mirrors the platform's own rule — the
 * same shape `settings/AboutFactsTest.kt`'s `roleOne`/`roleFew`/`roleMany` already draws.
 */
class ExportImportWordsTest {

    private val words = russianExportImportWords()

    @Test
    fun `export line reads the resource's own item for one, few and many`() {
        assertEquals(
            AppSourceTree.russianPlural(EXPORT_KEY, "one").format(21),
            exportSuccessText(21, words),
            "1/21 characters must read the resource's \"one\" item",
        )
        assertEquals(
            AppSourceTree.russianPlural(EXPORT_KEY, "few").format(12342),
            exportSuccessText(12342, words),
            "12342 characters (ends in 2) must read the resource's \"few\" item",
        )
        assertEquals(
            AppSourceTree.russianPlural(EXPORT_KEY, "many").format(5),
            exportSuccessText(5, words),
            "5 characters must read the resource's \"many\" item",
        )
    }

    @Test
    fun `import line reads the resource's own item for one, few and many`() {
        assertEquals(
            AppSourceTree.russianPlural(IMPORT_KEY, "one").format(21),
            importAddedText(21, words),
            "1/21 records must read the resource's \"one\" item",
        )
        assertEquals(
            AppSourceTree.russianPlural(IMPORT_KEY, "few").format(2),
            importAddedText(2, words),
            "2 records must read the resource's \"few\" item",
        )
        assertEquals(
            AppSourceTree.russianPlural(IMPORT_KEY, "many").format(5),
            importAddedText(5, words),
            "5 records must read the resource's \"many\" item",
        )
    }

    @Test
    fun `only a failure after replacement uses the partial result in both languages`() {
        val failure = IOException("synthetic")
        for (pack in listOf(words, englishExportImportWords())) {
            assertEquals(pack.importFailedTemplate.format("synthetic"), importFailureText(failure, pack))
            assertEquals(
                pack.importHiddenRolesFailed,
                importFailureText(DataImport.HiddenRolesNotRestored(failure), pack),
            )
        }
    }

    @Test
    fun `leaving the screen does not turn cancellation into a refusal`() {
        assertFailsWith<CancellationException> { importFailureText(CancellationException(), words) }
    }

    private companion object {
        const val EXPORT_KEY = "settings_export_success"
        const val IMPORT_KEY = "settings_import_added"
    }
}
