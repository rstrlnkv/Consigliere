package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **A call that formats a resource passes enough arguments for every locale's copy of it.**
 *
 * `lint`'s `StringFormatCount` — an error in this project since Task 19, Stage 3, part C
 * (`app/build.gradle.kts`) — compares a key's locales *with each other*, and `StringFormatMatches`
 * compares the argument's type with the conversion. Neither ever looks at how many arguments the
 * call passes: `String.format("%1$s and %2$s", one)` is a clean build and a
 * `MissingFormatArgumentException` on the phone, and `stringResource(id, one)` on a key whose
 * Russian copy reads `%2$s` is the same throw on exactly one of the two languages — the one the
 * author was not reading. Nothing in the tree saw it: the checks beside a screen build their
 * expectation from the very template they then format, so the expected side and the actual side
 * go short together.
 *
 * **Every locale, and the highest index rather than the count of slots.** A key's requirement is
 * the largest argument index *any* pack's copy of it reads ([AppSourceTree.highestSlot]) — the
 * five deliberate one-sided templates that carry `tools:ignore="StringFormatCount"`
 * (`archive_eliminated_template`, `night_claim_cased_template`, `night_verdict_not_template`,
 * `night_deed_cased_template`, `night_took_template`) are exactly the keys where one language
 * reads an index the other skips, and they are why the requirement cannot be read off one pack.
 * An English value written as `@string/…` is an alias, and its requirement is its target's, read
 * in the same pack, rather than the zero slots the reference itself holds.
 *
 * **What counts as formatting, and what is merely reading.** `stringResource(R.string.x)` with no
 * arguments at all is this tree's deliberate idiom, not a defect: a `…Words` object is built in a
 * composable and keeps the template unresolved because the value is not known until a game is
 * read, and `String.format` fills it at the call site. So a bare `stringResource` is not a
 * formatting call, and the site that formats the name it was bound to is. That exemption belongs
 * to `stringResource` and to nothing else — `getString` is called on a `Context` at a use site
 * and `getQuantityString` resolves and returns, so a bare read at either puts the raw `%1$d` on
 * the screen and both are judged whether they pass arguments or not.
 *
 * **What a text can and cannot follow.** The key behind a `.format` receiver is read by binding
 * the name across `:app`: `readFailedTemplate = stringResource(R.string.archive_read_failed_template)`
 * in `archive/ArchiveWords.kt` is what `words.readFailedTemplate.format(…)` in
 * `archive/ArchiveViewModel.kt` formats. A name bound to no such read is a parameter or a value
 * from outside the module — `IntroRhythm.cue(cueTemplate, roleName)` takes its template as an
 * argument — and this check says nothing about it rather than guessing. A name bound to several
 * keys is judged when every one of them reads the same number of arguments, since the question
 * asked has one answer then; where they disagree the text genuinely cannot say which key the
 * call formats, and that is reported rather than skipped.
 *
 * Read through [SourceLexer.Scan.codeView], with a match opening inside a literal's own text
 * dropped — a call shape quoted in a KDoc is prose, and this file's own neighbours quote several.
 */
class FormatArityTest {

    @Test
    fun `the scan reads real sources, real resources and every door it was written for`() {
        assertTrue(sources.isNotEmpty(), "no Kotlin source found under either app source set")
        assertTrue(
            requiredByKey.isNotEmpty(),
            "no <string>/<plurals> value read from any resource pack — the arity table is empty, " +
                "and every call below would be judged against nothing",
        )
        assertTrue(
            requiredByKey.values.any { it > 0 },
            "no resource in the tree reads a format argument at all — the pattern " +
                "${AppSourceTree.FORMAT_SLOT} no longer finds a placeholder it was written for",
        )
        val silent = Door.entries.filter { door -> sites.none { it.door == door } }
        assertEquals(
            emptyList(),
            silent,
            "no call site found for these doors: a pattern that matches nothing judges nothing, " +
                "and this check would go green over every call made through them",
        )
    }

