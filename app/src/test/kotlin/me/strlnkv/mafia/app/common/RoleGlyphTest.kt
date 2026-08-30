package me.strlnkv.mafia.app.common

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Priority
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.TargetRule

/**
 * Знаки. Три примитива несут фракцию, один модификатор несёт роль — и проверять здесь нужно
 * ровно две вещи: что знак каждой встроенной роли совпал с нарисованным в §07 макетов,
 * и что **двух одинаковых знаков не существует**. Второе не видно ни в одном диффе:
 * два `Mark.DOT` на разных ролях — это две правки в разных концах `when`, обе выглядят
 * верными по отдельности.
 */
class RoleGlyphTest {

    private val catalog = RoleCatalog.builtIn()

    private fun mark(id: RoleId) = roleMark(catalog.role(id))

    /** Знак строится по способностям, а не по имени, — вот роль, которой в каталоге нет. */
    private fun custom(
        faction: Faction,
        abilities: List<Ability> = emptyList(),
        passive: Passive = Passive.NONE,
    ) = Role(
        id = RoleId("custom"),
        name = "Провидица",
        faction = faction,
        abilities = abilities,
        passive = passive,
        wakeOrder = 45,
        builtIn = false,
    )

    private fun check(reveals: Reveals) = Ability(
        action = ActionKind.CHECK,
        reveals = reveals,
        target = TargetRule.NOT_SELF,
        cadence = Cadence.EVERY_NIGHT,
        actor = Actor.SOLO,
        priority = Priority.CHECK,
    )

    // ── Фракции ──────────────────────────────────────────────────────────────────

    @Test
    fun `фракция — это примитив, а не цвет`() {
        assertEquals(Primitive.CIRCLE, primitiveOf(Faction.RED))
        assertEquals(Primitive.DIAMOND, primitiveOf(Faction.BLACK))
        assertEquals(Primitive.TRIANGLE, primitiveOf(Faction.NEUTRAL))
    }

    /** Три примитива на три фракции — и ни одного повтора, иначе цвет остаётся единственным каналом. */
    @Test
    fun `у каждой фракции свой силуэт`() {
        val shapes = Faction.entries.map { primitiveOf(it) }
        assertEquals(shapes.size, shapes.toSet().size)
    }

    // ── Встроенные ───────────────────────────────────────────────────────────────

    /**
     * Таблица — из `foundations.html` §07, роль за ролью. Списана она туда один раз, и
     * расходиться с кодом ей нельзя: макет и приложение показывают ведущему один алфавит.
     *
     * В §07 нарисованы шестнадцать ролей — те, что были в каталоге, когда его рисовали.
     * Пять коробочных, пришедших позже, стоят отдельным списком ниже: их знак не рисовали,
     * он выведен правилом, и путать «нарисовано» с «получилось» нельзя.
     */
    @Test
    fun `знак каждой встроенной роли — тот, что нарисован`() {
        val drawn = mapOf(
            BuiltInRoles.CIVILIAN to RoleMark(Primitive.CIRCLE, Mark.NONE),
            BuiltInRoles.SHERIFF to RoleMark(Primitive.CIRCLE, Mark.DOT),
            BuiltInRoles.DOCTOR to RoleMark(Primitive.CIRCLE, Mark.CROSS),
            BuiltInRoles.BODYGUARD to RoleMark(Primitive.CIRCLE, Mark.CHEVRON),
            BuiltInRoles.DEFENDER to RoleMark(Primitive.CIRCLE, Mark.ARC),
            BuiltInRoles.IMMORTAL to RoleMark(Primitive.CIRCLE, Mark.RING),
            BuiltInRoles.SEER to RoleMark(Primitive.CIRCLE, Mark.THREE_DOTS),
            BuiltInRoles.GUNMAN to RoleMark(Primitive.CIRCLE, Mark.BAR),
            BuiltInRoles.MAYOR to RoleMark(Primitive.CIRCLE, Mark.TWO_DOTS),

            BuiltInRoles.MAFIA to RoleMark(Primitive.DIAMOND, Mark.NONE),
            BuiltInRoles.DON to RoleMark(Primitive.DIAMOND, Mark.DOT),
            BuiltInRoles.COURTESAN to RoleMark(Primitive.DIAMOND, Mark.SLASH),
            BuiltInRoles.LAWYER to RoleMark(Primitive.DIAMOND, Mark.BAR),
            BuiltInRoles.GODFATHER to RoleMark(Primitive.DIAMOND, Mark.DISGUISE, Primitive.CIRCLE),
            BuiltInRoles.SILENT to RoleMark(Primitive.DIAMOND, Mark.DASHED),

            BuiltInRoles.MANIAC to RoleMark(Primitive.TRIANGLE, Mark.NONE),
        )

        for ((id, expected) in drawn) {
            assertEquals(expected, mark(id), "знак роли «${catalog.role(id).name}»")
        }
    }

