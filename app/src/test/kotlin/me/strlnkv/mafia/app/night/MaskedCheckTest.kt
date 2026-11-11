package me.strlnkv.mafia.app.night

import java.io.File
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.factionVerdict
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.NightResolver
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.Priority
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.TargetRule

/**
 * **Врезка разбора: единственное место, где приложение говорит, что проверка соврала.**
 *
 * Утверждение у неё сильное — «этот человек не тот, кем показался», — и `NightOutcome`
 * его не несёт: движок кладёт в проверку уже замаскированный ответ и правду рядом не пишет.
 * Значит факт **считается**, а посчитанный факт надо доказывать, а не объявлять.
 *
 * Доказывается он настоящей партией: состояние стола, настоящий [NightResolver] и проверка
 * шерифа по каждой из встроенных ролей. Ожидание берётся из `Passive` — то есть из другого
 * места, чем ответ, — иначе тест повторил бы то же сравнение и согласился бы сам с собой.
 *
 * Второе, что тут держится, — **врезка про эту ночь, а не про каталог**. Крёстный за столом
 * ещё ничего не значит: пока проверяли не его, врать было нечему.
 */
class MaskedCheckTest {

    private val catalog = RoleCatalog.builtIn()
    private val words = testNightWords()
    private val factionWords = testFactionWords()

    /** Настоящая партия: места с ролями, ночь, живые все. */
    private fun table(roles: List<RoleId>): GameState = GameState(
        config = TableConfig(roster = roles.groupingBy { it }.eachCount()),
        players = roles.mapIndexed { i, role -> PlayerState(SeatNo(i + 1), NAMES[i], roleId = role) },
        phase = Phase.Night(1),
    )

    private fun namesOf(state: GameState) =
        SeatNames.of(
            state.players.map { Seat(it.seat, it.name) },
            unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
        )

    /** Ночь, сведённая движком, а не собранная руками. */
    private fun night(
        state: GameState,
        actions: List<NightAction>,
        from: RoleCatalog = catalog,
    ): NightOutcome = NightResolver.resolve(state, from, actions)

    /** Все врезки разбора этой ночи, по порядку строк. */
    private fun asides(
        state: GameState,
        outcome: NightOutcome,
        genders: Map<SeatNo, Gender> = emptyMap(),
        from: RoleCatalog = catalog,
    ): List<String> {
        val sections = buildSections(
            outcome,
            actions = emptyList(),
            players = state.players,
            catalog = from,
            names = namesOf(state),
            genders = genders,
            words = words,
            factionWords = factionWords,
        )
        return sections.flatMap { section ->
            section.asides.toSortedMap().values.toList()
        }
    }

    /** Проверка шерифа с первого места. */
    private fun sheriffChecks(target: Int) =
        listOf(NightAction(SeatNo(1), BuiltInRoles.SHERIFF, abilityIndex = 0, target = SeatNo(target)))

    // ── Откуда берётся факт ──────────────────────────────────────────────────────

    /**
     * **Врезка появляется ровно у тех ролей, чей ответ расходится с правдой** — и проверяется
     * это на каждой встроенной роли, а не на одной знакомой.
     *
     * Ожидание считается из `Passive`: маскировка врёт только тогда, когда показывает не ту
     * фракцию, что у роли. Это другое утверждение, чем «ответ не равен правде», и потому
     * годится в оракулы; повтори тест сравнение из самого разбора — и он согласился бы
     * с любой ошибкой в нём.
     */
    @Test
    fun `врезка появляется ровно у тех ролей, чей ответ расходится с правдой`() {
        assertEquals(21, catalog.all.size, "встроенных ролей стало не 21 — перечитай, что гоняет тест")

        val lying = mutableListOf<String>()
        for (role in catalog.all) {
            val state = table(listOf(BuiltInRoles.SHERIFF, role.id, BuiltInRoles.CIVILIAN))
            val outcome = night(state, sheriffChecks(target = 2))

            assertEquals(1, outcome.checks.size, "проверка ${role.name} не дошла до исхода")

            val masked = when (role.passive) {
                Passive.SHOWS_AS_RED -> role.faction != Faction.RED
                Passive.SHOWS_AS_BLACK -> role.faction != Faction.BLACK
                else -> false
            }
            val shown = asides(state, outcome)

            assertEquals(
                if (masked) 1 else 0,
                shown.size,
                "роль «${role.name}» (${role.faction}, ${role.passive}): врезок ${shown.size}, а ждали " +
                    (if (masked) "одну" else "ни одной") + " — $shown",
            )
            if (masked) lying += role.name
        }

        assertEquals(
            listOf("Godfather"),
            lying,
            "во встроенном каталоге маскируется ровно одна роль; если список изменился — " +
                "изменился каталог, и это надо прочитать глазами",
        )
    }

