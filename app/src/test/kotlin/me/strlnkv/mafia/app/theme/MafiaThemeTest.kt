package me.strlnkv.mafia.app.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.ResourceFont
import androidx.compose.ui.unit.TextUnit
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Два числа темы считает машина, а не глаз. Тёмный интерфейс не даёт обратной связи:
 * и 4.5:1, и 1.7:1 читаются как «приглушённо», а поверхность на две ступени светлее нужного
 * выглядит просто «поверхностью». Поэтому световой бюджет и контраст закреплены здесь.
 *
 * Проверки идут по [MafiaScheme] через отражение, а не по списку ролей, выписанному руками:
 * список руками ловит правку значения и не ловит **пропуск**, а пропуск здесь и есть
 * настоящая беда. Незаданная роль Material не остаётся пустой — она берёт умолчание,
 * а умолчание в `darkColorScheme` фиолетовое и светлое.
 */
class MafiaThemeTest {

    /**
     * Свойства типа `Color` в JVM возвращают `long`: `Color` — value class над `ULong`,
     * и имя геттера искажается (`getSurface-0d7_KjU`). Отбор идёт по префиксу имени
     * и по типу возврата, а не по точному имени — иначе новая роль Material в будущей версии
     * прошла бы мимо проверки молча.
     */
    private fun schemeColors(prefixes: List<String>): Map<String, Color> =
        ColorScheme::class.java.methods
            .filter { it.parameterCount == 0 && it.returnType == java.lang.Long.TYPE }
            .mapNotNull { method ->
                val name = method.name.removePrefix("get").substringBefore('-')
                    .replaceFirstChar { it.lowercase() }
                if (prefixes.none { name.startsWith(it) }) return@mapNotNull null
                method.isAccessible = true
                name to Color((method.invoke(MafiaScheme) as Long).toULong())
            }
            .toMap()

