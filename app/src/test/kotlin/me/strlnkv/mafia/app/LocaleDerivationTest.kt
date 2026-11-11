package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **The language the counts and the dates are in is *derived* from the pack the words came out
 * of — and this is the check that is about the derivation.**
 *
 * [ResourceLanguageTest] states three things around it: that every pack names its own language,
 * that every count is resolved on `countingResources()`, and that nothing outside
 * `common/ResourceLanguage.kt` names a language at all. All three are true of a
 * `resourceLocale()` pinned to `Locale.forLanguageTag("ru")` — the language is still named in
 * the one file allowed to name one, the counts still go through the one door, and every pack
 * still declares its tag. Measured at d9e02f5: that pin was caught by exactly one test,
 * [OrphanStringTest], and for a reason that has nothing to do with language — the key had lost
 * its only reader. A pin that keeps a reader alive is a pin nothing sees.
 *
 * So the subject here is the edge from the resource to the locale, stated in three parts:
 *
 * - **every locale born in `:app` is born from a read of the language key**, argument by
 *   argument — a literal tag, a constant, the machine's own default are each a language the
 *   code chose rather than one the resources resolved to;
 * - **the key it is read from is [AppSourceTree.RESOURCE_LANGUAGE]**, and every language the
 *   app ships fills that key with its own tag — the join between the source text and the packs,
 *   which is what makes the derivation reach a real value rather than a key nobody fills;
 * - **one function answers the question, and it is asked** — a single `fun …(): Locale` in the
 *   module, the one the derivation stands inside, called from more than the file that declares
 *   it; its name is read off the source rather than written here, so a rename moves the check
 *   with the code.
 *
 * A parameter of type `Locale` is deliberately not judged: it is a locale handed in from
 * outside, and the site that hands it in is judged by the rule above. That is where
 * `countingResources(context, locale)` and `ArchiveText.kt`'s formatters sit — the whole
 * point of threading the value is that they do not pick one.
 *
 * Read from [SourceLexer.Scan.codeView], with matches opening inside a literal's own text
 * dropped: `common/ResourceLanguage.kt`'s own KDoc quotes `Locale.Builder().setLanguage("ru")`
 * as the defect it removed, and prose is not a call.
 */
class LocaleDerivationTest {

    @Test
    fun `the scan reads real sources and finds the mechanism it guards`() {
        assertTrue(sources.isNotEmpty(), "no Kotlin source found under either app source set")
        assertTrue(
            births.isNotEmpty(),
            "nothing in :app builds a locale at all — the pattern no longer finds the derivation " +
                "this check exists to hold, and every assertion below would pass on emptiness",
        )
        assertTrue(
            localeFunctions.isNotEmpty(),
            "no function returning a Locale found in :app — the third rule below would judge nothing",
        )
    }

    /**
     * Anchored on the argument and not on the call: `Locale.forLanguageTag(…)` is right or wrong
     * by what is inside the bracket, and a check that merely found the call would pass over the
     * literal tag it was written to catch. A producer taking no argument at all —
     * `Locale.getDefault()`, `Locale.ENGLISH` — can carry no derivation and is reported as
     * naming a language outright.
     */
    @Test
    fun `every locale is built from the language the resources declare`() {
        val invented = births.mapNotNull { birth ->
            when {
                birth.arguments.isNullOrEmpty() ->
                    "${birth.where}: `${birth.call}` names a language outright — there is no argument " +
                        "for the resources to have answered"
                birth.arguments.any { derivesFromKey(it, birth.scan) } -> null
                else ->
                    "${birth.where}: `${birth.call}` builds a locale from " +
                        birth.arguments.joinToString(", ") { "`$it`" } +
                        ", none of which is a read of ${AppSourceTree.RESOURCE_LANGUAGE}"
            }
        }
        assertEquals(
            emptyList(),
            invented,
            "a locale the code picked is a locale that can disagree with the words beside it: the " +
                "quantity rule and the month name would follow one language while every visible " +
                "word on the screen came out of another pack",
        )
    }

