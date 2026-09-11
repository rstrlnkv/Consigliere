package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
        GameEvent.VoteSkipped(
            day = 4,
            rounds = listOf(VoteRound(listOf(seat(1), seat(3)), mapOf(seat(1) to 1, seat(3) to 1))),
            votesFor = 2,
        ),
        GameEvent.PlayerRemoved(seat(3), RemovalReason.LEFT_TABLE),
        GameEvent.GameFinished(Faction.RED),
    )

    /** Тот же архив, каким его писала схема версии 1: события пропуска тогда не было. */
    private val eventsBeforeSkip = events.filterNot { it is GameEvent.VoteSkipped }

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
        val older = EventCodec.encode(eventsBeforeSkip).replace(
            "\"version\":${Engine.SCHEMA_VERSION}",
            "\"version\":0",
        )
        assertEquals(eventsBeforeSkip, EventCodec.decode(older))
    }

    @Test
    fun `an archive written before the skip rule is still readable`() {
        // Настоящая совместимость, а не синтетический ноль: партия, записанная первой
        // версией схемы, обязана открываться после подъёма версии до второй.
        val v1 = EventCodec.encode(eventsBeforeSkip).replace(
            "\"version\":${Engine.SCHEMA_VERSION}",
            "\"version\":1",
        )
        assertEquals(eventsBeforeSkip, EventCodec.decode(v1))
    }

    @Test
    fun `a table config from before the skip rule reads as the rule switched off`() {
        // Поле со значением по умолчанию — то, ради чего версия НЕ поднимается: старый
        // TableSet без skipVoteOnMajority обязан разобраться, а не уронить разбор.
        val v1 = """{"version":1,"events":[{"type":"TableSet","config":{"roster":{"civilian":1},"dealMode":"MANUAL","firstNightIsIntro":false,"firstDayNoVote":false,"raiseAllOnTie":true},"seats":[{"no":1,"name":"Аня"}],"roles":[]}]}"""

        val decoded = EventCodec.decode(v1)
        val config = (decoded.single() as GameEvent.TableSet).config
        assertFalse(config.skipVoteOnMajority, "старый стол должен читаться с выключенным правилом")
    }

    @Test
    fun `a table config from before the own-fire rule reads as the rule switched off`() {
        // Пятый переключатель стола — такое же поле со значением по умолчанию, как четвёртый
        // выше: старый TableSet, ничего о нём не знавший, обязан разобраться.
        val old = """{"version":2,"events":[{"type":"TableSet","config":{"roster":{"civilian":1},"dealMode":"MANUAL","firstNightIsIntro":false,"firstDayNoVote":false,"raiseAllOnTie":true,"skipVoteOnMajority":false},"seats":[{"no":1,"name":"Аня"}],"roles":[]}]}"""

        val config = (EventCodec.decode(old).single() as GameEvent.TableSet).config

        assertFalse(config.factionMayShootItsOwn, "старый стол читается запретом — умолчание одно на всех")
        // Утверждается **правило**, а не число: старый архив читается, и читается тем же
        // кодом, что новый. Пиньте здесь литерал — и проверка начнёт падать от любого
        // законного подъёма версии, ничего не сказав про совместимость.
        assertEquals(events, EventCodec.decode(EventCodec.encode(events)), "поле с умолчанием сломало круг")
    }

    @Test
    fun `a role from before the feminine name reads without one`() {
        // Вторая форма имени — тоже поле со значением по умолчанию, и версию схемы она
        // не поднимает: партия, записанная до неё, обязана открываться как была.
        val old = """{"version":2,"events":[{"type":"TableSet","config":{"roster":{"civilian":1},"dealMode":"MANUAL","firstNightIsIntro":false,"firstDayNoVote":false,"raiseAllOnTie":true,"skipVoteOnMajority":false},"seats":[{"no":1,"name":"Аня"}],"roles":[{"id":"civilian","name":"Мирный","faction":"RED","abilities":[],"passive":"NONE","wakeOrder":99,"builtIn":true}]}]}"""

        val role = (EventCodec.decode(old).single() as GameEvent.TableSet).roles.single()

        assertEquals("Мирный", role.name)
        assertNull(role.nameFeminine, "у старой записи второй формы не было — и не должно появиться из воздуха")
        // Утверждается **правило**, а не число: старый архив читается, и читается тем же
        // кодом, что новый. Пиньте здесь литерал — и проверка начнёт падать от любого
        // законного подъёма версии, ничего не сказав про совместимость.
        assertEquals(events, EventCodec.decode(EventCodec.encode(events)), "поле с умолчанием сломало круг")
    }

    @Test
    fun `a seat from before the nickname reads without one`() {
        // Прозвище на партию — такое же поле со значением по умолчанию, как переключатели
        // стола выше, и версию схемы оно не поднимает. Проверка тут не про равенство
        // объектов, а про **пятнадцать партий, уже лежащих у владельца**: их `seats`
        // ключа `nickname` не содержат вовсе, и разбор обязан подставить пустую строку,
        // а не упасть на неизвестном поле.
        val old = """{"version":2,"events":[{"type":"TableSet","config":{"roster":{"civilian":1},"dealMode":"MANUAL","firstNightIsIntro":false,"firstDayNoVote":false,"raiseAllOnTie":true,"skipVoteOnMajority":false},"seats":[{"no":1,"name":"Аня","playerId":"club-42"}],"roles":[]}]}"""

        val seat = (EventCodec.decode(old).single() as GameEvent.TableSet).seats.single()

        assertEquals("", seat.nickname, "у старой записи прозвища не было — и не должно появиться из воздуха")
        assertEquals("Аня", seat.spokenName, "без прозвища место зовут именем — тем же, что и до правки")
        // Утверждается **правило**, а не число: старый архив читается, и читается тем же
        // кодом, что новый. Пиньте здесь литерал — и проверка начнёт падать от любого
        // законного подъёма версии, ничего не сказав про совместимость.
        assertEquals(events, EventCodec.decode(EventCodec.encode(events)), "поле с умолчанием сломало круг")
    }

    @Test
    fun `a nickname survives the round trip and stays inside the game`() {
        val nicknamed = listOf(
            tableSet(
                mapOf(BuiltInRoles.CIVILIAN to 1),
                listOf(Seat(seat(1), "Лена", playerId = "club-42", nickname = "Шум")),
            )
        )
        val json = EventCodec.encode(nicknamed)

        // Прозвище едет в архив вместе с рассадкой — иначе карточка **той** партии
        // назвала бы человека не тем именем, каким его звали в тот вечер.
        assertTrue(json.contains("\"nickname\":\"Шум\""))
        assertEquals(nicknamed, EventCodec.decode(json))
        assertEquals(Engine.SCHEMA_VERSION, EventCodec.versionOf(json), "архив пишется текущей версией формата")

        // Прозвище **вытесняет** имя, а не лежит рядом с ним неиспользованным: у места одна
        // форма на партию, и решает её `spokenName` — и для рассадки, и для ночи, и для архива.
        val restored = (EventCodec.decode(json).single() as GameEvent.TableSet).seats.single()
        assertEquals("Шум", restored.spokenName)
        assertEquals("Лена", restored.name, "имя из клуба при этом никуда не девается")
    }

    @Test
    fun `a seat without a nickname still writes the field out`() {
        // Тот же довод, что у `raiseAllAnswer`: без encodeDefaults поле исчезло бы из JSON,
        // и смысл пустого прозвища начал бы зависеть от того, каким умолчание будет через год.
        val plain = listOf(tableSet(mapOf(BuiltInRoles.CIVILIAN to 1), listOf(Seat(seat(1), "Аня"))))

        assertTrue(EventCodec.encode(plain).contains("\"nickname\""))
    }

    @Test
    fun `an archive with a skipped vote is written with the current format version`() {
        // Новый вид события — смена формата: сборка, не знающая VoteSkipped, приняла бы
        // такой архив по номеру версии и упала на разборе. Проверяется, что версия
        // проставлена текущая, а не что она равна какому-то числу: число законно растёт.
        assertEquals(Engine.SCHEMA_VERSION, EventCodec.versionOf(EventCodec.encode(events)))
    }

    @Test
    fun `a skipped vote survives the round trip`() {
        val skip = listOf(GameEvent.VoteSkipped(day = 2, votesFor = 5))
        val json = EventCodec.encode(skip)

        assertTrue(json.contains("\"type\":\"VoteSkipped\""))
        assertTrue(json.contains("\"rounds\""), "круги со значением по умолчанию должны попасть в архив")
        assertEquals(skip, EventCodec.decode(json))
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

    @Test
    fun `a seat's player id survives the round trip`() {
        val withPlayer = listOf(
            tableSet(
                mapOf(BuiltInRoles.CIVILIAN to 1),
                listOf(Seat(seat(1), "Аня", playerId = "club-42")),
            )
        )
        val json = EventCodec.encode(withPlayer)
        assertTrue(json.contains("\"playerId\":\"club-42\""))
        assertEquals(withPlayer, EventCodec.decode(json))
    }

    @Test
    fun `a death's killer survives the round trip`() {
        val withKiller = listOf(
            GameEvent.NightResolved(
                night = 1,
                actions = emptyList(),
                outcome = NightOutcome(
                    deaths = listOf(Death(seat(2), DeathCause.NIGHT_ATTACK, by = seat(1))),
                    checks = emptyList(),
                    blocked = emptySet(),
                    absorbed = emptyList(),
                    immortalitySpent = emptySet(),
                    voteProtected = emptySet(),
                ),
            )
        )
        val json = EventCodec.encode(withKiller)
        assertTrue(json.contains("\"by\":"))
        assertEquals(withKiller, EventCodec.decode(json))
    }

    @Test
    fun `a future archive with an unfamiliar event fails with the version message, not a raw parse error`() {
        // Разбор события незнакомого типа падает раньше проверки версии, если версия
        // читается заодно с полным разбором. Симулируем «архив от будущей версии»:
        // бампаем номер версии и переименовываем дискриминатор одного события так,
        // чтобы полный разбор точно не узнал тип.
        val future = EventCodec.encode(events)
            .replaceFirst("\"type\":\"TableSet\"", "\"type\":\"TableSetFromTheFuture\"")
            .replace(
                "\"version\":${Engine.SCHEMA_VERSION}",
                "\"version\":${Engine.SCHEMA_VERSION + 1}",
            )

        val error = assertFailsWith<IllegalArgumentException> { EventCodec.decode(future) }
        assertTrue(
            error.message!!.contains("newer version"),
            "ошибка должна называть настоящую причину — версию новее, а не разбор незнакомого события",
        )
    }
}
