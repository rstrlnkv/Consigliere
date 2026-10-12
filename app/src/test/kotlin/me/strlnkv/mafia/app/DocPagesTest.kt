package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * `ARCHITECTURE.md` is a hub and its pages live flat in `Architecture/`; this holds the shape
 * of the hub and its pages, the ceiling on `CLAUDE.md` and the ceiling on a page that has no
 * parts. The rules it holds are
 * `ARCHITECTURE.md § How these pages are kept`.
 *
 * **Why it lists the directory itself.** [StandingDocuments] reads the pages the hub links.
 * A check that compared the hub with the resolver would read the same list twice and agree
 * with itself whatever the disk held, so the page checks here list `Architecture/` on their
 * own and read the hub's lines with their own pattern — a page the hub forgot, or a link to a
 * page that is gone, then disagrees with something that was not derived from it.
 *
 * **Why one heading is written once.** A pointer names a heading and nothing else, so a
 * heading written in two places is a pointer with two targets. The hub, its pages and
 * `MOTION_SPEC.md` are one namespace for that purpose, because the motion document's headings
 * are pointed at in the same lines of `CLAUDE.md` as the hub's.
 */
class DocPagesTest {

    @Test
    fun `the hub links exactly the pages on disk`() {
        val onDisk = pagesOnDisk()
        assertTrue(onDisk.isNotEmpty(), "Architecture/ holds no page — an empty directory agrees with an empty hub")
        val linked = hubLinks().map { it.file }
        assertTrue(linked.isNotEmpty(), "ARCHITECTURE.md has no line shaped `- [H1](Architecture/File.md) — purpose`")
        assertEquals(linked.distinct(), linked, "a page is linked twice")
        assertEquals(onDisk.toSortedSet(), linked.toSortedSet(), "the hub's links and the pages on disk differ")
    }

    @Test
    fun `each page opens with its link text and is named after it`() {
        val links = hubLinks()
        assertTrue(links.isNotEmpty(), "ARCHITECTURE.md links no page — nothing to compare")
        for (link in links) {
            val text = pageText(link.file)
            assertTrue(text.isNotEmpty(), "${link.path} is linked and cannot be read")
            val first = text.lines().firstOrNull { it.isNotBlank() }.orEmpty()
            assertTrue(first.startsWith("# "), "${link.path} does not open with an H1: '$first'")
            val h1 = first.removePrefix("# ").trim()
            assertEquals(link.text, h1, "${link.path}: the H1 differs from the hub's link text")
            assertEquals(upperCamel(h1), link.file.removeSuffix(".md"), "${link.path} is not named after its H1")
        }
    }

    @Test
    fun `each hub line names every heading of its page`() {
        val links = hubLinks()
        assertTrue(links.isNotEmpty(), "ARCHITECTURE.md links no page — nothing to compare")
        val wrong = links.mapNotNull { link ->
            val (extra, missing) = hubLineDefects(link.rest, subHeadings(pageText(link.file)))
            if (extra.isEmpty() && missing.isEmpty()) null
            else "${link.path} — named but not its heading: $extra; its heading but not named: $missing"
        }
        assertEquals(emptyList(), wrong, "a hub line does not name exactly the headings of its page")
    }

    @Test
    fun `every heading of every page is among the hub's`() {
        val pages = pagesOnDisk()
        assertTrue(pages.isNotEmpty(), "Architecture/ holds no page — nothing to compare")
        val known = StandingDocuments.headingsOf("ARCHITECTURE").map { it.text }.toSet()
        val read = pages.flatMap { page -> StandingDocuments.headings(pageText(page)).map { page to it } }
        assertTrue(read.isNotEmpty(), "the pages on disk carry no heading at all")
        val lost = read.filter { it.second !in known }
        assertEquals(emptyList(), lost, "a page's heading is not among the ARCHITECTURE headings — a pointer at it reads as dead")
    }