    @Test
    fun `every call formatting a resource passes an argument for its highest slot`() {
        val short = sites.mapNotNull { site ->
            val required = site.required ?: return@mapNotNull null
            if (site.arguments >= required) {
                null
            } else {
                "${site.where}: ${site.call} formats ${site.key}, which reads argument $required in " +
                    "${site.deepestPack}, and passes ${site.arguments}"
            }
        }
        assertEquals(
            emptyList(),
            short,
            "a call that passes fewer arguments than its resource reads throws " +
                "MissingFormatArgumentException where the phone reads that locale — and on the " +
                "locale the author was not reading, nothing in the build says so",
        )
    }

    /**
     * The other half of the reading above: a receiver this check resolved to two keys that
     * disagree about how many arguments they take is a call whose requirement cannot be read off
     * the text at all. Reported rather than skipped, and reported as the naming it is — the
     * repair is the name, and the site goes green on it. None exists today; the sentence is
     * written for the day one does.
     */
    @Test
    fun `no formatting call names a template that stands for two different arities`() {
        val ambiguous = sites.filter { it.candidates.size > 1 && it.required == null }.map { site ->
            "${site.where}: ${site.call} formats `${site.receiver}`, which :app binds to " +
                site.candidates.entries.sortedBy { it.key }.joinToString(", ") { "${it.key} (${it.value} argument(s))" } +
                " — which of them this call fills cannot be read off the text"
        }
        assertEquals(
            emptyList(),
            ambiguous,
            "one template name over two keys of different arity: rename one of them, so that the " +
                "call and the resource behind it can be read together",
        )
    }

    // ── What is read ────────────────────────────────────────────────────────────────────────

    /** Every `:app` source, scanned once — both source sets, in path order. */
    private val sources: List<Pair<File, SourceLexer.Scan>> by lazy {
        AppSourceTree.appFiles().map { it to SourceLexer.scan(it.readText()) }
    }

    /**
     * The highest argument index each key reads, over every pack that declares it. An alias
     * (`@string/…`) is resolved inside its own pack first: the reference holds no slot of its
     * own and would otherwise lower the answer for the language that writes it.
     */
    private val requiredByKey: Map<String, Int> by lazy {
        val byPack = AppSourceTree.RESOURCE_PACKS.associateWith { pack ->
            AppSourceTree.entriesOf(pack).groupBy { it.key }
        }
        val required = mutableMapOf<String, Int>()
        for ((_, entries) in byPack) {
            for ((key, group) in entries) {
                val slots = group.maxOf { entry -> slotsOf(entry, entries) }
                required[key] = maxOf(required[key] ?: 0, slots)
            }
        }
        required
    }

    /** Which pack made a key's requirement what it is — named in the report, so the reader can look. */
    private val deepestPackOf: Map<String, String> by lazy {
        val deepest = mutableMapOf<String, Pair<String, Int>>()
        for (pack in AppSourceTree.RESOURCE_PACKS) {
            val entries = AppSourceTree.entriesOf(pack).groupBy { it.key }
            for ((key, group) in entries) {
                val slots = group.maxOf { entry -> slotsOf(entry, entries) }
                val standing = deepest[key]
                if (standing == null || slots > standing.second) deepest[key] = pack.path to slots
            }
        }
        deepest.mapValues { it.value.first }
    }

    /**
     * One entry's own requirement, following an alias to the key it names **inside the same
     * pack**: `over_killed_at_f` is `@string/over_killed_at_m` in `values/`, and an alias read
     * as its literal text takes no argument at all. One hop only — an alias of an alias would
     * read as zero, and there is none; a chain is a conversation, not a deeper walk.
     */
    private fun slotsOf(
        entry: AppSourceTree.ResourceEntry,
        entries: Map<String, List<AppSourceTree.ResourceEntry>>,
    ): Int {
        val value = AppSourceTree.aapt2Value(entry.raw)
        val target = ALIAS.find(value.trim())?.groupValues?.get(1) ?: return AppSourceTree.highestSlot(value)
        val aliased = entries[target] ?: return 0
        return aliased.maxOf { AppSourceTree.highestSlot(AppSourceTree.aapt2Value(it.raw)) }
    }

