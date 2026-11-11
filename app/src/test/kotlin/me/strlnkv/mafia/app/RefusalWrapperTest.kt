package me.strlnkv.mafia.app

import java.io.File
import me.strlnkv.mafia.engine.EventCodec
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.RoleCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The engine's refusals are English since Task 19, Stage 5, part A, and the owner accepted that
 * on one condition: on screen they stand inside `:app`'s own localized wrapper. This file holds
 * the condition, on the caller and on the words.
 *
 * Part B widened the condition from the engine's own refusals to `:data`'s, and gave the app one
 * door for both: `common/Refusal.kt`'s `reasonOf(failure, unknown)`. The first two rules below
 * are that door written as a registry — "here is who may", enumerated, with no list of
 * exceptions — rather than as a description of the one shape a mistake happened to take. The
 * shape they replaced (`a …Template.format(x.message` call has a non-empty `?:`) was a regex
 * trying to evaluate an arbitrary Kotlin expression, and said so in its own words; it saw
 * `x.message ?: y` and nothing else, so the two nearest synonyms — `x.localizedMessage`, and the
 * binder itself interpolated bare as `"…: $broken"` — walked past it green. A probe sitting in
 * `NightViewModel.kt` proved exactly that, and both are now the first thing these rules catch.
 *
 * 1. `.message` and `.localizedMessage` are read in **one** file, `common/Refusal.kt`. Not "read
 *    through a template" — read at all: whatever a site does with the text afterwards, the
 *    decision about what an exception says to the host is taken in one place, and a second place
 *    taking it is the defect however tidily it frames the answer.
 * 2. A caught failure reaches text only as the **first argument of `reasonOf(`**. "Reaches text"
 *    is two things, both anchored on a construct and not on a name: the failure interpolated
 *    into a string literal, and the failure standing anywhere inside a `.format(` call's own
 *    arguments. "A caught failure" is likewise two things, and the second is the repair round's
 *    own hole: a binder caught here — `catch (x: …)`, `getOrElse { x ->`, `onFailure { x ->` —
 *    **and** a `Throwable` caught in a lower module, stored in a field and handed over the
 *    boundary, which `:app` reads as `problem.cause` with no `catch (` anywhere near it. The
 *    second half is derived from `:data`'s own declarations ([throwableCarriers]) and not
 *    written down here, so `.format(id, problem.cause.toString())` — green under the first half
 *    alone, and named as a hole by the engineer — is inside the registry.
 * 3. Every template a `reasonOf(` call is formatted into is bound to a resource whose value, in
 *    both languages, holds exactly one `%1$s` — so a real refusal comes out whole and framed,
 *    not swallowed by a template that lost its slot. It follows only the single-argument shape;
 *    `settings/ImportProblemCapTest` is what holds the multi-argument templates, by driving
 *    them in both languages instead of reading them.
 * 4. Nothing under `:data` names a caught failure's own words at all — neither `.message` nor a
 *    binder reaching text by any of the four constructs. There is no `reasonOf(` down there to
 *    go through: a sentence built in `:data` is one `:app` cannot cap, localize or refuse, and
 *    that is exactly what the repair round took out of `DataImport`.
 *
 * What `reasonOf` then *does* with a null or blank message is behaviour and not text, and is
 * held where behaviour is held: `DataRefusalMessageTest` drives seven display sites through the
 * real `:data` seam and requires the fallback word itself on screen. Nothing here restates it —
 * a regex over source cannot evaluate `?:`'s right-hand side, and the old rule's attempt to is
 * what made it a description of one mutation.
 *
 * Rules 1 and 2 read every `.kt` file of `app/src/main/kotlin` and `app/src/debug/kotlin`
 * ([AppSourceTree.appFiles]) and rule 4 every `.kt` file of [AppSourceTree.DATA_MODULE], so a
 * display site the next screen adds joins by being there and
 * not by being named; there is no list of sites to keep. Each rule carries its own canary, since
 * a scan that finds nothing goes green on everything. [SourceLexer] tells a file's code from its
 * prose: a comment is blanked, and a call shape quoted inside a string literal is not a call —
 * while a `${…}` hole is code the moment it opens, which is why raw glue wearing a string's
 * quotes stays visible.
 */
