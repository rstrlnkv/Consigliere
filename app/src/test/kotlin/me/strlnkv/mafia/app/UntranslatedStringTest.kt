package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * **A value left untranslated is a silent defect, not a stylistic choice — and most of what
 * looks untranslated is not.**
 *
 * Two shapes are checked, both cross-locale rather than absolute, because absolute emptiness is
 * sometimes the design.
 *
 * A `role_*_feminine` key is the one deliberate exception, and it is asymmetric rather than
 * empty in both locales: English never fills one, because English answers "was a civilian"
 * without agreeing by gender at all, while Russian fills most of them and leaves a few blank of
 * its own accord — `role_sheriff_feminine` stays empty in Russian too, because "шерифка" would
 * read worse than the unmarked "шериф" (`common/Gendered.kt`'s own KDoc says so). Either way, an
 * empty `feminine` is "nothing to fill", not "forgot": `roleNameFor`'s `if (gender == FEMALE &&
 * !feminine.isNullOrBlank()) feminine else name` (`common/Gendered.kt:60-61`) reads a blank
 * feminine form as "use the neutral name for her too". [feminineFallbackStillExists] ties the
 * exemption to that line rather than to the key name alone: the day `roleNameFor` stops treating
 * a blank feminine as a fallback, this guard stops granting the exemption, without a list to
 * prune by hand.
 *
 * Every other key empty in *one* locale and not the other has no such reading: it is either an
 * English value nobody wrote or a Russian one nobody wrote, either way a phone that shows
 * nothing where the other locale shows a word.
 *
 * The second shape is a value that reads the same in both locales although it holds a word: a
 * shared format specifier (`%1$d`, `%2$s`, `%d`, `%s`) is not a word and is stripped before the
 * comparison, so `%1$d — %2$s` between locales is not this defect — it is a value with nothing
 * left to translate. A value that survives stripping and still has a letter in it (`Char
 * .isLetter`) and is byte-identical between locales is either genuinely untranslated or a
 * deliberate loanword; a hit here is a conversation, not a list entered to keep this check quiet
 * — this guard names one below, [isBuildTypeName], rather than silencing it.
 *
 * An alias value (`@string/…`) is outside the subject either way: it equals another key by
 * construction, and that correctness is [GenderedAliasTest]'s.
 */
class UntranslatedStringTest {

    @Test
    fun `every resource pack exists and holds entries`() {
        for (pack in AppSourceTree.RESOURCE_PACKS) {
            assertTrue(AppSourceTree.file(pack.path).isFile, "no file at ${pack.path}")
            assertTrue(AppSourceTree.entriesOf(pack).isNotEmpty(), "no entry read from ${pack.path}")
        }
    }

    @Test
    fun `the feminine fallback this guard's exemption relies on is still there`() {
        assertTrue(
            feminineFallbackStillExists,
            "$GENDERED_KT no longer reads a blank feminine form as a fallback — " +
                "the `_feminine` exemption below must be reconsidered, not left standing on a name alone",
        )
    }

    @Test
    fun `the key exempt from the same-words check still names the build type`() {
        assertTrue(
            isBuildTypeName(BUILD_TYPE_NAME_KEY, AppSourceTree.englishString(BUILD_TYPE_NAME_KEY)) &&
                isBuildTypeName(BUILD_TYPE_NAME_KEY, AppSourceTree.russianString(BUILD_TYPE_NAME_KEY)),
            "\"$BUILD_TYPE_NAME_KEY\" no longer reads `$BUILD_TYPE_NAME` in both packs — " +
                "the exemption in `isBuildTypeName` stands for a value that is gone and must be removed, " +
                "not left covering whatever the key holds now",
        )
    }

    @Test
    fun `no key is empty in one locale and filled in the other`() {
        val violations = SOURCE_SETS.flatMap { sourceSet -> pairsOf(sourceSet) }
            .mapNotNull { (sourceSet, en, ru) ->
                if (isAlias(en.raw) || isAlias(ru.raw)) return@mapNotNull null
                if (feminineFallbackStillExists && en.key.endsWith("_feminine")) return@mapNotNull null
                val enEmpty = AppSourceTree.aapt2Value(en.raw).isEmpty()
                val ruEmpty = AppSourceTree.aapt2Value(ru.raw).isEmpty()
                if (enEmpty == ruEmpty) return@mapNotNull null
                "$sourceSet: ${describe(en)} is ${if (enEmpty) "empty" else "filled"} in " +
                    "${en.pack.path} and ${if (ruEmpty) "empty" else "filled"} in ${ru.pack.path}"
            }
        assertTrue(violations.isEmpty(), violations.joinToString("\n"))
    }

    @Test
    fun `no key holds the same words in both locales`() {
        val violations = SOURCE_SETS.flatMap { sourceSet -> pairsOf(sourceSet) }
            .mapNotNull { (sourceSet, en, ru) ->
                if (isAlias(en.raw) || isAlias(ru.raw)) return@mapNotNull null
                val enCooked = AppSourceTree.aapt2Value(en.raw)
                val ruCooked = AppSourceTree.aapt2Value(ru.raw)
                if (enCooked.isEmpty() || ruCooked.isEmpty() || enCooked != ruCooked) return@mapNotNull null
                if (isBuildTypeName(en.key, enCooked)) return@mapNotNull null
                val withoutPlaceholders = enCooked.replace(POSITIONAL_SPECIFIER, "").replace(BARE_SPECIFIER, "")
                if (withoutPlaceholders.none { it.isLetter() }) return@mapNotNull null
                "$sourceSet: ${describe(en)} reads `$enCooked` in both ${en.pack.path} and ${ru.pack.path}"
            }
        assertTrue(violations.isEmpty(), violations.joinToString("\n"))
    }

    @Test
    fun `the scan compares a real number of keys`() {
        val compared = SOURCE_SETS.sumOf { pairsOf(it).size }
        assertTrue(compared > 0, "no key pair was compared across any locale — the scan sees no resource")
    }

    /** English and Russian entries of [sourceSet] that share a key and, for a `<plurals>` item,
     * a quantity — the subject of both checks above. */
    private fun pairsOf(sourceSet: String): List<Triple<String, AppSourceTree.ResourceEntry, AppSourceTree.ResourceEntry>> {
        val en = AppSourceTree.RESOURCE_PACKS.first { it.sourceSet == sourceSet && it.locale == "en" }
        val ru = AppSourceTree.RESOURCE_PACKS.first { it.sourceSet == sourceSet && it.locale == "ru" }
        val enByIdentity = AppSourceTree.entriesOf(en).associateBy { it.key to it.quantity }
        val ruByIdentity = AppSourceTree.entriesOf(ru).associateBy { it.key to it.quantity }
        return enByIdentity.keys.intersect(ruByIdentity.keys).map { identity ->
            Triple(sourceSet, enByIdentity.getValue(identity), ruByIdentity.getValue(identity))
        }
    }

    private fun describe(entry: AppSourceTree.ResourceEntry): String =
        entry.quantity?.let { "<plurals name=\"${entry.key}\"> quantity=\"$it\"" } ?: "\"${entry.key}\""

    /** A resource reference (`@string/…`) has no words of its own — `\@` is the one way to write
     * a literal leading `@`, and that value is text like any other. */
    private fun isAlias(raw: String): Boolean = raw.trim().let { it.startsWith('@') && !it.startsWith("\\@") }

    /**
     * The one value allowed to read the same in both locales: [BUILD_TYPE_NAME_KEY] holds
     * [BUILD_TYPE_NAME], the build type's own Latin name — the word Gradle names the variant by
     * and the word an APK carries in its file name, `consigliere-<version>-<build>-debug.apk`.
     * It is not a phrase the settings row translates but the build's identifier quoted, and it
     * read `value = "debug"` beside a Russian title of its own long before either locale had a
     * key (`git show 1077df9:app/src/main/kotlin/me/strlnkv/mafia/app/settings/SettingsScreen.kt`);
     * translating it would name a variant that does not exist.
     *
     * The value is part of the condition and not only the key, so the exemption stands for the
     * word it was granted for: the day that row shows a phrase instead of the identifier, this
     * guard reports it again rather than covering the new text under an old name. One key, named
     * here in full — any other key made identical across the two packs is untouched by it.
     */
    private fun isBuildTypeName(key: String, value: String): Boolean =
        key == BUILD_TYPE_NAME_KEY && value == BUILD_TYPE_NAME

    /** [GENDERED_KT] still reads a blank `feminine` argument as "fall back to the neutral name" —
     * read off the source rather than assumed, so the `_feminine` exemption above is tied to the
     * mechanism it stands for and not to a key name nobody rechecks. */
    private val feminineFallbackStillExists: Boolean by lazy {
        AppSourceTree.file(GENDERED_KT).readText().contains("!feminine.isNullOrBlank()")
    }

    private companion object {
        const val GENDERED_KT = "app/src/main/kotlin/me/strlnkv/mafia/app/common/Gendered.kt"

        /** The one key [isBuildTypeName] exempts, written out rather than matched by shape. */
        const val BUILD_TYPE_NAME_KEY = "settings_debug_value"

        /** The build type that key names, in the spelling the APK file name carries. */
        const val BUILD_TYPE_NAME = "debug"

        val SOURCE_SETS = listOf("main", "debug")
        val POSITIONAL_SPECIFIER = Regex("""%\d+\$[sd]""")
        val BARE_SPECIFIER = Regex("""%[sd]""")
    }
}
