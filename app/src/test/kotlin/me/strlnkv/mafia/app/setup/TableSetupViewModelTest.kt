package me.strlnkv.mafia.app.setup

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.data.HostSettings
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Priority
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.RosterError
import me.strlnkv.mafia.engine.RosterSuggester
import me.strlnkv.mafia.engine.RosterWarning
import me.strlnkv.mafia.engine.TargetRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TableSetupViewModelTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3: the require() message has no default (a view model has no Context) —
    // read from values-ru/strings.xml by key, the same shape ClubRecordTest already draws.
    private val minPlayersMessage = AppSourceTree.russianString("setup_min_players_below_floor")

    /** Число игроков приходит с рассадки — этот экран его получает и больше не меняет. */
    private fun vm(playerCount: Int = 10) =
        TableSetupViewModel(catalog, FakeSettingsRepository(), playerCount, minPlayersMessage = minPlayersMessage)

    @Test
    fun `the suggested roster arrives filled in`() {
        assertEquals(
            mapOf(
                BuiltInRoles.DON to 1,
                BuiltInRoles.MAFIA to 2,
                BuiltInRoles.SHERIFF to 1,
                BuiltInRoles.CIVILIAN to 6,
            ),
            vm(10).state.roster,
        )
    }

    /**
     * **Состав предлагается на то число, которое назвала рассадка.** Раньше число задавал
     * этот же экран и подсказчик отвечал на нажатие степпера; теперь степпера нет, и весь
     * ответ подсказчика приходится на открытие экрана.
     */
    @Test
    fun `the roster is suggested for the count the seating handed over`() {
        for (playerCount in intArrayOf(4, 10, 13, 24)) {
            val vm = vm(playerCount)

            assertEquals(playerCount, vm.state.playerCount)
            assertEquals(playerCount, vm.state.roster.values.sum(), "состав собран не на $playerCount игроков")
            assertTrue(vm.state.canStart, "предложенный состав на $playerCount обязан быть играбельным")
        }
    }

    /**
     * Стол меньше четырёх — не стол. Сюда такое число попасть не может (рассадка держит ту же
     * границу), и потому падает здесь громко, а не тихо в подсказчике ролей.
     */
    @Test
    fun `a table below the floor does not open at all`() {
        val thrown = assertFailsWith<IllegalArgumentException> { vm(3) }

        // Именно эта проверка, а не та, что стоит внутри `RosterSuggester`: подсказчик ролей
        // про рассадку ничего не знает и на вопрос «кто пустил сюда стол на троих» не отвечает.
        // Task 19, Stage 3: сравнивается с форматированным русским ресурсом целиком, а не
        // с рукописной подстрокой — второй, набранной вручную копией слова.
        assertEquals(String.format(minPlayersMessage, 3), thrown.message)
    }

    @Test
    fun `a hand-edited roster is not silently re-suggested`() {
        // Ведущий правит состав руками — и подсказчик не должен затирать его правку
        // при следующей перерисовке экрана.
        val vm = vm(10)
        vm.setCount(BuiltInRoles.DOCTOR, 1)
        vm.setCount(BuiltInRoles.CIVILIAN, 5)

        assertEquals(1, vm.state.roster[BuiltInRoles.DOCTOR])
    }

    @Test
    fun `a roster that does not add up blocks the game`() {
        val vm = vm(10)
        vm.setCount(BuiltInRoles.CIVILIAN, 2)

        assertTrue(RosterError.CountMismatch in vm.state.errors)
        assertFalse(vm.state.canStart)
    }

    @Test
    fun `a lopsided but legal roster only warns`() {
        val vm = vm(10)
        vm.setCount(BuiltInRoles.DON, 0)
        vm.setCount(BuiltInRoles.MAFIA, 1)
        vm.setCount(BuiltInRoles.CIVILIAN, 8)

        assertTrue(RosterWarning.BlackTooWeak in vm.state.warnings)
        assertTrue(vm.state.canStart, "предупреждение не запрещает играть")
    }

    @Test
    fun `the toggles reach the table config`() {
        val vm = vm(10)
        vm.setFirstNightIsIntro(false)
        vm.setRaiseAllOnTie(false)

        assertFalse(vm.tableConfig().firstNightIsIntro)
        assertFalse(vm.tableConfig().raiseAllOnTie)
        assertEquals(vm.state.roster, vm.tableConfig().roster)
    }

    @Test
    fun `the city may refuse to vote only when the host turns it on`() {
        // Правило по умолчанию выключено — стол играет его, только если ведущий сам попросил.
        val vm = vm(10)
        assertFalse(vm.state.skipVoteOnMajority)
        assertFalse(vm.tableConfig().skipVoteOnMajority)

        vm.setSkipVoteOnMajority(true)
        assertTrue(vm.tableConfig().skipVoteOnMajority, "включённое правило должно доехать до стола")
    }

    /**
     * Выстрел в своего — правило стола, а не приговор движка: клубы играют по-разному.
     * Умолчание — «нельзя»: владелец нашёл разрешённый выстрел как дефект, и стол, который
     * ведущий не трогал, обязан играть тем, чего он ждал.
     */
    @Test
    fun `the team may shoot its own only when the host turns it on`() {
        val vm = vm(10)
        assertFalse(vm.state.factionMayShootItsOwn)
        assertFalse(vm.tableConfig().factionMayShootItsOwn)

        vm.setFactionMayShootItsOwn(true)
        assertTrue(vm.tableConfig().factionMayShootItsOwn, "включённое правило должно доехать до стола")
    }

    @Test
    fun `resetting brings the suggestion back`() {
        val vm = vm(10)
        vm.setCount(BuiltInRoles.CIVILIAN, 2)
        vm.resetToSuggestion()

        assertEquals(emptyList(), vm.state.errors)
        assertTrue(vm.state.canStart)
    }

    // ── Стол, который помнят между партиями ──────────────────────────────────────────

    /**
     * Вечер из двух партий: ведущий собрал стол, сыграл, вышел на главный экран и нажал
     * «Новая партия». Второй `TableSetupViewModel` — это буквально вторая партия: с той
     * поры, как каталог ролей стал перечитываться на каждый вход, экран заводится заново,
     * и всё, что он помнит, он помнит только через настройки.
     */
    @Test
    fun `the table set up for one game comes back for the next`() = runTest {
        val settings = FakeSettingsRepository()
        val roles = FakeCustomRoleRepository()

        val first = TableSetupViewModel.forNewTable(roles, settings, playerCount = 13, minPlayersMessage = minPlayersMessage)
        first.setCount(BuiltInRoles.MANIAC, 0)
        first.setCount(BuiltInRoles.CIVILIAN, 7)
        first.setDealMode(DealMode.APP_DEALS)
        first.setFirstNightIsIntro(false)
        first.setFirstDayNoVote(true)
        first.setRaiseAllOnTie(false)
        first.setSkipVoteOnMajority(true)
        first.setFactionMayShootItsOwn(true)
        first.rememberTable()

        // Ровно то, что делает приложение: число мест открывает рассадку, а рассадка
        // передаёт его столу. Между партиями оно ходит только этой дорогой.
        val seating = SeatViewModel.forNewTable(settings)
        assertEquals(13, seating.state.slots.size, "рассадка обязана открыться вчерашним числом мест")

        val second = TableSetupViewModel.forNewTable(roles, settings, playerCount = seating.state.slots.size, minPlayersMessage = minPlayersMessage)

        assertEquals(13, second.state.playerCount)
        assertEquals(first.state.roster, second.state.roster)
        assertEquals(DealMode.APP_DEALS, second.state.dealMode)
        assertFalse(second.state.firstNightIsIntro)
        assertTrue(second.state.firstDayNoVote)
        assertFalse(second.state.raiseAllOnTie)
        // Четвёртый переключатель стола забывался: он есть в состоянии экрана и уезжает
        // в партию, но в сохранение не попал. Из четырёх запоминались три.
        assertTrue(second.state.skipVoteOnMajority)
        // И пятый — тем же тестом, чтобы он не повторил судьбу четвёртого.
        assertTrue(second.state.factionMayShootItsOwn)
    }

    /**
     * Первый запуск: в настройках пусто. Пустой стол здесь был бы хуже, чем отсутствие
     * памяти вовсе — ведущий увидел бы ноль ролей на десять мест и мёртвое «Дальше».
     */
    @Test
    fun `empty settings give the suggested table, not an empty one`() = runTest {
        val settings = FakeSettingsRepository()
        val seating = SeatViewModel.forNewTable(settings)
        val vm = TableSetupViewModel.forNewTable(
            FakeCustomRoleRepository(),
            settings,
            playerCount = seating.state.slots.size,
            minPlayersMessage = minPlayersMessage,
        )

        assertEquals(SeatViewModel.DEFAULT_PLAYER_COUNT, vm.state.playerCount)
        assertEquals(RosterSuggester.suggest(SeatViewModel.DEFAULT_PLAYER_COUNT), vm.state.roster)
        assertEquals(emptyList(), vm.state.errors)
        assertTrue(vm.state.canStart, "первый запуск обязан открываться готовым к игре столом")
    }

    /**
     * Ростер сохранён со своей ролью, роль потом удалили в редакторе. Данные из прошлого
     * встречают каталог настоящего: `catalog.role` на неизвестном идентификаторе бросает,
     * и стол, доехавший до старта партии с такой ролью, уронил бы приложение.
     *
     * Роль выбрасывается, остальной состав остаётся: он ведущему ещё пригодится, а число,
     * переставшее сходиться, экран назовёт вслух обычной ошибкой состава.
     */
    @Test
    fun `a remembered role that no longer exists is dropped instead of breaking the screen`() = runTest {
        val gone = RoleId("the-role-that-was")
        val settings = FakeSettingsRepository(
            HostSettings(
                lastPlayerCount = 10,
                lastRoster = mapOf(
                    BuiltInRoles.DON to 1,
                    BuiltInRoles.MAFIA to 2,
                    gone to 1,
                    BuiltInRoles.CIVILIAN to 6,
                ),
            ),
        )

        val vm = TableSetupViewModel.forNewTable(FakeCustomRoleRepository(), settings, playerCount = 10, minPlayersMessage = minPlayersMessage)

        assertFalse(gone in vm.state.roster, "исчезнувшая роль не должна оставаться в составе")
        assertEquals(9, vm.state.roster.values.sum())
        assertFalse(RosterError.UnknownRole in vm.state.errors, "неизвестной роли на экране уже нет")
        assertTrue(RosterError.CountMismatch in vm.state.errors, "недобор мест называется вслух")
        // Каталог не бросает на том, что осталось: стол доедет до партии, как только сойдётся счёт.
        vm.state.roster.keys.forEach(catalog::role)
    }

    /** Своя роль, которая всё ещё в каталоге, возвращается вместе с остальным столом. */
    @Test
    fun `a custom role still in the catalog comes back with the table`() = runTest {
        val roles = FakeCustomRoleRepository()
        val ghost = Role(
            id = RoleId("ghost"),
            name = "Призрак",
            faction = Faction.NEUTRAL,
            abilities = listOf(
                Ability(
                    action = ActionKind.ATTACK,
                    target = TargetRule.NOT_SELF,
                    cadence = Cadence.EVERY_NIGHT,
                    actor = Actor.SOLO,
                    priority = Priority.ATTACK,
                ),
            ),
            passive = Passive.NONE,
            wakeOrder = 31,
            builtIn = false,
        )
        roles.save(ghost)
        val settings = FakeSettingsRepository()

        val first = TableSetupViewModel.forNewTable(roles, settings, playerCount = 10, minPlayersMessage = minPlayersMessage)
        first.setCount(ghost.id, 1)
        first.setCount(BuiltInRoles.CIVILIAN, 5)
        first.rememberTable()

        val second = TableSetupViewModel.forNewTable(roles, settings, playerCount = 10, minPlayersMessage = minPlayersMessage)

        assertEquals(1, second.state.roster[ghost.id])
        assertEquals(first.state.roster, second.state.roster)
    }

    /**
     * **Пришёл одиннадцатый: вчерашний состав на десятерых остаётся на экране, а недобор
     * называется вслух.**
     *
     * Это цена нового порядка, и заплачена она сознательно. Число игроков теперь приходит
     * с рассадки и с запомненным составом совпадать не обязано, так что соблазн подставить
     * в этом случае свежую подсказку велик. Подставить её значило бы стереть состав, правленный
     * руками, вместе с самодельными ролями — ради одного недостающего мирного. Экран вместо
     * этого говорит «ролей 10, а игроков 11» и держит рядом живую «По умолчанию»: та же
     * подстановка, но по просьбе.
     */
    @Test
    fun `a remembered roster that does not fit today's table is kept and the gap is named`() = runTest {
        val settings = FakeSettingsRepository()
        val roles = FakeCustomRoleRepository()

        val yesterday = TableSetupViewModel.forNewTable(roles, settings, playerCount = 10, minPlayersMessage = minPlayersMessage)
        yesterday.setCount(BuiltInRoles.DOCTOR, 1)
        yesterday.setCount(BuiltInRoles.CIVILIAN, 5)
        yesterday.rememberTable()

        val today = TableSetupViewModel.forNewTable(roles, settings, playerCount = 11, minPlayersMessage = minPlayersMessage)

        assertEquals(yesterday.state.roster, today.state.roster, "вчерашний состав обязан остаться на экране")
        assertTrue(RosterError.CountMismatch in today.state.errors, "недобор называется вслух")
        assertFalse(today.state.canStart, "мёртвый путь вперёд, пока состав не сошёлся")

        // И одно нажатие «По умолчанию» приводит стол в порядок — уже по просьбе ведущего.
        today.resetToSuggestion()
        assertEquals(RosterSuggester.suggest(11), today.state.roster)
        assertTrue(today.state.canStart)
    }

    /**
     * И при этом **переключатели стола помнятся всегда**: они про то, как клуб играет,
     * а не про то, сколько человек сегодня пришло. Потерять их вместе с составом значило бы
     * наказать ведущего за то, что кто-то не пришёл.
     */
    @Test
    fun `the table rules survive a change in the number of players`() = runTest {
        val settings = FakeSettingsRepository()
        val roles = FakeCustomRoleRepository()

        val yesterday = TableSetupViewModel.forNewTable(roles, settings, playerCount = 10, minPlayersMessage = minPlayersMessage)
        yesterday.setDealMode(DealMode.APP_DEALS)
        yesterday.setFirstNightIsIntro(false)
        yesterday.setFirstDayNoVote(true)
        yesterday.setRaiseAllOnTie(false)
        yesterday.setSkipVoteOnMajority(true)
        yesterday.setFactionMayShootItsOwn(true)
        yesterday.rememberTable()

        val today = TableSetupViewModel.forNewTable(roles, settings, playerCount = 11, minPlayersMessage = minPlayersMessage)

        assertEquals(DealMode.APP_DEALS, today.state.dealMode)
        assertFalse(today.state.firstNightIsIntro)
        assertTrue(today.state.firstDayNoVote)
        assertFalse(today.state.raiseAllOnTie)
        assertTrue(today.state.skipVoteOnMajority)
        assertTrue(today.state.factionMayShootItsOwn)
    }

    /** Экран пишет своё и не трогает чужого: «не гасить экран» живёт в тех же настройках. */
    @Test
    fun `remembering the table leaves the rest of the settings alone`() = runTest {
        val settings = FakeSettingsRepository(HostSettings(keepScreenOn = false))

        val vm = TableSetupViewModel.forNewTable(FakeCustomRoleRepository(), settings, playerCount = 12, minPlayersMessage = minPlayersMessage)
        vm.rememberTable()

        assertFalse(settings.observe().first().keepScreenOn)
        assertEquals(12, settings.observe().first().lastPlayerCount)
    }
}