class RefusalWrapperTest {

    @Test
    fun `an exception's own message is read in one file and nowhere else`() {
        val elsewhere = mutableListOf<String>()
        var insideTheDoor = 0
        for (file in AppSourceTree.appFiles()) {
            val scanned = scanOf(file)
            val reads = codeMatches(MESSAGE_MEMBER, scanned)
            if (reads.isEmpty()) continue
            if (file.path.endsWith(REFUSAL_DOOR)) {
                insideTheDoor += reads.size
                continue
            }
            reads.mapTo(elsewhere) {
                "${file.path}:${lineOf(scanned.codeView, it.range.first)} ${it.value.trim()}"
            }
        }

        assertTrue(
            insideTheDoor > 0,
            "no `.message` read inside $REFUSAL_DOOR — either the door moved or this check is " +
                "looking at nothing, and an empty registry is green on everything",
        )
        assertEquals(
            emptyList(),
            elsewhere,
            "an exception's message is read outside $REFUSAL_DOOR — one place decides what a " +
                "failure says to the host, and `reasonOf(failure, unknown)` is that place",
        )
    }

    @Test
    fun `a caught failure reaches text only through reasonOf`() {
        val carriers = throwableCarriers()
        assertTrue(
            carriers.isNotEmpty(),
            "no `val <member>: Throwable` declared anywhere under ${AppSourceTree.DATA_MODULE} — the " +
                "carried half of this rule is derived from those declarations and is looking at nothing",
        )

        val bare = mutableListOf<String>()
        var throughTheDoor = 0
        var carriedThroughTheDoor = 0
        var binderCount = 0
        var carrierCount = 0
        for (file in AppSourceTree.appFiles()) {
            val scanned = scanOf(file)
            val binders = codeMatches(CAUGHT_BINDER, scanned)
                .mapNotNull { match -> match.groupValues.drop(1).firstOrNull { it.isNotEmpty() } }
                .toSet()
            val carried = carriers
                .filter { carrier -> codeMatches(Regex("""\b${carrier.owner}\b"""), scanned).isNotEmpty() }
                .map { it.member }
                .toSet()
            if (binders.isEmpty() && carried.isEmpty()) continue
            binderCount += binders.size
            carrierCount += carried.size

            val failures = binders.map(Regex::escape) + carried.map { member -> memberChain(member) }
            val carriedOnly = carried.map { member -> Regex(memberChain(member)) }

            val firstArgumentOfReasonOf = codeMatches(REASON_OF, scanned).map { it.range.last + 1 }.toSet()
            for ((offset, how) in textReaches(scanned, failures)) {
                if (offset in firstArgumentOfReasonOf) {
                    throughTheDoor++
                    if (carriedOnly.any { it.matchesAt(scanned.codeView, offset) }) carriedThroughTheDoor++
                } else {
                    bare += "${file.path}:${lineOf(scanned.codeView, offset)} $how"
                }
            }
        }

        assertTrue(
            binderCount > 0,
            "no `catch (x: …)`, `getOrElse { x ->` or `onFailure { x ->` found anywhere under " +
                "${AppSourceTree.MODULE} or ${AppSourceTree.DEBUG_MODULE} — this check is looking at nothing",
        )
        assertTrue(
            carrierCount > 0,
            "no file under ${AppSourceTree.MODULE} or ${AppSourceTree.DEBUG_MODULE} names a type that " +
                "declares a `Throwable` member ($carriers) — the carried half of this rule is switched off",
        )
        assertTrue(
            throughTheDoor > 0,
            "no caught failure reaches text through `reasonOf(` anywhere under ${AppSourceTree.MODULE} " +
                "or ${AppSourceTree.DEBUG_MODULE} — the rule below would pass over a tree with no wrapper in it",
        )
        assertTrue(
            carriedThroughTheDoor > 0,
            "no `Throwable` member carried over the module boundary ($carriers) reaches text through " +
                "`reasonOf(` — the carried half of this rule is looking at nothing",
        )
        assertEquals(
            emptyList(),
            bare,
            "a caught failure reaches the screen without going through `reasonOf(` — the engine's and " +
                ":data's refusals are English, and what the host reads of one is decided in one place",
        )
    }

