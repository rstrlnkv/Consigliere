package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Приложение говорит с одним человеком, которого знает, и говорит ему «ты» ([[how-the-words-are-chosen#One person is addressed, informally]]).
 *
 * Проверка нужна не ради одной правки, а потому, что нарушение этого правила невидимо
 * поштучно: «заведи» на одном экране и «заведите» на другом каждое по отдельности читается
 * нормально, и разнобой находится только если прочитать все строки подряд. Один раз его так
 * и нашли — глазами, на сплошном чтении. Второй раз находить его должен тест.
 *
 * Ловится обращение, а не вежливость вообще: местоимения «вы» во всех падежах и повелительное
 * наклонение множественного числа, у которого в русском три окончания — `-ите`, `-йте`, `-ьте`.
 * «Дальше» и «Готово» ни к кому не обращены и под правило не попадают вовсе.
 */
class AddressTest {

    @Test
    fun `the test is actually looking at the sources`() {
        assertTrue(AppStrings.sourcesFound, "не найдены исходники `:app` — тест смотрит в пустоту")
        assertTrue(AppStrings.russian.size >= 200, "русских строк нашлось всего ${AppStrings.russian.size} — так не бывает")
    }

    @Test
    fun `ни одна строка не обращается к ведущему на «вы»`() {
        val offenders = AppStrings.russian.mapNotNull { line ->
            val caught = words(line.text).filter { it in PRONOUNS || isPluralImperative(it) }
            if (caught.isEmpty()) null else "$line → $caught"
        }

        assertEquals(
            emptyList(),
            offenders,
            "Приложение везде на «ты» ([[how-the-words-are-chosen#One person is addressed, informally]]). Найдено обращение на «вы»:\n" + offenders.joinToString("\n"),
        )
    }

    /**
     * Повелительное наклонение множественного числа. Причастия и существительные на `-те`
     * под него не подпадают: они кончаются на `-те` без `и`, `й` или мягкого знака перед ним
     * («на месте», «в слоте»), и разводит их именно эта буква, а не длина слова.
     */
    private fun isPluralImperative(word: String): Boolean =
        word.length >= 5 && SUFFIXES.any { word.endsWith(it) }

    private fun words(text: String): List<String> =
        WORD.findAll(text).map { it.value.lowercase() }.toList()

    private companion object {
        val WORD = Regex("[а-яёА-ЯЁ]+")
        val SUFFIXES = listOf("ите", "йте", "ьте")
        val PRONOUNS = setOf(
            "вы", "вам", "вас", "вами",
            "ваш", "ваша", "ваше", "ваши", "вашего", "вашему", "вашем", "вашей",
            "вашею", "вашим", "вашими", "ваших", "вашу",
        )
    }
}
