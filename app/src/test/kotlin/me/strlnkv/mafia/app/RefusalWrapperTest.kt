package me.strlnkv.mafia.app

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
 * 1. Every exception message the game and archive screens read is an argument of a
 *    `…Template.format(` call — anchored on that call, not on a bare `.message`, so a message
 *    shown raw is caught wherever it is added in those files.
 * 2. Every template such a call names is bound to a resource whose value, in both languages,
 *    holds exactly one `%1$s` — so a real refusal from the engine comes out whole and framed,
 *    not swallowed by a template that lost its slot.
 *
 * Nothing here pins a count of sites: a new display site in these files joins the check by
 * itself, and one that moved away leaves the file without any `.message`, which is a canary.
 */
class RefusalWrapperTest {

    @Test
    fun `every exception message the game and archive screens show goes through a template`() {
        for (path in SITES) {
            val code = codeOf(path)
            val reads = MESSAGE_READ.findAll(code).toList()
            assertTrue(reads.isNotEmpty(), "$path reads no exception message — a display site moved, and SITES with it")

            val wrapped = WRAPPED.findAll(code).map { it.groups[2]!!.range.first }.toSet()
            val bare = reads.filter { it.range.first !in wrapped }
                .map { "$path:${lineOf(code, it.range.first)} ${it.value}" }
            assertEquals(emptyList(), bare, "an exception message reaches the screen without a localized template")
        }
    }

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

        val keys = SITES.flatMap { path ->
            val code = codeOf(path)
            WRAPPED.findAll(code).map { call ->
                val template = call.groupValues[1]
                val binding = Regex("""\b$template\s*=\s*stringResource\(R\.string\.(\w+)\)""")
                (listOf(code) + BINDINGS.map(::codeOf)).firstNotNullOfOrNull { binding.find(it)?.groupValues?.get(1) }
                    ?: error("$path formats into $template, which is bound to no R.string in $path or $BINDINGS")
            }.toList()
        }.distinct()
        assertTrue(keys.isNotEmpty(), "no template found at any display site — this check is looking at nothing")

        for (key in keys) {
            for ((language, template) in listOf("en" to AppSourceTree.englishString(key), "ru" to AppSourceTree.russianString(key))) {
                assertEquals(
                    listOf("%1\$s"),
                    SLOT.findAll(template).map { it.value }.toList(),
                    "$key ($language) must hold exactly one %1\$s slot for the refusal: \"$template\"",
                )
                for (refusal in refusals) {
                    val shown = template.format(refusal)
                    assertTrue(
                        refusal in shown && shown.length > refusal.length,
                        "$key ($language) does not frame the refusal whole: \"$shown\"",
                    )
                }
            }
        }
    }

    private fun codeOf(path: String): String {
        val file = AppSourceTree.file(path)
        assertTrue(file.isFile, "${file.path} not found — this check would be looking at nothing")
        return withoutComments(file.readText())
    }

    private fun lineOf(code: String, offset: Int): Int = code.substring(0, offset).count { it == '\n' } + 1

    /**
     * Blanks comments and keeps everything else in place, newlines included, so offsets still
     * map to the file's own lines. String literals are skipped over whole, so a `//` inside
     * one is not taken for a comment.
     */
    private fun withoutComments(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        fun blank(until: Int) {
            while (i < until) {
                out.append(if (text[i] == '\n') '\n' else ' ')
                i++
            }
        }
        while (i < text.length) {
            when {
                text.startsWith("//", i) -> blank(text.indexOf('\n', i).let { if (it < 0) text.length else it })
                text.startsWith("/*", i) -> blank(text.indexOf("*/", i + 2).let { if (it < 0) text.length else it + 2 })
                text.startsWith("\"\"\"", i) -> {
                    val end = text.indexOf("\"\"\"", i + 3).let { if (it < 0) text.length else it + 3 }
                    out.append(text, i, end)
                    i = end
                }
                text[i] == '"' -> {
                    var j = i + 1
                    while (j < text.length && text[j] != '"' && text[j] != '\n') j += if (text[j] == '\\') 2 else 1
                    val end = minOf(j + 1, text.length)
                    out.append(text, i, end)
                    i = end
                }
                else -> {
                    out.append(text[i])
                    i++
                }
            }
        }
        return out.toString()
    }

    private companion object {
        /** The display sites the owner's acceptance names (Task 19, Stage 5, part A). */
        val SITES = listOf(
            "app/src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt",
            "app/src/main/kotlin/me/strlnkv/mafia/app/archive/ArchiveViewModel.kt",
        )

        /** Where a template read through `words.` is bound to its resource. */
        val BINDINGS = listOf("app/src/main/kotlin/me/strlnkv/mafia/app/archive/ArchiveWords.kt")

        /** Any `<name>.message` — the read a display site makes of a caught exception. */
        val MESSAGE_READ = Regex("""\b(\w+)\.message\b""")

        /** `<name>Template.format(<name>.message` — the one shape a shown message may take here. */
        val WRAPPED = Regex("""\b(\w+Template)\.format\(\s*(\w+)\.message\b""")

        /** A format slot of any kind, so a second or a positional-less one is seen too. */
        val SLOT = Regex("""%(\d+\$)?[a-zA-Z]""")
    }
}
