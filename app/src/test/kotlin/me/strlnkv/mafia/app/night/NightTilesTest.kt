package me.strlnkv.mafia.app.night

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.SeatState
import me.strlnkv.mafia.app.common.factionColor
import me.strlnkv.mafia.app.common.seatState
import me.strlnkv.mafia.app.common.seatTileInk
import me.strlnkv.mafia.app.theme.MafiaPalette
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

/**
 * **Что мастер ночи кладёт на плитку, а чего не кладёт.**
 *
 * Запрет того же рода, что «плитка места не носит знака роли» (`RoleGlyphTest`), и по той же
 * причине: плитка 72 dp читается через плечо соседа. Значок фракции — 10 dp в углу, и синий
 * ромб выдаёт мафию не хуже слова «Мафия», то есть открытая фракция обходила запрет (`ARCHITECTURE.md § A seat tile is read over a shoulder`)
 * с другой стороны.
 *
 * Ломалось при этом двое. Приватность — очевидно. И **сама проверка**: ответ «мафии нет»
 * ничего не сообщает ведущему, который и так видит цвет на всех шестнадцати плитках, —
 * блок проверки становился лишним не потому, что он лишний, а потому что ответ был известен
 * заранее.
 */
class NightTilesTest {

    private val catalog = RoleCatalog.builtIn()
    private val colors = MafiaPalette

    private val players = listOf(
        PlayerState(SeatNo(1), "Дон", roleId = BuiltInRoles.DON),
        PlayerState(SeatNo(2), "Мафия", roleId = BuiltInRoles.MAFIA),
        PlayerState(SeatNo(3), "Шериф", roleId = BuiltInRoles.SHERIFF),
        PlayerState(SeatNo(4), "Маньяк", roleId = BuiltInRoles.MANIAC),
        PlayerState(SeatNo(5), "Мирный", roleId = BuiltInRoles.CIVILIAN),
        PlayerState(SeatNo(6), "Мёртвый", roleId = BuiltInRoles.CIVILIAN, alive = false),
    )

    private val state = GameState(
        config = TableConfig(
            mapOf(
                BuiltInRoles.DON to 1,
                BuiltInRoles.MAFIA to 1,
                BuiltInRoles.SHERIFF to 1,
                BuiltInRoles.MANIAC to 1,
                BuiltInRoles.CIVILIAN to 2,
            ),
        ),
        players = players,
        phase = Phase.Night(2),
    )

    private val steps = NightPlanner.plan(state, catalog)

    private fun collective() = steps.first { it.actor == me.strlnkv.mafia.engine.Actor.FACTION }.let { step ->
        NightPrompt.Collective(
            step = step,
            faction = Faction.BLACK,
            action = ActionKind.ATTACK,
            wakingSeats = listOf(SeatNo(1), SeatNo(2)),
            allowedTargets = listOf(SeatNo(3), SeatNo(4), SeatNo(5)),
            chosen = null,
        )
    }

    private fun individual() = steps.first { it.roleId == BuiltInRoles.SHERIFF }.let { step ->
        NightPrompt.Individual(
            step = step,
            roleName = "Шериф",
            actorSeat = SeatNo(3),
            position = 1,
            total = 1,
            allowedTargets = listOf(SeatNo(1), SeatNo(2), SeatNo(4), SeatNo(5)),
            chosen = null,
            checkResult = null,
        )
    }

