package me.strlnkv.mafia.engine.play

import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.SeatNo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **Вторая дверь ночного ввода: заявка отвечает столу, а не себе самой.**
 *
 * До этой проверки фасад сторожил ровно две вещи — что ночь не пустая и что нет запрещённого
 * выстрела в своего. Всё остальное держал `NightPlanner.allowedTargets`, то есть **подсказка
 * экрану**. Подсказка умирает вместе с экраном: заявка из другой сборки, из архива или
 * из ошибки вёрстки проходила насквозь и меняла исход партии.
 *
 * Each case below was first played on the bench and **confirmed as a hole** — a gunman killed
 * two, a doctor healed himself, a civilian fired in the mafia's name. Now the same games end
 * in a refusal, and the refusal names the reason in words: confusing "does not hold role" with
 * "not a legal target" must not happen to the host, and even less to the developer.
 *
 * **Свёртка этого не знает и знать не должна.** В архиве лежат ночи, сыгранные по прежним
 * правилам, и открываться они обязаны — тот же довод, по которому здесь же, а не в редукторе,
 * живёт запрет выстрела в своего.
 */
class NightDoorTest {

    /** Одна способность ходит за ночь один раз — даже если целей у неё назвали две. */
    @Test
    fun `одна способность — одна заявка за ночь`() {
        val t = Table.of(
            1 to BuiltInRoles.GUNMAN,
            2 to BuiltInRoles.MAFIA,
            3 to BuiltInRoles.CIVILIAN,
            4 to BuiltInRoles.CIVILIAN,
            5 to BuiltInRoles.CIVILIAN,
        )

        val refusal = runCatching {
            t.nightRaw(t.claimRaw(by = 1, ability = 0, at = 3), t.claimRaw(by = 1, ability = 0, at = 4))
        }.exceptionOrNull()

        assertTrue(refusal is IllegalArgumentException, "две заявки одной способности снова проходят")
        assertTrue("once a night" in refusal.message.orEmpty(), "the refusal does not name the reason: ${refusal?.message}")
        assertEquals(listOf(1, 2, 3, 4, 5), t.alive, "ночь записалась, хотя фасад отказал")
    }

    /** `TargetRule.NOT_SELF` держит фасад, а не только список целей на экране. */
    @Test
    fun `доктор не лечит себя`() {
        val t = Table.classicTen()

        val refusal = runCatching { t.night(t.shoots(by = 1, at = 5), t.heals(by = 5, at = 5)) }
            .exceptionOrNull()

        assertTrue(refusal is IllegalArgumentException, "правило цели снова держит только экран")
        assertTrue("not a legal target" in refusal.message.orEmpty(), "the refusal does not name the reason")
    }

    /** Заявка от места, у которого этой роли нет, дальше фасада не проходит. */
    @Test
    fun `заявка сверяется со столом, а не верит своему roleId`() {
        val t = Table.classicTen()

        val refusal = runCatching {
            t.nightRaw(
                NightAction(
                    actorSeat = SeatNo(6),            // мирный
                    roleId = BuiltInRoles.MAFIA,
                    abilityIndex = 0,
                    target = SeatNo(7),
                ),
            )
        }.exceptionOrNull()

        assertTrue(refusal is IllegalArgumentException, "мирный снова стреляет от имени мафии")
        assertTrue("does not hold role" in refusal.message.orEmpty(), "the refusal does not name the reason")
    }

    /**
     * Кривой номер способности — **отказ, а не падение**. Раньше ночь роняла голый
     * `IndexOutOfBoundsException` из резолвера: фасад не отказал, и упал тот, кто считает.
     */
    @Test
    fun `кривой номер способности получает отказ, а не роняет ночь`() {
        val t = Table.classicTen()

        val refusal = runCatching { t.nightRaw(t.claimRaw(by = 4, ability = 7, at = 1)) }.exceptionOrNull()

        assertTrue(
            refusal is IllegalArgumentException,
            "ночь снова падает, а не отказывает: $refusal",
        )
    }

    /** Потраченная разовая способность второй ночью не ходит: её нет в плане. */
    @Test
    fun `потраченная разовая способность второй раз не ходит`() {
        val t = Table.of(
            1 to BuiltInRoles.GUNMAN,
            2 to BuiltInRoles.MAFIA,
            3 to BuiltInRoles.CIVILIAN,
            4 to BuiltInRoles.CIVILIAN,
            5 to BuiltInRoles.CIVILIAN,
        )
        t.night(t.shoots(by = 1, at = 3))
        t.vote(5 to 3)

        val refusal = runCatching { t.nightRaw(t.claimRaw(by = 1, ability = 0, at = 4)) }.exceptionOrNull()

        assertTrue(refusal is IllegalArgumentException, "разовая способность выстрелила дважды за партию")
    }

    /** И то, ради чего дверь: законная ночь проходит целиком. */
    @Test
    fun `законная ночь проходит`() {
        val t = Table.classicTen()

        val night = t.night(
            t.shoots(by = 1, at = 4),
            t.checks(by = 1, at = 4),
            t.checks(by = 4, at = 1),
            t.heals(by = 5, at = 6),
        )

        assertEquals(listOf(4), night.deaths.map { it.seat.value })
        assertEquals(2, night.checks.size, "обе проверки должны быть в разборе")
    }
}
