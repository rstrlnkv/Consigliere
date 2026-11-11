package me.strlnkv.mafia.app.night

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.app.common.WakeStatus
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.common.wakeItemLabel
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

class NightViewModelTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3: nightCopy needs AbilityWords and NightWords, neither of which has a
    // Context — read from values-ru/ by key, the same shape ClubRecordTest already
    // draws. This file asserts the actual cadence word, so the fixture must be real.
    private val words = testNightWords()
    private val factionWords = testFactionWords()

    private fun nightCopy(prompt: NightPrompt, catalog: RoleCatalog, gameId: String, night: Int) =
        nightCopy(prompt, catalog, gameId, night, testAbilityWords(), words, factionWords)

    // 2 мафии (коллективный шаг), 1 шериф (проверка), 2 доктора (соло-шаг с двумя
    // носителями), 2 мирных — одного стола хватает на все три ловушки задачи.
    private val roster = mapOf(
        BuiltInRoles.MAFIA to 2,
        BuiltInRoles.SHERIFF to 1,
        BuiltInRoles.DOCTOR to 2,
        BuiltInRoles.CIVILIAN to 2,
    )

    private val bySeat = mapOf(
        SeatNo(1) to BuiltInRoles.MAFIA,
        SeatNo(2) to BuiltInRoles.MAFIA,
        SeatNo(3) to BuiltInRoles.SHERIFF,
        SeatNo(4) to BuiltInRoles.DOCTOR,
        SeatNo(5) to BuiltInRoles.DOCTOR,
        SeatNo(6) to BuiltInRoles.CIVILIAN,
        SeatNo(7) to BuiltInRoles.CIVILIAN,
    )

    private suspend fun session(firstNightIsIntro: Boolean = false): GameSession {
        val archive = FakeArchive()
        val game = Game(catalog)
        game.start(
            TableConfig(roster, firstNightIsIntro = firstNightIsIntro),
            bySeat.keys.sortedBy { it.value }.map { Seat(it, "И${it.value}") },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(bySeat)
        archive.create("g1", startedAt = 0L)
        return GameSession("g1", game, catalog, archive)
    }

    @Test
    fun `steps come from the engine's planner, not the screen`() = runTest {
        val s = session()
        val vm = NightViewModel(s, words)

        assertEquals(s.nightPlan(), vm.steps)
    }

    @Test
    fun `a collective step is labelled by faction, never by a role name`() = runTest {
        val vm = NightViewModel(session(), words)

        val prompt = vm.prompt
        assertIs<NightPrompt.Collective>(prompt)
        assertEquals(Faction.BLACK, prompt.faction)
        assertEquals(listOf(SeatNo(1), SeatNo(2)), prompt.wakingSeats)
    }

    /**
     * Мест 1 и 2 в списке нет: это сама мафия. Команда не стреляет в своих — правило стола,
     * и считает его планировщик, а не экран: перепиши его здесь, и запрет разошёлся бы
     * с тем, что позволит фасад.
     */
    @Test
    fun `the collective step drops its own seats from the targets the planner gives`() = runTest {
        val vm = NightViewModel(session(), words)

        val prompt = vm.prompt
        assertIs<NightPrompt.Collective>(prompt)
        assertEquals((3..7).map { SeatNo(it) }, prompt.allowedTargets)
    }

    /**
     * Ignored, not thrown (see [NightViewModel.choose]): an ally is not a legal target on this
     * step, same as a stale tap for a step the wizard has already left, and the model answers
     * both the same way — nothing changes.
     */
    @Test
    fun `choosing an ally on the collective step is ignored`() = runTest {
        val vm = NightViewModel(session(), words)
        val before = vm.draft

        vm.choose(SeatNo(2))

        assertEquals(before, vm.draft, "an ally is not a legal target, and the tap changed nothing")
    }

    @Test
    fun `choosing on the collective step is visible regardless of which member chose`() = runTest {
        val vm = NightViewModel(session(), words)

        vm.choose(SeatNo(6))

        val prompt = vm.prompt
        assertIs<NightPrompt.Collective>(prompt)
        assertEquals(SeatNo(6), prompt.chosen)
    }

    /** Sheriff on their own seat, NOT_SELF: ignored the same way a stale tap is (see [NightViewModel.choose]). */
    @Test
    fun `choosing an illegal target is ignored`() = runTest {
        val vm = NightViewModel(session(), words)
        vm.next() // на шаг шерифа — у него NOT_SELF
        val before = vm.draft

        vm.choose(SeatNo(3))

        assertEquals(before, vm.draft, "the sheriff cannot check themself, and the tap changed nothing")
    }

    @Test
    fun `a solo step with two holders is asked one at a time`() = runTest {
        val vm = NightViewModel(session(), words)
        vm.next() // мафия -> шериф
        vm.next() // шериф -> доктор, носитель 1 из 2

        val first = vm.prompt
        assertIs<NightPrompt.Individual>(first)
        assertEquals("Doctor", first.roleName)
        assertEquals(SeatNo(4), first.actorSeat)
        assertEquals(1, first.position)
        assertEquals(2, first.total)

        vm.choose(SeatNo(6))
        vm.next() // тот же шаг, носитель 2 из 2 — не следующий верхнеуровневый шаг

        val second = vm.prompt
        assertIs<NightPrompt.Individual>(second)
        assertEquals(SeatNo(5), second.actorSeat)
        assertEquals(2, second.position)
        assertEquals(2, second.total)
        assertNull(second.chosen, "выбор первого доктора не должен утечь второму")

        vm.choose(SeatNo(7))
        vm.next()

        assertTrue(vm.finished, "оба доктора спрошены — шагов больше нет")
        assertEquals(NightPrompt.Done, vm.prompt, "мастер пройден — это не «ночь без действий»")
    }

    @Test
    fun `stepping back crosses from a holder back into the previous top-level step`() = runTest {
        val vm = NightViewModel(session(), words)
        vm.next() // шериф
        vm.next() // доктор 1/2
        vm.next() // доктор 2/2

        vm.previous() // назад к доктору 1/2
        assertEquals(1, (vm.prompt as NightPrompt.Individual).position)

        vm.previous() // назад к шерифу — единственному носителю своего шага
        val prompt = vm.prompt
        assertIs<NightPrompt.Individual>(prompt)
        assertEquals("Sheriff", prompt.roleName)
        assertEquals(1, prompt.position)
        assertEquals(1, prompt.total)
    }

    /**
     * Возврат — не «отменить». Он двигает мастер по черновику и **ничего не пишет**:
     * в партии до «Закончить ночь» не меняется ничего, поэтому и откатывать нечего.
     * Заявка, введённая на шаге, обязана остаться на нём — иначе ведущий, промахнувшийся
     * по «Дальше», терял бы вместе с шагом и ответ, ради которого на него вернулся.
     */
    @Test
    fun `the way back is offered everywhere except the very first step`() = runTest {
        val vm = NightViewModel(session(), words)

        assertFalse(vm.canGoBack, "с первого шага возвращаться некуда")

        vm.next() // шериф
        assertTrue(vm.canGoBack)

        vm.next() // доктор 1/2
        assertTrue(vm.canGoBack)

        vm.next() // доктор 2/2 — тот же шаг, второй носитель: назад всё равно есть куда
        assertTrue(vm.canGoBack)
    }

    @Test
    fun `going back lowers the step and keeps the choice made on it`() = runTest {
        val vm = NightViewModel(session(), words)
        vm.choose(SeatNo(6)) // мафия стреляет в мирного
        vm.next()
        vm.choose(SeatNo(1)) // шериф проверяет мафию

        val sheriffStep = (vm.prompt as NightPrompt.Individual).step
        assertEquals(1, vm.steps.indexOf(sheriffStep))

        vm.previous()

        val back = vm.prompt
        assertIs<NightPrompt.Collective>(back)
        assertEquals(0, vm.steps.indexOf(back.step), "номер шага уменьшился")
        assertEquals(SeatNo(6), back.chosen, "заявка шага пережила возврат")

        vm.next()
        val forward = vm.prompt
        assertIs<NightPrompt.Individual>(forward)
        assertEquals(SeatNo(1), forward.chosen, "заявка шага, с которого ушли, тоже цела")
        assertEquals(
            RevealedInfo.OfFaction(Faction.BLACK),
            forward.checkResult,
            "и ответ проверки считается по ней заново, а не показывается по памяти",
        )
    }

    /** Возврат внутри шага `SOLO` — тот же самый возврат: носитель, а не шаг. */
    @Test
    fun `going back inside a solo step keeps each holder's own choice`() = runTest {
        val vm = NightViewModel(session(), words)
        vm.next() // шериф
        vm.next() // доктор 1/2
        vm.choose(SeatNo(6))
        vm.next() // доктор 2/2
        vm.choose(SeatNo(7))

        vm.previous()

        val first = vm.prompt
        assertIs<NightPrompt.Individual>(first)
        assertEquals(1, first.position)
        assertEquals(SeatNo(6), first.chosen)
    }

    @Test
    fun `stepping back before the first step does nothing`() = runTest {
        val vm = NightViewModel(session(), words)

        vm.previous()

        assertEquals(0, vm.steps.indexOf((vm.prompt as NightPrompt.Collective).step))
    }

    @Test
    fun `the check answer is visible on the step itself, from the engine's own resolver`() = runTest {
        val vm = NightViewModel(session(), words)
        vm.next() // на шаг шерифа

        assertNull((vm.prompt as NightPrompt.Individual).checkResult, "до выбора цели отвечать нечего")

        vm.choose(SeatNo(1)) // мафия — шериф должен увидеть чёрный

        val prompt = vm.prompt
        assertIs<NightPrompt.Individual>(prompt)
        assertEquals(RevealedInfo.OfFaction(Faction.BLACK), prompt.checkResult)
    }

    @Test
    fun `a godfather's check shows red, exactly what the sheriff sees, engine-computed`() = runTest {
        // Отдельный стол: дон отсутствует, крёстный на его месте — маскировка SHOWS_AS_RED
        // должна примениться сама, без единой строчки этого правила в экране.
        val archive = FakeArchive()
        val roster = mapOf(
            BuiltInRoles.GODFATHER to 1,
            BuiltInRoles.SHERIFF to 1,
            BuiltInRoles.CIVILIAN to 3,
        )
        val godfatherSeats = mapOf(
            SeatNo(1) to BuiltInRoles.GODFATHER,
            SeatNo(2) to BuiltInRoles.SHERIFF,
            SeatNo(3) to BuiltInRoles.CIVILIAN,
            SeatNo(4) to BuiltInRoles.CIVILIAN,
            SeatNo(5) to BuiltInRoles.CIVILIAN,
        )
        val game = Game(catalog)
        game.start(
            TableConfig(roster),
            godfatherSeats.keys.sortedBy { it.value }.map { Seat(it, "И${it.value}") },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(godfatherSeats)
        archive.create("g2", startedAt = 0L)
        val s = GameSession("g2", game, catalog, archive)

        val vm = NightViewModel(s, words)
        vm.next() // крёстный (коллективный шаг) -> шериф
        vm.choose(SeatNo(1)) // шериф проверяет крёстного

        val prompt = vm.prompt
        assertIs<NightPrompt.Individual>(prompt)
        assertEquals(
            RevealedInfo.OfFaction(Faction.RED),
            prompt.checkResult,
            "крёстный маскируется под красного — это решает движок, не экран",
        )
    }

    @Test
    fun `finishing is only possible once the wizard has walked to the end`() = runTest {
        val vm = NightViewModel(session(), words)
        assertFalse(vm.finished)

        while (!vm.finished) vm.next()

        assertTrue(vm.finished)
    }

    /**
     * **Считаются шаги, а не заявки.** Ведущий вправе пройти шаг, не выбрав цели, и кнопка
     * оживёт: она ждёт конца мастера, а не заполненного черновика.
     */
    @Test
    fun `an unfinished wizard counts the steps the night is still waiting for`() = runTest {
        val vm = NightViewModel(session(), words)
        vm.choose(SeatNo(6)) // черновик заполняется, но мастер стоит на первом шаге

        assertFalse(vm.finished)
        assertEquals("осталось 3 шага", vm.waitingFor)
    }

    @Test
    fun `the waiting count shrinks as the wizard walks`() = runTest {
        val vm = NightViewModel(session(), words)
        vm.next()

        assertEquals("осталось 2 шага", vm.waitingFor)

        vm.next()
        assertEquals("остался 1 шаг", vm.waitingFor, "единственный шаг склоняется в единственном числе")
    }

    /**
     * **Строка не растёт со столом, и в этом весь смысл счёта.**
     *
     * Перечисление ролей давало на полном каталоге 212 знаков — четыре строки в 60 dp, —
     * и укорачивалось с каждым шагом, двигая список над собой. Счёт не переносится ни при
     * каком столе: длиннее «осталось 20 шагов» он не бывает.
     */
    @Test
    fun `строка ожидания не растёт со столом`() = runTest {
        val vm = NightViewModel(session(), words)
        val lengths = buildList {
            while (!vm.finished) {
                vm.waitingFor?.let { add(it.length) }
                vm.next()
            }
        }

        assertTrue(lengths.isNotEmpty(), "мастер кончился, не сказав ни разу, чего ждёт")
        assertTrue(
            lengths.all { it <= "осталось 20 шагов".length },
            "строка ожидания переросла самый длинный возможный счёт: $lengths",
        )
    }

    @Test
    fun `a wizard walked to the end waits for nothing`() = runTest {
        val vm = NightViewModel(session(), words)

        while (!vm.finished) vm.next()

        assertNull(vm.waitingFor)
    }

    @Test
    fun `an intro night has no steps and can be finished right away`() = runTest {
        val s = session(firstNightIsIntro = true)
        val vm = NightViewModel(s, words)

        assertTrue(vm.steps.isEmpty())
        assertTrue(vm.finished)
        assertEquals(NightPrompt.Empty, vm.prompt)

        vm.commit()
        assertEquals(Phase.Day(1), s.state.value.phase)
    }

    @Test
    fun `committing resolves the draft and moves the game to day`() = runTest {
        val s = session()
        val vm = NightViewModel(s, words)
        vm.choose(SeatNo(6)) // мафия стреляет в 6

        while (!vm.finished) vm.next()
        val outcome = vm.commit()

        assertEquals(listOf(SeatNo(6)), outcome.deaths.map { it.seat })
        assertEquals(Phase.Day(1), s.state.value.phase)
    }

    @Test
    fun `cancelling after a commit rolls back the game and resets the wizard`() = runTest {
        val s = session()
        val vm = NightViewModel(s, words)
        while (!vm.finished) vm.next()
        vm.commit()
        assertEquals(Phase.Day(1), s.state.value.phase)

        vm.cancel()

        assertEquals(Phase.Night(1), s.state.value.phase, "отмена возвращает состояние партии")
        assertFalse(vm.finished, "и возвращает мастер в начало ночи")
        assertEquals(vm.steps.first(), (vm.prompt as NightPrompt.Collective).step)
    }

    @Test
    fun `cancelling before any commit only resets the wizard, the game is untouched`() = runTest {
        val s = session()
        val vm = NightViewModel(s, words)
        vm.choose(SeatNo(6))
        vm.next()

        vm.cancel()

        assertEquals(Phase.Night(1), s.state.value.phase)
        assertEquals(0, vm.steps.indexOf((vm.prompt as NightPrompt.Collective).step))
        assertNull((vm.prompt as NightPrompt.Collective).chosen, "черновик должен быть свежим")
    }


    /**
     * Лента фаз рисуется по `wakeOrder`, и он обязан доехать до экрана из каталога, а не
     * быть угаданным там по порядку шагов: две роли одного десятка стоят в одной колонке,
     * и никакого другого признака этой колонки в шаге нет.
     */
    @Test
    fun `the ribbon carries the wake order of every step`() = runTest {
        val stack = NightViewModel(session(), words).wakeStack

        assertEquals(
            listOf(20 to "Мафия", 40 to "Sheriff", 50 to "Doctor"),
            stack.map { it.wakeOrder to wakeItemLabel(it, factionWords) },
        )
        assertEquals(
            listOf(WakeStatus.CURRENT, WakeStatus.FUTURE, WakeStatus.FUTURE),
            stack.map { it.status },
        )
    }

    /**
     * `NightPlanner` молча убирает исчерпанный `ONCE_PER_GAME` из плана — ясновидящий,
     * посмотревший свою одну проверку, просто перестаёт существовать для мастера. Лента
     * обязана помнить его до конца партии зачёркнутым: пропавшая строка заставляет ведущего
     * гадать, не потерял ли он шаг.
     */
    @Test
    fun `a spent once-per-game role stays in the ribbon, struck through`() = runTest {
        val archive = FakeArchive()
        val roster = mapOf(
            BuiltInRoles.MAFIA to 1,
            BuiltInRoles.SEER to 1,
            BuiltInRoles.CIVILIAN to 3,
        )
        val bySeat = mapOf(
            SeatNo(1) to BuiltInRoles.MAFIA,
            SeatNo(2) to BuiltInRoles.SEER,
            SeatNo(3) to BuiltInRoles.CIVILIAN,
            SeatNo(4) to BuiltInRoles.CIVILIAN,
            SeatNo(5) to BuiltInRoles.CIVILIAN,
        )
        val game = Game(catalog)
        game.start(
            TableConfig(roster),
            bySeat.keys.sortedBy { it.value }.map { Seat(it, "И${it.value}") },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(bySeat)
        archive.create("g3", startedAt = 0L)
        val s = GameSession("g3", game, catalog, archive)

        val first = NightViewModel(s, words)
        assertEquals(
            listOf("Мафия", "Seer"),
            first.wakeStack.map { wakeItemLabel(it, factionWords) },
            "в первую ночь ясновидящий ещё в плане",
        )
        first.choose(SeatNo(3)) // мафия стреляет в место 3
        first.next()
        first.choose(SeatNo(4)) // ясновидящий тратит свою единственную проверку
        first.next()
        first.commit()
        s.endDay()

        val second = NightViewModel(s, words).wakeStack

        assertEquals(listOf("Мафия", "Seer"), second.map { wakeItemLabel(it, factionWords) })
        assertEquals(
            listOf(WakeStatus.CURRENT, WakeStatus.SPENT),
            second.map { it.status },
            "потраченная проверка остаётся строкой, а не исчезает вместе с шагом",
        )
        assertEquals(41, second.last().wakeOrder, "и остаётся в своей колонке, а не в конце ленты")
    }


    /**
     * **Шага нет по двум разным причинам, и слова у них разные.** «Действий этой ночью нет»
     * верно для ночи знакомства и для стола, где никто не просыпается. На выходе из мастера
     * оно врёт: заявки ведущий только что ввёл, и они ждут «Закончить».
     *
     * **Ни та, ни другая строка больше не посылает на доску.** Ночь заканчивают кнопкой
     * в нижнем ряду этого же экрана ([[what-the-room-decides#The board is a journal, and the night is ended from its last step]]), а доска с тех пор только журнал. Прежний текст
     * пережил перенос кнопки и посылал ведущего туда, где действия больше нет, — найдено
     * на телефоне, за живым столом это стоило бы двух лишних касаний.
     */
    @Test
    fun `an empty night and a finished master do not say the same thing`() = runTest {
        val intro = NightViewModel(session(firstNightIsIntro = true), words)
        assertEquals(NightPrompt.Empty, intro.prompt, "в ночи знакомства действий и правда нет")

        val played = NightViewModel(session(), words)
        while (!played.finished) played.next()
        assertEquals(NightPrompt.Done, played.prompt, "мастер пройден — ночь полна заявок")

        val empty = nightCopy(NightPrompt.Empty, catalog, gameId = "тест", night = 1)
        val done = nightCopy(NightPrompt.Done, catalog, gameId = "тест", night = 1)

        assertEquals("Действий этой ночью нет", empty.who, "пустая ночь названа своим именем")
        assertNotEquals(empty.who, done.who, "пройденный мастер не отрицает собранные заявки")
        assertNotEquals(empty.question, done.question)
        assertTrue(
            "ночь" in done.question,
            "пройденный мастер молчит о том, что ночь пора кончать: ${done.question}",
        )
        for (question in listOf(empty.question, done.question)) {
            assertTrue(
                "доск" !in question.lowercase(),
                "строка снова посылает на доску, где кнопки нет: $question",
            )
        }
    }

    // ── Подпись действия ([[the-game-screens-on-any-phone#The night's line is laid out as it is spoken]]) ──

    private fun solo(roleId: RoleId, position: Int = 1, total: Int = 1) = NightPrompt.Individual(
        step = NightStep(roleId = roleId, abilityIndex = 0, actor = Actor.SOLO, actorSeats = listOf(SeatNo(4))),
        roleName = catalog.role(roleId).name,
        actorSeat = SeatNo(4),
        position = position,
        total = total,
        allowedTargets = listOf(SeatNo(1)),
        chosen = null,
        checkResult = null,
    )

    /**
     * **Подпись называет частоту, а не имя — и только когда частота новость.**
     *
     * Имя стояло здесь третьим повтором: реплика над подписью уже назвала действующего,
     * и линейка под сеткой называла его же. Частота — единственное, чего на экране нет
     * больше нигде.
     *
     * Но «каждую ночь» **ночью** — это умолчание, а не новость: оно ничего не сообщает
     * и занимает одну из двух секунд, за которые подпись читают. На соседних шагах это
     * читалось разнобоем — «Стреляет» против «Проверяет · каждую ночь», — при том что
     * `AbilityText.cadenceSentence` вывел то же правило для карточки роли раньше.
     *
     * Разница между разовой и еженощной от этого не пропала, а стала **сильнее**: пусто
     * против «один раз за партию» заметнее, чем два разных набора слов.
     */
    @Test
    fun `частота печатается, только когда она новость`() {
        val nightly = nightCopy(solo(BuiltInRoles.BODYGUARD), catalog, gameId = "тест", night = 1)
        val once = nightCopy(solo(BuiltInRoles.GUNMAN), catalog, gameId = "тест", night = 1)

        assertEquals("Защищает", nightly.action)
        // **`null`, а не пустая строка.** Пустую подпись печатала как хвост и ставила перед
        // ней разделитель: на телефоне это выглядело как «Идёт ·» — половина строки, которой
        // нет. Отсутствие хвоста обязано называться отсутствием.
        assertEquals(null, nightly.actionTail, "«каждую ночь» ночью — умолчание, а не новость")

        assertEquals("Стреляет", once.action)
        assertEquals("один раз за партию", once.actionTail)

        assertNotEquals(
            nightly.actionTail,
            once.actionTail,
            "разовая способность и еженощная обязаны читаться по-разному — иначе подпись молчит",
        )
    }

    /**
     * Имени в подписи нет ни в каком виде. Проверяется мутацией: вернуть туда
     * `names.nominative(prompt.actorSeat)` обязано уронить именно этот тест.
     */
    @Test
    fun `имени действующего в подписи больше нет`() {
        for (roleId in listOf(BuiltInRoles.BODYGUARD, BuiltInRoles.GUNMAN, BuiltInRoles.DOCTOR)) {
            val tail = nightCopy(solo(roleId), catalog, gameId = "тест", night = 1).actionTail
            assertTrue(
                tail == null || tail == "один раз за партию",
                "подпись ${catalog.role(roleId).name} говорит «$tail» — это не частота",
            )
        }
    }

    /**
     * «Какой из двух докторов сейчас» подпись сообщать не перестала: счётчик носителей
     * стоял вторым хвостом и вторым остаётся. Разделитель при этом **не остаётся висеть**:
     * у еженощной роли перед ним теперь пусто, и « · 2 из 2» с ведущей точкой было бы
     * мусором на экране, который считает секунды.
     */
    @Test
    fun `счётчик носителей роли не тащит за собой пустую частоту`() {
        val second = nightCopy(solo(BuiltInRoles.DOCTOR, position = 2, total = 2), catalog, gameId = "тест", night = 1)
        assertEquals("2 из 2", second.actionTail)

        val onceOfTwo = nightCopy(solo(BuiltInRoles.GUNMAN, position = 1, total = 2), catalog, gameId = "тест", night = 1)
        assertEquals("один раз за партию · 1 из 2", onceOfTwo.actionTail, "новость и счётчик стоят рядом")
    }

    /**
     * **A tap on the step just left lands on the next one and kills the night.** A step's seat grid
     * stays on screen for the frame after "Next", and `choose` answers a seat the new step does not
     * allow with `require` — straight from `onChoose = vm::choose`, outside `move`. The probe walks
     * the plan to the first "Next" that narrows the choice and taps the seat the step on screen
     * still offered.
     */
    @Test
    fun `a tap drawn on the step just left changes nothing on the next`() = runTest {
        val vm = NightViewModel(session(), words)
        fun offered(prompt: NightPrompt): List<SeatNo>? = when (prompt) {
            is NightPrompt.Collective -> prompt.allowedTargets
            is NightPrompt.Individual -> prompt.allowedTargets
            else -> null
        }
        var stale: SeatNo? = null
        while (stale == null && !vm.finished) {
            val drawn = offered(vm.prompt).orEmpty()
            vm.next()
            val now = offered(vm.prompt) ?: break
            stale = drawn.firstOrNull { it !in now }
        }
        val seat = checkNotNull(stale) { "no Next on this table narrows the choice — the probe looks at nothing" }
        val draft = vm.draft

        vm.choose(seat)

        assertEquals(draft, vm.draft, "a tap drawn on the step before changed this step's choice")
    }
}
