package me.strlnkv.mafia.app.stats

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneId
import me.strlnkv.mafia.app.common.BackArrow
import me.strlnkv.mafia.app.common.SectionTitle
import me.strlnkv.mafia.app.common.percentText
import me.strlnkv.mafia.app.main.MainMenu
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Статистика клуба.
 *
 * **Экран отвечает на вопрос ведущего, а не игрока.** Винрейт — метрика того, кто играет;
 * ведущему перед вечером нужно сначала вспомнить, **кого звать**. Поэтому сверху стоит
 * «Давно не звали», а таблица — под ней, а не наоборот.
 *
 * В заголовках фракционных колонок — **знаки вместо слов**: круг у красных, ромб у чёрных,
 * треугольник у нейтралов. Те же три знака ведущий видит на плитках весь вечер, и слова
 * «крас» и «чёрн» здесь были бы четвёртым способом сказать то же самое.
 *
 * **Светлота выделяет выброс, а не значение**: две трети побед за одну сторону поднимаются
 * до яркого не как награда, а как повод не звать человека в ту же роль. Ровный винрейт
 * остаётся приглушённым, каким бы большим ни было число партий за ним.
 *
 * Экран тонкий: он ничего не считает. Всё, что здесь показано, приходит готовым из
 * [StatsUiState] — свод по архиву делает [StatsViewModel], слова к нему подбирает
 * `StatsText.kt`.
 *
 */
