package me.strlnkv.mafia.app.common

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import me.strlnkv.mafia.app.theme.MafiaSpring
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
    //
    // **Прозрачность и сдвиг едут разными пружинами.** Схема делит их не по вкусу: перелёт
    // читается как масса, а у прозрачности массы нет — по ней он читается миганием. Одна
    // пружина на оба даёт либо мигающий кроссфейд, либо сдвиг, вставший как вкопанный.
    val fadeSpring: FiniteAnimationSpec<Float> =
        if (reduced) snap() else MafiaSpring.DEFAULT_EFFECTS.spec()
    val moveSpring: FiniteAnimationSpec<IntOffset> =
        if (reduced) snap() else motion.spring.spec()
    val fade = fadeIn(animationSpec = fadeSpring) togetherWith fadeOut(animationSpec = fadeSpring)

    // Масштаб — движение, и оседает он пружиной движения. Отдельная переменная нужна
    // потому, что `scaleOut` просит спецификацию для `Float`, а не для смещения.
    val scaleSpring: FiniteAnimationSpec<Float> =
        if (reduced) snap() else motion.spring.spec()

    return when (motion) {
        // Кроссфейд через фон: это момент, когда гасят лампы. Обратно — тем же движением.
        ScreenMotion.INTO_DARK -> fade

        ScreenMotion.PHASE -> {
            val lift = with(density) { PHASE_LIFT.roundToPx() }
            slideInVertically(animationSpec = moveSpring) { lift } + fadeIn(animationSpec = fadeSpring) togetherWith
                fadeOut(animationSpec = fadeSpring)
        }

        ScreenMotion.FORWARD -> {
            val shift = with(density) { AXIS_SHIFT.roundToPx() }
            slideInHorizontally(animationSpec = moveSpring) { shift } + fadeIn(animationSpec = fadeSpring) togetherWith
                fadeOut(animationSpec = fadeSpring)
        }

        // **Назад: уходящий экран уменьшается, приходящий не двигается вовсе.**
        //
        // Так это описывает Google для возврата **внутри приложения**:
        // `popExitTransition = scaleOut(targetScale = 0.9f)`, `popEnterTransition =
        // EnterTransition.None` (developer.android.com, «Set up predictive back»).
        //
        // Прежде здесь стоял разъезд двух экранов вбок — он был снят покадрово с системных
        // настроек и оказался чужим сценарием: так система возит **окна активити**
        // (cross-activity), и рисует их она сама, а не приложение. Внутри одного окна
        // это читалось сломанным, чем и было.
        //
        // Уменьшение — то же самое, что система показывает при выходе на домашний экран:
        // «эта вещь сейчас закроется, а под ней то, откуда ты пришёл». Приходящему движения
        // не назначено намеренно: он никуда не ехал, он всё это время был под уходящим.
        ScreenMotion.BACKWARD ->
            EnterTransition.None togetherWith scaleOut(animationSpec = scaleSpring, targetScale = POP_SCALE)
    }
}

/**
 * До каких размеров сжимается уходящий экран при возврате. Число из документации Google
 * («Set up predictive back»), а не подобранное: `scaleOut(targetScale = 0.9f)`.
 */
private const val POP_SCALE = 0.9f

/**
 * Чем меряется **длительность** перехода экрана, когда его ведёт не время, а перемотка.
 *
 * `SeekableTransitionState.animateTo` без спецификации, сказано в его исходнике, «linearly
 * traversed based on the duration of the transition»: длительность он берёт у дочерних
 * анимаций. Все они здесь пружины, длительности у пружины нет — и переход схлопывался
 * в один кадр: экран менялся резко, без движения вовсе.
 *
 * Пружина та же, какой едет само движение, — иначе доводка после жеста шла бы одним темпом,
 * а движение внутри неё другим. При выключенных анимациях мгновенно, как требует §9.
 */
fun screenPace(motion: ScreenMotion, reduced: Boolean): FiniteAnimationSpec<Float> =
    if (reduced) snap() else motion.spring.spec()
