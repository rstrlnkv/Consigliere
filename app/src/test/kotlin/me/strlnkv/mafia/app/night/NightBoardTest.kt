package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Найдено приёмкой на устройстве, не юнит-тестами: у дона в одну и ту же ночь два
 * разных действия — общий выстрел (FACTION) и личная проверка (SOLO) — и первая версия
 * `claimsFor` останавливалась на первом совпавшем шаге, теряя вторую заявку молча.
 * Ни один из существующих тестов этого не поймал, потому что ни один не сажал одного
 * игрока в два шага одной ночи — этот делает именно это.
 */
class NightBoardTest {

    private val catalog = RoleCatalog.builtIn()

    @Test
    fun `a seat acting in two different steps the same night shows both claims`() {
        val players = listOf(
            PlayerState(SeatNo(1), "Дон", roleId = BuiltInRoles.DON),
            PlayerState(SeatNo(2), "Мафия", roleId = BuiltInRoles.MAFIA),
            PlayerState(SeatNo(3), "Мирный1", roleId = BuiltInRoles.CIVILIAN),
            PlayerState(SeatNo(4), "Мирный2", roleId = BuiltInRoles.CIVILIAN),
        )
        val roster = mapOf(BuiltInRoles.DON to 1, BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val state = GameState(config = TableConfig(roster), players = players, phase = Phase.Night(2))

        // Шаги как их строит NightPlanner: коллективный выстрел (дон входит в состав
        // фракции) и отдельный шаг проверки дона — тот самый порядок, что и в игре.
        val steps = NightPlanner.plan(state, catalog)
        val shot = steps.first { it.actor == me.strlnkv.mafia.engine.Actor.FACTION }
        val check = steps.first { it.roleId == BuiltInRoles.DON }

        val draft = NightDraft(steps)
            .choose(shot, SeatNo(1), target = SeatNo(3))
            .choose(check, SeatNo(1), target = SeatNo(4))

        val names = me.strlnkv.mafia.app.common.SeatNames.of(
            players.map { me.strlnkv.mafia.engine.Seat(it.seat, it.name) },
        )
        val donClaims = claimsFor(players[0], steps, draft, catalog, names)

        assertEquals(2, donClaims.size, "у дона этой ночью два разных действия — заявки не должны терять одну из них")
        // Цель названа именем, а не номером (§9г): «Мирный2» на месте 4, «Мирный1» на месте 3.
        assertTrue(
            donClaims.any { it.contains("Дон") && it.contains("Мирный2") },
            "личная проверка дона обязана быть видна на доске: $donClaims",
        )
        assertTrue(
            donClaims.any { it.contains("Мафия") && it.contains("Мирный1") },
            "коллективный выстрел обязан остаться видимым рядом с проверкой: $donClaims",
        )
    }

    /**
     * Обратный случай к дону, и разница ровно та, ради которой заведено `sharesTargetWith`:
     * у дона два действия и две цели, у красотки — одно место и два следствия. Две строки
     * на одно и то же место ведущий читает как два разных хода; строка одна, и в ней обе
     * половины заявки.
     */
    @Test
    fun `the beauty's one claim is one line, naming both of its halves`() {
        val players = listOf(
            PlayerState(SeatNo(1), "Катя", roleId = BuiltInRoles.BEAUTY),
            PlayerState(SeatNo(2), "Мафия", roleId = BuiltInRoles.MAFIA),
            PlayerState(SeatNo(3), "Глеб", roleId = BuiltInRoles.CIVILIAN),
            PlayerState(SeatNo(4), "Мирный2", roleId = BuiltInRoles.CIVILIAN),
        )
        val roster = mapOf(BuiltInRoles.BEAUTY to 1, BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val state = GameState(config = TableConfig(roster), players = players, phase = Phase.Night(2))

        val steps = NightPlanner.plan(state, catalog)
        val beautyStep = steps.single { it.roleId == BuiltInRoles.BEAUTY }
        val draft = NightDraft(steps).choose(beautyStep, SeatNo(1), target = SeatNo(3))

        val names = me.strlnkv.mafia.app.common.SeatNames.of(
            players.map { me.strlnkv.mafia.engine.Seat(it.seat, it.name) },
        )

        assertEquals(
            listOf("Красотка блокирует и защищает Глеба"),
            claimsFor(players[0], steps, draft, catalog, names),
        )
    }
}
