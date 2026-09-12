package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **The language checks see every string the `values-ru/` pack holds** (Task 19, Stage 3,
 * part C, tester) — **and every `<plurals>` item too** (Task 19, Stage 4, part A).
 *
 * `AddressTest`, `DashBudgetTest` and `FactionWordTest` read the Russian pack through
 * [AppStrings], and a string the scanner does not see is a string none of them checks — silently,
 * since they assert over what was found. The scanner's tag pattern expects `name` as the first
 * attribute; a tag written `<string tools:ignore="…" name="…">` does not match it and drops out of
 * [AppStrings.all] without a word.
 *
 * The expected list is read here with a pattern of its own, deliberately not the scanner's: a
 * check of a scanner that shares the scanner's pattern agrees with it by construction.
 */
class AppStringsCoverageTest {

    @Test
    fun `every string element of the Russian pack reaches AppStrings`() {
        assertTrue(AppStrings.sourcesFound, "sources or the values-ru/ pack not found — nothing to compare")

        // Every pack file of the locale, joined: since Task 20 the words are split by screen, and
        // a reader of one file would compare a twelfth of them and pass on the rest.
        val xml = AppSourceTree.MAIN_RUSSIAN_PACK.files
            .joinToString("\n") { AppSourceTree.file(it).readText() }
            .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        assertTrue(
            !Regex("""<string\b[^>]*/>""").containsMatchIn(xml),
            "a self-closing <string/> tag: this check's own pattern would misread it",
        )
        val heldStrings = Regex("""<string\b([^>]*)>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml)
            .map { m ->
                val name = Regex("""\bname="([^"]+)"""").find(m.groupValues[1])?.groupValues?.get(1) ?: "?"
                name to m.groupValues[2]
            }
            .toList()
        val heldPlurals = Regex("""<plurals\b([^>]*)>(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml)
            .flatMap { plural ->
                val pluralName = Regex("""\bname="([^"]+)"""").find(plural.groupValues[1])?.groupValues?.get(1) ?: "?"
                Regex("""<item\b([^>]*)>(.*?)</item>""", RegexOption.DOT_MATCHES_ALL).findAll(plural.groupValues[2]).map { item ->
                    val quantity = Regex("""\bquantity="([^"]+)"""").find(item.groupValues[1])?.groupValues?.get(1) ?: "?"
                    "$pluralName[$quantity]" to item.groupValues[2]
                }
            }
            .toList()
        val held = heldStrings + heldPlurals
        assertTrue(
            held.isNotEmpty(),
            "no <string> or <plurals> item read from $RESOURCE_PACK — the check looks at nothing",
        )

        val packFiles = AppSourceTree.MAIN_RUSSIAN_PACK.files.map { it.substringAfterLast('/') }.toSet()
        val seen = AppStrings.all.filter { it.file in packFiles }.map { it.text }.toMutableList()
        val unseen = held.filterNot { (_, value) -> seen.remove(value) }.map { it.first }

        assertEquals(
            emptyList(),
            unseen,
            "$RESOURCE_PACK holds ${held.size} strings/plural items and AppStrings sees " +
                "${held.size - unseen.size}: these are checked by no language test",
        )
    }

    private companion object {
        /** The pack, not one file of it — which files it holds is `AppSourceTree.PACK_FILES`. */
        val RESOURCE_PACK = AppSourceTree.RUSSIAN_PACK_DIR
    }
}
