package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Системные полосы, §7б. Проверяется исходный текст, а не поведение: всё, что тут написано,
 * видно только на живом телефоне и только в тёмной комнате — то есть нигде, где падает тест.
 *
 * Раздел стоит на одном утверждении: **покрасить полосы нельзя, можно убрать.**
 * `Window.statusBarColor` и `navigationBarColor` на API 35+ игнорируются, система рисует
 * полосы сама. Приложение рисует свой фон под ними, и «цвет полосы» получается сам собой,
 * потому что никакой полосы больше нет.
 *
 * Каждая проверка ниже закрывает строку, которую легко и незаметно потерять: она ничего
 * не ломает при удалении, приложение собирается и запускается, и шов возвращается молча.
 */
class SystemBarsTest {

    private val mainActivity = source("MainActivity.kt")
    private val mafiaApp = source("MafiaApp.kt")
    private val nightScreen = source("night/NightScreen.kt")
    private val theme = File(MAIN, "res/values/themes.xml")

    @Test
    fun `the test is actually looking at the sources`() {
        listOf(mainActivity, mafiaApp, nightScreen, theme).forEach {
            assertTrue(it.isFile, "не найден ${it.path} — тест смотрит в пустоту из ${System.getProperty("user.dir")}")
        }
    }

    /**
     * Полосы объявлены прозрачными обе. Одна прозрачная и одна нет — это тот же шов,
     * только с одного края.
     */
    @Test
    fun `both bars are declared transparent`() {
        val text = mainActivity.readText()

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
     * Половина всей починки, а выглядит мелочью. Пока контраст навязан — а по умолчанию
     * он навязан, — Android в трёхкнопочном режиме кладёт поверх нижней полосы собственный
     * полупрозрачный скрим, и полоса остаётся тёмной, **даже когда под ней честно нарисован
     * фон приложения**. Прозрачность без этой строки не работает, и увидеть это можно
     * только на телефоне с тремя кнопками.
     */
    @Test
    fun `the navigation bar contrast scrim is turned off`() {
        assertTrue(
            "isNavigationBarContrastEnforced = false" in mainActivity.readText(),
            "вернулся системный скрим над нижней полосой: она снова тёмная поверх нарисованного фона",
        )
    }

    /**
     * Светлые значки задаются явно, а не по умолчанию: часть оболочек наследует тёмные
     * значки от системной темы, и часы с батареей пропадают на `ground`. Часы остаются
     * намеренно — ведущий смотрит на них, чтобы понимать длину партии (§7б).
     */
    @Test
    fun `the clock and the battery are told to stay light`() {
        val text = mainActivity.readText()

        assertTrue("isAppearanceLightStatusBars = false" in text, "значки полосы состояния отданы системной теме")
        assertTrue("isAppearanceLightNavigationBars = false" in text, "значки полосы навигации отданы системной теме")
    }

    /**
     * Ширма полосы не прячет. `hide(systemBars())` соблазнителен — экран существует ради
     * того, чтобы ничего не показывать, — но скрытие полос это анимация на экране, у которого
     * весь смысл в нуле миллисекунд (§9). Ширма просто накрывает их своим чёрным, и для
     * этого она обязана лежать **снаружи** отступа по инсетам.
     */
    @Test
    fun `the shield covers the bars instead of hiding them`() {
        assertTrue(
            "systemBars()" !in mainActivity.readText(),
            "приложение трогает системные полосы напрямую — прятать их нельзя, ширма их накрывает",
        )

        val text = mafiaApp.readText()
        // Якорь — контейнер экранов, а не `when` внутри него: с §9б экраны переезжают
        // с одного на другой внутри `AnimatedContent`, и `when` смотрит уже на его аргумент.
        // Утверждение здесь про то, что ширма стоит **снаружи** этого контейнера, и от
        // переименования переменной оно не зависит.
        val screens = text.indexOf("AnimatedContent(")
        val shield = text.indexOf("Shield(", startIndex = screens)

        assertTrue(screens >= 0, "контейнера экранов больше нет — тест смотрит не туда")
        assertTrue(shield >= 0, "ширмы больше нет в дереве")
        assertTrue(
            braceDepthAt(text, shield) < braceDepthAt(text, screens),
            "ширма оказалась внутри контейнера экранов, а он отступает по инсетам — " +
                "под полосами останется не её чёрное, а то, что рисует экран под ней",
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
     * **Поверхность листа доходит до края экрана.** У доски есть своя ступень —
     * `surfaceContainerHigh`, — и если она начинается под полосой, у верхнего края встаёт шов:
     * под полосой `ground`, сразу под ней лист. Порядок в цепочке модификаторов и есть весь
     * фикс: фон, потом отступ. Переставь их местами — и лист отступит вместе с фоном.
     *
     * Полоса «роли открыты» встаёт **после** отступа. Растянуть её фоном до края нельзя:
     * янтарь на полосе состояния — это акцент на полосе, а туда акцент не идёт (§7б).
     */
    @Test
    fun `the board is a sheet, and its surface reaches the edge`() {
        val text = source("night/NightBoard.kt").readText()
        val painted = text.indexOf(".background(MaterialTheme.colorScheme.surfaceContainerHigh)")
        val padded = text.indexOf(".safeDrawingPadding()")
        val band = text.indexOf("RolesOpenBand()")

        assertTrue(painted >= 0, "доска перестала быть листом — у неё больше нет своей поверхности")
        assertTrue(padded >= 0, "содержимое доски перестало отступать по инсетам")
        assertTrue(
            painted < padded,
            "отступ по инсетам оказался раньше фона: поверхность листа отступит вместе " +
                "с контентом, и у верхнего края снова будет шов",
        )
        assertTrue(
            band > padded,
            "полоса «роли открыты» вышла из-под отступа: она либо уедет под часы, либо " +
                "станет янтарным фоном полосы состояния",
        )
    }

    /**
     * Общий отступ по инсетам с доски снимается, а не накладывается вторым: два отступа
     * подряд отодвинули бы её содержимое на два инсета, и это было бы видно — в отличие от
     * шва, который замечают не сразу.
     */
    @Test
    fun `the board is the one screen the shared inset padding steps aside for`() {
        val text = mafiaApp.readText()

        assertTrue(
            "val contentInsets = if (sheetOpen) Modifier else Modifier.safeDrawingPadding()" in text,
            "доска снова отступает общим отступом — её поверхность перестала доходить до края",
        )
        assertTrue(
            "val sheetOpen = appState.screen == Screen.Night && boardOpen" in text,
            "условие «лист открыт» изменилось — проверь, что доска по-прежнему единственный лист",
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
     * разница крупнее первого шага уплотнения (§7б), то есть один и тот же телефон у двух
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
