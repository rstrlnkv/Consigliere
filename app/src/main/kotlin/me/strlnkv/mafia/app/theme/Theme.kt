package me.strlnkv.mafia.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Палитра пульта ведущего. Значения — из `docs/superpowers/specs/2026-08-29-app-design.md`, §2.
 * Не изобретать заново: контраст к фону там уже посчитан и подписан.
 *
 * Тёмная и единственная тема: приложением пользуются в полумраке, и светлый экран
 * слепит ведущего и подсвечивает его лицо игрокам (§1).
 */
object MafiaColors {
    /** Основа всего. Чуть поднятый тёплый чёрный, а не `#000000` — §2 объясняет почему двумя причинами. */
    val ground = Color(0xFF0E0D0C)

    /** Шторки и доска — ровно два экрана, а не общая тональная высота M3. */
    val raised = Color(0xFF161412)

    /** Только разделители. Контраст к фону 1.3:1 — на большее не претендует. */
    val hairline = Color(0xFF2A2724)

    /** Границы плиток и контролов, 3.1:1 — проходит WCAG 1.4.11 для непунктирных границ. */
    val border = Color(0xFF666059)

    /** Тёплый костяной текст, 15.1:1. Чистый белый здесь был бы маленьким прожектором. */
    val text = Color(0xFFE8E2D6)

    /** Имена, вторые строки, 6.4:1. */
    val textDim = Color(0xFF9A938A)

    /** Мёртвые места, потраченные способности, 2.8:1 — сознательно тише текста. */
    val textInert = Color(0xFF5E5852)

    /** Красные — фракция, не ошибка. Никогда не значит «ошибка» на игровых экранах (§2). */
    val factionRed = Color(0xFFFF7A5C)

    /** Чёрные. */
    val factionBlack = Color(0xFF3FA9C9)

    /** Нейтралы — бледное золото, ярче и светлее обеих команд. */
    val factionNeutral = Color(0xFFF2D98C)

    /** Предупреждения настройки и полоса «роли открыты». Не используется как цвет ошибки. */
    val warn = Color(0xFFD98E2B)

    /** Единственное место, где чистый чёрный уместен — ширма. */
    val shield = Color(0xFF000000)
}

/**
 * `darkColorScheme` без тональной высоты: `surface` и `surfaceVariant` равны `background`.
 * M3 выражает высоту осветлением поверхностей — в комнате со свечами каждая ступень
 * такого осветления это свет, направленный в лицо ведущего. Иерархию строят волосяные линии
 * и отступы, а не эта шкала (§1, §2).
 *
 * `primary`/`secondary`/`error` здесь — нейтральные заглушки поверх тех же тёплых токенов,
 * а не изобретённый акцент: экраны позже сами решают, чем заливать главную кнопку и плитки
 * (§1: «заливка выдана ровно двум вещам»), и эта задача про каркас, не про экраны.
 */
private val MafiaColorScheme = darkColorScheme(
    background = MafiaColors.ground,
    surface = MafiaColors.ground,
    surfaceVariant = MafiaColors.ground,
    onBackground = MafiaColors.text,
    onSurface = MafiaColors.text,
    onSurfaceVariant = MafiaColors.textDim,
    outline = MafiaColors.border,
    outlineVariant = MafiaColors.hairline,
    primary = MafiaColors.text,
    onPrimary = MafiaColors.ground,
    secondary = MafiaColors.textDim,
    onSecondary = MafiaColors.ground,
)

/**
 * Шкала кеглей пульта, §3. Девять ступеней, системными шрифтами — Golos Text и IBM Plex Mono
 * подключаются отдельной задачей и не сдвинут разметку, когда придут: размеры и интерлиньяж
 * уже настоящие, меняется только начертание.
 *
 * Табличные цифры (`seatNumber`, `count`) временно берут `FontFamily.Monospace` — ближайшее,
 * что даёт системный шрифт к «моноширинные и табличные», до появления Plex Mono.
 */
object MafiaType {
    val cue = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
    )
    val result = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 44.sp,
        lineHeight = 46.sp,
    )
    val seatNumber = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        lineHeight = 28.sp,
    )
    val count = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 22.sp,
    )
    val question = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    )
    val body = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 24.sp,
    )
    val seatName = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 16.sp,
    )

    /** «Шаг 2 из 4», заголовки секций — на +2% трекинга шире, чем `seatName` того же кегля. */
    val label = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.02.em,
    )
    val micro = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    )
}

/**
 * Тёмная и только тёмная тема — системная светлая/тёмная настройка телефона не влияет.
 * `isSystemInDarkTheme()` не читается специально: приложение не следует системе, оно ей не бывает.
 */
@Composable
fun MafiaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MafiaColorScheme,
        content = content,
    )
}
