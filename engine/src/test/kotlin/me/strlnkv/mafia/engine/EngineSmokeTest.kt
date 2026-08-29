package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class EngineSmokeTest {
    @Test
    fun `engine schema version is one`() {
        assertEquals(1, Engine.SCHEMA_VERSION)
    }
}
