package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.night.actionVerbPlural
import me.strlnkv.mafia.app.night.actionVerbSingular
import me.strlnkv.mafia.app.common.factionVerdict
import me.strlnkv.mafia.app.roles.actionLabel
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.GameReducer
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightResolver
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

/**
 * Карточка показа роли — единственный экран, который видит игрок, и текст на нём он читает
 * один раз в жизни партии. Поэтому проверяется не «строка не пуста», а три вещи, каждая
 * из которых ломалась бы молча:
 *
 * 1. **Набор строк**, а не их размеры: строка, пропавшая узлом, неотличима от «здесь ничего
 *    и не было», и на глаз это не ловится вовсе.
 * 2. **Заявки, а не способности**: у красотки две способности и одна цель, и «Отдельно
 *    защищаешь» обещало бы второй ход, которого за столом не бывает.
 * 3. **Связь с чужими словарями**: второе лицо здесь своё, но корни слов общие с ночью
 *    и со списком ролей. Переименование там обязано уронить сборку тут, а не всплыть
 *    за столом.
 */
class AbilityTextTest {

    private val catalog = RoleCatalog.builtIn()
    private val roles = catalog.all

    private fun briefing(id: RoleId) = roleBriefing(catalog.role(id))

    @Test
    fun `тест смотрит на настоящий каталог`() {
        assertTrue(roles.size >= 20, "ролей в каталоге всего ${roles.size} — так не бывает")
    }

    // ── Набор строк ──────────────────────────────────────────────────────────────

    /**
     * Две строки из трёх есть у **любой** роли, включая мирного, у которого нет ни
     * способностей, ни пассива. «Ночью спишь» и «проверка покажет» — сведения, а не пустота:
     * без них мирный получил бы карточку, на которой нечего прочесть, и решил бы, что
     * приложение не дорисовало.
     */
    @Test
    fun `«Ночью» и «Знай» есть у каждой роли`() {
        val silent = roles.filter { role ->
            val b = roleBriefing(role)
            b.tonight.isBlank() || b.know.isBlank()
        }
        assertEquals(emptyList(), silent.map { it.name }, "у этих ролей карточка молчит")
    }

    /** Каждая строка — законченные предложения, а не обрывок перечисления. */
    @Test
    fun `строки карточки — предложения`() {
        val broken = roles.flatMap { role ->
            val b = roleBriefing(role)
            listOfNotNull(b.tonight, b.extra, b.know)
                .filterNot { it.first().isUpperCase() && it.endsWith(".") }
                .map { "${role.name}: «$it»" }
        }
        assertEquals(emptyList(), broken, "строка не начинается с заглавной или не кончается точкой")
    }

    /**
     * **«И ещё» стоит ровно у тех ролей, у которых вторая заявка правда есть.** Список
     * закрыт и живёт здесь: третья такая роль обязана попасть сюда руками — это и есть
     * тот момент, когда решают, инструкция это или справочник.
     *
     * Красотки в списке нет, и это главное утверждение теста: способностей у неё две,
     * а заявка одна.
     */
    @Test
    fun `«И ещё» ровно у двух ролей, и красотки среди них нет`() {
        val withExtra = roles.filter { roleBriefing(it).extra != null }.map { it.id }.toSet()

        assertEquals(setOf(BuiltInRoles.DON, BuiltInRoles.JUDGE), withExtra)
        assertNull(
            briefing(BuiltInRoles.BEAUTY).extra,
            "у красотки одна заявка на две способности: цель у них общая (sharesTargetWith)",
        )
    }

    /** И та самая единственная заявка названа одной фразой с одной целью. */
    @Test
    fun `общая цель названа один раз и двумя глаголами`() {
        val tonight = briefing(BuiltInRoles.BEAUTY).tonight

        assertEquals("Блокируешь и защищаешь одного игрока.", tonight)
        assertEquals(1, Regex("игрока").findAll(tonight).count(), "цель названа дважды: «$tonight»")
    }

    // ── Что именно сказано ───────────────────────────────────────────────────────

    /**
     * Коллективный подъём называют только те, кто правда просыпается с фракцией. Для чёрного
     * это первое, что нужно знать, — с этого начинается вся его игра; для шерифа это было бы
     * ложью про то, кого он увидит рядом.
     *
     * Фракция при этом **не названа словом**: своих игрок увидит глазами, а имя фракции
     * потребовало бы нового падежа, то есть шестого словаря (`FactionLabelTest`). Первая
     * редакция этой строки говорила «Просыпаешься с мафией», и уронила ровно те две проверки.
     */
    @Test
    fun `с фракцией просыпается тот, у кого заявка фракционная`() {
        val expected = roles.filter { role -> role.abilities.firstOrNull()?.actor == Actor.FACTION }
        val told = roles.filter { "Просыпаешься вместе со своими" in roleBriefing(it).tonight }

        assertEquals(expected.map { it.name }, told.map { it.name })
        assertEquals(
            "Просыпаешься вместе со своими и стреляешь в одного игрока.",
            briefing(BuiltInRoles.DON).tonight,
        )
    }

