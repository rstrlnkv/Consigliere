package me.strlnkv.mafia.app.roles

import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.setup.FakeCustomRoleRepository
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The taken-id refusal, on the two things `RoleDraftTest` cannot see (Task 19, Stage 5, part B).
 *
 * 1. **The refusal names the id.** `RoleDraftTest` and `RoleEditorViewModelTest` compare the
 *    message with `problemIdTakenTemplate.format(id)` — the same call the code makes, so both
 *    stay green if the template loses its `%1$s` slot, and so does `lint`'s `StringFormatCount`,
 *    which only compares one locale with the other. Proven: dropping `%1$s` from
 *    `roles_problem_id_taken_template` in *both* packs leaves `./gradlew test lint` green while
 *    the host reads "this id is taken" without being told which. The assertion here is on the
 *    structure — the id must appear in the words the screen shows, in every language the app
 *    ships — not on
 *    the sentence around it.
 * 2. **The form's refusal and `:data`'s door give one answer.** `RoleDraft.idTakenByBuiltIn`
 *    duplicates `CustomRoleRepository.kt:65`'s decision, and "a check of one half of a
 *    duplicated decision confirms its own half however far the halves have drifted"
 *    [[how-the-checking-is-arranged#What makes a check]]: both halves are driven to the same state here, through the real caller
 *    (`RoleEditorViewModel.save`), and required to agree — for the id as typed and for the
 *    shapes a host's finger actually produces, with spaces and in another case. `RoleId`
 *    normalises nothing, so `Sheriff` is a free id and must go through; ` sheriff ` is the
 *    taken one, because the form trims (`RoleDraft.withId`), and must not.
 *
 * `saves` is what tells the two refusals apart: both leave words on screen, and only the
 * counter says whether `:data`'s door was ever knocked on.
 */
class RoleIdRefusalTest {

    private val words = testRoleWords()

    private val builtIn = RoleCatalog.builtIn()

    /**
     * Run through [AppSourceTree.eachLanguage] rather than over a two-entry list written here:
     * the two packs were named by hand in this file, in `RefusalWrapperTest` and in
     * `archive/DateLanguageTest` alike — three private copies of one loop — and a third pack
     * would have stood outside all three while every one of them went on reading "both".
     * The helper also names the language in the failure, which each copy had to say itself.
     */
    @Test
    fun `the taken-id refusal carries the id itself, in every language`() {
        val id = "sheriff"
        AppSourceTree.eachLanguage { language ->
            val template = language.string(KEY)
            assertEquals(
                listOf("%1\$s"),
                AppSourceTree.FORMAT_SLOT.findAll(template).map { it.value }.toList(),
                "$KEY must hold exactly one %1\$s slot for the id: \"$template\"",
            )
            val shown = template.format(id)
            assertTrue(
                id in shown && shown.length > template.length - SLOT_LENGTH,
                "$KEY does not name the id it refuses: \"$shown\"",
            )
        }
    }

    @Test
    fun `the words the form shows name the built-in id they refuse`() {
        for (built in builtIn.all) {
            val shown = assertNotNull(
                RoleDraft().withName("Mine").withId(built.id.value).problem(words),
                "the form let ${built.id.value} through without a word",
            )
            assertTrue(
                built.id.value in shown,
                "the refusal does not say which id is taken: \"$shown\" (${built.id.value})",
            )
        }
    }

    @Test
    fun `the form refuses exactly the ids the repository's door refuses`() = runTest {
        for (raw in ID_SHAPES) {
            val roles = FakeCustomRoleRepository()
            val editor = RoleEditorViewModel(roles, words).also { it.refresh(builtIn) }
            editor.create()
            editor.change(RoleDraft().withName("Mine").withId(raw))

            val typed = assertNotNull(editor.draft, "the editor closed the form").id
            val doorRefuses = builtIn.contains(RoleId(typed))
            val saved = editor.save()

            assertEquals(
                !doorRefuses,
                saved,
                "id [$raw] typed as [$typed]: the door ${if (doorRefuses) "refuses" else "accepts"} it, the form says saved=$saved",
            )
            assertEquals(
                if (doorRefuses) 0 else 1,
                roles.saves,
                "id [$raw] typed as [$typed]: a taken id must be refused before :data's door, a free one must reach it",
            )
        }
    }

    private companion object {
        const val KEY = "roles_problem_id_taken_template"

        /** The shapes a host's finger produces — `RoleId` normalises neither case nor spaces. */
        val ID_SHAPES = listOf(
            "sheriff",
            "Sheriff",
            "SHERIFF",
            " sheriff ",
            "sheriff ",
            // A Cyrillic id — written as escapes, per this tree's rule against a bare
            // Cyrillic letter outside `values-ru/`; it reads "sheriff" in Russian.
            "\u0448\u0435\u0440\u0438\u0444",
            "sheriff2",
        )

        /** `%1${'$'}s` — what the slot costs the template's own length. */
        const val SLOT_LENGTH = 4
    }
}
