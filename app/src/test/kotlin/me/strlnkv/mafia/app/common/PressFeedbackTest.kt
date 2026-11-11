package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **У каждой цели касания есть ответ на нажатие — и приходит он в тот же кадр.**
 *
 * Ripple в этом приложении погашен целиком: волна живёт 200–300 мс, расцветает под пальцем
 * на такт позже и добавляет движущийся источник света там, где световой бюджет посчитан
 * (`MafiaIndication`). Взамен обещаны две вещи — щелчок и морф формы, — и обещание это
 * держится **не устройством, а привычкой**: `Modifier.clickable` приносит щелчок сам,
 * а морф каждый компонент пишет себе руками.
 *
 * Отсюда дефект, который нашёлся только на живом телефоне: плитка места берёт жест сырым
 * `pointerInput` (иначе долгое нажатие не отличить от обычного) — и потому не получала
 * **ни щелчка, ни морфа**. Самая частая цель партии: место трогают по нескольку раз
 * за каждый шаг ночи и за каждый круг дня.
 *
 * Реестр той же формы, что `ButtonRegistryTest`: не «не забывайте», а список, который
 * обязан сойтись.
 */
class PressFeedbackTest {

    private val root: File = run {
        AppSourceTree.root(ROOT)
    }

    private val sources: List<File> by lazy {
        assertTrue(root.isDirectory, "не найдены исходники $ROOT — тест смотрит в пустоту")
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    private fun codeOf(file: File): String = file.readText()
        .let { AppSourceTree.stripComments(it) }

    @Test
    fun `проверка видит настоящие исходники`() {
        val missing = setOf("SeatGrid.kt", "DealScreen.kt", "Buttons.kt", "ChoicePill.kt", "MainScreen.kt") -
            sources.map { it.name }.toSet()
        assertTrue(missing.isEmpty(), "среди исходников нет $missing — так не бывает")
    }

    /**
     * **Сырой жест — исключение, и оба случая названы.** `detectTapGestures` обходит
     * `Modifier.clickable`, а вместе с ним и щелчок, который тот приносит.
     *
     * Плитка места (`SeatGrid.kt`) берёт его затем, что долгое нажатие открывает пилюлю
     * роли, и отклик там дописан руками — проверяется ниже.
     *
     * Карточка раздачи (`DealScreen.kt`) — единственная цель приложения, которой отклик
     * не нужен вовсе: нажатие **показывает роль**, а отпускание её прячет. Подтверждение
     * попадания и есть содержание жеста, сильнее не бывает. Щелчок здесь был бы вдобавок
     * слышен за столом в тот момент, когда игрок смотрит свою роль, — то есть отклик,
     * который приложение даёт **не тому человеку**.
     */
    @Test
    fun `сырой детектор жеста живёт ровно в двух местах`() {
        val raw = sources.filter { "detectTapGestures(" in codeOf(it) }.map { it.name }.toSet()

        assertEquals(
            setOf("SeatGrid.kt", "DealScreen.kt"),
            raw,
            "сырой жест завели ещё где-то — вместе с ним потерялся щелчок: $raw",
        )
    }

    /** И карточка раздачи молчит намеренно: щелчок услышал бы стол, а не ведущий. */
    @Test
    fun `карточка раздачи отвечает показом роли, а не щелчком`() {
        val deal = codeOf(sources.single { it.name == "DealScreen.kt" })

        assertTrue("revealedSeat = seat.no" in deal, "нажатие перестало показывать роль")
        assertTrue(
            "performHapticFeedback" !in deal,
            "карточке раздачи завели щелчок — его слышно за столом в момент показа роли",
        )
    }

    /**
     * **Плитка места отвечает щелчком — и только им.**
     *
     * Щелчка не было вовсе: сырой жест не приносит `MafiaIndication`, и самая частая цель
     * партии отвечала молчанием. Направление называет отклик в одной строке с мгновенным
     * пикселем — «тактильный отклик и пиксель одновременны», — так что это не украшение.
     *
     * **Морфа у неё нет, и это проверяется здесь же.** Плитка не морфит
     * (таблица форм в [[2026-08-30-visual-system]]; причина — [[motion-spec#What is refused, and why]]):
     * движение краёв длиной 138 мс стоит ровно на том контроле, где направление потребовало
     * ноль. Правку «добавить морф как у клетки главного» я сделал и снял, прочитав таблицу форм;
     * проверка стоит, чтобы следующий не проделал тот же путь.
     */
    @Test
    fun `плитка места отвечает щелчком, но не морфом`() {
        val grid = codeOf(sources.single { it.name == "SeatGrid.kt" })

        assertTrue(
            "performHapticFeedback(HapticFeedbackType.ContextClick)" in grid,
            "плитка перестала щёлкать — самая частая цель партии снова отвечает молчанием",
        )
        assertTrue(
            "pressedRadius" !in grid && "PRESSED_RADIUS" !in grid,
            "плитке завели морф формы — плитка не морфит (таблица форм в [[2026-08-30-visual-system]]; причина — [[motion-spec#What is refused, and why]])",
        )
        // Второго пути к тому же нажатию нет: `clickable` рядом с `detectTapGestures` дал бы
        // два источника одного события, и разошлись бы они молча.
        assertTrue(
            "clickable(" !in grid,
            "рядом с сырым жестом завели `clickable` — это два пути к одному нажатию",
        )
    }

    /**
     * **Форма под пальцем меняется у каждого компонента со своей подложкой** — и меняется
     * кадром: движения в приложении нет (решение владельца, [[motion-spec#The state of it]]). Список ведётся руками:
     * «есть ли у компонента своя подложка» из текста файла не выводится, а соврать в списке
     * дороже, чем его вести. Тест сам проверяет, что каждый пункт ещё существует.
     *
     * Плитки места в списке нет намеренно — см. проверку выше и таблицу форм в [[2026-08-30-visual-system]].
     */
    @Test
    fun `каждый компонент со своей подложкой меняет форму под пальцем`() {
        val morphing = mapOf(
            "Buttons.kt" to "if (pressed) size.pressedRadius else size.restRadius",
            "ChoicePill.kt" to "if (pressed) PRESSED_RADIUS else HEIGHT / 2",
            "MainScreen.kt" to "if (pressed) MainMenu.CELL_PRESSED_RADIUS else MainMenu.SMALL_RADIUS",
        )
        for ((name, pick) in morphing) {
            val code = codeOf(sources.single { it.name == name })
            assertTrue(pick in code, "$name перестал менять радиус под пальцем")
            assertTrue(
                "animateDpAsState(" !in code,
                "$name снова доводит радиус движением — движение снято из приложения целиком",
            )
        }
    }

    /**
     * **Лесенка ступеней исполнена в числах, а не в словах** — и числа берутся из `MafiaButtonSize`
     * (`common/Buttons.kt`), а не из головы; сама лесенка — [[buttons-and-shapes#The button ladder]]. Замер на телефоне владельца
     * по пикселям: залитая M 56.1 dp, контурная M 56.1, клетка главного 95.8 при объявленных 96.
     *
     * Проверка стоит на самом перечислении: подпись ступени и её высота живут в одном месте,
     * и разъехаться им можно только правкой обоих полей сразу.
     */
    @Test
    fun `лесенка кнопок стоит на числах спеки`() {
        assertEquals(32.dp, MafiaButtonSize.XS.height)
        assertEquals(40.dp, MafiaButtonSize.S.height)
        assertEquals(56.dp, MafiaButtonSize.M.height)
        assertEquals(96.dp, MafiaButtonSize.L.height)

        // Ступени идут строго вверх и ни одна не совпадает с соседней: лесенка из двух
        // одинаковых ступеней — это одна ступень с двумя именами.
        val heights = MafiaButtonSize.entries.map { it.height }
        assertEquals(heights.sortedBy { it.value }, heights, "ступени перестали идти по возрастанию")
        assertEquals(heights.size, heights.toSet().size, "две ступени одной высоты: $heights")

        // Кегль растёт вместе с ростом, а поля — вместе с кеглем. Ступень, у которой
        // выросла высота и не вырос кегль, читалась бы пустой кнопкой.
        val fonts = MafiaButtonSize.entries.map { it.fontSize.value }
        assertEquals(fonts.sorted(), fonts, "кегль перестал идти за ростом ступени")
        val pads = MafiaButtonSize.entries.map { it.padding }
        assertEquals(pads.sortedBy { it.value }, pads, "поля перестали идти за ростом ступени")
    }

    /**
     * **Пара «покой → нажато» убавляет радиус, а не прибавляет.** Морф обрезкой умеет только
     * убавлять: подложка рисуется по самому «квадратному» радиусу, покой получается срезом.
     * Ступень, у которой нажатый радиус больше радиуса покоя, не нарисовалась бы вовсе —
     * и заметить это можно было бы только пальцем.
     */
    @Test
    fun `нажатый радиус меньше радиуса покоя на каждой ступени`() {
        for (size in MafiaButtonSize.entries) {
            assertTrue(
                size.pressedRadius < size.restRadius,
                "$size: нажатый радиус ${size.pressedRadius} не меньше покоя ${size.restRadius}",
            )
        }
    }

    private companion object {
        const val ROOT = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }
}
