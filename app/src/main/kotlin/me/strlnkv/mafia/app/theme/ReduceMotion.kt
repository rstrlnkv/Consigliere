package me.strlnkv.mafia.app.theme

import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Выключил ли пользователь анимации в системе.
 *
 * §9: **всё мгновенно при `reduceMotion`**, и разбор ночи показывает секции разом. Приложение
 * не соблюдало этого нигде — ни одного упоминания во всём модуле, — а движение у него живое:
 * пружины, лестница появления, маятник имени, кроссфейды экранов.
 *
 * Умолчание `false` — не «анимации включены», а **«мы не спрашивали систему»**. Провайдер стоит
 * один, в [MafiaTheme]; тест, читающий превью и подделки, получит честное «не спрашивали»,
 * а не выдуманный ответ за пользователя.
 */
val LocalReduceMotion: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

/**
 * Спросить систему один раз за композицию.
 *
 * Читается `ANIMATOR_DURATION_SCALE`: ноль означает «анимации выключены», и это тот самый
 * тумблер, который включают в настройках доступности и в режиме разработчика. Значения между
 * нулём и единицей (замедление или ускорение) нас не касаются — правило §9 двоичное:
 * либо движение есть, либо его нет.
 *
 * `remember` без ключа намеренно: настройка меняется вне приложения, и следить за ней в живую
 * значило бы завести слушателя ради величины, которую читают один раз при входе. Смена
 * настройки анимаций пересоздаёт активность так же, как смена масштаба шрифта.
 */
@Composable
@ReadOnlyComposable
private fun systemReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}

/** Значение для провайдера в теме. Вынесено, чтобы `MafiaTheme` не знал про `Settings`. */
@Composable
internal fun rememberReduceMotion(): Boolean {
    val reduced = systemReduceMotion()
    return remember(reduced) { reduced }
}

/**
 * Пружина или мгновенный переход — **единственная дверь**, через которую движение попадает
 * на экран.
 *
 * Смысл в том, что соблюдать `reduceMotion` больше **нечем не соблюсти**: экран, зовущий
 * `MafiaSpring.spec()` напрямую, минует правило, и это ловится реестром `ReduceMotionTest`.
 * Так же устроен запрет на сырые кнопки Material: не «не зовите», а «зовите вот это».
 */
@Composable
fun <T> motionSpec(spring: MafiaSpring): FiniteAnimationSpec<T> =
    if (LocalReduceMotion.current) snap() else spring.spec()
