package me.strlnkv.mafia.app.common

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * Расстояние сдвига по общей оси X. Тридцать dp — число самого Material: движение читается
 * как «вглубь», не превращаясь в переезд половины экрана.
 */
internal val AXIS_SHIFT = 30.dp

/**
 * Восемь dp вверх между фазами партии — число из §9б, а не подобранное. Ровно столько, чтобы
 * направление читалось, и недостаточно, чтобы это стало переездом.
 */
internal val PHASE_LIFT = 8.dp

/**
 * Как один экран сменяет другой — §9б, по классификации [screenMotion].
 *
 * **Уходящий экран не сдвигается ни в одном из трёх движений**, и это не экономия. Сдвиг
 * уходящего означает «эта вещь уехала туда», то есть обещает дорогу обратно; у фазы дороги
 * назад нет, а в темноте любое лишнее движение ведущий пережидает. Уходит всегда прозрачность,
 * приходит — то, что назначено движению.
 */
fun AnimatedContentTransitionScope<*>.transitionFor(
    motion: ScreenMotion,
    density: Density,
    reduced: Boolean,
): ContentTransform {
    // `transitionSpec` не композабл, спросить `LocalReduceMotion` оттуда нечем — флаг
    // приходит параметром. §9: при выключенных анимациях всё мгновенно, и переход экрана
    // не исключение: он самое заметное движение в приложении.
    val spring: FiniteAnimationSpec<Float> = if (reduced) snap() else motion.spring.spec()
    val fade = fadeIn(animationSpec = spring) togetherWith fadeOut(animationSpec = spring)

    return when (motion) {
        // Кроссфейд через фон: это момент, когда гасят лампы. Обратно — тем же движением.
        ScreenMotion.INTO_DARK -> fade

        ScreenMotion.PHASE -> {
            val lift = with(density) { PHASE_LIFT.roundToPx() }
            slideInVertically(animationSpec = if (reduced) snap() else motion.spring.spec()) { lift } + fadeIn(animationSpec = spring) togetherWith
                fadeOut(animationSpec = spring)
        }

        ScreenMotion.FORWARD, ScreenMotion.BACKWARD -> {
            val shift = with(density) { AXIS_SHIFT.roundToPx() }
            val from = if (motion == ScreenMotion.FORWARD) shift else -shift
            slideInHorizontally(animationSpec = if (reduced) snap() else motion.spring.spec()) { from } + fadeIn(animationSpec = spring) togetherWith
                fadeOut(animationSpec = spring)
        }
    }
}

/**
 * Пружина не имеет длительности, а `AnimatedContent` требует её для `SizeTransform`. Размер
 * между экранами не анимируется вовсе: экраны занимают всю площадь, и «плавно изменить размер»
 * тут значило бы дрожание краёв.
 */
internal val NO_SIZE_CHANGE = tween<Int>(durationMillis = 0)