    /**
     * Одиночный шаг роли, у которой [holders] носителей; спрашивают сейчас у [actorSeat].
     * Шаг собирается прямо, без планировщика, — проверяется правило про **число носителей
     * произнесённого слова**, и подгонять под него состав стола значило бы проверять заодно
     * и планировщик.
     */
    private fun solo(
        roleId: RoleId,
        actorSeat: SeatNo,
        holders: List<SeatNo> = listOf(actorSeat),
        chosen: SeatNo? = null,
        allowed: List<SeatNo>? = null,
    ) = NightPrompt.Individual(
        step = NightStep(roleId = roleId, abilityIndex = 0, actor = Actor.SOLO, actorSeats = holders),
        roleName = catalog.role(roleId).name,
        actorSeat = actorSeat,
        position = holders.indexOf(actorSeat) + 1,
        total = holders.size,
        // Себя не защищают и себя не проверяют — та самая недопустимая цель, с которой
        // линейка и столкнулась на сборке.
        allowedTargets = allowed ?: players.filter { it.alive && it.seat != actorSeat }.map { it.seat },
        chosen = chosen,
        checkResult = null,
    )

    private fun tiles(prompt: NightPrompt) = tilesFor(prompt, players, catalog, colors)

    /**
     * Главное утверждение файла. Проверяется мутацией: вернуть в `tilesFor` строку
     * `faction = role?.faction` обязано уронить именно этот тест.
     */
    @Test
    fun `ни одна плитка мастера ночи не несёт фракции`() {
        for (prompt in listOf(NightPrompt.Empty, NightPrompt.Done, collective(), individual())) {
            val leaking = tiles(prompt).filter { it.faction != null }.map { it.seatNo.value }
            assertEquals(
                emptyList(),
                leaking,
                "на шаге $prompt фракция открыта у мест $leaking — плитка читается через плечо соседа",
            )
        }
    }

    /**
     * Фракция всё же доходит до плитки — **линейкой по нижнему краю и только у того, кто
     * действует сейчас**. Без этой половины первую можно было бы «выполнить», убрав цвет
     * с плитки вовсе.
     */
    @Test
    fun `фракция доходит до плитки линейкой действующего, а не значком`() {
        val acting = tiles(collective()).filter { it.actingColor != null }

        assertEquals(
            listOf(1, 2),
            acting.map { it.seatNo.value },
            "линейку носят те, кто встаёт на этом шаге, и только они",
        )
        assertTrue(
            acting.all { it.actingColor == factionColor(Faction.BLACK, colors) },
            "линейка красится фракцией шага",
        )
        assertTrue(acting.all { it.faction == null }, "и при этом значка на них по-прежнему нет")
    }

    // ── Линейка достаётся тому, кого реплика не назвала (`ARCHITECTURE.md § The acting ruler marks the seats the line does not name`) ──

    /**
     * Находка со сборки: шаг телохранителя, стол на шестнадцать, и под плиткой действующего —
     * линейка. Плитка в этот момент уже несёт **своё** состояние, «недопустимая цель»: себя
     * не защищают. Линейка встала бы рядом с этим ответом на той же плитке: каналов два.
     *
     * Линейке тут нечего сказать по существу: **действующего уже назвала реплика**, и линейка
     * сообщает тот же факт ещё раз, поэтому её нет (`actingRulerShown`), а не потому, что состояние её гасит.
     */
    @Test
    fun `у роли с единственным носителем линейки нет ни у одной плитки`() {
        val steps = mapOf(
            BuiltInRoles.BODYGUARD to SeatNo(5),
            BuiltInRoles.SHERIFF to SeatNo(3),
            BuiltInRoles.DOCTOR to SeatNo(4),
        )

        for ((roleId, seat) in steps) {
            val lined = tiles(solo(roleId, seat)).filter { it.actingColor != null }.map { it.seatNo.value }
            assertEquals(
                emptyList(),
                lined,
                "на шаге ${catalog.role(roleId).name} линейку получили места $lined — а носитель один",
            )
        }
    }

