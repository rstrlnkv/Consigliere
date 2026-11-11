package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [AppSourceTree.stripComments] against one fixture holding every shape `PackagingCacheTest`
 * and `RefreshRateTest` rely on it to get right — proof of the filter
 * itself, in one place, so the next edit to it is caught here instead of being proved by hand
 * again against a live build file.
 *
 * **One fixture, except where one fixture lies.** The classic shapes share [FIXTURE]. The four
 * `${'$'}{…}` template shapes do not: the scanner carries its state across a newline, so a shape
 * written below another is judged in whatever state the one above it left, and written into
 * [FIXTURE] two of the four went green against a scanner with no template handling at all — by
 * quote parity rather than by being read right. Each of those four therefore stands in a fixture
 * of one line or two, listed in [TEMPLATE_FIXTURES] so the canary below reaches them too.
 *
 * **The canary.** [FIXTURE] is asserted to actually contain every marker this file tests for
 * before the filter runs on it (`the fixture itself carries every shape`); a fixture edited down
 * to fewer shapes would otherwise leave the assertions below vacuously true of a smaller and
 * smaller input, exactly the "a check that finds nothing goes green on everything" this tree
 * warns against for a file scan, applied here to an inline one.
 */
class CommentFilterTest {

    @Test
    fun `the fixture itself carries every shape`() {
        for (marker in ALL_MARKERS) {
            assertTrue(marker in FIXTURE, "fixture lost its own marker: \"$marker\"")
        }
    }

    @Test
    fun `a whole-line comment is dropped`() {
        assertTrue("whole-line comment, dropped entirely" !in stripped)
    }

    @Test
    fun `a trailing comment goes and the code before it survives`() {
        assertTrue("val kept = 1" in stripped)
        assertTrue("trailing comment, code survives" !in stripped)
    }

    @Test
    fun `a block comment's body is dropped, leading stars or none`() {
        assertTrue("KDoc body line, no code here" !in stripped)
        assertTrue("block body with a leading star" !in stripped)
        assertTrue("val afterKdoc = 2" in stripped)
        assertTrue("val afterBlock = 3" in stripped)
    }

    @Test
    fun `a one-line block comment is dropped and the code sharing its line survives`() {
        assertTrue("opener note" !in stripped)
        assertTrue("val sameLine = 4" in stripped)
    }

    @Test
    fun `a line of code starting with a star is kept, not read as a comment`() {
        assertTrue("*arrayOf<Any>(appVersion)," in stripped)
    }

    @Test
    fun `a slash-slash inside a string literal is kept`() {
        assertTrue("\"http://example.com\"" in stripped)
        assertTrue("not a real comment start" !in stripped)
    }

    @Test
    fun `a string literal beginning with slash-slash is kept whole`() {
        assertTrue("\"//not-a-comment\"," in stripped)
    }

    @Test
    fun `a nested block comment is dropped as one span, not closed by its inner closer`() {
        assertTrue("outer" !in stripped)
        assertTrue("inner" !in stripped)
        assertTrue("val afterNested = 5" in stripped)
    }

    /**
     * Every template fixture carries the marker its own test looks for — the same canary
     * [FIXTURE] gets, applied to the four one-shape fixtures below, so a fixture edited down to
     * fewer characters leaves its assertion vacuously true of nothing rather than failing.
     */
    @Test
    fun `each template fixture carries its own marker`() {
        for ((marker, fixture) in TEMPLATE_FIXTURES) {
            assertTrue(marker in fixture, "template fixture lost its own marker: \"$marker\"")
        }
    }

