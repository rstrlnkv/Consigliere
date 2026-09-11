package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.night.testAbilityWords
import me.strlnkv.mafia.app.roles.describe
import me.strlnkv.mafia.app.roles.testRoleWords
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.RoleCatalog

/**
 * **A faction word read mid-sentence comes from its own field, never from the heading word
 * lowered by the caller** (Task 19, Stage 3).
 *
 * `roles/RoleListScreen.kt`'s `describe()` and `common/AbilityText.kt`'s check sentence used to
 * call `.lowercase()` over `factionLabel`/`factionVerdict` — a Russian assumption, since English
 * keeps a faction's name capitalised wherever it stands. The migration gave each language the
 * mid-sentence form as a key of its own. In Russian that key and the lowered heading are the
 * same word, so every check built on `testFactionWords()` stays green if the `.lowercase()`
 * comes back; only an English phone would see the difference, and no check reads English here.
 *
 * So the words below are sentinels rather than any language: no mid-sentence field can be
 * produced from its heading field by lowering it, and the check asks which of the two fields
 * reached the line — a structure, not a value.
 */
class FactionMidSentenceTest {

    private val catalog = RoleCatalog.builtIn()

    private val words = FactionWords(
        labelRed = "Heading-Red",
        labelBlack = "Heading-Black",
        labelNeutral = "Heading-Neutral",
        labelMidRed = "inline-red",
        labelMidBlack = "inline-black",
        labelMidNeutral = "inline-neutral",
        verdictRed = "Verdict-Red",
        verdictBlack = "Verdict-Black",
        verdictNeutral = "Verdict-Neutral",
        // No mid-sentence sentinel contains its heading sentinel in any case — otherwise the
        // `assertFalse` below would go red on the correct field.
        verdictMidBlack = "inline-mafia",
        actorRed = "Actor-Red",
        actorBlack = "Actor-Black",
        actorNeutral = "Actor-Neutral",
    )

    private fun heading(faction: Faction): String = factionLabel(faction, words)

    @Test
    fun `the role list row names the faction by its mid-sentence field`() {
        for (faction in Faction.entries) {
            val role = assertNotNull(
                catalog.all.firstOrNull { it.faction == faction },
                "the built-in catalogue has no $faction role — this check would look at nothing",
            )
            val row = describe(role, testRoleWords(), words)

            assertTrue(
                factionLabelMidSentence(faction, words) in row,
                "the row for ${role.id} does not carry the mid-sentence field for $faction: $row",
            )
            assertFalse(
                row.contains(heading(faction), ignoreCase = true),
                "the row for ${role.id} carries the heading word for $faction, in some case, " +
                    "instead of its own mid-sentence field: $row",
            )
        }
    }

    @Test
    fun `the check sentence names mafia by its mid-sentence field`() {
        val checker = assertNotNull(
            catalog.all.firstOrNull { role ->
                role.abilities.any { it.action == ActionKind.CHECK && it.reveals == Reveals.FACTION }
            },
            "the built-in catalogue has no role whose check reveals a faction — this check would look at nothing",
        )
        val briefing = roleBriefing(checker, catalog, testAbilityWords(), words)
        val claims = listOfNotNull(briefing.tonight, briefing.extra).joinToString(" ")

        assertTrue(
            words.verdictMidBlack in claims,
            "${checker.id}'s check sentence does not carry the mid-sentence verdict field: $claims",
        )
        assertFalse(
            claims.contains(words.verdictBlack, ignoreCase = true),
            "${checker.id}'s check sentence carries the heading verdict, in some case, " +
                "instead of its own mid-sentence field: $claims",
        )
    }
}
