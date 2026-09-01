package me.strlnkv.mafia.app.stats

import kotlin.math.abs
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.RoleId

/**
 * Свод по клубу. Чистый Kotlin: ни архива, ни Room, ни корутин — всё, что здесь считается,
 * проверяется без Android.
 *
 * Статистика — **запрос по архиву, а не отдельная таблица**. Это записанное решение проекта,
 * и цена ему известна: свёртка всех партий дороже готового счётчика. Счётчик, который вели бы
 * параллельно, разошёлся бы с историей при первой же отмене хода — и разошёлся бы молча, а
 * заметили бы это через месяц, когда сверять уже не с чем.
 *
 * Что из архива сюда доезжает, решает [StatsViewModel]: незакрытая партия и нечитаемая запись
 * до [CountedGame] не добираются вовсе.
 */

/**
 * Место в закрытой партии, занятое **клубным** игроком.
 *
 * Гостя здесь нет и быть не может: у его места `playerId` пустой, приписать партию некому.
 * Это не потеря, а честность — приложение не знало, кто за тем местом сидел.
 *
 * Имя роли едет вместе с идентификатором, потому что берётся оно из `TableSet` той партии:
 * роль могли с тех пор переименовать, а архив читается как записан.
 */
data class CountedSeat(
    val playerId: String,
    val roleId: RoleId,
    val roleName: String,
    val faction: Faction,
)

/**
 * Закрытая партия — единственный вид партии, который вообще можно посчитать.
 *
 * [winner] `null` — ничья: живых не осталось. Это настоящий исход, а не «неизвестно»:
 * партия сыграна, победы нет ни у кого. Незакрытая партия сюда не превращается.
 */
data class CountedGame(
    val playedAt: Long,
    val winner: Faction?,
    val seats: List<CountedSeat>,
)

/**
 * Партии и победы за одну сторону.
 *
 * [winRate] `null`, если за эту сторону человек не играл: ноль процентов был бы обвинением
 * в том, чего не было.
 */
data class FactionRecord(val games: Int = 0, val wins: Int = 0) {

    val winRate: Double? get() = if (games == 0) null else wins.toDouble() / games

    /**
     * Выброс — то, что стоит на экране ярче остального.
     *
     * **Светлота выделяет выброс, а не значение**: 67 % за одну сторону поднимаются до
     * яркого не как награда, а как повод не звать человека в ту же роль. Поэтому порог
     * симметричен — сильный перекос вниз ровно так же интересен ведущему, как вверх.
     *
     * [OUTLIER_MIN_GAMES] — не осторожность, а условие осмысленности: одна партия даёт
     * 0 % или 100 % всегда, и подсвеченные 100 % после единственной партии — самая обидная
     * ложь, которую этот экран умеет сказать.
     */
    val outlier: Boolean
        get() {
            val rate = winRate ?: return false
            return games >= OUTLIER_MIN_GAMES && abs(rate - 0.5) >= OUTLIER_MARGIN
        }
}

/** Сколько раз человеку доставалась эта роль. */
data class RoleTally(val roleId: RoleId, val name: String, val games: Int)

/**
 * Строка таблицы. Игрок без единой партии отсюда не исчезает: он в клубе есть, и пустая
 * строка про него говорит правду. Чего у него нет — [winRate], [lastPlayedAt] — того нет,
 * и нули на этих местах солгали бы.
 */
data class PlayerStats(
    val playerId: String,
    /**
     * **Имя вместе с фамилией** — `ClubPlayer.fullName`. Статистику читают списком и сравнивают
     * строки между собой, и это единственные два экрана (вместе с клубом), где тёзок надо
     * различать. За столом фамилии нет вовсе: туда едет короткое имя.
     */
    val name: String,
    /** Отставленный из клуба ушёл, из архива — нет: партии его остаются, звать его больше некуда. */
    val active: Boolean,
    val games: Int,
    val wins: Int,
    val red: FactionRecord,
    val black: FactionRecord,
    val neutral: FactionRecord,
    /** Частота ролей, по убыванию: первой стоит та, которую дают чаще всего. */
    val roles: List<RoleTally>,
    /** Когда играл последний раз; null — ни разу. */
    val lastPlayedAt: Long?,
) {
    val winRate: Double? get() = if (games == 0) null else wins.toDouble() / games
}

/**
 * Свод по каждому игроку клуба. Порядок — по числу партий вниз, при равенстве по имени:
 * сверху те, кем клуб играет чаще всего.
 *
 * Место, за которым стоит идентификатор, которого в клубе нет, пропускается. Такое бывает
 * ровно в одном случае — игрока из клуба вычистили, а партии остались, — и выдумывать
 * ему имя приложению нечем.
 */