    /**
     * The other end of the same edge. A derivation reading a key no pack fills resolves to an
     * empty string and `Locale.forLanguageTag("")` is [java.util.Locale.ROOT] — English's plural
     * rule and English's month names, silently, which is the defect wearing the mechanism's own
     * clothes. Asked of every language rather than of one, through [AppSourceTree.eachLanguage].
     */
    @Test
    fun `the key it is derived from is the one every language fills with its own tag`() {
        assertEquals(
            setOf(AppSourceTree.RESOURCE_LANGUAGE),
            keysRead,
            "the locale is derived from a key other than ${AppSourceTree.RESOURCE_LANGUAGE}, which " +
                "is the key every pack declares its language in",
        )
        AppSourceTree.eachLanguage { language ->
            val declared = language.string(AppSourceTree.RESOURCE_LANGUAGE)
            assertTrue(
                declared.isNotEmpty() && declared == language.tag,
                "this pack answers \"$declared\" where the derivation expects its own tag " +
                    "\"${language.tag}\" — an empty or foreign tag resolves to Locale.ROOT, and the " +
                    "count and the date would read English over this pack's words",
            )
        }
    }

    /**
     * One producer, and it is the derived one.
     *
     * The rule above says a locale that is *built* must be built from the key; this one says
     * there is one place that builds one, so the rest of `:app` asks rather than answers. A
     * second `fun …(): Locale` deriving the same thing a second way is two answers to "what
     * language is this?", and the day one of them is edited they disagree — which is the shape
     * `common/ResourceLanguage.kt`'s own KDoc records as "one place, not twelve".
     *
     * The producer's name is read off the source — the function the derivation stands inside —
     * so a rename moves this check with the code rather than breaking it.
     */
    @Test
    fun `one function answers what language this is, and it is the derived one`() {
        assertTrue(
            producer != null,
            "the derivation stands inside no named function — this check cannot say what the rest " +
                "of :app calls to get a locale",
        )
        assertEquals(
            listOf(producer),
            localeFunctions.map { it.second },
            "the functions returning a Locale in :app are ${localeFunctions.map { "${it.first}: ${it.second}" }}, " +
                "and only `$producer` derives its answer from ${AppSourceTree.RESOURCE_LANGUAGE}",
        )
    }

    /**
     * And it is asked, from more than the file that declares it. A producer nobody calls is the
     * third mechanism in a row built, covered and dead ("a test on the callee
     * passes with no caller at all", [[how-the-checking-is-arranged#What makes a check]]), and the words on the screen would go on taking their
     * language from wherever they took it before.
     */
    @Test
    fun `the producer is called from outside the file that declares it`() {
        val callers = sources.filter { (_, scan) -> codeMatches(CALL_OF(producer.orEmpty()), scan).isNotEmpty() }
            .map { it.first.name }
        assertTrue(
            callers.size >= 2,
            "`$producer()` is called in $callers — a locale nobody asks for leaves every screen " +
                "taking its language from wherever it took it before the mechanism existed",
        )
    }

    // ── What is read ────────────────────────────────────────────────────────────────────────

    private val sources: List<Pair<File, SourceLexer.Scan>> by lazy {
        AppSourceTree.appFiles().map { it to SourceLexer.scan(it.readText()) }
    }

    /** One place a `Locale` is brought into being, with what it was built from. */
    private data class Birth(
        val where: String,
        val call: String,
        val arguments: List<String>?,
        val scan: SourceLexer.Scan,
    )

    private val births: List<Birth> by lazy {
        sources.flatMap { (file, scan) ->
            val code = scan.codeView
            codeMatches(LOCALE_BIRTH, scan).map { match ->
                val open = match.value.lastOrNull() == '('
                Birth(
                    where = "${file.name}:${1 + code.substring(0, match.range.first).count { it == '\n' }}",
                    call = match.value.trim(),
                    arguments = if (open) SourceLexer.argumentsAt(code, match.range.last) else null,
                    scan = scan,
                )
            }
        }
    }

    /** Every key a locale in `:app` is derived from — the join this check makes with the packs. */
    private val keysRead: Set<String> by lazy {
        births.flatMap { birth ->
            birth.arguments.orEmpty().flatMap { argument ->
                keysOf(argument) + namesIn(argument).flatMap { name -> boundKeys(name, birth.scan) }
            }
        }.toSet()
    }

