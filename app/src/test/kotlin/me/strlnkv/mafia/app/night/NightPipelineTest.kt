package me.strlnkv.mafia.app.night

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.roles.priorityOf
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

/**
 * Доска — конвейер, а не список мест (`ARCHITECTURE.md § What computes what`), и весь этот файл про одно: **порядок стадий
 * принадлежит движку.** Экран, разошедшийся с `NightResolver`, объясняет ведущему одну
 * ночь, пока движок сводит другую, — и заметить это можно только за столом, когда исход
 * уже объявлен вслух.
 */
class NightPipelineTest {

    private val catalog = RoleCatalog.builtIn()

    /** Стол, где на каждой стадии кто-то стоит: путана, мафия, шериф, доктор. */
    private val fullTable = listOf(
        PlayerState(SeatNo(1), "Ира", roleId = BuiltInRoles.COURTESAN),
        PlayerState(SeatNo(2), "Кирилл", roleId = BuiltInRoles.MAFIA),
        PlayerState(SeatNo(3), "Аня", roleId = BuiltInRoles.SHERIFF),
        PlayerState(SeatNo(4), "Даша", roleId = BuiltInRoles.DOCTOR),
        PlayerState(SeatNo(5), "Глеб", roleId = BuiltInRoles.CIVILIAN),
    )

    private fun namesOf(players: List<PlayerState>) =
        SeatNames.of(
            players.map { Seat(it.seat, it.name) },
            unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
        )

    private fun stagesOf(
        players: List<PlayerState>,
        draftOf: (NightDraft) -> NightDraft = { it },
    ): List<BoardStage> {
        val state = GameState(
            config = TableConfig(players.mapNotNull { it.roleId }.groupingBy { it }.eachCount()),
            players = players,
            phase = Phase.Night(2),
        )
        val steps = NightPlanner.plan(state, catalog)
        return boardStages(players, steps, draftOf(NightDraft(steps)), catalog, namesOf(players), testNightWords(), testFactionWords())
    }

    // ── Порядок ──────────────────────────────────────────────────────────────────

    /**
     * **Порядок стадий сверяется с движком, а не с макетом.** `NightResolver` помечает свои
     * стадии числами прямо в коде — «10 — блокировка», «20 — проверки», «30 — защита»,
     * «40 — атаки», — и порядок этих пометок в файле и есть порядок конвейера: сам резолвер
     * пишет, что приоритеты у него описательные, а очерёдность задана порядком кода.
     *
     * Поэтому тест читает исходник движка. Сравнивать экран с константами `Priority` было бы
     * сравнением двух описаний друг с другом, а разъехаться могут именно они с кодом.
     */
    @Test
    fun `порядок стадий доски — тот же, что в NightResolver`() {
        val text = resolverSource().readText()
        val inCode = Regex("""^\s*// (\d+) — """, RegexOption.MULTILINE)
            .findAll(text)
            .map { it.groupValues[1].toInt() }
            .toList()

        assertEquals(
            listOf(10, 20, 30, 40),
            inCode,
            "стадии в NightResolver.kt переставлены или перестали быть подписанными — " +
                "доска показывает конвейер по этим пометкам",
        )
        assertEquals(
            inCode,
            PIPELINE.map(::priorityOf),
            "конвейер доски разошёлся с порядком стадий движка",
        )
    }

    /** Четыре стадии стоят всегда, и стоят в этом порядке — даже когда занять их некем. */
    @Test
    fun `стадии стоят все четыре, даже на пустом столе`() {
        val bare = listOf(
            PlayerState(SeatNo(1), "Глеб", roleId = BuiltInRoles.CIVILIAN),
            PlayerState(SeatNo(2), "Лена", roleId = BuiltInRoles.CIVILIAN),
        )

        assertEquals(
            listOf("Блокировки", "Проверки", "Защита ночью", "Выстрелы"),
            stagesOf(bare).map { it.title },
        )
    }

    // ── Пустая стадия говорит, почему она пуста ──────────────────────────────────

    /**
     * Мокап называет это одной строкой: «Защищать некому». Отсутствие заявки — тоже
     * сведение (`ARCHITECTURE.md § An empty stage says why it is empty`), и если стадия просто исчезнет, ведущий будет гадать, не забыл ли он шаг.
     */
    @Test
    fun `стадия без носителей называет причину и место, которого не хватает`() {
        val doctorGone = fullTable.map { if (it.seat == SeatNo(4)) it.copy(alive = false) else it }
        val protect = stagesOf(doctorGone).single { it.action == ActionKind.PROTECT_NIGHT }

        assertTrue(protect.claims.isEmpty())
        assertEquals("Защищать некому", protect.emptyReason)
        // Род игрока доске неизвестен, и «мёртв» тут соврал бы на первом женском имени.
        assertEquals(listOf("4 · Doctor · вне игры"), protect.emptyDetails)
    }

