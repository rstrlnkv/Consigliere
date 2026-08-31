package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * Разделитель стоит **между** строками списка, а не после каждой.
 *
 * Хвостовая линия закрывает список снизу и читается как начало следующей строки,
 * которой нет. Видно это только на последнем экране прокрутки — поэтому проверка
 * читает текст программы, а не кадр.
 *
 * **У правила есть граница, и проходит она по тому, что линия разделяет.** Между
 * секциями («Экран в партии» и «Умолчания стола», группы фракций в составе стола)
 * линия принадлежит разрыву между группами, а не последнему элементу, и условия
 * не требует. Такие места перечислены поимённо: список с причиной у каждого дешевле
 * догадливой проверки, которая однажды пропустит настоящее нарушение.
 */
class DividerRuleTest {

    /**
     * Файлы, где линия разделяет секции, а не строки списка. Ключ — имя файла,
     * значение — почему.
     */
    private val sectionRules = mapOf(
        "SettingsScreen.kt" to "разрывы между группами настроек",
        "TableSetupScreen.kt" to "разрывы между фракциями и правилами",
        "RoleEditorScreen.kt" to "разрывы между группами формы",
        "SeatingScreen.kt" to "разрыв под шапкой; линия между строками уже под условием",
        "NightSummaryScreen.kt" to "границы «Вслух» и «Себе» — они и есть содержание экрана",
        "NightBoard.kt" to "разрывы между стадиями конвейера",
    )

    @Test
    fun `разделитель списка не рисуется после последней строки`() {
        val offenders = AppSourceTree.files()
            .filter { it.name !in sectionRules }
            .flatMap { file ->
                val lines = file.readText().lines()
                lines.mapIndexedNotNull { i, line ->
                    if (!line.contains("HorizontalDivider(")) return@mapIndexedNotNull null
                    val guarded = line.contains("if (") || (i > 0 && lines[i - 1].contains("if ("))
                    if (guarded) null else "${file.name}:${i + 1}"
                }
            }
        assertEquals(
            emptyList(),
            offenders,
            "разделитель рисуется безусловно — значит и после последней строки",
        )
    }

    /**
     * Список разрешённых мест **не разрастается молча**. Каждое новое имя в нём —
     * решение, а не способ погасить красный тест.
     */
    @Test
    fun `список секционных линий закрыт`() {
        assertEquals(6, sectionRules.size, "в списке секционных линий прибавилось имя — это решение")
        sectionRules.forEach { (file, reason) ->
            assertTrue(reason.isNotBlank(), "$file попал в список без причины")
        }
    }
}
