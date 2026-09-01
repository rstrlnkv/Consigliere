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

        // **Назад — единственное движение, где уходящий экран уезжает, и это не отступление
        // от правила выше, а его вторая половина.** Сдвиг уходящего обещает дорогу обратно;
        // у возврата она и есть — ведущий сам её и открыл. Так же это делает система:
        // жест назад везёт окно вбок один к одному с пальцем, а предыдущий экран подъезжает
        // слева, отставая на шестую часть остатка пути. Числа сняты с кадров системных
        // настроек: 4 %, 23 %, 41 %, 63 % ширины на одном жесте, отставание 147 px при 23 %
        // и 70 при 63 % на экране в 1272.
        //
        // **Прозрачности здесь нет ни у одного из двух, и это не экономия.** Оба экрана
        // едут, и оба обязаны быть плотными: пока приходящий проявлялся, сквозь него был
        // виден уходящий — два списка разом, будто экран стеклянный. Окно, которое уезжает
        // **и** гаснет, читается растворением, а не отъездом; окно, которое приезжает
        // **и** проявляется, — проступанием, а не приездом. Так это и делает система:
        // на её кадрах оба экрана плотные, и виден ровно тот кусок каждого, который
        // не закрыт соседом.
        ScreenMotion.BACKWARD ->
            slideInHorizontally(animationSpec = moveSpring) { -(it * PARALLAX).toInt() } togetherWith
                slideOutHorizontally(animationSpec = moveSpring) { it }
    }
}

/**
 * Насколько предыдущий экран отстаёт от своего места, пока идёт возврат. Доля снята
 * с системы по кадрам, а не выбрана — см. [transitionFor].
 */
private const val PARALLAX = 0.15f