    /** Потраченная разовая способность — не «некому», а «нечем», и это разные строки. */
    @Test
    fun `потраченная разовая способность названа потраченной, а не выбывшей`() {
        val withSeer = fullTable + PlayerState(
            SeatNo(6),
            "Настя",
            roleId = BuiltInRoles.SEER,
            usedAbilities = setOf(0),
        )
        val checks = stagesOf(withSeer).single { it.action == ActionKind.CHECK }

        // Шериф на столе есть, поэтому стадия не пуста — но заявок в ней нет.
        assertEquals("Шаг ещё не прошли", checks.emptyReason)

        val onlySeer = listOf(
            PlayerState(SeatNo(1), "Настя", roleId = BuiltInRoles.SEER, usedAbilities = setOf(0)),
            PlayerState(SeatNo(2), "Глеб", roleId = BuiltInRoles.CIVILIAN),
        )
        val alone = stagesOf(onlySeer).single { it.action == ActionKind.CHECK }

        assertEquals("Проверять некому", alone.emptyReason)
        assertEquals(listOf("1 · Seer · способность потрачена"), alone.emptyDetails)
    }

    /**
     * Непройденный шаг и пройденный без заявки — разные вещи, и путать их нельзя: первое
     * значит «ещё спросим», второе — «спросили и ничего не выбрали». Доску открывают
     * посреди ночи, и она обязана отвечать по состоянию мастера, а не по итогу.
     */
    @Test
    fun `шаг непройденный и шаг пройденный без заявки различаются словами`() {
        val ahead = stagesOf(fullTable).single { it.action == ActionKind.BLOCK }
        assertEquals("Шаг ещё не прошли", ahead.emptyReason)

        // Мастер прошёл все шаги, не выбрав ничего: это законный отказ от хода, а не сбой.
        val passed = stagesOf(fullTable) { draft ->
            generateSequence(draft) { it.next() }.first { it.finished }
        }
        assertTrue(passed.all { it.emptyReason == "Шаг прошли, заявки нет" }, passed.toString())
    }

    // ── Заявки ───────────────────────────────────────────────────────────────────

    /** Заполненная стадия причину не пишет вовсе: у неё есть что показать. */
    @Test
    fun `стадия с заявкой причины не пишет и точку заливает`() {
        val stages = stagesOf(fullTable) { draft ->
            val shot = draft.steps.single { it.roleId == BuiltInRoles.MAFIA }
            draft.choose(shot, SeatNo(2), target = SeatNo(5))
        }
        val attack = stages.single { it.action == ActionKind.ATTACK }

        assertEquals(listOf("Мафия стреляет в Глеба"), attack.claims.map { it.text })
        assertNull(attack.emptyReason)
        assertTrue(attack.filled, "на стадии есть заявка — точка спины обязана быть залитой")
        // Место коллективной заявки не называется: стреляет фракция, а не игрок (`ARCHITECTURE.md § A collective step is signed by its faction`).
        assertNull(attack.claims.single().actorSeat)
    }

    /**
     * **Красотка стоит на двух стадиях одним ходом.** Одна заявка, два следствия: блок
     * на 10 и защита на 30. Показать её только под блоком значило бы написать «защищать
     * некому» ровно в ту ночь, когда защита была.
     *
     * **И каждая стадия называет своё действие.** Полная фраза «блокирует и защищает»
     * печаталась в обеих слово в слово, и на доске одна заявка выглядела двумя ходами —
     * ровно тем, против чего написано правило «одна заявка — одна строка». Заголовок
     * стадии уже сказал, о чём строка; повторять в ней оба глагола значит с ним спорить.
     */
    @Test
    fun `красотка стоит и в блоке, и в защите — каждая стадия своим глаголом`() {
        val players = listOf(
            PlayerState(SeatNo(1), "Катя", roleId = BuiltInRoles.BEAUTY),
            PlayerState(SeatNo(2), "Кирилл", roleId = BuiltInRoles.MAFIA),
            PlayerState(SeatNo(3), "Глеб", roleId = BuiltInRoles.CIVILIAN),
        )
        val stages = stagesOf(players) { draft ->
            val step = draft.steps.single { it.roleId == BuiltInRoles.BEAUTY }
            draft.choose(step, SeatNo(1), target = SeatNo(3))
        }

        assertEquals(
            listOf("Beauty блокирует Глеба"),
            stages.single { it.action == ActionKind.BLOCK }.claims.map { it.text },
        )
        assertEquals(
            listOf("Beauty защищает Глеба"),
            stages.single { it.action == ActionKind.PROTECT_NIGHT }.claims.map { it.text },
        )
    }

    /**
     * Там, где стадии нет, следствия по-прежнему стоят рядом. Карточка партии печатает
     * заявку одной строкой без разделов, и «Красотка блокирует Глеба» без второго глагола
     * умолчала бы о том, что Глеб этой ночью был неуязвим.
     */
    @Test
    fun `без стадии заявка называет оба следствия`() {
        val names = namesOf(listOf(PlayerState(SeatNo(3), "Глеб", roleId = BuiltInRoles.CIVILIAN)))
        val beauty = catalog.role(BuiltInRoles.BEAUTY)
        val index = beauty.abilities.indexOfFirst { it.action == ActionKind.BLOCK }

        assertEquals(
            "Beauty блокирует и защищает Глеба",
            claimText(BuiltInRoles.BEAUTY, index, SeatNo(3), catalog, names, testNightWords(), testFactionWords()),
        )
    }