fun tally(games: List<CountedGame>, club: List<ClubPlayer>): List<PlayerStats> {
    val known = club.associateBy { it.id }
    val played: Map<String, List<Pair<CountedGame, CountedSeat>>> = games
        .flatMap { game -> game.seats.mapNotNull { seat -> if (seat.playerId in known) game to seat else null } }
        .groupBy { (_, seat) -> seat.playerId }

    return club
        .map { player -> statsOf(player, played[player.id].orEmpty()) }
        .sortedWith(compareByDescending<PlayerStats> { it.games }.thenBy { it.name })
}

/**
 * Кого звать. **Статистика отвечает на вопрос ведущего, а не игрока:** винрейт — метрика
 * того, кто играет, а ведущему перед вечером нужно сначала вспомнить, кого давно не было.
 *
 * «Давно» здесь — сравнение, а не срок: список отвечает «кого не звали дольше всех».
 * Порога в днях приложение не знает и выдумывать не станет — клуб, играющий раз в неделю,
 * и клуб, играющий трижды, вкладывают в слово «давно» разное.
 *
 * Не попадают сюда трое. Игрок **без единой партии**: его не «давно не звали», его не звали
 * ни разу, и в списке про память он вытеснил бы тех, о ком ведущему правда есть что
 * вспомнить. **Отставленный**: из клуба он ушёл, звать его некуда. И тот, кто **играл
 * сегодня**: он уже за столом, напоминать о нём нечего.
 *
 * Последнее — не порог в днях, которого приложение по-прежнему не знает, а тот же вечер:
 * на клубе из четырёх человек, сыгравших вечер вместе, секция про память печатала все
 * четыре имени с подписью «последняя — сегодня» и называлась при этом «Давно не звали».
 *
 * [todayStart] — начало сегодняшнего дня в часовом поясе экрана.
 */
fun notCalledLately(
    stats: List<PlayerStats>,
    todayStart: Long,
    limit: Int = NOT_CALLED_LIMIT,
): List<PlayerStats> = stats
    .filter { it.active && it.lastPlayedAt != null && it.lastPlayedAt < todayStart }
    .sortedBy { it.lastPlayedAt }
    .take(limit)

private fun statsOf(player: ClubPlayer, played: List<Pair<CountedGame, CountedSeat>>): PlayerStats {
    val byFaction = Faction.entries.associateWith { faction ->
        val ofSide = played.filter { (_, seat) -> seat.faction == faction }
        FactionRecord(
            games = ofSide.size,
            wins = ofSide.count { (game, seat) -> game.winner == seat.faction },
        )
    }

    return PlayerStats(
        playerId = player.id,
        name = player.fullName,
        active = player.active,
        games = played.size,
        // Победа — совпадение стороны с победившей фракцией. Ничья (`winner == null`)
        // не совпадает ни с одной стороной, и это правильно: партия была, победы не было.
        wins = played.count { (game, seat) -> game.winner == seat.faction },
        red = byFaction.getValue(Faction.RED),
        black = byFaction.getValue(Faction.BLACK),
        neutral = byFaction.getValue(Faction.NEUTRAL),
        roles = played
            .groupBy { (_, seat) -> seat.roleId }
            .map { (roleId, times) ->
                // Имя берётся из самой свежей партии: роль могли переименовать, и старое
                // имя в таблице клуба было бы тем именем, которого сегодня уже нет.
                val newest = times.maxBy { (game, _) -> game.playedAt }
                RoleTally(roleId, newest.second.roleName, times.size)
            }
            .sortedWith(compareByDescending<RoleTally> { it.games }.thenBy { it.name }),
        lastPlayedAt = played.maxOfOrNull { (game, _) -> game.playedAt },
    )
}

/**
 * Сколько строк держит секция «давно не звали». Это решение про экран, а не про счёт:
 * список — подсказка перед вечером, а не второй экземпляр таблицы, которая идёт под ним.
 */
const val NOT_CALLED_LIMIT = 5

/**
 * Насколько винрейт должен отойти от половины, чтобы считаться выбросом. 0.15 ставит
 * границу на 35 % и 65 % — две трети за одну сторону внутри, три пятых снаружи.
 */
private const val OUTLIER_MARGIN = 0.15

/** Меньше трёх партий за сторону — малая выборка, а не перекос. */
/**
 * Порог осмысленности доли. Публичен, потому что по нему решает и карточка игрока: полоска
 * там рисуется по тому же числу и по той же причине, а второе такое число разошлось бы
 * с первым молча — и разошлось бы ровно тогда, когда порог поменяют.
 */
internal const val OUTLIER_MIN_GAMES = 3
