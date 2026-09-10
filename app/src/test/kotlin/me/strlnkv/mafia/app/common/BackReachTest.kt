package me.strlnkv.mafia.app.common

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **Возврат есть на каждом справочном экране, и он один и тот же.**
 *
 * До этого возврат существовал на четырёх экранах из десяти и в трёх видах: словом «Назад»
 * контурной кнопкой в правом верхнем углу, тем же словом рядом с чужим действием и никак.
 * Шесть справочных экранов выходили только системным жестом — то есть **тем, о чём надо
 * знать заранее**, и ровно тем доводом, которым проект уже отверг перетаскивание в пользу
 * ▲▼ на рассадке.
 *
 * Решение владельца: стрелка в шапке на всех справочных, а во время партии возврат остаётся
 * контурной кнопкой в нижнем ряду. Отсюда две половины проверки — список экранов со стрелкой
 * и запрет ставить её на игровые.
 */
class BackReachTest {

    /**
     * Справочные экраны — те, которые открывают между партиями. Список ведётся руками:
     * «справочный ли это экран» из текста файла не выводится. Тест проверяет, что каждый
     * пункт ещё существует и что стрелка на нём одна.
     */
    private val reference = listOf(
        "club/ClubScreen.kt",
        "roles/RoleListScreen.kt",
        "roles/RoleEditorScreen.kt",
        "archive/ArchiveScreen.kt",
        "stats/StatsScreen.kt",
        "settings/SettingsScreen.kt",
        "settings/AboutScreen.kt",
        "settings/RulesScreen.kt",
    )

    /**
     * Экраны партии: возврат там — контурная кнопка в нижнем ряду, рядом с «Дальше».
     * Во время партии обе руки заняты, и решение владельца оставить управление внизу
     * сильнее привычки Material ставить стрелку в шапку.
     */
    private val inGame = listOf(
        "deal/DealScreen.kt",
        "night/NightScreen.kt",
        "night/NightBoard.kt",
        "vote/VoteScreen.kt",
        "setup/SeatingScreen.kt",
        "setup/TableSetupScreen.kt",
    )

    @Test
    fun `у каждого справочного экрана есть стрелка возврата`() {
        val without = reference.filterNot { "BackArrow(" in codeOf(it) }
        assertEquals(emptyList(), without, "справочный экран без возврата — выход только системным жестом: $without")

        val twice = reference.filter { Regex("""BackArrow\s*\(""").findAll(codeOf(it)).count() > 1 }
        assertEquals(emptyList(), twice, "две стрелки возврата на одном экране: $twice")
    }

    /** И каждая из них правда что-то делает: параметр `onBack` пришёл снаружи. */
    @Test
    fun `стрелка возврата подключена к навигации`() {
        for (rel in reference) {
            assertTrue("onBack: () -> Unit" in codeOf(rel), "$rel: стрелка есть, а параметра возврата нет")
            assertTrue("BackArrow(onClick = onBack" in codeOf(rel), "$rel: стрелка ведёт не туда")
        }
    }

    @Test
    fun `на игровых экранах стрелки нет`() {
        val strays = inGame.filter { "BackArrow(" in codeOf(it) }
        assertEquals(
            emptyList(),
            strays,
            "во время партии возврат — контурная кнопка внизу, а не стрелка в шапке: $strays",
        )
    }

    /**
     * The two lists above stay hand-kept — whether a file is a reference screen does not
     * follow from its text. What this checks instead is that their union covers every screen
     * that draws one: a file in neither list is invisible to the two tests above, so an arrow
     * removed from it would stay green. `settings/RulesScreen.kt` carried a `BackArrow(` and
     * stood in neither list until this check named it.
     */
    @Test
    fun `registry knows about every screen that draws a back arrow`() {
        val known = (reference + inGame).toSet()
        val drawing = AppSourceTree.files(AppSourceTree.PACKAGE)
            .filter { it.name != "BackArrow.kt" }
            .map { it.relativeTo(AppSourceTree.root()).path }
            .filter { "BackArrow(" in codeOf(it) }
            .sorted()
        assertEquals(
            emptyList(),
            drawing - known,
            "a screen draws a back arrow and is in neither list above — removing the arrow " +
                "from it would have stayed green",
        )
    }

