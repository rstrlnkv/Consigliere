package me.strlnkv.mafia.app.common

import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Оконная настройка, одна на все активности приложения.
 *
 * **Экранов-активностей стало больше одной, и настройка обязана быть одной.** Справочные
 * экраны — «Настройки», «О приложении», «Правила игры» — живут отдельными активностями
 * затем, что переход между активностями рисует **система**: back-to-home и cross-activity
 * анимации Android 16 включены по умолчанию, а внутри одной активности системного перехода
 * не существует вовсе. Приложение при этом не пишет ни строки анимации.
 *
 * Пока настройка лежала в `MainActivity`, второе окно открывалось с чёрными полосами
 * поверх `ground` — тем самым холодным швом, ради которого её и писали.
 *
 * Что делает и почему — подробности в исходном разборе у `MainActivity`:
 * полосы не красятся, а убираются; контраст навигационной полосы снимается явно,
 * иначе система кладёт поверх собственный скрим; светлота значков задаётся явно,
 * потому что часть оболочек наследует её от системной темы.
 */
fun ComponentActivity.applyMafiaWindow() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    // **Контраст нижней полосы снимается — и вот при каком условии это верно.**
    //
    // Системный скрим кладётся поверх нижней полосы, когда та прозрачна. Пока под ней
    // стоит ровный `ground`, он читается тёмной перемычкой поперёк экрана — тем самым швом,
    // о котором говорит [[the-system-bars#The bars are removed, not painted]].
    //
    // Условие такое: **под кнопки содержимое не заходит**. Экраны разводят это сами по
    // `WindowInsets.tappableElement` — в жестовом режиме его нижняя вставка нулевая, и
    // список уходит под тонкий индикатор; в режиме трёх кнопок она равна высоте полосы,
    // список останавливается над ней, и полоса остаётся ровной заливкой `ground`.
    //
    // Системный скрим при этом не нужен и вреден: разделять ему нечего, а шов он рисует.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isNavigationBarContrastEnforced = false
    }

    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = false
        isAppearanceLightNavigationBars = false
    }
}

// Частоту кадров просит только `MainActivity`: у неё есть гард для Android 8-10
// (`Activity.getDisplay()` заведён в API 30) и разбор, почему просьба подаётся двумя
// способами разом. Справочные экраны — короткий текст, им хватает системного умолчания.

/**
 * **Рамка окна активности: фон и отступ по системным полосам.**
 *
 * Начиная с API 35 система рисует содержимое под строкой состояния и жестовой полосой,
 * и `targetSdk` 37 включает это без спроса. Внутри `MainActivity` отступ ставит `MafiaApp`;
 * справочные активности рисуют экран напрямую, и без этой рамки заголовок оказывается
 * буквально под часами — ровно это владелец и увидел в первой сборке с активностями.
 *
 * Фон красится здесь же, а не темой: `Surface` цвета схемы — то же самое, что стоит
 * в `MafiaApp`, и второе место для «какого цвета окно» заводить незачем.
 */
@Composable
fun MafiaWindowFrame(
    /**
     * Отступать ли по нижней полосе.
     *
     * `true` — экран целиком стоит над полосой; так живут экраны с закреплённым низом.
     * `false` — низ отдан экрану: прокручиваемый список обязан **уходить под полосу**,
     * иначе она читается сплошным фоном поперёк экрана, а не полосой поверх содержимого.
     * Такой экран сам берёт `bottomInsets()`: `outer` отступом снаружи, `underBar` списку в `contentPadding`;
     * закреплённая кнопка берёт `WindowInsets.navigationBars`.
     */
    bottomInset: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val sides = WindowInsetsSides.Horizontal + WindowInsetsSides.Top +
        if (bottomInset) WindowInsetsSides.Bottom else WindowInsetsSides.Top
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(sides)),
        ) { content() }
    }
}

/**
 * **Низ экрана, разведённый по режиму навигации.**
 *
 * Расчёт один на приложение затем, что правило одно, а экранов с ним семь: повторённый
 * в каждом, он разошёлся бы молча — как уже разошлась оконная настройка, пока лежала
 * в двух копиях.
 *
 * `WindowInsets.tappableElement` — вставка, которую нельзя занимать нажимаемым. Снизу она
 * **нулевая в жестовом режиме** (индикатор тонкий, жест проходит сквозь него) и **равна
 * высоте полосы в режиме трёх кнопок**. Это и есть способ различить режимы, не спрашивая
 * систему напрямую и не угадывая по высоте.
 */
@Immutable
data class BottomInsets(
    /**
     * Сколько занять **снаружи** прокрутки: высота полосы в режиме кнопок, ноль в жестовом.
     *
     * Под кнопки содержимое пускать нельзя — значки лягут поверх текста, а системный скрим,
     * который для этого существует, рисует шов поперёк экрана ([[the-system-bars#A list runs under the gesture indicator and stops above three buttons]]).
     */
    val outer: Dp,
    /**
     * Под сколько содержимому **можно** уходить: жестовый индикатор.
     *
     * Отдаётся прокрутке внутрь, в `contentPadding` списка, а `outer` берётся снаружи. Снаружи оно обрезало
     * бы её так же, как отступ окна, и полоса снова читалась бы сплошным фоном.
     */
    val underBar: Dp,
)

/** Низ экрана по текущему режиму навигации. Разбор — у [BottomInsets]. */
@Composable
fun bottomInsets(): BottomInsets {
    val tappable = WindowInsets.tappableElement.asPaddingValues().calculateBottomPadding()
    val bars = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return BottomInsets(outer = tappable, underBar = (bars - tappable).coerceAtLeast(0.dp))
}
