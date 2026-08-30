package me.strlnkv.mafia.app.night

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.SeatState
import me.strlnkv.mafia.app.common.factionColor
import me.strlnkv.mafia.app.common.seatState
import me.strlnkv.mafia.app.theme.MafiaPalette
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

/**
 * **Что мастер ночи кладёт на плитку, а чего не кладёт.**
 *
 * Запрет того же рода, что «плитка места не носит знака роли» (`RoleGlyphTest`), и по той же
 * причине: плитка 72 dp читается через плечо соседа. Значок фракции — 10 dp в углу, и синий
 * ромб выдаёт мафию не хуже слова «Мафия», то есть открытая фракция обходила запрет §5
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

    /**
     * Мёртвое место фракции не носит тем более: значок гасится смертью (§08), а открывать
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
     * (§5). Это показ, а не открытое состояние, и убирать его вместе с фракцией было бы
     * лечением не той болезни.
     */
    @Test
    fun `роль под долгим нажатием никуда не делась`() {
        val tiles = tiles(collective())

        assertEquals(
            listOf("Дон", "Мафия", "Шериф", "Маньяк", "Мирный", "Мирный"),
            tiles.map { it.roleName },
        )
    }

    // ── Свои на шаге чёрных ──────────────────────────────────────────────────────

    /**
     * Команда не стреляет в своих, и сетка говорит это тем же способом, каким говорит
     * про всякую недопустимую цель: плитка садится в `INELIGIBLE`. Она **остаётся на
     * столе** — форма сетки заморожена на рассадке (§10), и место, в которое сейчас
     * нельзя, не дыра, а живой человек.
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
            "чёрные недоступны как цель, но живы: диагональ и `textInert` — не про них",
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

    private val sourceRoot: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, SOURCE_PATH).isDirectory) {
            dir = dir.parentFile
        }
        File(dir ?: File("."), SOURCE_PATH)
    }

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
