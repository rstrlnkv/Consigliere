package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Строка «стол не помещается» и её слот.
 *
 * Раскладка, дошедшая до конца лестницы сжатия, **говорит об этом словами** — и вот эта самая
 * строка сама вылезала за свой слот. Слот был посчитан на две строки `note` при 360 dp
 * и закреплён константой 42 dp; на 320 dp та же фраза встаёт в три ряда, и третий выпадал
 * за край. Молчаливый отказ ровно в том месте, где приложение обещало не молчать.
 *
 * Поэтому слот считается по содержимому и ширине. Числа расчёта сняты с самого файла шрифта
 * (`res/font/golos_text.ttf`) и завышены намеренно: промах в большую сторону стоит воздуха,
 * промах в меньшую — срезанной строки.
 */
class NightNoticeTest {

    /** 320 dp — нижняя граница реальных телефонов (§7а). Ради этого экрана раздел и написан. */
    @Test
    fun `on the narrowest phone the notice takes three rows, and gets three`() {
        assertEquals(3, NightRhythm.noticeLines(NightRhythm.NOTICE, 320.dp))
        assertEquals(63.dp, NightRhythm.noticeSlot(320.dp))
    }

    /**
     * Настоящая вёрстка на 320 dp: доступные под текст 259 dp дают
     * «Стол не помещается целиком.» / «Ничего не срезано — сетка» / «прокручивается.».
     * Прежние 42 dp обрезали бы ровно третий ряд — то есть слово «прокручивается»,
     * единственное во всей фразе, которое объясняет, что делать.
     */
    @Test
    fun `the old fixed slot was one row short, and that row was the answer`() {
        assertTrue(
            NightRhythm.noticeSlot(320.dp) > 42.dp,
            "слот снова стал закреплённым — строка про «ничего не срезано» опять срезана",
        )
    }

    /** На нарисованных 360 dp фраза как стояла в два ряда, так и стоит: слот не вырос зря. */
    @Test
    fun `the drawn width keeps the two rows it was drawn with`() {
        assertEquals(2, NightRhythm.noticeLines(NightRhythm.NOTICE, NightRhythm.DRAWN_WIDTH))
        assertEquals(42.dp, NightRhythm.noticeSlot(NightRhythm.DRAWN_WIDTH))
    }

    /** Телефоны шире нарисованного платят не больше: 393, 411 и 480 — те же два ряда. */
    @Test
    fun `wider phones pay no more than the drawn one`() {
        listOf(393, 411, 480).forEach { width ->
            assertEquals(2, NightRhythm.noticeLines(NightRhythm.NOTICE, width.dp), "$width dp")
        }
    }

    /**
     * Слот шире не становится сам по себе: чем уже экран, тем больше рядов. Проверка на
     * монотонность ловит расчёт, который «починили» подгонкой под 320 и сломали на 340.
     */
    @Test
    fun `narrower never means fewer rows`() {
        var previous = 1
        (480 downTo 280).forEach { width ->
            val rows = NightRhythm.noticeLines(NightRhythm.NOTICE, width.dp)
            assertTrue(rows >= previous, "на $width dp рядов стало меньше, чем на ${width + 1}")
            previous = rows
        }
    }

    /**
     * Масштаб шрифта входит дважды и в разные стороны: ряд выше, знаки шире — их влезает
     * меньше. Считать только первое значило бы поймать 1.3 и проглядеть 1.15. Выше 1.3
     * мастер ночи отказывается работать вовсе (§7), так что проверяются свои пределы.
     */
    @Test
    fun `the font scale grows the rows and shrinks what fits in them`() {
        val plain = NightRhythm.noticeSlot(360.dp)
        val scaled = NightRhythm.noticeSlot(360.dp, fontScale = 1.3f)

        assertEquals(2, NightRhythm.noticeLines(NightRhythm.NOTICE, 360.dp))
        assertEquals(3, NightRhythm.noticeLines(NightRhythm.NOTICE, 360.dp, fontScale = 1.15f), "1.15 тоже ловится")
        assertEquals(3, NightRhythm.noticeLines(NightRhythm.NOTICE, 360.dp, fontScale = 1.3f))
        assertTrue(
            scaled > plain * 1.3f,
            "слот вырос ровно на масштаб — значит подсчёт рядов масштаб проглядел",
        )
    }

    /**
     * Слово длиннее строки рвётся, а не пропадает. В самой фразе таких нет, но расчёт обязан
     * возвращать число рядов, а не ноль, на любом входе: строка, посчитанная в ноль рядов,
     * это тот же нож, только с другой стороны.
     */
    @Test
    fun `a word longer than the line is broken, never dropped`() {
        assertTrue(NightRhythm.noticeLines("Непроглядновоскресенье", 200.dp) >= 1)
        assertTrue(NightRhythm.noticeLines(NightRhythm.NOTICE, 60.dp) >= 3)
        assertEquals(1, NightRhythm.noticeLines("Стол", 360.dp))
    }
}
