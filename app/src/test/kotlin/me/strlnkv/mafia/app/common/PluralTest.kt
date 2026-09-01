package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import me.strlnkv.mafia.app.AppSourceTree

/**
 * Русские числительные — правило языка, а не экрана, и живёт оно в одном месте.
 *
 * У этой проверки две половины, и вторая важнее первой. Первая мерит само правило:
 * одиннадцать-четырнадцать идут в «многие» вопреки последней цифре, двадцать один — в
 * «один». Вторая считает объявления `fun plural` во всём модуле, потому что копия уже
 * заводилась однажды и прожила долго: `ArchiveText` носил свою, слово в слово, и обе
 * копии несли в комментарии обещание, что копий не будет. Комментарий такого не держит.
 */
class PluralTest {

    @Test
    fun `правило склоняет по последней цифре, кроме второго десятка`() {
        val forms = { n: Int -> plural(n, "роль", "роли", "ролей") }

        assertEquals("роль", forms(1))
        assertEquals("роли", forms(2))
        assertEquals("роли", forms(4))
        assertEquals("ролей", forms(5))
        assertEquals("ролей", forms(0))

        // Второй десяток — исключение целиком: 11 и 14 кончаются «единицей» и «четвёркой»,
        // а склоняются как «многие».
        for (n in 11..14) assertEquals("ролей", forms(n), "$n")

        assertEquals("роль", forms(21))
        assertEquals("роли", forms(22))
        assertEquals("ролей", forms(111))
        assertEquals("роль", forms(101))
    }

    @Test
    fun `правило объявлено в модуле один раз`() {
        val declared = AppSourceTree.files(AppSourceTree.MODULE)
            .filter { "fun plural(" in it.readText() }
            .map { it.path.substringAfter("me/strlnkv/mafia/") }

        assertEquals(listOf("app/common/Plural.kt"), declared, "правило числительных развелось")
    }
}
