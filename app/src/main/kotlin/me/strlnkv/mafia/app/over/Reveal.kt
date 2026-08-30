package me.strlnkv.mafia.app.over

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.club.GenderedPhrase
import me.strlnkv.mafia.app.club.roleNameFor
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.SeatColumn
import me.strlnkv.mafia.app.common.factionColor
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RemovalReason
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

/**
 * Раскрытие стола: кто кем был и что с ним стало.
 *
 * Живёт отдельно от экрана конца партии, потому что раскрывают роли в двух местах: столу
 * сразу после партии и ведущему — в карточке партии месяц спустя. Второй экземпляр этих
 * правил («первая причина смерти и остаётся настоящей», «снят ведущим и ушёл со стола —
 * разные строки») разошёлся бы с первым молча.
 */

/**
 * Одна строка раскрытия: место, имя, роль, и что с человеком стало.
 *
 * `fate` — уже готовая фраза, а не код причины: причин ровно пять, все они складываются
 * из событий партии, и склеивать их обратно в текст двум разным местам экрана незачем.
 */
data class SeatFate(
    val seat: SeatNo,
    val name: String,
    val roleName: String?,
    val faction: Faction?,
    val alive: Boolean,
    val fate: String,
)

/**
 * Раскрытие стола: место, имя, роль и судьба каждого — включая тех, кто до конца дожил.
 *
 * Судьба читается из событий, а не из `PlayerState.death`. В состоянии остаётся только
 * `DeathCause`, и `HOST_REMOVED` там один на два разных ухода со стола: снял ведущий
 * и человек ушёл сам — в архиве это `RemovalReason`, и различить их можно только там.
 * Номер ночи и дня состояние тоже не хранит, а «убит в ночь 2» и «убит в ночь 4» —
 * разные вещи для стола, который сейчас будет всё это переигрывать вслух.
 *
 * **Судьба и роль согласуются с родом игрока** ([genders]). Пока на местах стояли номера,
 * «Delta изгнан» читалось; с именами первое же женское имя даёт «Лена изгнан». Род берётся
 * из клуба и известен не всегда — у гостя записи там нет вовсе, — и там, где его нет,
 * фраза меняет конструкцию, а не гадает: «изгнана» становится «голосованием»
 * (см. `GenderedPhrase`).
 *
 * @param genders род по местам, только там, где он правда известен (`gendersBySeat`).
 *   Параметр без умолчания намеренно: умолчание `emptyMap()` означало бы «все формы
 *   без рода» и вернулось бы молча, первым же вызовом, забывшим клуб.
 */
internal fun seatFates(
    players: List<PlayerState>,
    events: List<GameEvent>,
    catalog: RoleCatalog,
    genders: Map<SeatNo, Gender>,
): List<SeatFate> {
    val fates = deathLines(events)
    return players.sortedBy { it.seat.value }.map { player ->
        val role = player.roleId?.let(catalog::role)
        val gender = genders[player.seat]
        SeatFate(
            seat = player.seat,
            name = player.name,
            roleName = role?.let { roleNameFor(it.name, it.nameFeminine, gender) },
            faction = role?.faction,
            alive = player.alive,
            fate = (if (player.alive) ALIVE else fates[player.seat] ?: GONE).forGender(gender),
        )
    }
}

/** Дожил до конца. Без рода — назывное «в игре»: партия кончилась, а место осталось живым. */
private val ALIVE = GenderedPhrase("жив", "жива", "в игре")

/**
 * Место опустело, а события не сказали как. Строка на всякий случай, а не на известный
 * исход: молчать про пустое место хуже, чем сказать, что человека за столом больше нет.
 */
private val GONE = GenderedPhrase("выбыл", "выбыла", "вне игры")

private fun killedAt(night: Int) =
    GenderedPhrase("убит в ночь $night", "убита в ночь $night", "выстрел, ночь $night")

private fun votedOutAt(day: Int) =
    GenderedPhrase("изгнан в день $day", "изгнана в день $day", "голосование, день $day")

private val HOST_REMOVED = GenderedPhrase("снят ведущим", "снята ведущим", "решение ведущего")

private val LEFT_TABLE = GenderedPhrase("ушёл со стола", "ушла со стола", "уход со стола")

/**
 * Игрок умирает один раз — первая причина и остаётся настоящей, ровно как в `GameReducer`.
 * Поэтому строка ставится только на пустое место: ночной выстрел по уже изгнанному
 * ничего не переписывает.
 */
private fun deathLines(events: List<GameEvent>): Map<SeatNo, GenderedPhrase> {
    val lines = mutableMapOf<SeatNo, GenderedPhrase>()

    fun put(seat: SeatNo, line: GenderedPhrase) {
        if (seat !in lines) lines[seat] = line
    }

    for (event in events) when (event) {
        is GameEvent.NightResolved ->
            event.outcome.deaths.forEach { death -> put(death.seat, killedAt(event.night)) }

        is GameEvent.VoteResolved ->
            event.eliminated.forEach { seat -> put(seat, votedOutAt(event.day)) }

        is GameEvent.PlayerRemoved -> put(
            event.seat,
            when (event.reason) {
                RemovalReason.HOST_DECISION -> HOST_REMOVED
                RemovalReason.LEFT_TABLE -> LEFT_TABLE
            },
        )

        else -> Unit
    }

    return lines
}

/**
 * Строка раскрытия. Одна и та же на экране конца партии и внизу карточки партии.
 *
 * [numberColumn] приходит снаружи и не имеет умолчания намеренно: столбец номера **один
 * на весь список** и считается по самому широкому номеру стола (`rememberSeatColumn`).
 * Умолчание здесь было бы тем самым числом, верным на одной ширине и одном системном
 * масштабе, — и вернулось бы оно молча, первым же вызовом, забывшим параметр.
 */
@Composable
fun FateRow(fate: SeatFate, numberColumn: Dp, modifier: Modifier = Modifier) {
    val nameColor = if (fate.alive) LocalMafiaColors.current.text else LocalMafiaColors.current.textInert
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = fate.seat.value.toString(),
            style = MafiaType.seatNumber,
            color = nameColor,
            modifier = Modifier.width(numberColumn),
        )
        Column(modifier = Modifier.weight(1f).padding(start = SeatColumn.GAP)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
                if (fate.faction != null) {
                    FactionGlyph(faction = fate.faction, modifier = Modifier.padding(end = 6.dp))
                }
                Text(
                    text = fate.roleName ?: "без роли",
                    style = MafiaType.body,
                    color = fate.faction?.let { factionColor(it) } ?: LocalMafiaColors.current.textDim,
                )
            }
            Text(text = fate.name, style = MafiaType.label, color = LocalMafiaColors.current.textDim)
        }
        Text(text = fate.fate, style = MafiaType.label, color = nameColor)
    }
}
