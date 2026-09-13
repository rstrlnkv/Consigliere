package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [AppSourceTree.stripComments] against one fixture holding every shape `PackagingCacheTest`,
 * `PackagingAddressTest` and `RefreshRateTest` rely on it to get right — proof of the filter
 * itself, in one place, so the next edit to it is caught here instead of being proved by hand
 * again against a live build file.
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

    private val stripped: String get() = AppSourceTree.stripComments(FIXTURE)

    private companion object {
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
    }
}
