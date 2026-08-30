package me.strlnkv.mafia.app.night

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.archive.voteDayPhase
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteRound

/**
 * Сегмент «Голоса» на доске ночи.
 *
 * Вопрос, с которого он начался: **ночью голосов нет — что он показывает?** Ответ читается
 * из событий, а не выдумывается: день, уже сыгранный, записан `VoteResolved`, `VoteSkipped`
 * или `DayEnded`, и пока партия идёт, доска — единственное место, где его вообще видно.
 * Карточка партии лежит в архиве, за главным экраном, куда из партии дороги нет.
 *
 * Поэтому здесь проверяется два утверждения: день на доске **тот же самый**, что в карточке
 * (одна функция на обе), и дни стоят **все**, а не последний.
 */
class BoardVotesTest {

    private val catalog = RoleCatalog.builtIn()

    private val table = listOf(
        BuiltInRoles.DON,
        BuiltInRoles.MAFIA,
        BuiltInRoles.SHERIFF,
        BuiltInRoles.CIVILIAN,
        BuiltInRoles.CIVILIAN,
        BuiltInRoles.CIVILIAN,
        BuiltInRoles.CIVILIAN,
        BuiltInRoles.CIVILIAN,
    )

    private val playerNames =
        listOf("Кирилл", "Глеб", "Аня", "Лена", "Олег", "Настя", "Марк", "Ира")