    @Test
    fun `no module below app names a caught failure's own words`() {
        val files = AppSourceTree.files(AppSourceTree.DATA_MODULE)
        assertTrue(
            files.isNotEmpty(),
            "no Kotlin source under ${AppSourceTree.DATA_MODULE} — a scan that finds nothing is green " +
                "on everything, and this rule would then be one",
        )

        val reads = mutableListOf<String>()
        val reaches = mutableListOf<String>()
        var binderCount = 0
        for (file in files) {
            val scanned = scanOf(file)
            codeMatches(MESSAGE_MEMBER, scanned).mapTo(reads) {
                "${file.path}:${lineOf(scanned.codeView, it.range.first)} ${it.value.trim()}"
            }
            val binders = codeMatches(CAUGHT_BINDER, scanned)
                .mapNotNull { match -> match.groupValues.drop(1).firstOrNull { it.isNotEmpty() } }
                .toSet()
            if (binders.isEmpty()) continue
            binderCount += binders.size
            textReaches(scanned, binders.map(Regex::escape)).mapTo(reaches) { (offset, how) ->
                "${file.path}:${lineOf(scanned.codeView, offset)} $how"
            }
        }

        assertTrue(
            binderCount > 0,
            "no `catch (x: …)`, `getOrElse { x ->` or `onFailure { x ->` anywhere under " +
                "${AppSourceTree.DATA_MODULE} — the second half of this rule is looking at nothing",
        )
        assertEquals(
            emptyList(),
            reads,
            "${AppSourceTree.DATA_MODULE} reads an exception's own message — `:data` decides *what* is " +
                "wrong and carries the `Throwable` itself; how much of its words the host reads is " +
                "`:app`'s decision, taken in $REFUSAL_DOOR and nowhere else",
        )
        assertEquals(
            emptyList(),
            reaches,
            "${AppSourceTree.DATA_MODULE} turns a caught failure into text — a sentence built here is a " +
                "sentence `:app` cannot cap, cannot localize and cannot refuse",
        )
    }

    /**
     * Every `val <member>: Throwable` declared under [AppSourceTree.DATA_MODULE], as the
     * top-level type that owns it and the member's own name — `DataImport` and `cause` today.
     *
     * Read from the declaration rather than written here [[how-the-checking-is-arranged#What makes a check]], and this is what makes the
     * rule above a registry rather than a description of one call site: a caught failure stored
     * in a field and handed across the module boundary is still a caught failure, and `:app`
     * reads it as `problem.cause` where no `catch (` stands anywhere near. [CAUGHT_BINDER] sees
     * only the local shape, so `.format(id, problem.cause.toString())` walked past it green —
     * the engineer named that hole himself. The next `Throwable` field `:data` adds joins by
     * being declared, with nobody writing its name into a test.
     *
     * The owner is the **top-level** type of the declaring file (the nearest type declaration
     * starting at column 0), and the rule is switched on only in the `:app` files that name it.
     * Not the innermost type: `Unreadable` is also the name of `ArchiveOutcome`'s and
     * `StatsViewModel.Read`'s own variants, and `EndingCause` is a plain enum reached as
     * `ending.cause` in `archive/ArchiveText.kt` — keyed on the innermost name, the rule would
     * fire on a homonym in a file that has never seen a `Throwable`.
     */
    private fun throwableCarriers(): List<Carrier> =
        AppSourceTree.files(AppSourceTree.DATA_MODULE).flatMap { file ->
            val scanned = scanOf(file)
            val owners = TOP_LEVEL_TYPE.findAll(scanned.codeView)
                .map { it.range.first to it.groupValues[1] }
                .toList()
            codeMatches(THROWABLE_MEMBER, scanned).mapNotNull { declaration ->
                owners.lastOrNull { it.first < declaration.range.first }
                    ?.let { (_, owner) -> Carrier(owner, declaration.groupValues[1]) }
            }
        }.distinct()