    /** The function the derivation stands inside — what the rest of `:app` must call. */
    private val producer: String? by lazy {
        sources.firstNotNullOfOrNull { (_, scan) ->
            val code = scan.codeView
            codeMatches(LOCALE_BIRTH, scan)
                .firstOrNull { match ->
                    val open = match.value.lastOrNull() == '('
                    open && SourceLexer.argumentsAt(code, match.range.last)
                        .orEmpty().any { derivesFromKey(it, scan) }
                }
                ?.let { match -> FUNCTION.findAll(code.substring(0, match.range.first)).lastOrNull()?.groupValues?.get(1) }
        }
    }

    /** Every function in `:app` whose declared return type is `Locale` — `file.name to name`. */
    private val localeFunctions: List<Pair<String, String>> by lazy {
        sources.flatMap { (file, scan) ->
            codeMatches(LOCALE_FUNCTION, scan).map { file.name to it.groupValues[1] }
        }
    }

    // ── Reading Kotlin without a compiler ───────────────────────────────────────────────────

    /**
     * True when [expression] reads the language key — either the read written out, or a name the
     * file binds to it. Anchored on the read and on the id together: `stringResource` alone
     * would take any word off any pack, and the id alone would take a key merely mentioned.
     */
    private fun derivesFromKey(expression: String, scan: SourceLexer.Scan): Boolean =
        keysOf(expression).isNotEmpty() ||
            namesIn(expression).any { name -> boundKeys(name, scan).isNotEmpty() }

    /** The keys [expression] reads through a `<string>` door, by the call and not by the name. */
    private fun keysOf(expression: String): List<String> =
        KEY_READ.findAll(expression).map { it.groupValues[1] }.toList()

    /** The bare names [expression] mentions — candidates for a binding made elsewhere in the file. */
    private fun namesIn(expression: String): List<String> =
        NAME.findAll(expression).map { it.value }.toList()

    /** Every key the file binds [name] to through a `<string>` read. */
    private fun boundKeys(name: String, scan: SourceLexer.Scan): List<String> =
        codeMatches(BINDING(name), scan).map { it.groupValues[1] }

    private fun codeMatches(regex: Regex, scan: SourceLexer.Scan): List<MatchResult> =
        regex.findAll(scan.codeView)
            .filterNot { SourceLexer.isInsideLiteralText(it.range.first, scan.literalTextSpans) }
            .toList()

    private companion object {
        /**
         * A locale brought into being: a static of `Locale` called (`forLanguageTag`, `of`,
         * `getDefault`, `Builder`), a constant of it read (`ENGLISH`, `US`, `ROOT`), or the
         * constructor. A match ending in `(` has an argument list to read; one that does not is a
         * language named with nothing for the resources to have said. `Locale` merely written as
         * a type — `val locale: Locale`, `locale: Locale,` — is not a birth and does not match,
         * which is the point: threading a locale through is the mechanism, not a breach of it.
         */
        val LOCALE_BIRTH = Regex("""\bLocale\s*\.\s*(?:\w+\s*\(|[A-Z][A-Z_]+\b)|\bLocale\s*\(""")

        /** A function whose declared return type is `Locale` — an answer to "what language is
         * this?" offered to the rest of the module. Group 1 is its name. */
        val LOCALE_FUNCTION = Regex("""\bfun\s+(?:<[^>]*>\s*)?(\w+)\s*\([^)]*\)\s*:\s*Locale\b""")

        /** A read of a `<string>`, anchored on the call and the id together. Group 1 is the key. */
        val KEY_READ = Regex("""\bstringResource\s*\(\s*R\.string\.(\w+)\s*\)""")

        /** What binds a given name to a `<string>` read, in the file that writes both. */
        val BINDING: (String) -> Regex =
            { name -> Regex("""\b(?:val|var)\s+${Regex.escape(name)}\b[^=\n]*=\s*stringResource\(\s*R\.string\.(\w+)\s*\)""") }

        /** A call of the named function — what every other locale in `:app` must come from. */
        val CALL_OF: (String) -> Regex = { name -> Regex("""\b${Regex.escape(name)}\s*\(""") }

        /** A function declaration, read backwards from a site to find what it stands inside. */
        val FUNCTION = Regex("""\bfun\s+(?:<[^>]*>\s*)?(\w+)\s*\(""")

        /** A bare identifier inside an expression. */
        val NAME = Regex("""\b[A-Za-z_]\w*\b""")
    }
}
