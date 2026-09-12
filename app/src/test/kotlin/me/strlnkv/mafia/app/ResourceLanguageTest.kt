package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **A count agrees by the rule of the language it is written in, and the language a pack is
 * written in is a thing that pack says about itself.**
 *
 * The platform does not join those two by itself. `ResourcesImpl.getQuantityText` picks the
 * `<item quantity="…">` by `PluralRules.forLocale(mConfiguration.getLocales().get(0))` and only
 * then reads the item out of whichever pack resource resolution found — two different questions
 * answered from two different places. They agree on a Russian phone and on an English one, and
 * on nothing else: this app ships `values/` and `values-ru/`, so a phone set to anything at all
 * outside those two reads every word from `values/` while the quantity rule stays its own.
 *
 * **What is measured, and where.** That a `ja` phone selects `other` for every count and reads
 * "1 games", and a `fr` phone selects `one` for zero and reads "0 game", was measured once
 * outside this tree: a hand-built model of `ResourcesImpl.getQuantityText` run over icu4j's own
 * `PluralRules`, the same rules the platform's implementation reads. It is a measurement of the
 * platform and not a fact this tree holds: nothing here drives a third language. This file and
 * [me.strlnkv.mafia.app.archive.DateLanguageTest] check the two languages the app ships packs
 * for, on the JVM, and `:app` has no Robolectric, so `countingResources()`'s platform half —
 * the `createConfigurationContext` that hands the locale back to `Resources` — is called by no
 * test at all. What is guarded here is the wiring: that every count goes through that half and
 * that no file picks a language beside it.
 *
 * `common/ResourceLanguage.kt` closes it by asking the resources what language they are in —
 * [AppSourceTree.RESOURCE_LANGUAGE], the one key in the tree that is not visible text — and
 * handing that language back to the platform as a configuration. Three things must hold for
 * that to be true of the whole app rather than of one file, and none of them is expressible as
 * a type:
 *
 * - every pack the app ships fills the key, with its own language and not a neighbour's, and a
 *   pack merged over those — a build type's own — does not answer the question a second time;
 * - every count in the app is resolved through those resources: a registry written as "do this"
 *   and read **per call**, over every door a `<plurals>` has and not one spelling of one of
 *   them — `Resources.getQuantityString`, its `getQuantityText` twin and Compose's own
 *   `pluralStringResource`, which has no receiver to point anywhere and reads the device's
 *   configuration by construction — since a file may hold a second `Resources` for a hundred
 *   lawful reasons and it is the receiver of the call that decides the form;
 * - nothing anywhere else in `:app` names a language at all, which is the same statement seen
 *   from the other side and the one that catches the shape this task started from: three
 *   `DateTimeFormatter`s built from a hard-coded `Locale.Builder().setLanguage("ru")`. Its
 *   twin — a formatter built with *no* locale, which takes the machine's own — is a shape no
 *   pattern over a name can see, and belongs to [me.strlnkv.mafia.app.archive.DateLanguageTest],
 *   which drives the formatters instead.
 *
 * Read from [SourceLexer.Scan.codeView] throughout, and a match that starts inside a literal's
 * own text is dropped — so a call shape quoted in a KDoc or spelled out in a message, which
 * this file's own neighbours do several times, is prose and not a use.
 */
class ResourceLanguageTest {

    @Test
    fun `the scan reads real sources`() {
        assertTrue(sources.isNotEmpty(), "no Kotlin source found under either app source set")
        assertTrue(
            countSites.isNotEmpty(),
            "no <plurals> call found under ${AppSourceTree.MODULE} — the canary sees no source",
        )
        assertTrue(
            languageSites.isNotEmpty(),
            "nothing in :app names a language — the pattern below matches no call it was written for",
        )
    }

    @Test
    fun `every main pack names its own language`() {
        val wrong = AppSourceTree.RESOURCE_PACKS
            .filter { it.sourceSet == MAIN }
            .mapNotNull { pack ->
                val tag = AppSourceTree.declaredLocale(pack)?.toLanguageTag()
                when {
                    tag == null -> "${pack.path} fills no \"${AppSourceTree.RESOURCE_LANGUAGE}\" at all"
                    tag != pack.locale -> "${pack.path} declares \"$tag\" and is the \"${pack.locale}\" pack"
                    else -> null
                }
            }
        assertEquals(
            emptyList(),
            wrong,
            "a pack that names the wrong language hands every count and every date in it the wrong " +
                "rule, exactly as if the key were not there at all",
        )
    }

