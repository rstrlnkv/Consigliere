package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.night.actionVerbPlural
import me.strlnkv.mafia.app.night.actionVerbSingular
import me.strlnkv.mafia.app.night.testNightWords
import me.strlnkv.mafia.app.common.factionVerdict
import me.strlnkv.mafia.app.roles.actionLabel
import me.strlnkv.mafia.app.roles.testRoleWords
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
import me.strlnkv.mafia.engine.RoleName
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
 *
 * **Каталог здесь русский, а не встроенный английский сборки.** На телефоне ведущего
 * `roleBriefing` всегда получает язык интерфейса (Task 19, Stage 2 repair) — тест смотрит
 * на карточку тем же каталогом, каким её увидит игрок, а не каталогом, которого никто
 * не покажет. Имена читаются из `values-ru/` напрямую, как уже делает
 * `AppIdentityTest`: у голого JVM-теста нет `Resources`, которых просит `roleNamePack`.
 */
class AbilityTextTest {

    // Task 19, Stage 3: words read from values-ru/ by key — the same shape
    // ClubRecordTest already draws, never a second, hand-typed copy of the words.
    private val abilityWords = AbilityWords(
        cadenceEveryNight = AppSourceTree.russianString("ability_cadence_every_night"),
        cadenceOncePerGame = AppSourceTree.russianString("ability_cadence_once_per_game"),
        briefingTonight = AppSourceTree.russianString("ability_briefing_tonight"),
        briefingExtra = AppSourceTree.russianString("ability_briefing_extra"),
        briefingKnow = AppSourceTree.russianString("ability_briefing_know"),
        sleepNoWake = AppSourceTree.russianString("ability_sleep_no_wake"),
        extraPrefix = AppSourceTree.russianString("ability_extra_prefix"),
        wakesWithFaction = AppSourceTree.russianString("ability_wakes_with_faction"),
        targetOnePlayer = AppSourceTree.russianString("ability_target_one_player"),
        protectVoteTail = AppSourceTree.russianString("ability_protect_vote_tail"),
        andConjunction = AppSourceTree.russianString("ability_and_conjunction"),
        verbAttack = AppSourceTree.russianString("ability_verb_attack"),
        verbCheck = AppSourceTree.russianString("ability_verb_check"),
        verbBlock = AppSourceTree.russianString("ability_verb_block"),
        verbProtectNight = AppSourceTree.russianString("ability_verb_protect_night"),
        verbProtectVote = AppSourceTree.russianString("ability_verb_protect_vote"),
        revealsExactRole = AppSourceTree.russianString("ability_reveals_exact_role"),
        revealsWhetherTemplate = AppSourceTree.russianString("ability_reveals_whether_template"),
        checkShowsTemplate = AppSourceTree.russianString("ability_check_shows_template"),
        survivesFirstAttack = AppSourceTree.russianString("ability_survives_first_attack"),
        immuneToBlock = AppSourceTree.russianString("ability_immune_to_block"),
        doubleVote = AppSourceTree.russianString("ability_double_vote"),
    )

    private val catalog = RoleCatalog.builtIn(russianRoleNames())
    private val roles = catalog.all
    private val factionWords = testFactionWords()

    private fun briefing(id: RoleId) = roleBriefing(catalog.role(id), catalog, abilityWords, factionWords)

    private fun roleBriefing(role: Role, catalog: RoleCatalog) = roleBriefing(role, catalog, abilityWords, factionWords)

    private fun cadenceLabel(cadence: Cadence) = cadenceLabel(cadence, abilityWords)

    private fun abilityVerb(action: ActionKind) = abilityVerb(action, abilityWords)

    private fun passiveSelfLabel(passive: Passive) = passiveSelfLabel(passive, abilityWords)

