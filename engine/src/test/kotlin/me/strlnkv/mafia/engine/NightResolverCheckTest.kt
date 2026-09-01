package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class NightResolverCheckTest {

    @Test
    fun `sheriff sees the faction`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(state, catalog, listOf(NightAction(seat(1), BuiltInRoles.SHERIFF, 0, seat(2))))
        assertEquals(
            listOf(CheckResult(seat(1), seat(2), RevealedInfo.OfFaction(Faction.BLACK))),
            outcome.checks,
        )
    }

    @Test
    fun `godfather shows as red to the sheriff`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.GODFATHER, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(state, catalog, listOf(NightAction(seat(1), BuiltInRoles.SHERIFF, 0, seat(2))))
        assertEquals(RevealedInfo.OfFaction(Faction.RED), outcome.checks.single().revealed)
    }

    /**
     * **Дон ищет шерифа и узнаёт «да или нет».**
     *
     * Прежде он получал точную роль и узнавал заодно доктора, красотку и всех остальных —
     * сильнее, чем даёт любой свод правил, и ведущему такое не объявишь одним словом.
     * Живая партия на стенде это и показала: проверив мирного, дон услышал «мирный».
     */
    @Test
    fun `don asks whether the target is the sheriff`() {
        val state = gameWith(listOf(BuiltInRoles.DON, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN))
        val donCheckIndex = catalog.role(BuiltInRoles.DON).abilities.indexOfFirst { it.action == ActionKind.CHECK }

        val found = NightResolver.resolve(
            state, catalog, listOf(NightAction(seat(1), BuiltInRoles.DON, donCheckIndex, seat(2))),
        )
        assertEquals(
            RevealedInfo.Match(BuiltInRoles.SHERIFF, matched = true),
            found.checks.single().revealed,
        )

        val missed = NightResolver.resolve(
            state, catalog, listOf(NightAction(seat(1), BuiltInRoles.DON, donCheckIndex, seat(3))),
        )
        assertEquals(
            RevealedInfo.Match(BuiltInRoles.SHERIFF, matched = false),
            missed.checks.single().revealed,
            "мирный обязан читаться как «не шериф», а не как «мирный»",
        )
    }

    /**
     * **Пассив, врущий про цвет, не врёт про роль.** Крёстный показывается шерифу красным —
     * и всё равно не шериф: подмена живёт на фракции, а вопрос дона о роли.
     */
    @Test
    fun `the godfather is still not the sheriff`() {
        val state = gameWith(listOf(BuiltInRoles.DON, BuiltInRoles.GODFATHER, BuiltInRoles.CIVILIAN))
        val donCheckIndex = catalog.role(BuiltInRoles.DON).abilities.indexOfFirst { it.action == ActionKind.CHECK }

        val outcome = NightResolver.resolve(
            state, catalog, listOf(NightAction(seat(1), BuiltInRoles.DON, donCheckIndex, seat(2))),
        )
        assertEquals(RevealedInfo.Match(BuiltInRoles.SHERIFF, matched = false), outcome.checks.single().revealed)
    }

    @Test
    fun `a checker killed the same night still gets the answer`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.SHERIFF, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(1)),
            ),
        )
        assertEquals(listOf(seat(1)), outcome.deaths.map { it.seat })
        assertEquals(1, outcome.checks.size)
    }

    @Test
    fun `a blocked don keeps the collective shot but loses his own check`() {
        // Единственная роль с двумя способностями. Проверяет, что фильтр блока смотрит
        // на способность, а не на роль: иначе дон сохранил бы и выстрел, и проверку.
        //
        // Мафия за столом вторая нарочно: коллективный выстрел остаётся, пока его делает
        // хоть кто-то незаблокированный. С одним доном выстрела не было бы вовсе — и это
        // проверяет `NightResolverBlockTest`, а здесь речь о другом.
        val state = gameWith(
            listOf(BuiltInRoles.COURTESAN, BuiltInRoles.DON, BuiltInRoles.SHERIFF, BuiltInRoles.MAFIA)
        )
        val checkIndex = catalog.role(BuiltInRoles.DON).abilities.indexOfFirst { it.action == ActionKind.CHECK }
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.DON, 0, seat(3)),
                NightAction(seat(2), BuiltInRoles.DON, checkIndex, seat(3)),
            ),
        )

        assertEquals(listOf(seat(3)), outcome.deaths.map { it.seat }, "коллективный выстрел блок не снимает")
        assertEquals(emptyList(), outcome.checks, "личную проверку — снимает")
    }

    @Test
    fun `blocked sheriff learns nothing`() {
        val state = gameWith(listOf(BuiltInRoles.COURTESAN, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.SHERIFF, 0, seat(1)),
            ),
        )
        assertEquals(emptyList(), outcome.checks)
    }

    @Test
    fun `lawyer marks the target as protected from the vote`() {
        val state = gameWith(listOf(BuiltInRoles.LAWYER, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(state, catalog, listOf(NightAction(seat(1), BuiltInRoles.LAWYER, 0, seat(2))))
        assertEquals(setOf(seat(2)), outcome.voteProtected)
    }

    @Test
    fun `a blocked vote protector protects nobody`() {
        val state = gameWith(
            listOf(BuiltInRoles.COURTESAN, BuiltInRoles.DEFENDER, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN)
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.DEFENDER, 0, seat(4)),
            ),
        )
        assertEquals(emptySet(), outcome.voteProtected)
    }

    @Test
    fun `voteProtected is canonical regardless of action input order`() {
        val state = gameWith(
            listOf(BuiltInRoles.LAWYER, BuiltInRoles.DEFENDER, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN)
        )
        val lawyerProtects4 = NightAction(seat(1), BuiltInRoles.LAWYER, 0, seat(4))
        val defenderProtects3 = NightAction(seat(2), BuiltInRoles.DEFENDER, 0, seat(3))

        val forward = NightResolver.resolve(state, catalog, listOf(lawyerProtects4, defenderProtects3))
        val backward = NightResolver.resolve(state, catalog, listOf(defenderProtects3, lawyerProtects4))

        assertEquals(listOf(seat(3), seat(4)), forward.voteProtected.toList())
        assertEquals(forward.voteProtected.toList(), backward.voteProtected.toList())
    }

    @Test
    fun `check order does not change the outcome`() {
        val state = gameWith(
            listOf(BuiltInRoles.SHERIFF, BuiltInRoles.SEER, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN)
        )
        val a = NightAction(seat(1), BuiltInRoles.SHERIFF, 0, seat(3))
        val b = NightAction(seat(2), BuiltInRoles.SEER, 0, seat(4))
        assertEquals(
            NightResolver.resolve(state, catalog, listOf(a, b)),
            NightResolver.resolve(state, catalog, listOf(b, a)),
        )
    }

    @Test
    fun `a repeated identical check is reported once`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val claim = NightAction(seat(1), BuiltInRoles.SHERIFF, 0, seat(2))
        val outcome = NightResolver.resolve(state, catalog, listOf(claim, claim))
        assertEquals(1, outcome.checks.size)
    }

    @Test
    fun `an exact-role check sees through the disguise`() {
        val state = gameWith(listOf(BuiltInRoles.SEER, BuiltInRoles.GODFATHER, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(state, catalog, listOf(NightAction(seat(1), BuiltInRoles.SEER, 0, seat(2))))
        assertEquals(RevealedInfo.OfRole(BuiltInRoles.GODFATHER), outcome.checks.single().revealed)
    }

    @Test
    fun `a role disguised as black is reported black`() {
        // Ни одна встроенная роль не носит SHOWS_AS_BLACK, поэтому ветку рефакторинг
        // может сломать молча. Нужна самодельная роль.
        val suspect = Role(
            id = RoleId("suspect"),
            name = "Подозрительный",
            faction = Faction.RED,
            abilities = emptyList(),
            passive = Passive.SHOWS_AS_BLACK,
            wakeOrder = 95,
            builtIn = false,
        )
        val extended = catalog.withCustom(listOf(suspect))
        val roster = mapOf(BuiltInRoles.SHERIFF to 1, suspect.id to 1, BuiltInRoles.MAFIA to 1)
        val seats = listOf(Seat(seat(1), "А"), Seat(seat(2), "Б"), Seat(seat(3), "В"))
        val state = GameReducer.fold(
            listOf(
                tableSet(roster, seats, TableConfig(roster), from = extended),
                GameEvent.RolesAssigned(
                    mapOf(
                        seat(1) to BuiltInRoles.SHERIFF,
                        seat(2) to suspect.id,
                        seat(3) to BuiltInRoles.MAFIA,
                    )
                ),
            ),
            extended,
        )

        val outcome = NightResolver.resolve(
            state, extended,
            listOf(NightAction(seat(1), BuiltInRoles.SHERIFF, 0, seat(2))),
        )
        assertEquals(RevealedInfo.OfFaction(Faction.BLACK), outcome.checks.single().revealed)
    }

    /**
     * Судья — единственная роль каталога, которая за одну ночь и смотрит роль, и снимает
     * кого-то с завтрашнего суда. Обе половины обязаны доехать до исхода: без проверки он
     * заступник, без щита — ясновидящий, который смотрит каждую ночь.
     */
    @Test
    fun `the judge reads a role and shields a seat from tomorrow's vote`() {
        val state = gameWith(listOf(BuiltInRoles.JUDGE, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))

        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.JUDGE, 0, seat(2)),
                NightAction(seat(1), BuiltInRoles.JUDGE, 1, seat(3)),
            ),
        )

        assertEquals(
            listOf(CheckResult(seat(1), seat(2), RevealedInfo.OfRole(BuiltInRoles.MAFIA))),
            outcome.checks,
        )
        assertEquals(setOf(seat(3)), outcome.voteProtected)
    }

    /** Коробка прямо пишет: иммунитет на голосовании судья может обеспечить и себе. */
    @Test
    fun `the judge may shield himself`() {
        val state = gameWith(listOf(BuiltInRoles.JUDGE, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))

        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(NightAction(seat(1), BuiltInRoles.JUDGE, 1, seat(1))),
        )

        assertEquals(setOf(seat(1)), outcome.voteProtected)
    }

    @Test
    fun `the box lawyer reads the exact role, like the don`() {
        val state = gameWith(listOf(BuiltInRoles.LAWYER_CHECKER, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN))

        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(NightAction(seat(1), BuiltInRoles.LAWYER_CHECKER, 0, seat(2))),
        )

        assertEquals(
            listOf(CheckResult(seat(1), seat(2), RevealedInfo.OfRole(BuiltInRoles.SHERIFF))),
            outcome.checks,
        )
    }
}