    /**
     * A `${'$'}{…}` template holding a line comment's marker, and the code after it on the same line.
     *
     * A template is code, and a comment marker inside one is a real comment marker while the same
     * marker inside the string *around* it is not. Read as string content, this line's tail is
     * blanked and whatever stood there is invisible to every guard reading this scanner.
     *
     * **Each of these four stands in a fixture of its own, and that is the point.** The scanner
     * carries its state across a newline, so two template shapes in one blob have the second judged
     * in whatever state the first left behind: written into the shared [FIXTURE], two of these four
     * passed against a scanner that had no template handling at all — green by quote parity rather
     * than by being read right.
     */
    @Test
    fun `a template holding a line comment marker does not blank the rest of its line`() {
        assertTrue(
            "afterLineMarkerTemplate" in AppSourceTree.stripComments(LINE_MARKER_TEMPLATE),
            "the code after a template holding a line comment marker was blanked — the template " +
                "was read as string content and its marker as a real comment",
        )
    }

    /**
     * A template holding a string with an apostrophe in it, and a real trailing comment after.
     *
     * The other direction: read as string content, the apostrophe opens a character literal, the
     * scan stays inside it, and a real comment after the line survives as code. That is the loud
     * direction — prose searched as code — and it is what `PackagingCacheTest` was built against.
     */
    @Test
    fun `a real comment after a template holding an apostrophe is still dropped`() {
        assertTrue(
            "comment after an apostrophe template, dropped" !in
                AppSourceTree.stripComments(APOSTROPHE_TEMPLATE),
            "a real trailing comment survived as code: the apostrophe inside the template left the " +
                "scan in a character literal, where a comment marker is only text",
        )
    }

    /**
     * A lambda written inside a template: the template ends on its own closing brace, not on the
     * lambda's. A scanner that returns to the string at the first brace it sees has the string
     * after the lambda read as code and its comment marker taken for a real one.
     */
    @Test
    fun `a template ends on its own brace and not on a lambda's`() {
        assertTrue(
            "afterBraceDepthTemplate" in AppSourceTree.stripComments(BRACE_DEPTH_TEMPLATE),
            "the code after a template holding a lambda was blanked — the template was closed by " +
                "the lambda's brace, so the string after it was read as code and its marker as a " +
                "comment",
        )
    }

    /**
     * The unbounded one: a template holding a block comment's open marker. Read as string content,
     * that marker opens a comment that never closes and every line below it in the file is blanked.
     *
     * This shape was live in `MainActivity.kt`: a hard-coded `.coerceAtLeast(120f)` written after
     * such a template was invisible to `RefreshRateTest`, which passed at EXIT=0 over the literal it
     * exists to catch.
     */
    @Test
    fun `a template holding a block comment marker does not blank the rest of the file`() {
        assertTrue(
            "afterBlockMarkerTemplate" in AppSourceTree.stripComments(BLOCK_MARKER_TEMPLATE),
            "every line after a template holding a block comment's open marker was blanked — one " +
                "line of input costing every line below it, and silently",
        )
    }

    @Test
    fun `every line number of the input survives, blank or not`() {
        assertEquals(FIXTURE.lines().size, stripped.lines().size)
    }

    /** [AppSourceTree.codeLines] and [AppSourceTree.codeText] read a real file rather than a
     * fixture string — a path that names nothing must fail loudly rather than read as an empty
     * file, which a scan built on top of it would silently pass on. */
    @Test
    fun `codeLines on a missing path fails loudly rather than reading empty`() {
        assertTrue(
            runCatching { AppSourceTree.codeLines("app/does-not-exist.kts") }.isFailure,
            "codeLines silently read a path that does not exist",
        )
    }

    /**
     * A backtick-quoted identifier is code to the next backtick on its line, so an apostrophe in it
     * (`` `drops the lawyer's guard` ``) opens no character literal. [BACKTICK_TWO_QUOTES] puts a
     * second `'` near the first; [BACKTICK_QUOTE_BEFORE_COMMENT] puts it inside the comment that
     * follows, where a pair read as a character literal would hide the comment marker.
     * [LONE_BACKTICK_THEN_LATER_LINE] holds the same-line limit.
     */
    @Test
    fun `an apostrophe in a backtick identifier does not hide the comments after it`() {
        val out = AppSourceTree.stripComments(BACKTICK_APOSTROPHE)
        assertTrue("trailing note" !in out, "a line comment after a backtick name with an apostrophe survived:\n$out")
        assertTrue("kdoc body" !in out, "a KDoc after a backtick name with an apostrophe survived:\n$out")
        assertTrue("val afterKdoc = 1" in out, "code after the comments was lost:\n$out")
    }

