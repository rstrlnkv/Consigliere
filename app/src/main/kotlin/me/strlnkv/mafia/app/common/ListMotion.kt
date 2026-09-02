package me.strlnkv.mafia.app.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import me.strlnkv.mafia.app.theme.LocalReduceMotion
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.motionSpec

/**
 * Движение группы A из `MOTION_SPEC.md`, собранное в одном месте — три вещи, которые
 * сообщают смену состояния, а не украшают: строка списка, появление ответа, вход диалога.
 * Все пружины идут через `motionSpec`: при выключенных анимациях всё мгновенно.
 */

/**
 * Строка списка (A5): новая проявляется, соседи съезжаются пружиной, удалённая гаснет
 * быстрее, чем появлялась. Требует ключей у строк — без них `animateItem` не знает,
 * кто куда поехал.
 */
@Composable
fun LazyItemScope.rowMotion(): Modifier = Modifier.animateItem(
    fadeInSpec = motionSpec(MafiaSpring.DEFAULT_EFFECTS),
    placementSpec = motionSpec(MafiaSpring.DEFAULT_SPATIAL),
    fadeOutSpec = motionSpec(MafiaSpring.FAST_EFFECTS),
)

/**
 * Появление по [visible] (A6, A7): проявление эффектной пружиной, при [rise] — ещё подъём
 * на 8 dp пространственной; уход — только гаснет, быстрее входа.
 *
 * Без областей `Column`/`Box`: у их `AnimatedVisibility` стоит `@LayoutScopeMarker`, и
 * вложенный вызов компилятор отказывается разрешать.
 */
@Composable
fun Reveal(
    visible: Boolean,
    modifier: Modifier = Modifier,
    rise: Boolean = true,
    content: @Composable () -> Unit,
) {
    val lift = with(LocalDensity.current) { PHASE_LIFT.roundToPx() }
    val fade = motionSpec<Float>(MafiaSpring.DEFAULT_EFFECTS)
    val move = motionSpec<IntOffset>(MafiaSpring.DEFAULT_SPATIAL)
    val out = motionSpec<Float>(MafiaSpring.FAST_EFFECTS)
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (rise) fadeIn(fade) + slideInVertically(move) { lift } else fadeIn(fade),
        exit = fadeOut(out),
    ) {
        content()
    }
}

/** То же, что [Reveal], но срабатывает при входе в композицию: вердикт круга, ответ. */
@Composable
fun RevealOnEnter(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    val lift = with(LocalDensity.current) { PHASE_LIFT.roundToPx() }
    val fade = motionSpec<Float>(MafiaSpring.DEFAULT_EFFECTS)
    val move = motionSpec<IntOffset>(MafiaSpring.DEFAULT_SPATIAL)
    AnimatedVisibility(
        visibleState = shown,
        modifier = modifier,
        enter = fadeIn(fade) + slideInVertically(move) { lift },
    ) {
        content()
    }
}

/**
 * Вход диалога (A9): окно проявляется и поднимается на 8 dp. Уход остаётся за окном
 * системы: диалог — отдельное окно, и держать его открытым ради собственной анимации
 * ухода значило бы завести второе состояние «закрыт, но виден». При выключенных
 * анимациях модификатор пустой — ни одного кадра без окна.
 */
@Composable
fun dialogEntrance(): Modifier {
    if (LocalReduceMotion.current) return Modifier
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val liftPx = with(LocalDensity.current) { PHASE_LIFT.toPx() }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = motionSpec(MafiaSpring.DEFAULT_EFFECTS),
        label = "dialog-alpha",
    )
    val lift by animateFloatAsState(
        targetValue = if (shown) 0f else liftPx,
        animationSpec = motionSpec(MafiaSpring.DEFAULT_SPATIAL),
        label = "dialog-lift",
    )
    return Modifier.graphicsLayer {
        this.alpha = alpha
        translationY = lift
    }
}
