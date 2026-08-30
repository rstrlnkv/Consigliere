package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class NightResolverAttackTest {

    private fun attackBy(seat: SeatNo, roleId: RoleId, target: SeatNo) =
        NightAction(seat, roleId, abilityIndex = 0, target = target)

    @Test
    fun `a collective shot kills the target and leaves no hand`() {
        // Стреляет фракция, а не место: даже когда заявку подал один её член,
        // подписывать смерть его номером — значит назвать стрелка, которого не было.
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(state, catalog, listOf(attackBy(seat(1), BuiltInRoles.MAFIA, seat(2))))
        assertEquals(listOf(Death(seat(2), DeathCause.NIGHT_ATTACK, by = null)), outcome.deaths)
    }

    @Test
    fun `three members of one faction shooting together name no hand at all`() {
        val state = gameWith(
            listOf(
                BuiltInRoles.DON, BuiltInRoles.MAFIA, BuiltInRoles.GODFATHER,
                BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN,
            )
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.DON, seat(5)),
                attackBy(seat(2), BuiltInRoles.MAFIA, seat(5)),
                attackBy(seat(3), BuiltInRoles.GODFATHER, seat(5)),
            ),
        )
        assertEquals(listOf(Death(seat(5), DeathCause.NIGHT_ATTACK, by = null)), outcome.deaths)
    }

    @Test
    fun `a lone killer is still named as the hand`() {
        // Маньяк стреляет сам за себя — тут рука настоящая, и она обязана остаться.
        val state = gameWith(listOf(BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(state, catalog, listOf(attackBy(seat(1), BuiltInRoles.MANIAC, seat(2))))
        assertEquals(listOf(Death(seat(2), DeathCause.NIGHT_ATTACK, by = seat(1))), outcome.deaths)
    }

    @Test
    fun `mafia and maniac shoot at the same time and both shots land`() {
        // Расклад из спеки: мафия убивает мирного, маньяк убивает мафию, гибнут оба.
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.MAFIA, seat(3)),
                attackBy(seat(2), BuiltInRoles.MANIAC, seat(1)),
            ),
        )
        assertEquals(setOf(seat(1), seat(3)), outcome.deaths.map { it.seat }.toSet())
    }

    // ── Красный, стреляющий каждую ночь ──────────────────────────────────────────
    //
    // Новая для каталога механика: наш стрелок стреляет раз за партию, шериф из коробки —
    // каждую ночь. Конвейер о фракции стреляющего не знает вовсе, и здесь это проверяется
    // прямо: два красных выстрела за ночь, красный вместе с чёрным, красный в красного.

    @Test
    fun `a red who shoots every night kills, and the hand is his`() {
        val state = gameWith(
            listOf(BuiltInRoles.SHERIFF_SHOOTER, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(attackBy(seat(1), BuiltInRoles.SHERIFF_SHOOTER, seat(2))),
        )
        assertEquals(listOf(Death(seat(2), DeathCause.NIGHT_ATTACK, by = seat(1))), outcome.deaths)
    }

    @Test
    fun `two red shots in one night land on two different seats`() {
        val state = gameWith(
            listOf(
                BuiltInRoles.SHERIFF_SHOOTER, BuiltInRoles.SHERIFF_SHOOTER,
                BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN,
            )
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.SHERIFF_SHOOTER, seat(3)),
                attackBy(seat(2), BuiltInRoles.SHERIFF_SHOOTER, seat(4)),
            ),
        )
        assertEquals(
            listOf(
                Death(seat(3), DeathCause.NIGHT_ATTACK, by = seat(1)),
                Death(seat(4), DeathCause.NIGHT_ATTACK, by = seat(2)),
            ),
            outcome.deaths,
        )
    }

    /** Одна цель на двоих — руки нет: чей выстрел долетел, не знает никто. */
    @Test
    fun `two reds shooting the same seat kill him once and name no hand`() {
        val state = gameWith(
            listOf(
                BuiltInRoles.SHERIFF_SHOOTER, BuiltInRoles.SHERIFF_SHOOTER,
                BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN,
            )
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.SHERIFF_SHOOTER, seat(3)),
                attackBy(seat(2), BuiltInRoles.SHERIFF_SHOOTER, seat(3)),
            ),
        )
        assertEquals(listOf(Death(seat(3), DeathCause.NIGHT_ATTACK, by = null)), outcome.deaths)
    }

    @Test
    fun `a red shot and a black shot in the same night both land`() {
        val state = gameWith(
            listOf(
                BuiltInRoles.SHERIFF_SHOOTER, BuiltInRoles.MAFIA,
                BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN,
            )
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.SHERIFF_SHOOTER, seat(2)),
                attackBy(seat(2), BuiltInRoles.MAFIA, seat(3)),
            ),
        )
        assertEquals(
            listOf(
                Death(seat(2), DeathCause.NIGHT_ATTACK, by = seat(1)),
                Death(seat(3), DeathCause.NIGHT_ATTACK, by = null),
            ),
            outcome.deaths,
            "выстрелы одновременны: убитый этой же ночью стрелок свой выстрел всё равно доносит",
        )
    }

    /** Промах по своим движок не запрещает: это законный ход, и он обязан регистрироваться. */
    @Test
    fun `a red may shoot a red`() {
        val state = gameWith(
            listOf(BuiltInRoles.SHERIFF_SHOOTER, BuiltInRoles.CIVILIAN, BuiltInRoles.MAFIA)
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(attackBy(seat(1), BuiltInRoles.SHERIFF_SHOOTER, seat(2))),
        )
        assertEquals(listOf(Death(seat(2), DeathCause.NIGHT_ATTACK, by = seat(1))), outcome.deaths)
    }

    @Test
    fun `order of actions does not change the outcome`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN))
        val a = attackBy(seat(1), BuiltInRoles.MAFIA, seat(3))
        val b = attackBy(seat(2), BuiltInRoles.MANIAC, seat(1))
        assertEquals(
            NightResolver.resolve(state, catalog, listOf(a, b)),
            NightResolver.resolve(state, catalog, listOf(b, a)),
        )
    }

    @Test
    fun `protection cancels one attack and is reported as absorbed`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.DOCTOR, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.MAFIA, seat(3)),
                NightAction(seat(2), BuiltInRoles.DOCTOR, abilityIndex = 0, target = seat(3)),
            ),
        )
        assertEquals(emptyList(), outcome.deaths)
        assertEquals(listOf(AttackAbsorbed(seat(3), seat(2))), outcome.absorbed)
    }

    @Test
    fun `two attacks against one protection still kill`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.DOCTOR, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.MAFIA, seat(4)),
                attackBy(seat(2), BuiltInRoles.MANIAC, seat(4)),
                NightAction(seat(3), BuiltInRoles.DOCTOR, abilityIndex = 0, target = seat(4)),
            ),
        )
        assertEquals(listOf(seat(4)), outcome.deaths.map { it.seat })
        assertEquals(listOf(AttackAbsorbed(seat(4), seat(3))), outcome.absorbed)
    }

    @Test
    fun `two protections absorb two attacks`() {
        val state = gameWith(
            listOf(
                BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.DOCTOR,
                BuiltInRoles.BODYGUARD, BuiltInRoles.CIVILIAN,
            )
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.MAFIA, seat(5)),
                attackBy(seat(2), BuiltInRoles.MANIAC, seat(5)),
                NightAction(seat(3), BuiltInRoles.DOCTOR, abilityIndex = 0, target = seat(5)),
                NightAction(seat(4), BuiltInRoles.BODYGUARD, abilityIndex = 0, target = seat(5)),
            ),
        )
        assertEquals(emptyList(), outcome.deaths)
        assertEquals(
            listOf(AttackAbsorbed(seat(5), seat(3)), AttackAbsorbed(seat(5), seat(4))),
            outcome.absorbed,
        )
    }

    @Test
    fun `a faction shoots once however many members claim it`() {
        // Дон и мафия подали заявку в одну цель — это один коллективный выстрел, а не два.
        val state = gameWith(
            listOf(BuiltInRoles.DON, BuiltInRoles.MAFIA, BuiltInRoles.DOCTOR, BuiltInRoles.CIVILIAN)
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.DON, seat(4)),
                attackBy(seat(2), BuiltInRoles.MAFIA, seat(4)),
                NightAction(seat(3), BuiltInRoles.DOCTOR, abilityIndex = 0, target = seat(4)),
            ),
        )
        assertEquals(emptyList(), outcome.deaths, "доктор снял единственный выстрел чёрных")
    }

    @Test
    fun `an immortal survives the first attack and spends the passive`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.IMMORTAL, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(state, catalog, listOf(attackBy(seat(1), BuiltInRoles.MAFIA, seat(2))))

        assertEquals(emptyList(), outcome.deaths)
        assertEquals(setOf(seat(2)), outcome.immortalitySpent)
    }

    @Test
    fun `protection is spent before immortality so the passive survives`() {
        val state = gameWith(
            listOf(BuiltInRoles.MAFIA, BuiltInRoles.IMMORTAL, BuiltInRoles.DOCTOR, BuiltInRoles.CIVILIAN)
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.MAFIA, seat(2)),
                NightAction(seat(3), BuiltInRoles.DOCTOR, abilityIndex = 0, target = seat(2)),
            ),
        )
        assertEquals(emptyList(), outcome.deaths)
        assertEquals(emptySet(), outcome.immortalitySpent, "доктор закрыл выстрел, бессмертие должно остаться")
    }

    @Test
    fun `actions from dead seats are ignored`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)).kill(seat(1))
        val outcome = NightResolver.resolve(state, catalog, listOf(attackBy(seat(1), BuiltInRoles.MAFIA, seat(2))))
        assertEquals(emptyList(), outcome.deaths)
    }

    @Test
    fun `an attack on a dead seat produces no phantom death`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)).kill(seat(2))
        val outcome = NightResolver.resolve(state, catalog, listOf(attackBy(seat(1), BuiltInRoles.MAFIA, seat(2))))
        assertEquals(emptyList(), outcome.deaths)
    }

    @Test
    fun `a death from two simultaneous shots names no killer, regardless of input order`() {
        // Мафия (место 1) и маньяк (место 2) стреляют в одну цель. Атаки одновременны,
        // и чья долетела — неизвестно: рука остаётся пустой. Исход по-прежнему не зависит
        // от того, чью заявку ведущий ввёл первой.
        val state = gameWith(
            listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)
        )
        val mafiaShot = attackBy(seat(1), BuiltInRoles.MAFIA, seat(4))
        val maniacShot = attackBy(seat(2), BuiltInRoles.MANIAC, seat(4))

        val forward = NightResolver.resolve(state, catalog, listOf(mafiaShot, maniacShot))
        val backward = NightResolver.resolve(state, catalog, listOf(maniacShot, mafiaShot))

        assertEquals(listOf(Death(seat(4), DeathCause.NIGHT_ATTACK, by = null)), forward.deaths)
        assertEquals(forward, backward, "исход не должен зависеть от порядка ввода заявок")
    }
}
