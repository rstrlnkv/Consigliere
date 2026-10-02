package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.StandingDocuments.Pointer

/**
 * Every section pointer — in `CLAUDE.md`, in the hub, its pages, `README.md`,
 * `MOTION_SPEC.md` and the source of the three modules — names exactly one heading that
 * exists, spelled exactly.
 *
 * **Why this is a test.** `CLAUDE.md` gives the reason of almost every order as an address: a
 * bare sign after an arrow, which names a heading of the hub or its pages, or the motion
 * document's name and the sign. A heading renamed on a page leaves an order whose reason is
 * nowhere, and nothing fails, because prose is not compiled. The same holds for the code,
 * where a comment once cited the motion document by section numbers and groups an earlier
 * edition had and the present one does not; `DocAddressTest` still refuses that numbered form
 * by its own pattern, and this reads the named one.
 *
 * **Why exact and not by prefix.** A pointer reading `Release notes` would resolve to a heading
 * `Release` by prefix, and one would stay green after its heading was cut short. So a pointer
 * ends at a terminator ([StandingDocuments.Pointer]) and the text before it equals a heading,
 * case included; prose right after a pointer is punctuated.
 *
 * **Why exactly one.** A heading written twice is a pointer with two targets. `DocPagesTest`
 * refuses the duplicate itself; this asks the question from the pointer's side, counting the
 * matches in a list the resolver does not collapse.
 *
 * **One reference form.** In the hub, its pages, `README.md` and `MOTION_SPEC.md` the sign
 * stands only inside a named pointer or on a hub line that lists its page's headings, so a
 * sign in any other shape is a pointer nothing reads. The fixtures below write the sign as an
 * escape and never beside a document's name, since this file is itself read as source.
 */
class DocPointerTest {

    @Test
    fun `pointers are read from CLAUDE_md and from the code, both`() {
        val (bare, _) = Pointer.arrow(StandingDocuments.text(StandingDocuments.CLAUDE))
        assertTrue(bare.size >= MIN_ARROW_POINTERS, "only ${bare.size} bare pointers read from CLAUDE.md")
        val files = sourceFiles()
        assertTrue(files.size >= MIN_SOURCE_FILES, "only ${files.size} source files — the walk found almost nothing")
        val inCode = codePointers()
        assertTrue(inCode.isNotEmpty(), "no named pointer was read from the source — a guard over nothing")
        assertTrue(
            StandingDocuments.headingsOf("ARCHITECTURE").size >= MIN_ARCHITECTURE_HEADINGS,
            "the hub's and its pages' headings were not read",
        )
    }

    @Test
    fun `every pointer CLAUDE_md writes after an arrow names a heading`() {
        val (bare, stray) = Pointer.arrow(StandingDocuments.text(StandingDocuments.CLAUDE))
        assertEquals(
            emptyList(),
            stray.filterNot { NOTATION in it },
            "a section sign outside the arrow shape is read by nothing",
        )
        val headings = StandingDocuments.headingsOf("ARCHITECTURE")
        val dead = bare.filterNot { exactlyOne(it, headings) }.map { "$S${it.take(60)}" }
        assertEquals(emptyList(), dead, "a pointer of CLAUDE.md names no single heading of ARCHITECTURE.md and its pages")
    }

    @Test
    fun `every named pointer in the standing documents names exactly one heading`() {
        val dead = StandingDocuments.all().flatMap { file ->
            Pointer.named(Pointer.joined(StandingDocuments.text(file)))
                .filterNot { exactlyOne(it.rest, StandingDocuments.headingsOf(it.document)) }
                .map { "$file — ${it.document} $S${it.rest.take(60)}" }
        }
        assertEquals(emptyList(), dead, "a named pointer in the documents names no single heading")
    }