    @Test
    fun `an apostrophe in a backtick identifier does not hide the comments after it, literals blanked`() {
        val out = AppSourceTree.stripComments(BACKTICK_APOSTROPHE, blankLiterals = true)
        assertTrue("trailing note" !in out, "a line comment after a backtick name with an apostrophe survived:\n$out")
        assertTrue("kdoc body" !in out, "a KDoc after a backtick name with an apostrophe survived:\n$out")
        assertTrue("val afterKdoc = 1" in out, "code after the comments was lost:\n$out")
        assertTrue("literal text" !in out, "a string literal was not blanked after the desync:\n$out")
        assertTrue("drops the lawyer's guard" in out, "the identifier is code and must not be blanked as a literal:\n$out")
        assertEquals(
            "val s = \"" + " ".repeat("literal text".length) + "\"",
            out.lines()[3],
            "the literal's content must be blanked in full, quotes and code around it untouched:\n$out",
        )
    }

    @Test
    fun `a backtick name followed by a comment opening with a quote does not leak the comment`() {
        val out = AppSourceTree.stripComments(BACKTICK_QUOTE_BEFORE_COMMENT)
        assertTrue("trailing note" !in out, "a line comment opening with a quote survived:\n$out")
        assertTrue("kdoc body" !in out, "a block comment opening with a quote survived:\n$out")
        assertTrue("val afterKdoc = 1" in out, "code after the comments was lost:\n$out")
    }

    @Test
    fun `a backtick name followed by a comment opening with a quote does not leak the comment, literals blanked`() {
        val out = AppSourceTree.stripComments(BACKTICK_QUOTE_BEFORE_COMMENT, blankLiterals = true)
        assertTrue("trailing note" !in out, "a line comment opening with a quote survived:\n$out")
        assertTrue("kdoc body" !in out, "a block comment opening with a quote survived:\n$out")
        assertTrue("val afterKdoc = 1" in out, "code after the comments was lost:\n$out")
    }

    @Test
    fun `a backtick name with two apostrophes does not hide the comments after it`() {
        val out = AppSourceTree.stripComments(BACKTICK_TWO_QUOTES)
        assertTrue("trailing note" !in out, "a line comment after a backtick name with two apostrophes survived:\n$out")
        assertTrue("kdoc body" !in out, "a KDoc after a backtick name with two apostrophes survived:\n$out")
        assertTrue("val afterKdoc = 1" in out, "code after the comments was lost:\n$out")
    }

    @Test
    fun `a backtick name with two apostrophes does not hide the comments after it, literals blanked`() {
        val out = AppSourceTree.stripComments(BACKTICK_TWO_QUOTES, blankLiterals = true)
        assertTrue("trailing note" !in out, "a line comment after a backtick name with two apostrophes survived:\n$out")
        assertTrue("kdoc body" !in out, "a KDoc after a backtick name with two apostrophes survived:\n$out")
        assertTrue("val afterKdoc = 1" in out, "code after the comments was lost:\n$out")
    }

    /**
     * A backtick name runs to the next backtick on its own line only. A lone backtick on one line
     * must not pair with a backtick on a later line: that shifts every pairing after it and
     * swallows the comment marker of a later line into a "name".
     */
    @Test
    fun `a lone backtick does not pair with a backtick on a later line`() {
        val out = AppSourceTree.stripComments(LONE_BACKTICK_THEN_LATER_LINE)
        assertTrue("later note" !in out, "a comment on a later line survived a lone backtick above it:\n$out")
        assertTrue("val x = 1" in out, "code on the later line was lost:\n$out")
        assertTrue("val afterLone = 2" in out, "code after the later line was lost:\n$out")
    }

