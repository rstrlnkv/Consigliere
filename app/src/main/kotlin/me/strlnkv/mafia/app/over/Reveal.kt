package me.strlnkv.mafia.app.over

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.SeatColumn
import me.strlnkv.mafia.app.common.factionColor
import me.strlnkv.mafia.app.common.roleNameFor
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
 * **Роль согласуется с родом игрока, судьба — нет, и это разные ответы на разные вопросы.**
 *
 * Женская форма роли живёт в каталоге («Мирный · Мирная»): это второе имя роли, и на месте
 * женщины верно оно. А судьба — колонка ведомости, и колонка обязана быть однородной.
 * Род известен ровно у тех, кого ведущий завёл в клуб и дозаполнил, то есть у части стола;
 * согласованная судьба ставила рядом «жива» и «в игре», «изгнана в день 3» и
 * «голосование, день 1» — два словаря на одно состояние, в одном столбце, друг под другом.
 * Читается это не как забота о роде, а как разные состояния.
 *
 * Поэтому здесь всегда назывная форма `GenderedPhrase.genderless` — та самая, которой
 * фраза обходится без рода. Согласование остаётся там, где текст **произносят**: заголовок
 * разбора («Погибла Ann»), строка вслух, доска. Ведомость не произносят, её читают
 * глазами по столбцу.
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
    return players.map { player ->
        val role = player.roleId?.let(catalog::role)
        val gender = genders[player.seat]
        SeatFate(
            seat = player.seat,
            name = player.name,
            roleName = role?.let { roleNameFor(it.name, it.nameFeminine, gender) },
            faction = role?.faction,
            alive = player.alive,
            fate = (if (player.alive) ALIVE else fates[player.seat] ?: GONE).genderless,
        )
    }
}

/**
 * Дожил до конца. В ведомости берётся назывное «в игре»: партия кончилась, а место осталось
 * живым. Мужская и женская формы держатся тут же — фраза одна на приложение, и произносит
 * её разбор.
 */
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
fun FateRow(
    fate: SeatFate,
    numberColumn: Dp,
    columns: FateColumns,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMafiaColors.current
    val nameColor = if (fate.alive) colors.text else colors.textInert
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = fate.seat.value.toString(),
            style = MafiaType.seatNumber,
            color = nameColor,
            textAlign = TextAlign.End,
            modifier = Modifier.width(numberColumn),
        )
        // **Знак отодвинут от цифры зазором столбца, а не подобранным числом.** Прежде
        // столбец номера кончался вплотную к следующей колонке, и подпись налезала
        // на цифру ровно на двузначных местах.
        Box(
            modifier = Modifier.padding(start = SeatColumn.GAP).width(GLYPH_COLUMN),
            contentAlignment = Alignment.Center,
        ) {
            if (fate.faction != null) FactionGlyph(faction = fate.faction)
        }
        // **Игрок, потом роль.** Прежде роль стояла первой строкой, а имя — второй мелким,
        // и раскрытие отвечало на «кем он был» раньше, чем на «кто он». За столом ищут
        // человека: фракцию уже несёт знак слева, а роль — своя колонка справа.
        Text(
            text = fate.name,
            style = MafiaType.body,
            color = nameColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = SeatColumn.GAP),
        )
        Text(
            text = fate.roleName ?: "без роли",
            style = MafiaType.label,
            color = fate.faction?.let { factionColor(it) } ?: colors.textInert,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = SeatColumn.GAP).width(columns.role),
        )
        Text(
            text = fate.fate,
            style = MafiaType.micro,
            color = if (fate.alive) colors.textDim else colors.textInert,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = SeatColumn.GAP).width(columns.fate),
        )
    }
}

/**
 * Заголовки колонок раскрытия.
 *
 * Без них «Шериф» и «убит в ночь 1» — два текста подряд, и какой из них что, читается
 * только по смыслу слов. Работает ровно до первой роли, названной как судьба.
 */
@Composable
fun FateHeader(numberColumn: Dp, columns: FateColumns, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    Row(modifier = modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(
            text = "№",
            style = MafiaType.micro,
            color = colors.textInert,
            textAlign = TextAlign.End,
            modifier = Modifier.width(numberColumn),
        )
        Spacer(Modifier.width(SeatColumn.GAP + GLYPH_COLUMN))
        Text(
            text = "игрок",
            style = MafiaType.micro,
            color = colors.textInert,
            modifier = Modifier.weight(1f).padding(start = SeatColumn.GAP),
        )
        Text(
            text = "роль",
            style = MafiaType.micro,
            color = colors.textInert,
            modifier = Modifier.padding(start = SeatColumn.GAP).width(columns.role),
        )
        Text(
            text = "судьба",
            style = MafiaType.micro,
            color = colors.textInert,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = SeatColumn.GAP).width(columns.fate),
        )
    }
}

/**
 * Ширины двух правых колонок раскрытия. Одни на весь список — иначе он едет построчно.
 *
 * **Отступ ставится до ширины, а не после.** `Modifier.width(w).padding(start = gap)` задаёт
 * ширину `w` **вместе** с отступом, то есть отдаёт тексту `w − gap`, — и роль выходила
 * на экран как «Красот», а судьба как «голосование, день». Замер при этом сходился:
 * он мерил текст, а рисовалось на двенадцать dp уже.
 *
 * Найдено на телефоне, на итоге партии. В числах этого не видно вовсе: обе половины —
 * и замер, и ширина — верны по отдельности.
 */
data class FateColumns(val role: Dp, val fate: Dp)

/**
 * Ширины колонок **замером самого широкого, что этот стол покажет**, а не числом.
 *
 * Число из макета верно на одном кегле и одной ширине экрана; роли называет ведущий сам,
 * а судьбы растут вместе с номером ночи. Меряется всё, что попадёт в столбец, включая
 * заголовок: заголовок уже, чем содержимое, только пока роли короткие.
 */
@Composable
fun rememberFateColumns(fates: List<SeatFate>): FateColumns {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(fates, measurer, density) {
        fun widest(style: TextStyle, texts: List<String>): Dp = texts.maxOfOrNull { text ->
            with(density) { measurer.measure(text, style).size.width.toDp() }
        } ?: 0.dp

        FateColumns(
            role = widest(MafiaType.label, fates.map { it.roleName ?: "без роли" } + "роль"),
            fate = widest(MafiaType.micro, fates.map { it.fate } + "судьба"),
        )
    }
}

/**
 * Столбец знака фракции. Закреплён, а не по содержимому: у места без роли знака нет,
 * и колонка, считающая ширину по себе, съезжала бы на таких строках вместе с именем.
 */
private val GLYPH_COLUMN = 14.dp
