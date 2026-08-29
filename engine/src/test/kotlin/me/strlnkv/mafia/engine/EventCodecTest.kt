package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EventCodecTest {

    private val events = listOf(
        tableSet(
            mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2),
            listOf(Seat(seat(1), "Аня"), Seat(seat(2), "Боря"), Seat(seat(3), "Вика")),
        ),
        GameEvent.RolesAssigned(mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.CIVILIAN, seat(3) to BuiltInRoles.CIVILIAN)),
        GameEvent.NightResolved(
            night = 1,
            actions = listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2))),
            outcome = NightOutcome(
                deaths = listOf(Death(seat(2), DeathCause.NIGHT_ATTACK)),
                checks = listOf(CheckResult(seat(3), seat(1), RevealedInfo.OfFaction(Faction.BLACK))),
                blocked = setOf(seat(3)),
                absorbed = listOf(AttackAbsorbed(seat(1), seat(3))),
                immortalitySpent = setOf(seat(1)),
                voteProtected = setOf(seat(3)),
            ),
        ),
        GameEvent.VoteResolved(1, listOf(VoteRound(listOf(seat(1)), mapOf(seat(1) to 2))), listOf(seat(1))),
        GameEvent.VoteResolved(
            day = 3,
            rounds = listOf(VoteRound(listOf(seat(1), seat(3)), mapOf(seat(1) to 2, seat(3) to 2))),
            eliminated = listOf(seat(1), seat(3)),
            raiseAllAnswer = true,
        ),
        GameEvent.DayEnded(2),
        GameEvent.PlayerRemoved(seat(3), RemovalReason.LEFT_TABLE),
        GameEvent.GameFinished(Faction.RED),
    )

    @Test
    fun `every event survives a round trip`() {
        val json = EventCodec.encode(events)
        assertEquals(events, EventCodec.decode(json))
    }

    @Test
    fun `encoded payload carries the schema version`() {
        assertEquals(Engine.SCHEMA_VERSION, EventCodec.versionOf(EventCodec.encode(events)))
    }

    @Test
    fun `a newer schema version is rejected loudly`() {
        val future = EventCodec.encode(events).replace(
            "\"version\":${Engine.SCHEMA_VERSION}",
            "\"version\":${Engine.SCHEMA_VERSION + 1}",
        )
        assertFailsWith<IllegalArgumentException> { EventCodec.decode(future) }
    }

    @Test
    fun `a defaulted field is written out, not left to the reader`() {
        // Round trip это не поймает: без encodeDefaults поле просто исчезает из JSON,
        // а декодер подставляет тот же дефолт. Проверять надо сам архив — иначе смысл
        // поля начнёт зависеть от того, каким дефолт будет через год.
        //
        // И событие должно быть ровно одно, с дефолтным значением. В общем наборе рядом
        // лежит VoteResolved с raiseAllAnswer = true, а недефолтное значение пишется
        // всегда — поиск по подстроке нашёл бы его и ничего бы не проверил.
        val defaulted = listOf(GameEvent.VoteResolved(1, emptyList(), emptyList()))
        val json = EventCodec.encode(defaulted)

        assertTrue(json.contains("\"raiseAllAnswer\""), "поле со значением по умолчанию должно попасть в архив")
    }

    @Test
    fun `an older schema version is still readable`() {
        // Обещание модуля: читать всё, что он и его прошлые версии когда-либо писали.
        val older = EventCodec.encode(events).replace(
            "\"version\":${Engine.SCHEMA_VERSION}",
            "\"version\":0",
        )
        assertEquals(events, EventCodec.decode(older))
    }

    @Test
    fun `event names in the archive do not depend on class names`() {
        val json = EventCodec.encode(events)
        assertTrue(json.contains("\"type\":\"TableSet\""))
        assertTrue(json.contains("\"type\":\"NightResolved\""))
        assertFalse(json.contains("me.strlnkv.mafia.engine"), "имя пакета в архиве делает переименование миграцией")
    }

    @Test
    fun `the raise-all answer survives the round trip`() {
        // Поле со значением по умолчанию: без encodeDefaults его бы в JSON не оказалось,
        // и «город поднял всех» вернулось бы из архива как «до вопроса не дошло».
        val decoded = EventCodec.decode(EventCodec.encode(events))
        val votes = decoded.filterIsInstance<GameEvent.VoteResolved>()
        assertEquals(listOf(null, true), votes.map { it.raiseAllAnswer })
    }

    @Test
    fun `a game restored from json equals the original`() {
        val original = Game.from(events.dropLast(1))
        val restored = Game.from(EventCodec.decode(EventCodec.encode(original.events)))
        assertEquals(original.state, restored.state)
    }
}
