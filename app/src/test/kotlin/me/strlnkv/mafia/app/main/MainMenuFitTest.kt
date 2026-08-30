package me.strlnkv.mafia.app.main

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * Главное меню и высота, которой у телефона нет.
 *
 * Семь кнопок по 56 с промежутками по 12, заголовок и поля 48 — сумма считается здесь,
 * а не в экране, намеренно: **экран больше ничего не решает по числу, он прокручивается.**
 * Число нужно затем, чтобы сказать, был ли дефект настоящим и на каких телефонах, — и
 * чтобы правка «уменьшим отступ, и хватит» не прошла молча: она бы не хватила.
 *
 * Все числа сняты с самих файлов шрифтов ([TypeMetrics]), а не с оценки по средней ширине
 * знака. Разница здесь не косметическая: одна строка «Мафия» занимает 52.8 dp вместо
 * назначенных шкалой 46 — почти семь лишних dp только на заголовке.
 */
class MainMenuFitTest {

    // ── Замер ────────────────────────────────────────────────────────────────────

    /**
     * Строка `result` занимает больше, чем ей назначено интерлиньяжем: 44 sp в Golos Text
     * просят 52.8 dp под выносные элементы, а шкала обещает 46. Считать по шкале значит
     * недосчитать 6.8 dp на каждом экране с заголовком.
     */
    @Test
    fun `одна строка заголовка занимает 52,8 dp, а не назначенные 46`() {
        assertDp(52.8f, TypeMetrics.lineHeight(MafiaType.result), "«Мафия» 44 sp Golos 600")
        assertDp(19.2f, TypeMetrics.lineHeight(MainMenu.LABEL), "подпись кнопки 16 sp — замер больше интерлиньяжа")
        assertDp(14f, TypeMetrics.lineHeight(MafiaType.micro), "вторая строка 11 sp")
    }

    /** Самая длинная подпись меню — «Продолжить партию»; на узком телефоне запаса у неё 52 dp. */
    @Test
    fun `самая длинная подпись меряется, а не прикидывается`() {
        assertDp(167.8f, TypeMetrics.width(MainMenu.RESUME, MainMenu.LABEL), "«Продолжить партию» 16 sp Golos 600")
        assertDp(93.5f, TypeMetrics.width(MainMenu.STATS, MainMenu.LABEL), "«Статистика» 16 sp Golos 600")
        assertDp(224f, labelWidth(320.dp), "под подпись на 320 dp остаётся 224")
    }

    // ── Что не помещалось ────────────────────────────────────────────────────────

    /**
     * **320 × 480 — телефон, на котором пропадали две нижние кнопки.** Меню просит 660.8 dp
     * с кнопкой продолжения и 592.8 без неё; экрана с полосами системы остаётся 408.
     * Дефицит — 253 dp: столько не отдать ни отступами, ни кеглем, и «ужать и хватит»
     * здесь не работает.
     */
    @Test
    fun `на 320 dp меню не помещается ни с продолжением, ни без него`() {
        assertDp(660.8f, required(320.dp, resumable = true), "семь кнопок")
        assertDp(592.8f, required(320.dp, resumable = false), "шесть кнопок")

        val usable = 480.dp - STATUS_BAR - THREE_BUTTON_NAV
        assertDp(408f, usable, "экран за вычетом полос")
        assertTrue(required(320.dp, resumable = false) > usable, "шесть кнопок обязаны не помещаться")
        assertDp(184.8f, required(320.dp, resumable = false) - usable, "дефицит без продолжения")
    }

    /**
     * **И не только на 320.** Нарисованный телефон 360 × 640 с тремя кнопками навигации
     * теряет нижнюю кнопку тоже: 568 dp против 592.8. Дефект жил не на краю ассортимента.
     */
    @Test
    fun `нарисованный 360 x 640 с тремя кнопками теряет нижнюю кнопку`() {
        val usable = 640.dp - STATUS_BAR - THREE_BUTTON_NAV
        assertDp(568f, usable)
        assertTrue(required(360.dp, resumable = false) > usable, "шесть кнопок не помещаются и здесь")
        assertDp(24.8f, required(360.dp, resumable = false) - usable)
    }

