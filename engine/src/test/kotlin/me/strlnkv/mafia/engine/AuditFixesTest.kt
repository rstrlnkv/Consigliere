package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Правила, дописанные по аудиту 2026-09-02. Каждый тест — один пункт разбора
 * (`docs/reviews/2026-09-02-night-audit.md`); имя пункта
 * стоит в подписи, чтобы разбор и проверка читались рядом.
 */
class AuditFixesTest {

    private fun seatsFor(roles: List<RoleId>) = roles.mapIndexed { i, _ -> Seat(seat(i + 1), "Игрок ${i + 1}") }

    private fun started(roles: List<RoleId>, from: RoleCatalog = catalog): Game {
        val roster = roles.groupingBy { it }.eachCount()
        val game = Game(from)
        game.start(config(roster), seatsFor(roles), roster.keys.map(from::role))
        return game
    }

    private fun dealt(roles: List<RoleId>, from: RoleCatalog = catalog): Game =
        started(roles, from).also { game ->
            game.assignRoles(roles.mapIndexed { i, r -> seat(i + 1) to r }.toMap())
        }

    // ---- AUDIT 1.1: две заявки на один шаг фракции ----

    @Test
    fun `a faction fires once a night, whoever of its members claims`() {
        val game = dealt(listOf(BuiltInRoles.DON, BuiltInRoles.MAFIA) + List(5) { BuiltInRoles.CIVILIAN })
        val step = factionAttack(game.state)

        val refused = assertFailsWith<IllegalArgumentException> {
            game.commitNight(
                listOf(
                    NightAction(seat(2), step.roleId, step.abilityIndex, seat(4)),
                    NightAction(seat(1), step.roleId, step.abilityIndex, seat(5)),
                ),
            )
        }
        assertTrue("once a night" in refused.message!!, refused.message)
        assertEquals(2, game.events.size, "отвергнутая ночь в ленту не попала")
    }

    // ---- AUDIT 2.8: самодельная роль с проверкой на нуле и чужим выстрелом ----

    @Test
    fun `a custom black role may check on its own and shoot with the faction the same night`() {
        val consigliere = Role(
            id = RoleId("consigliere"),
            name = "Консильери",
            faction = Faction.BLACK,
            abilities = listOf(
                Ability(ActionKind.CHECK, Reveals.EXACT_ROLE, TargetRule.NOT_SELF, Cadence.EVERY_NIGHT, Actor.SOLO, Priority.CHECK),
                Ability(ActionKind.ATTACK, null, TargetRule.NOT_SELF, Cadence.EVERY_NIGHT, Actor.FACTION, Priority.ATTACK),
            ),
            passive = Passive.NONE,
            wakeOrder = 26,
            builtIn = false,
        )
        val custom = catalog.withCustom(listOf(consigliere))
        val game = dealt(listOf(consigliere.id, BuiltInRoles.MAFIA) + List(4) { BuiltInRoles.CIVILIAN }, custom)
        val shot = factionAttack(game.state, custom)

        val outcome = game.commitNight(
            listOf(
                NightAction(seat(1), shot.roleId, shot.abilityIndex, seat(4)),
                NightAction(seat(1), consigliere.id, 0, seat(5)),
            ),
        )

        assertEquals(listOf(seat(4)), outcome.deaths.map { it.seat })
        assertEquals(1, outcome.checks.size)
    }

    // ---- AUDIT 2.7: блок снимает коллективный ход, только когда снял всех его носителей ----