    private fun game(
        roles: List<RoleId> = table,
        firstDayNoVote: Boolean = false,
        skipVoteOnMajority: Boolean = false,
    ): Game {
        val roster = roles.groupingBy { it }.eachCount()
        val game = Game(catalog)
        game.start(
            TableConfig(
                roster = roster,
                firstDayNoVote = firstDayNoVote,
                skipVoteOnMajority = skipVoteOnMajority,
            ),
            roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), playerNames[i]) },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(roles.mapIndexed { i, role -> SeatNo(i + 1) to role }.toMap())
        return game
    }

    private fun round(votes: Map<Int, Int>, candidates: List<Int> = emptyList()) = VoteRound(
        candidates = candidates.map(::SeatNo),
        votes = votes.entries.associate { SeatNo(it.key) to it.value },
    )

    /** Дни доски: ровно то, что показывает сегмент «Голоса» (см. `BoardVotes`). */
    private fun daysOf(game: Game) = game.events.mapNotNull {
        voteDayPhase(it, game.state.config, namesOf(game))
    }

    private fun namesOf(game: Game) =
        SeatNames.of(game.state.players.map { Seat(it.seat, it.name) })

    // ── Что показывает сегмент ───────────────────────────────────────────────────

    /**
     * **Дни стоят все и в том порядке, в каком шли.** Доска — ведомость, а не сводка:
     * «последний день» ответил бы на вопрос, которого ведущий не задавал, а ошибку
     * в подсчёте замечают и через сутки.
     */
    @Test
    fun `сегмент показывает все дни партии, а не последний`() {
        val game = game()
        game.commitNight(actions = emptyList())
        game.commitVote(listOf(round(candidates = listOf(4, 5), votes = mapOf(4 to 5, 5 to 2))))
        game.commitNight(actions = emptyList())
        game.commitVote(listOf(round(candidates = listOf(6), votes = mapOf(6 to 4))))

        assertEquals(listOf("День 1", "День 2"), daysOf(game).map { it.title })

        // Сам сегмент режет список ровно так же, то есть никак: `daysOf` здесь повторяет
        // строку доски, и без этой сверки подрезанный на экране список остался бы зелёным.
        val days = source.substringAfter("val days = remember(").substringBefore("\n")
        assertTrue("events.mapNotNull { voteDayPhase(" in days, "доска собирает дни не по событиям")
        assertTrue(
            "take" !in days && "last" !in days && "drop" !in days,
            "доска подрезала список дней: $days",
        )
    }

    /**
     * Круги и итог дня — теми же словами, что в карточке партии: строку печатает одна
     * функция на оба места (`voteDayPhase`). Вторая копия разошлась бы с первой молча —
     * доску читают в ту же ночь, карточку месяц спустя, и сверять их между собой некому.
     */
    @Test
    fun `день назван теми же словами, что в карточке партии`() {
        val game = game()
        game.commitNight(actions = emptyList())
        game.commitVote(listOf(round(candidates = listOf(4, 5), votes = mapOf(4 to 5, 5 to 2))))

        val day = daysOf(game).single()

        assertEquals(listOf("Голосование", "Итог дня"), day.sections.map { it.title })
        assertEquals(listOf("круг 1: Лена — 5 голосов, Олег — 2 голоса"), day.sections[0].lines)
        assertEquals(listOf("Увели Лену"), day.sections[1].lines)
    }

    /** Отказ города — не голосование с пустым исходом, и на доске он выглядит иначе. */
    @Test
    fun `отказ города виден на доске отказом, а не пустым днём`() {
        val game = game(skipVoteOnMajority = true)
        game.commitNight(actions = emptyList())
        game.skipVote(votesFor = 6)

        assertEquals(
            listOf("Город отказался голосовать"),
            daysOf(game).single().sections.map { it.title },
        )
    }

    /**
     * Первый день без голосования — правило стола, а не решение ведущего, и день говорит,
     * что он такой по устройству партии.
     */
    @Test
    fun `день без голосования называет причину`() {
        val game = game(firstDayNoVote = true)
        game.commitNight(actions = emptyList())
        game.endDay()

        assertEquals(
            listOf("первый день без голосования: так собран стол"),
            daysOf(game).single().lines,
        )
    }

    /**
     * Ночь, рассадка и конец партии в сегмент не приходят: он про дни. Проверяется прямо,
     * а не через счёт дней, — `null` здесь и есть граница функции.
     */
    @Test
    fun `события не про день в сегмент не приходят`() {
        val game = game()
        game.commitNight(actions = emptyList())
        val config = game.state.config
        val names = namesOf(game)

        assertNull(voteDayPhase(game.events.first { it is GameEvent.TableSet }, config, names))
        assertNull(voteDayPhase(game.events.first { it is GameEvent.NightResolved }, config, names))
    }

    /**
     * **Первая ночь — сегмент пуст, и он это пишет.** Пустое на доске печатается словами
     * (§8): молчащий сегмент заставил бы ведущего гадать, потерялся ли день или его не было.
     */
    @Test
    fun `до первого дня сегмент пуст и подписан словами`() {
        assertEquals(emptyList(), daysOf(game()).map { it.title })
        assertTrue(
            """text = "Голосований ещё не было",""" in source,
            "пустой сегмент «Голоса» перестал говорить, почему он пуст",
        )
    }

    // ── Одна функция на карточку и на доску ──────────────────────────────────────

    /**
     * Копии текста дня на доске нет: она зовёт разбор карточки, а не пишет свой. Проверяется
     * исходник, потому что копия, заведённая завтра, будет верной завтра и разойдётся молча.
     */
    @Test
    fun `доска не заводит второй копии текста дня`() {
        assertTrue("voteDayPhase(" in source, "доска перестала звать разбор дня карточки")
        assertTrue("voteDayPhase(" in card, "карточка перестала звать общий разбор дня")
        assertTrue("\"Увели " !in source, "фраза про изгнание переписана на доске второй раз")
        assertTrue("круг " !in source, "строка круга переписана на доске второй раз")
    }

    private val root: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, MAIN).isDirectory) dir = dir.parentFile
        dir ?: File(".")
    }

    private val source: String by lazy { File(root, MAIN + "night/NightBoard.kt").readText() }
    private val card: String by lazy { File(root, MAIN + "archive/GameCard.kt").readText() }

    private companion object {
        const val MAIN = "app/src/main/kotlin/me/strlnkv/mafia/app/"
    }
}