    /**
     * Пять ролей из коробочной «Мафии». В §07 их нет: знак им не рисовали, его выдало
     * правило «знак — это то, что роль делает». Таблица здесь не для сверки с макетом,
     * а чтобы правило не поменяло им знак молча.
     */
    @Test
    fun `знак коробочной роли выведен правилом, а не нарисован`() {
        val derived = mapOf(
            BuiltInRoles.BEAUTY to RoleMark(Primitive.CIRCLE, Mark.SLASH),
            BuiltInRoles.JUDGE to RoleMark(Primitive.CIRCLE, Mark.THREE_DOTS),
            BuiltInRoles.SHERIFF_SHOOTER to RoleMark(Primitive.CIRCLE, Mark.BAR),

            BuiltInRoles.THIEF to RoleMark(Primitive.DIAMOND, Mark.SLASH),
            BuiltInRoles.LAWYER_CHECKER to RoleMark(Primitive.DIAMOND, Mark.DOT),
        )

        for ((id, expected) in derived) {
            assertEquals(expected, mark(id), "знак роли «${catalog.role(id).name}»")
        }
    }

    /** Знак есть у каждой роли каталога, нарисованной или выведенной. */
    @Test
    fun `ни одна роль каталога не осталась без знака в таблицах`() {
        val listed = setOf(
            BuiltInRoles.CIVILIAN, BuiltInRoles.SHERIFF, BuiltInRoles.DOCTOR, BuiltInRoles.BODYGUARD,
            BuiltInRoles.DEFENDER, BuiltInRoles.IMMORTAL, BuiltInRoles.SEER, BuiltInRoles.GUNMAN,
            BuiltInRoles.MAYOR, BuiltInRoles.MAFIA, BuiltInRoles.DON, BuiltInRoles.COURTESAN,
            BuiltInRoles.LAWYER, BuiltInRoles.GODFATHER, BuiltInRoles.SILENT, BuiltInRoles.MANIAC,
            BuiltInRoles.BEAUTY, BuiltInRoles.JUDGE, BuiltInRoles.SHERIFF_SHOOTER,
            BuiltInRoles.THIEF, BuiltInRoles.LAWYER_CHECKER,
        )
        assertEquals(emptySet(), catalog.all.map { it.id }.toSet() - listed, "новой роли не назначили знак")
    }

