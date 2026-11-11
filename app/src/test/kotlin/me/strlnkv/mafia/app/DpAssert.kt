package me.strlnkv.mafia.app

import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlin.test.assertTrue

/**
 * The one dp comparison of the layout checks. The default tolerance is a hundredth of a dp:
 * layout arithmetic is exact to float rounding, so anything larger is an error of a real dp
 * fraction. A call that measures a value off a font file or a drawn pass tolerance itself, with
 * the reason beside the call.
 */
private const val DP_TOLERANCE: Float = 0.01f

fun assertDp(expected: Float, actual: Float, hint: String = "", tolerance: Float = DP_TOLERANCE) {
    assertTrue(
        abs(expected - actual) < tolerance,
        "$hint: ожидалось $expected dp, получено $actual dp (допуск $tolerance)",
    )
}

fun assertDp(expected: Float, actual: Dp, hint: String = "", tolerance: Float = DP_TOLERANCE) =
    assertDp(expected, actual.value, hint, tolerance)
