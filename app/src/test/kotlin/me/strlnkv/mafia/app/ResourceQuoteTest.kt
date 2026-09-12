package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * **A bare `"` inside an Android string resource is markup, not text — it never reaches the
 * compiled value** (aapt2's own rule for a `<string>`/`<item>` value, default "unquoted" mode).
 *
 * `Turn on "Do not disturb"?` compiles to `Turn on Do not disturb?`: the two quotes toggle
 * quoted mode and are silently dropped. The visible defect this guard closes was exactly that,
 * in seven values of the `values/` pack (`app_lost_session_note`, at
 * `app/src/main/res/values/strings.xml:260`, is the one place in the tree that already wrote the
 * fix — `\"Continue the game\"` — and every other quoted value there is
 * [AppSourceTree.aapt2Value]'s model).
 *
 * The one legitimate use of a bare quote is the wrapper idiom that buys an edge space aapt2
 * would otherwise trim — `" and "`, `" · retired"`, `" for tomorrow"` — where the whole value,
 * trimmed, is one quoted run and nothing else. A wrapper that does not actually need the space
 * (`setup_twins_name_quoted`'s old form, `"%1$s"`, which cooks to `%1$s` with no edge space) is
 * not that idiom: it is the same defect, having eaten the very quotes its key name promises.
 *
 * Every other unescaped quote is a violation, checked against the value aapt2 actually produces
 * ([AppSourceTree.aapt2Value]) rather than the raw text — the value is the subject, not a
 * substring of the tag.
 */
class ResourceQuoteTest {

    @Test
    fun `every resource pack exists and holds entries`() {
        for (pack in AppSourceTree.RESOURCE_PACKS) {
            assertTrue(AppSourceTree.file(pack.dir).isDirectory, "no directory at ${pack.dir}")
            assertTrue(AppSourceTree.entriesOf(pack).isNotEmpty(), "no entry read from ${pack.dir}")
        }
    }

    @Test
    fun `no resource value loses a quote to aapt2's markup mode`() {
        val violations = AppSourceTree.RESOURCE_PACKS.flatMap { pack ->
            AppSourceTree.entriesOf(pack).mapNotNull { entry -> violationOf(entry) }
        }
        assertTrue(violations.isEmpty(), violations.joinToString("\n"))
    }

    /** Null when [entry]'s value is fine — a resource reference, a value with no unescaped
     * quote, or a legitimate edge-space wrapper. Otherwise the message [assertTrue] prints. */
    private fun violationOf(entry: AppSourceTree.ResourceEntry): String? {
        val raw = entry.raw
        if (isEscapedReference(raw)) return null

        val quotePositions = unescapedQuotePositions(raw)
        if (quotePositions.isEmpty()) return null

        val trimmed = raw.trim()
        val trimStart = raw.indexOfFirst { !it.isWhitespace() }
        val trimEnd = raw.indexOfLast { !it.isWhitespace() }
        val cooked = AppSourceTree.aapt2Value(raw)
        val isWrapperShape = trimmed.length >= 2 &&
            trimmed.startsWith('"') &&
            trimmed.endsWith('"') &&
            quotePositions == listOf(trimStart, trimEnd)
        val boughtAnEdgeSpace = cooked.startsWith(' ') || cooked.endsWith(' ')
        if (isWrapperShape && boughtAnEdgeSpace) return null

        val quantitySuffix = entry.quantity?.let { " quantity=\"$it\"" } ?: ""
        return "${entry.where} ${entry.key}$quantitySuffix — " +
            "raw=`$raw` cooked=`$cooked` — a bare quote in this value is markup aapt2 drops, " +
            "not a wrapper that needs the edge space it buys"
    }

    /** A resource reference (`@string/…`) has no text for this guard to read — `\@` is the one
     * way to write a literal leading `@`, and that value is text like any other. */
    private fun isEscapedReference(raw: String): Boolean =
        raw.trim().let { it.startsWith('@') && !it.startsWith("\\@") }

    /** Every `"` in [raw] that is not itself escaped as `\"` — an escape of any kind, known or
     * not, consumes its backslash and the character after it, mirroring [AppSourceTree.aapt2Value]. */
    private fun unescapedQuotePositions(raw: String): List<Int> {
        val positions = mutableListOf<Int>()
        var i = 0
        while (i < raw.length) {
            if (raw[i] == '\\' && i + 1 < raw.length) {
                i += 2
            } else {
                if (raw[i] == '"') positions += i
                i++
            }
        }
        return positions
    }
}
