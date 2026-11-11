package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.SeatGridMetrics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Числа ритма шапки ([[the-game-screens-on-any-phone#Pinned header slots hold the seat grid still]]) закрепляются здесь, а не в глазах: ошибка в одном отступе не видна на скриншоте,
 * а видна только тем, что сетка на шаге проверки стоит на 4 dp ниже, чем на обычном.
 */
class NightRhythmTest {

    /**
     * 371 — сумма всех фиксированных частей шапки и кнопок, `NightRhythm.headerAndControls`: 359 dp
     * ритма и 12 dp (`TOP_GAP`) между инсетом статуса и лентой фаз; по ней считают, помещается ли стол.
     *
     * Было 367, и четыре dp прибавило нижнее поле: 20 → 24, как у всех остальных
     * пятнадцати экранов. Ночь и день ведущий чередует каждый круг, палец идёт вниз
     * вслепую, а цель ездила между ними на эти самые 4 dp (замер на телефоне владельца:
     * низ кнопки 36.3 dp от края ночью против 40.0 днём при одинаковой кнопке 56.1).
     */
    @Test
    fun `the header and the controls add up to the number the spec sizes devices by`() {
        assertEquals(371.dp, NightRhythm.headerAndControls())
        assertEquals(12.dp, NightRhythm.TOP_GAP, "граница с системными пикселями обязана быть видимой")
    }

    /**
     * Резерв под ответ проверки — 26 dp, а не 122: вопрос и ответ занимают одну строку,
     * потому что это один ход разговора ([[the-game-screens-on-any-phone#A check's answer lives in the question's slot]]). Кроме шапки с кнопками, у ритма резервов нет.
     */
    @Test
    fun `the check answer lives in the question slot and reserves nothing of its own`() {
        assertEquals(26.dp, NightRhythm.QUESTION_SLOT)
        assertEquals(
            700.dp - NightRhythm.headerAndControls(),
            NightRhythm.gridSpace(700.dp, NightRhythm.layout(700.dp, seats = 16).fit),
        )
    }

    /**
     * **Правило колонок и плитки живёт в одном месте.** Ритму форма сетки нужна до того,
     * как сетка измерена, и он однажды посчитал её сам: три колонки при N ≤ 9, четыре иначе,
     * плитка 96 или 80. На 360 dp это совпадало с `SeatGrid`, на любой другой ширине — нет.
     *
     * Сверяется не с числом, а **с тем самым путём, которым `SeatGrid` себя и строит**.
     * Именно поэтому проверка ловит возврат зашитой константы: любая пара чисел верна ровно
     * на одной ширине, а здесь их четыре.
     */
    @Test
    fun `the rhythm asks the grid for its shape instead of recomputing it`() {
        for (seats in listOf(6, 9, 10, 16)) {
            for (screen in listOf(320.dp, 360.dp, 393.dp, 480.dp)) {
                val grid = NightRhythm.layout(2000.dp, seats, screenWidth = screen).grid

                assertEquals(SeatGridMetrics.columns(seats), grid.columns, "колонки на $seats × $screen")
                assertEquals(SeatGridMetrics.rows(seats), grid.rows, "ряды на $seats × $screen")
                assertEquals(
                    SeatGridMetrics.tileWidthOnScreen(screen, SeatGridMetrics.columns(seats)),
                    grid.tileWidth,
                    "плитка на $seats × $screen",
                )
            }
        }
    }

    /**
     * И якоря, на которых держится сама [SeatGridMetrics]: если пропорция или потолок
     * контента поедут там, проверка выше промолчит (оба читателя поедут вместе), а эта — нет.
     */
    @Test
    fun `the drawn tile is the one the spec measured, and the ceiling really is a ceiling`() {
        assertEquals(80.dp, SeatGridMetrics.proportionalHeight(SeatGridMetrics.tileWidthOnScreen(360.dp)))
        assertEquals(114.dp, SeatGridMetrics.tileWidthOnScreen(528.dp), "потолок контента, не плитки")
        assertEquals(114.dp, SeatGridMetrics.tileWidthOnScreen(800.dp), "планшет не растягивает сетку")
    }

    /** Высота, которой сетка встаёт при вдоволь доступной: ряды по нарисованной пропорции. */
    @Test
    fun `ten seats take three rows of four, sixteen take four`() {
        assertEquals(3, SeatGridMetrics.rows(10))
        assertEquals(3, SeatGridMetrics.rows(12))
        assertEquals(4, SeatGridMetrics.rows(16))
        assertEquals(256.dp, gridHeightWhenRoomy(10, DRAWN))
        assertEquals(344.dp, gridHeightWhenRoomy(16, DRAWN))
    }

    @Test
    fun `an empty table asks for no grid at all`() {
        assertEquals(0, SeatGridMetrics.rows(0))
        assertEquals(0.dp, SeatGridMetrics.gridHeight(0, 80.dp))
    }

    /**
     * Строка «отменить голосование» снимается **с экрана**, а не с одной сетки: ритм
     * считается уже по тому, что осталось.
     */
    @Test
    fun `the vote undo line is taken off the screen before the rhythm is laid out`() {
        assertEquals(720.dp, NightRhythm.availableFor(720.dp, voteUndo = false))
        assertEquals(
            720.dp - NightRhythm.VOTE_UNDO - NightRhythm.GAP_INSIDE_GROUP,
            NightRhythm.availableFor(720.dp, voteUndo = true),
        )
    }

    /**
     * И **лестница уплотнения видит эту высоту**, а не узнаёт о ней после раскладки. Иначе
     * на низком экране шапка со строкой отмены наехала бы на сетку молча.
     *
     * Проверяется не число, а направление: со строкой отмены раскладка не бывает щедрее,
     * чем без неё, ни на одной высоте экрана, — и хоть на одной высоте она беднее, иначе
     * проверка была бы зелена и при полностью проигнорированной строке.
     */
    @Test
    fun `the compression ladder sees the vote undo line, it does not learn of it too late`() {
        var differed = false
        for (height in 480..900 step 4) {
            val plain = NightRhythm.layout(height.dp, seats = 12, screenWidth = DRAWN)
            val undo = NightRhythm.layout(
                NightRhythm.availableFor(height.dp, voteUndo = true),
                seats = 12,
                screenWidth = DRAWN,
            )

            // Сравнивается **цена раскладки**, а не отдельные её признаки: две строки —
            // уступка дороже всей лестницы, и на них шапка возвращается к нетронутой.
            // Проверять «зазоры не шире» значило бы называть подорожание удешевлением.
            assertTrue(undo.cost >= plain.cost, "цена раскладки на $height dp")
            if (undo != plain) differed = true
        }
        assertTrue(differed, "строка отмены не стоила раскладке ничего ни на одной высоте — её не считают")
    }

    /**
     * **Лента закреплена на двух строках**, и высота шапки перестала зависеть от содержимого
     * редактора ролей — а вместе с ней перестал зависеть и ответ на вопрос «помещается ли».
     */
    @Test
    fun `the ribbon is two rows tall whatever the roster holds`() {
        assertEquals(65.dp, NightRhythm.RIBBON)
        assertEquals(2, NightRhythm.RIBBON_ROLES)
        assertEquals(NightRhythm.RIBBON_ROW * 2, NightRhythm.RIBBON_ROLES_HEIGHT)
        assertEquals(NightRhythm.RIBBON - NightRhythm.RIBBON_ROLES_HEIGHT, NightRhythm.SlotRows().ribbonHead)
    }

    /** Сетка при вдоволь доступной высоты: плитка встаёт нарисованной пропорцией. */
    private fun gridHeightWhenRoomy(seats: Int, screenWidth: Dp): Dp {
        val grid = NightRhythm.layout(4000.dp, seats, screenWidth = screenWidth).grid
        return grid.height
    }

    private companion object {
        val DRAWN = NightRhythm.DRAWN_WIDTH
    }
}
