package me.strlnkv.mafia.app.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.motionSpec

/**
 * Счётчик ±: состав ролей, порог фолов, длина речи.
 *
 * Жил в настройке стола — там его написали первым, — а зовут его теперь и настройки
 * ведущего. Ровно тот случай, ради которого заведено правило «общее живёт в общем»:
 * вторая копия счётчика разошлась бы с первой отступом или шириной знака, и увидеть это
 * можно было бы только положив два экрана рядом, чего не бывает.
 *
 * **Число приезжает с той стороны, с которой его прибавили.** Меняется оно от нажатия
 * соседней кнопки, и мгновенная подмена цифры ничем не отличалась от подмены её же
 * промахом по чужому счётчику: на экране состава стола таких счётчиков шестнадцать
 * подряд, и глаз ловит только «что-то моргнуло», а не «стало на одного больше».
 *
 * Сдвиг на восемь dp и двести миллисекунд — этого хватает, чтобы направление читалось,
 * и мало, чтобы ведущий, жмущий «+» подряд пять раз, начал ждать анимацию: следующая
 * начинается с того места, где застала предыдущую.
 *
 * @param step на сколько меняет одно нажатие. Единица для счёта ролей, десять для секунд:
 *   речь короче десяти секунд не отмеряют вслух ни в одном регламенте.
 */
@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, min: Int, max: Int, step: Int = 1) {
    // Промежуток не украшение: у контурных кнопок счёт стоял вплотную к их линиям
    // и двузначное число упиралось в «+» (§4 разносит соседние ± и по этой причине тоже).
    // Спеки берутся здесь, а не внутри `transitionSpec`: тот блок не композиция, и
    // `motionSpec` — единственная дверь, через которую движение попадает на экран
    // (`ReduceMotion`), — зовётся только из композиции.
    val slide = motionSpec<IntOffset>(MafiaSpring.DEFAULT_EFFECTS)
    val fade = motionSpec<Float>(MafiaSpring.DEFAULT_EFFECTS)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(STEP_GAP),
    ) {
        MafiaOutlinedButton(
            text = "−",
            onClick = { if (value > min) onChange((value - step).coerceAtLeast(min)) },
            enabled = value > min,
            size = MafiaButtonSize.XS,
            modifier = Modifier.width(STEP_SIGN),
        )
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                val up = targetState > initialState
                val enter = slideInVertically(slide) { h ->
                    if (up) h / COUNT_SLIDE else -h / COUNT_SLIDE
                } + fadeIn(fade)
                val exit = slideOutVertically(slide) { h ->
                    if (up) -h / COUNT_SLIDE else h / COUNT_SLIDE
                } + fadeOut(fade)
                enter togetherWith exit
            },
            label = "счёт",
        ) { shown ->
            Text(
                text = shown.toString(),
                style = MafiaType.count,
                color = LocalMafiaColors.current.text,
                modifier = Modifier.widthIn(min = 28.dp),
            )
        }
        MafiaOutlinedButton(
            text = "+",
            onClick = { if (value < max) onChange((value + step).coerceAtMost(max)) },
            enabled = value < max,
            size = MafiaButtonSize.XS,
            modifier = Modifier.width(STEP_SIGN),
        )
    }
}


/** Промежуток между счётом и знаками счётчика. */
private val STEP_GAP = 8.dp

/**
 * Ширина знака счётчика — **задана явно, и это не косметика**.
 *
 * `«−»` в ступени XS просит 31.9 dp вместе с полями, а `ButtonDefaults.MinWidth` у Material
 * равен 58: без явной ширины круглый знак выезжал бы в овал почти вдвое шире рисунка, и оба
 * знака вместе с числом отбирали бы у названия роли 60 dp. Рассадка лечит это тем же способом
 * (`SeatingScreen`, ▲▼ шириной 32).
 *
 * Число — высота самой ступени: знак счётчика квадратный, и радиус покоя XS (16) делает
 * из него круг макета. Второй величины здесь нет намеренно — она разошлась бы с высотой молча.
 */
private val STEP_SIGN = MafiaButtonSize.XS.height

/**
 * Доля высоты числа, на которую оно приезжает и уезжает.
 *
 * Треть, а не рост целиком: цифра, улетающая на свою высоту, читается как строка, ушедшая
 * из списка, — а она не уходит, она меняется. Короткий ход говорит «то же место, другое
 * число», длинный говорил бы «другое место».
 */
private const val COUNT_SLIDE = 3
