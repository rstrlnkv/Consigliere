package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameTest {

    private val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
    private val seats = listOf(Seat(seat(1), "Аня"), Seat(seat(2), "Боря"), Seat(seat(3), "Вика"))

    private fun startedGame(): Game {
        val game = Game(catalog)
        game.start(config(roster), seats, roster.keys.map { catalog.role(it) })
        game.assignRoles(
            mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.CIVILIAN, seat(3) to BuiltInRoles.CIVILIAN)
        )
        return game
    }

    @Test
    fun `overflowing vote totals cannot enter the log`() {
        val game = startedGame()
        game.commitNight(emptyList())
        val before = game.events.toList()
        val round = VoteRound(emptyList(), mapOf(seat(1) to 1, seat(2) to Int.MAX_VALUE))
        assertFailsWith<IllegalArgumentException> { game.commitVote(listOf(round)) }
        assertEquals(before, game.events)
    }

    @Test
    fun `state is the fold of applied events`() {
        val game = startedGame()
        assertEquals(Phase.Night(1), game.state.phase)
        assertEquals(3, game.state.players.size)
    }

    @Test
    fun `undo removes the last event and its effect`() {
        val game = startedGame()
        game.removePlayer(seat(2), RemovalReason.HOST_DECISION)
        assertFalse(game.state.player(seat(2)).alive)

        game.undo()
        assertTrue(game.state.player(seat(2)).alive)
        assertEquals(2, game.events.size)
    }

    @Test
    fun `undo on an empty game does nothing`() {
        val game = Game(catalog)
        game.undo()
        assertEquals(emptyList(), game.events)
    }

    @Test
    fun `commit night resolves and stores one event`() {
        val game = startedGame()
        val before = game.events.size
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2))))

        assertEquals(before + 1, game.events.size)
        assertFalse(game.state.player(seat(2)).alive)
        assertEquals(Phase.Day(1), game.state.phase)
    }

    @Test
    fun `finishing the game is a separate move the caller makes`() {
        val game = startedGame()
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2))))
        assertEquals(WinState.Won(Faction.BLACK), game.winState())

        game.finish()
        assertEquals(Phase.Finished, game.state.phase)
        assertEquals(Faction.BLACK, game.state.winner)
    }

    @Test
    fun `a game restored from events equals the original`() {
        val game = startedGame()
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(3))))
        val restored = Game.from(game.events)
        assertEquals(game.state, restored.state)
    }

    @Test
    fun `a restored game reads the roles stored in it, not the current catalog`() {
        val game = startedGame()
        val restored = Game.from(game.events)
        // Каталог собран из события, а не из RoleCatalog.builtIn(): в нём только роли этого стола.
        assertEquals(BuiltInRoles.MAFIA, restored.state.player(seat(1)).roleId)
        assertEquals("Mafia", restored.state.roleOf(seat(1), RoleCatalog.of((game.events.first() as GameEvent.TableSet).roles)).name)
    }

    @Test
    fun `the intro night refuses actions`() {
        val game = Game(catalog)
        game.start(config(roster, firstNightIsIntro = true), seats, roster.keys.map { catalog.role(it) })
        game.assignRoles(
            mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.CIVILIAN, seat(3) to BuiltInRoles.CIVILIAN)
        )

        assertFailsWith<IllegalArgumentException> {
            game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2))))
        }
        // Пустую ночь знакомства свести можно — она и должна быть пустой.
        game.commitNight(emptyList())
        assertEquals(Phase.Day(1), game.state.phase)
    }

    @Test
    fun `a decided game refuses to be played further`() {
        val game = startedGame()
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2))))
        assertEquals(WinState.Won(Faction.BLACK), game.winState())

        // Победа есть, GameFinished ещё нет — фасад не даёт продолжать вслепую.
        assertFailsWith<IllegalStateException> { game.endDay() }

        game.finish()
        assertFailsWith<IllegalStateException> { game.commitNight(emptyList()) }
    }

    @Test
    fun `a day can end without a vote`() {
        val game = startedGame()
        game.commitNight(emptyList())
        assertEquals(Phase.Day(1), game.state.phase)

        game.endDay()
        assertEquals(Phase.Night(2), game.state.phase)
        assertTrue(game.events.last() is GameEvent.DayEnded)
    }

    @Test
    fun `ending a day is refused at night`() {
        val game = startedGame()
        assertFailsWith<IllegalStateException> { game.endDay() }
    }

    // --- 18.5: именованные ходы вместо голого apply ---

    @Test
    fun `start refuses to run on a table that is already set`() {
        val game = startedGame()
        assertFailsWith<IllegalStateException> {
            game.start(config(mapOf(BuiltInRoles.CIVILIAN to 1)), listOf(Seat(seat(1), "Х")), listOf(catalog.role(BuiltInRoles.CIVILIAN)))
        }
    }

    @Test
    fun `assignRoles refuses outside the role-assignment phase`() {
        val game = startedGame()
        game.commitNight(emptyList())
        assertFailsWith<IllegalStateException> {
            game.assignRoles(mapOf(seat(1) to BuiltInRoles.MAFIA))
        }
    }

    @Test
    fun `assignRoles refuses a deal that repeats a role the roster has once`() {
        val game = Game(catalog)
        game.start(config(roster), seats, roster.keys.map { catalog.role(it) })
        assertFailsWith<IllegalArgumentException> {
            game.assignRoles(
                mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.MAFIA, seat(3) to BuiltInRoles.CIVILIAN)
            )
        }
    }

    @Test
    fun `assignRoles refuses a deal that leaves a seat out`() {
        val game = Game(catalog)
        game.start(config(roster), seats, roster.keys.map { catalog.role(it) })
        assertFailsWith<IllegalArgumentException> {
            game.assignRoles(mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.CIVILIAN))
        }
    }

    @Test
    fun `assignRoles refuses a deal that adds a seat the table does not have`() {
        val game = Game(catalog)
        game.start(config(roster), seats, roster.keys.map { catalog.role(it) })
        assertFailsWith<IllegalArgumentException> {
            game.assignRoles(
                mapOf(
                    seat(1) to BuiltInRoles.MAFIA,
                    seat(2) to BuiltInRoles.CIVILIAN,
                    seat(3) to BuiltInRoles.CIVILIAN,
                    seat(4) to BuiltInRoles.CIVILIAN,
                )
            )
        }
    }

    @Test
    fun `removePlayer refuses once the game is decided`() {
        val game = startedGame()
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2))))
        game.finish()
        assertFailsWith<IllegalStateException> { game.removePlayer(seat(3), RemovalReason.LEFT_TABLE) }
    }

    @Test
    fun `finish refuses while the game is still undecided`() {
        val game = startedGame()
        assertFailsWith<IllegalStateException> { game.finish() }
    }

    // --- пропуск дня голосованием ---

    /**
     * Партия из `alive` живых в первом дне: один чёрный, остальные мирные.
     * Чёрный один — иначе паритет наступает раньше, чем мы успеваем голосовать.
     */
    private fun dayGameOf(alive: Int, skipVoteOnMajority: Boolean, firstDayNoVote: Boolean = false): Game {
        val skipRoster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to alive - 1)
        val skipSeats = (1..alive).map { Seat(seat(it), "Игрок $it") }
        val game = Game(catalog)
        game.start(
            config(skipRoster, skipVoteOnMajority = skipVoteOnMajority, firstDayNoVote = firstDayNoVote),
            skipSeats,
            skipRoster.keys.map { catalog.role(it) },
        )
        game.assignRoles(
            (1..alive).associate { seat(it) to if (it == 1) BuiltInRoles.MAFIA else BuiltInRoles.CIVILIAN }
        )
        game.commitNight(emptyList())
        return game
    }

    @Test
    fun `a skip that misses the threshold is refused`() {
        val game = dayGameOf(alive = 6, skipVoteOnMajority = true)
        val failure = assertFailsWith<IllegalArgumentException> { game.skipVote(votesFor = 3) }
        assertTrue("more than half" in failure.message.orEmpty(), "the error must name the rule: ${failure.message}")
    }

    @Test
    fun `a skip is refused when the table did not enable it`() {
        val game = dayGameOf(alive = 6, skipVoteOnMajority = false)
        assertFailsWith<IllegalArgumentException> { game.skipVote(votesFor = 5) }
    }

    @Test
    fun `a carried skip closes the day without killing anyone`() {
        val game = dayGameOf(alive = 6, skipVoteOnMajority = true)
        game.skipVote(votesFor = 4)
        assertEquals(6, game.state.alivePlayers.size)
        assertEquals(Phase.Night(2), game.state.phase)
    }

    @Test
    fun `a skip is written as its own event, not as an ended day`() {
        // Ради этого различия событие и заведено: в архиве «город отказался голосовать»
        // обязано отличаться и от `DayEnded`, и от голосования, никого не уведшего.
        val game = dayGameOf(alive = 6, skipVoteOnMajority = true)
        game.skipVote(votesFor = 4)

        val last = game.events.last()
        assertTrue(last is GameEvent.VoteSkipped, "последним событием должен быть VoteSkipped, а не $last")
        assertEquals(1, (last as GameEvent.VoteSkipped).day)
        assertEquals(4, last.votesFor)
    }

    @Test
    fun `the rounds played before the refusal are kept`() {
        // Круги были сыграны — значит, они в архиве. Иначе разбор партии не покажет,
        // что город сначала голосовал, а отказался уже после равенства.
        val game = dayGameOf(alive = 6, skipVoteOnMajority = true)
        val rounds = listOf(VoteRound(listOf(seat(2), seat(3)), mapOf(seat(2) to 2, seat(3) to 2)))
        game.skipVote(votesFor = 4, rounds = rounds)

        assertEquals(rounds, (game.events.last() as GameEvent.VoteSkipped).rounds)
    }

    @Test
    fun `a skip with more rounds than the vote allows is refused`() {
        // Третьего круга протокол не знает — `VoteResolver.next` на нём падает. Значит
        // расклад с тремя кругами законная игра не производит, и в архиве ему не место:
        // карточка партии и статистика вправе рассчитывать на два круга.
        val game = dayGameOf(alive = 6, skipVoteOnMajority = true)
        val round = VoteRound(listOf(seat(2), seat(3)), mapOf(seat(2) to 2, seat(3) to 2))

        val failure = assertFailsWith<IllegalArgumentException> {
            game.skipVote(votesFor = 4, rounds = List(3) { round })
        }

        assertTrue("at most two" in failure.message.orEmpty(), "the error must name the rule: ${failure.message}")
        assertTrue(game.events.none { it is GameEvent.VoteSkipped }, "в архиве ничего не осталось")
    }

    @Test
    fun `a skip after none, one or two rounds carries`() {
        // Парой к проверке выше: она обязана отсекать третий круг и только его.
        val round = VoteRound(listOf(seat(2), seat(3)), mapOf(seat(2) to 2, seat(3) to 2))

        for (played in 0..2) {
            val game = dayGameOf(alive = 6, skipVoteOnMajority = true)
            game.skipVote(votesFor = 4, rounds = List(played) { round })

            assertEquals(played, (game.events.last() as GameEvent.VoteSkipped).rounds.size)
        }
    }

    @Test
    fun `a skip is refused at night`() {
        val game = dayGameOf(alive = 6, skipVoteOnMajority = true)
        game.skipVote(votesFor = 4)
        assertFailsWith<IllegalStateException> { game.skipVote(votesFor = 6) }
    }

    @Test
    fun `more votes for the skip than there are living is refused`() {
        val game = dayGameOf(alive = 6, skipVoteOnMajority = true)
        assertFailsWith<IllegalArgumentException> { game.skipVote(votesFor = 7) }
    }

    @Test
    fun `a skip is refused on a day that has no vote`() {
        // Голосование в первый день не открывали — значит, и отказываться от него городу не от чего.
        // Иначе в архив ляжет отказ от голосования, которого на этом столе в этот день не бывает.
        val game = dayGameOf(alive = 6, skipVoteOnMajority = true, firstDayNoVote = true)
        assertFailsWith<IllegalArgumentException> { game.skipVote(votesFor = 4) }
    }

    @Test
    fun `a skip carries on the second day of a table with no first-day vote`() {
        // Запрет держится за день без голосования, а не за настройку стола: во второй день
        // голосование есть, значит есть и отказ от него.
        val game = dayGameOf(alive = 6, skipVoteOnMajority = true, firstDayNoVote = true)
        game.endDay()
        game.commitNight(emptyList())
        assertEquals(Phase.Day(2), game.state.phase)

        game.skipVote(votesFor = 4)
        assertTrue(game.events.last() is GameEvent.VoteSkipped, "во второй день пропуск должен пройти")
    }

    @Test
    fun `undo brings the day back after a skip`() {
        val game = dayGameOf(alive = 6, skipVoteOnMajority = true)
        game.skipVote(votesFor = 4)
        game.undo()
        assertEquals(Phase.Day(1), game.state.phase)
    }

    // --- 18.4: фасад считает исход голосования сам ---

    @Test
    fun `commitVote refuses on the first day when the table has no first-day vote`() {
        val game = Game(catalog)
        game.start(config(roster, firstDayNoVote = true), seats, roster.keys.map { catalog.role(it) })
        game.assignRoles(
            mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.CIVILIAN, seat(3) to BuiltInRoles.CIVILIAN)
        )
        game.commitNight(emptyList())

        assertFailsWith<IllegalArgumentException> {
            game.commitVote(listOf(VoteRound(listOf(seat(2)), mapOf(seat(2) to 2))))
        }
    }

    @Test
    fun `commitVote will not record an elimination the vote rules would not have produced`() {
        // Чёрных должно остаться меньше прочих, иначе паритет чёрных наступает
        // ещё до голосования и партия решена раньше, чем мы успеваем её проверить.
        val lawyerRoster = mapOf(BuiltInRoles.LAWYER to 1, BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 3)
        val lawyerSeats = listOf(
            Seat(seat(1), "А"), Seat(seat(2), "Б"), Seat(seat(3), "В"), Seat(seat(4), "Г"), Seat(seat(5), "Д"),
        )
        val game = Game(catalog)
        game.start(config(lawyerRoster), lawyerSeats, lawyerRoster.keys.map { catalog.role(it) })
        game.assignRoles(
            mapOf(
                seat(1) to BuiltInRoles.LAWYER,
                seat(2) to BuiltInRoles.MAFIA,
                seat(3) to BuiltInRoles.CIVILIAN,
                seat(4) to BuiltInRoles.CIVILIAN,
                seat(5) to BuiltInRoles.CIVILIAN,
            )
        )

        // Адвокат защищает место 3 от завтрашнего голосования.
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.LAWYER, 0, seat(3))))
        assertEquals(setOf(seat(3)), game.state.voteProtected)

        // Ведущий выставляет подзащитного единственным кандидатом с большинством голосов —
        // без 18.4 фасад молча записал бы его в изгнанные, раз список приходил снаружи.
        val step = game.commitVote(listOf(VoteRound(listOf(seat(3)), mapOf(seat(3) to 3))))

        assertEquals(VoteStep.Decided(emptyList(), VoteEnd.PROTECTED), step)
        assertTrue(game.state.player(seat(3)).alive, "адвокат защитил место, изгнания быть не должно")
        assertEquals(emptyList(), (game.events.last() as GameEvent.VoteResolved).eliminated)
    }

    // ── Коллективная атака не берёт своих ────────────────────────────────────────

    /** Стол из живой партии владельца: дон, мафия и трое мирных. */
    private fun donAndMafia(mayShootItsOwn: Boolean = false): Game {
        val donRoster = mapOf(BuiltInRoles.DON to 1, BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 3)
        val game = Game(catalog)
        game.start(
            config(donRoster, factionMayShootItsOwn = mayShootItsOwn),
            (1..5).map { Seat(seat(it), "И$it") },
            donRoster.keys.map { catalog.role(it) },
        )
        game.assignRoles(
            mapOf(
                seat(1) to BuiltInRoles.DON,
                seat(2) to BuiltInRoles.MAFIA,
                seat(3) to BuiltInRoles.CIVILIAN,
                seat(4) to BuiltInRoles.CIVILIAN,
                seat(5) to BuiltInRoles.CIVILIAN,
            )
        )
        return game
    }

    /**
     * Мафия застрелила собственного дона, и приложение не сказало ни слова. Теперь
     * говорит фасад: `allowedTargets` только подсказывает экрану, а экран может ошибиться
     * и черновик — устареть, поэтому дверь в историю обязана отказать сама.
     */
    @Test
    fun `the facade refuses a faction attack on its own`() {
        val game = donAndMafia()

        val refusal = assertFailsWith<IllegalArgumentException> {
            game.commitNight(listOf(NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(1))))
        }

        assertTrue("1" in refusal.message.orEmpty(), "отказ обязан назвать место: ${refusal.message}")
        assertEquals(2, game.events.size, "отказавший ход истории не меняет")
        assertTrue(game.state.player(seat(1)).alive)
    }

    /**
     * Тот же ход за столом, где ведущий правило включил. Клубы играют по-разному, и запрет
     * поэтому переключатель, а не приговор: где-то выстрел в своего фол, где-то просто
     * глупость, а записать случившееся ведущий обязан в обоих случаях.
     */
    @Test
    fun `the facade takes the same shot at a table that allows it`() {
        val game = donAndMafia(mayShootItsOwn = true)

        game.commitNight(listOf(NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(1))))

        assertFalse(game.state.player(seat(1)).alive)
    }

    /**
     * Правило принадлежит столу, а не сегодняшним настройкам ведущего: оно едет внутри
     * `TableSet`, как роли, — и партия, восстановленная из собственных событий, доигрывается
     * тем, с чем её собрали. Один и тот же ход, один и тот же каталог, два разных ответа.
     */
    @Test
    fun `a game plays by the rule its own table was built with`() {
        val allowing = Game.from(donAndMafia(mayShootItsOwn = true).events)
        assertTrue(allowing.state.config.factionMayShootItsOwn)
        allowing.commitNight(listOf(NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(1))))
        assertFalse(allowing.state.player(seat(1)).alive)

        val plain = Game.from(donAndMafia().events)
        assertFailsWith<IllegalArgumentException> {
            plain.commitNight(listOf(NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(1))))
        }
    }

    /**
     * Старая партия открывается. В архиве владельца уже есть ночь, где мафия убила дона:
     * свёртка обязана её принять, иначе сегодняшний запрет стёр бы вчерашнюю партию.
     * Терпит свёртка, отказывает фасад — это две разные двери, и правило стоит на второй.
     */
    @Test
    fun `the reducer still folds an archived shot at ones own`() {
        val game = donAndMafia()
        val shot = listOf(NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(1)))

        // `apply` — дверь воспроизведения архива: событие записывается как есть.
        game.apply(GameEvent.NightResolved(1, shot, NightResolver.resolve(game.state, catalog, shot)))

        assertFalse(game.state.player(seat(1)).alive, "дон убит — так эта ночь и была сыграна")
        assertEquals(game.state, Game.from(game.events).state, "партия обязана открыться такой, как записана")
    }

    /**
     * Запрет узкий нарочно. Одиночная атака своего проходит: стреляет игрок, а не фракция,
     * и красный стрелок вправе ошибиться в красном — отвечать за это ему одному.
     */
    @Test
    fun `the facade still takes a solo attack on ones own faction`() {
        val gunRoster = mapOf(BuiltInRoles.GUNMAN to 1, BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 3)
        val game = Game(catalog)
        game.start(config(gunRoster), (1..5).map { Seat(seat(it), "И$it") }, gunRoster.keys.map { catalog.role(it) })
        game.assignRoles(
            mapOf(
                seat(1) to BuiltInRoles.GUNMAN,
                seat(2) to BuiltInRoles.MAFIA,
                seat(3) to BuiltInRoles.CIVILIAN,
                seat(4) to BuiltInRoles.CIVILIAN,
                seat(5) to BuiltInRoles.CIVILIAN,
            )
        )

        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.GUNMAN, 0, seat(3))))

        assertFalse(game.state.player(seat(3)).alive)
    }
    /**
     * **Порядок мест — обещание, а не пожелание.**
     *
     * Ведущий ищет место по номеру, а не по имени, и место держится на его ряду до конца
     * партии. Пока фасад порядка не требовал, восстанавливали его читатели: четыре экрана
     * сортировали список на каждой перерисовке, а доска ночи успела прочитать его обоими
     * способами разом. Одно правило, записанное в пяти местах, — пять мест, где его можно
     * забыть.
     */
    @Test
    fun `the facade refuses seats that arrive out of order`() {
        val roles = listOf(BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN)
        val game = Game(catalog)
        val shuffled = listOf(seat(2), seat(1), seat(3)).map { Seat(it, "Игрок ${it.value}") }

        val refusal = assertFailsWith<IllegalArgumentException> {
            game.start(config(roles.groupingBy { it }.eachCount()), shuffled, roles.map(catalog::role))
        }

        assertTrue("out of order" in (refusal.message ?: ""), "the refusal must name the reason: ${refusal.message}")
        assertTrue(game.events.isEmpty(), "отказавший фасад не пишет событий")
    }

    @Test
    fun `a started game keeps its seats in order`() {
        val roles = List(10) { BuiltInRoles.CIVILIAN }
        val game = Game(catalog)
        game.start(
            config(mapOf(BuiltInRoles.CIVILIAN to 10)),
            List(10) { Seat(seat(it + 1), "Игрок ${it + 1}") },
            listOf(catalog.role(BuiltInRoles.CIVILIAN)),
        )

        val numbers = game.state.players.map { it.seat.value }
        assertEquals(numbers.sorted(), numbers, "свёртка обязана сохранить порядок мест: $numbers")
        assertEquals(roles.size, numbers.size)
    }
}