    /**
     * **Врезка говорит про эту ночь, а не про каталог.** Крёстный сидит за столом, а шериф
     * проверял мирного: соврать было нечему, и сказать тут нечего.
     *
     * Мутация, которую это ловит: врезка, посчитанная от состава стола («в партии есть
     * замаскированная роль»), а не от цели конкретной проверки.
     */
    @Test
    fun `крёстный за столом — ещё не повод для врезки`() {
        val state = table(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.GODFATHER, BuiltInRoles.CIVILIAN))
        val outcome = night(state, sheriffChecks(target = 3))

        assertEquals(
            Faction.RED,
            (outcome.checks.single().revealed as? RevealedInfo.OfFaction)?.faction,
            "мирный красный — ответ честный, и врать было нечему",
        )
        assertEquals(emptyList(), asides(state, outcome), "проверяли не крёстного — врать было нечему")
    }

    /**
     * **Проверка на точную роль соврать не может.** Ясновидящая видит идентификатор роли,
     * а маскировка живёт во фракции: переводить и подменять там нечего.
     */
    @Test
    fun `проверка на точную роль врезки не даёт`() {
        val state = table(listOf(BuiltInRoles.SEER, BuiltInRoles.GODFATHER, BuiltInRoles.CIVILIAN))
        val outcome = night(
            state,
            listOf(NightAction(SeatNo(1), BuiltInRoles.SEER, abilityIndex = 0, target = SeatNo(2))),
        )

        assertEquals(1, outcome.checks.size)
        assertEquals(emptyList(), asides(state, outcome), "точная роль называет себя как есть")
    }

    /**
     * **Сама маскировка — тоже не повод.** Роль редактора ролей, помеченная «показывается
     * красной» и красная по фракции, показывает ровно то, что есть.
     *
     * Пара к ней — та же самодельная роль чёрной фракции: врезка обязана появиться и у неё,
     * потому что считается расхождение, а не имя «Крёстный».
     */
    @Test
    fun `маскировка без расхождения врезки не даёт, а с расхождением даёт`() {
        for ((faction, expected) in listOf(Faction.RED to 0, Faction.BLACK to 1, Faction.NEUTRAL to 1)) {
            val custom = Role(
                id = RoleId("самодельная"),
                name = "Провидица",
                nameFeminine = null,
                faction = faction,
                abilities = listOf(
                    Ability(
                        action = ActionKind.CHECK,
                        reveals = Reveals.FACTION,
                        target = TargetRule.NOT_SELF,
                        cadence = Cadence.EVERY_NIGHT,
                        actor = Actor.SOLO,
                        priority = Priority.CHECK,
                    ),
                ),
                passive = Passive.SHOWS_AS_RED,
                wakeOrder = 45,
                builtIn = false,
            )
            val from = catalog.withCustom(listOf(custom))
            val state = table(listOf(BuiltInRoles.SHERIFF, custom.id, BuiltInRoles.CIVILIAN))
            val outcome = night(state, sheriffChecks(target = 2), from)

            assertEquals(
                expected,
                asides(state, outcome, from = from).size,
                "«показывается красной» при фракции $faction: врезка решается расхождением, " +
                    "а не наличием пассива",
            )
        }
    }

    // ── Что именно она говорит ───────────────────────────────────────────────────

    /**
     * **Роль согласована с человеком, а не сама с собой** ([[how-the-words-are-chosen#The name of a role agrees with the player]]): «Глеб — Крёстный»,
     * «Лена — Крёстная». Вторую форму несёт каталог, как и везде в разборе.
     */
    @Test
    fun `врезка согласует роль с человеком`() {
        val state = table(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.GODFATHER, BuiltInRoles.CIVILIAN))
        val outcome = night(state, sheriffChecks(target = 2))
        val target = SeatNo(2)
        val name = namesOf(state).nominative(target)

        assertEquals(
            "$name — Godfather. Проверка показала не то, что есть.",
            asides(state, outcome).single(),
        )
        assertEquals(
            "$name — Godfather. Проверка показала не то, что есть.",
            asides(state, outcome, genders = mapOf(target to Gender.FEMALE)).single(),
        )
        assertEquals(
            "$name — Godfather. Проверка показала не то, что есть.",
            asides(state, outcome, genders = mapOf(target to Gender.MALE)).single(),
        )
    }

    /**
     * **Врезка не называет цвет и не заводит второго словаря.**
     *
     * Первое держит `FactionWordTest` по всем строкам приложения; здесь проверяется то,
     * чего он не видит: врезка не повторяет и **вывод** проверки. «Мафии нет» ведущий уже
     * прочитал строкой выше, тем же словарём, и второй раз — это второй словарь, набранный
     * из тех же букв.
     *
     * Глагол прошедшего времени тоже запрещён: род проверяющего приложение знает не всегда,
     * и «увидел» из макета встал бы неверным ровно там, где карточку игрока не заполнили.
     */
    @Test
    fun `врезка не повторяет ни цвет, ни вывод проверки`() {
        val state = table(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.GODFATHER, BuiltInRoles.CIVILIAN))
        val aside = asides(state, night(state, sheriffChecks(target = 2))).single()

        for (faction in Faction.entries) {
            assertTrue(
                factionVerdict(faction, factionWords) !in aside,
                "врезка повторила вывод проверки «${factionVerdict(faction, factionWords)}»: $aside",
            )
        }
        for (colour in listOf("Красн", "красн", "Чёрн", "чёрн", "Черн", "черн")) {
            assertTrue(colour !in aside, "врезка назвала цвет: $aside")
        }
        for (verb in listOf("увидел", "увидела", "проверил", "проверила")) {
            assertTrue(
                verb !in aside,
                "во врезке глагол прошедшего времени «$verb» — он требует рода, которого может " +
                    "не быть: $aside",
            )
        }
    }

    // ── Что с ней делают экраны ──────────────────────────────────────────────────

    /**
     * **Оба читателя ночи её печатают.** Разбор и карточка партии собирают ночь одним
     * `buildSections`; поле, которое читает только один из них, теряется у второго молча —
     * а карточку открывают месяц спустя, когда сверить не с чем.
     *
     * Проверяется набор узлов, а не размеры: строка, пропавшая узлом, неотличима от «здесь
     * ничего и не было». Ровно этот дефект проект недавно и нашёл.
     */
    @Test
    fun `врезку печатают оба читателя ночи`() {
        for (screen in listOf(SUMMARY, CARD)) {
            val text = source(screen).readText()
            assertTrue("section.asides[" in text, "$screen не печатает врезку вовсе")
            assertTrue(
                "section.lines.forEachIndexed" in text,
                "$screen обходит строки без номера — врезке не к чему привязаться",
            )
        }
    }

    /**
     * **Левая линейка — та самая, что уже есть в приложении**, а не вторая такой же формы.
     * Приложение показывает так «причину того, что не вышло» ([[buttons-and-shapes#A dead button instead of an error]]); две линейки с одними
     * и теми же двумя отступами разошлись бы на первой же правке, и молча — рядом они
     * не стоят никогда.
     */
    @Test
    fun `врезка берёт линейку у общего контрола, а не рисует свою`() {
        val text = source(SUMMARY).readText()

        assertTrue("ReasonNote(" in text, "врезка перестала звать общий контрол с линейкой")
        assertTrue(
            "drawRect" !in text && "HorizontalDivider" in text,
            "на экране разбора завелась собственная отрисовка линейки",
        )
    }

    /**
     * **Врезка переносится, а не обрезается и не пропадает.**
     *
     * Мерить «самую длинную строку, какую слот может показать», тут бессмысленно в буквальном
     * смысле: и имя, и название роли ведущий пишет сам, и верхней границы у них нет вовсе.
     * Значит единственная верная вёрстка — перенос, и проверяется именно его наличие:
     * ни `maxLines`, ни `TextOverflow` у контрола нет.
     *
     * Число рядом — чтобы перенос не остался теоретическим: даже самая короткая настоящая
     * врезка на 320 dp при масштабе 1.5 в одну строку не встаёт.
     */
    @Test
    fun `врезка переносится, а не обрезается`() {
        val note = AppSourceTree.stripComments(source("common/GameScale.kt").readText())
            .substringAfter("fun ReasonNote(")
            .substringBefore("\n}")

        assertTrue("maxLines =" !in note, "у врезки появился `maxLines` — строка начнёт обрезаться")
        assertTrue("TextOverflow." !in note, "у врезки появилось многоточие вместо переноса")

        // 320 dp экрана, поля 24 с обеих сторон, линейка 1 dp и отступ 12 до текста.
        val room = 320f - 24f * 2 - 1f - 12f
        val shortest = "Ян — Мэр. Проверка показала не то, что есть."
        val rows = ceil(TypeMetrics.width(shortest, MafiaType.note, 1.5f).value / room).toInt()

        assertTrue(rows > 1, "самая короткая врезка вдруг встала в один ряд — перечитай замер: $rows")
    }

    // ── Опора теста ──────────────────────────────────────────────────────────────

    @Test
    fun `тест смотрит в настоящие экраны`() {
        for (screen in listOf(SUMMARY, CARD, "common/GameScale.kt")) {
            assertTrue(source(screen).isFile, "не найден $screen — проверка смотрит в пустоту")
        }
        val state = table(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.GODFATHER, BuiltInRoles.CIVILIAN))
        assertNotNull(night(state, sheriffChecks(target = 2)).checks.singleOrNull(), "партия не сложилась")
        assertNull(
            maskedCheckAside(
                night(state, sheriffChecks(target = 2)).checks.single(),
                players = emptyList(),
                catalog = catalog,
                names = namesOf(state),
                genders = emptyMap(),
                words = words,
            ),
            "место без роли разбор обязан пережить молча",
        )
    }

    private fun source(path: String): File = File(sourceRoot, path)

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"
        const val SUMMARY = "night/NightSummaryScreen.kt"
        const val CARD = "archive/GameCardScreen.kt"

        val NAMES = listOf("Аня", "Глеб", "Дима", "Лена", "Марк")
    }
}