    @Test
    fun `a block on one of two mafiosi leaves the collective shot standing`() {
        val state = gameWith(
            listOf(BuiltInRoles.BEAUTY, BuiltInRoles.MAFIA, BuiltInRoles.DON, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN),
        )
        val shot = factionAttack(state)
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.BEAUTY, 0, seat(2)),
                NightAction(seat(3), shot.roleId, shot.abilityIndex, seat(4)),
            ),
        )
        // Решение владельца: коллективный ход снимается, только когда заблокированы **все**
        // живые носители. Здесь заблокирован один мафиози из двух, выстрел подал дон — и он
        // прошёл. Случай «заблокирован единственный стреляющий» держит `NightResolverBlockTest`.
        assertEquals(listOf(seat(4)), outcome.deaths.map { it.seat }, "выстрел подал незаблокированный дон")
        assertEquals(setOf(seat(2)), outcome.blocked)
    }

    @Test
    fun `a block on a red seat leaves the mafia shot alone`() {
        val state = gameWith(
            listOf(BuiltInRoles.BEAUTY, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN),
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.BEAUTY, 0, seat(3)),
                NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(4)),
            ),
        )
        assertEquals(listOf(seat(4)), outcome.deaths.map { it.seat })
    }

    @Test
    fun `a blocked solo attacker of another faction does not drag the mafia down`() {
        val state = gameWith(
            listOf(BuiltInRoles.BEAUTY, BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN),
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.BEAUTY, 0, seat(3)),
                NightAction(seat(3), BuiltInRoles.MANIAC, 0, seat(4)),
                NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(5)),
            ),
        )
        assertEquals(listOf(seat(5)), outcome.deaths.map { it.seat }, "маньяк снят, мафия стреляет")
    }

    // ---- AUDIT 1.6 / 3.3: finish ----

    @Test
    fun `finish refuses before the roles are dealt`() {
        val game = started(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        assertFailsWith<IllegalStateException> { game.finish() }
        assertEquals(Phase.RoleAssignment, game.state.phase)
        assertEquals(1, game.events.size)
    }

    @Test
    fun `finish refuses a second time`() {
        val game = dealt(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        game.finish()
        assertFailsWith<IllegalStateException> { game.finish() }
        assertEquals(1, game.events.count { it is GameEvent.GameFinished })
    }

    // ---- AUDIT 1.7: фол и удаление вне «играбельной» фазы ----

    @Test
    fun `a foul and a removal are accepted while the roles are being dealt`() {
        val game = started(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        assertTrue(game.giveFoul(seat(3), FoulReason.ABUSE), "дисквалифицирующий фол выводит сразу")
        game.removePlayer(seat(2), RemovalReason.LEFT_TABLE)
        assertEquals(listOf(seat(2), seat(3)), game.state.players.filterNot { it.alive }.map { it.seat })
        assertEquals(Phase.RoleAssignment, game.state.phase, "раздача не сдвинулась")
    }

    @Test
    fun `a foul is recorded after a night that decided the game`() {
        val game = dealt(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2))))
        assertTrue(game.winState() is WinState.Won, "паритет — партия решена")

        game.giveFoul(seat(3), FoulReason.NIGHT_CONTACT)
        assertTrue(game.events.any { it is GameEvent.FoulGiven })
        game.finish()
        assertEquals(Phase.Finished, game.state.phase)
    }

    @Test
    fun `a foul is still refused on a table that is not set`() {
        assertFailsWith<IllegalStateException> { Game(catalog).giveFoul(seat(1), FoulReason.ABUSE) }
    }

    // ---- AUDIT 3.2 / 3.12: круги голосования ----

    private fun atDay(): Game {
        val game = dealt(listOf(BuiltInRoles.MAFIA) + List(4) { BuiltInRoles.CIVILIAN })
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(5))))
        assertEquals(Phase.Day(1), game.state.phase)
        return game
    }

    @Test
    fun `a second round must be the runoff the first one produced`() {
        val game = atDay()
        val refused = assertFailsWith<IllegalArgumentException> {
            game.commitVote(
                listOf(
                    VoteRound(listOf(seat(3)), mapOf(seat(3) to 2)),
                    VoteRound(listOf(seat(2)), mapOf(seat(2) to 3)),
                ),
            )
        }
        assertTrue("does not follow" in refused.message!!, refused.message)
    }

    @Test
    fun `a runoff that follows from the first round is accepted`() {
        val game = atDay()
        val step = game.commitVote(
            listOf(
                VoteRound(listOf(seat(2), seat(3)), mapOf(seat(2) to 2, seat(3) to 2)),
                VoteRound(listOf(seat(2), seat(3)), mapOf(seat(2) to 3, seat(3) to 1)),
            ),
        )
        assertEquals(listOf(seat(2)), (step as VoteStep.Decided).eliminated)
    }

    @Test
    fun `more votes than hands at the table is refused`() {
        val game = atDay()
        assertFailsWith<IllegalArgumentException> {
            game.commitVote(listOf(VoteRound(listOf(seat(3)), mapOf(seat(3) to 40))))
        }
    }

    @Test
    fun `votes for a seat that was not put up are refused`() {
        val game = atDay()
        assertFailsWith<IllegalArgumentException> {
            game.commitVote(listOf(VoteRound(listOf(seat(3)), mapOf(seat(3) to 1, seat(2) to 2))))
        }
    }

    @Test
    fun `votes from a dead seat are refused`() {
        val game = atDay()
        assertFailsWith<IllegalArgumentException> {
            game.commitVote(listOf(VoteRound(listOf(seat(5)), mapOf(seat(5) to 2))))
        }
    }

    // ---- AUDIT 3.10 / 3.6 / 3.5 / 3.4 ----

    @Test
    fun `a table without seats is refused`() {
        assertFailsWith<IllegalArgumentException> {
            Game(catalog).start(config(emptyMap()), emptyList(), emptyList())
        }
    }

    @Test
    fun `start refuses roles that are not the catalog's own`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val stranger = catalog.role(BuiltInRoles.MAFIA).copy(name = "Другая мафия")
        assertFailsWith<IllegalArgumentException> {
            Game(catalog).start(config(roster), seatsFor(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)), listOf(stranger, catalog.role(BuiltInRoles.CIVILIAN)))
        }
    }

    @Test
    fun `a catalog refuses two roles under one id`() {
        val sheriff = catalog.role(BuiltInRoles.SHERIFF)
        assertFailsWith<IllegalArgumentException> { RoleCatalog.of(listOf(sheriff, sheriff.copy(name = "Второй шериф"))) }
        val custom = sheriff.copy(id = RoleId("mine"), builtIn = false)
        assertFailsWith<IllegalArgumentException> { catalog.withCustom(listOf(custom, custom)) }
    }

    @Test
    fun `a roster with a zero or negative count is refused`() {
        val zero = RosterValidator.validate(mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 3, BuiltInRoles.DOCTOR to 0), 4, catalog)
        assertTrue(RosterError.EmptyRole in zero.errors)
        val negative = RosterValidator.validate(mapOf(BuiltInRoles.MAFIA to -1, BuiltInRoles.CIVILIAN to 5), 4, catalog)
        assertTrue(RosterError.EmptyRole in negative.errors)
    }

    // ---- AUDIT 3.9: кодек ----

    @Test
    fun `an archive with an unknown event type is refused in words`() {
        val payload = """{"version":${Engine.SCHEMA_VERSION},"events":[{"type":"Teleport"}]}"""
        val refused = assertFailsWith<IllegalArgumentException> { EventCodec.decode(payload) }
        assertTrue("cannot be read" in refused.message!!, refused.message)
    }

    // ---- AUDIT 3.11: кэш исхода ----

    @Test
    fun `ending follows the log through undo`() {
        val game = dealt(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        assertNotNull(game.ending(), "паритет сразу после раздачи")
        game.undo()
        assertNull(game.ending(), "раздача снята — исхода нет")
        game.assignRoles(mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.CIVILIAN))
        assertNotNull(game.ending())
    }
}
