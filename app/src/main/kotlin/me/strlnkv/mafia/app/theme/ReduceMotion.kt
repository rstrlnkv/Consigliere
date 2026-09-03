package me.strlnkv.mafia.app.theme

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.produceState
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
 * **«Меньше движения»** — настройка ведущего, а не системы.
 *
 * Снимает группу B из `MOTION_SPEC.md`: то, что просто красиво. Группа A остаётся —
 * она отвечает на «что изменилось», и без неё смена состояния читается подменой кадра.
 *
 * Отдельно от [LocalReduceMotion]: тот приходит из доступности и снимает **всё**.
 * Включённая доступность перекрывает эту настройку — движения нет вовсе.
 */
val LocalLessMotion: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

/**
 * Спросить систему — и **следить за ответом**, а не прочитать его один раз.
 *
 * Читается `ANIMATOR_DURATION_SCALE`: ноль означает «анимации выключены», и это тот самый
 * тумблер, который включают в настройках доступности и в режиме разработчика. Значения между
 * нулём и единицей (замедление или ускорение) нас не касаются — правило §9 двоичное:
 * либо движение есть, либо его нет.
 *
 * **Прежняя редакция читала значение один раз и опиралась на неверное утверждение:**
 * «смена настройки анимаций пересоздаёт активность так же, как смена масштаба шрифта».
 * Масштаб шрифта — часть конфигурации, и активность он пересоздаёт. `ANIMATOR_DURATION_SCALE`
 * конфигурацией не является: система его меняет, а приложение об этом не узнаёт вовсе.
 *
 * Цена ошибки оказалась ровно та, на какую она выглядит: включив анимации обратно, владелец
 * не увидел ни одной — приложение держало прочитанный при запуске ноль до конца жизни
 * процесса. Найдено на его телефоне.
 *
 * Слушатель поэтому есть, и он стоит один на всё приложение: значение раздаётся из [MafiaTheme]
 * единственным провайдером.
 */
@Composable
internal fun rememberReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    val uri = remember { Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE) }

    return produceState(initialValue = readReduceMotion(resolver), resolver, uri) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                value = readReduceMotion(resolver)
            }
        }
        resolver.registerContentObserver(uri, false, observer)
        // Значение могло измениться между чтением и подпиской — перечитываем после неё,
        // иначе окно между двумя строками стоило бы ровно того же дефекта, что и раньше.
        value = readReduceMotion(resolver)
        awaitDispose { resolver.unregisterContentObserver(observer) }
    }.value
}

private fun readReduceMotion(resolver: ContentResolver): Boolean =
    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/**
 * Пружина или мгновенный переход — **единственная дверь**, через которую движение попадает
 * на экран.
 *
 * Смысл в том, что соблюдать `reduceMotion` больше **нечем не соблюсти**: экран, зовущий
 * `MafiaSpring.spec()` напрямую, минует правило, и это ловится реестром `ReduceMotionTest`.
 * Так же устроен запрет на сырые кнопки Material: не «не зовите», а «зовите вот это».
 */
@Composable
fun <T> motionSpec(spring: MafiaSpring, visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
    if (LocalReduceMotion.current) snap() else spring.spec(visibilityThreshold)
