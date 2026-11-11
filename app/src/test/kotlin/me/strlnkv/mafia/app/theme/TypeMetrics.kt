package me.strlnkv.mafia.app.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isUnspecified
import java.awt.Font
import java.awt.font.FontRenderContext
import java.io.File
import me.strlnkv.mafia.app.AppSourceTree

/**
 * Замер по самим файлам шрифтов — `golos_text.ttf` и `ibm_plex_mono_*` из `res/font`, тем же
 * двум гарнитурам, которыми приложение и набрано.
 *
 * Нужен затем, что **оценка по средней ширине глифа врёт в обе стороны, и врёт молча.**
 * Слово «партий» в Golos при 11 sp по средней ширине выходит около 30 dp, а на самом деле
 * занимает 38.4 — то есть колонка, посчитанная по оценке, не помещает свой заголовок уже
 * на том масштабе, на котором её рисовали. Проверять раскладку числом, полученным
 * прикидкой, значит проверять прикидку.
 *
 * AWT считает по `hmtx` того же файла, что уезжает в APK, и на статических начертаниях
 * (IBM Plex Mono) совпадает с движком текста до третьего знака.
 *
 * **Масштаб шрифта входит в замер дважды и в разные стороны** (как и в `NightRhythm`):
 * кегль растёт — строка выше, знаки шире, и в ту же ширину их влезает меньше. Поэтому
 * [width] и [lineHeight] принимают масштаб, а не умножаются на него снаружи.
 */
object TypeMetrics {

    /**
     * Ширина [text] стилем [style] при системном масштабе [fontScale], в dp.
     *
     * Считается **сумма перьевых ширин** (`advance`), а не габарит нарисованного: колонка
     * держит следующий знак, а не чернила текущего.
     */
    fun width(text: String, style: TextStyle, fontScale: Float = 1f): Dp {
        val weight = style.fontWeight ?: FontWeight.Normal
        val size = style.fontSize.value * fontScale
        val font = awtFont(style, weight).deriveFont(size)
        val advance = font.getStringBounds(text, FRC).width
        return (advance * axisSlack(style, weight) + text.length * tracking(style, size, fontScale)).dp
    }

    /**
     * Трекинг ступени — часть её ширины, а не украшение. `label` набрана с +2 % ([[light-colour-and-type#The type scale]]), и на
     * подписи действия из тридцати знаков это восемь dp: та самая величина, на которой строка
     * либо влезает в 320 dp, либо нет.
     *
     * AWT про `letterSpacing` не знает вовсе — он живёт в стиле Compose, а не в файле шрифта, —
     * поэтому прибавляется здесь и **после каждого знака**, ровно как его кладёт Compose.
     */
    private fun tracking(style: TextStyle, size: Float, fontScale: Float): Double {
        val spacing = style.letterSpacing
        return when {
            spacing.isUnspecified || spacing.value == 0f -> 0.0
            spacing.type == TextUnitType.Em -> spacing.value.toDouble() * size
            // Единственная оставшаяся единица шкалы — sp, и системный масштаб растит её так же,
            // как кегль.
            else -> spacing.value.toDouble() * fontScale
        }
    }

    /**
     * Во сколько dp встанет одна строка стиля [style] при масштабе [fontScale].
     *
     * Не интерлиньяж: **строка занимает столько, сколько намерено**, и Golos Text просит
     * под выносные элементы больше, чем задано шкалой. `result` 44/46 занимает 52.8 dp,
     * `cue` 34/38 — 40.8; ровно эта разница однажды уже срезалась `clipToBounds` молча
     * ([[the-game-screens-on-any-phone#Nothing is clipped in silence]], `NightFitTest`). Интерлиньяж здесь — пол, а не ответ.
     */
    fun lineHeight(style: TextStyle, fontScale: Float = 1f): Dp {
        val weight = style.fontWeight ?: FontWeight.Normal
        val size = style.fontSize.value * fontScale
        val metrics = awtFont(style, weight).deriveFont(size).getLineMetrics(SAMPLE, FRC)
        return maxOf(style.lineHeight.value * fontScale, metrics.height).dp
    }

