package me.strlnkv.mafia.app.club

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **Поля карточки игрока связаны клавишей «Далее».**
 *
 * Карточку заполняют подряд: имя, фамилия, как зовут за столом, кого потерял. Пока
 * у полей не было `imeAction`, каждое следующее брали тапом, а тап между полями закрывает
 * клавиатуру и открывает её заново — то же самое, что нашлось на рассадке, только там
 * вдобавок уезжала строка списка.
 *
 * Последнее поле обрывает цепочку намеренно: за ним идёт выбор рода, вести туда фокус
 * клавишей нечем, и «Готово» убирает клавиатуру, открывая пилюли.
 *
 * Разница видна только в вызове — поэтому проверка читает текст программы.
 */
class PlayerCardKeyboardTest {

    private val source: String =
        AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/club/ClubScreen.kt").readText()

    @Test
    fun `поля карточки связаны клавишей «Далее»`() {
        val card = source.substringAfter("""label = { Text("Имя") }""").substringBefore("GenderChoice(")

        assertEquals(
            3,
            Regex("keyboardOptions = next").findAll(card).count(),
            "клавишу «Далее» получили не все поля до последнего — цепочка оборвётся посередине",
        )
        assertTrue(
            "keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)" in card,
            "последнее поле снова ведёт фокус в никуда",
        )
        assertTrue(
            "if (!focus.moveFocus(FocusDirection.Down)) keyboard?.hide()" in source,
            "«Далее» перестала убирать клавиатуру там, где двигаться некуда",
        )
    }
}
