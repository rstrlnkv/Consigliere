package me.strlnkv.mafia.app.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.theme.MafiaPalette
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
 * три вещи: что три примитива **излучают поровну**, что знак каждой встроенной роли совпал
 * с нарисованным в §07 макетов, и что **двух одинаковых знаков не существует**. Последнее
 * не видно ни в одном диффе: два `Mark.DOT` на разных ролях — это две правки в разных концах
 * `when`, обе выглядят верными по отдельности.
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

    // ── Свет, а не площадь и не габарит ──────────────────────────────────────────

    /**
     * **Уравнивать надо излучаемый свет** (§07 макетов). Это третья редакция размеров, и она чинит
     * не ту ошибку, что вторая: сначала ромб был крупнее круга габаритом, потом тусклее его
     * площадью, а теперь уравнены не фигуры, а свет — потому что жёлтый вдвое светлее
     * и синего, и красного, и равные площади сделали бы нейтралов самым ярким пятном экрана.
     *
     * Считается по палитре, а не по записанному числу: правка цвета фракции обязана здесь
     * упасть, иначе она молча вернёт разный вес.
     */
    @Test
    fun `три примитива излучают одинаковый свет`() {
        val light = Primitive.entries.associateWith { emittedLight(it) }
        val spread = light.values.max() / light.values.min()

        assertTrue(
            spread <= 1.01,
            "свет знаков разошёлся больше чем на процент: ${light.map { (k, v) -> "$k ${"%.2f".format(v)}" }}",
        )
    }

    /**
     * Мера, которая не считается зря: одинаковый габарит даёт **разный** свет. Это ровно та
     * ошибка, из-за которой чёрные были сперва крупнее красных, а потом тусклее, — и если
     * долевые константы кто-то однажды «упростит» до половины рамки, упасть должно здесь.
     */
    @Test
    fun `равный габарит равного света не даёт`() {
        val byBoundingBox = Primitive.entries.associateWith { primitive ->
            // Фигура в габарит рамки: круг диаметром в рамку, ромб диагональю в рамку.
            val blown = when (primitive) {
                Primitive.CIRCLE -> 0.5f / CIRCLE_RADIUS
                Primitive.DIAMOND -> 0.5f / DIAMOND_REACH
                Primitive.TRIANGLE -> 0.5f / TRIANGLE_HALF_WIDTH
            }
            emittedLight(primitive) * blown * blown
        }

        assertTrue(
            byBoundingBox.values.max() / byBoundingBox.values.min() > 1.5,
            "габаритная посадка вдруг стала равной по свету — тогда и мера, и правка ни о чём",
        )
    }

    /** Ромб упирается в рамку первым — он и задаёт уровень, а круг с треугольником спускаются к нему. */
    @Test
    fun `уровень задаёт ромб`() {
        assertEquals(0.5f, DIAMOND_REACH, 0.011f, "ромб обязан доставать до края рамки")
        assertTrue(CIRCLE_RADIUS < 0.5f && TRIANGLE_HALF_WIDTH < 0.5f)
    }

    /**
     * Треугольник посажен **по центроиду, а не по рамке**: центр тяжести равнобедренного
     * треугольника лежит на трети высоты от основания, и посадка по рамке роняла его
     * в строке списка ниже соседей.
     */
    @Test
    fun `треугольник сидит на центроиде`() {
        assertEquals(TRIANGLE_APEX, 2f * TRIANGLE_BASE, 0.0015f)
    }

    // ── Шестнадцать встроенных ───────────────────────────────────────────────────

    /**
     * Таблица — из [[design/foundations.html]] §07, роль за ролью. Списана она туда один раз, и
     * расходиться с кодом ей нельзя: макет и приложение показывают ведущему один алфавит.
     *
     * В §07 макетов нарисованы шестнадцать ролей — те, что были в каталоге, когда его рисовали.
     * Пять коробочных, пришедших позже, стоят отдельным списком ниже: их знак не рисовали,
     * он выведен правилом, и путать «нарисовано» с «получилось» нельзя.
     */
    @Test
    fun `знак каждой встроенной роли — тот, что нарисован`() {
        val drawn = mapOf(
            BuiltInRoles.CIVILIAN to RoleMark(Primitive.CIRCLE, Mark.NONE),
            BuiltInRoles.SHERIFF to RoleMark(Primitive.CIRCLE, Mark.DOT),
            BuiltInRoles.SEER to RoleMark(Primitive.CIRCLE, Mark.DOT_DEEPER),
            BuiltInRoles.DOCTOR to RoleMark(Primitive.CIRCLE, Mark.CROSS),
            BuiltInRoles.BODYGUARD to RoleMark(Primitive.CIRCLE, Mark.SEGMENT_BOTTOM),
            BuiltInRoles.DEFENDER to RoleMark(Primitive.CIRCLE, Mark.SEGMENT_TOP),
            BuiltInRoles.IMMORTAL to RoleMark(Primitive.CIRCLE, Mark.HEAVY),
            BuiltInRoles.GUNMAN to RoleMark(Primitive.CIRCLE, Mark.SPARK),
            BuiltInRoles.MAYOR to RoleMark(Primitive.CIRCLE, Mark.PAIR),

            BuiltInRoles.MAFIA to RoleMark(Primitive.DIAMOND, Mark.NONE),
            BuiltInRoles.DON to RoleMark(Primitive.DIAMOND, Mark.DOT),
            BuiltInRoles.COURTESAN to RoleMark(Primitive.DIAMOND, Mark.STRIKE),
            BuiltInRoles.LAWYER to RoleMark(Primitive.DIAMOND, Mark.SEGMENT_TOP),
            BuiltInRoles.GODFATHER to RoleMark(Primitive.DIAMOND, Mark.NESTED, Primitive.CIRCLE),
            BuiltInRoles.SILENT to RoleMark(Primitive.DIAMOND, Mark.BROKEN),

            BuiltInRoles.MANIAC to RoleMark(Primitive.TRIANGLE, Mark.NONE),
        )

        for ((id, expected) in drawn) {
            assertEquals(expected, mark(id), "знак роли «${catalog.role(id).name}»")
        }
    }

    /**
     * Пять ролей из коробочной «Мафии». В §07 макетов их нет: знак им не рисовали, его выдало
     * правило «знак — это то, что роль делает». Таблица здесь не для сверки с макетом,
     * а чтобы правило не поменяло им знак молча.
     */
    @Test
    fun `знак коробочной роли выведен правилом, а не нарисован`() {
        val derived = mapOf(
            BuiltInRoles.BEAUTY to RoleMark(Primitive.CIRCLE, Mark.STRIKE),
            BuiltInRoles.JUDGE to RoleMark(Primitive.CIRCLE, Mark.DOT_DEEPER),
            BuiltInRoles.SHERIFF_SHOOTER to RoleMark(Primitive.CIRCLE, Mark.SPARK),

            BuiltInRoles.THIEF to RoleMark(Primitive.DIAMOND, Mark.STRIKE),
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
     *
     * **У каждой пары записана причина** — иначе через полгода список из четырёх строк
     * читается одинаково и там, где решение принято, и там, где сдались. Причина не подпись:
     * она [считается][sameGlyphReason] по каталогу и сверяется с записанной, поэтому пара,
     * переехавшая из «делают одно и то же» в «алфавит не различает», роняет тест так же,
     * как новое совпадение.
     */
    @Test
    fun `одинаковый знак носят только роли, делающие одно и то же`() {
        val known = mapOf(
            // Одна механика, две игры: чёрная блокировка. Вор блокирует тем же способом,
            // что и путана, — знак честно говорит «это то же самое».
            setOf("Courtesan", "Thief") to SameGlyph.SAME_DEED,
            // Чёрная проверка. Прежде эта пара стояла как «делают одно и то же»: оба
            // узнавали точную роль. Теперь дон ищет **только шерифа** и получает «да или
            // нет», а адвокат по-прежнему видит роль целиком — дела разные, и пара переехала
            // на границу алфавита. Знак различает **вид** действия (проверка), а не то,
            // что именно она показывает: `reveals` в алфавит не входит, и требовать
            // от него этого различия значило бы заводить знак под каждое поле способности.
            setOf("Don", "Lawyer (checks)") to SameGlyph.ALPHABET_BLIND,
            // Красная проверка на точную роль. Роли **разные**: ясновидящий смотрит раз
            // за партию, судья — каждую ночь и вдобавок снимает с суда. Ни `cadence`,
            // ни вторая способность в знак не идут ([[signs-and-glyphs#A sign follows what the role does]]), и это не решение про эту пару,
            // а граница алфавита.
            setOf("Seer", "Judge") to SameGlyph.ALPHABET_BLIND,
            // Красный выстрел. Та же слепота к `cadence`: раз за партию против каждой ночи.
            setOf("Gunman", "Sheriff (shoots)") to SameGlyph.ALPHABET_BLIND,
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
            known.keys - collisions.values.toSet(),
            "пара названа известной, а знаки у неё уже разные — список пора чистить",
        )

        for ((pair, written) in known) {
            val (first, second) = pair.map { name -> catalog.all.first { it.name == name } }
            assertEquals(
                written,
                sameGlyphReason(first, second),
                "у пары $pair записана причина «${written.why}», а по каталогу выходит другая",
            )
        }
    }

    /**
     * «Делают одно и то же» — утверждение проверяемое, а не вежливость: если фракция,
     * пассив и [деяния][deeds] совпали, знак **обязан** совпасть, потому что больше
     * `roleMark` ничего не читает. Тогда причина у пары одна, и она не про алфавит.
     */
    @Test
    fun `совпавшие деяния дают совпавший знак`() {
        val sameDeed = catalog.all
            .groupBy { Triple(it.faction, it.passive, deeds(it)) }
            .values
            .filter { it.size > 1 }

        assertTrue(sameDeed.isNotEmpty(), "в каталоге не осталось пар с одинаковыми деяниями")
        for (group in sameDeed) {
            assertEquals(
                1,
                group.map(::roleMark).toSet().size,
                "роли ${group.map { it.name }} делают одно и то же, а знаки у них разные",
            )
        }
    }

    /**
     * **«Алфавит не различает» — тоже утверждение, а не пожатие плечами.** Добавку решают
     * ровно три поля ведущей способности: что роль делает, что открывает и по какому правилу
     * выбирает цель. У такой пары эти три совпадают, а расходится то, чего алфавит не кодирует
     * вовсе, — `cadence` и вторая способность.
     */
    @Test
    fun `алфавит не различает — значит слепота названа полем, а не настроением`() {
        val blind = listOf(
            setOf("Seer", "Judge"),
            setOf("Gunman", "Sheriff (shoots)"),
        )

        for (pair in blind) {
            val (first, second) = pair.map { name -> catalog.all.first { it.name == name } }
            assertEquals(
                alphabetReads(first),
                alphabetReads(second),
                "пара $pair названа неразличимой, а алфавит их как раз различает",
            )
            assertTrue(
                deeds(first) != deeds(second),
                "пара $pair делает одно и то же — тогда причина не «алфавит не различает»",
            )
        }
    }

    /**
     * **У алфавита нет союза «и».** Правило обещает «примитив плюс **один** модификатор»,
     * и роль с двумя способностями ломает не пару, а саму посылку. Правило до границы:
     * знак показывает ту способность, **в чьей декаде `wakeOrder` роль стоит**, — ту,
     * с которой ведущий встречает её ночью и в ленте фаз. Оно детерминированное, ничего
     * не выдумывает и не спрашивает, какую способность считать главной.
     *
     * Правило **на** границе: когда роль с двумя способностями появится третьей, алфавит
     * **пересматривается, а не латается**. Латание означало бы вторую ось, а вторая ось —
     * конец «трёх плюс правила». Поэтому список закреплён числом: третья роль роняет тест,
     * и решение принимается в тот момент, а не задним числом по жалобе.
     */
    @Test
    fun `две способности носят ровно две роли, и знак берётся из декады wakeOrder`() {
        val twoDeeds = catalog.all.filter { deeds(it).size > 1 }

        assertEquals(
            setOf("Beauty", "Judge"),
            twoDeeds.map { it.name }.toSet(),
            "у алфавита нет союза «и»: третья роль с двумя способностями — повод пересмотреть его",
        )

        for (role in twoDeeds) {
            val decade = WAKE_DECADE[role.wakeOrder / 10]
            assertTrue(
                decade != null,
                "роль «${role.name}» просыпается в декаде ${role.wakeOrder / 10}0, " +
                    "а чем эта декада занята — не записано",
            )
            assertEquals(
                decade,
                deeds(role).first().action,
                "знак роли «${role.name}» показывает не ту способность, в чьей декаде она стоит",
            )
        }
    }

    /**
     * Почему две роли носят один знак. Разница настоящая: в одном случае знак сказал
     * **правду о них** — механика одна, и разводить её значило бы требовать от алфавита
     * сказать то, чего нет; в другом роли различаются, но различие лежит вне алфавита,
     * и пара стоит **на границе словаря**, а не в его середине.
     */
    private enum class SameGlyph(val why: String) {
        SAME_DEED("делают одно и то же"),
        ALPHABET_BLIND("алфавит не различает"),
    }

    /**
     * Способности, которыми роль отличается **внутри своей фракции**. Базовый выстрел
     * фракции выброшен: залитый ромб уже сказал «стреляет вместе с чёрными», и считать его
     * отличием значило бы развести дона с адвокатом-проверяющим там, где их разводить нечем.
     * Правило то же, которым живёт `markOf`, — иначе причина считалась бы не по тому,
     * по чему рисуется знак.
     */
    private fun deeds(role: Role): List<Ability> = role.abilities.filterNot { ability ->
        when (role.faction) {
            Faction.BLACK -> ability.action == ActionKind.ATTACK && ability.actor == Actor.FACTION
            Faction.NEUTRAL -> ability.action == ActionKind.ATTACK && ability.actor == Actor.SOLO
            Faction.RED -> false
        }
    }

    /** Три поля ведущей способности, из которых и собирается добавка ([[signs-and-glyphs#A sign follows what the role does]]). */
    private fun alphabetReads(role: Role): Triple<ActionKind?, Reveals?, TargetRule?> =
        deeds(role).firstOrNull().let { Triple(it?.action, it?.reveals, it?.target) }

    /**
     * Причина совпадения, посчитанная по каталогу: роли делают одно и то же — или знак
     * не видит того, чем они различаются.
     */
    private fun sameGlyphReason(first: Role, second: Role): SameGlyph =
        if (first.faction == second.faction &&
            first.passive == second.passive &&
            deeds(first) == deeds(second)
        ) {
            SameGlyph.SAME_DEED
        } else {
            SameGlyph.ALPHABET_BLIND
        }

    /**
     * Залитый сегмент — единственная добавка, работающая **через фракции**: заступник
     * и адвокат носят одну форму с одним смыслом, а разводит их примитив. Отсюда
     * и требование: одна и та же добавка на разных примитивах — это не столкновение.
     */
    @Test
    fun `щит днём — одна форма по обе стороны стола`() {
        assertEquals(Mark.SEGMENT_TOP, mark(BuiltInRoles.DEFENDER).mark)
        assertEquals(Mark.SEGMENT_TOP, mark(BuiltInRoles.LAWYER).mark)
        assertTrue(mark(BuiltInRoles.DEFENDER).primitive != mark(BuiltInRoles.LAWYER).primitive)
    }

    /** Залит — значит базовая роль фракции. Всё остальное носит контур плюс добавку. */
    @Test
    fun `залитый примитив достаётся только базовой роли фракции`() {
        val plain = catalog.all.filter { roleMark(it).mark == Mark.NONE }.map { it.name }.toSet()
        assertEquals(setOf("Civilian", "Mafia", "Maniac"), plain)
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
     * Пассив старше способности: крёстный стреляет со всей мафией, но носит вложенный
     * примитив. Выстрел не отличает его ни от кого за столом, а вложение отличает от всех.
     */
    @Test
    fun `пассив бьёт способность`() {
        val godfather = catalog.role(BuiltInRoles.GODFATHER)
        assertTrue(godfather.abilities.any { it.action == ActionKind.ATTACK })
        assertEquals(Mark.NESTED, roleMark(godfather).mark)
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
            if (mark.mark != Mark.NESTED) {
                assertNull(mark.disguisedAs, "«${role.name}» ничем не притворяется")
            }
        }
    }

    /**
     * Общий выстрел мафии и одиночный выстрел маньяка — это их фракции, а не отличие внутри
     * фракции: залитый ромб уже сказал «стреляет вместе с чёрными». А выстрел красного —
     * отличие, и штрих он получает.
     */
    @Test
    fun `выстрел значит разное по разные стороны стола`() {
        assertEquals(Mark.NONE, mark(BuiltInRoles.MAFIA).mark)
        assertEquals(Mark.NONE, mark(BuiltInRoles.MANIAC).mark)
        assertEquals(Mark.SPARK, mark(BuiltInRoles.GUNMAN).mark)
    }

    // ── Метка не должна быть чужим значком ───────────────────────────────────────

    /**
     * **Модификатор смещён от центра либо асимметричен** ([[signs-and-glyphs#A modifier sits off centre or is asymmetric]]). Восьмое столкновение нашлось
     * не глазом, а счётом: центром метки относительно центра фигуры. Так читаются крест
     * по центру (`add_circle` — а знак доктора стоит в списке ролей в строке рядом
     * с «Завести роль»), две вертикальные черты («пауза»), точка (радиокнопка), три точки
     * в ряд (`more_horiz`) и кольцо в кольце (`trip_origin`).
     *
     * Проверка **меряет чернила, а не смотрит на них**, и потому стережёт не сегодняшние
     * шестнадцать знаков, а любой будущий, нарисованный по привычке в центре. Порог взят
     * из правила дословно: 2 dp в отрисовке 20 dp.
     */
    @Test
    fun `метка стоит не в центре или несимметрична`() {
        val controls = catalog.all
            .map { it.name to roleMark(it) }
            .filter { (_, mark) -> looksLikeSystemControl(mark.primitive, markInk(mark)) }
            .map { (name, mark) -> "$name (${mark.mark})" }

        assertEquals(
            emptyList(),
            controls,
            "метка стоит в центре и зеркальна по обеим осям — так выглядят системные значки: $controls",
        )
    }

    /**
     * Проверка, зелёная по недосмотру, зелена ровно так же, как проверка без утверждений.
     * Поэтому здесь — те самые знаки, какими они были до правок: счёт обязан их поймать.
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
            "точка по центру — радиокнопка" to listOf(MarkInk.Dot(12f, 12f, 3.3f)),
        )

        for ((what, pieces) in before) {
            assertTrue(
                looksLikeSystemControl(Primitive.CIRCLE, pieces),
                "«$what» обязан был попасться, а счёт его пропустил",
            )
        }
    }

    /**
     * Пустые чернила выводят знак из-под правила, и список тех, кому это позволено, закрыт:
     * это ровно те модификаторы, которые метки не рисуют вовсе, а меняют сам примитив —
     * утолщённый контур, разорванный контур, вложенная фигура. Иначе новый знак сможет уйти
     * от проверки, вернув пустой список, и дифф этого не покажет.
     */
    @Test
    fun `без чернил остаются только те, кто меняет сам примитив`() {
        val blank = Mark.entries.filter { markInk(RoleMark(Primitive.CIRCLE, it)).isEmpty() }.toSet()
        assertEquals(setOf(Mark.NONE, Mark.HEAVY, Mark.BROKEN, Mark.NESTED), blank)
    }

    /**
     * **Пунктира в наборе нет.** На 20 dp он давал 2.5 периода на грань ромба, у каждого угла
     * своя фаза, и угол — ровно то, чем ромб отличается от круга, — выпадал в пустоту.
     * Проверяется исходный текст: вернуться пунктир может одной строкой, которая в диффе
     * выглядит как «сделал контур легче».
     */
    @Test
    fun `пунктира в наборе нет`() {
        val text = source("common/RoleGlyph.kt").readText()
        for (forbidden in listOf("PathEffect", "dashPathEffect")) {
            assertTrue(forbidden !in text, "`$forbidden` вернулся в знаки: у каждого угла своя фаза")
        }
    }

    /**
     * Угол сквозного штриха выбран не на глаз: диагональ 45° параллельна граням ромба и даёт
     * три параллельные полоски вместо перечёркивания, а вертикаль делит ромб пополам
     * и читается как «два». Работает только крутой наклон, не совпадающий ни с гранью,
     * ни с осью.
     */
    @Test
    fun `сквозной штрих не идёт ни по грани, ни по оси`() {
        val strike = markInk(RoleMark(Primitive.DIAMOND, Mark.STRIKE)).single() as MarkInk.Line
        val run = abs(strike.points[2] - strike.points[0])
        val rise = abs(strike.points[3] - strike.points[1])

        assertTrue(run > 0f, "вертикаль делит ромб пополам и читается как «два»")
        assertTrue(rise / run > 2f, "наклон 45° параллелен граням ромба и даёт полоски вместо перечёркивания")
    }

    /**
     * Пара точек мэра — это **пара**, и она обязана оставаться парой на самой низкой плотности.
     * Зазор между точками был 1.10 dp: один пиксель на mdpi, который сглаживание сливает
     * в одно широкое пятно, и «два голоса» превращались в «что-то внизу».
     */
    @Test
    fun `пара точек мэра не сливается в пятно`() {
        val dots = markInk(RoleMark(Primitive.CIRCLE, Mark.PAIR)).map { it as MarkInk.Dot }
        assertEquals(2, dots.size)

        val gap = (abs(dots[0].x - dots[1].x) - dots[0].radius - dots[1].radius) * DP_PER_UNIT
        assertTrue(gap >= 2.0, "между точками мэра $gap dp — на mdpi это меньше двух пикселей")
    }

    /**
     * Разрыв контура тихушника — единственное, чем он отличается от прочей мафии, и **колпачки
     * его съедают**: круглый удлиняет штрих на половину толщины с каждой стороны, то есть
     * отнимает у разрыва целую толщину обводки. Раньше это было 37 % разрыва.
     */
    @Test
    fun `колпачки не съедают разрыв контура`() {
        assertEquals(StrokeCap.Butt, CONTOUR_CAP, "круглый колпачок отъедает у разрыва обводку с двух сторон")

        val eatenByRoundCaps = GLYPH_STROKE / CONTOUR_GAP
        assertTrue(eatenByRoundCaps > 0.25f, "проверка ни о чём: колпачки и не отъедали ничего заметного")
        assertTrue((CONTOUR_GAP - GLYPH_STROKE) * DP_PER_UNIT >= 3.0, "разрыв слишком узок даже без колпачков")
    }

    /**
     * **Обводка ложится целым числом пикселей.** Полторы единицы поля в отрисовке 20 dp —
     * это 1.25 dp, то есть ровно 2.5 пикселя на xhdpi; половина пикселя размазывается
     * на три, и контурный штрих становится серым вместо контурного.
     */
    @Test
    fun `обводка ложится целыми пикселями`() {
        for (dp in listOf(16, 20, 24, 28, 34, 64)) {
            for (density in listOf(1f, 1.5f, 2f, 2.625f, 3f, 3.5f, 4f)) {
                val unit = dp * density / GLYPH_FIELD
                val width = glyphStrokePx(GLYPH_STROKE, unit)
                assertEquals(width, width.toInt().toFloat(), "обводка $width px при $dp dp и плотности $density")
                assertTrue(width >= 1f, "обводка тоньше пикселя при $dp dp и плотности $density")
            }
        }
    }

    /**
     * **Ниже 16 dp знак роли не рисуется.** Прошлая редакция утверждала, что он читается
     * на 8 dp; это арифметически неверно — на 8 dp сама обводка равна половине пикселя
     * на mdpi, и контур пропадает раньше метки внутри него.
     */
    @Test
    fun `ниже шестнадцати dp знак не рисуется`() {
        assertEquals(16.dp, ROLE_GLYPH_MIN)
        assertTrue(glyphStrokePx(GLYPH_STROKE, 8f / GLYPH_FIELD) >= 1f)
    }

    /**
     * **Знак приложения — ромб внутри круга.** Крёстный строился ровно так же и был лаунчером
     * на карточке роли: игрок читал не «крёстный», а имя приложения. Отличает его сдвиг —
     * и сдвиг обязан быть виден на целевом размере, а не в макете.
     */
    @Test
    fun `вложенный примитив не повторяет знак приложения`() {
        val shift = hypot(NESTED_SHIFT.toDouble(), NESTED_SHIFT.toDouble()) * DP_PER_UNIT
        assertTrue(shift >= 2.0, "вложенная фигура отъехала от центра всего на $shift dp")
        assertTrue(NESTED_SCALE < 0.5f, "вложенная фигура обязана быть заметно меньше внешней")
    }

    /**
     * Залитый сегмент — одна доля площади во всех трёх примитивах. Не для красоты: «закрывает»
     * обязано светить одинаково и в круге, и в ромбе, иначе заступник ярче адвоката ровно
     * на разницу форм. Доля считается растром, а не формулой, — той же мерой, что и метки.
     */
    @Test
    fun `залитый сегмент — одна доля во всех примитивах`() {
        for (primitive in Primitive.entries) {
            for (top in listOf(true, false)) {
                val share = segmentShare(primitive, top)
                assertEquals(
                    SEGMENT_SHARE.toDouble(),
                    share,
                    0.001,
                    "$primitive ${if (top) "сверху" else "снизу"}: сегмент занял $share доли",
                )
            }
        }
    }

    // ── Как меряются чернила ─────────────────────────────────────────────────────

    /**
     * Метка похожа на системный контрол, когда она **и** стоит в центре, **и** зеркальна
     * по обеим осям. Штрих, выходящий за примитив, не судится: он не замкнутая метка внутри
     * фигуры, а перечёркивание — за ним следит `сквозной штрих не идёт ни по грани, ни по оси`.
     */
    private fun looksLikeSystemControl(primitive: Primitive, pieces: List<MarkInk>): Boolean {
        if (pieces.isEmpty() || leavesPrimitive(primitive, pieces)) return false
        val cells = inkCells(pieces)
        return isCentred(cells) && isMirrored(cells)
    }

    /** Один отрезок, оба конца которого лежат вне фигуры, — перечёркивание, а не метка. */
    private fun leavesPrimitive(primitive: Primitive, pieces: List<MarkInk>): Boolean {
        val only = pieces.singleOrNull() as? MarkInk.Line ?: return false
        if (only.points.size != 4) return false
        return (0 until 4 step 2).all { i ->
            !insidePrimitive(
                primitive,
                only.points[i] - GLYPH_CENTRE,
                only.points[i + 1] - GLYPH_CENTRE,
                GLYPH_FRAME,
            )
        }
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

    /** Центр краски ближе 2 dp к центру фигуры — метка ещё не смещена. */
    private fun isCentred(cells: Set<Int>): Boolean {
        val x = cells.sumOf { at(it / CELLS) } / cells.size
        val y = cells.sumOf { at(it % CELLS) } / cells.size
        return hypot(x - GLYPH_CENTRE, y - GLYPH_CENTRE) * DP_PER_UNIT <= OFF_CENTRE_DP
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

        is MarkInk.Segment -> insideCell(piece.primitive, x, y, piece.frame) &&
            if (piece.top) y <= piece.chord else y >= piece.chord
    }

    private fun insideCell(primitive: Primitive, x: Double, y: Double, frame: Float): Boolean =
        insidePrimitive(primitive, (x - GLYPH_CENTRE).toFloat(), (y - GLYPH_CENTRE).toFloat(), frame)

    /**
     * Какую долю примитива занял его залитый сегмент. Считается площадями заново, а не тем
     * же кодом, что и рисует: растр здесь врал бы на 2 % — хорда горизонтальна, и она всегда
     * садится между рядами ячеек в одну и ту же сторону.
     *
     * **Не возвращай сюда растровый счёт.** Он выглядит честнее — «считаем то, что рисуется», —
     * и в этом ловушка: у него есть предпочтительный ответ. Смещение в 2.4 % не шум, оно
     * не усредняется по прогонам и всегда в одну сторону, а проверяется им геометрия,
     * специально выбранная горизонтальной. Мера, у которой есть любимый ответ, тихо
     * подтверждает то, что должна опровергать.
     *
     * Общее правило, а не про сегмент: **у любой меры с фиксированной сеткой есть
     * предпочтительный ответ, когда проверяемая геометрия выровнена по этой сетке.**
     * Хорда горизонтальна, ячейки прямоугольны — совпадение конструктивное, а не случайное.
     * Считать растром можно то, что сетке не параллельно; всё остальное — аналитически.
     *
     * Тот же класс ошибки: площадь треугольника, взятая по габаритной рамке вместо самой
     * фигуры, завышает её на 7 % — вершина сидит не на краю рамки. [primitiveArea] считает
     * по фигуре; если однажды покажется, что габаритами проще, вспомни это число.
     */
    private fun segmentShare(primitive: Primitive, top: Boolean): Double {
        val away = abs(segmentChord(primitive, GLYPH_FRAME, top) - GLYPH_CENTRE).toDouble()
        return when (primitive) {
            Primitive.CIRCLE -> {
                val radius = (CIRCLE_RADIUS * GLYPH_FRAME).toDouble()
                val cut = radius * radius * acos(away / radius) - away * sqrt(radius * radius - away * away)
                cut / (Math.PI * radius * radius)
            }

            Primitive.DIAMOND -> {
                val reach = (DIAMOND_REACH * GLYPH_FRAME).toDouble()
                (reach - away) * (reach - away) / (2.0 * reach * reach)
            }

            Primitive.TRIANGLE -> {
                val apex = GLYPH_CENTRE - TRIANGLE_APEX * GLYPH_FRAME
                val height = (TRIANGLE_APEX + TRIANGLE_BASE) * GLYPH_FRAME
                val part = (segmentChord(primitive, GLYPH_FRAME, top) - apex) / height
                if (top) (part * part).toDouble() else 1.0 - (part * part).toDouble()
            }
        }
    }

    private fun distanceToSegment(x: Double, y: Double, x1: Double, y1: Double, x2: Double, y2: Double): Double {
        val dx = x2 - x1
        val dy = y2 - y1
        val length = dx * dx + dy * dy
        val t = if (length == 0.0) 0.0 else (((x - x1) * dx + (y - y1) * dy) / length).coerceIn(0.0, 1.0)
        return hypot(x - (x1 + t * dx), y - (y1 + t * dy))
    }

    // ── Свет ─────────────────────────────────────────────────────────────────────

    /** Площадь примитива, помноженная на светлоту его краски. */
    private fun emittedLight(primitive: Primitive): Double =
        primitiveArea(primitive, 10f).toDouble() * luminance(colorOf(primitive))

    private fun colorOf(primitive: Primitive): Color = when (primitive) {
        Primitive.CIRCLE -> MafiaPalette.factionRed
        Primitive.DIAMOND -> MafiaPalette.factionBlack
        Primitive.TRIANGLE -> MafiaPalette.factionNeutral
    }

    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val c = value.toDouble()
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    // ── Где знаку роли можно появляться ──────────────────────────────────────────

    /**
     * **На плитке места знака роли нет никогда** ([[signs-and-glyphs#A seat tile is read over a shoulder]]). Плитка 72 dp читается через плечо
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
     * либо в руках одного человека, либо после конца партии. Ответ по долгому нажатию
     * по месту показывает название роли словом в пилюле на самой плитке (`SeatTile.roleName`), но не
     * знак, и четвёртой поверхностью не становится; значок фракции рисуется на ней же.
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

    /**
     * **Знак роли не рисуется без её названия в том же блоке** ([[signs-and-glyphs#Where a role sign may stand]]).
     *
     * Это и есть цена, которой оплачены четыре известных совпадения: пока рядом со знаком
     * стоит слово, одинаковый знак у путаны и вора не стоит ничего. Уберут слово — и то,
     * что сегодня объявлено нормой, станет дефектом задним числом, причём сразу на всех
     * четырёх парах и без единой правки в самих знаках.
     *
     * До сих пор соседство было **везением вёрстки**: на всех трёх поверхностях название
     * оказалось рядом само собой, и ни одна строка не говорила, что так надо. Убрать его
     * можно было одной правкой, которая в диффе выглядит уборкой — «имя и так в заголовке».
     * Поэтому проверяется исходный текст: блок, который рисует знак, обязан рисовать и имя.
     */
    @Test
    fun `знак роли не рисуется без названия роли в том же блоке`() {
        val drawn = sources.filter { it.name != "RoleGlyph.kt" && "RoleGlyph(" in it.readText() }
        assertEquals(4, drawn.size, "файлов со знаком стало ${drawn.size}: ${drawn.map { it.name }}")

        var checked = 0
        for (file in drawn) {
            val lines = file.readLines()
            lines.forEachIndexed { index, line ->
                if ("RoleGlyph(" !in line) return@forEachIndexed
                val (name, block) = blockAround(file.name, lines, index)
                assertTrue(
                    block.any { NAME_DRAWN.containsMatchIn(it) },
                    "`$name` (${file.name}) рисует знак роли и не рисует её названия",
                )
                checked++
            }
        }
        // Пять, а не четыре: библиотека ролей рисует знак дважды — в строке списка
        // и на листе справки, который эта строка открывает. Число растёт вместе
        // с поверхностями и обязано быть названо здесь, иначе проверка перестанет
        // ловить знак, заведённый мимо правила.
        assertEquals(5, checked, "проверено $checked вызовов знака вместо пяти")
    }

    /**
     * Блок вокруг строки [line]: от ближайшего `@Composable` вверх до ближайшей закрывающей
     * скобки в первой позиции строки. Границы грубые нарочно — на скобках, а не на разборе
     * Kotlin: разбор пришлось бы сверять с компилятором, а скобка в первой позиции
     * в этом проекте закрывает функцию верхнего уровня и ничего больше.
     */
    private fun blockAround(file: String, lines: List<String>, line: Int): Pair<String, List<String>> {
        val start = (line downTo 0).firstOrNull { lines[it].trim() == "@Composable" }
        assertTrue(start != null, "строка ${line + 1} в $file не лежит внутри @Composable-функции")
        val end = (line until lines.size).firstOrNull { lines[it] == "}" }
        assertTrue(end != null, "у блока со строки ${start!! + 1} в $file нет закрывающей скобки")
        val name = lines.subList(start!!, end!!)
            .firstOrNull { "fun " in it }
            ?.substringAfter("fun ")
            ?.substringBefore('(')
            ?: "?"
        return name to lines.subList(start, end + 1)
    }

    private val sourceRoot: java.io.File = AppSourceTree.root(SOURCE_PATH)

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

        /** Знак судится в своём целевом размере: 20 dp на поле 24. */
        const val DP_PER_UNIT = 20.0 / GLYPH_FIELD

        /** Насколько центр краски должен отойти от центра фигуры, чтобы это было смещение. */
        const val OFF_CENTRE_DP = 2.0

        /** Допуск симметрии — сотая доля краски. */
        const val MIRROR_SLACK = 0.01

        /**
         * Название роли, нарисованное рядом со знаком. Годится и `Text`, и поле формы:
         * в редакторе роль называет не подпись, а то самое поле, которое её и переименует.
         */
        /**
         * Чем считается «название роли нарисовано». `roleTitle` в списке — это то же имя,
         * только с женской формой при нём: она переехала туда из перечисления способностей,
         * где читалась ещё одним умением. Правило от этого не изменилось — изменилось имя
         * выражения, которым его исполняют, и здесь названы оба.
         */
        val NAME_DRAWN = Regex("""\b(?:text|value)\s*=\s*[^,\n]*\b(?:name|roleTitle)\b""")

        /**
         * Чем занята декада `wakeOrder` — та, из которой знак берёт способность у роли
         * с двумя. Записаны только декады, где такие роли стоят: новая декада с двумя
         * способностями обязана попасть сюда руками, потому что это и есть тот момент,
         * когда алфавит пересматривают.
         */
        val WAKE_DECADE = mapOf(
            1 to ActionKind.BLOCK,
            4 to ActionKind.CHECK,
        )
    }
}