    /** Буква с выносными элементами вверх и вниз — строка полной высоты. */
    private const val SAMPLE = "Ару"

    /** Сглаживание включено с обеих сторон: без него AWT округляет ширины до целых пикселей. */
    private val FRC = FontRenderContext(null, true, true)

    /**
     * Golos Text — один переменный файл, и **AWT рисует его default instance, то есть 400**:
     * публичного способа выставить ось `wght` в Java нет. Начертания Plex Mono статические,
     * их эта поправка не касается вовсе.
     *
     * Насколько ось прибавляет к ширине, посчитано прямо по таблице `HVAR` этого файла —
     * по строкам, которые приложение и набирает:
     *
     * | строка | 500 | 600 |
     * |---|---:|---:|
     * | «игрок» | +0.17 % | +0.34 % |
     * | «партий» | +0.43 % | +0.84 % |
     * | «Мафия» | +0.90 % | +1.75 % |
     * | «Статистика» | +1.16 % | +2.08 % |
     * | «1234567890» | +1.55 % | +3.16 % |
     *
     * Цифры дороже букв — а цифры в Golos 500 в приложении есть: вторая строка кнопки
     * продолжения набрана `micro`. Поэтому поправка берётся по худшей строке и с запасом:
     * 2 % на 500 и 4 % на 600. **Запас идёт в ту сторону, где промах стоит воздуха, а не
     * срезанной строки**, и он же честно назван запасом — точное число даёт `TextMeasurer`
     * на самом устройстве, и именно им приложение и меряет.
     */
    private fun axisSlack(style: TextStyle, weight: FontWeight): Double = when {
        style.fontFamily != Golos -> 1.0
        weight.weight <= FontWeight.Normal.weight -> 1.0
        weight.weight <= FontWeight.Medium.weight -> 1.02
        weight.weight <= FontWeight.SemiBold.weight -> 1.04
        else -> error("вес ${weight.weight} не из объявленных ([[light-colour-and-type#One typeface for language and one for figures]]) — прибавка оси не посчитана")
    }

    /**
     * Файл под гарнитуру и вес. Идентификаторы `R.font.*` для связи не годятся: в юнит-тесте
     * это числа из сгенерированного `R`, и опираться на их различимость значило бы завязать
     * замер на устройство сборки. Связывают гарнитура и вес — то, что стоит в шкале.
     *
     * Вес при этом сверяется с объявленным в [GolosFonts] и [PlexMonoFonts]: стиль, просящий
     * начертание, которого в приложении нет, должен ронять проверку, а не молча мериться
     * ближайшим.
     */
    private fun awtFont(style: TextStyle, weight: FontWeight): Font {
        val family = requireNotNull(style.fontFamily) { "стиль без гарнитуры мерить нечем" }
        val declared = when (family) {
            Golos -> GolosFonts
            PlexMono -> PlexMonoFonts
            else -> error("гарнитура $family не из объявленных ([[light-colour-and-type#One typeface for language and one for figures]]) — файла под неё нет")
        }.map { it as ResourceFont }
        require(declared.any { it.weight == weight }) {
            "в гарнитуре нет начертания ${weight.weight}: объявлены ${declared.map { it.weight.weight }}"
        }

        val file = when {
            family == Golos -> "golos_text.ttf"
            weight.weight >= FontWeight.Medium.weight -> "ibm_plex_mono_medium.ttf"
            else -> "ibm_plex_mono_regular.ttf"
        }
        return cache.getOrPut(file) { Font.createFont(Font.TRUETYPE_FONT, File(FONT_DIR, file)) }
    }

    private val cache = mutableMapOf<String, Font>()

    /**
     * Каталог шрифтов ищется вверх от рабочего каталога — Gradle запускает тесты модуля
     * из `app/`, а путь отсчитывается от корня репозитория. Не нашли — остаётся заведомо
     * несуществующий путь, и падает первая же проверка, а не инициализатор поля.
     */
    private val FONT_DIR: File = run {
        AppSourceTree.root(PATH)
    }

    private const val PATH = "app/src/main/res/font"
}