    /** Что приносит проверка — разное у шерифа и у ясновидящего, и разницу игрок обязан знать. */
    @Test
    fun `проверка называет, что узнаёшь`() {
        assertTrue("Узнаёшь, мафия ли он." in briefing(BuiltInRoles.SHERIFF).tonight)
        assertTrue("Узнаёшь его роль." in briefing(BuiltInRoles.SEER).tonight)
        assertTrue(
            "Узнаёшь, sheriff ли он." in briefing(BuiltInRoles.DON).extra.orEmpty(),
            "дон снова узнаёт точную роль вместо ответа про шерифа",
        )
    }

    // ── Частота: значений два, а не три ──────────────────────────────────────────

    /**
     * **У частоты два значения, а не три.** Макет 05b печатает «Одна проверка за ночь»,
     * макет 08 — «один раз за ночь»; ни то, ни другое не собирается из `Cadence`, и прав тут
     * код (§6). Проверяется не отсутствие двух конкретных фраз, а то, что все слова частоты
     * на карточке пришли из `cadenceLabel`.
     */
    @Test
    fun `третьей частоты на карточке не появляется`() {
        assertEquals(2, Cadence.entries.size, "значений частоты стало ${Cadence.entries.size}")

        val invented = roles.flatMap { role ->
            val whole = listOfNotNull(roleBriefing(role).tonight, roleBriefing(role).extra, roleBriefing(role).know)
                .joinToString(" ")
            Regex("""[Оо]дин[а]? [^.]*(ночь|партию)""").findAll(whole)
                .map { "${role.name}: «${it.value}»" }
                .filterNot { it.contains(cadenceLabel(Cadence.ONCE_PER_GAME), ignoreCase = true) }
                .toList()
        }
        assertEquals(emptyList(), invented, "частота названа словами, которых нет в `Cadence`")
    }

    /**
     * «Каждую ночь» на карточке не печатается вовсе: метка «Ночью» слева уже это сказала,
     * а вторая копия того же съедала бы одну из двух секунд.
     */
    @Test
    fun `частота печатается только когда она новость`() {
        val once = roles.filter { role -> role.abilities.any { it.cadence == Cadence.ONCE_PER_GAME } }
        val said = roles.filter { role ->
            cadenceLabel(Cadence.ONCE_PER_GAME) in roleBriefing(role).let { it.tonight + " " + it.extra }.lowercase()
        }
        assertEquals(once.map { it.name }, said.map { it.name })

        val everyNight = roles.filter { role ->
            roleBriefing(role)
                .let { it.tonight + " " + it.extra + " " + it.know }
                .contains(cadenceLabel(Cadence.EVERY_NIGHT), ignoreCase = true)
        }
        assertEquals(emptyList(), everyNight.map { it.name }, "«каждую ночь» повторяет метку слева")
    }

    // ── Пассивы ──────────────────────────────────────────────────────────────────

    /**
     * Каждый пассив, кроме двух масок, говорит своё. Маски молчат нарочно: их уже сказал
     * вывод проверки предложением выше, и вторая формулировка того же факта заставила бы
     * игрока сверять две строки про себя.
     */
    @Test
    fun `каждый пассив говорит своё, а маски молчат`() {
        val spoken = Passive.entries.associateWith { passiveSelfLabel(it) }
        val masks = listOf(Passive.NONE, Passive.SHOWS_AS_RED, Passive.SHOWS_AS_BLACK)

        assertEquals(masks.toSet(), spoken.filterValues { it == null }.keys)
        val words = spoken.values.filterNotNull()
        assertEquals(words.size, words.toSet().size, "два пассива названы одними словами: $words")
    }

    /** Пассив стоит на карточке, а не только в словаре. */
    @Test
    fun `пассив доезжает до карточки`() {
        assertTrue("Первый выстрел тебя не убьёт." in briefing(BuiltInRoles.IMMORTAL).know)
        assertTrue("Твой голос считается за два." in briefing(BuiltInRoles.MAYOR).know)
        assertTrue("Тебя нельзя заблокировать." in briefing(BuiltInRoles.SILENT).know)
    }

    // ── Маскировка: сверка с движком, а не с таблицей ────────────────────────────