    /**
     * **Регрессия, ради которой правило и переписано.** Реплика одиночного шага называет роль,
     * а не человека, — «Просыпается Доктор». Пока имя действующего стояло в хвосте подписи,
     * ответ на экране был; хвост сменили на частоту, и на столе с двумя докторами ведущий
     * читает «Лечит · каждую ночь · 2 из 2», не зная, у кого из двух спрашивают.
     *
     * Линейка достаётся тому, у кого спрашивают **сейчас**, и только ему: второй доктор
     * этой ночью тоже действует, но его очередь — отдельный шаг и отдельный вопрос.
     */
    @Test
    fun `у двух докторов линейку носит тот, у кого спрашивают сейчас`() {
        val holders = listOf(SeatNo(4), SeatNo(5))

        for (asked in holders) {
            val lined = tiles(solo(BuiltInRoles.DOCTOR, asked, holders))
                .filter { it.actingColor != null }
                .map { it.seatNo }

            assertEquals(
                listOf(asked),
                lined,
                "спрашивают у ${asked.value}, а линейку носят $lined",
            )
        }
    }

    /**
     * Половина, без которой предыдущее утверждение можно было бы «исполнить», раздав линейку
     * всем носителям сразу: цвет у неё фракционный, и красится она фракцией роли шага.
     */
    @Test
    fun `линейка одиночного шага красится фракцией роли`() {
        val lined = tiles(solo(BuiltInRoles.DOCTOR, SeatNo(4), listOf(SeatNo(4), SeatNo(5)))).single {
            it.actingColor != null
        }

        assertEquals(factionColor(catalog.role(BuiltInRoles.DOCTOR).faction, colors), lined.actingColor)
        assertNull(lined.faction, "и значка фракции на ней по-прежнему нет")
    }

    /**
     * **Мёртвое и выбранное линейку по-прежнему гасят.** Мёртвый не ходит, а выбранная плитка
     * инвертирована целиком — полоска на светлом фоне перестаёт читаться полоской.
     *
     * Раздача цвета (`tilesFor`) и разбор приоритета (`seatTileInk`) живут врозь, поэтому
     * утверждение прогоняется через оба: цвет на плитку кладётся, а нарисован не будет.
     */
    @Test
    fun `мёртвый и выбранный линейки не получают и на шаге двух докторов`() {
        val holders = listOf(SeatNo(4), SeatNo(5))
        val cases = mapOf(
            // Себя доктор лечить вправе, поэтому «выбранный» тут и достижим: место остаётся
            // допустимой целью и получает инверсию, а не тусклость.
            "выбранный" to solo(BuiltInRoles.DOCTOR, SeatNo(4), holders, chosen = SeatNo(4), allowed = listOf(SeatNo(4))),
            "мёртвый" to solo(BuiltInRoles.DOCTOR, SeatNo(6), holders + SeatNo(6)),
        )

        for ((name, prompt) in cases) {
            val tile = tiles(prompt).single { it.seatNo == (prompt as NightPrompt.Individual).actorSeat }
            assertFalse(
                seatTileInk(seatState(tile), colors).ruler,
                "$name и линейка — два канала на одной плитке",
            )
        }
    }

    /**
     * **Ради чего линейка и заводилась.** Стол запрещает команде стрелять в своих, и на шаге
     * мафии все встающие чёрные — недопустимые цели разом. Приоритет «недопустимое бьёт
     * линейку» гасил тогда подсветку группы **у всех**, то есть отменял её ровно на том
     * единственном шаге, где имя группы местом не назвать.
     *
     * Список целей берётся у планировщика, а не выписан рукой: правило живёт в движке,
     * и уедет оно — ломаться обязано здесь.
     *
     * Проверяется мутацией: вернуть `ruler = true` только у `SeatState.LIVE` обязано уронить
     * именно этот тест.
     */
    @Test
    fun `на шаге мафии линейку носят все встающие, хотя свои недоступны как цель`() {
        for (mayShootItsOwn in listOf(false, true)) {
            val table = state.copy(config = state.config.copy(factionMayShootItsOwn = mayShootItsOwn))
            val step = steps.first { it.actor == Actor.FACTION }
            val prompt = NightPrompt.Collective(
                step = step,
                faction = Faction.BLACK,
                action = ActionKind.ATTACK,
                wakingSeats = step.actorSeats,
                allowedTargets = NightPlanner.allowedTargets(table, catalog, step, step.actorSeats.first()),
                chosen = null,
            )

            val lined = tiles(prompt)
                .filter { it.actingColor != null && seatTileInk(seatState(it), colors).ruler }
                .map { it.seatNo }

            assertEquals(
                step.actorSeats.sorted(),
                lined.sorted(),
                "запрет стрелять в своих = $mayShootItsOwn: линейку носят $lined, а встают ${step.actorSeats}",
            )
        }
    }

