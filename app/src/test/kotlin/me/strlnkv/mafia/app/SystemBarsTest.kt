package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Системные полосы ([[the-system-bars#The bars are removed, not painted]]). Проверяется исходный текст, а не поведение: всё, что тут написано,
 * видно только на живом телефоне и только в тёмной комнате — то есть нигде, где падает тест.
 *
 * Правило стоит на одном утверждении: **покрасить полосы нельзя, можно убрать.**
 * `Window.statusBarColor` и `navigationBarColor` на API 35+ игнорируются, система рисует
 * полосы сама. Приложение рисует свой фон под ними, и «цвет полосы» получается сам собой,
 * потому что никакой полосы больше нет.
 *
 * Каждая проверка ниже закрывает строку, которую легко и незаметно потерять: она ничего
 * не ломает при удалении, приложение собирается и запускается, и шов возвращается молча.
 */
class SystemBarsTest {

    private val mainActivity = source("MainActivity.kt")
    // Оконная настройка одна на все активности и живёт в общей рамке: активностей
    // стало семь, и второе место для «как выглядит окно» разошлось бы молча.
    private val window = source("common/MafiaWindow.kt")
    private val mafiaApp = source("MafiaApp.kt")
    private val nightScreen = source("night/NightScreen.kt")
    private val theme = File(MAIN, "res/values/themes.xml")

    @Test
    fun `the test is actually looking at the sources`() {
        listOf(mainActivity, window, mafiaApp, nightScreen, theme).forEach {
            assertTrue(it.isFile, "не найден ${it.path} — тест смотрит в пустоту из ${System.getProperty("user.dir")}")
        }
    }

    /**
     * Полосы объявлены прозрачными обе. Одна прозрачная и одна нет — это тот же шов,
     * только с одного края.
     */
    @Test
    fun `both bars are declared transparent`() {
        val text = window.readText()

        assertTrue("enableEdgeToEdge(" in text, "без edge-to-edge фон под полосы не уходит вовсе")
        assertTrue(
            "statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)" in text,
            "полоса состояния снова красится, а не убирается",
        )
        assertTrue(
            "navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)" in text,
            "полоса навигации снова красится, а не убирается",
        )
    }

    /**
     * **Скрим снимается, и вот при каком условии это верно.**
     *
     * Скрим кладётся поверх прозрачной полосы. Пока под ней ровный `ground`, он читается
     * тёмной перемычкой поперёк экрана — тем швом, ради которого написано правило ([[the-system-bars#The bars are removed, not painted]]).
     *
     * Условие: под кнопки содержимое не заходит. Экраны разводят это по
     * `WindowInsets.tappableElement` — нулевой снизу в жестовом режиме и равной высоте
     * полосы в кнопочном. Тогда разделять скриму нечего, а шов он рисует.
     *
     * Прежний довод (историческая справка).
     *
     * Прежде здесь стояло `false`, и довод был верен для того приложения: содержимое под
     * полосу не заходило, под ней стоял ровный `ground`, и системный скрим поверх него
     * читался тёмной перемычкой поперёк экрана.
     *
     * Теперь содержимое под полосу заходит. В жестовом режиме система скрим не кладёт,
     * и под индикатором виден список — то, что нужно. В режиме трёх кнопок значки
     * оказались бы поверх строк, и различить их нечем; скрим для этого и существует.
     * `true` включает его только там, где он нужен: приложение не знает, каким режимом
     * навигации пользуются сейчас, и знать не должно.
     */
    @Test
    fun `the navigation bar contrast scrim is turned off`() {
        assertTrue(
            "isNavigationBarContrastEnforced = false" in window.readText(),
            "вернулся системный скрим над нижней полосой: он рисует шов поперёк экрана",
        )
    }

    /**
     * Светлые значки задаются явно, а не по умолчанию: часть оболочек наследует тёмные
     * значки от системной темы, и часы с батареей пропадают на `ground`. Часы остаются
     * намеренно — ведущий смотрит на них, чтобы понимать длину партии ([[the-system-bars#The bars are removed, not painted]]).
     */
    @Test
    fun `the clock and the battery are told to stay light`() {
        val text = window.readText()

        assertTrue("isAppearanceLightStatusBars = false" in text, "значки полосы состояния отданы системной теме")
        assertTrue("isAppearanceLightNavigationBars = false" in text, "значки полосы навигации отданы системной теме")
    }

    /**
     * Ширмы в приложении больше нет — владелец её убрал. Проверка осталась в **половине**:
     * приложение по-прежнему не имеет права прятать системные полосы. Прятало бы — под ними
     * оказался бы системный чёрный вместо фона экрана, и это видно только пикселями.
     *
     * Вторая половина утверждения — «ширма стоит снаружи контейнера экранов» — ушла вместе
     * с ширмой. Она держала то, чего теперь нет, и оставлять её значило бы охранять пустоту.
     */
    @Test
    fun `приложение не прячет системные полосы`() {
        assertTrue(
            "systemBars()" !in mainActivity.readText(),
            "приложение трогает системные полосы напрямую — прятать их нельзя",
        )
    }

    /**
     * **Инсеты трогают отступы, а не фон.** Фон уходит под полосы всегда, контент отступает
     * по `safeDrawing`. Значит `Surface` с фоном стоит снаружи отступа: перенеси отступ
     * наружу — и приложение отступит вместе с фоном, а под полосой снова окажется системный
     * чёрный. Диффом одной строки это не видно.
     */
    @Test
    fun `the background runs under the bars, only the content steps away`() {
        val text = mafiaApp.readText()
        val surface = text.indexOf("Surface(")
        val padding = text.indexOf(".safeDrawingPadding()")

        assertTrue(surface >= 0, "фон приложения больше не рисуется `Surface` — под полосами неизвестно что")
        assertTrue(padding >= 0, "контент перестал отступать по инсетам — «Дальше» попадёт под системный жест")
        assertTrue(
            surface < padding,
            "фон оказался внутри отступа по инсетам: приложение отступит вместе с фоном, " +
                "и под полосой снова будет системный чёрный",
        )
    }

    /**
     * **Поверхность листа доходит до нижнего края экрана.**
     *
     * Довод тот же, что был у верхнего, пока доска подменяла экран: лист, отступивший вместе
     * с фоном, оставляет под собой полосу `ground`, а сразу над ней свою поверхность — шов.
     * Отступает по полосам системы **содержимое** листа, а не он сам.
     *
     * Верхний край листа теперь не край экрана: доска приезжает снизу и останавливается,
     * не дойдя доверху (`RisingSheet`). Поэтому `safeDrawingPadding` у неё больше нет вовсе —
     * сверху отступать не от чего, а снизу отступ адресный.
     */
    @Test
    fun `the board is a sheet, and its surface reaches the edge`() {
        val text = source("night/NightBoard.kt").readText()
        val painted = text.indexOf(".background(MaterialTheme.colorScheme.surfaceContainerHigh)")
        val padded = text.indexOf("calculateBottomPadding()")

        assertTrue(painted >= 0, "доска перестала быть листом — у неё больше нет своей поверхности")
        assertTrue(padded >= 0, "содержимое доски перестало отступать от жестовой полосы")
        assertTrue(
            painted < padded,
            "отступ оказался раньше фона: поверхность листа отступит вместе с контентом, " +
                "и под ней снова будет шов",
        )
        assertTrue(
            ".safeDrawingPadding()" !in text,
            "доска снова отступает по всем полосам: сверху ей отступать не от чего — " +
                "лист начинается ниже них, и второй отступ отодвинет содержимое дважды",
        )
    }

    /**
     * **Лист стоит вне общего отступа по инсетам, а экран под ним — внутри.**
     *
     * До правки исключением был весь экран: пока доска открыта, общий отступ снимался
     * со всего дерева, потому что доска подменяла экран целиком. Теперь она слой, и
     * исключение сузилось до неё самой — мастер под ней отступает всегда.
     *
     * Проверяется соседством в тексте: `RisingSheet` обязан стоять **после** закрытия
     * `Box` с общим отступом. Внутри него лист отступил бы дважды и перестал доходить
     * до нижнего края.
     */
    @Test
    fun `the rising sheet stands outside the shared inset padding`() {
        val text = mafiaApp.readText()
        val shared = text.indexOf("Box(modifier = Modifier.fillMaxSize().safeDrawingPadding())")
        val sheet = text.indexOf("RisingSheet(")

        assertTrue(shared >= 0, "общий отступ по инсетам исчез — экраны уедут под часы")
        assertTrue(sheet > shared, "лист стоит внутри общего отступа: он отступит дважды")
        assertTrue(
            "val sheetOpen" !in text && "val contentInsets" !in text,
            "исключение для доски осталось на всём дереве: она больше не подменяет экран, " +
                "и снимать отступ с мастера незачем",
        )
    }

    /**
     * Красить полосы нечем, и тема не должна делать вид, что умеет. Прозрачные значения
     * стоят там ради стартового окна — до первого кадра Compose сквозь полосы видно
     * `windowBackground`, то есть тот же `ground`.
     */
    @Test
    fun `the theme does not pretend it can paint the bars`() {
        val text = theme.readText()

        assertTrue(
            "<item name=\"android:statusBarColor\">@android:color/transparent</item>" in text,
            "тема снова красит полосу состояния — на API 35+ это значение игнорируется",
        )
        assertTrue(
            "<item name=\"android:navigationBarColor\">@android:color/transparent</item>" in text,
            "тема снова красит полосу навигации — на API 35+ это значение игнорируется",
        )
        assertTrue(
            "<item name=\"android:windowBackground\">@color/ground</item>" in text,
            "стартовое окно перестало стоять на `ground`, и первый кадр мигнёт чужим цветом",
        )
    }

    /**
     * **Режим навигации меняет доступную высоту, и приложение обязано это замерить, а не
     * предположить.** Нижний инсет — около 24 dp при жестах и около 48 dp при трёх кнопках;
     * разница крупнее первого шага уплотнения ([[the-system-bars#The navigation mode is measured, not assumed]]), то есть один и тот же телефон у двух
     * ведущих даёт два разных экрана.
     *
     * Здесь это сейчас правильно и вышло побочно: `NightScreen` меряет `BoxWithConstraints`
     * **внутри** отступа по `safeDrawing`, поэтому `maxHeight` уже без полос. Стоит кому-нибудь
     * заменить замер на высоту устройства — `LocalConfiguration.screenHeightDp`, `DisplayMetrics`, —
     * и стол на шестнадцать перестанет уплотняться ровно у тех ведущих, у кого три кнопки.
     * Ошибка тихая: на эмуляторе с жестами всё правильно.
     */
    @Test
    fun `the fit is measured after the insets, never assumed from the device`() {
        val text = nightScreen.readText()

        assertTrue("BoxWithConstraints(" in text, "мастер ночи перестал мерить себя")
        // Между замером и ритмом стоит ровно одно вычитание — строка «отменить
        // голосование», которая тоже занимает высоту (`NightRhythm.availableFor`). Проверяется
        // поэтому вся цепочка, а не одна её половина: замеренная высота обязана дойти
        // до `fit`, и дойти без подмены на что-либо, взятое у устройства.
        assertTrue(
            "NightRhythm.availableFor(maxHeight," in text,
            "решение «помещается ли стол» больше не берёт измеренную высоту `BoxWithConstraints`",
        )
        assertTrue(
            "NightRhythm.layout(available," in text,
            "высота, посчитанная от замера, больше не доезжает до лестницы уплотнения",
        )

        val assumed = listOf("LocalConfiguration", "screenHeightDp", "screenWidthDp", "DisplayMetrics", "WindowMetrics")
        val offenders = sources()
            .mapNotNull { file ->
                val touched = assumed.filter { it in file.readText() }
                if (touched.isEmpty()) null else "${file.name}: $touched"
            }

        assertEquals(
            emptyList(),
            offenders,
            "Появилось место, читающее размер устройства вместо измеренного. Высота устройства " +
                "не равна доступной высоте: полосы съедают 48 dp при жестах и 72 при трёх кнопках, " +
                "и разница между режимами крупнее первого шага уплотнения. Нарушители: $offenders",
        )
    }

    /**
     * Насколько глубоко в фигурных скобках стоит [index]. Считаются только скобки —
     * этого хватает, чтобы отличить «внутри контейнера экранов» от «снаружи», и это
     * устойчивее к переносам строк, чем поиск конкретной строки с модификатором.
     * Шаблоны строк `${...}` скобки уравновешивают и глубину не сдвигают.
     */
    private fun braceDepthAt(text: String, index: Int): Int {
        var depth = 0
        for (i in 0 until index) {
            when (text[i]) {
                '{' -> depth++
                '}' -> depth--
            }
        }
        return depth
    }

    private fun source(path: String) = File(MAIN, "kotlin/me/strlnkv/mafia/app/$path")

    private fun sources(): List<File> = File(MAIN, "kotlin")
        .walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .sortedBy { it.path }
        .toList()

    private companion object {
        const val MAIN = "src/main"
    }
}