    @Test
    fun `every named pointer in the source names exactly one heading`() {
        val dead = codePointers()
            .filterNot { (_, named) -> exactlyOne(named.rest, StandingDocuments.headingsOf(named.document)) }
            .map { (file, named) -> "$file — ${named.document} $S${named.rest.take(60)}" }
        assertEquals(emptyList(), dead, "a named pointer in the source names no single heading")
    }

    @Test
    fun `no section sign stands outside a pointer in the hub, its pages, README and MOTION_SPEC`() {
        val loose = StandingDocuments.all().filter { it != StandingDocuments.CLAUDE }.flatMap { file ->
            looseSigns(StandingDocuments.text(file)).map { "$file — ${it.take(60)}" }
        }
        assertEquals(emptyList(), loose, "a section sign in a shape no check reads")
    }

    // MARK: - Parser fixtures

    private val sample = listOf("Release", "The updater", "Mafia — architecture", "What not to do, and what breaks if you do")

    @Test
    fun `a pointer before each terminator resolves`() {
        for (tail in listOf(
            " Release.", " Release,", " Release;", " Release)", " Release:", " Release", " Release\n",
            " `Release`.", " \"Release\")", " Release $S", " Release →", " Release]",
        )) {
            assertEquals("Release", Pointer.resolve(tail, sample), "tail '$tail'")
        }
    }

    @Test
    fun `a pointer that is only a prefix of a heading or of prose is dead`() {
        assertNull(Pointer.resolve(" Releases.", sample))
        assertNull(Pointer.resolve(" Release notes.", sample))
        assertNull(Pointer.resolve(" release.", sample), "case is part of the name")
        assertNull(Pointer.resolve(" The upd.", sample))
        assertNull(Pointer.resolve(" No such heading.", sample))
    }

    @Test
    fun `a heading with a dash or a comma resolves whole`() {
        assertEquals("Mafia — architecture", Pointer.resolve(" Mafia — architecture.", sample))
        assertEquals(
            "What not to do, and what breaks if you do",
            Pointer.resolve(" What not to do, and what breaks if you do)", sample),
        )
        assertNull(Pointer.resolve(" What not to do.", sample))
    }

    @Test
    fun `a pointer wrapped over a line break is read, and a paragraph break is not joined`() {
        val wrapped = Pointer.named(Pointer.joined("see ($DOC.md\n$S The updater). Then\nmore.\n"))
        assertEquals(listOf("The updater"), wrapped.map { Pointer.resolve(it.rest, sample) })
        val quoted = Pointer.named(Pointer.joined("> $DOC.md $S\n> What not to do, and what breaks if you do."))
        assertEquals("What not to do, and what breaks if you do", Pointer.resolve(quoted.single().rest, sample))
        val paragraph = Pointer.named(Pointer.joined("$DOC.md $S Release\n\nThe updater is next."))
        assertEquals("Release", Pointer.resolve(paragraph.single().rest, sample))
    }

    @Test
    fun `a pointer wrapped in KDoc, a line comment or a split string is read`() {
        // The comment markers are assembled, so that no comment reader of this tree takes the
        // fixtures for a comment of this file.
        val close = "*" + "/"
        val kdoc = "\n * Its reason is `$DOC.md`\n * $S The updater.\n $close"
        assertEquals("The updater", Pointer.resolve(Pointer.named(Pointer.joinedCode(kdoc)).single().rest, sample))
        val endOfKdoc = "\n * The reason: $DOC.md $S Release\n $close\nfun x() = 1"
        assertEquals("Release", Pointer.resolve(Pointer.named(Pointer.joinedCode(endOfKdoc)).single().rest, sample))
        val lineComment = "    // the reason is $DOC.md\n    // $S The updater, then code\n    val y = 2"
        assertEquals("The updater", Pointer.resolve(Pointer.named(Pointer.joinedCode(lineComment)).single().rest, sample))
        val kdocParagraph = "\n * $DOC.md $S Release\n *\n * Next paragraph.\n $close"
        assertEquals("Release", Pointer.resolve(Pointer.named(Pointer.joinedCode(kdocParagraph)).single().rest, sample))
        val split = "fail(\"read $DOC.md $S \" +\n        \"The updater.\")"
        assertEquals("The updater", Pointer.resolve(Pointer.named(Pointer.joinedCode(split)).single().rest, sample))
    }