    /** A type that owns a [Throwable] member, and the member's own name. */
    private data class Carrier(val owner: String, val member: String)

    /**
     * `<anything>.<member>` — the receiver chain included, so the match starts where the whole
     * expression starts and can be compared with the offset [REASON_OF] hands back for its own
     * first argument. Written as a pattern over the chain and not as a bare `\.cause`, because
     * `reasonOf(problem.cause, …)`'s first argument begins at `problem` and not at the dot.
     */
    private fun memberChain(member: String): String =
        """\w+(?:\s*\.\s*\w+)*\s*\.\s*${Regex.escape(member)}"""

    @Test
    fun `every template a refusal is formatted into carries it whole in both languages`() {
        val refusals = listOf(
            runCatching { EventCodec.decode("not a record") }.exceptionOrNull(),
            runCatching { Game.from(emptyList()) }.exceptionOrNull(),
            runCatching { Game(RoleCatalog.builtIn()).finish() }.exceptionOrNull(),
        ).map { failure ->
            assertTrue(
                failure is IllegalArgumentException || failure is IllegalStateException,
                "the engine did not refuse with the types MafiaApp.move branches on: $failure",
            )
            failure.message!!
        }

        val bindingFiles = BINDINGS.map(AppSourceTree::file)
        val keys = AppSourceTree.appFiles().flatMap { file ->
            val scanned = scanOf(file)
            codeMatches(WRAPPED, scanned).map { call ->
                val template = call.groupValues[1]
                val binding = Regex("""\b$template\s*=\s*stringResource\(R\.string\.(\w+)\)""")
                // Every key bound under this name, across the site itself and every binding
                // file — not the first one found: two same-named templates declared in two
                // binding files (`player…`/`role…` names exist precisely to keep this from
                // happening) would otherwise let `firstNotNullOfOrNull` read whichever file
                // happened to come first and call it a pass. `file` is de-duplicated against
                // [bindingFiles] rather than the already-scanned source against a re-scan of
                // itself: a site that is also its own binding file (`MafiaApp.kt` binds
                // templates for more than one screen) must not have its own bindings counted
                // twice.
                val bound = (listOf(file) + bindingFiles).distinct()
                    .flatMap { source -> codeMatches(binding, scanOf(source)).map { it.groupValues[1] } }
                assertEquals(
                    1,
                    bound.size,
                    "${file.path} formats into $template, bound $bound times across ${file.path} and " +
                        "$bindingFiles — expected exactly one",
                )
                bound.single()
            }
        }.distinct()
        assertTrue(keys.isNotEmpty(), "no template found at any display site — this check is looking at nothing")

        // Every language the app ships, through [AppSourceTree.eachLanguage], rather than the
        // two-entry list this file used to write out: the same loop stood here, in
        // `roles/RoleIdRefusalTest` and in `archive/DateLanguageTest`, three copies of it, and a
        // pack added to the tree would have been outside all three. The helper names the
        // language in the failure, which the copy had to spell into every message itself.
        AppSourceTree.eachLanguage { language ->
            for (key in keys) {
                val template = language.string(key)
                assertEquals(
                    listOf("%1\$s"),
                    AppSourceTree.FORMAT_SLOT.findAll(template).map { it.value }.toList(),
                    "$key must hold exactly one %1\$s slot for the refusal: \"$template\"",
                )
                for (refusal in refusals) {
                    val shown = template.format(refusal)
                    assertTrue(
                        refusal in shown && shown.length > refusal.length,
                        "$key does not frame the refusal whole: \"$shown\"",
                    )
                }
            }
        }
    }