    @Test
    fun `no heading is written twice across the hub, its pages and MOTION_SPEC`() {
        val pages = pagesOnDisk()
        assertTrue(pages.isNotEmpty(), "Architecture/ holds no page — uniqueness over the hub alone is the old question")
        val owners = mutableMapOf<String, MutableList<String>>()
        val files = listOf(StandingDocuments.HUB, StandingDocuments.MOTION) + pages.map { "${StandingDocuments.PAGES}/$it" }
        for (file in files) {
            for (heading in StandingDocuments.headings(StandingDocuments.text(file))) {
                owners.getOrPut(heading) { mutableListOf() } += file
            }
        }
        val twice = owners.filterValues { it.size > 1 }
        assertEquals(emptyMap(), twice, "a heading written more than once names two places")
        // The resolver must not hide a duplicate by collapsing: it lists as many as the files hold.
        val resolved = StandingDocuments.headingsOf("ARCHITECTURE").size + StandingDocuments.headingsOf("MOTION_SPEC").size
        assertEquals(owners.values.sumOf { it.size }, resolved, "headingsOf lists a different number of headings than the files hold")
    }

    /**
     * The owner's ceiling for `CLAUDE.md`, not a measurement: the file is loaded whole into
     * every session and read again on every step, so a sentence added past it takes a sentence
     * out or moves a story to the page that owns its reason. The floor is there because an
     * emptied file is under every ceiling.
     */
    @Test
    fun `CLAUDE_md stays inside its ceiling`() {
        val size = StandingDocuments.text(StandingDocuments.CLAUDE).toByteArray(Charsets.UTF_8).size
        assertTrue(size > CLAUDE_FLOOR_BYTES, "CLAUDE.md is $size bytes — the rules are gone")
        assertTrue(size <= CLAUDE_CEILING_BYTES, "CLAUDE.md is $size bytes, ceiling $CLAUDE_CEILING_BYTES")
    }

    /**
     * The owner's ceiling for a page without a part under its H1, not a measurement: a page is read whole
     * or by its parts, and a page without parts can only be read whole, so past the ceiling it
     * costs every reader all of it. The standard says "~8 KB"; 8 × 1024 is this tree's reading
     * of it, an assumption the owner may change, taken by analogy with the ceiling of
     * `CLAUDE.md` in the same standard. A page that has parts is not measured here: it is read
     * by them.
     */
    @Test
    fun `a page without parts stays inside its ceiling`() {
        val pages = pagesOnDisk()
        assertTrue(pages.isNotEmpty(), "Architecture/ holds no page — nothing to measure")
        val over = pages.mapNotNull { page ->
            val text = pageText(page)
            val size = text.toByteArray(Charsets.UTF_8).size
            "${StandingDocuments.PAGES}/$page is $size bytes".takeIf { subHeadings(text).isEmpty() && size > PAGE_WITHOUT_PARTS_CEILING_BYTES }
        }
        assertEquals(emptyList(), over, "a page with no sub-heading is past $PAGE_WITHOUT_PARTS_CEILING_BYTES bytes — give it parts or cut it")
    }

    /**
     * A rule whose reason has no address is taken out as litter — the standard's `CLAUDE.md`
     * paragraph — and nothing but a reader notices a rule that lost its address in an edit. So
     * every rule line, a `- ` line under a `##` group, ends in an address and nothing else:
     * after its last arrow stands either one or more section pointers or a backticked file that
     * exists in the tree, then the full stop. Each pointer is a section sign (preceded by
     * `MOTION_SPEC.md ` for the motion document) and a heading that `Pointer.resolve` finds
     * among the headings of the document it names — the hub and its pages for a bare sign —
     * and the pointers are joined by `, ` alone, so no word stands between or after them. The
     * floor of the reader is structural: at least one `##` group exists and none is empty.
     */
    @Test
    fun `every rule of CLAUDE_md ends in a pointer to its reason`() {
        val claude = StandingDocuments.text(StandingDocuments.CLAUDE)
        val groups = ruleGroups(claude)
        assertTrue(groups.isNotEmpty(), "no ## group read from CLAUDE.md — the reader found nothing")
        assertEquals(emptyList(), groups.filterValues { it.isEmpty() }.keys.toList(), "a ## group of CLAUDE.md holds no rule line")
        val bare = groups.values.flatten().filter { endsInPointer(it) == null }
        assertEquals(emptyList(), bare.map { it.take(60) }, "a rule of CLAUDE.md ends without the address of its reason")
    }

