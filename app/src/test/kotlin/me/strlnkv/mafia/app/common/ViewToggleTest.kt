package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * Переключатель вида: список или стол.
 *
 * Утверждение одно: **у знака без слова обязана быть подпись для TalkBack**, и она
 * называет вид, а не действие. «Показать столом» — это действие; «Стол» — это вид,
 * в который переключаются, и именно его объявляет экранный диктор.
 */
class ViewToggleTest {

    // Task 19, Stage 3: words read from values-ru/ by key — the same shape
    // ClubRecordTest already draws, never a second, hand-typed copy of the words.
    private val listLabel = AppSourceTree.russianString("common_view_list")
    private val tableLabel = AppSourceTree.russianString("common_view_table")

    private fun viewLabel(view: SeatView) = viewLabel(view, listLabel, tableLabel)

    @Test
    fun `у каждого вида есть подпись`() {
        SeatView.entries.forEach { view ->
            assertTrue(viewLabel(view).isNotBlank(), "$view без подписи для TalkBack")
        }
        assertEquals(
            SeatView.entries.size, SeatView.entries.map(::viewLabel).toSet().size,
            "два вида названы одним словом: диктор не отличит их",
        )
    }

    @Test
    fun `подписи называют вид`() {
        assertEquals("Список", viewLabel(SeatView.LIST))
        assertEquals("Стол", viewLabel(SeatView.TABLE))
    }

    /**
     * Третий вид заводится решением, а не тем, что нашёлся третий значок: набор
     * из двух читается один через другой, набор из трёх приходится заучивать.
     */
    @Test
    fun `набор видов закрыт двумя`() {
        assertEquals(2, SeatView.entries.size, "в переключателе вида завёлся третий вид")
    }
}