    /** One file's [SourceLexer.Scan], read once per file per call site above. */
    private fun scanOf(file: File) = SourceLexer.scan(file.readText())

    /**
     * [regex] over [scan]'s comment-blanked source, dropping any match that starts inside a
     * literal's own text (see this file's own KDoc) — a call shape quoted as documentation is
     * not a call, and [SourceLexer.literalTextSpans] is what tells the two apart.
     */
    private fun codeMatches(regex: Regex, scan: SourceLexer.Scan): List<MatchResult> =
        regex.findAll(scan.codeView).filterNot { SourceLexer.isInsideLiteralText(it.range.first, scan.literalTextSpans) }.toList()

    private fun lineOf(code: String, offset: Int): Int = code.substring(0, offset).count { it == '\n' } + 1

    /**
     * Every place one of [binders] reaches text in [scan], as `offset to a readable reason`.
     *
     * Four constructs, and a construct each time rather than a bare name — they are one family,
     * every member of it being "make a string out of the failure":
     *
     * - **interpolated** into a string literal, `"…: $broken"` or `"…: ${broken.localizedMessage}"`;
     * - **`.toString()`** on the binder, which is what interpolation compiles to and would
     *   otherwise be the one brother of it left standing;
     * - **concatenated** with a string literal, `"…: " + broken`, the same thing written with an
     *   operator;
     * - standing anywhere inside a **`.format(` call's own arguments**.
     *
     * The first three are read straight off [SourceLexer.Scan.codeView] and not through
     * [codeMatches], because a bare `$x` *is* a literal's own text by the lexer's reckoning and
     * filtering it as prose would hide exactly the shape this rule exists for; outside a string,
     * a `$` before an identifier is not Kotlin at all, so there is nothing else for the pattern
     * to hit.
     */
    private fun textReaches(scan: SourceLexer.Scan, failures: List<String>): List<Pair<Int, String>> {
        val alternation = failures.sorted().joinToString("|")
        val found = mutableListOf<Pair<Int, String>>()

        val interpolated = Regex("""[$]\{?\s*($alternation)\b""")
        interpolated.findAll(scan.codeView).mapTo(found) { match ->
            match.groups[1]!!.range.first to "`${match.value}` — a caught failure interpolated bare"
        }

        val stringified = Regex("""\b($alternation)\s*\.\s*toString\s*\(""")
        stringified.findAll(scan.codeView).mapTo(found) { match ->
            match.groups[1]!!.range.first to "`${match.value}` — a caught failure turned into text by hand"
        }

        val glued = Regex("""["]\s*\+\s*($alternation)\b|\b($alternation)\s*\+\s*["]""")
        glued.findAll(scan.codeView).mapTo(found) { match ->
            val binder = match.groups[1] ?: match.groups[2]!!
            binder.range.first to "`${match.value.trim()}` — a caught failure glued to a string literal"
        }

        val name = Regex("""\b($alternation)\b""")
        for (call in codeMatches(FORMAT_CALL, scan)) {
            val arguments = argumentRange(scan, call.range.last)
            name.findAll(scan.codeView.substring(arguments)).mapTo(found) { match ->
                (arguments.first + match.range.first) to
                    "`${match.value}` inside a .format(…) argument list — not the first argument of reasonOf("
            }
        }

        return found.distinctBy { it.first }.sortedBy { it.first }
    }

