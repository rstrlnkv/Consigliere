package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Предел системного масштаба (§7). Слоты игровых экранов заданы в dp, текст в них в sp,
 * и на 130 % реплика 34 sp требует 98 dp вместо 76: слот обрезал бы её молча.
 *
 * Приложение вместо этого объявляет предел вслух — при **любом** положении переключателя.
 */
class GameScaleTest {

    @Test
    fun `the declared limit is the hundred and thirty percent of the spec`() {
        assertTrue(MAX_GAME_FONT_SCALE == 1.3f)
    }

    @Test
    fun `nothing is said while the text still fits`() {
        assertNull(gameFontScaleRefusal(1.0f, ignoringInGame = false))
        assertNull(gameFontScaleRefusal(1.15f, ignoringInGame = false))
        assertNull(gameFontScaleRefusal(1.3f, ignoringInGame = false))
    }

    /** Выше предела — отказ словами, а не срезанная строка. */
    @Test
    fun `above the limit the app says so instead of cutting`() {
        val refusal = gameFontScaleRefusal(1.5f, ignoringInGame = false)

        assertNotNull(refusal)
        assertTrue("130" in refusal, "причина обязана назвать сам предел: $refusal")
    }

    /**
     * Переключатель включён — масштаба на игровых экранах нет вовсе, резать нечего,
     * и говорить не о чем. Постоянная строка про настройку была бы шумом на каждом шаге.
     */
    @Test
    fun `with the switch on there is nothing to warn about`() {
        assertNull(gameFontScaleRefusal(1.5f, ignoringInGame = true))
        assertNull(gameFontScaleRefusal(2.0f, ignoringInGame = true))
    }
}
