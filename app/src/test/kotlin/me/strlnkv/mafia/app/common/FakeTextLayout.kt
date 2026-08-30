package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Замерщик текста для тестов раскладки: жадный перенос по словам, как у `Text`.
 *
 * Настоящий `TextMeasurer` в модульный тест не заходит — ему нужен шрифт и `Density`
 * с устройства. Подделка нужна не ради чисел: **проверяется не высота, а то, от чего она
 * зависит.** Утверждение «слот не меняет высоту между шагами» проверяемо любым замерщиком,
 * лишь бы он вёл себя как настоящий в главном: разный текст на одной ширине встаёт в разное
 * число рядов, а системный масштаб растит и ряд, и знак.
 *
 * Числа умолчаний сняты с реплики 34 sp в Golos Text: ряд — 40 dp (`NightRhythm.SlotRows`
 * меряет ровно это), знак — 20.6 dp (в §7 «Просыпается», 11 знаков, занимает 227 dp).
 * С ними «Просыпается Мафия» на нарисованных 312 dp встаёт в два ряда, а «Просыпается Дон» —
 * в один: тот самый разрыв в 38 dp, из-за которого сетка и ездила.
 */
class FakeTextLayout(
    val width: Dp,
    val fontScale: Float = 1f,
    rowHeight: Dp = 40.dp,
    charWidth: Dp = 20.6.dp,
) {
    /** Масштаб входит дважды и в разные стороны: ряд выше, знак шире — значит их влезает меньше. */
    private val row: Dp = rowHeight * fontScale
    private val char: Dp = charWidth * fontScale

    fun height(text: String): Dp = row * rows(text)

    /** Во сколько рядов встанет [text]: перенос жадный, слово целиком либо переезжает. */
    fun rows(text: String): Int {
        val perLine = (width / char).toInt().coerceAtLeast(1)
        var lines = 1
        var filled = 0
        text.split(' ').filter { it.isNotEmpty() }.forEach { word ->
            val withWord = if (filled == 0) word.length else filled + 1 + word.length
            if (withWord <= perLine || filled == 0) {
                filled = withWord
            } else {
                lines++
                filled = word.length
            }
        }
        return lines
    }
}
