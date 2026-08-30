package me.strlnkv.mafia.app.night

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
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
 * Найдено приёмкой на устройстве, не юнит-тестами: у дона в одну и ту же ночь два
 * разных действия — общий выстрел (FACTION) и личная проверка (SOLO) — и первая версия
 * доски останавливалась на первом совпавшем шаге, теряя вторую заявку молча.
 * Ни один из существующих тестов этого не поймал, потому что ни один не сажал одного
 * игрока в два шага одной ночи — этот делает именно это.
 *
 * Доска с тех пор стала конвейером (§8), и заявки дона разъехались по двум стадиям —
 * ровно поэтому проверка и осталась: потерять одну из них теперь можно по-новому.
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
        val shot = steps.first { it.actor == Actor.FACTION }
        val check = steps.first { it.roleId == BuiltInRoles.DON && it.actor == Actor.SOLO }

        val draft = NightDraft(steps)
            .choose(shot, SeatNo(1), target = SeatNo(3))
            .choose(check, SeatNo(1), target = SeatNo(4))

        val names = SeatNames.of(players.map { Seat(it.seat, it.name) })
        val stages = boardStages(players, steps, draft, catalog, names)

        // Обе заявки на доске, и каждая — на своей стадии конвейера: проверка дона
        // считается раньше выстрела, и доска обязана показывать её раньше.
        val checkClaims = stages.single { it.action == ActionKind.CHECK }.claims
        val attackClaims = stages.single { it.action == ActionKind.ATTACK }.claims

        assertEquals(1, checkClaims.size, "личная проверка дона обязана быть видна на доске")
        assertTrue(
            checkClaims.single().text.contains("Дон") && checkClaims.single().text.contains("Мирный2"),
            "проверка дона потеряла роль или цель: $checkClaims",
        )
        // Цель названа именем, а не номером (§9г): «Мирный2» на месте 4, «Мирный1» на месте 3.
        assertEquals(1, attackClaims.size, "коллективный выстрел обязан остаться рядом с проверкой")
        assertTrue(
            attackClaims.single().text.contains("Мафия") && attackClaims.single().text.contains("Мирный1"),
            "коллективный выстрел потерял фракцию или цель: $attackClaims",
        )
        assertEquals(SeatNo(1), checkClaims.single().actorSeat, "личная заявка называет своё место")
    }

    /**
     * **«Закончить ночь» стоит внутри прокрутки, а не под ней.** Кнопка вне `LazyColumn`
     * видна, не прокрутив ничего, и подтверждение из содержания (§8) исчезает: ведущий
     * фиксирует ночь, не посмотрев ни одной стадии.
     *
     * Проверяется исходник, потому что проверять тут нечего, кроме места вызова: кнопка
     * работает одинаково в обоих случаях, и разница видна только на живом экране.
     */
    @Test
    fun `кнопка «Закончить ночь» стоит внутри прокрутки`() {
        val text = board.readText()
        val lazy = text.indexOf("LazyColumn(")
        val button = text.indexOf("onClick = onFinishNight")

        assertTrue(lazy >= 0 && button >= 0, "доска перестала быть списком или потеряла кнопку")
        assertTrue(button > lazy, "кнопка снова стоит перед списком")
        assertTrue(
            braceDepthAt(text, button) > braceDepthAt(text, lazy),
            "кнопка вышла из LazyColumn — до неё больше не нужно ничего прокручивать",
        )
    }

    /** Спина с точками — та же, что в карточке партии, и на доске она наконец зовётся. */
    @Test
    fun `доска рисует стадии спиной, а не отступом`() {
        assertTrue("SpineItem(" in board.readText(), "конвейер без спины — снова список")
    }

    /**
     * Рода игрока доска не знает: он приходит из клуба, у гостя его нет вовсе, а у старой
     * записи он не спрошен (§8). Поэтому про пустое место говорится конструкцией без рода,
     * а не мужской формой на всякий случай и не скобкой «мёртв(а)».
     */
    @Test
    fun `про выбывшее место сказано без рода`() {
        val text = board.readText()

        assertTrue("вне игры" in text, "строка про выбывшее место пропала с доски вовсе")
        assertTrue("\"мёртв" !in text, "на доске снова зашитый мужской род")
    }

    /**
     * **Пятая стадия стоит блоком, а не пятым звеном спины.**
     *
     * KDoc `boardStages` обещал это с самого начала — «стадия стоит **под** конвейером,
     * отдельным блоком», — а доска ставила её пятой точкой на той же нитке. Комментарий
     * обещал одно, экран делал другое, и заметить это можно было только за столом: точка
     * после «Выстрелов» обещает пятый расчёт, а `PROTECT_VOTE` ночью не разрешается вовсе —
     * её читает `VoteResolver` назавтра.
     */
    @Test
    fun `защита от изгнания стоит блоком, а не звеном спины`() {
        val text = board.readText()

        assertTrue("stages.onPipeline()" in text, "спина рисуется снова по всем стадиям")
        assertTrue("stages.underPipeline()" in text, "блок под конвейером с доски пропал")
        assertTrue(
            "last = index == pipeline.lastIndex" in text,
            "нитка кончается не на последней стадии конвейера — она уходит под блок",
        )

        val aside = text.substringAfter("private fun BoardAsideStage(").substringBefore("\nprivate fun ")
        assertTrue(aside.isNotEmpty(), "не нашёлся блок под конвейером — проверка смотрит в пустоту")
        assertTrue("SpineItem(" !in aside, "блок под конвейером снова встал на нитку")
    }

    /**
     * «Закончить ночь» осталась внутри прокрутки — и внутри прокрутки **сегмента «Ночь»**,
     * вместе с тем, что она фиксирует. Уехав в соседний сегмент, она перестала бы стоять
     * за проверками вовсе.
     */
    @Test
    fun `кнопка стоит в сегменте ночи, а не в соседнем`() {
        val text = board.readText()
        val night = text.indexOf("BoardTab.NIGHT ->")
        val votes = text.indexOf("BoardTab.VOTES ->")
        val button = text.indexOf("onClick = onFinishNight")

        assertTrue(night in 0 until votes, "сегменты доски перестали быть разобраны")
        assertTrue(button in night until votes, "«Закончить ночь» уехала из сегмента ночи")
    }

    private val board = source("night/NightBoard.kt")

    private fun source(path: String): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null && !File(dir, MAIN + path).isFile) dir = dir.parentFile
        val file = File(dir ?: File("."), MAIN + path)
        assertTrue(file.isFile, "не найден $path — тест смотрит в пустоту")
        return file
    }

    /** Глубина в фигурных скобках: «внутри списка» отличается от «под списком» только ею. */
    private fun braceDepthAt(text: String, index: Int): Int {
        var depth = 0
        for (i in 0 until index) {
            when (text[i]) {
                '{' -> depth++
                '}' -> depth--
            }
        }
        return depth
    }

    private companion object {
        const val MAIN = "app/src/main/kotlin/me/strlnkv/mafia/app/"
    }
}
