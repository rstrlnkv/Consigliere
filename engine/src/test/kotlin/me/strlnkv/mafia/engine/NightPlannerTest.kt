package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NightPlannerTest {

    /** Спортивная десятка: дон, две мафии, шериф, доктор и пятеро мирных. */
    private val sportClassic = mapOf(
        BuiltInRoles.DON to 1,
        BuiltInRoles.MAFIA to 2,
        BuiltInRoles.SHERIFF to 1,
        BuiltInRoles.DOCTOR to 1,
        BuiltInRoles.CIVILIAN to 5,
    )

    @Test
    fun `steps follow wake order`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.DOCTOR, BuiltInRoles.COURTESAN, BuiltInRoles.MAFIA))
        val order = NightPlanner.plan(state, catalog).map { it.roleId }
        assertEquals(listOf(BuiltInRoles.COURTESAN, BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF, BuiltInRoles.DOCTOR), order)
    }

    @Test
    fun `roles with no living holder are skipped`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN)).kill(seat(1))
        assertTrue(NightPlanner.plan(state, catalog).none { it.roleId == BuiltInRoles.SHERIFF })
    }

    @Test
    fun `faction attack is one step for the whole faction`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val step = NightPlanner.plan(state, catalog).single { it.roleId == BuiltInRoles.MAFIA }
        assertEquals(Actor.FACTION, step.actor)
        assertEquals(listOf(seat(1), seat(2)), step.actorSeats)
    }

    @Test
    fun `black roles sharing a faction attack get one shot between them`() {
        val state = gameWith(listOf(
            BuiltInRoles.DON, BuiltInRoles.GODFATHER, BuiltInRoles.MAFIA,
            BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val steps = NightPlanner.plan(state, catalog)

        val attacks = steps.filter { catalog.role(it.roleId).abilities[it.abilityIndex].action == ActionKind.ATTACK }
        assertEquals(1, attacks.size, "чёрные должны стрелять один раз за ночь")
        assertEquals(listOf(seat(1), seat(2), seat(3)), attacks.single().actorSeats)
        assertEquals(Actor.FACTION, attacks.single().actor)

        // Личная проверка дона — отдельный шаг, она не коллективная.
        val checks = steps.filter { catalog.role(it.roleId).abilities[it.abilityIndex].action == ActionKind.CHECK }
        assertEquals(1, checks.size)
        assertEquals(BuiltInRoles.DON, checks.single().roleId)
    }

    @Test
    fun `two solo roles sharing a wake order keep a stable order`() {
        val early = Role(
            id = RoleId("aardvark"), name = "Аардварк", faction = Faction.RED,
            abilities = listOf(catalog.role(BuiltInRoles.SHERIFF).abilities.single()),
            passive = Passive.NONE, wakeOrder = 45, builtIn = false,
        )
        val late = early.copy(id = RoleId("zebra"), name = "Зебра")
        val extended = catalog.withCustom(listOf(early, late))

        val roster = mapOf(early.id to 1, late.id to 1, BuiltInRoles.MAFIA to 1)
        val seats = listOf(Seat(seat(1), "А"), Seat(seat(2), "Б"), Seat(seat(3), "В"))
        val state = GameReducer.fold(
            listOf(
                tableSet(roster, seats, TableConfig(roster), from = extended),
                GameEvent.RolesAssigned(mapOf(seat(1) to late.id, seat(2) to early.id, seat(3) to BuiltInRoles.MAFIA)),
            ),
            extended,
        )

        val order = NightPlanner.plan(state, extended).map { it.roleId }
        assertEquals(listOf(BuiltInRoles.MAFIA, early.id, late.id), order)
    }

    @Test
    fun `spent once-per-game ability disappears from the plan`() {
        val start = gameWith(listOf(BuiltInRoles.GUNMAN, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val shot = listOf(NightAction(seat(1), BuiltInRoles.GUNMAN, 0, seat(3)))
        val afterNight = GameReducer.reduce(start, GameEvent.NightResolved(1, shot, NightResolver.resolve(start, catalog, shot)), catalog)
        val secondNight = GameReducer.reduce(afterNight, GameEvent.DayEnded(1), catalog)

        val plan = NightPlanner.plan(secondNight, catalog)
        assertTrue(plan.isNotEmpty(), "мафия жива, вторая ночь не может быть пустой")
        assertTrue(plan.none { it.roleId == BuiltInRoles.GUNMAN })
    }

    @Test
    fun `intro night has no action steps`() {
        val state = gameWith(listOf(
            BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN),
            table = config(mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.SHERIFF to 1, BuiltInRoles.CIVILIAN to 1), firstNightIsIntro = true))
        assertEquals(emptyList(), NightPlanner.plan(state, catalog))
    }

    @Test
    fun `the roster alone says who wakes and in what order`() {
        val order = NightPlanner.introOrder(config(sportClassic), catalog)

        assertEquals(
            listOf(
                IntroSlot(BuiltInRoles.MAFIA, count = 2),
                IntroSlot(BuiltInRoles.DON, count = 1),
                IntroSlot(BuiltInRoles.SHERIFF, count = 1),
                IntroSlot(BuiltInRoles.DOCTOR, count = 1),
            ),
            order,
        )
    }

    @Test
    fun `a role that never wakes is not asked about`() {
        val order = NightPlanner.introOrder(config(sportClassic), catalog)
        assertTrue(order.none { it.roleId == BuiltInRoles.CIVILIAN })
    }

    /**
     * Ночь знакомства идёт по составу, ночной мастер — по розданным ролям, и порядок у них
     * обязан быть один. Разойдись он — ведущий записал бы мафию первой, а будил бы её второй.
     */
    @Test
    fun `the intro order is the same order the night wizard wakes them in`() {
        val state = gameWith(
            listOf(
                BuiltInRoles.DON, BuiltInRoles.MAFIA, BuiltInRoles.COURTESAN,
                BuiltInRoles.SHERIFF, BuiltInRoles.DOCTOR, BuiltInRoles.CIVILIAN,
            ),
        )

        val introduced = NightPlanner.introOrder(state.config, catalog).map { it.roleId }
        // Дон стреляет вместе с мафией и проверяет отдельно — в плане он появляется дважды,
        // в знакомстве один раз. Сравниваются последовательности ролей, а не их числа.
        val woken = NightPlanner.plan(state, catalog).map { it.roleId }.distinct()

        assertEquals(woken, introduced)
    }

    @Test
    fun `roles sharing a wake order keep the same tie-break as the night plan`() {
        val early = Role(
            id = RoleId("aardvark"), name = "Аардварк", faction = Faction.RED,
            abilities = listOf(catalog.role(BuiltInRoles.SHERIFF).abilities.single()),
            passive = Passive.NONE, wakeOrder = 45, builtIn = false,
        )
        val late = early.copy(id = RoleId("zebra"), name = "Зебра")
        val extended = catalog.withCustom(listOf(early, late))

        val order = NightPlanner.introOrder(
            config(mapOf(late.id to 1, early.id to 1, BuiltInRoles.MAFIA to 1)),
            extended,
        )

        assertEquals(listOf(BuiltInRoles.MAFIA, early.id, late.id), order.map { it.roleId })
    }

    @Test
    fun `not-self rule removes the actor from allowed targets`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val step = NightPlanner.plan(state, catalog).single { it.roleId == BuiltInRoles.SHERIFF }
        assertEquals(listOf(seat(2), seat(3)), NightPlanner.allowedTargets(state, catalog, step, seat(1)))
    }

    @Test
    fun `doctor cannot repeat last night target`() {
        val start = gameWith(listOf(BuiltInRoles.DOCTOR, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val heal = listOf(NightAction(seat(1), BuiltInRoles.DOCTOR, 0, seat(3)))
        val afterNight = GameReducer.reduce(start, GameEvent.NightResolved(1, heal, NightResolver.resolve(start, catalog, heal)), catalog)
        val secondNight = GameReducer.reduce(afterNight, GameEvent.DayEnded(1), catalog)

        val step = NightPlanner.plan(secondNight, catalog).single { it.roleId == BuiltInRoles.DOCTOR }
        assertEquals(listOf(seat(2), seat(4)), NightPlanner.allowedTargets(secondNight, catalog, step, seat(1)))
    }

    @Test
    fun `a faction step may target anyone alive, including its own`() {
        val state = gameWith(listOf(
            BuiltInRoles.DON, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val shot = NightPlanner.plan(state, catalog)
            .single { catalog.role(it.roleId).abilities[it.abilityIndex].action == ActionKind.ATTACK }

        // Один и тот же список, кто бы из чёрных ни подавал заявку.
        assertEquals(listOf(seat(1), seat(2), seat(3), seat(4)), NightPlanner.allowedTargets(state, catalog, shot, seat(1)))
        assertEquals(listOf(seat(1), seat(2), seat(3), seat(4)), NightPlanner.allowedTargets(state, catalog, shot, seat(2)))
    }

    @Test
    fun `a seat outside the step is refused`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val step = NightPlanner.plan(state, catalog).single { it.roleId == BuiltInRoles.SHERIFF }
        assertFailsWith<IllegalArgumentException> {
            NightPlanner.allowedTargets(state, catalog, step, seat(3))
        }
    }

    @Test
    fun `two holders of one solo role share a step and are asked in turn`() {
        val state = gameWith(listOf(
            BuiltInRoles.DOCTOR, BuiltInRoles.DOCTOR, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val step = NightPlanner.plan(state, catalog).single { it.roleId == BuiltInRoles.DOCTOR }

        assertEquals(Actor.SOLO, step.actor)
        assertEquals(listOf(seat(1), seat(2)), step.actorSeats)
        // Личное правило считается от каждого носителя отдельно, а не от шага.
        assertEquals(listOf(seat(2), seat(3), seat(4)), NightPlanner.allowedTargets(state, catalog, step, seat(1)))
        assertEquals(listOf(seat(1), seat(3), seat(4)), NightPlanner.allowedTargets(state, catalog, step, seat(2)))
    }

    @Test
    fun `asking for a night plan during the day is refused`() {
        val start = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val day = GameReducer.reduce(
            start,
            GameEvent.NightResolved(1, emptyList(), NightResolver.resolve(start, catalog, emptyList())),
            catalog,
        )
        assertFailsWith<IllegalStateException> { NightPlanner.plan(day, catalog) }
    }

    @Test
    fun `dead seats are never allowed targets`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN)).kill(seat(3))
        val step = NightPlanner.plan(state, catalog).single { it.roleId == BuiltInRoles.SHERIFF }
        assertEquals(listOf(seat(2)), NightPlanner.allowedTargets(state, catalog, step, seat(1)))
    }
}
