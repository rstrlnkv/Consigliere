package me.strlnkv.mafia.app.club

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class AccusativeTest {

    @Test
    fun `a name ending in a takes u`() {
        assertEquals("Лену", accusativeOf("Лена"))
        assertEquals("Никиту", accusativeOf("Никита"))
        assertEquals("Сашу", accusativeOf("Саша"))
    }

    @Test
    fun `a name ending in ya takes yu`() {
        assertEquals("Валю", accusativeOf("Валя"))
        assertEquals("Женю", accusativeOf("Женя"))
    }

    @Test
    fun `a name ending in a consonant takes a`() {
        assertEquals("Глеба", accusativeOf("Глеб"))
        assertEquals("Кирилла", accusativeOf("Кирилл"))
    }

    /**
     * Правило смотрит на последнюю букву и больше ни на что, поэтому беглую гласную оно не берёт:
     * «Пётр» склоняется в «Петра», а правило даёт «Пётра». Это допустимо и зафиксировано тестом:
     * вторая форма — правимое поле карточки, и ведущий чинит её один раз за всю жизнь игрока.
     * Словарь исключений здесь стоил бы дороже одной правки руками и всё равно бы промахивался.
     */
    @Test
    fun `the rule is coarse and misses a fleeting vowel`() {
        assertEquals("Пётра", accusativeOf("Пётр"), "правило грубое: беглую гласную оно не роняет")
        assertNotEquals("Петра", accusativeOf("Пётр"), "верно «Петра» — и это ведущий дописывает руками")
    }

    @Test
    fun `a name with no letters gives nothing to guess from`() {
        assertEquals("", accusativeOf("   "))
    }
}
