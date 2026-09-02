package me.strlnkv.mafia.app.common

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import me.strlnkv.mafia.app.theme.MafiaSpring
import androidx.compose.ui.unit.dp

/**
 * Восемь dp вверх между фазами партии — число из §9б, а не подобранное. Ровно столько, чтобы
 * направление читалось, и недостаточно, чтобы это стало переездом.
 */
internal val PHASE_LIFT = 8.dp

/**
 * Как один экран сменяет другой — §9б, по классификации [screenMotion].
 *
 * **Экраны навигации едут навстречу, во всю ширину.** Так это показывает Google для
 * Navigation 3 — библиотеки навигации последних версий Android:
 *
 * ```
 * transitionSpec    = { slideInHorizontally { it }  togetherWith slideOutHorizontally { -it } }
 * popTransitionSpec = { slideInHorizontally { -it } togetherWith slideOutHorizontally { it } }
 * ```
 *
 * Прежде здесь стоял сдвиг на 30 dp с кроссфейдом — Material shared axis. Это верный приём,
 * но не для этого: общей осью двигают **элементы внутри экрана**, у которых есть
 * пространственная связь. Экран целиком — не элемент, он окно, и окно переезжает целиком.
 * На телефоне разница читалась так: движение было, а перехода не было — картинка чуть
 * дрогнула и сменилась.
 *
 * **Прозрачности в навигации больше нет.** Оба экрана плотные, и виден ровно тот кусок
 * каждого, который не закрыт соседом, — как у окон. Кроссфейд остаётся там, где ничего
 * не едет: на границе света (`INTO_DARK`) и у фазы партии, где движение — восемь dp,
 * а не переезд.
 *
 * **Уходящий экран не сдвигается только у фазы**, и это не экономия: сдвиг уходящего
 * обещает дорогу обратно, а у фазы её нет — событие уже записано. У навигации дорога
 * обратно есть всегда.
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

    return when (motion) {
        // Кроссфейд через фон: это момент, когда гасят лампы. Обратно — тем же движением.
        ScreenMotion.INTO_DARK -> fade

        ScreenMotion.PHASE -> {
            val lift = with(density) { PHASE_LIFT.roundToPx() }
            slideInVertically(animationSpec = moveSpring) { lift } + fadeIn(animationSpec = fadeSpring) togetherWith
                fadeOut(animationSpec = fadeSpring)
        }

        // Вперёд: приходящий приезжает справа, уходящий уходит влево — оба во всю ширину.
        ScreenMotion.FORWARD ->
            slideInHorizontally(animationSpec = moveSpring) { it } togetherWith
                slideOutHorizontally(animationSpec = moveSpring) { -it }

        // Назад — то же самое в обратную сторону. Жест перематывает **этот** переход,
        // и отдельного движения для него не заведено намеренно: у Google `pop`
        // и `predictivePop` в примере тоже одинаковы.
        ScreenMotion.BACKWARD ->
            slideInHorizontally(animationSpec = moveSpring) { -it } togetherWith
                slideOutHorizontally(animationSpec = moveSpring) { it }
    }
}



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
