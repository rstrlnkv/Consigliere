package me.strlnkv.mafia.app.stats

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.RoleId

/**
 * Свод по клубу — чистая функция от списка закрытых партий и списка игроков. Ни архива,
 * ни Room, ни корутин: всё, что может соврать в числах, проверяется здесь.
 *
 * Что попадает в [CountedGame], решает [StatsViewModel] — там же проверяются гость,
 * незакрытая партия и нечитаемая запись.
 */
class StatsTallyTest {

    private val civilian = RoleId("civilian")
    private val sheriff = RoleId("sheriff")
    private val mafia = RoleId("mafia")
    private val maniac = RoleId("maniac")

    private fun player(id: String, name: String = id, active: Boolean = true) =
        ClubPlayer(id = id, name = name, active = active)

    private fun red(id: String) = CountedSeat(id, civilian, "Мирный", Faction.RED)
    private fun sheriff(id: String) = CountedSeat(id, sheriff, "Шериф", Faction.RED)
    private fun black(id: String) = CountedSeat(id, mafia, "Мафия", Faction.BLACK)
    private fun neutral(id: String) = CountedSeat(id, maniac, "Маньяк", Faction.NEUTRAL)

    private fun game(at: Long, winner: Faction?, vararg seats: CountedSeat) =
        CountedGame(playedAt = at, winner = winner, seats = seats.toList())

    private fun statsFor(id: String, stats: List<PlayerStats>) =
        stats.first { it.playerId == id }

