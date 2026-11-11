package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.GameTypeScale

/**
 * **Полоса ролей в ленте меряется, а не задаётся** ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]).
 *
 * Числом она была ровно один раз: 36 dp — две строки по 18 **при системном масштабе 1.0**.
 * На 1.5 строка занимает около 27, две около 54, и «Дон» под «Мафией» виден срезанным пополам.
 *
 * Формально это не молчаливая обрезка: колонка прокручивается внутри себя, роль достижима.
 * Но **что колонка прокручивается, ведущему не видно**, и разницы между «обрезано»
 * и «выглядит обрезанным» для него нет.
 *
 * Требований, стало быть, два, и второе не следует из первого: высота полосы идёт за замером,
 * а когда двум измеренным строкам не хватает места — лента переходит к заголовкам. Третья
 * ступень лестницы включается **по замеру, а не по высоте экрана**.
 */
class RibbonMeasureTest {

    /** Масштаб 1.0, 1.15, 1.3, 1.5 — и то, во что при них встают 14 sp заголовка и 18 sp строки. */
    private val scales = listOf(1.0f, 1.15f, 1.3f, 1.5f)

    private fun rows(scale: Float, type: GameTypeScale = GameTypeScale.FULL) = NightRhythm.SlotRows(
        scale = type,
        ribbonHeadRow = NightRhythm.RIBBON_HEAD_ROW * scale,
        ribbonRow = NightRhythm.RIBBON_ROW * scale,
    )

    private fun layout(available: Int, seats: Int, rows: NightRhythm.SlotRows, screen: Int = 360) =
        NightRhythm.layout(available.dp, seats, screenWidth = screen.dp, rows = rows)

    /**
     * **Высота полосы — это две измеренные строки, а не тридцать шесть.**
     *
     * Мутация «вернуть 36 dp» падает здесь первой: на масштабе 1.5 полоса обязана просить 54.
     */
    @Test
    fun `полоса ролей идёт за замером строки`() {
        for (scale in scales) {
            val measured: Dp = NightRhythm.RIBBON_ROW * scale
            assertEquals(
                measured * 2,
                rows(scale).ribbonRoles,
                "при строке $measured полоса обязана просить две такие строки, а не 36 dp",
            )
        }
        assertEquals(36.dp, rows(1.0f).ribbonRoles, "на 1.0 замер и рисунок сходятся — те самые 36")
        assertEquals(65.dp, rows(1.0f).ribbon, "и вся лента остаётся нарисованными 65")
    }

    /**
     * **Ритм задаёт пол, замер — рост.** Замер ниже нарисованного бывает: на Android 14
     * кривая `sp → dp` не линейна, и мелкий кегль вправе оказаться мельче, чем в макете.
     * Уронить ленту ниже 18 dp на строку это не должно — иначе полоса поедет там,
     * где её никто не просил ехать.
     */
    @Test
    fun `замер мельче нарисованного не сжимает полосу`() {
        assertEquals(36.dp, rows(0.5f).ribbonRoles, "пол — по строке, и он остаётся нарисованным")
        assertEquals(NightRhythm.RIBBON_HEAD, rows(0.5f).ribbonHead)
    }

    /**
     * **Срезанной строки не бывает ни при каком масштабе.**
     *
     * Проверяются оба исхода вместе, потому что порознь каждый из них можно получить обманом:
     * лента либо держит две **измеренные** строки целиком, либо её нет вовсе. Третьего —
     * полосы, в которую строки не влезли, — не бывает ни на одном экране и ни при одном столе.
     *
     * Сравнение идёт с самим замером, а не с `rows.ribbonRoles`: иначе мутация «вернуть
     * 36 dp» сверила бы 36 с 36 и осталась бы зелёной.
     */
    @Test
    fun `срезанной строки не бывает ни при каком масштабе`() {
        for (scale in scales) {
            val measured = NightRhythm.RIBBON_ROW * scale
            val head = NightRhythm.RIBBON_HEAD_ROW * scale
            for (available in 420..900 step 5) {
                for (seats in listOf(6, 10, 12, 16)) {
                    val type = GameTypeScale.forAvailableHeight(available.dp)
                    val rows = rows(scale, type)
                    val fit = layout(available, seats, rows).fit

                    if (fit.ribbonHeadsOnly) {
                        assertTrue(
                            fit.ribbon >= head,
                            "заголовок ленты и тот срезан при масштабе $scale, экране $available",
                        )
                        continue
                    }
                    assertTrue(
                        fit.ribbon - rows.ribbonHead >= measured * 2,
                        "полоса ролей ${fit.ribbon - rows.ribbonHead} против двух строк " +
                            "по $measured: при масштабе $scale на экране $available " +
                            "и столе на $seats вторая роль срезана",
                    )
                }
            }
        }
    }

    /**
     * **Третья ступень включается по замеру, а не по высоте экрана.**
     *
     * Один и тот же экран с одним и тем же столом: при строке 18 dp лента показывает имена,
     * при выросшей до 27 — уходит к заголовкам. Экран не изменился ни на пиксель, изменился
     * системный шрифт, и уступку выбрал он.
     *
     * Ищется такой экран перебором, а не берётся числом: числа тут и есть то, что чинится, —
     * а утверждение проверяемо и без них. Не нашлось ни одного — значит замер в лестницу
     * не входит вовсе, и это ровно тот дефект, про который тест.
     */
    @Test
    fun `выросшая строка уводит ленту к заголовкам на том же экране`() {
        val small = rows(1.0f)
        val large = rows(1.5f)

        val switched = (420..900).firstOrNull { available ->
            val kept = !layout(available, seats = 16, small).fit.ribbonHeadsOnly
            val dropped = layout(available, seats = 16, large).fit.ribbonHeadsOnly
            kept && dropped
        }

        assertTrue(
            switched != null,
            "ни на одном экране рост строки не увёл ленту к заголовкам — значит замер " +
                "в лестницу не входит, и ступень выбирает высота экрана",
        )
    }

    /**
     * **Ступень стоит ровно то, что стоит убранное.** Лента до заголовков освобождает
     * измеренную полосу — 36 dp на 1.0 и около 54 на 1.5, — а не записанное число ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]).
     */
    @Test
    fun `лента до заголовков освобождает измеренную полосу`() {
        for (scale in scales) {
            val rows = rows(scale)
            // Через `abs`, а не `assertEquals`: разность двух `Dp` теряет доли тысячной,
            // и 41.4 приходит как 41.399998. Спор тут про строку, а не про четвёртый знак.
            assertTrue(
                abs((rows.ribbon - rows.ribbonHead).value - (NightRhythm.RIBBON_ROW * scale * 2).value) < 0.01f,
                "при масштабе $scale ступень обязана стоить две измеренные строки, " +
                    "а стоит ${rows.ribbon - rows.ribbonHead}",
            )
        }
    }
}