    /**
     * Every name `:app` binds to a bare `stringResource(R.string.<key>)`, with the keys bound
     * to it — read across the whole module and not per file, because the binding and the
     * `.format` that fills it are deliberately in different files: the `…Words` object is built
     * beside its screen and read by a view model and by plain functions that have no `Context`.
     */
    private val keysByName: Map<String, Set<String>> by lazy {
        val bound = mutableMapOf<String, MutableSet<String>>()
        for ((_, scan) in sources) {
            for (match in codeMatches(BINDING, scan)) {
                bound.getOrPut(match.groupValues[1]) { mutableSetOf() } += match.groupValues[2]
            }
        }
        bound
    }

    // ── The call sites ──────────────────────────────────────────────────────────────────────

    /** Which platform door a site goes through — [Door.entries] is the canary's own registry. */
    private enum class Door { STRING_RESOURCE, GET_STRING, GET_QUANTITY_STRING, FORMAT, STRING_FORMAT }

    private data class Site(
        val where: String,
        val call: String,
        val door: Door,
        val key: String,
        val receiver: String?,
        val arguments: Int,
        val candidates: Map<String, Int>,
        val required: Int?,
        val deepestPack: String,
    )

    /**
     * Every site in `:app` that fills a resource's placeholders. A door that reads an id
     * straight out of the call carries its key; a `.format` carries the name of what it fills,
     * and the key is looked up through [keysByName].
     */
    private val sites: List<Site> by lazy {
        sources.flatMap { (file, scan) ->
            val code = scan.codeView
            fun at(offset: Int) = "${file.name}:${1 + code.substring(0, offset).count { it == '\n' }}"

            val byId = codeMatches(ID_DOOR, scan).mapNotNull { match ->
                val door = when (match.groupValues[1]) {
                    "stringResource" -> Door.STRING_RESOURCE
                    "getString" -> Door.GET_STRING
                    else -> Door.GET_QUANTITY_STRING
                }
                // The match ends on the key, not on the bracket: the argument list opens at the
                // one `(` between the door's name and the id it was matched by.
                val open = code.indexOf('(', match.range.first)
                val passed = SourceLexer.argumentsAt(code, open) ?: return@mapNotNull null
                val key = match.groupValues[3]
                // The count a `<plurals>` selects by is not a format argument: the platform
                // reads it to pick the item and passes only what follows into the formatter.
                val formatArgs = if (door == Door.GET_QUANTITY_STRING) passed.drop(2) else passed.drop(1)
                // `stringResource` alone keeps the "hand the template on" exemption, and it keeps
                // it because that is where the exemption lives: a `…Words` object is built in a
                // composable, out of `stringResource`, and deliberately holds its templates
                // unresolved. `getString` is called on a `Context` at a use site, where a bare
                // read puts the raw `%1$d` on the screen — proven: the same mutation at three
                // doors was caught at two while `getString(R.string.…)` with its argument
                // dropped went green under the wider exemption.
                if (door == Door.STRING_RESOURCE && formatArgs.isEmpty()) return@mapNotNull null
                siteOf(at(match.range.first), match.value.trim(), door, key, null, formatArgs.size)
            }

            val byName = codeMatches(FORMAT_DOOR, scan).mapNotNull { match ->
                val passed = SourceLexer.argumentsAt(code, match.range.last) ?: return@mapNotNull null
                val receiver = match.groupValues[1].substringAfterLast('.')
                val chained = CHAINED_ID.find(match.groupValues[1])?.groupValues?.get(1)
                val candidates = chained?.let { setOf(it) } ?: keysByName[receiver] ?: return@mapNotNull null
                siteOf(
                    at(match.range.first),
                    match.value.trim(),
                    Door.FORMAT,
                    candidates.first(),
                    receiver,
                    passed.size,
                    candidates,
                )
            }

            val byTemplate = codeMatches(STRING_FORMAT_DOOR, scan).mapNotNull { match ->
                val passed = SourceLexer.argumentsAt(code, match.range.last) ?: return@mapNotNull null
                if (passed.isEmpty()) return@mapNotNull null
                val receiver = passed.first().substringAfterLast('.').trim()
                val candidates = keysByName[receiver] ?: return@mapNotNull null
                siteOf(
                    at(match.range.first),
                    "String.format($receiver, …)",
                    Door.STRING_FORMAT,
                    candidates.first(),
                    receiver,
                    passed.size - 1,
                    candidates,
                )
            }

            byId + byName + byTemplate
        }
    }

