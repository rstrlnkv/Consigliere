package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **The pack files on disk are the pack files [AppSourceTree.PACK_OF_PREFIX] declares, and every
 * key sits in the file its own prefix names.**
 *
 * Task 20 split one `values/strings.xml` and one `values-ru/strings.xml` into a pack file per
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
     * them and take its own message along (tester's finding 2).
     *
     * The locales of a source set need no check of their own beside this one. Each of them is
     * held against the same declaration, so a screen migrated in `values/` and forgotten in
     * `values-ru/` is named here as the missing file it is, on the side that misses it. A check
     * comparing the two locales with each other stood here until Task 20's repair (tester's
     * finding 1) and could not go red: it read `ResourcePack.files`, which is built from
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
}
