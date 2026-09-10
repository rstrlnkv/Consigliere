package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **У цели касания без текста рядом обязано быть имя.**
 *
 * `onClickLabel` называет *действие* («двойное касание, чтобы Настройки»), а не узел.
 * Строке списка этого хватает: её зовут её же собственным текстом, и метка добавляет
 * к имени глагол. Кнопке-рисунку не хватает ничего: текстовых потомков у неё нет, и
 * TalkBack читает её как безымянную кнопку — на главном экране это был круг с шестерёнкой,
 * единственная из шести целей, которая молчала.
 *
 * Проверка стоит реестром, а не осмотром: экранов больше десяти, и следующий рисунок-кнопка
 * приедет через месяц. Найдено на телефоне владельца: в дереве доступности у слота настроек
 * не было ни `text`, ни `content-desc`.
 */
class AccessibleTargetsTest {

    /**
     * Цели касания, у которых нет текстового потомка. Список ведётся руками намеренно:
     * «есть ли внутри текст» из исходника не выводится, а соврать в списке дороже, чем
     * его вести, — тест сам проверяет, что каждый его пункт ещё существует.
     */
    private val glyphTargets = listOf(
        // Task 19, Stage 3: the settings row resolves its word once, into a local
        // `settingsLabel`, and reuses it for both the semantics and the click label — `MainMenu`
        // now holds a resource id, not the word itself, and `contentDescription` cannot take one.
        "main/MainScreen.kt" to "settingsLabel",
        "common/RowSign.kt" to "label",
        "common/BottomRow.kt" to "backLabel",
    )

    @Test
    fun `кнопка-рисунок называет себя, а не только своё действие`() {
        for ((path, name) in glyphTargets) {
            val code = codeOf(path)
            assertTrue(
                "contentDescription = $name" in code,
                "$path: цель касания без текста внутри осталась без имени — TalkBack прочтёт «кнопка»",
            )
        }
    }

    /**
     * И обратное: **`onClickLabel` в одиночку — признак того самого дефекта**, если рядом
     * нет имени. Здесь проверяется, что ни один файл из списка не откатился к одной метке.
     */
    @Test
    fun `метка действия не подменяет имя`() {
        val onlyAction = glyphTargets.filter { (path, name) ->
            val code = codeOf(path)
            "onClickLabel = $name" in code && "contentDescription = $name" !in code
        }
        assertEquals(emptyList(), onlyAction, "имя цели снова заменили меткой действия: $onlyAction")
    }

    private fun codeOf(rel: String): String {
        val path = "app/src/main/kotlin/me/strlnkv/mafia/app/$rel"
        val file = AppSourceTree.file(path)
        assertTrue(file.isFile, "не найден $path — проверка смотрит в пустоту")
        return file.readText()
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { it.substringBefore("//") }
    }
}