    /**
     * Знак говорит, что роль делает, — и роли, делающие одно и то же, носят один знак.
     * Раньше в каталоге таких не было, и знак заодно называл роль; с приходом коробочных
     * это кончилось. Вор делает ровно то же, что путана, и требовать им разных знаков
     * значило бы требовать от алфавита сказать то, чего он не различает.
     *
     * Список закрытый и живёт здесь: **новое** совпадение обязано ронять тест. Каждая пара
     * ниже — решение, а не случайность, и цена его известна: за столом эти двое помечены
     * одинаково, а знаки нигде, кроме библиотеки, не стоят рядом, чтобы разницу заметить.
     */
    @Test
    fun `одинаковый знак носят только роли, делающие одно и то же`() {
        val known = setOf(
            // Одна механика, две игры: чёрная блокировка.
            setOf("Путана", "Вор"),
            // Чёрная проверка на точную роль. Коллективный выстрел дона знаком не считается —
            // он и есть чёрная фракция.
            setOf("Дон", "Адвокат (проверяет)"),
            // Красная проверка на точную роль. Знак не различает «раз за партию» и «каждую
            // ночь», и второй способности судьи — щита на голосовании — тоже не показывает.
            setOf("Ясновидящий", "Судья"),
            // Красный выстрел. Та же слепота к `cadence`: раз за партию против каждой ночи.
            setOf("Стрелок", "Шериф (стреляет)"),
        )

        val collisions = catalog.all
            .groupBy { roleMark(it) }
            .filterValues { it.size > 1 }
            .mapValues { (_, roles) -> roles.map { it.name }.toSet() }

        assertEquals(
            emptyList(),
            collisions.entries.filterNot { it.value in known }.map { "${it.key}: ${it.value}" },
            "разные роли получили один знак, и пара не названа известной",
        )
        assertEquals(
            emptySet(),
            known - collisions.values.toSet(),
            "пара названа известной, а знаки у неё уже разные — список пора чистить",
        )
    }

    /** Залит — значит базовая роль фракции. Всё остальное носит контур плюс добавку. */
    @Test
    fun `залитый примитив достаётся только базовой роли фракции`() {
        val plain = catalog.all.filter { roleMark(it).mark == Mark.NONE }.map { it.name }.toSet()
        assertEquals(setOf("Мирный", "Мафия", "Маньяк"), plain)
    }

    // ── Правило, а не таблица ────────────────────────────────────────────────────

    /**
     * Семнадцатая роль. Ведущий заводит «Провидицу» — красную, с проверкой на фракцию, —
     * и она обязана получить точку: она смотрит. Таблица по `RoleId` выдала бы ей голый
     * круг, неотличимый от мирного.
     */
    @Test
    fun `самодельная роль получает знак по тому, что умеет`() {
        val seer = custom(Faction.RED, abilities = listOf(check(Reveals.FACTION)))
        assertEquals(RoleMark(Primitive.CIRCLE, Mark.DOT), roleMark(seer))
        assertEquals(roleMark(catalog.role(BuiltInRoles.SHERIFF)), roleMark(seer))
    }

    @Test
    fun `самодельная роль без способностей — просто своя фракция`() {
        assertEquals(RoleMark(Primitive.TRIANGLE, Mark.NONE), roleMark(custom(Faction.NEUTRAL)))
    }

    /**
     * Пассив старше способности: крёстный стреляет со всей мафией, но носит обёртку.
     * Выстрел не отличает его ни от кого за столом, а обёртка отличает от всех.
     */
    @Test
    fun `пассив бьёт способность`() {
        val godfather = catalog.role(BuiltInRoles.GODFATHER)
        assertTrue(godfather.abilities.any { it.action == ActionKind.ATTACK })
        assertEquals(Mark.DISGUISE, roleMark(godfather).mark)
    }

    /** Обёртка знает, чем роль притворяется: крёстного проверяют красным — снаружи он круг. */
    @Test
    fun `обёртка носит чужой примитив`() {
        assertEquals(Primitive.CIRCLE, mark(BuiltInRoles.GODFATHER).disguisedAs)
        assertEquals(
            Primitive.DIAMOND,
            roleMark(custom(Faction.RED, passive = Passive.SHOWS_AS_BLACK)).disguisedAs,
            "зеркальный случай: красный, проверяющийся чёрным, прячется в ромб",
        )
    }

    @Test
    fun `чужой примитив заполнен только у обёртки`() {
        for (role in catalog.all) {
            val mark = roleMark(role)
            if (mark.mark != Mark.DISGUISE) {
                assertNull(mark.disguisedAs, "«${role.name}» ничем не притворяется")
            }
        }
    }

    /**
     * Общий выстрел мафии и одиночный выстрел маньяка — это их фракции, а не отличие внутри
     * фракции: залитый ромб уже сказал «стреляет вместе с чёрными». А выстрел красного —
     * отличие, и черту он получает.
     */
    @Test
    fun `выстрел значит разное по разные стороны стола`() {
        assertEquals(Mark.NONE, mark(BuiltInRoles.MAFIA).mark)
        assertEquals(Mark.NONE, mark(BuiltInRoles.MANIAC).mark)
        assertEquals(Mark.BAR, mark(BuiltInRoles.GUNMAN).mark)
    }

