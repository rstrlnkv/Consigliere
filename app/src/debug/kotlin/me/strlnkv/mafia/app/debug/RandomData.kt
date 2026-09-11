package me.strlnkv.mafia.app.debug

import android.content.Context
import java.io.File
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.data.MafiaData
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.app.common.roleNamePack
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleDealer
import me.strlnkv.mafia.engine.RosterSuggester
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteRound
import me.strlnkv.mafia.engine.WinState

/**
 * Случайные данные для отладки: игроки клуба и партии, сыгранные движком через тот же фасад,
 * что и приложение. Партия честная — её можно доиграть, разобрать и посчитать в статистике.
 */
object RandomData {

    private val MALE = listOf("Глеб", "Марат", "Тимур", "Игорь", "Саша", "Артём", "Лев", "Никита", "Олег", "Рома", "Даня", "Костя")
    private val FEMALE = listOf("Лена", "Оля", "Юля", "Вика", "Настя", "Маша", "Катя", "Аня", "Соня", "Лиза", "Полина", "Ира")
    private val SURNAMES = listOf("Иванов", "Петров", "Смирнов", "Козлов", "Орлов", "Волков", "Зайцев", "Соколов")

    /** До чего доиграть партию. */
    enum class Until { NIGHT, DEBRIEF, DAY, END }

    suspend fun addPlayers(data: MafiaData, context: Context, count: Int, random: Random = Random.Default): List<ClubPlayer> =
        List(count) {
            val female = random.nextBoolean()
            val name = (if (female) FEMALE else MALE).random(random)
            val surname = SURNAMES.random(random).let { if (female) it + "а" else it }
            data.players.add(name = name, surname = surname, gender = if (female) Gender.FEMALE else Gender.MALE)
                .also { remember(context, "player", it.id) }
        }

    /**
     * Сыграть случайную партию до [until] и положить её в архив. Возвращает идентификатор.
     * Места берутся из клуба, если он есть, иначе — гости.
     */
    suspend fun addGame(
        data: MafiaData,
        context: Context,
        until: Until,
        random: Random = Random.Default,
        playerCount: Int = random.nextInt(6, 13),
        startedAt: Long = System.currentTimeMillis() - random.nextLong(0L, 7L * 24 * 3600 * 1000),
    ): String {
        val catalog = data.customRoles.catalog(RoleCatalog.builtIn(roleNamePack(context.resources)))
        val club = data.players.observeActive().first().shuffled(random)
        val seats = List(playerCount) { i ->
            val member = club.getOrNull(i)
            if (member != null) {
                Seat(SeatNo(i + 1), member.shortName, member.id)
            } else {
                // Same template `MafiaApp.kt`'s own debug-opened table fills an unseated slot
                // with (Task 19, Stage 3) — read from the main pair rather than declared again.
                Seat(SeatNo(i + 1), context.getString(R.string.app_debug_guest_template, i + 1))
            }
        }
        val roster = RosterSuggester.suggest(playerCount)
        val config = TableConfig(roster, dealMode = DealMode.APP_DEALS, raiseAllOnTie = random.nextBoolean())
        val game = Game(catalog)
        game.start(config, seats, roster.keys.map(catalog::role))
        game.assignRoles(RoleDealer.deal(roster, seats, random))

        var phases = 0
        while (game.winState() == WinState.Continue && phases++ < 60) {
            when (val phase = game.state.phase) {
                is Phase.Night -> {
                    if (until == Until.NIGHT && phase.n >= 2) break
                    game.commitNight(randomActions(game, catalog, random))
                    if (until == Until.DEBRIEF) break
                }
                is Phase.Day -> {
                    if (until == Until.DAY) break
                    val alive = game.state.alivePlayers.map { it.seat }
                    if (random.nextInt(4) == 0) {
                        game.endDay()
                    } else {
                        val victim = alive.random(random)
                        game.commitVote(listOf(VoteRound(listOf(victim), mapOf(victim to alive.size))))
                    }
                }
                else -> break
            }
        }
        val finished = until == Until.END && game.winState() != WinState.Continue
        if (finished) game.finish()

        val id = UUID.randomUUID().toString()
        data.archive.create(id, startedAt = startedAt, game = game)
        if (finished) data.archive.save(id, game, finishedAt = startedAt + 45L * 60 * 1000)
        remember(context, "game", id)
        return id
    }

    private const val LEDGER_FILE_NAME = "debug-generated.txt"

    /**
     * Что этот экран создал.
     *
     * Файл, а не поле в базе: колонка стоила бы миграции той самой базы, ради защиты которой
     * всё и делается, а отдельная база лишила бы отладочную сборку — единственную, которая
     * стоит у владельца, — его настоящего клуба. Живёт в отладочном наборе исходников
     * (`context.filesDir` — приватный каталог приложения, тот же для debug- и release-сборки)
     * и в релиз не едет вовсе, потому что весь класс `RandomData` — из `app/src/debug`.
     */
    private fun ledger(context: Context) = File(context.filesDir, LEDGER_FILE_NAME)

    internal fun remember(context: Context, kind: String, id: String) {
        ledger(context).appendText("$kind $id\n")
    }

    internal fun generated(context: Context): List<Pair<String, String>> {
        val file = ledger(context)
        if (!file.isFile) return emptyList()
        return file.readLines().mapNotNull { line ->
            val parts = line.trim().split(" ", limit = 2)
            if (parts.size == 2 && parts[0].isNotEmpty()) parts[0] to parts[1] else null
        }
    }

    internal fun forget(context: Context) {
        ledger(context).delete()
    }

    private fun randomActions(game: Game, catalog: RoleCatalog, random: Random): List<NightAction> =
        NightPlanner.plan(game.state, catalog).mapNotNull { step ->
            val actor = step.actorSeats.random(random)
            val targets = NightPlanner.allowedTargets(game.state, catalog, step, actor)
            if (targets.isEmpty()) null else NightAction(actor, step.roleId, step.abilityIndex, targets.random(random))
        }

    /** Последнее событие партии — для подписи в списке отладки. */
    fun describe(context: Context, game: Game): String = when (val last = game.events.lastOrNull()) {
        is GameEvent.NightResolved -> context.getString(R.string.debug_status_night_resolved_template, last.night)
        is GameEvent.VoteResolved -> context.getString(R.string.debug_status_day_voted_template, last.day)
        is GameEvent.GameFinished -> context.getString(R.string.debug_status_closed)
        else -> game.state.phase.toString()
    }
}
