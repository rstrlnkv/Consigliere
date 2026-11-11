package me.strlnkv.mafia.app.night

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.RibbonTitleStyle
import me.strlnkv.mafia.app.common.mafiaButtonTextStyle
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * **Почему «Вслух» едет вместе со списком, а не стоит над ним.**
 *
 * Шапка разбора выглядит закреплённой — три-четыре строки и две линейки, — но закреплённым
 * слотом не является ни одна из них: заголовок набран 44 sp и переносится, фраза растёт
 * с числом погибших, а системный масштаб растит всё это разом. Числа сняты по самим файлам
 * шрифтов ([TypeMetrics]), тем же двум гарнитурам, которыми набрано приложение.
 *
 * Мерится **самая длинная строка, какую слот может показать**, а не та, что попалась
 * в макете: ровно на этой подмене недавно ошиблась прежняя редакция слота ([[the-game-screens-on-any-phone#A pinned slot reserves the most it will ever show]]), померив «Кого проверяет?» вместо
 * «Действий этой ночью нет».
 *
 * Экран приёмки — 320 dp, поля 24 с обеих сторон. Масштабы 1.0 и 1.5 — края шкалы.
 *
 * **На 1.5 числа тут — верхняя граница, а не ответ.** С Android 14 `sp → dp` идёт через
 * `FontScaleConverter` и пропорцией быть перестало: 20 sp при масштабе 1.5 занимает меньше,
 * чем 30. Замер множит на масштаб честно и потому завышает — **в ту сторону, где промах стоит
 * воздуха, а не срезанной строки**. Приёмка на эмуляторе 320 × 569 при 1.5 дала шапке 341 dp
 * против 302 dp видимой части: вывод тот же, запас — в пользу прокрутки.
 */
class NightSummaryFitTest {

    private val room = 320.dp - SIDE_PAD * 2

    /**
     * Поля сверху и снизу, отступ до кнопок и сами кнопки.
     *
     * Полосы «роли открыты» в этой сумме больше нет: её убрали из приложения решением
     * владельца, и разбор получил обратно двадцать точек.
     */
    private val chrome = SIDE_PAD + 16.dp + 56.dp + SIDE_PAD

    /** Отступы и линейки шапки, все до единого. Числа те же, что в `NightSummaryScreen`. */
    private val gaps = 8.dp + 8.dp + 20.dp + 1.dp + 16.dp + 9.dp + 8.dp + 18.dp + 1.dp + 14.dp + 10.dp

    /**
     * The header's own words, read from `values-ru/` rather than a hand-typed copy
     * (Task 19, Stage 3, part C, tester's finding 5): lengthening any of the four words below
     * now lengthens the measurement too, exactly as it would on the phone. `.uppercase()` gives
     * the caps the same way `NightSummaryScreen`'s `Caps` does.
     */
    private val titleTemplate = AppSourceTree.russianString("night_summary_title_template")
    private val aloudCaption = AppSourceTree.russianString("night_summary_aloud_caption")
    private val aloudEnd = AppSourceTree.russianString("night_summary_aloud_end")
    private val privateCaption = AppSourceTree.russianString("night_summary_private_caption")

    /**
     * Во сколько dp встанет строка [text] стилем [style]: замер по ширине, перенос по
     * доступной ширине, высота — по числу рядов. Перенос считается по слову целиком,
     * то есть в пользу большего числа рядов — запас идёт в ту сторону, где промах стоит
     * воздуха, а не срезанной строки.
     */
    private fun block(text: String, style: TextStyle, scale: Float): Dp {
        val rows = ceil(TypeMetrics.width(text, style, scale).value / room.value).toInt().coerceAtLeast(1)
        return (rows * TypeMetrics.lineHeight(style, scale).value).dp
    }

    /** Самый длинный заголовок, какой экран может показать. */
    private val headlines = listOf("Эта ночь прошла тихо", "Погибла Александра", "Погибли десятеро")

    private fun header(phrase: String, scale: Float): Dp {
        val head = headlines.maxOf { block(it, MafiaType.result, scale).value }
        return (
            block(titleTemplate.format(12).uppercase(), RibbonTitleStyle, scale).value +
                head +
                block("погибших 10 · живых 10", MafiaType.note, scale).value +
                block(aloudCaption.uppercase(), RibbonTitleStyle, scale).value +
                block(phrase, MafiaType.question, scale).value +
                block(aloudEnd, MafiaType.label, scale).value +
                block(privateCaption.uppercase(), RibbonTitleStyle, scale).value +
                gaps.value
            ).dp
    }

    /** Фраза на одну смерть — самый короткий из настоящих случаев. */
    private val one = "Ночью город потерял Лену."

    /** Фраза на пятерых. Пять смертей за ночь — редкость, но не выдумка: стреляют трое. */
    private val five = "Ночью город потерял Лену, Глеба, Кирилла, Александру и Eve."

    @Test
    fun `шапка разбора на 320 dp — числа, а не прикидка`() {
        assertDp(349.6f, header(one, 1f), "масштаб 1.0, одна смерть")
        assertDp(375.6f, header(five, 1f), "масштаб 1.0, пятеро")
        assertDp(547.1f, header(one, 1.5f), "масштаб 1.5, одна смерть")
        assertDp(625.1f, header(five, 1.5f), "масштаб 1.5, пятеро")
    }

    /**
     * **Находка, ради которой тест и написан.** На 320 × 568 при системном масштабе 1.5
     * одна только шапка выше всего экрана. Закреплённой шапкой это означало бы «Дальше»,
     * вытолкнутую за нижний край: ведущий дочитал ночь и упёрся в экран без выхода.
     *
     * Разбор в списке `ScaledGameScreen` стоит (`NIGHT_SUMMARY`), и переключатель «Не масштабировать
     * игровые экраны» сводит его к масштабу 1.0, — но при выключенном переключателе он идёт
     * на системном масштабе, так что состояние это достижимое, а не теоретическое.
     *
     * Поэтому шапка едет вместе со списком. Тест держит не вёрстку, а причину: пока это
     * неравенство верно, закреплять её нельзя.
     */
    @Test
    fun `на низком экране при крупном шрифте шапка не помещается вовсе`() {
        val screen = 568.dp

        assertTrue(
            header(one, 1f) + chrome < screen,
            "на масштабе 1.0 шапка обязана помещаться: ${header(one, 1f)} + $chrome",
        )
        assertTrue(
            header(one, 1.5f) + chrome > screen,
            "если шапка на 1.5 вдруг стала помещаться — перечитай, зачем она в прокрутке: " +
                "${header(one, 1.5f)} + $chrome",
        )
    }

    /**
     * Фраза «Вслух» — единственная часть шапки, которая растёт от данных, а не от масштаба.
     * Проверка против замера, потерявшего хвост: пятеро обязаны просить больше, чем один.
     */
    @Test
    fun `фраза на пятерых просит больше места, чем на одном`() {
        for (scale in listOf(1f, 1.15f, 1.3f, 1.5f)) {
            assertTrue(
                header(five, scale) > header(one, scale),
                "на $scale пятеро уместились в то же, что и один, — замер потерял хвост фразы",
            )
        }
    }

    private fun assertDp(expected: Float, actual: Dp, what: String) {
        assertTrue(
            abs(actual.value - expected) < 0.5f,
            "$what: ожидалось $expected dp, вышло ${actual.value} dp",
        )
    }

    /**
     * **Почему подпись отката стала стрелкой.**
     *
     * Проверка считает то, на что жаловался владелец: «отменить сведение» не помещалось.
     * Половина ряда на 320 dp — это (272 − 12) / 2 = 130 dp, минус поля ступени. Подпись
     * не встаёт туда уже при масштабе 1.0, а `maxLines = 1` резала её молча.
     *
     * Если проверка однажды упадёт — значит подпись стала помещаться, и стрелку можно
     * пересматривать. Пока падает не она, а подпись.
     */
    @Test
    fun `«отменить сведение» не помещалось в половину ряда`() {
        val подпись = TypeMetrics.width("отменить сведение", mafiaButtonTextStyle(MafiaButtonSize.S, filled = false), 1f)
        val половина = (272.dp - 12.dp) / 2 - 16.dp * 2

        assertTrue(
            подпись > половина,
            "подпись $подпись встала в $половина — довод за стрелку пропал, кнопку можно вернуть",
        )
    }

    /**
     * Стрелка обязана быть названа словами: TalkBack прочитает «←» как «стрелка влево»
     * или промолчит вовсе, и ведущий, идущий по экрану на слух, откатит ночь вслепую.
     */
    @Test
    fun `стрелка отката названа словами`() {
        val screen = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/night/NightSummaryScreen.kt")
            .readText()

        assertTrue("BottomRow(" in screen, "разбор собрал свой нижний ряд вместо общего")
        // Task 19, Stage 3, part C: the caption moved to a resource — the source now calls
        // `words.summaryCancelLabel`, and the word itself is checked against the resource.
        assertTrue(
            "backLabel = words.summaryCancelLabel" in screen,
            "стрелка отката осталась без имени для TalkBack",
        )
        // Task 19, Stage 3, part C, tester's finding 10: the earlier pin on the Russian word
        // itself broke on every legal rewording; TalkBack only needs a name that is not empty.
        assertTrue(
            AppSourceTree.russianString("night_summary_cancel_label").isNotBlank(),
            "the back arrow lost its name for TalkBack entirely",
        )
    }

    private companion object {
        val SIDE_PAD = 24.dp
    }
}
