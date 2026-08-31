package me.strlnkv.mafia.app.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import me.strlnkv.mafia.app.theme.MafiaMotionSteps
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.motionSpec

/**
 * Строка списка **въезжает по очереди с соседями**.
 *
 * Приём взят у разбора ночи, где он появился первым, и вынесен сюда целиком: приложение —
 * это шесть списков (клуб, роли, архив, статистика, состав стола, журнал ночи), и все шесть
 * до сих пор возникали разом, как перерисованный кадр. Разом появляется картинка; список
 * появляется сверху вниз, и эта разница — половина того, что отличает живой экран от
 * подставленного.
 *
 * **Шаг — тот же [MafiaMotionSteps.DEBRIEF_STEP_MS], что у секций разбора.** Второе число
 * рядом с первым разошлось бы молча: списки никогда не стоят на одном экране, и сравнить
 * их ведущий может только по памяти, то есть никак.
 *
 * **Задержка ограничена [LAST].** Без потолка список в двадцать четыре места въезжал бы
 * почти секунду, и последние строки появлялись бы уже после того, как ведущий начал читать
 * первые. Потолок делает лестницу видимой у головы списка и мгновенной у хвоста — как
 * и должно быть: хвост всё равно за экраном.
 *
 * **Появление одноразовое.** Ключ — `Unit`, и это намеренно: строка въезжает, когда список
 * открыли, а не когда её переставили или переименовали. Проезд на каждой правке имени
 * превратил бы ввод рассадки в мигание.
 *
 * @param index место строки в списке. Им и только им считается задержка.
 */
@Composable
fun EnteringRow(index: Int, content: @Composable () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(enterDelayMs(index).toLong())
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        // Прозрачность эффектной, подъём пространственной — как у секций разбора: строка
        // приезжает, а приезд с массой оседает. Одна пружина на оба ставила строку
        // как вкопанную: движение было, а приезда не читалось.
        enter = fadeIn(motionSpec(MafiaSpring.DEFAULT_EFFECTS)) +
            slideInVertically(motionSpec(MafiaSpring.DEFAULT_SPATIAL)) { it / MafiaMotionSteps.DEBRIEF_RISE },
    ) {
        content()
    }
}

/**
 * Задержка строки [index] в миллисекундах — считается здесь, чтобы её можно было проверить
 * числом, а не глазом.
 */
fun enterDelayMs(index: Int): Int =
    (index * MafiaMotionSteps.DEBRIEF_STEP_MS).coerceAtMost(LAST)

/**
 * Потолок задержки. Восемь шагов по 40 мс — 320: столько же, сколько едет сама пружина,
 * и ровно столько, сколько занимает взгляд, переходящий с головы списка к середине.
 */
private const val LAST = MafiaMotionSteps.DEBRIEF_STEP_MS * 8