    @Test
    fun `a pointer at the end of a rule line is told from none`() {
        val ok = listOf(
            "- Order → $S Why test and lint run together.",
            "- Order → $S Why test and lint run together, $S Which device an install reaches.",
            "- Order → MOTION_SPEC.md $S The state of it.",
            "- Order → MOTION_SPEC.md $S The state of it, $S Which device an install reaches.",
            "- Order → `DocPagesTest.kt`.",
        )
        for (line in ok) assertTrue(endsInPointer(line) != null, line)
        val bad = listOf(
            "- Order with no arrow.",
            "- Order → $S Why test and lint run together",
            "- Order → Why test and lint run together.",
            "- Order → `NoSuchFile.kt`.",
            "- Order → $S Why test and lint run together. And then more words.",
            "- Order → $S Why test and lint run together, and then some prose after the pointer.",
            "- Order → $S Why test and lint run together, $S Which device an install reaches, and prose.",
            "- Order → $S No such heading.",
        )
        for (line in bad) assertTrue(endsInPointer(line) == null, line)
    }

    /** The `- ` lines of [claude] outside fences, by the `##` group they stand under. */
    private fun ruleGroups(claude: String): Map<String, List<String>> {
        val groups = linkedMapOf<String, MutableList<String>>()
        var current: MutableList<String>? = null
        for (line in StandingDocuments.walk(claude)) {
            if (line.heading != null && line.text.startsWith("## ")) current = groups.getOrPut(line.heading) { mutableListOf() }
            else if (!line.fenced && line.text.startsWith("- ")) current?.add(line.text)
        }
        return groups
    }

    /** The pointer [line] ends in, or `null` when it ends in none. */
    private fun endsInPointer(line: String): String? {
        val tail = line.substringAfterLast(" → ", "")
        if (sectionPointersOnly(tail)) return tail
        val file = FILE_TAIL.matchEntire(tail)?.groupValues?.get(1) ?: return null
        val exists = if ('/' in file) AppSourceTree.file(file).exists() else AppSourceTree.projectFiles().any { it.name == file }
        return tail.takeIf { exists }
    }

    /** Whether [tail] is resolved section pointers joined by `, ` and the full stop, to its end. */
    private fun sectionPointersOnly(tail: String): Boolean {
        var rest = tail
        while (true) {
            val document = if (rest.startsWith("MOTION_SPEC.md $S ")) "MOTION_SPEC" else "ARCHITECTURE"
            val sign = rest.removePrefix(if (document == "MOTION_SPEC") "MOTION_SPEC.md " else "")
            if (!sign.startsWith("$S ")) return false
            val after = sign.drop(2)
            val headings = StandingDocuments.headingsOf(document).map { it.text }
            val heading = StandingDocuments.Pointer.resolve(after, headings)?.takeIf { after.startsWith(it) } ?: return false
            rest = after.drop(heading.length)
            if (rest == ".") return true
            if (!rest.startsWith(", ")) return false
            rest = rest.drop(2)
        }
    }

    // MARK: - Fixtures

    @Test
    fun `the walker leaves a fenced line out of the headings`() {
        val text = "# Real\n```sh\n# Comment\n```\n## Also real\n  ```\n## Inside an indented fence\n  ```\n"
        assertEquals(setOf("Real", "Also real"), StandingDocuments.headings(text).toSet())
        val lines = StandingDocuments.walk(text)
        assertEquals(listOf(false, true, true, true, false, true, true, true, false), lines.map { it.fenced })
        assertEquals(listOf("A", "B"), StandingDocuments.section("Top", "# Top\nA\nB\n## Next\nC"))
        assertEquals(null, StandingDocuments.section("Absent", "# Top\n"))
    }

    @Test
    fun `the walker treats a tilde fence as a fence and closes each kind by its own`() {
        val text = "# Real\n~~~\n## Fake\n```\n## Still fake\n~~~\n## Also real\n"
        assertEquals(setOf("Real", "Also real"), StandingDocuments.headings(text).toSet())
        assertEquals(listOf(false, true, true, true, true, true, false, false), StandingDocuments.walk(text).map { it.fenced })
    }

    @Test
    fun `linkedPages reads only page links, in link order`() {
        val hub = """
            # Hub
            - [Zeta](Architecture/Zeta.md) — last by name, first by link
            - [Alpha](Architecture/Alpha.md) — second
            See [the readme](README.md), [anchor](#Alpha), [nested](Architecture/sub/Deep.md),
            [dashed](Architecture/Bad-Name.md) and [text](Architecture/Mid2.md).
        """.trimIndent()
        assertEquals(
            listOf("Architecture/Zeta.md", "Architecture/Alpha.md", "Architecture/Mid2.md"),
            StandingDocuments.linkedPages(hub),
        )
        assertEquals(emptyList(), StandingDocuments.linkedPages("no links here"))
    }

