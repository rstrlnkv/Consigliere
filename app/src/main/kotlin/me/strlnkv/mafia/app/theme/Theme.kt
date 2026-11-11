package me.strlnkv.mafia.app.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Токены, которым в схеме Material нет слота: фракции и «нельзя коснуться». У M3 нет роли
 * для фракции — она не состояние и не акцент, она принадлежность, — поэтому они живут
 * рядом со схемой, а не внутри неё ([[light-colour-and-type#Red means a faction and never an error]]).
 *
 * Раздаётся через [LocalMafiaColors], а не статическим объектом: палитра одна, но читается
 * она из композиции, и превью с другой палитрой не требует править экраны.
 *
 * Числа контраста в комментариях посчитаны к [ground] и закреплены тестом
 * `MafiaThemeTest`. Правка палитры «на глаз» их ломает молча: в тёмной комнате
 * и 6.4:1, и 1.7:1 читаются одинаково «приглушённо».
 */
@Immutable
data class MafiaColors(
    /** Основа всего. Чуть поднятый тёплый чёрный, а не `#000000` ([[light-colour-and-type#Light is the budget]]). */
    val ground: Color,
    /** Шторки и доска — ровно два экрана, а не общая тональная высота M3. */
    val raised: Color,
    /** Только разделители. Контраст к фону 1.31:1 — на большее не претендует. */
    val hairline: Color,
    /** Границы плиток и контролов, 3.13:1 — проходит WCAG 1.4.11 для непунктирных границ. */
    val border: Color,
    /** Тёплый костяной текст, 15.1:1. Чистый белый здесь был бы маленьким прожектором. */
    val text: Color,
    /** Имена, вторые строки, 6.4:1. Нижняя граница для всего, что сообщает или нажимается. */
    val textDim: Color,
    /** Только то, чего нельзя коснуться: мёртвые места, потраченные способности. 2.77:1. */
    val textInert: Color,
    /** Красные — фракция, не ошибка ([[light-colour-and-type#Red means a faction and never an error]]). */
    val factionRed: Color,
    /** Чёрные. */
    val factionBlack: Color,
    /** Нейтралы — бледное золото, ярче и светлее обеих команд. */
    val factionNeutral: Color,
    /** Предупреждения настройки и стола. Не используется как цвет ошибки. */
    val warn: Color,
    /** Единственное место, где чистый чёрный уместен — подложка модального листа. */
    val shield: Color,
)

/**
 * Единственная палитра приложения. Светлой темы не существует и `isSystemInDarkTheme()`
 * не читается: приложением пользуются в полумраке, светлый экран слепит ведущего
 * и подсвечивает его лицо игрокам ([[light-colour-and-type#Light is the budget]]).
 */
val MafiaPalette = MafiaColors(
    ground = Color(0xFF0E0D0C),
    raised = Color(0xFF161412),
    hairline = Color(0xFF2A2724),
    border = Color(0xFF666059),
    text = Color(0xFFE8E2D6),
    textDim = Color(0xFF9A938A),
    textInert = Color(0xFF5E5852),
    factionRed = Color(0xFFFF7A5C),
    factionBlack = Color(0xFF3FA9C9),
    factionNeutral = Color(0xFFF2D98C),
    warn = Color(0xFFD98E2B),
    shield = Color(0xFF000000),
)

/**
 * `staticCompositionLocalOf`, а не `compositionLocalOf`: палитра не меняется за время жизни
 * приложения, и наблюдение за ней стоило бы перекомпозиции на каждый чтение впустую.
 */
val LocalMafiaColors = staticCompositionLocalOf { MafiaPalette }

/**
 * Схема Material без тональной высоты: **все девять `surface*` схлопнуты в две ступени**,
 * `#0E0D0C` и `#161412`. M3 выражает высоту осветлением поверхности — в комнате со свечами
 * каждая такая ступень это свет, направленный в лицо ведущего, и свет без сообщения.
 * Иерархию строят волосяные линии и отступы ([[light-colour-and-type#Light is the budget]]).
 *
 * Задавать роли поодиночке нельзя: **незаданная роль — это не «решим потом», это
 * «Material решил за нас»**, и решает он фиолетовой тональной палитрой по умолчанию.
 * Меню, нижние листы и диалоги читают `surfaceContainer` и `surfaceContainerHigh`,
 * а не `surface`, — экран выглядел бы верно ровно до первого выпадающего меню, а меню
 * в приложении есть: выбор игрока из клуба на рассадке и выбор роли на раздаче.
 *
 * `surfaceTint` по умолчанию равен `primary`, то есть костяному, — приподнятые поверхности
 * красились бы в сторону того самого цвета, который в приложении означает «выбрано».
 * Здесь он равен фону, и именно фону, а не `Color.Transparent`: при прозрачном проступает тень.
 *
 * Костяную заливку схема отдаёт только `primary` (главное действие шага) и
 * `inverseSurface` (выбранное). Обе костяные и обе одно событие: иначе ведущий учит два языка
 * вместо одного.
 */
val MafiaScheme = darkColorScheme(
    primary = MafiaPalette.text,
    onPrimary = MafiaPalette.ground,
    primaryContainer = Color(0xFF2A2724),
    onPrimaryContainer = MafiaPalette.text,
    secondary = MafiaPalette.textDim,
    onSecondary = MafiaPalette.ground,
    secondaryContainer = Color(0xFF221F1C),
    onSecondaryContainer = MafiaPalette.text,
    // Янтарь — предупреждения ([[light-colour-and-type#Red means a faction and never an error]]):
    // красный занят фракцией и не может значить ошибку, поэтому `error` — тот же янтарь.
    tertiary = MafiaPalette.warn,
    onTertiary = MafiaPalette.ground,
    error = MafiaPalette.warn,
    onError = MafiaPalette.ground,
    errorContainer = Color(0xFF241A0D),
    onErrorContainer = MafiaPalette.warn,
    background = MafiaPalette.ground,
    onBackground = MafiaPalette.text,
    surface = MafiaPalette.ground,
    onSurface = MafiaPalette.text,
    surfaceVariant = MafiaPalette.ground,
    onSurfaceVariant = MafiaPalette.textDim,
    surfaceDim = MafiaPalette.ground,
    surfaceBright = MafiaPalette.ground,
    surfaceContainerLowest = MafiaPalette.ground,
    surfaceContainerLow = MafiaPalette.ground,
    surfaceContainer = MafiaPalette.ground,
    surfaceContainerHigh = MafiaPalette.raised,
    surfaceContainerHighest = MafiaPalette.raised,
    surfaceTint = MafiaPalette.ground,
    outline = MafiaPalette.border,
    outlineVariant = MafiaPalette.hairline,
    inverseSurface = MafiaPalette.text,
    inverseOnSurface = MafiaPalette.ground,
    scrim = MafiaPalette.shield,
)

/**
 * Шкала кеглей пульта ([[light-colour-and-type#The type scale]]): Golos Text для языка, IBM Plex Mono
 * для цифр, которые стоят в колонках, — номер места и счёт голосов.
 *
 * Кегли кнопок (14 / 16 / 22) сюда не входят ([[buttons-and-shapes#The button ladder]]): они следуют
 * размеру кнопки, а не тексту, и смешать их со шкалой значит однажды объяснять, почему `body` стал 16.
 */
object MafiaType {
    /** Победитель, роль при раздаче, заголовок разбора. */
    val result = TextStyle(
        fontFamily = Golos,
        fontWeight = FontWeight.SemiBold,
        fontSize = 44.sp,
        lineHeight = 46.sp,
    )

    /** Реплика мастера: две строки. */
    val cue = TextStyle(
        fontFamily = Golos,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
    )

    /**
     * **Крупный номер места в строке**: список рассадки, столбец доски, показ роли.
     *
     * На плитке места этой ступени нет и не было: там номер — мелкая метка в углу
     * (`SeatTileType.number`, 13 sp; [[the-seat-tile#On a seat tile the name leads and the number is a mark]]).
     * Пока KDoc говорил «цифра на плитке», описание шкалы читало это имя как ту метку и печатало против него 13 —
     * одно имя на две разные величины, и разошлись они молча.
     */
    val seatNumber = TextStyle(
        fontFamily = PlexMono,
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        lineHeight = 28.sp,
    )

    /**
     * **Цифра в строке**: значение настройки, число плиты «О приложении», счётчики ± на сборке
     * стола и в редакторе роли.
     *
     * Счёта голосов здесь тоже нет: он крупнее и живёт своим `copy` в `SeatTileType.count`
     * (26 sp). Прежний KDoc называл счёт первым, и описание шкалы ([[light-colour-and-type#The type scale]]) печатало против `count` его 26 —
     * то же расхождение, что и у [seatNumber], и такое же молчаливое.
     */
    val count = TextStyle(
        fontFamily = PlexMono,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 22.sp,
    )

    /** «Кого стреляют?», фраза «Вслух», цифра на плитке при голосовании. */
    val question = TextStyle(
        fontFamily = Golos,
        fontWeight = FontWeight.Normal,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    )

    /** Строки списков, имена в ведомостях. */
    val body = TextStyle(
        fontFamily = Golos,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 24.sp,
    )

    /**
     * Вторые строки доски, разбора и карточки партии. Ступень заслуженная: 13 sp для целого
     * предложения на плотной поверхности мало, а 17 sp отнимает у имени первенство в строке.
     */
    val note = TextStyle(
        fontFamily = Golos,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    )

    /** Имя на плитке, подписи действий, заголовки секций. +2 % трекинга — часть ступени. */
    val label = TextStyle(
        fontFamily = Golos,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.02.em,
    )

    /** Колонки фаз, метка ответа, «×2», третьи строки. */
    val micro = TextStyle(
        fontFamily = Golos,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    )
}

/** Умолчания Material — источник кеглей для ролей, которых нет в шкале ([[light-colour-and-type#The type scale]]). */
private val M3Defaults = Typography()

/**
 * Шкала, положенная на роли M3 ([[light-colour-and-type#The type scale]]). Нужно ровно по той же причине,
 * по которой заданы все девять поверхностей: незаданная роль не остаётся пустой, её заполняет
 * Material. Диалог, меню и подпись кнопки берут кегль и гарнитуру отсюда, а не из вызова на экране.
 *
 * Ролям вне шкалы кегль остаётся материаловский, а гарнитура ставится наша: заводить под них
 * ступень значит расширять шкалу молча, а оставить им системный шрифт значит набрать им
 * половину кнопок приложения.
 */
val MafiaTypography = Typography(
    displaySmall = MafiaType.result,
    headlineMedium = MafiaType.cue,
    titleLarge = MafiaType.question,
    bodyLarge = MafiaType.body,
    bodyMedium = MafiaType.note,
    labelMedium = MafiaType.label,
    labelSmall = MafiaType.micro,
    // Роли, которых в шкале нет: приложение не зовёт их само, но зовут диалог, меню
    // и подпись кнопки. Кегль у них остаётся материаловский — заводить под них ступень
    // значит расширять шкалу молча, — а гарнитура наша: иначе половина кнопок в приложении
    // была бы набрана системным шрифтом, и это единственное, что было бы видно.
    displayLarge = M3Defaults.displayLarge.copy(fontFamily = Golos),
    displayMedium = M3Defaults.displayMedium.copy(fontFamily = Golos),
    headlineLarge = M3Defaults.headlineLarge.copy(fontFamily = Golos),
    headlineSmall = M3Defaults.headlineSmall.copy(fontFamily = Golos),
    titleMedium = M3Defaults.titleMedium.copy(fontFamily = Golos),
    titleSmall = M3Defaults.titleSmall.copy(fontFamily = Golos),
    bodySmall = M3Defaults.bodySmall.copy(fontFamily = Golos),
    labelLarge = M3Defaults.labelLarge.copy(fontFamily = Golos),
)

/**
 * Тёмная и только тёмная тема — системная светлая/тёмная настройка телефона не влияет.
 *
 * `LocalIndication` и `LocalRippleConfiguration` раздаются **внутри** `MaterialTheme`,
 * а не вокруг него: `MaterialTheme` сам кладёт в `LocalIndication` свой ripple, и провайдер
 * снаружи был бы им перекрыт молча — экран остался бы прежним, а дифф выглядел бы сделанным.
 */
@Composable
fun MafiaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MafiaScheme,
        typography = MafiaTypography,
    ) {
        CompositionLocalProvider(
            LocalMafiaColors provides MafiaPalette,
            LocalIndication provides MafiaIndication,
            // Компоненты Material зашивают `indication = ripple()` мимо `LocalIndication`
            // (`Surface`, `IconButton`, `DropdownMenuItem`, `Checkbox`, `RadioButton`).
            // Единственный поддерживаемый выключатель для них — `null` здесь. Без него
            // «ноль ripple во всём приложении» кончалось бы на первой же `Button`.
            LocalRippleConfiguration provides null,
            content = content,
        )
    }
}
