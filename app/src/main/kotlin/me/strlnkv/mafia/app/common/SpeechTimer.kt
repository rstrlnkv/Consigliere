package me.strlnkv.mafia.app.common

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Минута речи — числом на экране дня.
 *
 * **Не круг речей, а часы.** Очередь говорящих приложение не ведёт: ведущий и так знает,
 * кто следующий, а список, который надо вести пальцем, стоил бы дороже того, что он экономит
 * (решение владельца). Часы же он вести не может — и это единственное, чего минута требует.
 *
 * Стоит в строке дня, справа от её номера: строка уже есть, и часы не отнимают у сетки мест
 * ни одного dp. Сетка на этом экране дороже всего остального ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]).
 *
 * Одно касание — пуск и остановка, долгое — сброс к полной минуте. Второй кнопки нет: рука
 * ведущего в этот момент занята столом, а не телефоном.
 */
@Composable
fun SpeechTimer(seconds: Int, modifier: Modifier = Modifier) {
    if (seconds <= 0) return
    val colors = LocalMafiaColors.current
    var left by remember(seconds) { mutableIntStateOf(seconds) }
    var running by remember(seconds) { mutableStateOf(false) }
    val gong = rememberGong()
    val haptics = LocalHapticFeedback.current
    val words = speechTimerWords()
    // Последние десять секунд — цвет цифр уходит в янтарь за один кадр, без перехода, на десятой
    // короткая отдача ([[motion-spec#How motion is chosen]], правило 4). No ring or bar here on purpose: continuous motion
    // in darkness would pull attention away from the digits, the colour and the gong that
    // already carry the state.
    val ink = when {
        left == 0 -> colors.text
        running && left <= WARN_AT -> colors.warn
        else -> colors.textDim
    }
    LaunchedEffect(running, seconds) {
        while (running && left > 0) {
            delay(1000)
            left -= 1
            if (left == WARN_AT) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            if (left == 0) {
                running = false
                gong()
            }
        }
    }

    Box(
        modifier = modifier
            .widthIn(min = TIMER_MIN_WIDTH)
            .heightIn(min = MafiaButtonSize.TOUCH)
            .background(if (running) colors.raised else colors.ground, TIMER_SHAPE)
            .clickable(
                onClick = { if (left == 0) left = seconds else running = !running },
                onClickLabel = if (running) words.stop else words.start,
            )
            .padding(horizontal = 10.dp)
            .semantics { contentDescription = speechTimerAloud(left, words) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = speechTimerLine(left),
            // Табличные цифры: строка стоит вплотную к краю и не имеет права дёргаться,
            // пока число меняется каждую секунду.
            style = MafiaType.micro.copy(fontFeatureSettings = "tnum"),
            color = ink,
            textAlign = TextAlign.Center,
        )
    }
}

/** Часы словами: «1:00», «0:07». Секунды всегда двумя знаками — иначе строка прыгает. */
internal fun speechTimerLine(left: Int): String = "${left / 60}:${(left % 60).toString().padStart(2, '0')}"

/**
 * Слова [speechTimerAloud] и подписей касания нужны, а `Context` у неё нет — Task 19,
 * Stage 3, тот же приём, что и `ClubWords`: снимаются один раз вызывающим composable
 * ([speechTimerWords]). [remainingSecondsTemplate] reads the platform's own `<plurals>`
 * resource — `Resources.getQuantityString` — so the whole phrase, verb and noun together,
 * follows the device's own plural rule rather than a noun picked apart from a fixed verb;
 * `settings/SettingsScreen.kt`'s own speech duration line borrows `common_speech_timer_seconds`
 * back for its own, separate template (`ArchitectureTest.kt`: a word lives where it was first written).
 */
data class SpeechTimerWords(
    val stop: String,
    val start: String,
    val expired: String,
    /** "%d seconds left" — the whole phrase for a count under a minute, already agreeing with
     * the count it is given: the noun in English, the verb as well as the noun in Russian's
     * own copy. */
    val remainingSecondsTemplate: (Int) -> String,
    /** «осталось %1$d мин %2$d с» — минута и более. */
    val remainingMinutesTemplate: String,
)

@Composable
fun speechTimerWords(): SpeechTimerWords {
    // Resources.getQuantityString needs a Context speechTimerAloud() does not have; grabbed
    // once here and closed over, the same shape archive/ArchiveWords.kt's archiveWords()
    // already draws (Task 19, Stage 4, part B).
    // `countingResources()`, not `LocalContext.current.resources`: `getQuantityText` picks
    // the `<item quantity="…">` by the configuration's own locale, which on a phone matching
    // neither pack is a language none of these words is written in (common/ResourceLanguage.kt).
    val resources = countingResources()
    return SpeechTimerWords(
        stop = stringResource(R.string.common_speech_timer_stop),
        start = stringResource(R.string.common_speech_timer_start),
        expired = stringResource(R.string.common_speech_timer_expired),
        remainingSecondsTemplate = { n ->
            resources.getQuantityString(R.plurals.common_speech_timer_remaining_seconds, n, n)
        },
        remainingMinutesTemplate = stringResource(R.string.common_speech_timer_remaining_minutes),
    )
}

/** То же вслух: TalkBack прочёл бы «один двоеточие ноль ноль». */
internal fun speechTimerAloud(left: Int, words: SpeechTimerWords): String = when {
    left <= 0 -> words.expired
    left < 60 -> words.remainingSecondsTemplate(left)
    else -> String.format(words.remainingMinutesTemplate, left / 60, left % 60)
}

/**
 * Гонг конца минуты: звук и вибрация разом.
 *
 * **Звук — потому что его слышит стол.** Ведущему не приходится перебивать говорящего
 * словами, а говорящий узнаёт о конце минуты сам, как от гонга за настоящим столом.
 * Вибрация — потому что комната бывает шумной, а телефон у ведущего в руке.
 *
 * Тон системный (`ToneGenerator`), а не файл: свой звук пришлось бы класть в сборку, выбирать
 * громкость и объяснять, почему он звучит не как остальные уведомления телефона.
 */
@Composable
private fun rememberGong(): () -> Unit {
    val context = LocalContext.current
    val tone = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, GONG_VOLUME) }.getOrNull()
    }
    // Генератор держит системный ресурс: не отпустив его, экран оставляет за собой канал,
    // и на десятой партии их не остаётся вовсе.
    DisposableEffect(tone) { onDispose { tone?.release() } }

    return remember(tone, context) {
        {
            tone?.startTone(ToneGenerator.TONE_PROP_BEEP, GONG_MS)
            vibrator(context)?.let { v ->
                if (v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(GONG_MS.toLong(), DEFAULT_AMPLITUDE))
            }
        }
    }
}

/** `VibratorManager` появился в API 31; ниже — старый путь, который на 31+ объявлен устаревшим. */
@Suppress("DEPRECATION")
private fun vibrator(context: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

private const val DEFAULT_AMPLITUDE = VibrationEffect.DEFAULT_AMPLITUDE
private const val GONG_VOLUME = 80
private const val GONG_MS = 400

/** С какой секунды цифры предупреждают цветом и отдачей. */
private const val WARN_AT = 10
private val TIMER_MIN_WIDTH = 56.dp
private val TIMER_SHAPE = RoundedCornerShape(8.dp)
