package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NightResolverBlockTest {

    @Test
    fun `block removes a solo action`() {
        val state = gameWith(listOf(BuiltInRoles.COURTESAN, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.MANIAC, 0, seat(3)),
            ),
        )
        assertEquals(emptyList(), outcome.deaths)
        assertEquals(setOf(seat(2)), outcome.blocked)
    }

    @Test
    fun `block does not stop a collective faction attack`() {
        val state = gameWith(listOf(BuiltInRoles.COURTESAN, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(3)),
            ),
        )
        assertEquals(listOf(seat(3)), outcome.deaths.map { it.seat })
        assertEquals(setOf(seat(2)), outcome.blocked, "блок случился, просто не помешал")
    }

    /**
     * Красотка — единственная роль каталога, чья одна заявка и снимает способность,
     * и закрывает от смерти. Обе половины обязаны сработать за одну ночь: без блока
     * она телохранитель, без защиты — путана.
     */
    @Test
    fun `the beauty blocks and shields the same seat in one night`() {
        val state = gameWith(
            listOf(BuiltInRoles.BEAUTY, BuiltInRoles.MAFIA, BuiltInRoles.SEER, BuiltInRoles.CIVILIAN)
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.BEAUTY, 0, seat(3)),
                NightAction(seat(1), BuiltInRoles.BEAUTY, 1, seat(3)),
                NightAction(seat(3), BuiltInRoles.SEER, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(3)),
            ),
        )

        assertEquals(setOf(seat(3)), outcome.blocked, "выбранный красоткой этой ночью не ходит")
        assertEquals(emptyList(), outcome.checks, "проверка ясновидящего снята блоком")
        assertEquals(emptyList(), outcome.deaths, "и убит он тоже не был")
        assertEquals(listOf(AttackAbsorbed(seat(3), seat(1))), outcome.absorbed)
    }

    @Test
    fun `the thief blocks just like the courtesan`() {
        val state = gameWith(listOf(BuiltInRoles.THIEF, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.THIEF, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.MANIAC, 0, seat(3)),
            ),
        )
        assertEquals(emptyList(), outcome.deaths)
        assertEquals(setOf(seat(2)), outcome.blocked)
    }

    @Test
    fun `immune target ignores the block`() {
        val state = gameWith(listOf(BuiltInRoles.COURTESAN, BuiltInRoles.SILENT, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2))),
        )
        assertEquals(emptySet(), outcome.blocked)
    }

    @Test
    fun `an immune player keeps their own action`() {
        // У тихушника единственная способность коллективная, и она прошла бы фильтр
        // и без пассива. Нужна роль с личной способностью, иначе тест проверяет отчёт,
        // а не сам иммунитет.
        val stubborn = Role(
            id = RoleId("stubborn-doctor"),
            name = "Упрямый доктор",
            faction = Faction.RED,
            abilities = listOf(catalog.role(BuiltInRoles.DOCTOR).abilities.single()),
            passive = Passive.IMMUNE_TO_BLOCK,
            wakeOrder = 55,
            builtIn = false,
        )
        val extended = catalog.withCustom(listOf(stubborn))
        val roster = mapOf(
            BuiltInRoles.COURTESAN to 1,
            BuiltInRoles.MAFIA to 1,
            stubborn.id to 1,
            BuiltInRoles.CIVILIAN to 1,
        )
        val seats = listOf(Seat(seat(1), "А"), Seat(seat(2), "Б"), Seat(seat(3), "В"), Seat(seat(4), "Г"))
        val state = GameReducer.fold(
            listOf(
                tableSet(roster, seats, TableConfig(roster), from = extended),
                GameEvent.RolesAssigned(
                    mapOf(
                        seat(1) to BuiltInRoles.COURTESAN,
                        seat(2) to BuiltInRoles.MAFIA,
                        seat(3) to stubborn.id,
                        seat(4) to BuiltInRoles.CIVILIAN,
                    )
                ),
            ),
            extended,
        )

        val outcome = NightResolver.resolve(
            state, extended,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(3)),
                NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(4)),
                NightAction(seat(3), stubborn.id, 0, seat(4)),
            ),
        )

        assertEquals(emptySet(), outcome.blocked)
        assertEquals(emptyList(), outcome.deaths, "неблокируемый доктор всё равно закрыл выстрел")
    }

    @Test
    fun `two blockers block each other and both blocks land`() {
        val state = gameWith(
            listOf(BuiltInRoles.COURTESAN, BuiltInRoles.COURTESAN, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN)
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.COURTESAN, 0, seat(1)),
            ),
        )
        assertEquals(setOf(seat(1), seat(2)), outcome.blocked)
    }

    @Test
    fun `the blocked set is canonical regardless of action input order`() {
        // Все соседние поля NightOutcome уже канонизированы; blocked — множество,
        // а Set сериализуется массивом в порядке добавления, поэтому одна и та же
        // ночь, сведённая в разном порядке ввода, писала бы в архив разные JSON.
        val state = gameWith(
            listOf(BuiltInRoles.COURTESAN, BuiltInRoles.COURTESAN, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN)
        )
        val a = NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2))
        val b = NightAction(seat(2), BuiltInRoles.COURTESAN, 0, seat(1))

        val forward = NightResolver.resolve(state, catalog, listOf(a, b))
        val backward = NightResolver.resolve(state, catalog, listOf(b, a))

        assertEquals(listOf(seat(1), seat(2)), forward.blocked.toList())
        assertEquals(forward.blocked.toList(), backward.blocked.toList())
    }

    @Test
    fun `blocked doctor saves nobody`() {
        val state = gameWith(listOf(BuiltInRoles.COURTESAN, BuiltInRoles.MAFIA, BuiltInRoles.DOCTOR, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(3)),
                NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(4)),
                NightAction(seat(3), BuiltInRoles.DOCTOR, 0, seat(4)),
            ),
        )
        assertEquals(listOf(seat(4)), outcome.deaths.map { it.seat })
        assertTrue(outcome.absorbed.isEmpty())
    }
}
