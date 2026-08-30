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

    /**
     * `EVERY_NIGHT` не тратится: шериф из коробки стреляет и вторую ночь. Наш стрелок
     * на том же месте из плана исчезает — разница между ними ровно в `cadence`.
     */
    @Test
    fun `a red who shoots every night is planned again the next night`() {
        val start = gameWith(
            listOf(
                BuiltInRoles.SHERIFF_SHOOTER, BuiltInRoles.MAFIA,
                BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN,
            )
        )
        val shot = listOf(NightAction(seat(1), BuiltInRoles.SHERIFF_SHOOTER, 0, seat(3)))
        val afterNight = GameReducer.reduce(start, GameEvent.NightResolved(1, shot, NightResolver.resolve(start, catalog, shot)), catalog)
        val secondNight = GameReducer.reduce(afterNight, GameEvent.DayEnded(1), catalog)

        assertTrue(NightPlanner.plan(secondNight, catalog).any { it.roleId == BuiltInRoles.SHERIFF_SHOOTER })
    }

    /**
     * У судьи две независимых личных способности — ночная проверка и щит на завтрашний
     * суд, — и цели у них разные. Мастер спрашивает каждую отдельно, и пропасть ни один
     * шаг не имеет права: иначе половина роли за столом просто не сработает.
     *
     * Красотка стоит тут же и ровно для контраста: её вторая способность цель не выбирает,
     * а берёт, и шага у неё нет.
     */
    @Test
    fun `a role with two independent abilities gets a step for each`() {
        val state = gameWith(
            listOf(BuiltInRoles.BEAUTY, BuiltInRoles.JUDGE, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN)
        )

        val plan = NightPlanner.plan(state, catalog)

        assertEquals(
            listOf(
                BuiltInRoles.BEAUTY to 0,
                BuiltInRoles.MAFIA to 0,
                BuiltInRoles.JUDGE to 0,
                BuiltInRoles.JUDGE to 1,
            ),
            plan.map { it.roleId to it.abilityIndex },
        )
    }

    /**
     * Красотка в коробке делает **один** выбор с двумя следствиями: выбранный этой ночью
     * не пользуется способностями и не может быть убит. Способностей у неё в модели две,
     * но вторая связана с первой (`Ability.sharesTargetWith`) и цель у них общая —
     * значит и вопрос ведущему один, а не два.
     */
    @Test
    fun `an ability that shares a target has no step of its own`() {
        val state = gameWith(listOf(BuiltInRoles.BEAUTY, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))

        val plan = NightPlanner.plan(state, catalog)

        assertEquals(
            listOf(BuiltInRoles.BEAUTY to 0, BuiltInRoles.MAFIA to 0),
            plan.map { it.roleId to it.abilityIndex },
        )
        assertEquals(1, plan.count { it.roleId == BuiltInRoles.BEAUTY }, "у красотки один шаг ночи, не два")
    }

    /**
     * Правило про общую цель — свойство пары способностей, а не имени роли: самодельная
     * роль, собранная так же, обязана вести себя так же, иначе модель врёт про себя
     * ровно там, где ведущий её и расширяет.
     */
    @Test
    fun `a custom role built the same way behaves the same way`() {
        val homemade = Role(
            id = RoleId("hostess"),
            name = "Хозяйка",
            faction = Faction.RED,
            abilities = listOf(
                Ability(ActionKind.BLOCK, null, TargetRule.NOT_SELF, Cadence.EVERY_NIGHT, Actor.SOLO, Priority.BLOCK),
                Ability(
                    ActionKind.PROTECT_NIGHT, null, TargetRule.NOT_SELF, Cadence.EVERY_NIGHT, Actor.SOLO,
                    Priority.PROTECT, sharesTargetWith = 0,
                ),
            ),
            passive = Passive.NONE,
            wakeOrder = 70,
            builtIn = false,
        )
        val withHostess = catalog.withCustom(listOf(homemade))
        val roles = listOf(homemade.id, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN)
        val roster = roles.groupingBy { it }.eachCount()
        val seats = roles.mapIndexed { i, _ -> Seat(seat(i + 1), "Игрок ${i + 1}") }
        val state = GameReducer.fold(
            listOf(
                tableSet(roster, seats, from = withHostess),
                GameEvent.RolesAssigned(roles.mapIndexed { i, r -> seat(i + 1) to r }.toMap()),
            ),
            withHostess,
        )

        val plan = NightPlanner.plan(state, withHostess)

        assertEquals(1, plan.count { it.roleId == homemade.id }, "один выбор — один шаг, у самодельной роли тоже")

        val outcome = NightResolver.resolve(
            state, withHostess,
            listOf(NightAction(seat(1), homemade.id, 0, seat(3)), NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(3))),
        )
        assertEquals(setOf(seat(3)), outcome.blocked)
        assertEquals(emptyList(), outcome.deaths, "вторая половина заявки закрыла ту же цель")
    }

    /**
     * Две независимые способности по-прежнему дают два шага и две разные цели: дон
     * стреляет вместе с фракцией и проверяет сам. Свёртка красотки не имеет права
     * задеть этот случай — иначе дон перестанет проверять кого хочет.
     */
    @Test
    fun `the don shoots with his faction and checks on his own, and those are two steps`() {
        val state = gameWith(
            listOf(BuiltInRoles.DON, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)
        )

        val plan = NightPlanner.plan(state, catalog)

        assertEquals(
            listOf(BuiltInRoles.MAFIA to 0, BuiltInRoles.DON to 1),
            plan.map { it.roleId to it.abilityIndex },
            "выстрел фракции и проверка дона — разные шаги",
        )

        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.DON, 0, seat(3)),
                NightAction(seat(1), BuiltInRoles.DON, 1, seat(4)),
            ),
        )
        assertEquals(listOf(seat(3)), outcome.deaths.map { it.seat }, "выстрел ушёл в свою цель")
        assertEquals(listOf(seat(4)), outcome.checks.map { it.target }, "а проверка — в свою")
    }

    /** Себя судья закрыть может — коробка это прямо разрешает, и мастер ночи не мешает. */
    @Test
    fun `the judge may point at himself for the vote shield`() {
        val state = gameWith(listOf(BuiltInRoles.JUDGE, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val shield = NightPlanner.plan(state, catalog)
            .single { it.roleId == BuiltInRoles.JUDGE && it.abilityIndex == 1 }

        assertTrue(seat(1) in NightPlanner.allowedTargets(state, catalog, shield, seat(1)))
    }
}
