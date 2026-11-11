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
     * Canary: with the working directory pointed away from the repository, [AppSourceTree]
     * finds no sources and every test below goes green over an empty read. The scan must
     * contain every file the section list below names; a file count would go red on a lawful
     * deletion and stay green over a wrong tree that happens to be large.
     */
    @Test
    fun `this class actually reads sources`() {
        val files = AppSourceTree.files()
        val missing = sectionRules.keys - files.map { it.name }.toSet()
        assertTrue(
            missing.isEmpty(),
            "the scan does not contain $missing — the root was not found, and everything below is green over nothing",
        )
    }

    /**
     * Файлы, где линия разделяет секции, а не строки списка. Ключ — имя файла,
     * значение — почему.
     */
    private val sectionRules = mapOf(
        "SettingsScreen.kt" to "разрывы между группами настроек",
        "TableSetupScreen.kt" to "разрывы между фракциями и правилами",
        "RoleEditorScreen.kt" to "разрывы между группами формы",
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
        // Было шесть. `SeatingScreen` ушёл: его причина («разрыв под шапкой; линия между
        // строками уже под условием») не описывала ни одной линии в файле — разрыва под
        // шапкой там нет, а единственная линия списка стояла безусловно и рисовалась после
        // последнего места. Исключение с неверной причиной слепит проверку ровно так же,
        // как её отсутствие: настоящее нарушение пряталось за ним всё это время.
        assertEquals(5, sectionRules.size, "в списке секционных линий прибавилось имя — это решение")
        sectionRules.forEach { (file, reason) ->
            assertTrue(reason.isNotBlank(), "$file попал в список без причины")
        }
    }
}