    /**
     * A raw string closes on the last three quotes of a run (`"""say hi""""` holds `say hi"`); closing
     * on the first three would leave a stray quote that opens a string and eats the line break.
     */
    @Test
    fun `a raw string ending in a quote closes on the last three quotes`() {
        val out = AppSourceTree.stripComments(RAW_FOUR_QUOTES)
        assertTrue("trailing note" !in out, "a comment after a raw string ending in a quote survived:\n$out")
        assertTrue("val afterRaw = 1" in out, "code after the raw string was lost:\n$out")
    }

    private val stripped: String get() = AppSourceTree.stripComments(FIXTURE)

    private companion object {
        val BACKTICK_APOSTROPHE =
            "fun `drops the lawyer's guard`() {} // trailing note\n" +
                "/** kdoc body */\n" +
                "val afterKdoc = 1\n" +
                "val s = \"literal text\"\n"

        val BACKTICK_TWO_QUOTES =
            "fun `it's a 'x' case`() {} // trailing note\n" +
                "/** kdoc body */\n" +
                "val afterKdoc = 1\n"

        val BACKTICK_QUOTE_BEFORE_COMMENT =
            "fun `a's`()//'trailing note\n" +
                "fun `c's`() /*'kdoc body*/\n" +
                "val afterKdoc = 1\n"

        val LONE_BACKTICK_THEN_LATER_LINE =
            "val a = 1 + ` + 0\n" +
                "val x = 1 // later note `a`\n" +
                "val afterLone = 2\n"

        val RAW_FOUR_QUOTES =
            "val raw = \"\"\"say hi\"\"\"\" // trailing note\n" +
                "val afterRaw = 1\n"

        val FIXTURE = """
            // whole-line comment, dropped entirely
            val kept = 1 // trailing comment, code survives
            /**
             * KDoc body line, no code here
             */
            val afterKdoc = 2
            /*
             * block body with a leading star
             */
            val afterBlock = 3
            /* opener note */ val sameLine = 4
            *arrayOf<Any>(appVersion),
            val withUrl = "http://example.com" // not a real comment start
            "//not-a-comment",
            /* outer /* inner */ still outer */ val afterNested = 5
        """.trimIndent()

        val ALL_MARKERS = listOf(
            "whole-line comment, dropped entirely",
            "val kept = 1", "trailing comment, code survives",
            "KDoc body line, no code here",
            "block body with a leading star", "val afterBlock = 3",
            "opener note", "val sameLine = 4",
            "*arrayOf<Any>(appVersion),",
            "\"http://example.com\"", "not a real comment start",
            "\"//not-a-comment\",",
            "outer", "inner", "val afterNested = 5",
        )

        /** One template shape each, never two in one fixture — see the tests' own doc. */
        val LINE_MARKER_TEMPLATE =
            """val t = "a ${'$'}{f("x//y")} tail" + afterLineMarkerTemplate"""

        val APOSTROPHE_TEMPLATE =
            """val t = "${'$'}{f("it's")}" // comment after an apostrophe template, dropped"""

        val BRACE_DEPTH_TEMPLATE =
            """val t = "${'$'}{list.map { it }.joinToString("//")}" + afterBraceDepthTemplate"""

        val BLOCK_MARKER_TEMPLATE = """
            val t = "p ${'$'}{f("/*")} q"
            val afterBlockMarkerTemplate = 6
        """.trimIndent()

        /** Each fixture with the marker its test looks for, for the canary above. */
        val TEMPLATE_FIXTURES = listOf(
            "afterLineMarkerTemplate" to LINE_MARKER_TEMPLATE,
            "comment after an apostrophe template, dropped" to APOSTROPHE_TEMPLATE,
            "afterBraceDepthTemplate" to BRACE_DEPTH_TEMPLATE,
            "afterBlockMarkerTemplate" to BLOCK_MARKER_TEMPLATE,
        )
    }
}