    // Task 19, Stage 3: `roles.actionLabel` takes its words from the caller now — read from
    // values-ru/ by key via the roles package's own test fixture, not a second,
    // hand-typed copy (`RoleTestWords.kt`).
    private val roleWords = testRoleWords()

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
            val b = roleBriefing(role, catalog)
            b.tonight.isBlank() || b.know.isBlank()
        }
        assertEquals(emptyList(), silent.map { it.name }, "у этих ролей карточка молчит")
    }

    /** Каждая строка — законченные предложения, а не обрывок перечисления. */
    @Test
    fun `строки карточки — предложения`() {
        val broken = roles.flatMap { role ->
            val b = roleBriefing(role, catalog)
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
        val withExtra = roles.filter { roleBriefing(it, catalog).extra != null }.map { it.id }.toSet()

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
        val told = roles.filter { "Просыпаешься вместе со своими" in roleBriefing(it, catalog).tonight }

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
            "Узнаёшь, шериф ли он." in briefing(BuiltInRoles.DON).extra.orEmpty(),
            "дон спрашивает не про шерифа или спрашивает не по-русски",
        )
    }

    /**
     * **Регрессия Task 19, Stage 2**: имя искомой роли в вопросе дона бралось из умолчания
     * `roleBriefing`, а умолчанием был английский каталог сборки — на русском телефоне
     * дон спрашивал «Узнаёшь, sheriff ли он.». Умолчание убрано, и этот тест — не столько
     * про `RoleName`, сколько про сам довод: **одна и та же роль дона**, прогнанная через
     * два разных каталога, обязана назвать шерифа на языке того каталога, который ей дали,
     * а не одного зашитого.
     */
    @Test
    fun `дон называет шерифа языком каталога, который ему дали, а не языком по умолчанию`() {
        val don = catalog.role(BuiltInRoles.DON)

        assertTrue(
            "Узнаёшь, sheriff ли он." in roleBriefing(don, RoleCatalog.builtIn()).extra.orEmpty(),
            "английский каталог обязан назвать шерифа по-английски",
        )
        assertTrue(
            "Узнаёшь, шериф ли он." in roleBriefing(don, catalog).extra.orEmpty(),
            "русский каталог обязан назвать шерифа по-русски",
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
            val whole = listOfNotNull(roleBriefing(role, catalog).tonight, roleBriefing(role, catalog).extra, roleBriefing(role, catalog).know)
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
            cadenceLabel(Cadence.ONCE_PER_GAME) in roleBriefing(role, catalog).let { it.tonight + " " + it.extra }.lowercase()
        }
        assertEquals(once.map { it.name }, said.map { it.name })

        val everyNight = roles.filter { role ->
            roleBriefing(role, catalog)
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
            val verdict = factionVerdict(sheriffSees(role), factionWords)
            role.name to Triple(verdict, "Проверка покажет «$verdict».", roleBriefing(role, catalog).know)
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
        val nightWords = testNightWords()
        val orphans = ActionKind.entries.filter { action ->
            val mine = abilityVerb(action).substringBefore(' ')
            val witnesses = listOf(
                actionVerbSingular(action, nightWords),
                actionVerbPlural(action, nightWords),
                actionLabel(action, roleWords),
            )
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
        val verdicts = Faction.entries.map { factionVerdict(it, factionWords) }
        val spoken = roles.flatMap { role ->
            val whole = roleBriefing(role, catalog).let { listOfNotNull(it.tonight, it.extra, it.know) }.joinToString(" ")
            Faction.entries.map { factionLabel(it, factionWords) }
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

/**
 * Русский пакет имён, прочитанный прямо из пакета `values-ru/`, а не через
 * `me.strlnkv.mafia.app.common.roleNamePack` — той функции нужны Android `Resources`,
 * которых у голого JVM-теста нет (`AppIdentityTest` уже читает файлы ресурсов тем же
 * способом, `AppSourceTree.file`).
 *
 * Ключ строится из `RoleId`, а не переписан вторым списком: `sheriff-shooter` даёт
 * `role_sheriff_shooter_name` заменой дефиса на подчёркивание — так же, как эти два
 * файла уже согласованы в `RoleNamePack.kt`. Роль, для которой в `values-ru` нет строки,
 * роняет тест на `error`, а не молча остаётся безымянной.
 */
private fun russianRoleNames(): Map<RoleId, RoleName> {
    val xml = AppSourceTree.MAIN_RUSSIAN_PACK.files
        .joinToString("\n") { AppSourceTree.file(it).readText() }
    fun string(key: String): String =
        Regex("""name="$key">([^<]*)<""").find(xml)?.groupValues?.get(1)
            ?: error("${AppSourceTree.RUSSIAN_PACK_DIR} has no $key")

    return RoleCatalog.builtIn().all.associate { role ->
        val stem = role.id.value.replace('-', '_')
        role.id to RoleName(string("role_${stem}_name"), string("role_${stem}_feminine").ifBlank { null })
    }
}
