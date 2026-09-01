package me.strlnkv.mafia.app.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import me.strlnkv.mafia.app.theme.MafiaMotionSteps
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.motionSpec

/**
 * Въезд списка — **один раз при открытии экрана**, а не при каждом появлении строки.
 *
 * **Дефект, ради которого заведён этот тип.** Лестница жила внутри строки: строка сама
 * ждала свою задержку и сама проявлялась. В `Column` это работает, в `LazyColumn` — нет:
 * список уничтожает композицию ушедшей за экран строки и собирает её заново при возврате.
 * Значит каждая строка играла въезд **столько раз, сколько раз её пролистали**, а строки,
 * которых при открытии на экране не было, играли его при первом же появлении — уже посреди
 * прокрутки. Владелец описал это точно: «текст появляется не весь; при прокрутке вниз
 * анимация у текста, который был за экраном, при прокрутке вверх её нет, и текст просто
 * начинает рендериться повторно с самого начала».
 *
 * Хуже того, задержка пряталa текст: строка с индексом восемь и дальше ждала 320 мс, и на
 * быстрой прокрутке ведущий видел пустое место там, где уже должно стоять имя.
 *
 * **Правило теперь одно: лестница принадлежит экрану, а не строке.** Она играет, пока экран
 * только открылся, и молчит потом — прокрутка не движение списка, а движение взгляда по нему.
 *
 * Заводится над списком ([rememberListEntrance]) и передаётся в каждую строку.
 */
@Stable
class ListEntrance internal constructor() {

    /**
     * Отыграла ли лестница. После этого строки появляются мгновенно — и те, что вернулись
     * из-за края, и те, что пришли из глубины списка.
     */
    var settled: Boolean by mutableStateOf(false)
        internal set
}

/**
 * Завести лестницу для одного открытия экрана.
 *
 * Окно жизни — [ENTRANCE_MS]: столько же, сколько сама лестница и просит (потолок задержки
 * плюс ход пружины). Держать его дольше значило бы ловить в лестницу строки, до которых
 * ведущий долистал сам; держать короче — обрывать её на середине.
 */
@Composable
fun rememberListEntrance(): ListEntrance {
    val entrance = remember { ListEntrance() }
    LaunchedEffect(entrance) {
        delay(ENTRANCE_MS.toLong())
        entrance.settled = true
    }
    return entrance
}

/**
 * Строка списка въезжает вместе с соседями — **если экран только что открылся**.
 *
 * Приём взят у разбора ночи, где он появился первым: приложение — это шесть списков, и все
 * шесть до сих пор возникали разом, как перерисованный кадр. Разом появляется картинка;
 * список появляется сверху вниз.
 *
 * **Шаг — тот же [MafiaMotionSteps.DEBRIEF_STEP_MS], что у секций разбора.** Второе число
 * рядом с первым разошлось бы молча: списки никогда не стоят на одном экране, и сравнить
 * их ведущий может только по памяти, то есть никак.
 *
 * **Решение играть или нет принимается один раз, при первой композиции строки.** Строка,
 * собранная заново после прокрутки, спрашивает у лестницы, и та уже отыграла — значит
 * содержимое встаёт сразу, без хода и без задержки.
 *
 * @param index место строки в списке. Им и только им считается задержка.
 */
@Composable
fun EnteringRow(index: Int, entrance: ListEntrance, content: @Composable () -> Unit) {
    // `remember` без ключа: ответ на «играть ли» даётся один раз за жизнь этой композиции.
    // Пересобранная после прокрутки строка спросит заново — и получит «нет», потому что
    // лестница к тому времени отыграла.
    val plays = remember { !entrance.settled }
    var visible by remember { mutableStateOf(!plays) }

    LaunchedEffect(Unit) {
        if (!plays) return@LaunchedEffect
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
        // **Столбец, а не голое `content()`.** Содержимое `AnimatedVisibility` живёт
        // в `Box`, и два ребёнка в нём не встают друг под другом, а накладываются.
        // Строка списка с разделителем внутри — а так её и зовут все четыре экрана —
        // клала разделитель на **верх** самой строки: под шапкой клуба появлялась
        // лишняя линейка, а под последней строкой её не было вовсе. Разделителей
        // выходило столько же, сколько ждёшь, и стояли они на глаз между строками,
        // поэтому подмену было видно только по краям списка.
        Column { content() }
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
 *
 * Он же и предел лестницы по индексу: строка девятая и дальше ждёт ровно столько же,
 * сколько восьмая. Без потолка список в двадцать четыре места въезжал бы почти секунду,
 * и хвост появлялся бы после того, как голову начали читать.
 */
private const val LAST = MafiaMotionSteps.DEBRIEF_STEP_MS * 8

/**
 * Сколько живёт лестница одного открытия: потолок задержки плюс ход пружины.
 *
 * Двести миллисекунд на пружину — не замер, а верхняя оценка `DEFAULT_EFFECTS` на коротком
 * ходу; ошибка в ту или иную сторону здесь стоит одной строки, которая въедет или не въедет,
 * а не сломанного экрана.
 */
private const val ENTRANCE_MS = LAST + 200