    /**
     * Сама стрелка называет себя словом. Рисунок-кнопка без имени читается TalkBack как
     * «кнопка» — тот же дефект, что был у круга настроек (`AccessibleTargetsTest`).
     */
    @Test
    fun `стрелка называет себя словом`() {
        val arrow = codeOf("common/BackArrow.kt")
        assertTrue("contentDescription = label" in arrow, "стрелка возврата осталась без имени")
        // Task 19, Stage 3: слово переехало в values-ru/strings.xml под ключом common_back —
        // проверяются оба конца переезда, вызов правильного ключа и текст ключа в ресурсе.
        assertTrue(
            "val label = stringResource(R.string.common_back)" in arrow,
            "имя стрелки больше не читается из общего ресурса common_back",
        )
        assertEquals("Назад", AppSourceTree.russianString("common_back"), "имя стрелки изменилось")
        assertTrue("MafiaButtonSize.TOUCH" in arrow, "цель касания стрелки перестала быть полом M3")
    }

    /**
     * **Стрелка ростом с системную и не растёт со шрифтом.**
     *
     * Первая редакция взяла ступень `cue` (34 sp), и стрелка вышла вдвое крупнее той, что
     * рисует сама система в соседнем приложении: рядом с заголовком она читалась не выходом,
     * а вторым заголовком. Найдено владельцем по снимку системных настроек.
     *
     * Два условия, и второе не менее важно: размер задан **в dp**. Системный значок навигации
     * от масштаба шрифта не растёт, и стрелка, выросшая вместе с текстом, на масштабе 2
     * заняла бы половину шапки. `24.dp.toSp()` — это «24 dp, выраженные в единицах шрифта»,
     * а не «24 sp».
     */
    @Test
    fun `стрелка ростом с системную и не растёт со шрифтом`() {
        val arrow = codeOf("common/BackArrow.kt")

        assertTrue("SYSTEM_GLYPH = 24.dp" in arrow, "размер стрелки перестал быть системными 24 dp")
        assertTrue(
            "SYSTEM_GLYPH.toSp()" in arrow,
            "размер стрелки задан в sp — она вырастет вместе с системным шрифтом, а системная не растёт",
        )
        assertTrue(
            "MafiaType.cue," !in arrow,
            "стрелка снова взяла ступень заголовка целиком — она станет вдвое крупнее системной",
        )
    }

    /**
     * **Знак стоит на левом поле экрана — и на нём же стоят строки под ним.**
     *
     * Три редакции, и каждую поправил владелец, глядя на телефон.
     *
     * Первая ставила знак отцентрованным в своей цели касания: он вставал на 15 dp правее
     * поля экрана и не совпадал ни с заголовком, ни со списком. Вторая увела его в свою
     * строку над заголовком — линейка сошлась, но пустая строка в 48 dp над каждым
     * справочным экраном прочиталась как потерянное место. Третья вернула его в строку
     * заголовка, оставив на поле: `CenterStart` внутри цели.
     *
     * Заголовок за это платит — он начинается на 56 dp правее строк списка. Попытку
     * сократить плату сдвигом цели на 12 dp я снял замером: знак уезжал на 11.8 dp
     * от края телефона. Из двух линеек знак важнее — он повторяется на семи экранах
     * в одном месте, а заголовок на каждом свой.
     */
    @Test
    fun `знак возврата стоит на левом поле экрана и в строке заголовка`() {
        val arrow = codeOf("common/BackArrow.kt")
        assertTrue(
            "contentAlignment = Alignment.CenterStart" in arrow,
            "знак снова отцентрован в цели касания — он встанет на 15 dp правее поля экрана",
        )
        assertTrue(
            ".offset(" !in arrow,
            "знак сдвинули с поля экрана — на телефоне он уезжает к самому краю",
        )

        for (rel in reference) {
            val code = codeOf(rel)
            val at = code.indexOf("BackArrow(")
            val line = code.substring(at, minOf(code.length, at + 200)).lineSequence().first()
            assertTrue(
                ".offset(" !in line,
                "$rel: знак сдвинут с поля экрана",
            )
        }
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
