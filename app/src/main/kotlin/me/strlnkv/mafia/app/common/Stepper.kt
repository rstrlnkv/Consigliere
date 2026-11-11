package me.strlnkv.mafia.app.common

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
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Счётчик ±: состав ролей, порог фолов, длина речи.
 *
 * Жил в настройке стола — там его написали первым, — а зовут его теперь и настройки
 * ведущего. Ровно тот случай, ради которого заведено правило «общее живёт в общем»:
 * вторая копия счётчика разошлась бы с первой отступом или шириной знака, и увидеть это
 * можно было бы только положив два экрана рядом, чего не бывает.
 *

 * **Число меняется кадром.** На экране состава стола таких счётчиков шестнадцать подряд,
 * и держать их в движении дороже, чем прочитать цифру.
 *
 * @param step на сколько меняет одно нажатие. Единица для счёта ролей, десять для секунд:
 *   речь короче десяти секунд не отмеряют вслух ни в одном регламенте.
 */
@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, min: Int, max: Int, step: Int = 1) {
    // Промежуток не украшение: у контурных кнопок счёт стоял вплотную к их линиям
    // и двузначное число упиралось в «+» (соседние кнопки разносит вызывающий: [[buttons-and-shapes#The touch target is reserved outside the outline]]).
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
        run {
            val shown = value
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
