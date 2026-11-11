package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **The pack files on disk are the pack files [AppSourceTree.PACK_OF_PREFIX] declares, and every
 * key sits in the file its own prefix names.**
 *
 * The pack was split from one `values/strings.xml` and one `values-ru/strings.xml` into a file per
 * screen, because every screen's migration edited those same two files and two of them collided
 * by construction. Android's resource merger folds every file of a `values…` directory into one
 * table, which is what makes the split free — and is exactly why nothing but a check can notice
 * it going wrong: a pack file deleted with its keys, a pack file added that no reader knows
 * about, or a `night_` key written into the club's pack all resolve on the phone precisely as
 * before, and read precisely as before from every other guard in this module.
 *
 * So the three failures this file exists for each name the file they are about:
 * 1. a declared pack file that is not on disk — the deletion case;
 * 2. a `strings*.xml` on disk that is not declared — the addition case, which is the one a new
 *    screen's author reaches, the same way `ScreenSaverTest` catches a screen added without a
 *    saved name;
 * 3. a key whose prefix names another pack file than the one holding it, or names none at all.
 *
 * A directory that yields no pack file at all is not "nothing to check": the first test asserts
 * a floor on what the scan found, because a guard walking an empty list is green on everything.
 */
class ResourcePackTest {

    /** The scan sees the directories and the files — the canary before the three checks below. */
    @Test
    fun `the pack scan is looking at something`() {
        assertTrue(
            AppSourceTree.RESOURCE_PACKS.size >= 2,
            "the pack scan found ${AppSourceTree.RESOURCE_PACKS.size} packs",
        )
        for (pack in AppSourceTree.RESOURCE_PACKS) {
            assertTrue(AppSourceTree.file(pack.dir).isDirectory, "no directory at ${pack.dir}")
            assertTrue(pack.files.isNotEmpty(), "${pack.dir} declares no pack file")
            assertTrue(AppSourceTree.entriesOf(pack).isNotEmpty(), "no entry read from ${pack.dir}")
        }
    }

    /**
     * Walked over [AppSourceTree.RESOURCE_PACKS] and not over the directories found on disk:
     * a directory listing names only what a directory still holds, so the pack whose files have
     * all gone — the debug locale, whose whole content is one file — would leave the walk with
     * them and take its own message along.
     *
     * The locales of a source set need no check of their own beside this one. Each of them is
     * held against the same declaration, so a screen migrated in `values/` and forgotten in
     * `values-ru/` is named here as the missing file it is, on the side that misses it. A check
     * comparing the two locales with each other stood here once, and could not go red: it read `ResourcePack.files`, which is built from
     * [AppSourceTree.PACK_FILES] and is therefore the same list for every locale of a source
     * set, whatever the disk holds.
     */
    @Test
    fun `every values directory holds exactly the declared pack files`() {
        val wrong = mutableListOf<String>()
        for (pack in AppSourceTree.RESOURCE_PACKS) {
            val found = (AppSourceTree.file(pack.dir).listFiles() ?: emptyArray())
                .filter { it.isFile && AppSourceTree.PACK_FILE.matches(it.name) }
                .map { "${pack.dir}/${it.name}" }
                .sorted()
            (pack.files - found.toSet()).forEach {
                wrong += "$it is declared in AppSourceTree.PACK_OF_PREFIX and is not on disk"
            }
            (found - pack.files.toSet()).forEach {
                wrong += "$it is on disk and no prefix in AppSourceTree.PACK_OF_PREFIX names it"
            }
        }
        assertEquals(emptyList(), wrong, wrong.joinToString("\n"))
    }

