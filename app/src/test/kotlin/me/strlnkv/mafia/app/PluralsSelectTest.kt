package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **A `<plurals>` agrees only if it varies, and only if the count it varies by reaches it**
 * (Task 19, Stage 4, tester).
 *
 * The checks beside each screen (`common/SpeechTimerTest.kt`, `archive/ArchiveViewModelTest.kt`,
 * `settings/ExportImportWordsTest.kt`) build their words from the very `<plurals>` item they then
 * expect, picked by [AppSourceTree.russianQuantity] rather than by the platform. They prove the
 * category rule and the routing, and stay green whatever the items say and whatever count the
 * production lambda hands `getQuantityString` — the expected side and the actual side read one
 * item. Two structural holes are closed here, neither by a word nor by a number:
 *
 * - a Russian `<plurals>` whose every item reads the same selects nothing, which is exactly the
 *   shape the export line had before it became a `<plurals>` (one form for every count);
 * - a call that selects the item by one expression and fills `%d` with another — or fills it with
 *   nothing — shows a form that disagrees with the number printed, or the placeholder itself.
 *
 * What it still cannot see: items that vary, but in the wrong word — a fixed verb before a noun
 * that agrees, the shape the timer and import lines had before this change. Only an expectation
 * written independently of the resource sees that, and the tree keeps no Russian outside
 * `values-ru/`.
 */
class PluralsSelectTest {

    @Test
    fun `every Russian plurals entry reads differently for at least two categories`() {
        val entries = russianPlurals()
        assertTrue(
            entries.isNotEmpty(),
            "no <plurals> read from ${AppSourceTree.RUSSIAN_STRINGS} — the scan sees no resource",
        )
        val fixed = entries.filter { (_, items) -> items.values.toSet().size < 2 }.keys.sorted()
        assertEquals(
            emptyList(),
            fixed,
            "a Russian <plurals> whose every item reads the same selects nothing: the phrase keeps " +
                "one form for every count, which is the disagreement a <plurals> exists to remove",
        )
    }

    @Test
    fun `every getQuantityString call formats the count it selects by`() {
        val entries = russianPlurals()
        val sources = AppSourceTree.appFiles()
        val calls = sources.flatMap { file -> ANY_CALL.findAll(file.readText()).map { "${file.name}: ${it.value}" } }
        assertTrue(
            calls.isNotEmpty(),
            "no getQuantityString(R.plurals.<name> call found under ${AppSourceTree.MODULE} — the canary sees no source",
        )
        val parsed = sources.flatMap { file -> CALL.findAll(file.readText()).map { file.name to it } }
        assertEquals(
            calls.size,
            parsed.size,
            "a getQuantityString(R.plurals.… call this check cannot take apart, so it would judge " +
                "fewer calls than the app makes: $calls",
        )

        val wrong = parsed.mapNotNull { (file, call) ->
            val name = call.groupValues[1]
            val quantity = call.groupValues[2].trim()
            val filled = call.groupValues[3].split(',').map { it.trim() }.firstOrNull { it.isNotEmpty() }
            val items = entries[name] ?: return@mapNotNull "$file: $name is not a <plurals> of ${AppSourceTree.RUSSIAN_STRINGS}"
            val carriesCount = items.values.any { COUNT_PLACEHOLDER.containsMatchIn(it) }
            when {
                carriesCount && filled == null ->
                    "$file: $name carries a count placeholder, and the call passes nothing to fill it"
                carriesCount && filled != quantity ->
                    "$file: $name selects its item by `$quantity` and prints `$filled`"
                else -> null
            }
        }
        assertEquals(
            emptyList(),
            wrong,
            "a <plurals> whose item is chosen by one count and filled with another agrees with " +
                "neither — the form on screen follows a number the host does not see",
        )
    }

    private fun russianPlurals(): Map<String, Map<String, String>> {
        val xml = AppSourceTree.withoutXmlComments(AppSourceTree.file(AppSourceTree.RUSSIAN_STRINGS).readText())
        return AppSourceTree.PLURALS_TAG.findAll(xml).associate { plural ->
            plural.groupValues[1] to AppSourceTree.ITEM_TAG.findAll(plural.groupValues[2])
                .associate { item -> item.groupValues[1] to item.groupValues[2] }
        }
    }

    private companion object {
        /** Anchored on the call, not on the bare `R.plurals.` name a comment could also carry. */
        val ANY_CALL = Regex("""getQuantityString\(\s*R\.plurals\.\w+""")

        /** The same call taken apart: name, the quantity argument, and the format arguments. */
        val CALL = Regex("""getQuantityString\(\s*R\.plurals\.(\w+)\s*,\s*([^,()]+?)\s*(?:,([^()]*))?\)""")

        /** `%d` or `%1$d` — a number the item prints. */
        val COUNT_PLACEHOLDER = Regex("""%(\d+\$)?d""")
    }
}
