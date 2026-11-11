package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.night.NightRhythm
import me.strlnkv.mafia.app.vote.VoteRhythm

/**
 * **Лестница уступок одна ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]), и проверяется она сравнением двух её читателей.**
 *
 * Пока лестниц было две — в ритме ночи и в ритме голосования, — у каждой были свои проверки,
 * и каждая свою половину подтверждала. Разошлись они всё равно: на последней ступени ночь
 * оставалась в двух строках и уезжала вбок, а день возвращался к обычной сетке и уезжал
 * вниз. На столе любого размера. Комментарий про перестройку в две строки при этом стоял
 * в обоих файлах слово в слово.
 *
 * **Копия решения переживает любую проверку своей половины** — поэтому здесь проверяется
 * не половина, а согласие: две раскладки, доведённые до одной ступени, обязаны дать одну
 * форму сетки.
 */
class GridLadderTest {

    /** Столы, какие вообще бывают: три колонки до девяти мест, четыре дальше. */
    private val tables = listOf(6, 8, 9, 10, 12, 16)

    // ── Канарейки: проверка правда доходит до последней ступени ──────────────────

    @Test
    fun `обе раскладки правда доходят до последней ступени`() {
        for (seats in tables) {
            assertTrue(
                nightExhausted(seats) != null,
                "ночь на $seats местах не дошла до последней ступени ни на одной высоте — " +
                    "сравнивать нечего, проверка ниже пуста",
            )
            assertTrue(
                dayExhausted(seats).grid.scrolls,
                "день на $seats местах не дошёл до последней ступени — проверка ниже пуста",
            )
        }
    }

    // ── Само правило ─────────────────────────────────────────────────────────────

    @Test
    fun `на последней ступени ночь и день дают одну форму`() {
        val disagree = tables.mapNotNull { seats ->
            val night = nightExhausted(seats)!!.grid
            val day = dayExhausted(seats).grid
            val shape = { g: SeatGridForm -> "${g.columns}×${g.rows} бок=${g.sideScroll} верт=${g.scrolls}" }
            if (shape(night) == shape(day)) null else "$seats мест: ночь ${shape(night)}, день ${shape(day)}"
        }
        assertEquals(
            emptyList(),
            disagree,
            "зажатый экран уезжает в разные стороны на ночи и на дне: $disagree. " +
                "Решение владельца — вбок, двумя строками, одинаково на обоих",
        )
    }

    @Test
    fun `уступки кончились — сетка уезжает вбок, а не вниз`() {
        for (seats in tables.filter { SeatGridMetrics.rows(it) > 2 }) {
            val grid = GridLadder.climb(200.dp, seats, 320.dp, chrome = listOf(100.dp)).grid
            assertEquals(2, grid.rows, "$seats мест: перестройка обязана дать ровно две строки")
            assertTrue(grid.sideScroll, "$seats мест: две строки лицом к лицу уезжают вбок")
        }
    }

    @Test
    fun `при двух рядах перестраивать нечего`() {
        for (seats in tables.filter { SeatGridMetrics.rows(it) <= 2 }) {
            val grid = GridLadder.climb(200.dp, seats, 320.dp, chrome = listOf(100.dp)).grid
            assertTrue(
                !grid.sideScroll,
                "$seats мест: при ⌈N/cols⌉ ≤ 2 перестройка не убирает ни одного ряда, " +
                    "а колонок добавляет — делать её незачем",
            )
        }
    }

    @Test
    fun `кончившиеся уступки объявлены прокруткой`() {
        for (seats in tables) {
            val rung = GridLadder.climb(200.dp, seats, 320.dp, chrome = listOf(100.dp))
            assertTrue(rung.exhausted, "$seats мест: ступень одна и цель не взята — это и есть конец лестницы")
            assertTrue(
                rung.grid.scrolls,
                "$seats мест: на последней ступени сетка может не влезть в рамку, и сказать об этом " +
                    "обязана она сама — по этому признаку `SeatGrid` кладёт растушёвку низа",
            )
        }
    }

    @Test
    fun `просторному экрану уступки не нужны`() {
        for (seats in tables) {
            val rung = GridLadder.climb(1200.dp, seats, 320.dp, chrome = listOf(100.dp))
            assertEquals(0, rung.step, "$seats мест: на просторном экране берётся первая же ступень")
            assertTrue(!rung.exhausted, "$seats мест: уступки не кончились")
            assertTrue(!rung.grid.sideScroll && !rung.grid.scrolls, "$seats мест: и ни одна не понадобилась")
        }
    }

    @Test
    fun `пол режима поднимает и цель попадания`() {
        // Плитка голосования при системном масштабе просит больше цели касания. Ступень,
        // дающая 60 dp, для неё не ответ: имя обрежется краем плитки.
        val loose = GridLadder.climb(400.dp, 10, 320.dp, chrome = listOf(100.dp, 40.dp), floor = 80.dp)
        assertTrue(
            loose.grid.tileHeight >= 80.dp || loose.exhausted,
            "плитка ниже пола режима и лестница при этом не кончилась: ${loose.grid.tileHeight}",
        )
    }

    // ── Как доводят до последней ступени ────────────────────────────────────────

    /** Ночь жмут высотой: её лестница фиксирована, отдать ей нечего. */
    private fun nightExhausted(seats: Int) =
        (100..900).map { NightRhythm.layout(it.dp, seats, 320.dp) }.firstOrNull { it.grid.scrolls }

    /** Дню дают одну ступень, которая забирает всё, кроме сотни. */
    private fun dayExhausted(seats: Int) =
        VoteRhythm.layout(200.dp, seats, 320.dp, chrome = listOf(100.dp), tileFloor = 48.dp)
}
