package me.strlnkv.mafia.app.common

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class EveningTest {
    @Test
    fun `spring clock change keeps the local start of the evening`() =
        checkBoundary(LocalDate.of(2026, 3, 29))

    @Test
    fun `autumn clock change keeps the previous evening until the local boundary`() =
        checkBoundary(LocalDate.of(2026, 10, 25))

    private fun checkBoundary(day: LocalDate) {
        val zone = ZoneId.of("Europe/Berlin")
        val start = day.atTime(Evening.STARTS_AT_HOUR.toInt(), 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(day.minusDays(1), Evening.of(start - 1, zone))
        assertEquals(day, Evening.of(start, zone))
    }
}