    /** Щит днём — один приём и две стороны стола, и знак у них разный. */
    @Test
    fun `защита от изгнания различает красного и чёрного`() {
        assertEquals(Mark.ARC, mark(BuiltInRoles.DEFENDER).mark)
        assertEquals(Mark.BAR, mark(BuiltInRoles.LAWYER).mark)
    }

    // ── Метка не должна быть чужим значком ───────────────────────────────────────

    /**
     * **Модификатор смещён от центра либо асимметричен** (§5). Пятое столкновение нашлось не
     * глазом, а счётом: центром метки относительно центра фигуры. Три точки в ряд стоят ровно
     * посередине и зеркальны по обеим осям — это `more_horiz`, универсальное «ещё», и на
     * карточке показа роли, которую держит игрок, оно обещает меню, которого нет. Так же
     * читаются крест по центру (`add_circle` — а знак доктора стоит в списке ролей в строке
     * рядом с «Завести роль»), две вертикальные черты («пауза») и точка (радиокнопка).
     *
     * Проверка **меряет чернила, а не смотрит на них**, и потому стережёт не сегодняшние
     * шестнадцать знаков, а любой будущий, нарисованный по привычке в центре.
     */
    @Test
    fun `метка стоит не в центре или несимметрична`() {
        val controls = catalog.all
            .map { it.name to roleMark(it) }
            .filter { (_, mark) -> mark.mark !in centredOnPurpose && looksLikeSystemControl(markInk(mark)) }
            .map { (name, mark) -> "$name (${mark.mark})" }

        assertEquals(
            emptyList(),
            controls,
            "метка стоит в центре и зеркальна по обеим осям — так выглядят системные значки: $controls",
        )
    }

    /**
     * Проверка, зелёная по недосмотру, зелена ровно так же, как проверка без утверждений.
     * Поэтому здесь — те самые знаки, какими они были до правки: счёт обязан их поймать.
     * Шеврона среди них нет намеренно: вниз он был несимметричен и меру прошёл бы — его
     * поймал глаз, узнав `expand_circle_down`.
     */
    @Test
    fun `счёт ловит знаки, какими они были до правки`() {
        val before = mapOf(
            "крест по центру — add_circle" to listOf(
                MarkInk.Line(12f, 7f, 12f, 17f),
                MarkInk.Line(7f, 12f, 17f, 12f),
            ),
            "две вертикальные черты — пауза" to listOf(
                MarkInk.Line(9.6f, 7f, 9.6f, 17f),
                MarkInk.Line(14.4f, 7f, 14.4f, 17f),
            ),
            "три точки в ряд — more_horiz" to listOf(
                MarkInk.Dot(7.4f, 12f, 1.5f),
                MarkInk.Dot(12f, 12f, 1.5f),
                MarkInk.Dot(16.6f, 12f, 1.5f),
            ),
        )

        for ((what, pieces) in before) {
            assertTrue(looksLikeSystemControl(pieces), "«$what» обязан был попасться, а счёт его пропустил")
        }
    }

    /**
     * Пустые чернила выводят знак из-под правила, и список тех, кому это позволено, закрыт:
     * это ровно те модификаторы, которые метки не рисуют вовсе, а меняют сам примитив —
     * второй контур, пунктир, вложенная фигура. Иначе новый знак сможет уйти от проверки,
     * вернув пустой список, и дифф этого не покажет.
     */
    @Test
    fun `без чернил остаются только те, кто меняет сам примитив`() {
        val blank = Mark.entries.filter { markInk(RoleMark(Primitive.CIRCLE, it)).isEmpty() }.toSet()
        assertEquals(setOf(Mark.NONE, Mark.RING, Mark.DASHED, Mark.DISGUISE), blank)
    }

