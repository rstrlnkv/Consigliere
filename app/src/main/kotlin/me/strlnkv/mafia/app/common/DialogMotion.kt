package me.strlnkv.mafia.app.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.motionSpec

/**
 * **Окно подтверждения приходит, а не возникает** (`MOTION_SPEC.md` A9).
 *
 * Диалог спрашивает о необратимом — удалить игрока, стереть партию, отменить сведение, —
 * и мгновенное появление читается тем же, чем мгновенное исчезновение: сбоем, а не вопросом.
 * Восемь точек подъёма — ровно столько, чтобы движение прочиталось приходом сверху, и не
 * столько, чтобы его ждали.
 *
 * **Только вход.** Уход `AlertDialog` играет сама система окна: композиция снимается
 * в тот же кадр, и анимировать нечего — держать её ради выхода значило бы держать окно
 * живым после ответа.
 *
 * Подложку не трогаем: `AlertDialog` затемняет её сам, своим `scrim`, и второй слой
 * затемнения дал бы двойную тень на границе.
 */
@Composable
fun dialogEntrance(): Modifier {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    // Прозрачность эффектной пружиной, подъём пространственной: у прозрачности массы нет,
    // и общая пружина на оба читается миганием (§9).
    val appear by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = motionSpec(MafiaSpring.DEFAULT_EFFECTS),
        label = "проявление окна",
    )
    val rise by animateFloatAsState(
        targetValue = if (shown) 0f else 1f,
        animationSpec = motionSpec(MafiaSpring.DEFAULT_SPATIAL),
        label = "подъём окна",
    )
    val liftPx = with(LocalDensity.current) { DIALOG_LIFT.toPx() }
    return Modifier
        .alpha(appear)
        .graphicsLayer { translationY = rise * liftPx }
}

/** Подъём окна: восемь точек — приход читается, а ожидания не создаёт. */
private val DIALOG_LIFT = 8.dp
