package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * **The canary of [AppSourceTree.eachLanguage]** — the helper the checks that assert about a
 * visible string now run their body through, one language at a time.
 *
 * A helper of this shape fails in exactly one way, and it fails silently: a loop over an empty
 * or one-entry list runs the body never or once and every caller goes green having asserted
 * about no language, or about the one language it was written in. That is a check that finds
 * no sources goes green on everything ([[how-the-checking-is-arranged#Checks that read the source]]) moved one level down — into the thing the
 * checks share — where a single missed root would take four guards with it rather than one.
 *
 * So the helper is driven here rather than described: the body is counted, the languages are
 * held against the two packs the fixtures name by hand, each language is required to read its
 * own words and to answer with its own plural rule, and a failing body is required to come back
 * out naming the language it failed in. Nothing below asserts a word or a count of anything:
 * what is stated is that the loop covers the packs, that the languages differ where a
 * per-language claim would be vacuous if they did not, and that a failure survives the wrapper.
 */
class EachLanguageTest {

    @Test
    fun `the loop runs the body once per language and covers every main pack`() {
        val visited = mutableListOf<AppSourceTree.Language>()
        AppSourceTree.eachLanguage { visited += it }

        assertEquals(
            AppSourceTree.LANGUAGES,
            visited,
            "eachLanguage did not run its body once per language — a body run fewer times than " +
                "there are languages is a caller asserting about a pack it never read",
        )
        assertTrue(
            visited.size >= 2,
            "eachLanguage visited ${visited.size} language(s): a body run in one language is the " +
                "single-language assertion this helper exists to replace",
        )
        // Containment and not equality, the shape `LocaleParityTest` already uses on the same
        // scan: a pack added to the tree must be walked by this loop, which is the whole point,
        // while the two the fixtures still name by hand must never fall out of it — a scan that
        // found *other* files than those is not merely non-empty but wrong.
        val walked = visited.map { it.pack.dir }
        for (named in listOf(AppSourceTree.ENGLISH_PACK_DIR, AppSourceTree.RUSSIAN_PACK_DIR)) {
            assertTrue(named in walked, "eachLanguage walked $walked, which does not include $named")
        }
    }

    /**
     * A language's own words, its own tag and its own plural rule — the three readers a caller
     * uses. Each is asked of every language, and the answers are required to differ between at
     * least two of them: a per-language body run over packs that answer identically proves the
     * same thing once, however many times it runs.
     */
    @Test
    fun `every language reads its own pack, names itself, and counts by its own rule`() {
        AppSourceTree.eachLanguage { language ->
            assertEquals(
                language.tag,
                language.string(AppSourceTree.RESOURCE_LANGUAGE),
                "the pack does not name the language its own directory qualifier stands for",
            )
        }

        assertEquals(
            AppSourceTree.LANGUAGES.size,
            AppSourceTree.LANGUAGES.map { it.tag }.distinct().size,
            "two languages declare the same tag: a body run in each would run twice in one language",
        )

        val rules = AppSourceTree.LANGUAGES.map { language -> (0..20).map { language.quantity(it) } }
        assertTrue(
            rules.distinct().size >= 2,
            "every language selects the same <plurals> item for every count from 0 to 20 — a check " +
                "looping over languages to prove agreement of a count would prove one rule $rules",
        )
    }

    /**
     * The whole of what the wrapper adds over a bare `for`: a body that fails says which
     * language it failed in. Without it `assertEquals` names two values and not the pack they
     * were read from, and the second language's failure reads as the first language's defect —
     * which is Helm's `defer` transposed (`Tests/Support/EachLanguage.swift`), where a body
     * failing mid-loop left the process in a language nobody chose.
     */
    @Test
    fun `a failing body comes back naming the language it failed in`() {
        val failure = assertFailsWith<AssertionError> {
            AppSourceTree.eachLanguage { error(PLANTED) }
        }
        val message = failure.message.orEmpty()
        val language = AppSourceTree.LANGUAGES.first()
        assertTrue(
            language.tag in message && language.pack.dir in message,
            "a body's failure came back as \"$message\", naming neither ${language.tag} nor " +
                "${language.pack.dir} — the reader cannot tell which language it is about",
        )
        assertTrue(
            PLANTED in message,
            "the body's own message was lost on the way out: \"$message\"",
        )
    }

    /**
     * The rule a language answers a count by is its own or there is none — a pack whose
     * language has no rule written must stop the check rather than be counted by English's.
     */
    @Test
    fun `a language with no plural rule of its own fails loudly`() {
        val invented = AppSourceTree.Language(
            AppSourceTree.LANGUAGES.first().pack,
            java.util.Locale.forLanguageTag(NO_RULE_TAG),
        )
        val failure = assertFailsWith<IllegalStateException> { invented.quantity(2) }
        assertTrue(
            NO_RULE_TAG in failure.message.orEmpty(),
            "a language with no CLDR rule answered a count instead of refusing: ${failure.message}",
        )
    }

    private companion object {
        /** What a failing body says, so the wrapper can be shown to carry it out whole. */
        const val PLANTED = "planted by EachLanguageTest"

        /** A language this tree ships no pack for, and so writes no plural rule for either. */
        const val NO_RULE_TAG = "ja"
    }
}
