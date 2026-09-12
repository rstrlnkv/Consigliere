package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every English alias inside the `values/` pack — a value written as `@string/<key>` rather
 * than as its own literal text — names the sibling it stands for, and not merely some other key
 * whose reference happens to resolve (Task 19, Stage 4, part A, decision 3).
 *
 * English answers with aliases where a language without grammatical gender says one thing and
 * pays no branch: `<base>_f` (and `<base>_f_template`) points at `<base>_m` (`<base>_m_template`),
 * and a `<base>_genderless` alias, where one exists, points at `<base>_m` too. aapt2 accepts any
 * `@string/` reference that resolves to *some* existing key, so a copy pointed at a neighbour by
 * mistake — `over_gone_f` reading `@string/over_alive_m` — builds clean and reads wrong; only a
 * check that knows the naming rule catches it.
 *
 * What the first check does not judge: a key kept as its own literal (`over_alive_genderless`)
 * is a real design choice — the English word genuinely differs — and stays out of its alias set
 * by construction, since only a value shaped `@string/…` is read as an alias at all. The second
 * check closes the other side of the same rule: a literal that merely repeats its masculine
 * sibling's text is a second copy of one English word, which drifts from the first the day one of
 * them is edited, and must be written as the alias instead.
 */
class GenderedAliasTest {

    @Test
    fun `an English gender alias names its own masculine sibling, not a neighbour's`() {
        val aliases: Map<String, String> = englishValues()
            .filterKeys { ALIAS_SUFFIX.containsMatchIn(it) }
            .mapNotNull { (key, value) -> aliasTarget(value)?.let { key to it } }
            .toMap()

        // Canary: the scan must find the alias family it exists to police, or an empty result
        // reads as "every alias is correct" while looking at no `<string>` at all.
        assertTrue(
            aliases.isNotEmpty(),
            "no `_f`/`_genderless` alias found in $ENGLISH_STRINGS — the scan sees no source",
        )

        val wrong = aliases.filter { (key, target) -> target != expectedTarget(key) }
        assertEquals(
            emptyList(),
            wrong.map { (key, target) -> "$key -> @string/$target, expected @string/${expectedTarget(key)}" },
            "an English gender alias points at a key other than its own masculine sibling",
        )
    }

    @Test
    fun `an English gender form that repeats its masculine sibling's text says it through an alias`() {
        val values = englishValues()
        val literals: Map<String, String> = values
            .filterKeys { ALIAS_SUFFIX.containsMatchIn(it) }
            .filterValues { aliasTarget(it) == null }

        // Canary: the `_genderless` forms whose English genuinely differs are literals by design,
        // so an empty set means the scan read nothing, not that every form is an alias.
        assertTrue(
            literals.isNotEmpty(),
            "no literal `_f`/`_genderless` value found in $ENGLISH_STRINGS — the scan sees no source",
        )

        val copies = literals.filter { (key, text) -> values[expectedTarget(key)]?.trim() == text.trim() }
        assertEquals(
            emptyList(),
            copies.keys.map { "$it repeats the text of ${expectedTarget(it)}; write @string/${expectedTarget(it)}" },
            "an English gender form is a literal copy of its masculine sibling instead of an alias",
        )
    }

    private fun englishValues(): Map<String, String> {
        val xml = AppSourceTree.packText(AppSourceTree.MAIN_ENGLISH_PACK)
        return AppSourceTree.STRING_TAG.findAll(xml).associate { it.groupValues[1] to it.groupValues[2] }
    }

    /**
     * aapt2 trims the whitespace around a reference, so a value wrapped onto its own line —
     * `>\n    @string/<key>\n</string>` — compiles to the same reference as the one-line form;
     * matched untrimmed it would read as a literal and a misdirected alias would pass unseen.
     */
    private fun aliasTarget(value: String): String? = ALIAS_TARGET.find(value.trim())?.groupValues?.get(1)

    private fun expectedTarget(key: String): String = when {
        key.endsWith("_f_template") -> key.removeSuffix("_f_template") + "_m_template"
        key.endsWith("_f") -> key.removeSuffix("_f") + "_m"
        key.endsWith("_genderless_template") -> key.removeSuffix("_genderless_template") + "_m_template"
        key.endsWith("_genderless") -> key.removeSuffix("_genderless") + "_m"
        else -> error("$key matched $ALIAS_SUFFIX but no branch of expectedTarget names its suffix")
    }

    private companion object {
        /**
         * The pack this check reads, named for its messages — the files under it are
         * `AppSourceTree.PACK_FILES`'s statement and are read through the pack, never listed
         * here: a second list of them would be the copy that drifts.
         */
        val ENGLISH_STRINGS = AppSourceTree.ENGLISH_PACK_DIR

        /** Anchored on the key's own suffix, not on a hand-kept list of which keys alias today. */
        val ALIAS_SUFFIX = Regex("""_(f|genderless)(_template)?$""")

        /** A value shaped exactly `@string/<key>` once trimmed — a literal English word matches neither branch. */
        val ALIAS_TARGET = Regex("""^@string/(\w+)$""")
    }
}