    /** Относительная яркость по WCAG 2.1. Считается здесь, а не берётся из Compose: проверка должна знать, что именно она меряет. */
    private fun luminance(color: Color): Double {
        fun channel(v: Float): Double {
            val c = v.toDouble()
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    /**
     * Отражение, ничего не нашедшее, зелено по той же причине, по какой зелен тест без
     * утверждений. Девять `surface*` схлопнуты в две ступени, десятый — `surfaceTint`;
     * если искажение имён однажды поменяется, пусть падает здесь, а не молчит ниже.
     */
    @Test
    fun `the test really sees the surface roles`() {
        val surfaces = schemeColors(listOf("surface"))
        assertEquals(
            setOf(
                "surface", "surfaceVariant", "surfaceDim", "surfaceBright",
                "surfaceContainerLowest", "surfaceContainerLow", "surfaceContainer",
                "surfaceContainerHigh", "surfaceContainerHighest", "surfaceTint",
            ),
            surfaces.keys,
            "отражение перестало находить роли поверхностей — проверка ниже смотрит в пустоту",
        )
    }

    /**
     * Световой бюджет. `#161412` — единственная ступень выше фона, и выше неё в приложении
     * нет ничего: тональная высота M3 рисуется осветлением подложки, то есть светом
     * без сообщения, а свет в этой комнате направлен в лицо ведущего.
     *
     * `surfaceTint` проверяется вместе с поверхностями: сам он не поверхность, но красит их,
     * и его умолчание — `primary`, то есть костяной.
     */
    @Test
    fun `no surface is brighter than the single raised step`() {
        val ceiling = luminance(MafiaPalette.raised)
        val offenders = (schemeColors(listOf("surface", "background")))
            .filterValues { luminance(it) > ceiling + 1e-9 }
            .map { (name, color) -> "$name = ${color.hex()}" }
            .sorted()

        assertEquals(
            emptyList(),
            offenders,
            "поверхность светлее #161412 — это тональная высота, вернувшаяся через незаданную роль: $offenders",
        )
    }

    /**
     * Обратная сторона той же проверки: заливку получают ровно две вещи, и обе — не поверхность.
     * `inverseSurface` костяной намеренно (выбранная плитка — полная инверсия), и попасть
     * под потолок яркости он не должен. Тест закрепляет исключение, чтобы его не «починили».
     */
    @Test
    fun `the two filled things stay bone, and they are not surfaces`() {
        assertEquals(MafiaPalette.text, MafiaScheme.inverseSurface)
        assertEquals(MafiaPalette.ground, MafiaScheme.inverseOnSurface)
        assertEquals(MafiaPalette.text, MafiaScheme.primary)
        assertEquals(MafiaPalette.ground, MafiaScheme.onPrimary)
    }

    /**
     * `surfaceTint` не задан — значит равен `primary`, то есть костяному, и приподнятые
     * поверхности красятся в сторону цвета, который в приложении означает «выбрано».
     * `Color.Transparent` тоже не годится: при прозрачном проступает тень.
     */
    @Test
    fun `surface tint is the ground itself`() {
        assertEquals(MafiaPalette.ground, MafiaScheme.surfaceTint)
    }

    /**
     * Правило контраста (`ARCHITECTURE.md § Inert is only for what cannot be touched`): `textInert` — только для того, чего нельзя коснуться.
     * Всё, что сообщает и что можно нажать, живёт не ниже `textDim` (6.4:1).
     * Числа посчитаны к фону и подписаны в спеке; правка палитры «на глаз» их ломает молча.
     */
    @Test
    fun `text contrast against the ground is what the spec signed off`() {
        val expected = listOf(
            Triple("text", MafiaPalette.text, 15.05),
            Triple("textDim", MafiaPalette.textDim, 6.39),
            Triple("textInert", MafiaPalette.textInert, 2.77),
            Triple("border", MafiaPalette.border, 3.13),
            Triple("hairline", MafiaPalette.hairline, 1.31),
            Triple("warn", MafiaPalette.warn, 7.26),
            Triple("factionRed", MafiaPalette.factionRed, 7.57),
            Triple("factionBlack", MafiaPalette.factionBlack, 7.15),
            Triple("factionNeutral", MafiaPalette.factionNeutral, 13.94),
        )

        val drift = expected.mapNotNull { (name, color, want) ->
            val got = contrast(color, MafiaPalette.ground)
            if (kotlin.math.abs(got - want) < 0.01) null else "$name: ждали $want, вышло ${"%.2f".format(got)}"
        }

        assertEquals(emptyList(), drift, "контраст к фону разъехался: $drift")
    }

    /**
     * Нижняя граница читаемости: всё, что сообщает или нажимается, не тише `textDim`.
     * Проверяется отдельным утверждением, а не комментарием к таблице выше: таблица
     * закрепляет числа, а это — правило, ради которого числа выбраны.
     */
    @Test
    fun `everything that speaks clears the readable floor`() {
        val floor = 6.0
        val speaking = mapOf(
            "text" to MafiaPalette.text,
            "textDim" to MafiaPalette.textDim,
            "warn" to MafiaPalette.warn,
            "factionRed" to MafiaPalette.factionRed,
            "factionBlack" to MafiaPalette.factionBlack,
            "factionNeutral" to MafiaPalette.factionNeutral,
        )

        val quiet = speaking
            .filterValues { contrast(it, MafiaPalette.ground) < floor }
            .keys.sorted()

        assertEquals(emptyList(), quiet, "цвет, которым что-то сообщают, опустился ниже $floor:1 — $quiet")

        assertTrue(
            contrast(MafiaPalette.textInert, MafiaPalette.ground) < floor,
            "`textInert` перестал быть тише читаемого порога — тогда он больше не значит «нельзя коснуться»",
        )
    }

    /**
     * Шкала кеглей (`ARCHITECTURE.md § The type scale`) закрыта: ни одной ступени сверх объявленных.
     * Макеты насчитали четырнадцать размеров; лишняя ступень заводится ровно так — «здесь нужен
     * промежуточный размер», и заводится молча. Отражение по объекту, а не список руками:
     * иначе новая ступень появится мимо проверки.
     */
    @Test
    fun `the type scale is exactly the nine steps of the spec`() {
        val expected = mapOf(
            "result" to (44 to 46),
            "cue" to (34 to 38),
            "seatNumber" to (28 to 28),
            "count" to (22 to 22),
            "question" to (20 to 26),
            "body" to (17 to 24),
            "note" to (15 to 21),
            "label" to (13 to 16),
            "micro" to (11 to 14),
        )

        val actual = MafiaType::class.java.methods
            .filter { it.parameterCount == 0 && it.returnType == TextStyle::class.java }
            .associate { method ->
                val style = method.invoke(MafiaType) as TextStyle
                method.name.removePrefix("get").replaceFirstChar { it.lowercase() } to
                    (style.fontSize.sp() to style.lineHeight.sp())
            }

        assertEquals(expected, actual, "шкала кеглей разъехалась с закреплённой здесь (ARCHITECTURE.md § The type scale)")
    }

    /**
     * Роли M3 берут кегли из шкалы, а не из умолчаний Material: диалог, меню и подпись кнопки
     * рисуются не нашим кодом, и незаданная роль там — та же дыра, что незаданная поверхность.
     */
    @Test
    fun `material roles are wired to the scale`() {
        assertEquals(MafiaType.result, MafiaTypography.displaySmall)
        assertEquals(MafiaType.cue, MafiaTypography.headlineMedium)
        assertEquals(MafiaType.question, MafiaTypography.titleLarge)
        assertEquals(MafiaType.body, MafiaTypography.bodyLarge)
        assertEquals(MafiaType.note, MafiaTypography.bodyMedium)
        assertEquals(MafiaType.label, MafiaTypography.labelMedium)
        assertEquals(MafiaType.micro, MafiaTypography.labelSmall)
    }


    /**
     * Ловушка переменного шрифта: три `Font` на один файл — рабочий код, который собирается,
     * запускается и рисует все три ступени одним начертанием, если не тронуть ось `wght`.
     * Разница между 400 и 600 пропадает молча и выглядит как «шрифт просто такой».
     * Здесь проверяется именно ось, а не объявленный вес.
     */
    @Test
    fun `golos gets its three weights from the wght axis`() {
        val declared = GolosFonts.map { it as ResourceFont }

        assertEquals(
            listOf(400, 500, 600),
            declared.map { it.weight.weight },
            "в макетах ровно три веса Golos — 400, 500 и 600",
        )
        assertEquals(
            1,
            declared.map { it.resId }.distinct().size,
            "Golos переменный: все три веса берутся из одного файла",
        )

        val axes = declared.map { font ->
            font.variationSettings.settings
                .single { it.axisName == "wght" }
                .toVariationValue(null)
                .toInt()
        }
        assertEquals(
            declared.map { it.weight.weight },
            axes,
            "ось `wght` разошлась с объявленным весом — начертания будут одинаковыми, а выглядеть будет рабочим",
        )
    }

    /**
     * Plex Mono, наоборот, статический: два веса — два файла, и ось у него взять неоткуда.
     * Один файл на два веса здесь дал бы ту же тихую поломку с другой стороны.
     */
    @Test
    fun `plex mono gets its two weights from two files`() {
        val declared = PlexMonoFonts.map { it as ResourceFont }

        assertEquals(listOf(400, 500), declared.map { it.weight.weight })
        assertEquals(
            2,
            declared.map { it.resId }.distinct().size,
            "у Plex Mono веса лежат отдельными файлами — один файл на оба означал бы одно начертание",
        )
    }

    /**
     * Гарнитура проставлена везде, включая роли вне шкалы: подпись кнопки берёт `labelLarge`,
     * и не задать её значит набрать половину приложения системным шрифтом.
     *
     * Ролей тридцать, а не пятнадцать: M3 Expressive держит рядом с каждой её `Emphasized`-пару.
     * Публичный конструктор `Typography` заполняет вторую половину первой, так что все тридцать
     * обязаны оказаться нашими; проверяется это отражением, потому что вторая половина
     * `internal` и по имени из кода не достаётся.
     */
    @Test
    fun `every material role is set in Golos`() {
        val roles = Typography::class.java.methods
            .filter { it.parameterCount == 0 && it.returnType == TextStyle::class.java }
            .associate { it.name.removePrefix("get") to (it.invoke(MafiaTypography) as TextStyle) }

        assertEquals(30, roles.size, "ролей типографики Material стало не тридцать — проверка ниже уже не полна")

        val strays = roles.filterValues { it.fontFamily != Golos }.keys.sorted()
        assertEquals(emptyList(), strays, "роль набрана не Golos: $strays")
    }

    /** Цифры, стоящие в колонках, — Plex Mono; всё остальное в шкале — Golos. */
    @Test
    fun `only the column figures are monospaced`() {
        assertEquals(PlexMono, MafiaType.seatNumber.fontFamily)
        assertEquals(PlexMono, MafiaType.count.fontFamily)

        val language = listOf(
            MafiaType.result, MafiaType.cue, MafiaType.question,
            MafiaType.body, MafiaType.note, MafiaType.label, MafiaType.micro,
        )
        assertTrue(language.all { it.fontFamily == Golos }, "ступень языка набрана не Golos")
    }

    /**
     * Рабочая спека (`docs/specs/2026-08-30-visual-system.md`) назначает диалогу радиус **28**,
     * полю ввода — **12**; карточка показа роли держит свои 28 как `CARD_RADIUS` в `DealScreen.kt`
     * (против спеки её держит `DealCardTest`), лист (`RisingSheet`) — своей. В теме `Shapes` не
     * объявлены, и это не пропуск: `MafiaTheme` их не переопределяет — объявить их значило бы переписать умолчание умолчанием.
     *
     * Но зависимость от чужих умолчаний невидима, и обновление библиотеки сдвинет её молча:
     * число поедет с 28 на другое, а дифф покажет только версию в `libs.versions.toml`.
     * Проверка делает зависимость видимой — она падает не на нашей правке, а на чужой.
     *
     * Расширенные ступени M3 Expressive (`extraExtraLarge`, `largeIncreased`,
     * `extraLargeIncreased`) помечены `internal`, из нашего кода их не выставить вовсе;
     * поэтому, по спеке (`docs/specs/2026-08-30-visual-system.md`), «шкала держится на пяти открытых ступенях, а не на десяти»; страница (`ARCHITECTURE.md § Each component has its own pair of radii`) — на открытых умолчаниях Material.
     */
    @Test
    fun `the shape scale the app leans on is the one Material still ships`() {
        val shapes = Shapes()
        fun radius(shape: Shape): Float = (shape as RoundedCornerShape).topStart
            .toPx(Size(1000f, 1000f), Density(1f))

        assertEquals(4f, radius(shapes.extraSmall))
        assertEquals(8f, radius(shapes.small))
        assertEquals(12f, radius(shapes.medium), "`medium` больше не 12, как в строке «Поле ввода» спеки")
        assertEquals(16f, radius(shapes.large))
        assertEquals(28f, radius(shapes.extraLarge), "`extraLarge` больше не 28 — число строки «Лист, диалог, карточка показа роли» спеки")
    }

    private fun TextUnit.sp(): Int = value.toInt()

    private fun Color.hex(): String =
        "#%02X%02X%02X".format((red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())
}
