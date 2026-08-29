package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class EngineSmokeTest {

    /**
     * Раньше здесь стояло `assertEquals(1, Engine.SCHEMA_VERSION)`. Это проверяло число,
     * а не то, ради чего число существует: обещание читать всё, что писали прошлые версии.
     * Такой тест падает от каждой законной смены формата и не ловит ни одной поломки
     * совместимости — поэтому он заменён на саму совместимость.
     */
    @Test
    fun `an archive from every shipped schema version is still readable`() {
        // Только события, которые были в схеме версии 1: архив постарше не мог
        // содержать того, что появилось позже.
        val events = listOf<GameEvent>(
            tableSet(mapOf(BuiltInRoles.CIVILIAN to 1), listOf(Seat(seat(1), "Аня"))),
            GameEvent.DayEnded(1),
            GameEvent.GameFinished(Faction.RED),
        )
        val current = EventCodec.encode(events)

        for (version in 1..Engine.SCHEMA_VERSION) {
            val archive = current.replace("\"version\":${Engine.SCHEMA_VERSION}", "\"version\":$version")
            assertEquals(events, EventCodec.decode(archive), "архив версии $version перестал читаться")
        }
    }
}
