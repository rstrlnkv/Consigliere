package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import me.strlnkv.mafia.app.night.NightRhythm

/**
 * Компактная шкала ([[the-game-screens-on-any-phone#Type and slots shrink together below one measured height]]).
 *
 * Кегли, выбранные для 800 dp высоты, на 640 крупны по инерции и съедают ту самую высоту,
 * которой не хватает сетке. Проверяется здесь не то, как это выглядит, а два утверждения,
 * которые на скриншоте не видны: **порог берётся замером** и **слот сжимается вместе
 * с кеглем**.
 */
class GameTypeScaleTest {

    @Test
    fun `порог — 640 dp доступной высоты, и он замеряется`() {
        assertEquals(640.dp, GameTypeScale.THRESHOLD)
        assertEquals(GameTypeScale.COMPACT, GameTypeScale.forAvailableHeight(639.dp))
        assertEquals(GameTypeScale.FULL, GameTypeScale.forAvailableHeight(640.dp), "на 640 — полная")
        assertEquals(GameTypeScale.FULL, GameTypeScale.forAvailableHeight(752.dp))
    }

    /**
     * **Шкалу решает замер, а не модель устройства.** Один и тот же телефон в двух режимах
     * навигации получает разные шкалы: жесты стоят 24 dp, три кнопки 48 (цифры теста; [[the-system-bars#The navigation mode is measured, not assumed]]), и на этой высоте они
     * стоят ровно перехода через порог. Список моделей ответил бы на оба случая одинаково
     * и в одном из них соврал.
     */
    @Test
    fun `режим навигации меняет шкалу на одном и том же телефоне`() {
        val device = 700.dp
        val gestures = device - 24.dp - 24.dp
        val threeButtons = device - 24.dp - 48.dp

        assertEquals(GameTypeScale.FULL, GameTypeScale.forAvailableHeight(gestures))
        assertEquals(GameTypeScale.COMPACT, GameTypeScale.forAvailableHeight(threeButtons))
    }

    /** Кегли, которые меняет `GameTypeScale.COMPACT`: свои (`cue`, `question`, `label`) и плиточные (`SeatTileType.name`, `SeatTileType.number`). */
    @Test
    fun `компактная шкала — это пять кеглей, а не один`() {
        assertEquals(34.sp, GameTypeScale.FULL.cue.fontSize)
        assertEquals(28.sp, GameTypeScale.COMPACT.cue.fontSize)

        assertEquals(20.sp, GameTypeScale.FULL.question.fontSize)
        assertEquals(17.sp, GameTypeScale.COMPACT.question.fontSize)

        assertEquals(13.sp, GameTypeScale.FULL.label.fontSize)
        assertEquals(12.sp, GameTypeScale.COMPACT.label.fontSize)

        assertEquals(15.sp, SeatTileType.name(GameTypeScale.FULL).fontSize)
        assertEquals(13.sp, SeatTileType.name(GameTypeScale.COMPACT).fontSize)

        assertEquals(13.sp, SeatTileType.number(GameTypeScale.FULL).fontSize)
        assertEquals(11.sp, SeatTileType.number(GameTypeScale.COMPACT).fontSize)
    }

    /**
     * **Слот сжимается вместе с кеглем, а не отдельно от него.** Компактная реплика
     * в полном слоте не экономит ничего — вся разница уходит в воздух, и шкала перестаёт
     * быть шкалой. Поэтому слот равен интерлиньяжу того кегля, который в нём стоит.
     */
    @Test
    fun `слот считается по кеглю, который в нём стоит`() {
        assertEquals(76.dp, NightRhythm.cueSlot(GameTypeScale.FULL))
        assertEquals(64.dp, NightRhythm.cueSlot(GameTypeScale.COMPACT))
        assertEquals(18.dp, NightRhythm.actionSlot(GameTypeScale.FULL))
        assertEquals(16.dp, NightRhythm.actionSlot(GameTypeScale.COMPACT))
        assertEquals(26.dp, NightRhythm.questionSlot(GameTypeScale.FULL))
        assertEquals(22.dp, NightRhythm.questionSlot(GameTypeScale.COMPACT))

        // Ряд реплики — половина слота: слот и есть два ряда.
        assertEquals(
            NightRhythm.cueSlot(GameTypeScale.COMPACT),
            NightRhythm.cueRow(GameTypeScale.COMPACT) * 2,
        )
        // И тот же ряд — интерлиньяж компактной реплики, а не отдельно назначенное число.
        assertEquals(
            GameTypeScale.COMPACT.cue.lineHeight.value.dp,
            NightRhythm.cueRow(GameTypeScale.COMPACT),
        )
    }

    /**
     * Умолчания `SlotRows` идут за шкалой: раскладка, которой отдали компактную шкалу,
     * считает по компактным слотам без единого дополнительного аргумента — иначе шкала
     * держалась бы на том, что её нигде не забыли передать.
     */
    @Test
    fun `умолчания раскладки идут за шкалой`() {
        val full = NightRhythm.SlotRows(GameTypeScale.FULL)
        val compact = NightRhythm.SlotRows(GameTypeScale.COMPACT)

        assertEquals(76.dp, full.cueTwoRows)
        assertEquals(64.dp, compact.cueTwoRows)
        assertEquals(22.dp, compact.questionSlot)
        assertNotEquals(full, compact)

        // Шапка на компактной шкале дешевле ровно на сумму трёх слотов: 12 + 2 + 4.
        assertEquals(
            18.dp,
            NightRhythm.headerAndControls(cueSlot = full.cueTwoRows, actionSlot = full.actionSlot, questionSlot = full.questionSlot) -
                NightRhythm.headerAndControls(cueSlot = compact.cueTwoRows, actionSlot = compact.actionSlot, questionSlot = compact.questionSlot),
        )
    }
}
