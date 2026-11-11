package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **A pack word is never lowered in code; only host data is.** The scan reads `:app` main code
 * (`app/src/main/kotlin`), comments stripped.
 *
 * Lowering a word is a Russian assumption: English keeps a faction's name capitalised
 * mid-sentence, and a language added later has its own rule. A pack word read mid-sentence
 * gets its own key per language (`common_faction_label_mid_*`, `common_faction_verdict_mid_*`, `common_foul_reason_*_mid`); host data (a role name, a nickname,
 * a search query) has no key, so it is the one thing code may lower
 * ([[how-the-words-are-chosen#A language is a fact of the resource, not a branch of the code]]).
 *
 * The registry is the list of who may, each with the reason it is host data. A call not on
 * the list fails; a listed entry that no longer matches fails too, so the list cannot rot
 * into a list of exceptions nobody reads.
 */
class LoweredWordRegistryTest {

    /** file (under the package) to the source fragment of the call, and why it is host data. */
    private data class Allowed(val file: String, val fragment: String, val why: String)

    private val allowed = listOf(
        Allowed("club/ClubSearch.kt", "val needle = query.trim().lowercase()", "the host's typed query"),
        Allowed("club/ClubSearch.kt", ".any { it.lowercase().contains(needle) }", "a club player's name"),
        Allowed("club/Guests.kt", ".map { it.trim().lowercase() }", "guest names the host typed"),
        Allowed("club/Guests.kt", "val key = name.lowercase()", "a guest name the host typed"),
        Allowed("setup/ClubSuggestion.kt", "text.trim().lowercase().replace('ё', 'е')", "a name the host typed, folded for matching"),
        Allowed("roles/RoleDraft.kt", "name.trim().lowercase()", "the host's role name, folded into an id"),
        Allowed("common/AbilityText.kt", "catalog.role(it).name.lowercase()", "a role name, which the host may rename"),
        Allowed("night/NightText.kt", "roleName.replaceFirstChar(Char::lowercase)", "a role name, passed in both forms"),
    )

    private val lowering = Regex("""replaceFirstChar\(Char::lowercase\)|\.lowercase\(|\.toLowerCase\(|lowercaseChar\(""")

    /** Lines of [code] (comments already stripped) that lower something, as `path:line`. */
    private fun calls(path: String, code: String): List<Pair<String, String>> =
        code.lines().withIndex()
            .filter { lowering.containsMatchIn(it.value) }
            .map { "$path:${it.index + 1}" to it.value.trim() }

    private fun unlisted(path: String, code: String): List<String> =
        calls(path, code)
            .filter { (_, line) -> allowed.none { it.file == path && line.contains(it.fragment) } }
            .map { (where, line) -> "$where  $line" }

    private fun scanTree(): Pair<List<String>, Set<Allowed>> {
        val offenders = mutableListOf<String>()
        val matched = mutableSetOf<Allowed>()
        for (file in AppSourceTree.files(AppSourceTree.MODULE)) {
            val path = file.toRelativeString(AppSourceTree.root())
            val code = AppSourceTree.stripComments(file.readText())
            offenders += unlisted(path, code)
            calls(path, code).forEach { (_, line) ->
                allowed.filter { it.file == path && line.contains(it.fragment) }.forEach(matched::add)
            }
        }
        return offenders to matched
    }

    @Test
    fun `canary - the scan sees a lowered pack word and ignores a comment`() {
        val pack = "val s = words.foulReasonMidLabels.getValue(r).replaceFirstChar(Char::lowercase)\n"
        assertEquals(1, unlisted("archive/Fake.kt", pack).size, "the scan missed a lowered pack word")
        val commented = AppSourceTree.stripComments("// factionLabel(f).lowercase()\nval x = 1\n")
        assertEquals(emptyList(), unlisted("archive/Fake.kt", commented), "a comment counted as a call")
        val (_, matched) = scanTree()
        assertTrue(matched.size >= 5, "only ${matched.size} allowed sites found in the tree — the scan is looking at nothing")
    }

    @Test
    fun `only host data is lowered in code, never a word of the language pack`() {
        val (offenders, _) = scanTree()
        assertEquals(
            emptyList(),
            offenders,
            "a pack word is lowered in code. A pack word read mid-sentence needs its own key per " +
                "language (`common_faction_label_mid_*`, `common_faction_verdict_mid_*`, `common_foul_reason_*_mid`); only host data (a role name, " +
                "a nickname, a typed query) may be lowered, and then it goes on the allow-list above " +
                "with its reason",
        )
    }

    @Test
    fun `every allowed site still exists`() {
        val (_, matched) = scanTree()
        assertEquals(
            emptyList(),
            allowed.filter { it !in matched },
            "an allowed site no longer matches the source — remove it from the list",
        )
    }
}