    /**
     * One [Site], with its requirement resolved: the one key's, or — where a name stands for
     * several — theirs when they agree and `null` when they do not, which is what the ambiguity
     * check above reports.
     */
    private fun siteOf(
        where: String,
        call: String,
        door: Door,
        key: String,
        receiver: String?,
        arguments: Int,
        candidates: Set<String> = setOf(key),
    ): Site {
        val arities = candidates.associateWith { requiredByKey[it] ?: 0 }
        val required = arities.values.distinct().singleOrNull()
        return Site(
            where = where,
            call = call,
            door = door,
            key = if (candidates.size == 1) key else candidates.sorted().joinToString("/"),
            receiver = receiver,
            arguments = arguments,
            candidates = arities,
            required = required,
            deepestPack = deepestPackOf[key] ?: "no pack",
        )
    }

    // ── Reading Kotlin without a compiler ───────────────────────────────────────────────────

    /** [regex] over the comment-blanked source, minus every match opening inside a literal's text. */
    private fun codeMatches(regex: Regex, scan: SourceLexer.Scan): List<MatchResult> =
        regex.findAll(scan.codeView)
            .filterNot { SourceLexer.isInsideLiteralText(it.range.first, scan.literalTextSpans) }
            .toList()

    private companion object {
        /**
         * A door that names its resource in the call itself. Anchored on the call and on the id
         * together — `stringResource(` alone would take a call on a `MainMenu.clubRes`-style id
         * held in a value, which carries no key this reading can follow, and the bare name
         * `stringResource` would take a KDoc's mention of it.
         */
        val ID_DOOR = Regex("""\b(stringResource|getString|getQuantityString)\s*\(\s*R\.(string|plurals)\.(\w+)\b""")

        /** `<something>.format(` — the receiver is group 1, dotted chain and all. */
        val FORMAT_DOOR = Regex("""\b([A-Za-z_][\w.]*(?:\([^()]*\))?)\s*\.\s*format\s*\(""")

        /** `String.format(` — the template is the call's own first argument. */
        val STRING_FORMAT_DOOR = Regex("""\bString\s*\.\s*format\s*\(""")

        /** A [FORMAT_DOOR] receiver that reads its own id: `stringResource(R.string.x).format(…)`. */
        val CHAINED_ID = Regex("""^stringResource\(\s*R\.string\.(\w+)\s*\)$""")

        /**
         * A name bound to a bare read of a `<string>` — what a `.format` elsewhere fills. Group 1
         * is the name, group 2 the key.
         *
         * The name is taken from where a name is *declared* and never from wherever a word
         * stands before the `=`: a `fun refusalReasonUnknown(): String = stringResource(…)` reads
         * as binding `String` to that key under a looser pattern, and then every `String.format(`
         * in the module resolves to it — which is exactly what the first run of this check
         * reported, thirteen files' worth. So the four places a name can be declared are
         * enumerated (a `val`, a `var`, a function, and a named argument, which opens a line or
         * follows a bracket or a comma) rather than assumed to be "the word before the equals".
         */
        val BINDING = Regex(
            """(?:\bval\s+|\bvar\s+|\bfun\s+|[(,]\s*|^[ \t]*)(\w+)\s*(?:\([^)]*\))?\s*""" +
                """(?::\s*[\w.<>?]+\s*)?=\s*stringResource\(\s*R\.string\.(\w+)\s*\)""",
            RegexOption.MULTILINE,
        )

        /** A value that is a reference to another key rather than text of its own. */
        val ALIAS = Regex("""^@string/(\w+)$""")

    }
}