    @Test
    fun `every key sits in the pack file its prefix names`() {
        val misplaced = mutableListOf<String>()
        for (pack in AppSourceTree.RESOURCE_PACKS) {
            val prefixes = AppSourceTree.PACK_OF_PREFIX.getValue(pack.sourceSet)
            for (entry in AppSourceTree.entriesOf(pack)) {
                val prefix = entry.key.substringBefore('_')
                val expected = prefixes[prefix]
                when {
                    expected == null ->
                        misplaced += "${entry.where} ${entry.key}: no pack file is declared for the " +
                            "\"$prefix\" prefix in AppSourceTree.PACK_OF_PREFIX"
                    !entry.file.endsWith("/$expected") ->
                        misplaced += "${entry.where} ${entry.key} belongs in $expected"
                }
            }
        }
        assertEquals(emptyList(), misplaced, misplaced.joinToString("\n"))
    }

    /**
     * A `*_mid` key is the form of a pack word that continues a sentence ("Fouled · gestures"),
     * so by definition it does not open one: its first letter is lower case in every pack of
     * every source set. The code reads such a value and prints it as is (that is the point of
     * keeping it as a key rather than lowering the capitalised form), so a capitalised value
     * ships capitalised, and no check that reads the expected text from the same key can see it.
     * No `_mid` key holds a proper noun, so there is no exception to list; one that does would
     * be exempted by that reason, in this check, and not by name.
     */
    @Test
    fun `every mid-sentence form opens with a lower-case letter`() {
        val mid = AppSourceTree.RESOURCE_PACKS.flatMap { pack ->
            AppSourceTree.entriesOf(pack).filter { it.key.endsWith("_mid") && !it.raw.startsWith("@") }
        }
        assertTrue(mid.size >= 14, "the scan found ${mid.size} _mid entries; a guard over none is green on everything")
        val wrong = mid.mapNotNull { entry ->
            val first = AppSourceTree.aapt2Value(entry.raw).firstOrNull { !it.isWhitespace() }
            if (first == null || !first.isLowerCase()) {
                "${entry.where} ${entry.key}: a mid-sentence form must open with a lower-case letter, " +
                    "found `${AppSourceTree.aapt2Value(entry.raw)}`"
            } else {
                null
            }
        }
        assertEquals(emptyList(), wrong, wrong.joinToString("\n"))
    }

    /**
     * A Russian `*_mid` value is read after "Имя ·", and the seat may be a woman's or a man's:
     * a past-tense verb («ушёл от стола», «подглядывал ночью») carries the gender of its
     * subject (-л / -ла / -ло / -лся / -лась) and is wrong for one of them. A noun phrase
     * («уход из-за стола») needs none. All 14 current values are noun phrases; the one word the pattern
     * catches is the noun «стола». A real noun that ends that way would be named in [GENDER_FREE_WORDS] with its
     * reason, as in `NightQuestionsTest`, and not skipped silently.
     */
    @Test
    fun `no Russian mid-sentence form is a past-tense verb that carries a gender`() {
        val mid = AppSourceTree.RESOURCE_PACKS.filter { it.locale == "ru" }.flatMap { pack ->
            AppSourceTree.entriesOf(pack).filter { it.key.endsWith("_mid") && !it.raw.startsWith("@") }
        }
        assertTrue(mid.size >= 14, "the scan found ${mid.size} Russian _mid entries; a guard over none is green on everything")
        val gendered = Regex("""\p{L}+(?:лся|лась|ла|ло|л)$""", RegexOption.IGNORE_CASE)
        val wrong = mid.flatMap { entry ->
            val value = AppSourceTree.aapt2Value(entry.raw)
            value.split(Regex("""[^\p{L}]+""")).filter { it.isNotEmpty() }
                .filter { gendered.matches(it) && it.lowercase() !in GENDER_FREE_WORDS }
                .map { word ->
                    "${entry.where} ${entry.key}: `$word` in `$value` is a past-tense form that carries a " +
                        "gender; word it as a noun phrase, or name a real noun in GENDER_FREE_WORDS with its reason"
                }
        }
        assertEquals(emptyList(), wrong, wrong.joinToString("\n"))
    }

    private companion object {
        /** Words that end in л/ла/ло without being a verb; each with its reason. */
        val GENDER_FREE_WORDS: Set<String> = mapOf(
            "стола" to "noun, genitive of «стол» («уход из-за стола»)",
        ).keys
    }
}