    /**
     * A build type's resources are merged *over* the main ones key by key, so an
     * [AppSourceTree.RESOURCE_LANGUAGE] written in `app/src/debug/res` wins over the main
     * pack's and nothing above would see it: the same decision, answered twice, in the file
     * whose answer nobody reads.
     */
    @Test
    fun `no pack outside the main source set answers the language question again`() {
        val second = AppSourceTree.RESOURCE_PACKS
            .filter { it.sourceSet != MAIN }
            .mapNotNull { pack ->
                val tag = AppSourceTree.declaredLocale(pack)?.toLanguageTag() ?: return@mapNotNull null
                "${pack.path} declares \"$tag\", overriding the \"${pack.locale}\" pack of $MAIN"
            }
        assertEquals(
            emptyList(),
            second,
            "the language of a locale is one decision and it is written in the main pack, which a " +
                "build type's own pack is merged over key by key",
        )
    }

    /**
     * The other half of the same sentence: a locale shipped only by a build type takes its words
     * from that build type's pack and its language from `values/`, since there is no main pack
     * of its own to fill the key — English's rule under another language's words.
     */
    @Test
    fun `every locale shipped has a pack in the main source set`() {
        val mainLocales = AppSourceTree.RESOURCE_PACKS.filter { it.sourceSet == MAIN }.map { it.locale }.toSet()
        val orphans = AppSourceTree.RESOURCE_PACKS
            .filter { it.sourceSet != MAIN && it.locale !in mainLocales }
            .map { "${it.path} ships the \"${it.locale}\" locale, which $MAIN has no pack for" }
        assertEquals(
            emptyList(),
            orphans,
            "a locale with no main pack fills no \"${AppSourceTree.RESOURCE_LANGUAGE}\" and reads the " +
                "default pack's — the quantity rule of one language over the words of another",
        )
    }

    /**
     * Per call, not per file: what decides the form is the receiver the count is called on, and
     * a file holding both [COUNTING_CALL]'s resources and a second `Resources` passed every
     * other check while pointing one count at the wrong one (Task 19, Stage 5, part B-1,
     * tester's finding 2).
     *
     * A name is bound if the file binds it, and bound *well* only if every binding of it in the
     * file is [COUNTING_CALL] — one binding out of two is the same defect wearing the same
     * name, which is what a second composable writing `val resources = LocalContext…resources`
     * beside the first walked through (tester's second round, finding 4). That every binding in
     * the file is read rather than the one in scope is as far as a reading of the text goes
     * without a compiler; what it cannot do is tell one function's `resources` from another's,
     * and requiring every one of them to name the same source is how that limit is made safe
     * rather than merely recorded.
     *
     * So the report names lines that are right, and says so here because it cannot say it
     * itself. A binding is read per file and per name, and the sentence a foreign one produces —
     * "… resolves a <plurals> on `resources`, which that file binds to [COUNTING_CALL] and also
     * to `Resources` — one name over two sources" — is written once for every call made on that
     * name in that file, the new one and each one that was already correct alike. A neighbour so
     * named is the second half of one defect and not a second defect: what is wrong is that the
     * name carries two sources, the repair is the binding, and both lines go green on it.
     */
    @Test
    fun `every count is resolved on the resources of its own pack`() {
        val wrong = countSites.mapNotNull { site ->
            val bindings = site.receiver?.let { bindingsOf(site, it) }.orEmpty()
            val foreign = bindings.filterNot { COUNTING_BINDING.containsMatchIn(it) }
            when {
                site.throughComposition ->
                    "${site.where} resolves a <plurals> with `${site.call}`, which reads the " +
                        "composition's own context and so the device's configuration — there is no " +
                        "receiver to point at $COUNTING_CALL"
                site.onCountingCall -> null
                site.receiver == null ->
                    "${site.where} resolves a <plurals> on a receiver that is not a name, so what it " +
                        "reads cannot be read here at all"
                foreign.size == bindings.size ->
                    "${site.where} resolves a <plurals> on `${site.receiver}`, which that file does " +
                        "not bind to $COUNTING_CALL"
                foreign.isNotEmpty() ->
                    "${site.where} resolves a <plurals> on `${site.receiver}`, which that file binds " +
                        "to $COUNTING_CALL and also to ${foreign.joinToString(", ") { "`$it`" }} — one " +
                        "name over two sources, and which of them this call reads cannot be read off " +
                        "the text"
                else -> null
            }
        }
        assertEquals(
            emptyList(),
            wrong,
            "Resources taken from the composition carry the device's configuration, and the quantity " +
                "rule is read off exactly that — so the form would follow a language none of the words " +
                "on the screen are written in",
        )
    }

    @Test
    fun `only the one file names a language`() {
        val elsewhere = languageSites.filter { it.first.name != OWNER }
            .map { (file, call) -> "${file.name}: $call" }
        assertEquals(
            emptyList(),
            elsewhere,
            "a language named anywhere but $OWNER is a language the code picked rather than the one " +
                "the resources resolved to — which is what put Russian month names on an English phone",
        )
        assertTrue(
            languageSites.any { it.first.name == OWNER },
            "$OWNER names no language at all — the pattern is no longer looking at the mechanism it guards",
        )
    }

