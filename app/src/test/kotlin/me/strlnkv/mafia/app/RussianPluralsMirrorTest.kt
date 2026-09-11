package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **Every Russian `<plurals>` keeps its `other` item as a copy of its `many` item** (Task 19,
 * Stage 4, part A2, tester).
 *
 * An `Int` count never selects `other` in Russian — CLDR keeps that category for fractions — so
 * the tree writes it as a second copy of `many`, and that copy is the only witness a resource has
 * of its own item order. The checks that read these words take their expectation from the very
 * `<plurals>` item the production code resolves (`archive/ArchiveTestWords.kt`,
 * `stats/StatsTestWords.kt`, `club/ClubTestWords.kt`), so a `few`/`many` swap moves the expected
 * side and the actual side together: with `archive_vote_count`'s `few` and `many` exchanged, the
 * whole of `:app:testDebugUnitTest` ran and stayed green, and the archive card said the count of
 * five votes in the form meant for two. The swap leaves `other` behind, and this check reads the
 * disagreement instead of a word.
 *
 * What it cannot see: a swap of `one` and `few`, or an edit that moves `many` and `other`
 * together. Those change the words without changing the structure, and only an expectation
 * written independently of the resource catches them.
 */
class RussianPluralsMirrorTest {

    @Test
    fun `every Russian plurals entry keeps other as a copy of many`() {
        val path = AppSourceTree.RUSSIAN_STRINGS
        val xml = AppSourceTree.withoutXmlComments(AppSourceTree.file(path).readText())
        val entries: Map<String, Map<String, String>> = AppSourceTree.PLURALS_TAG.findAll(xml).associate { plural ->
            plural.groupValues[1] to AppSourceTree.ITEM_TAG.findAll(plural.groupValues[2])
                .associate { item -> item.groupValues[1] to item.groupValues[2] }
        }

        // Canary: the plurals this scan reads must cover every one the app resolves, or it
        // judges less than the screen shows — and an empty scan would pass on everything.
        val resolved = AppSourceTree.appFiles()
            .flatMap { file -> RESOLVE_CALL.findAll(file.readText()).map { it.groupValues[1] } }
            .toSortedSet()
        assertTrue(
            resolved.isNotEmpty(),
            "no getQuantityString(R.plurals.<name> call found under ${AppSourceTree.MODULE} — the canary sees no source",
        )
        assertEquals(
            emptyList(),
            resolved.filterNot { it in entries.keys },
            "resolved by the app through getQuantityString but not read as a <plurals> from $path",
        )

        val disagreeing = entries
            .filter { (_, items) -> items["many"] == null || items["many"] != items["other"] }
            .map { (name, items) -> "$name: many=${items["many"]} other=${items["other"]}" }
        assertEquals(
            emptyList(),
            disagreeing,
            "a Russian <plurals> whose many and other items differ: one of the two was edited " +
                "alone — a few/many swap does exactly that, and every test reading the same item " +
                "for its expectation stays green over it",
        )
    }

    private companion object {
        /** Anchored on the call, not on the bare `R.plurals.` name a comment could also carry. */
        val RESOLVE_CALL = Regex("""getQuantityString\(\s*R\.plurals\.(\w+)""")
    }
}