    /**
     * Телефон владельца — 427.6 × 931.8 dp при системном масштабе 0.9 — меню помещает
     * с запасом 228 dp. Это и есть приёмка: правка не должна делать прокрутку там, где
     * её видно, и обязана оставить меню по центру.
     */
    @Test
    fun `на телефоне владельца меню помещается и остаётся по центру`() {
        val usable = 931.8.dp - STATUS_BAR - GESTURE_NAV
        val asked = required(427.6.dp, resumable = true, fontScale = 0.9f)

        assertDp(655.5f, asked, "семь кнопок при масштабе 0.9")
        assertTrue(asked < usable, "на этом телефоне прокрутки быть не должно")
        assertDp(228.3f, usable - asked, "запас")
    }

    // ── Монотонность ─────────────────────────────────────────────────────────────

    /**
     * Уже экран — меню не ниже. Проверка ловит «починку» подгонкой под одну ширину:
     * подпись, переехавшая в две строки, растит кнопку, а не исчезает.
     */
    @Test
    fun `уже экран — меню никогда не ниже`() {
        listOf(1f, 1.15f, 1.3f, 1.5f, 2f).forEach { scale ->
            var previous = 0.dp
            (480 downTo 280).forEach { width ->
                val asked = required(width.dp, resumable = true, fontScale = scale)
                assertTrue(
                    asked >= previous,
                    "на $width dp при масштабе $scale меню стало ниже, чем на ${width + 1}",
                )
                previous = asked
            }
        }
    }

    /** Крупнее системный шрифт — меню не ниже. Ни на одной ширине. */
    @Test
    fun `крупнее шрифт — меню никогда не ниже`() {
        listOf(320, 360, 393, 411, 480).forEach { width ->
            var previous = 0.dp
            var scale = 0.85f
            while (scale <= 2.0f) {
                val asked = required(width.dp, resumable = true, fontScale = scale)
                assertTrue(asked >= previous, "на $width dp масштаб $scale дал меню ниже предыдущего")
                previous = asked
                scale += 0.05f
            }
        }
    }

    /** Кнопка продолжения никогда не бесплатна: с ней меню строго выше. */
    @Test
    fun `кнопка продолжения всегда стоит высоты`() {
        listOf(320, 360, 427).forEach { width ->
            assertTrue(
                required(width.dp, resumable = true) > required(width.dp, resumable = false),
                "на $width dp продолжение ничего не стоило",
            )
        }
    }

    /**
     * Ровно тот масштаб, на котором «Продолжить партию» перестаёт быть одной строкой
     * на узком телефоне: 1.34 (замер даёт порог 1.3348). Ниже — одна строка и кнопка
     * 60.2 dp, выше — две и 86.2. Двадцать шесть лишних dp появляются от одного шага
     * настройки шрифта, и появляются они на экране, который и без них не помещался.
     *
     * Порог переехал с 1.31, когда подпись стала подписью **ступени** — 16 sp Golos 600
     * вместо `body` 17 sp: та же строка стала на 3.6 dp уже, и одного шага масштаба ей
     * теперь хватает дольше. Число здесь не цель, а замер: важно, что порог существует
     * и что за ним кнопка растёт, а не обрезается.
     */
    @Test
    fun `на 320 dp подпись переезжает в две строки на масштабе 1,34`() {
        assertEquals(1, rows(MainMenu.RESUME, MainMenu.LABEL, labelWidth(320.dp), 1.33f))
        assertEquals(2, rows(MainMenu.RESUME, MainMenu.LABEL, labelWidth(320.dp), 1.34f))

        assertDp(60.2f, buttonHeight(MainMenu.RESUME, SAMPLE_SUBTITLE, 320.dp, 1.33f))
        assertDp(86.2f, buttonHeight(MainMenu.RESUME, SAMPLE_SUBTITLE, 320.dp, 1.34f))
    }

    // ── Экран действительно прокручивается ───────────────────────────────────────

    /**
     * Числа выше говорят, что меню не помещается; то, что оно при этом **не теряется молча**,
     * стоит в самом экране. Проверяется исходный текст: на скриншоте одного телефона экран
     * без прокрутки выглядит ровно как экран с прокруткой.
     */
    @Test
    fun `экран прокручивается, а не обрезает меню`() {
        val source = mainScreen.readText()

        assertTrue("verticalScroll" in source, "прокрутка из главного экрана пропала — кнопки снова уедут молча")
        assertTrue(
            "heightIn(min = viewport)" in source,
            "меню перестало держать высоту окна — центрирование, ради которого экран и нарисован, ушло",
        )
    }