    /**
     * Черта — единственный модификатор, которого счёт не судит: сплошной штрих через фигуру
     * не метка внутри неё, а пометка на ней, и значком он не читается. Одно совпадение у него
     * всё же есть — поперечная черта в круге это `remove_circle`, — и снимается оно
     * ориентацией: у красных черта стоит вдоль, у чёрных лежит поперёк ромба.
     */
    @Test
    fun `черта не ложится поперёк круга`() {
        val red = markInk(RoleMark(Primitive.CIRCLE, Mark.BAR)).single() as MarkInk.Line
        val black = markInk(RoleMark(Primitive.DIAMOND, Mark.BAR)).single() as MarkInk.Line

        assertEquals(red.points[0], red.points[2], "черта красного обязана стоять вертикально")
        assertEquals(black.points[1], black.points[3], "черта чёрного обязана лежать поперёк")
    }

    // ── Как меряются чернила ─────────────────────────────────────────────────────

    /**
     * Точку носят двое — шериф и дон, — и менять пришлось бы два знака ради одного совпадения
     * с радиокнопкой. Совпадение снимается цветом: фракционные знаки всегда цветные, а
     * системные значки в приложении `textDim`/`text` — и вообще не рисуются (§5).
     */
    private val centredOnPurpose = setOf(Mark.DOT)

    /**
     * Метка похожа на системный контрол, когда она **и** стоит в центре, **и** зеркальна по
     * обеим осям. Сплошной штрих через фигуру не судится: он не метка внутри фигуры, а
     * пометка на ней — за ним следит `черта не ложится поперёк круга`.
     */
    private fun looksLikeSystemControl(pieces: List<MarkInk>): Boolean {
        if (pieces.isEmpty() || isStrokeAcross(pieces)) return false
        val cells = inkCells(pieces)
        return isCentred(cells) && isMirrored(cells)
    }

    /** Один прямой отрезок — это штрих, а не метка. */
    private fun isStrokeAcross(pieces: List<MarkInk>): Boolean {
        val only = pieces.singleOrNull() as? MarkInk.Line ?: return false
        return only.points.size == 4
    }

    /**
     * Растр чернил: поле 24 × 24 нарезано на [CELLS] столбцов и строк, ячейка попадает
     * в множество, если её центр покрыт краской. Центры симметричны относительно 12,
     * поэтому зеркало отображает ячейку в ячейку, а не в промежуток между ними.
     */
    private fun inkCells(pieces: List<MarkInk>): Set<Int> {
        val cells = HashSet<Int>()
        for (i in 0 until CELLS) {
            for (j in 0 until CELLS) {
                if (pieces.any { covers(it, at(i), at(j)) }) cells += i * CELLS + j
            }
        }
        assertTrue(cells.isNotEmpty(), "метка без единой закрашенной ячейки — мерить нечего")
        return cells
    }

    /** Центр краски дальше половины единицы от центра фигуры — метка уже смещена. */
    private fun isCentred(cells: Set<Int>): Boolean {
        val x = cells.sumOf { at(it / CELLS) } / cells.size
        val y = cells.sumOf { at(it % CELLS) } / cells.size
        return hypot(x - GLYPH_CENTRE, y - GLYPH_CENTRE) <= OFF_CENTRE
    }

    /**
     * Зеркальна по обеим осям. С допуском в сотую долю краски: измеренная симметрия — это
     * про фигуру, а не про то, легла ли крайняя ячейка растра по ту или эту сторону.
     */
    private fun isMirrored(cells: Set<Int>): Boolean {
        val mirrored = listOf(
            cells.map { (CELLS - 1 - it / CELLS) * CELLS + it % CELLS }.toSet(),
            cells.map { (it / CELLS) * CELLS + (CELLS - 1 - it % CELLS) }.toSet(),
        )
        return mirrored.all { (it - cells).size + (cells - it).size <= cells.size * MIRROR_SLACK }
    }

    /** Центр ячейки растра в системе 24 × 24. */
    private fun at(index: Int): Double = (index + 0.5) * GLYPH_FIELD / CELLS

