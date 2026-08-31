package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import me.strlnkv.mafia.app.common.accusativeOf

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

    /**
     * У имени, написанного другим алфавитом, русских падежей нет: винительный совпадает
     * с именительным. Правило когда-то этого не знало и приписывало «а» и латинскому слову —
     * «Anna» превращалась в «Annaа», русская буква в конце. Так это и читалось вслух
     * на приёмке; записи, испорченные тогда, чинит `MIGRATION_2_3` в `:data`.
     */
    @Test
    fun `a name written in another alphabet is not declined`() {
        assertEquals("Anna", accusativeOf("Anna"))
        assertEquals("Eve", accusativeOf("Eve"))
        assertEquals("Gleb", accusativeOf("Gleb"))
    }

    /**
     * Смешанное имя достаётся кириллице: одной русской буквы хватает, чтобы имя склонялось
     * как русское. Ошибка в эту сторону — лишняя правка руками, в другую — молчащий падеж
     * у человека, которого зовут по-русски.
     */
    @Test
    fun `a mixed name is declined as a russian one`() {
        assertEquals("Anna Петрову", accusativeOf("Anna Петрова"))
        assertEquals("Лена-Annaа", accusativeOf("Лена-Anna"), "правило по-прежнему грубое, и это его известная цена")
    }
}