    /**
     * Правило про число носителей, а не про вид шага. Коллективный шаг, на котором до утра
     * дожил один мафиози, — это тоже одиночка: «Мафия» носит теперь один человек, ведущий
     * знает какой, и линейка снова повторила бы реплику.
     */
    @Test
    fun `коллективный шаг с одним уцелевшим тоже остаётся без линейки`() {
        val alone = collective().copy(wakingSeats = listOf(SeatNo(2)))

        assertEquals(
            emptyList(),
            tiles(alone).filter { it.actingColor != null }.map { it.seatNo.value },
            "линейка заводилась для группы, и группа из одного — не группа",
        )
    }

    /**
     * Мёртвое место фракции не носит тем более: значок гасится смертью (§08 макетов), а открывать
     * состав по покойникам — это открывать состав.
     */
    @Test
    fun `мёртвое место не открывает свою фракцию`() {
        val dead = tiles(collective()).single { it.seatNo == SeatNo(6) }

        assertTrue(dead.dead)
        assertNull(dead.faction)
    }

    /**
     * Точная роль остаётся: она рисуется только под долгим нажатием и исчезает при отпускании
     * (`ARCHITECTURE.md § A seat tile is read over a shoulder`). Это показ, а не открытое состояние, и убирать его вместе с фракцией было бы
     * лечением не той болезни.
     */
    @Test
    fun `роль под долгим нажатием никуда не делась`() {
        val tiles = tiles(collective())

        assertEquals(
            listOf("Don", "Mafia", "Sheriff", "Maniac", "Civilian", "Civilian"),
            tiles.map { it.roleName },
        )
    }

    // ── Свои на шаге чёрных ──────────────────────────────────────────────────────

    /**
     * Команда не стреляет в своих, и сетка говорит это тем же способом, каким говорит
     * про всякую недопустимую цель: плитка садится в `INELIGIBLE`. Она **остаётся на
     * столе** — форма сетки заморожена на рассадке (`ARCHITECTURE.md § The layout of the game screens is computed ahead and identically`),
     * и место, в которое сейчас нельзя, не дыра, а живой человек.
     *
     * Список целей берётся у планировщика, а не выписан рукой: уедь запрет из движка —
     * ломаться обязано здесь.
     */
    @Test
    fun `свои места на шаге чёрных гаснут, но из сетки не пропадают`() {
        val step = steps.first { it.actor == Actor.FACTION }
        val prompt = NightPrompt.Collective(
            step = step,
            faction = Faction.BLACK,
            action = ActionKind.ATTACK,
            wakingSeats = step.actorSeats,
            allowedTargets = NightPlanner.allowedTargets(state, catalog, step, step.actorSeats.first()),
            chosen = null,
        )

        val tiles = tiles(prompt)

        assertEquals(players.size, tiles.size, "мест на сетке столько же, сколько на столе")
        assertEquals(
            mapOf(
                1 to SeatState.INELIGIBLE,
                2 to SeatState.INELIGIBLE,
                3 to SeatState.LIVE,
                4 to SeatState.LIVE,
                5 to SeatState.LIVE,
                6 to SeatState.DEAD,
            ),
            tiles.associate { it.seatNo.value to seatState(it) },
            "чёрные недоступны как цель, но живы: череп и `textInert` — не про них",
        )
    }