    /**
     * The check above reads names, so a class renamed on the way in is a class it cannot see:
     * `import java.util.Locale as Lang` turns every `Locale.…` into `Lang.…` and the whole
     * pattern looks past it (Task 19, Stage 5, part B-1, tester's second round, finding 5).
     *
     * Refused for every file including [OWNER], which imports the class under its own name
     * today: an alias buys nothing here that a reader of one of these files wants, and a rule
     * with an exception in it is a rule about the exception.
     */
    @Test
    fun `no file renames a locale class on the way in`() {
        val aliased = sources.flatMap { (file, scan) ->
            ALIASED_LOCALE_IMPORT.findAll(scan.codeView)
                .map { "${file.name} imports ${it.groupValues[1]} as `${it.groupValues[2]}`" }
        }
        assertEquals(
            emptyList(),
            aliased,
            "a locale class under another name is a language named where no pattern over the class's " +
                "own name can see it",
        )
    }

    /** Every `:app` source, scanned once. */
    private val sources: List<Pair<File, SourceLexer.Scan>> by lazy {
        AppSourceTree.appFiles().map { it to SourceLexer.scan(it.readText()) }
    }

    /** One `<plurals>` call: where it stands, how it is spelled, and what it is called on. */
    private data class CountSite(
        val where: String,
        val call: String,
        val code: String,
        val spans: List<IntRange>,
        val receiver: String?,
        val onCountingCall: Boolean,
        val throughComposition: Boolean,
    )

    /** Every such call in `:app` — the call sites this guard is about, one record each. */
    private val countSites: List<CountSite> by lazy {
        sources.flatMap { (file, scan) ->
            val code = scan.codeView
            PLURALS_CALL.findAll(code)
                .filterNot { SourceLexer.isInsideLiteralText(it.range.first, scan.literalTextSpans) }
                .map { match ->
                    val line = 1 + code.substring(0, match.range.first).count { it == '\n' }
                    val before = code.substring(0, match.range.first)
                    CountSite(
                        where = "${file.name}:$line",
                        call = match.value.trim(),
                        code = code,
                        spans = scan.literalTextSpans,
                        receiver = RECEIVER.find(before)?.groupValues?.get(1),
                        onCountingCall = CALLED_DIRECTLY.containsMatchIn(before),
                        throughComposition = THROUGH_COMPOSITION.containsMatchIn(match.value),
                    )
                }
                .toList()
        }
    }

    /** Every place in `:app` where a language is named, whatever the file. */
    private val languageSites: List<Pair<File, String>> by lazy {
        sources.flatMap { (file, scan) ->
            NAMES_A_LANGUAGE.findAll(scan.codeView)
                .filterNot { SourceLexer.isInsideLiteralText(it.range.first, scan.literalTextSpans) }
                .map { file to it.value }
        }
    }

    /**
     * Every source the name [receiver] is bound to in [CountSite.code] — the initialiser of a
     * `val` or `var` of that name, and the declared type of a parameter of that name, each as
     * the text that follows it. A match opening inside a literal is prose, filtered the same
     * way a call is.
     *
     * Two shapes because they are two ways to hand a name a `Resources`, and the check above
     * asks that every one of them be [COUNTING_CALL]: a parameter is the one that carries a
     * receiver in from outside the file, where nothing here can follow it.
     */
    private fun bindingsOf(site: CountSite, receiver: String): List<String> {
        val name = Regex.escape(receiver)
        return listOf(VALUE_BINDING(name), PARAMETER_BINDING(name)).flatMap { pattern ->
            pattern.findAll(site.code)
                .filterNot { SourceLexer.isInsideLiteralText(it.range.first, site.spans) }
                .map { it.groupValues[1].trim() }
                .toList()
        }
    }

