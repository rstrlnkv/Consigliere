package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The app's name lives in one place.
 *
 * There are four checks here, and the last two matter most. Third: the manifest and the
 * screens name the app with the same resource. Fourth: that resource's word is **not
 * scattered as a literal** — otherwise the next rename happens twice and the miss is found
 * on the store listing.
 *
 * A separate trap: "Мафия" is also the faction's name (`FactionText`). A blind replacement
 * across every file would break the night's speech, so a check here confirms the faction
 * survives.
 *
 * `имя и подпись не пусты` and `манифест называет приложение тем же именем` used to read
 * `AppIdentity.NAME`/`AppIdentity.TAGLINE` as literal strings. Stage 1 of the language
 * migration turned `AppIdentity` into a pair of resource ids, so both checks are rewritten
 * to read the resource files directly, the same way this test already reads the manifest —
 * a plain-JVM unit test has no `Context` to resolve a string resource by id.
 */
class AppIdentityTest {

    @Test
    fun `name and tagline are not blank, in every locale that ships one`() {
        for (pack in listOf(AppSourceTree.MAIN_ENGLISH_PACK, AppSourceTree.MAIN_RUSSIAN_PACK)) {
            val strings = packText(pack)
            for (key in listOf("app_name", "app_tagline")) {
                val value = Regex("""name="$key">([^<]*)<""").find(strings)?.groupValues?.get(1)
                assertTrue(!value.isNullOrBlank(), "${pack.dir} has no $key, or it is blank")
            }
        }
    }

    @Test
    fun `manifest names the app with the same resource the screens read`() {
        val manifest = AppSourceTree.file("app/src/main/AndroidManifest.xml").readText()
        assertTrue(
            manifest.contains("android:label=\"@string/app_name\""),
            "the manifest does not point at the app_name resource AppIdentity reads",
        )
    }

    /**
     * The app's name never appears as a Kotlin string literal — not even in [AppIdentity]
     * itself, which now holds resource ids and not the words. Everything reads it from
     * resources.
     */
    @Test
    fun `name is not scattered as a literal`() {
        val russianName = Regex("""name="app_name">([^<]*)<""")
            .find(packText(AppSourceTree.MAIN_RUSSIAN_PACK))
            ?.groupValues?.get(1)
        checkNotNull(russianName) { "could not read app_name out of ${AppSourceTree.RUSSIAN_PACK_DIR}" }

        val offenders = AppSourceTree.files()
            .filter { it.readText().contains("\"$russianName\"") }
            .map { it.name }
        assertEquals(emptyList(), offenders, "the app's name is written as a literal outside its resources")
    }

    /**
     * "Мафия" stayed the faction's name. This check exists because renaming the app is the
     * most common way to accidentally rename the faction too.
     *
     * **Task 19, Stage 3.** `FactionText.kt` no longer holds the word as a Kotlin literal —
     * it reads `FactionWords`, resolved from the `values-ru/` pack — so the check moved
     * with it, to the two resource keys the faction's own verdict and actor-noun forms read.
     */
    @Test
    fun `the faction is still called Мафия`() {
        val russian = packText(AppSourceTree.MAIN_RUSSIAN_PACK)
        for (key in listOf("common_faction_verdict_black", "common_faction_actor_black")) {
            val value = Regex("""name="$key">([^<]*)<""").find(russian)?.groupValues?.get(1)
            assertEquals("Мафия", value, "the faction lost its name along with the app's ($key)")
        }
    }

    /**
     * Every file of a pack, joined and read raw — this file keeps a reader and a pattern of its
     * own (it came first, Task 19, Stage 1) rather than borrowing `AppSourceTree`'s keyed one:
     * a check of what a pack holds that asks the shared reader agrees with it by construction.
     * Comments are not stripped, and need not be: the patterns below are anchored on a key.
     */
    private fun packText(pack: AppSourceTree.ResourcePack): String =
        pack.files.joinToString("\n") { AppSourceTree.file(it).readText() }
}
