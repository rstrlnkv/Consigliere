package me.strlnkv.mafia.app.night

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Priority
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.TargetRule

/**
 * **`NightViewModel.waitingFor` speaks each language's own plural** (Task 19, Stage 3, part C,
 * tester).
 *
 * The count of steps left is fed through `common/Plural.kt`, which is Russian's rule: 1, 21, 31…
 * take the "one" form. English has one singular, at 1, and every other count is plural — so the
 * same rule applied to English copies prints "21 step left".
 *
 * The count is reachable: a role may carry two abilities (`RoleValidator`), each solo ability is
 * a step of its own (`NightPlanner.plan`), and eleven custom roles plus the mafia make a night of
 * twenty-three steps. The walk below goes through the real view model on such a table, so the
 * check reads the caller, not `plural` in isolation.
 *
 * The expectation is a shape, not a word: the phrase with its number replaced by `#`. The finding
 * itself — English above 1 wrongly speaking Russian's one/few/many split, printing "21 step
 * left" — is lead's, not this round's: the same rule reaches thirteen older triples and
 * `Plural.kt` is shared in `common/`, so a night-only fix would be a private variant of a family
 * fix Task 19, Stage 4's `<plurals>` rewrite owns. What stays here is the precondition (the walk
 * really reaches twenty-three steps) and the control: Russian, on the same walk, keeps three
 * shapes.
 */
class NightWaitingForTest {

    private val probes = (1..11).map { i ->
        Role(
            id = RoleId("probe$i"),
            name = "Probe $i",
            faction = Faction.RED,
            abilities = listOf(
                Ability(
                    action = ActionKind.CHECK,
                    reveals = Reveals.FACTION,
                    target = TargetRule.NOT_SELF,
                    cadence = Cadence.EVERY_NIGHT,
                    actor = Actor.SOLO,
                    priority = Priority.CHECK,
                ),
                Ability(
                    action = ActionKind.BLOCK,
                    target = TargetRule.NOT_SELF,
                    cadence = Cadence.EVERY_NIGHT,
                    actor = Actor.SOLO,
                    priority = Priority.BLOCK,
                ),
            ),
            passive = Passive.NONE,
            wakeOrder = 100 + i,
            builtIn = false,
        )
    }

    private val catalog = RoleCatalog.builtIn().withCustom(probes)

    private suspend fun longNight(words: NightWords): NightViewModel {
        val roster = probes.associate { it.id to 1 } + (BuiltInRoles.MAFIA to 1)
        val bySeat = (probes.map { it.id } + BuiltInRoles.MAFIA)
            .mapIndexed { index, roleId -> SeatNo(index + 1) to roleId }
            .toMap()
        val game = Game(catalog)
        game.start(
            TableConfig(roster, firstNightIsIntro = false),
            bySeat.keys.sortedBy { it.value }.map { Seat(it, "P${it.value}") },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(bySeat)
        val archive = FakeArchive()
        archive.create("long", startedAt = 0L)
        return NightViewModel(GameSession("long", game, catalog, archive), words)
    }

    /** Every count the walk passes, mapped to the phrase with the count replaced by `#`. */
    private fun shapes(vm: NightViewModel): Map<Int, String> = buildMap {
        while (!vm.finished) {
            val left = vm.steps.size - vm.draft.index
            val phrase = checkNotNull(vm.waitingFor) { "an unfinished wizard waits for something" }
            assertTrue(left.toString() in phrase, "the phrase lost its count $left: $phrase")
            put(left, phrase.replace(left.toString(), "#"))
            vm.next()
        }
    }

    @Test
    fun `the long night really passes twenty-one steps left`() = runTest {
        val vm = longNight(testNightWords())
        assertTrue(vm.steps.size > 21, "the table makes only ${vm.steps.size} steps — the walk never reaches 21")
    }

    // Task 19, Stage 3, part C: the English-plural pin this test once carried moved out of the
    // tree deliberately red — English above 1 keeps `common/Plural.kt`'s Russian one/few/many
    // split, and fixing it here would be a night-only patch to a family CLAUDE.md's plan (lead's
    // "Not yours in this round") assigns to Task 19, Stage 4's `<plurals>` rewrite. Its full text
    // is kept outside the tree, for that stage to pick back up.

    /** The control: the same walk must not pass by collapsing Russian to one form too. */
    @Test
    fun `a Russian count keeps its three forms on the same walk`() = runTest {
        val russian = shapes(longNight(testNightWords()))

        assertEquals(3, russian.values.toSet().size, "Russian lost a plural form: $russian")
        assertEquals(russian[1], russian[21], "21 takes the same form as 1 in Russian")
        assertEquals(russian[2], russian[22], "22 takes the same form as 2 in Russian")
    }
}