    /**
     * Список подписей в [MainMenu] обязан оставаться тем же списком, что рисует экран:
     * по нему считается высота, и кнопка, заведённая мимо него, вернула бы тот же дефект
     * в тишине.
     */
    @Test
    fun `список подписей совпадает с числом кнопок в экране`() {
        val source = mainScreen.readText()
        val drawn = Regex("MainMenuButton\\(").findAll(source).count() - 1 // минус объявление самой кнопки

        assertEquals(MainMenu.TITLES.size + 1, drawn, "кнопок в экране не столько, сколько в MainMenu")
        MainMenu.TITLES.forEach { title ->
            assertTrue("\"$title\"" in source || "MainMenu." in source, "подпись «$title» экрану неизвестна")
        }
    }

    // ── Арифметика ритма ─────────────────────────────────────────────────────────

    /**
     * Высота меню при ширине [width] и системном масштабе [fontScale].
     *
     * Считается здесь, а не в приложении, потому что приложению это число больше не нужно:
     * оно прокручивается при любом. Проверке нужно — чтобы говорить о дефекте числом.
     */
    private fun required(width: Dp, resumable: Boolean, fontScale: Float = 1f): Dp {
        val titles = if (resumable) listOf(MainMenu.RESUME) + MainMenu.TITLES else MainMenu.TITLES
        val buttons = titles.mapIndexed { index, title ->
            val subtitle = if (resumable && index == 0) SAMPLE_SUBTITLE else null
            buttonHeight(title, subtitle, width, fontScale)
        }
        return MainMenu.VERTICAL_PAD * 2 +
            TypeMetrics.lineHeight(MafiaType.result, fontScale) +
            MainMenu.TITLE_GAP +
            buttons.fold(0.dp) { sum, height -> sum + height } +
            MainMenu.GAP * (buttons.size - 1)
    }

    /** Высота одной кнопки: тап-цель 56 — пол, а не ответ; текст растит её выше. */
    private fun buttonHeight(title: String, subtitle: String?, width: Dp, fontScale: Float): Dp {
        val available = labelWidth(width)
        val titleRows = rows(title, MainMenu.LABEL, available, fontScale)
        val subtitleRows = subtitle?.let { rows(it, MafiaType.micro, available, fontScale) } ?: 0
        val text = TypeMetrics.lineHeight(MainMenu.LABEL, fontScale) * titleRows +
            TypeMetrics.lineHeight(MafiaType.micro, fontScale) * subtitleRows
        return maxOf(MainMenu.BUTTON_MIN, text + MainMenu.BUTTON_PAD_V * 2)
    }

    /** Сколько остаётся подписи: поля экрана с двух сторон и поля кнопки с двух сторон. */
    private fun labelWidth(screen: Dp): Dp =
        screen - MainMenu.SIDE_PAD * 2 - MainMenu.BUTTON_PAD_H * 2

    /**
     * Во сколько строк встанет [text]. Перенос жадный и по словам — тот же, что у `Text`;
     * слово, которое само не влезает в строку, рвётся, а не пропадает.
     */
    private fun rows(text: String, style: TextStyle, available: Dp, fontScale: Float): Int {
        var rows = 1
        var line = ""
        text.split(' ').filter { it.isNotEmpty() }.forEach { word ->
            val candidate = if (line.isEmpty()) word else "$line $word"
            when {
                TypeMetrics.width(candidate, style, fontScale) <= available -> line = candidate
                else -> {
                    if (line.isNotEmpty()) rows++
                    line = word
                    var alone = TypeMetrics.width(word, style, fontScale)
                    while (alone > available) {
                        rows++
                        alone -= available
                    }
                }
            }
        }
        return rows
    }

    /** Вторая строка кнопки продолжения — с цифрами: они в Golos самые широкие знаки. */
    private val SAMPLE_SUBTITLE = "30 августа, 21:40 · игроков: 10"

    /** Полосы системы: статус около 24, жесты около 24, три кнопки около 48 (§7б). */
    private val STATUS_BAR = 24.dp
    private val GESTURE_NAV = 24.dp
    private val THREE_BUTTON_NAV = 48.dp

    private fun assertDp(expected: Float, actual: Dp, hint: String = "") {
        assertTrue(
            abs(actual.value - expected) < 0.5f,
            "ожидалось $expected dp, получено ${actual.value} dp $hint",
        )
    }

    private val mainScreen: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, PATH).isFile) {
            dir = dir.parentFile
        }
        File(dir ?: File("."), PATH).also {
            assertTrue(it.isFile, "не найден $PATH — проверка смотрит в пустоту")
        }
    }

    private companion object {
        const val PATH = "app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt"
    }
}