    /**
     * The characters between the `(` at [openParen] and the `)` that closes it — parentheses
     * inside a literal's own text not counted, so `format("(")` does not run the scan off the
     * end of the call. Balancing rather than "up to the next `)`": a nested call is the ordinary
     * case here, `format(reasonOf(x, y))` being the shape the rule permits.
     */
    private fun argumentRange(scan: SourceLexer.Scan, openParen: Int): IntRange {
        var depth = 0
        var i = openParen
        while (i < scan.codeView.length) {
            if (!SourceLexer.isInsideLiteralText(i, scan.literalTextSpans)) {
                when (scan.codeView[i]) {
                    '(' -> depth++
                    ')' -> {
                        depth--
                        if (depth == 0) return (openParen + 1) until i
                    }
                }
            }
            i++
        }
        return (openParen + 1) until scan.codeView.length
    }

    private companion object {
        /** Where a template read through `words.` is bound to its resource. */
        val BINDINGS = listOf(
            "app/src/main/kotlin/me/strlnkv/mafia/app/archive/ArchiveWords.kt",
            "app/src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt",
            "app/src/main/kotlin/me/strlnkv/mafia/app/club/ClubActivity.kt",
            "app/src/main/kotlin/me/strlnkv/mafia/app/roles/RoleWords.kt",
            "app/src/main/kotlin/me/strlnkv/mafia/app/stats/StatsActivity.kt",
        )

        /**
         * The one file that may read an exception's own message: `common/Refusal.kt`, whose
         * `reasonOf(failure, unknown)` is the door every display site goes through. Named as a
         * path suffix and not as a class name, because what the registry enumerates is a file.
         */
        const val REFUSAL_DOOR = "app/src/main/kotlin/me/strlnkv/mafia/app/common/Refusal.kt"

        /**
         * A read of an exception's own words: `.message` or `.localizedMessage`, anchored on the
         * member access and closed at the end (`\b`) so `.messages` or `.messageTemplate` is a
         * different name and not a hit. `localizedMessage` is here because it is `.message`'s
         * exact synonym on the JVM and the old rule, which named only the first, was walked past
         * by the second.
         */
        val MESSAGE_MEMBER = Regex("""\.\s*(message|localizedMessage)\b""")

        /**
         * Where a failure is bound: a `catch` branch, or the lambda parameter of `Result`'s own
         * two readers. Anchored on the branch and on the call — `catch (` and `getOrElse {` —
         * never on the binder's name, which is chosen freely at each site.
         */
        val CAUGHT_BINDER = Regex("""catch\s*\(\s*(\w+)\s*:|\b(?:getOrElse|onFailure)\s*\{\s*(\w+)\s*->""")

        /** A call to the door itself; the character after the match is its first argument. */
        val REASON_OF = Regex("""\breasonOf\(\s*""")

        /**
         * A field that carries a caught failure across a module boundary — anchored on the
         * declared type and not on the member's name, which is `:data`'s to choose.
         */
        val THROWABLE_MEMBER = Regex("""\bval\s+(\w+)\s*:\s*Throwable\b""")

        /**
         * A type declaration starting at column 0, i.e. the top-level type of its file — the
         * name an `:app` file has to mention before [THROWABLE_MEMBER]'s member counts as a
         * failure there. See [throwableCarriers] for why the innermost name will not do.
         */
        val TOP_LEVEL_TYPE = Regex("""(?m)^(?:\w+\s+)*(?:class|object|interface)\s+(\w+)""")

        /** A call to `String.format`; the `(` is the match's last character. */
        val FORMAT_CALL = Regex("""\.format\(""")

        /**
         * `<name>Template.format(reasonOf(` — the framed shape the third rule follows back to the
         * resource it names. Group 1 is the template's own identifier. It is not a rule about who
         * may show a message (rules 1 and 2 are), only the thread from a call to the `<string>`
         * behind it.
         */
        val WRAPPED = Regex("""\b(\w+Template)\.format\(\s*reasonOf\(""")

    }
}