    /**
     * **Тёзок в таблице различает фамилия — ради этого она и заведена.** Статистику читают
     * списком и сравнивают строки между собой; два «Миши» подряд с разными числами — это
     * не таблица, а загадка.
     */
    @Test
    fun `imported ids cannot collide with headers or reminders`() {
        val ids = listOf("a", "call-a", "not-called-header", "table-header")
        val keys = ids.map(::statsRowKey) + ids.map { "call-$it" } + listOf("not-called-header", "table-header")
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun `namesakes are told apart by their surname`() {
        val stats = tally(
            games = listOf(game(1, Faction.RED, red("миша-о"), black("миша-с"))),
            club = listOf(
                ClubPlayer(id = "миша-о", name = "Миша", surname = "Орлов", active = true),
                ClubPlayer(id = "миша-с", name = "Миша", surname = "Соколов", active = true),
            ),
        )

        assertEquals(listOf("Миша Орлов", "Миша Соколов"), stats.map { it.name }.sorted())
    }

    /** Без фамилии в таблице стоит имя — то же, что стояло: лишнего пробела не появилось. */
    @Test
    fun `a player without a surname is listed by their name alone`() {
        val stats = tally(games = emptyList(), club = listOf(player("лена", name = "Лена")))

        assertEquals("Лена", statsFor("лена", stats).name)
    }

    /**
     * Центральный счёт: три партии, одна выиграна. Всё остальное на этом экране —
     * разрезы этих же двух чисел.
     */
    @Test
    fun `three games and one win are counted as three and one`() {
        val stats = tally(
            games = listOf(
                game(1, Faction.RED, red("кирилл"), black("лена")),
                game(2, Faction.BLACK, red("кирилл"), black("лена")),
                game(3, Faction.BLACK, red("кирилл"), black("лена")),
            ),
            club = listOf(player("кирилл"), player("лена")),
        )

        val kirill = statsFor("кирилл", stats)
        assertEquals(3, kirill.games)
        assertEquals(1, kirill.wins)
        assertEquals(3, statsFor("лена", stats).games)
        assertEquals(2, statsFor("лена", stats).wins)
    }

    /**
     * Винрейт за красных и за чёрных — два разных числа, и общий их не заменяет: ведущему
     * нужно знать, в какой роли человек силён, а не насколько он везуч вообще.
     */
    @Test
    fun `red and black win rates are counted apart`() {
        val stats = tally(
            games = listOf(
                game(1, Faction.RED, red("кирилл")),
                game(2, Faction.BLACK, red("кирилл")),
                game(3, Faction.BLACK, black("кирилл")),
                game(4, Faction.BLACK, black("кирилл")),
                game(5, Faction.RED, black("кирилл")),
            ),
            club = listOf(player("кирилл")),
        )

        val kirill = statsFor("кирилл", stats)
        assertEquals(FactionRecord(games = 2, wins = 1), kirill.red)
        assertEquals(FactionRecord(games = 3, wins = 2), kirill.black)
        assertEquals(FactionRecord(games = 0, wins = 0), kirill.neutral)
        assertEquals(5, kirill.games)
        assertEquals(3, kirill.wins)
    }

    /** За сторону, за которую не играл, винрейта нет. Ноль процентов был бы обвинением. */
    @Test
    fun `a side never played has no win rate at all, not zero`() {
        val stats = tally(
            games = listOf(game(1, Faction.RED, red("кирилл"))),
            club = listOf(player("кирилл")),
        )

        assertNull(statsFor("кирилл", stats).black.winRate, "0 % за чёрных у того, кто ими не играл")
        assertEquals(1.0, statsFor("кирилл", stats).red.winRate)
    }

    /** Нейтрал считается третьей стороной, а не приписывается ни красным, ни чёрным. */
    @Test
    fun `a neutral win belongs to the neutral column`() {
        val stats = tally(
            games = listOf(game(1, Faction.NEUTRAL, neutral("кирилл"), red("лена"))),
            club = listOf(player("кирилл"), player("лена")),
        )

        assertEquals(FactionRecord(games = 1, wins = 1), statsFor("кирилл", stats).neutral)
        assertEquals(FactionRecord(games = 1, wins = 0), statsFor("лена", stats).red)
    }

    /**
     * Ничья — партия сыгранная, но никем не выигранная: `GameFinished(winner = null)` значит
     * «живых не осталось». В счёт партий она идёт, в счёт побед — никому.
     */
    @Test
    fun `a draw counts as a game played and as nobody's win`() {
        val stats = tally(
            games = listOf(game(1, null, red("кирилл"), black("лена"))),
            club = listOf(player("кирилл"), player("лена")),
        )

        assertEquals(1, statsFor("кирилл", stats).games)
        assertEquals(0, statsFor("кирилл", stats).wins)
        assertEquals(0, statsFor("лена", stats).wins)
    }

    /** Частота ролей — по убыванию: первой стоит та, которую человеку дают чаще всего. */
    @Test
    fun `roles are listed by how often they came up`() {
        val stats = tally(
            games = listOf(
                game(1, Faction.BLACK, black("кирилл")),
                game(2, Faction.BLACK, black("кирилл")),
                game(3, Faction.RED, sheriff("кирилл")),
            ),
            club = listOf(player("кирилл")),
        )

        assertEquals(
            listOf(RoleTally(mafia, "Мафия", 2), RoleTally(sheriff, "Шериф", 1)),
            statsFor("кирилл", stats).roles,
        )
    }

    /**
     * Игрок без единой партии из таблицы не исчезает — он в клубе есть, и пустая строка
     * про него говорит правду. Чего у него нет, того нет: ни винрейта, ни последней партии.
     */
    @Test
    fun `a player who never played stands in the table with nothing in it`() {
        val stats = tally(games = emptyList(), club = listOf(player("кирилл")))

        val kirill = statsFor("кирилл", stats)
        assertEquals(0, kirill.games)
        assertNull(kirill.winRate)
        assertNull(kirill.lastPlayedAt)
        assertTrue(kirill.roles.isEmpty())
    }

    /**
     * Место без клубного игрока в свод не попадает — и это же правило закрывает случай,
     * когда в архиве остался идентификатор, которого в клубе больше нет: приписать партию
     * некому, а выдумывать имя приложению нечем.
     */
    @Test
    fun `a seat whose player is not in the club is skipped`() {
        val stats = tally(
            games = listOf(game(1, Faction.RED, red("кирилл"), black("никто"))),
            club = listOf(player("кирилл")),
        )

        assertEquals(listOf("кирилл"), stats.map { it.playerId })
    }

    /** Таблица идёт по числу партий вниз: сверху те, кем клуб играет чаще всего. */
    @Test
    fun `the table starts with whoever played the most`() {
        val stats = tally(
            games = listOf(
                game(1, Faction.RED, red("кирилл"), red("лена"), red("глеб")),
                game(2, Faction.RED, red("кирилл"), red("лена")),
                game(3, Faction.RED, red("кирилл")),
            ),
            club = listOf(player("глеб"), player("лена"), player("кирилл")),
        )

        assertEquals(listOf("кирилл", "лена", "глеб"), stats.map { it.playerId })
    }

    /**
     * «Давно не звали» — вопрос ведущего, а не игрока: список идёт от того, кого не звали
     * дольше всех.
     */
    @Test
    fun `not called lately runs from the longest ago`() {
        val stats = tally(
            games = listOf(
                game(300, Faction.RED, red("анна")),
                game(100, Faction.RED, red("борис")),
                game(200, Faction.RED, red("глеб")),
            ),
            club = listOf(player("анна"), player("борис"), player("глеб")),
        )

        assertEquals(listOf("борис", "глеб", "анна"), notCalledLately(stats, todayStart = TODAY_START).map { it.playerId })
    }

    /**
     * Игрок без партий сюда не попадает. Его не «давно не звали» — его не звали ни разу,
     * и это другой разговор: в списке «давно» он вытеснил бы тех, по кому у ведущего
     * действительно есть о чём вспомнить.
     */
    @Test
    fun `a player with no games at all is not somebody you called long ago`() {
        val stats = tally(
            games = listOf(game(100, Faction.RED, red("борис"))),
            club = listOf(player("борис"), player("новичок")),
        )

        assertEquals(listOf("борис"), notCalledLately(stats, todayStart = TODAY_START).map { it.playerId })
    }

    /** Отставленный из клуба ушёл — звать его некуда. Из таблицы его партии никуда не делись. */
    @Test
    fun `a retired player is not somebody to call, but his games remain`() {
        val stats = tally(
            games = listOf(game(100, Faction.RED, red("борис")), game(200, Faction.RED, red("глеб"))),
            club = listOf(player("борис", active = false), player("глеб")),
        )

        assertEquals(listOf("глеб"), notCalledLately(stats, todayStart = TODAY_START).map { it.playerId })
        assertEquals(1, statsFor("борис", stats).games)
    }

    /** Список короткий: он подсказка перед вечером, а не второй экземпляр таблицы. */
    @Test
    fun `not called lately is capped so it stays a hint`() {
        val club = (1..9).map { player("и$it") }
        val stats = tally(
            games = club.mapIndexed { i, p -> game(i.toLong(), Faction.RED, red(p.id)) },
            club = club,
        )

        assertEquals(NOT_CALLED_LIMIT, notCalledLately(stats, todayStart = TODAY_START).size)
    }

    /**
     * Светлота выделяет выброс, а не значение: две трети за одну сторону — повод не звать
     * человека в ту же роль.
     */
    @Test
    fun `two thirds to one side is an outlier`() {
        assertTrue(FactionRecord(games = 3, wins = 2).outlier)
        assertTrue(FactionRecord(games = 3, wins = 1).outlier)
    }

    /** Ровная половина — не выброс, сколько бы партий за ней ни стояло. */
    @Test
    fun `an even split is never an outlier`() {
        assertFalse(FactionRecord(games = 4, wins = 2).outlier)
        assertFalse(FactionRecord(games = 10, wins = 6).outlier)
    }

    /**
     * Одна партия даёт 0 % или 100 % и выбросом не является. Это малая выборка, а не
     * перекос, и подсвеченные 100 % после единственной партии — самая обидная ложь,
     * которую этот экран может сказать.
     */
    @Test
    fun `a hundred percent after one game is a small sample, not an outlier`() {
        assertFalse(FactionRecord(games = 1, wins = 1).outlier)
        assertFalse(FactionRecord(games = 2, wins = 2).outlier)
        assertFalse(FactionRecord(games = 0, wins = 0).outlier)
    }

    /** Последняя партия — самая свежая из сыгранных, а не последняя в списке. */
    @Test
    fun `the last game is the most recent one, whatever order they arrived in`() {
        val stats = tally(
            games = listOf(
                game(300, Faction.RED, red("кирилл")),
                game(100, Faction.RED, red("кирилл")),
                game(200, Faction.RED, red("кирилл")),
            ),
            club = listOf(player("кирилл")),
        )

        assertEquals(300L, statsFor("кирилл", stats).lastPlayedAt)
    }

    /**
     * **Три строки карточки в сумме дают ту строку таблицы, по которой нажали.**
     *
     * Ради этого разбивка и стоит столбиком: разойдись сумма, ведущий увидит расхождение
     * глазом. Первые две тождественности держатся тем, что `Faction.entries` исчерпывает
     * стороны, третья — тем, что у места ровно одна роль.
     *
     * Проверка стоит здесь, а не на экране: расходятся не колонки, а счёт.
     */
    @Test
    fun `разбивка карточки сходится с итогом строки`() {
        val stats = tally(
            games = listOf(
                game(1, Faction.RED, red("аня"), black("глеб"), neutral("настя")),
                game(2, Faction.BLACK, black("аня"), red("глеб"), neutral("настя")),
                game(3, null, sheriff("аня"), black("глеб"), neutral("настя")),
            ),
            club = listOf(player("аня"), player("глеб"), player("настя")),
        )

        for (p in stats) {
            assertEquals(
                p.games,
                p.red.games + p.black.games + p.neutral.games,
                "у ${p.name} партии по сторонам не сходятся с итогом",
            )
            assertEquals(
                p.wins,
                p.red.wins + p.black.wins + p.neutral.wins,
                "у ${p.name} победы по сторонам не сходятся с итогом",
            )
            assertEquals(
                p.games,
                p.roles.sumOf { it.games },
                "у ${p.name} партии по ролям не сходятся с итогом",
            )
        }
    }

    /**
     * Кто играл сегодня, из списка про память уходит: он уже за столом. На клубе из
     * четырёх человек, сыгравших один вечер, секция печатала все четыре имени с подписью
     * «последняя — сегодня» — и называлась при этом «Давно не звали».
     */
    @Test
    fun `today's players are not somebody you called long ago`() {
        val stats = tally(
            games = listOf(
                game(TODAY_START - 1, Faction.RED, red("вчерашний")),
                game(TODAY_START, Faction.RED, red("сегодняшний")),
                game(TODAY_START + 100, Faction.RED, red("поздний")),
            ),
            club = listOf(player("вчерашний"), player("сегодняшний"), player("поздний")),
        )

        assertEquals(listOf("вчерашний"), notCalledLately(stats, todayStart = TODAY_START).map { it.playerId })
    }
}

/** Начало «сегодня» в этих проверках: партии здесь метятся малыми числами. */
private const val TODAY_START = 1_000_000L