    // ── Защита от изгнания ───────────────────────────────────────────────────────

    /**
     * `PROTECT_VOTE` в ночном конвейере не участвует — заявку читает голосование назавтра.
     * Поэтому стадия стоит **под** конвейером, отдельным блоком, а не среди его ступеней.
     */
    @Test
    fun `защита от изгнания стоит под конвейером, а не среди его ступеней`() {
        assertTrue(stagesOf(fullTable).none { it.action == ActionKind.PROTECT_VOTE })

        val withLawyer = fullTable + PlayerState(SeatNo(6), "Марк", roleId = BuiltInRoles.LAWYER)
        val stages = stagesOf(withLawyer) { draft ->
            val step = draft.steps.single { it.roleId == BuiltInRoles.LAWYER }
            draft.choose(step, SeatNo(6), target = SeatNo(2))
        }

        assertEquals(
            listOf("Блокировки", "Проверки", "Защита ночью", "Выстрелы", "Защита от изгнания"),
            stages.map { it.title },
            "стадия вне конвейера обязана стоять после него, а не среди его ступеней",
        )
        assertEquals(
            listOf("Lawyer прикрывает Кирилла"),
            stages.last().claims.map { it.text },
        )
    }

    /**
     * **Блок считается по составу стола, а не по заявке этой ночи.**
     *
     * Различение стоит дороже, чем кажется: отсутствие блока значит «в этой партии такого
     * не бывает», а пустой блок — «бывает, но сегодня никто не ходил». Если бы блок исчезал
     * вместе с заявкой, он был бы **неотличим от роли, которой в партии нет**, — и вёл бы
     * себя не так, как четыре соседние стадии, которые пустыми остаются на месте.
     *
     * Проверка ходит по трём состояниям одного стола подряд, потому что утверждение здесь
     * про **постоянство**, а не про одну ночь.
     */
    @Test
    fun `блок защиты от изгнания стоит по составу стола, а не по заявке ночи`() {
        val lawyer = PlayerState(SeatNo(6), "Марк", roleId = BuiltInRoles.LAWYER)
        val withLawyer = fullTable + lawyer

        fun hasStage(players: List<PlayerState>, draftOf: (NightDraft) -> NightDraft = { it }) =
            stagesOf(players, draftOf).any { it.action == ActionKind.PROTECT_VOTE }

        assertTrue(hasStage(withLawyer), "адвокат за столом, а блока нет — партия выглядит без него")

        val dead = fullTable + lawyer.copy(alive = false)
        assertTrue(
            hasStage(dead),
            "адвокат выбыл, и блок исчез — доска соврала, что такой роли в партии не было",
        )
        assertEquals(
            "Прикрывать некому",
            stagesOf(dead).last().emptyReason,
            "пустая стадия обязана назвать причину, а не молчать",
        )

        assertTrue(
            stagesOf(fullTable).none { it.action == ActionKind.PROTECT_VOTE },
            "адвоката в составе нет — блока быть не должно",
        )
    }

    /**
     * **«Под конвейером» — не оборот речи, а разведённые списки.**
     *
     * Порядок в общем списке ещё ничего не значит: пятая по счёту стадия рисуется пятым
     * звеном спины так же легко, как отдельным блоком, — ровно это доска и делала, пока
     * KDoc `boardStages` обещал обратное. Различие живёт в [onPipeline] и [underPipeline],
     * и спину доска рисует только по первому.
     */
    @Test
    fun `конвейер и блок под ним разведены, а не только упорядочены`() {
        val withLawyer = fullTable + PlayerState(SeatNo(6), "Марк", roleId = BuiltInRoles.LAWYER)
        val stages = stagesOf(withLawyer)

        assertEquals(
            listOf("Блокировки", "Проверки", "Защита ночью", "Выстрелы"),
            stages.onPipeline().map { it.title },
            "на конвейере оказалась стадия, которую движок этой ночью не считает",
        )
        assertEquals(
            ActionKind.PROTECT_VOTE,
            stages.underPipeline()?.action,
            "стадия под конвейером потерялась или стала не той",
        )

        // Стола без адвоката это касается ровно так же: под конвейером пусто, а не пустая
        // стадия — «в этой партии такого не бывает».
        assertEquals(4, stagesOf(fullTable).onPipeline().size)
        assertNull(stagesOf(fullTable).underPipeline())
    }

    private fun resolverSource(): File {
        val file = AppSourceTree.file(RESOLVER)
        assertTrue(file.isFile, "не найден $RESOLVER — тест смотрит в пустоту")
        return file
    }

    private companion object {
        const val RESOLVER = "engine/src/main/kotlin/me/strlnkv/mafia/engine/NightResolver.kt"
    }
}