    @Test
    fun `a hub line is compared with the headings of its page`() {
        val subs = listOf("Alpha", "Beta, and more")
        assertEquals(emptyList<String>() to emptyList(), hubLineDefects(" — purpose; $S Alpha, $S Beta, and more.", subs))
        assertEquals(listOf("Beta, and more"), hubLineDefects(" — purpose; $S Alpha.", subs).second)
        assertEquals(1, hubLineDefects(" — purpose; $S Alpha, $S Beta, and more, $S Release.", subs).first.size)
        assertEquals(1, hubLineDefects(" — purpose; $S Alpha, $S Alpha, $S Beta, and more.", subs).first.size)
        assertEquals(emptyList<String>() to emptyList(), hubLineDefects(" — purpose, no pointer.", emptyList()))
        assertEquals(1, hubLineDefects(" — purpose; $S Alpha.", emptyList()).first.size)
        assertEquals(setOf("A", "B"), subHeadings("# Page\n## A\n```\n# c\n```\n### B\n").toSet())
        assertEquals(emptyList(), subHeadings("# Page\ntext"))
    }

    @Test
    fun `a file name is the UpperCamelCase of its H1`() {
        assertEquals("HowTheCheckingIsArranged", upperCamel("How the checking is arranged"))
        assertEquals("TheModulesAndWhyThese", upperCamel("The modules, and why these"))
        assertEquals("AGameIsAListOfEvents", upperCamel("A game is a list of events"))
    }

    // MARK: - Reading

    /** One hub line shaped `- [H1](Architecture/File.md) — purpose`; [rest] is the text after
     * the link, the purpose and its pointers. */
    private data class Link(val text: String, val file: String, val rest: String) {
        val path: String get() = "${StandingDocuments.PAGES}/$file"
    }

    private fun hubLinks(): List<Link> =
        HUB_LINE.findAll(StandingDocuments.text(StandingDocuments.HUB))
            .map { Link(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }.toList()

    /** File names (`HowTheCheckingIsArranged.md`) of the markdown pages in `Architecture/`, by listing the
     * directory; a missing directory is no page, which the callers' assertions report. */
    private fun pagesOnDisk(): List<String> =
        AppSourceTree.file(StandingDocuments.PAGES).listFiles { f: File -> f.isFile && f.extension == "md" }
            ?.map { it.name }?.sorted().orEmpty()

    private fun pageText(file: String): String = StandingDocuments.text("${StandingDocuments.PAGES}/$file")

    /** A page's headings without its H1, the first `# ` line. */
    private fun subHeadings(text: String): List<String> {
        val all = StandingDocuments.headings(text).toMutableList()
        val h1 = StandingDocuments.walk(text).firstOrNull { it.heading != null && it.text.trimStart().startsWith("# ") }?.heading
        if (h1 != null) all.remove(h1)
        return all
    }

    /** What a hub line gets wrong about its page: the pointers that name none of its
     * sub-headings (or one already named), and the sub-headings no pointer names. */
    private fun hubLineDefects(rest: String, subHeadings: List<String>): Pair<List<String>, List<String>> {
        val extra = mutableListOf<String>()
        val named = mutableListOf<String>()
        for (tail in rest.split(S).drop(1)) {
            val heading = StandingDocuments.Pointer.resolve(tail, subHeadings)
            if (heading != null && heading !in named) named += heading else extra += "$S${tail.take(40)}"
        }
        return extra to subHeadings.filter { it !in named }.sorted()
    }

    /** Every run of letters and digits, its first letter raised, joined. */
    private fun upperCamel(h1: String): String =
        h1.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }.joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }

    private companion object {
        const val S = "§"
        const val CLAUDE_CEILING_BYTES = 15_360
        const val CLAUDE_FLOOR_BYTES = 4_000
        const val PAGE_WITHOUT_PARTS_CEILING_BYTES = 8_192

        val FILE_TAIL = Regex("""`([A-Za-z0-9_./-]+)`\.""")
        val HUB_LINE = Regex("""(?m)^- \[([^\]]+)\]\(${StandingDocuments.PAGES}/([A-Za-z0-9]+\.md)\)([ \t]— \S[^\n]*)$""")
    }
}