@Composable
fun StatsScreen(
    onBack: () -> Unit,
    state: StatsUiState,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackArrow(onClick = onBack, modifier = Modifier.padding(end = 8.dp))
            Text(text = "Статистика", style = MafiaType.cue, color = LocalMafiaColors.current.text)
        }

        // Счётчик появляется, только когда есть что считать: «в счёт: 0 партий из 0»
        // над словами «партий пока нет» — это одно и то же, сказанное дважды.
        if (state.total > 0) {
            Text(
                text = statsScope(state.counted, state.total, state.unfinished, state.unreadable),
                style = MafiaType.label,
                color = LocalMafiaColors.current.textDim,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        // Пустое состояние говорит словами, и причин у него две разных: клуба нет вовсе
        // или клуб есть, а закрытых партий ещё не было. Второе — обычное дело: партий
        // в архиве может быть много, и все незакрытые.
        when {
            !state.loaded -> Unit

            state.table.isEmpty() -> EmptyNote(
                title = "В клубе пока нет игроков",
                // Подсказка называет **дверь**, а не комнату: ведущий ищет глазами кнопку
                // на главном экране, и она подписана «Игроки клуба». Имя комнаты («Игроки»)
                // он увидит, только когда уже дойдёт.
                hint = "Статистика считается по игрокам клуба. Заведи их на экране «${MainMenu.CLUB}».",
            )

            state.counted == 0 -> EmptyNote(
                title = "Считать пока нечего",
                hint = "В счёт идут только доигранные партии: у незакрытой нет победителя, " +
                    "и записать её кому-то в победу или в поражение было бы выдумкой.",
            )

            else -> BoxWithConstraints(modifier = Modifier.padding(top = 8.dp)) {
                // Колонки меряются по содержимому таблицы, а строки таблицы получают одну
                // ширину и одну прокрутку вбок: шапка и числа обязаны ехать вместе, иначе
                // «партий» перестаёт стоять над своей колонкой.
                val columns = rememberStatsColumns(state.table, MafiaType.micro, FIGURE, MafiaType.label)
                val tableWidth = StatsColumns.tableWidth(maxWidth, columns.name, columns.count, columns.rate)
                val sideways = rememberScrollState()

                LazyColumn {
                    if (state.notCalled.isNotEmpty()) {
                        item(key = "заголовок давно не звали") {
                            SectionTitle(text = "Давно не звали", top = 16.dp)
                        }

                        items(state.notCalled, key = { "звать ${it.playerId}" }) { player ->
                            NotCalledRow(player, state.zone, state.today)
                        }
                    }

                    item(key = "шапка таблицы") { TableHeader(columns, tableWidth, sideways) }

                    itemsIndexed(state.table, key = { _, it -> it.playerId }) { index, player ->
                        PlayerRow(player, columns, tableWidth, sideways)
                        if (index < state.table.lastIndex) {
                            HorizontalDivider(color = LocalMafiaColors.current.hairline)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNote(title: String, hint: String) {
    Column(
        modifier = Modifier.padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = title, style = MafiaType.body, color = LocalMafiaColors.current.text)
        Text(text = hint, style = MafiaType.micro, color = LocalMafiaColors.current.textDim)
    }
}

/**
 * Строка «давно не звали»: имя и когда его звали в последний раз. Ни партий, ни винрейта
 * здесь нет намеренно — секция отвечает на «кого позвать», а не «кто как играет», и числа
 * рядом с именем сразу перетянули бы взгляд на второй вопрос.
 */
@Composable
private fun NotCalledRow(player: PlayerStats, zone: ZoneId, today: LocalDate) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = player.name,
            style = MafiaType.body,
            color = LocalMafiaColors.current.text,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "последняя — ${lastCalledText(player.lastPlayedAt, zone, today)}",
            style = MafiaType.micro,
            color = LocalMafiaColors.current.textDim,
        )
    }
}

/**
 * Шапка таблицы. Две левые колонки названы словами, три правые — фракционными знаками:
 * они и так узнаются с плиток, а «крас» и «чёрн» в 11 sp читаются хуже круга и ромба.
 */
@Composable
private fun TableHeader(columns: StatsColumnWidths, tableWidth: Dp, sideways: ScrollState) {
    Row(
        modifier = Modifier
            .horizontalScroll(sideways)
            .width(tableWidth)
            .padding(top = 24.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "игрок",
            style = MafiaType.label,
            color = LocalMafiaColors.current.textInert,
            modifier = Modifier.weight(1f),
        )
        COUNT_HEADERS.forEach { title ->
            HeaderCell(text = title, width = columns.count, color = LocalMafiaColors.current.textInert)
        }
        HeaderCell(text = SHARE_HEADER, width = columns.rate, color = LocalMafiaColors.current.textInert)
    }
}

@Composable
private fun HeaderCell(text: String, width: Dp, color: Color) {
    Text(
        text = text,
        style = MafiaType.micro,
        color = color,
        textAlign = TextAlign.End,
        // `maxLines` и `overflow` здесь не стоят намеренно: заголовок, которому не хватило
        // ширины, обязан её получить, а не превратиться в многоточие. Ширина посчитана
        // по нему же (`rememberStatsColumns`), так что не хватить её и не может.
        modifier = Modifier.width(width).padding(start = StatsColumns.GAP),
    )
}

/**
 * Строка игрока. Вторая строка под именем — частота ролей: она отвечает на «кем его обычно
 * ставят», и это половина вопроса «кого звать сегодня чёрным».
 */
@Composable
private fun PlayerRow(
    player: PlayerStats,
    columns: StatsColumnWidths,
    tableWidth: Dp,
    sideways: ScrollState,
) {
    Row(
        modifier = Modifier
            .horizontalScroll(sideways)
            .width(tableWidth)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = StatsColumns.GAP)) {
            Text(
                text = player.name,
                style = MafiaType.label,
                color = if (player.active) LocalMafiaColors.current.text else LocalMafiaColors.current.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (player.roles.isNotEmpty()) {
                Text(
                    text = rolesText(player.roles),
                    style = MafiaType.micro,
                    color = LocalMafiaColors.current.textInert,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Figure(text = "${player.games}", width = columns.count, color = LocalMafiaColors.current.textDim)
        Figure(text = "${player.wins}", width = columns.count, color = LocalMafiaColors.current.textDim)
        ShareBar(wins = player.wins, games = player.games, width = columns.rate)
    }
}

/**
 * Доля побед — полоской, а не числом.
 *
 * Число здесь **выводится из двух соседних**: доля это победы, делённые на партии, и обе
 * величины стоят слева в той же строке. Выводимое число — первый кандидат на картинку:
 * читать его незачем, а сравнивать поперёк столбца хочется постоянно, и полоска
 * сравнивается **без чтения**.
 *
 * Три фракционных процента ушли с таблицы в карточку игрока: они независимые данные,
 * из соседних чисел не выводятся, и по ним считают — а таблица нужна, чтобы окинуть
 * взглядом весь клуб.
 *
 * Дорожка рисуется всегда, даже при нуле партий: пустое место читалось бы как «данных
 * нет», а нет здесь не данных, а побед.
 */
@Composable
private fun ShareBar(wins: Int, games: Int, width: Dp) {
    val colors = LocalMafiaColors.current
    val share = if (games == 0) 0f else wins.toFloat() / games
    Box(
        modifier = Modifier.width(width).padding(start = StatsColumns.GAP),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            modifier = Modifier
                .width(SHARE_BAR)
                .height(SHARE_THICK)
                .background(colors.hairline),
        ) {
            if (share > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(share)
                        .height(SHARE_THICK)
                        .background(colors.textDim),
                )
            }
        }
    }
}

/** Длина дорожки доли. Короче колонки процента, которую она заменила: числу нужны знаки, полоске — нет. */
private val SHARE_BAR = 40.dp

/** Толщина полоски. Волосяная линия под ней стала бы швом, а не дорожкой. */
private val SHARE_THICK = 3.dp

@Composable
private fun Figure(text: String, width: Dp, color: Color) {
    Text(
        text = text,
        style = FIGURE,
        color = color,
        textAlign = TextAlign.End,
        modifier = Modifier.width(width).padding(start = StatsColumns.GAP),
    )
}

/** Числа в колонках моноширинные: иначе столбец процентов пляшет от строки к строке. */
private val FIGURE = MafiaType.micro.copy(fontFamily = FontFamily.Monospace)