    @Test
    fun `an arrow line gives one bare pointer per sign and leaves a named one to the named reader`() {
        val text = "- Order → $S Release, $S The updater.\n" +
            "- Notation: $S X is a heading.\n" +
            "- Bad $S Release → $S Release.\n" +
            "- Motion → $DOC.md $S Release."
        val (pointers, stray) = Pointer.arrow(text)
        assertEquals(listOf("Release", "The updater", "Release"), pointers.map { Pointer.resolve(it, sample) })
        assertEquals(2, stray.size)
    }

    @Test
    fun `a loose sign is found, and a named pointer and a hub line are not loose`() {
        val text = "Read $DOC.md $S Release.\n" +
            "- [Page](Architecture/Page.md) — purpose; $S Alpha, $S Beta.\n" +
            "A bare $S 3 here.\n"
        assertEquals(1, looseSigns(text).size)
    }

    // MARK: - Reading

    /** Exactly one heading of [headings] is the one [rest] names. */
    private fun exactlyOne(rest: String, headings: List<StandingDocuments.Heading>): Boolean {
        val name = Pointer.resolve(rest, headings.map { it.text }) ?: return false
        return headings.count { it.text == name } == 1
    }

    /** The source the pointers are read from: every `.kt` and `.xml` of the three modules'
     * `src/`, and the Gradle files at the root and of each module. */
    private fun sourceFiles(): List<File> =
        AppSourceTree.projectFiles().filter { it.extension == "kt" || it.extension == "xml" } +
            GRADLE_FILES.map { AppSourceTree.file(it) }.filter { it.isFile }

    private fun codePointers(): List<Pair<String, Pointer.Named>> {
        val root = AppSourceTree.repoRoot()
        return sourceFiles().flatMap { file ->
            val text = file.readText()
            val joined = if (file.extension == "xml") Pointer.joined(text) else Pointer.joinedCode(text)
            Pointer.named(joined).map { file.relativeTo(root).path to it }
        }
    }

    /** The section signs of [text] that stand neither inside a named pointer nor on a hub
     * line listing its page's headings, each with the text after it. */
    private fun looseSigns(text: String): List<String> {
        val prose = text.lines().filterNot { HUB_LINE.matches(it) }.joinToString("\n")
        val joined = Pointer.joined(prose)
        val named = Pointer.NAMED.findAll(joined).map { it.range.last }.toSet()
        return joined.indices.filter { joined[it] == S[0] && it !in named }.map { joined.substring(it, minOf(joined.length, it + 60)) }
    }

    private companion object {
        const val S = "§"

        /** A document name for the fixtures, assembled so that this file never writes one
         * beside the sign. */
        val DOC = "ARCHI" + "TECTURE"

        /** The one line of `CLAUDE.md` that writes the sign as notation and names no section. */
        const val NOTATION = "§ X is a heading"

        val HUB_LINE = Regex("""^- \[[^\]]+\]\(${StandingDocuments.PAGES}/[A-Za-z0-9]+\.md\)[ \t]— .*$""")
        val GRADLE_FILES = listOf(
            "settings.gradle.kts", "build.gradle.kts",
            "app/build.gradle.kts", "data/build.gradle.kts", "engine/build.gradle.kts",
        )

        /** Floors well under what the tree holds, so that a reader that stopped reading fails
         * here and a lawful edit removing one pointer does not. */
        const val MIN_ARROW_POINTERS = 40
        const val MIN_SOURCE_FILES = 200
        const val MIN_ARCHITECTURE_HEADINGS = 15
    }
}
