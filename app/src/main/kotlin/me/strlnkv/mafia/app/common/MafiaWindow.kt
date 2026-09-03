package me.strlnkv.mafia.app.common

import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat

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