    private fun covers(piece: MarkInk, x: Double, y: Double): Boolean = when (piece) {
        is MarkInk.Dot -> hypot(x - piece.x, y - piece.y) <= piece.radius

        is MarkInk.Line -> (0 until piece.points.size - 2 step 2).any { i ->
            distanceToSegment(
                x, y,
                piece.points[i].toDouble(), piece.points[i + 1].toDouble(),
                piece.points[i + 2].toDouble(), piece.points[i + 3].toDouble(),
            ) <= GLYPH_STROKE / 2
        }

        is MarkInk.Arc -> {
            val away = hypot(x - piece.cx, y - piece.cy)
            val angle = (Math.toDegrees(atan2(y - piece.cy, x - piece.cx)) + 360.0) % 360.0
            val from = (piece.fromDegrees.toDouble() + 360.0) % 360.0
            val turned = (angle - from + 360.0) % 360.0
            abs(away - piece.radius) <= GLYPH_STROKE / 2 && turned <= piece.sweepDegrees
        }
    }

    private fun distanceToSegment(x: Double, y: Double, x1: Double, y1: Double, x2: Double, y2: Double): Double {
        val dx = x2 - x1
        val dy = y2 - y1
        val length = dx * dx + dy * dy
        val t = if (length == 0.0) 0.0 else (((x - x1) * dx + (y - y1) * dy) / length).coerceIn(0.0, 1.0)
        return hypot(x - (x1 + t * dx), y - (y1 + t * dy))
    }

    // ── Где знаку роли можно появляться ──────────────────────────────────────────

    /**
     * **На плитке места знака роли нет никогда** (§5). Плитка 72 dp читается через плечо
     * соседа, а роль — ровно то содержимое, которое читать через плечо нельзя. Проверяется
     * исходный текст: запрет сформулирован про то, чего в файле не должно быть, и появиться
     * там знак может одной строкой, которая в диффе выглядит улучшением.
     */
    @Test
    fun `плитка места не носит знака роли`() {
        val text = source("common/SeatGrid.kt").readText()

        for (forbidden in listOf("RoleGlyph", "roleMark")) {
            assertTrue(
                forbidden !in text,
                "`$forbidden` появился в плитке места: она читается через плечо соседа",
            )
        }
    }

    /**
     * Список закрыт: карточка показа роли, доска, редактор ролей (список и форма). Все они
     * либо в руках одного человека, либо после конца партии. Четвёртая поверхность — это
     * решение, а не случайность, и назвать её придётся здесь.
     */
    @Test
    fun `знак роли зовут только три поверхности`() {
        val callers = sources
            .filter { it.name != "RoleGlyph.kt" && "RoleGlyph(" in it.readText() }
            .map { it.name }
            .toSortedSet()

        assertEquals(
            sortedSetOf("DealScreen.kt", "NightBoard.kt", "RoleEditorScreen.kt", "RoleListScreen.kt"),
            callers,
        )
    }

    private val sourceRoot: java.io.File = run {
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !java.io.File(dir, SOURCE_PATH).isDirectory) {
            dir = dir.parentFile
        }
        java.io.File(dir ?: java.io.File("."), SOURCE_PATH)
    }

    private val sources: List<java.io.File> =
        sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun source(path: String): java.io.File = java.io.File(sourceRoot, path).also {
        assertTrue(it.isFile, "не найден ${it.path} — проверка смотрит в пустоту")
    }

    /** Тест, не нашедший исходников, зелен по той же причине, по какой зелен тест без утверждений. */
    @Test
    fun `проверка правда видит исходники`() {
        assertTrue(sources.size >= 20, "в $SOURCE_PATH нашлось всего ${sources.size} файлов")
        assertTrue(sources.any { it.name == "RoleGlyph.kt" })
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"

        /** Растр знака: 96 ячеек на 24 единицы — четверть единицы, шестая доля обводки. */
        const val CELLS = 96

        /** Насколько центр краски должен отойти от центра фигуры, чтобы это было смещение. */
        const val OFF_CENTRE = 0.5

        /** Допуск симметрии — сотая доля краски. */
        const val MIRROR_SLACK = 0.01
    }
}