    private companion object {
        /** The one file allowed to name a language, by file name — `appFiles()` walks both source sets. */
        const val OWNER = "ResourceLanguage.kt"

        /** What every count must be resolved through. */
        const val COUNTING_CALL = "countingResources()"

        /** The source set the language of a locale is decided in. */
        const val MAIN = "main"

        /**
         * Every door a `<plurals>` is resolved through, anchored on the name of the call and not
         * on the id: requiring a literal `R.plurals.` after the bracket hid
         * `getQuantityString(nightId, …)` from the registry altogether (tester's second round,
         * finding 3), and the id needs no guarding of its own here — a call written in a KDoc or
         * quoted in a message is dropped by [SourceLexer.literalTextSpans] and by the comment
         * blanking before it.
         *
         * The name wherever it stands, which reaches past "a call on a `Resources`" in two
         * directions and deliberately in both. A *declaration* of a function so named matches,
         * and is reported as a `<plurals>` "on a receiver that is not a name"; a call of that
         * name on an object that is no `Resources` at all matches too, and is reported as a
         * receiver the file does not bind to [COUNTING_CALL]. Read the registry as "do this":
         * these three names are the platform's doors, and `:app` neither calls one on anything
         * but [COUNTING_CALL]'s resources nor hands one to a counter of its own. Nothing here
         * knows what type a receiver has — no compiler runs over these files — so a pattern
         * admitting only the real doors would be guessing at exactly what the check below reads
         * bindings in order to establish, and a second function of one of these names would make
         * every report the registry writes ambiguous to the reader it is written for.
         *
         * `getQuantityText` is `getQuantityString`'s own twin on [android.content.res.Resources],
         * and [androidx.compose.ui.res.pluralStringResource] is the second door entirely: it
         * resolves through `LocalContext`, which is the device's configuration — the very thing
         * the mechanism exists to stop being asked (tester's second round, finding 1).
         * `stringResource` is the ordinary reader of a `<string>` and only a `<plurals>` id
         * makes it a count, so it is taken here in the one spelling that says so.
         */
        val PLURALS_CALL = Regex(
            """\b(?:getQuantityString|getQuantityText|pluralStringResource)\s*\(""" +
                """|\bstringResource\s*\(\s*R\.plurals\.""",
        )

        /** Which of [PLURALS_CALL]'s doors read the composition's own context, receiverless. */
        val THROUGH_COMPOSITION = Regex("""^(?:pluralStringResource|stringResource)\b""")

        /**
         * What the call above is made on, read backwards from it: a name, or a dotted chain
         * ending in one. No match at all means an implicit receiver — a `Resources` in scope
         * that the call does not name — which is a violation of its own, since a receiver
         * nobody wrote is a receiver nobody chose.
         */
        val RECEIVER = Regex("""([A-Za-z_][\w.]*)\s*\.\s*$""")

        /** [COUNTING_CALL] called straight into the count, naming no variable at all. */
        val CALLED_DIRECTLY = Regex("""countingResources\(\)\s*\.\s*$""")

        /** A `val`/`var` of the given name, with the line its initialiser opens on. */
        val VALUE_BINDING: (String) -> Regex =
            { name -> Regex("""\b(?:val|var)\s+$name\b\s*(?::[^=\n]+)?=\s*([^\n]*)""") }

        /** A parameter of the given name, with the type it is declared as. */
        val PARAMETER_BINDING: (String) -> Regex =
            { name -> Regex("""[(,]\s*(?:vararg\s+)?$name\s*:\s*([^,)=\n]+)""") }

        /** What a binding read by either of the two above must be, for the name to be usable. */
        val COUNTING_BINDING = Regex("""^countingResources\s*\(""")

        /**
         * An import of a locale class under another name — the three classes [NAMES_A_LANGUAGE]
         * reads by name, and the one way to write a file it cannot read.
         */
        val ALIASED_LOCALE_IMPORT = Regex(
            """^import\s+(java\.util\.Locale|android\.os\.LocaleList|androidx\.core\.os\.LocaleListCompat)\s+as\s+(\w+)""",
            RegexOption.MULTILINE,
        )

        /**
         * Naming a language: any static of [java.util.Locale] — `forLanguageTag`, `getDefault`,
         * `Builder`, and the whole family of constants `ENGLISH`, `US`, `ROOT`, which the first
         * edition of this pattern spelled out three calls of and so let `Locale.ENGLISH` through
         * (Task 19, Stage 5, part B-1, tester's finding 1) — a locale list, or the composition's
         * own configuration. Each is a way to answer "what language is this?" without asking the
         * resources; each is anchored on the access rather than on the type name, because a
         * `Locale` merely passed along is the point of the mechanism and not a violation of
         * it. The member name is taken into the match so that the report names what was
         * written rather than the class it was written on.
         *
         * A configuration's locale list is taken in both spellings Kotlin offers for a Java
         * getter: `configuration.locales` is the property form, and `getLocales()` is the one
         * `ResourceLanguage.kt`'s own KDoc quotes from the platform's source, which is where
         * the next author will copy it from (tester's second round, finding 2). The getter is
         * anchored on its own name rather than on what it is called on, so a
         * `getConfiguration().getLocales()` written all the way through is caught as well.
         */
        val NAMES_A_LANGUAGE = Regex(
            """\bLocale\s*[(.]\s*\w*|\bLocaleList\s*[(.]\s*\w*|\bLocaleListCompat\b|\bLocalConfiguration\b""" +
                """|\.configuration\.locales\b|\bgetLocales\s*\(""",
        )
    }
}
