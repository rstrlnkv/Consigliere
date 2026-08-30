package me.strlnkv.mafia.app.common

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

    // ── Шестнадцать встроенных ───────────────────────────────────────────────────

    /**
     * Таблица — из `foundations.html` §07, роль за ролью. Списана она туда один раз, и
     * расходиться с кодом ей нельзя: макет и приложение показывают ведущему один алфавит.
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
            BuiltInRoles.MAYOR to RoleMark(Primitive.CIRCLE, Mark.TWO_BARS),

            BuiltInRoles.MAFIA to RoleMark(Primitive.DIAMOND, Mark.NONE),
            BuiltInRoles.DON to RoleMark(Primitive.DIAMOND, Mark.DOT),
            BuiltInRoles.COURTESAN to RoleMark(Primitive.DIAMOND, Mark.SLASH),
            BuiltInRoles.LAWYER to RoleMark(Primitive.DIAMOND, Mark.BAR),
            BuiltInRoles.GODFATHER to RoleMark(Primitive.DIAMOND, Mark.DISGUISE, Primitive.CIRCLE),
            BuiltInRoles.SILENT to RoleMark(Primitive.DIAMOND, Mark.DASHED),

            BuiltInRoles.MANIAC to RoleMark(Primitive.TRIANGLE, Mark.NONE),
        )

        assertEquals(catalog.all.size, drawn.size, "в каталоге ролей стало больше, чем нарисовано знаков")
        for ((id, expected) in drawn) {
            assertEquals(expected, mark(id), "знак роли «${catalog.role(id).name}»")
        }
    }

    /**
     * Шестнадцать ролей — шестнадцать знаков. Совпавшая пара означала бы, что за столом
     * два разных человека помечены одинаково, а поймать это глазом нельзя: знаки не стоят
     * рядом нигде, кроме библиотеки ролей.
     */
    @Test
    fun `двух одинаковых знаков не существует`() {
        val marks = catalog.all.associate { it.name to roleMark(it) }
        val collisions = marks.entries
            .groupBy { it.value }
            .filterValues { it.size > 1 }
            .map { (mark, roles) -> "$mark: ${roles.map { it.key }}" }

        assertEquals(emptyList(), collisions, "разные роли получили один знак: $collisions")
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
    }
}