    // ── Где открытый стол показывать можно ───────────────────────────────────────

    /**
     * Голосование строит плитки прямо в композиции, и вытащить их в чистую функцию значило бы
     * переписать три экрана ради одной проверки. Поэтому здесь проверяется исходный текст —
     * ровно так же, как `RoleGlyphTest` проверяет отсутствие знака роли в плитке: появиться
     * фракция может одной строкой, которая в диффе выглядит улучшением.
     */
    @Test
    fun `голосование не передаёт плитке фракцию`() {
        for (name in listOf("vote/VoteScreen.kt", "night/NightScreen.kt")) {
            val leaking = seatTileArguments(source(name)).filter { FACTION_ARGUMENT.containsMatchIn(it) }
            assertEquals(
                emptyList(),
                leaking,
                "$name передаёт плитке фракцию: $leaking",
            )
        }
    }

    /**
     * Раздача — единственный экран, где фракция на плитке законна, и то не у всех мест:
     * `markedNow` — это те, кого ведущий отмечает **прямо сейчас**, под `FLAG_SECURE`
     * и с поднятой ширмой. Утверждение стоит здесь затем, что запрет выше без него легко
     * «исполнить» слишком широко.
     */
    @Test
    fun `раздача показывает фракцию только отмечаемому сейчас`() {
        val arguments = seatTileArguments(source("deal/DealScreen.kt"))

        assertEquals(1, arguments.size, "у раздачи одна плитка — проверка ниже про неё")
        assertTrue(FACTION_ARGUMENT.containsMatchIn(arguments.single()), "раздача обязана красить отмечаемое место")
        assertTrue(
            "markedNow" in arguments.single(),
            "и красить только его: фракция всех мест сразу — это открытый стол",
        )
    }

    /** Открытый стол живёт на доске, в разборе и на конце партии, и это не плитки сетки. */
    @Test
    fun `доска и конец партии фракцию показывают`() {
        assertTrue(
            "RoleGlyph(" in source("night/NightBoard.kt").readText(),
            "доска — для ведущего, и состав на ней виден",
        )
        assertTrue(
            "FactionGlyph(" in source("over/Reveal.kt").readText(),
            "конец партии открывает состав всем",
        )
    }

    /**
     * Аргументы каждого вызова `SeatTile(` в файле — по балансу скобок, а не по строкам:
     * аргумент, переехавший на другую строку, обязан остаться в том же вызове.
     */
    private fun seatTileArguments(file: File): List<String> {
        val text = file.readText()
        val calls = mutableListOf<String>()
        var from = text.indexOf("SeatTile(")
        while (from >= 0) {
            var depth = 0
            var i = from + "SeatTile".length
            val start = i + 1
            while (i < text.length) {
                if (text[i] == '(') depth++
                if (text[i] == ')') {
                    depth--
                    if (depth == 0) break
                }
                i++
            }
            calls += text.substring(start, i)
            from = text.indexOf("SeatTile(", i)
        }
        return calls
    }

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private fun source(path: String): File = File(sourceRoot, path).also {
        assertTrue(it.isFile, "не найден ${it.path} — проверка смотрит в пустоту")
    }

    /** Тест, не нашедший исходников, зелен по той же причине, по какой зелен тест без утверждений. */
    @Test
    fun `проверка правда видит исходники`() {
        assertTrue(sourceRoot.isDirectory, "не найден $SOURCE_PATH")
        assertTrue(
            seatTileArguments(source("vote/VoteScreen.kt")).size >= 3,
            "у голосования три сетки — если их стало меньше, проверка выше проверяет не всё",
        )
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"

        /**
         * Именованный аргумент `faction`, а не подстрока «faction»: рядом живёт
         * `actingFaction`, и по подстроке линейка действующего читалась бы утечкой.
         */
        val FACTION_ARGUMENT = Regex("""(^|[\s,(])faction\s*=""")
    }
}