    /**
     * **Карточка обещает ровно то, что ночью произойдёт.**
     *
     * `NightResolver.shownFaction` приватна, и правило маскировки пришлось повторить
     * в `AbilityText`. Повтор без сверки — это две таблицы, которые разойдутся молча:
     * новый пассив-маскировка ломает сборку в обеих (там и там `when` без `else`),
     * а **смена значения** у существующего — только в одной.
     *
     * Поэтому сверяется не таблица с таблицей, а строка карточки с настоящей проверкой,
     * прогнанной через движок: шериф проверяет носителя каждой встроенной роли, и то, что
     * ведущий скажет ему ночью, обязано совпасть со словом на карточке проверяемого.
     */
    @Test
    fun `«Знай» обещает то же, что ответит движку настоящая проверка`() {
        val mismatched = roles.map { role ->
            val verdict = factionVerdict(sheriffSees(role))
            role.name to Triple(verdict, "Проверка покажет «$verdict».", roleBriefing(role).know)
        }.filterNot { (_, it) -> it.third.startsWith(it.second) }

        assertEquals(emptyList(), mismatched, "карточка обещает не то, что покажет проверка")

        // Утверждение живо только пока маскировка правда меняет ответ: без крёстного
        // проверка выше сравнивала бы фракцию с самой собой на всех ролях.
        assertEquals(
            Faction.RED,
            sheriffSees(catalog.role(BuiltInRoles.GODFATHER)),
            "крёстный перестал маскироваться — сверять больше нечего",
        )
        assertTrue("Мафии нет" in briefing(BuiltInRoles.GODFATHER).know)
    }

    /** Настоящая ночь: шериф на месте 1 проверяет носителя [role] на месте 2. */
    private fun sheriffSees(role: Role): Faction {
        val sheriff = catalog.role(BuiltInRoles.SHERIFF)
        val seats = listOf(Seat(SeatNo(1), "Шериф"), Seat(SeatNo(2), "Цель"))
        val roster = mapOf(sheriff.id to 1, role.id to 1)
        val state = GameReducer.fold(
            listOf(
                GameEvent.TableSet(TableConfig(roster), seats, listOf(sheriff, role)),
                GameEvent.RolesAssigned(mapOf(SeatNo(1) to sheriff.id, SeatNo(2) to role.id)),
            ),
            catalog,
        )
        val outcome = NightResolver.resolve(
            state,
            catalog,
            listOf(NightAction(SeatNo(1), sheriff.id, abilityIndex = 0, target = SeatNo(2))),
        )
        val revealed = outcome.checks.single().revealed
        assertTrue(revealed is RevealedInfo.OfFaction, "проверка шерифа перестала быть фракционной")
        return revealed.faction
    }

    // ── Общие корни с чужими словарями ───────────────────────────────────────────

    /**
     * **Второе лицо здесь своё, а корень — общий.**
     *
     * Слов второго лица не было ни в одном словаре приложения: ночь говорит о носителе роли
     * в третьем («Стреляет»), список ролей — существительными («выстрел»). Заводить их
     * пришлось, и ровно поэтому нужна связь: переименование действия в ночи или в списке
     * ролей обязано уронить сборку тут, а не разойтись с карточкой молча.
     *
     * Свидетелем считается любой из трёх публичных словарей — у блокировки это «блокировка»
     * из списка ролей, а не «идёт» из ночи, и это правильно: за столом произносят «идёт»,
     * а записанная строка управляет винительным падежом.
     */
    @Test
    fun `глагол карточки делит корень с общим словарём`() {
        val orphans = ActionKind.entries.filter { action ->
            val mine = abilityVerb(action).substringBefore(' ')
            val witnesses = listOf(actionVerbSingular(action), actionVerbPlural(action), actionLabel(action))
            witnesses.none { commonPrefix(mine, it) >= 3 }
        }
        assertEquals(
            emptyList(),
            orphans.map { "$it: «${abilityVerb(it)}»" },
            "глагол карточки потерял корень во всех словарях приложения",
        )
    }

    /**
     * **Шестого словаря фракции карточка не завела.**
     *
     * Приложение переводит `Faction` в русское слово ровно в пяти местах, и `FactionLabelTest`
     * держит этот список закрытым. Здесь проверяется то же самое с другой стороны: карточка
     * берёт слово о фракции у `factionVerdict` и больше нигде его не выбирает — ни по фракции
     * роли, ни по фракции группы, с которой игрок встаёт.
     */
    @Test
    fun `карточка не заводит своего слова о фракции`() {
        val verdicts = Faction.entries.map { factionVerdict(it) }
        val spoken = roles.flatMap { role ->
            val whole = roleBriefing(role).let { listOfNotNull(it.tonight, it.extra, it.know) }.joinToString(" ")
            Faction.entries.map { factionLabel(it) }
                .filter { whole.contains(it, ignoreCase = true) }
                .map { "${role.name}: «$it»" }
        }
        assertEquals(emptyList(), spoken, "на карточке появилось имя фракции мимо `factionVerdict`")
        assertTrue(
            verdicts.any { it in briefing(BuiltInRoles.DON).know },
            "«Знай» перестала называть вывод проверки — сверять больше нечего",
        )
    }

    private fun commonPrefix(a: String, b: String): Int =
        a.commonPrefixWith(b, ignoreCase = true).length
}
