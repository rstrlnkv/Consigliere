package me.strlnkv.mafia.app.stats

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneId
import me.strlnkv.mafia.app.common.BackArrow
import me.strlnkv.mafia.app.common.bottomInsets
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.ListRow
import me.strlnkv.mafia.app.common.RisingSheet
import me.strlnkv.mafia.app.common.SectionTitle
import me.strlnkv.mafia.app.common.factionLabel
import me.strlnkv.mafia.app.common.factionWords
import me.strlnkv.mafia.app.common.percentText
import me.strlnkv.mafia.app.main.MainMenu
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.Faction
import androidx.compose.foundation.layout.PaddingValues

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
    // Чью карточку смотрят. `null` — таблица.
    //
    // **Лист, а не экран.** Карточку открывают и закрывают подряд: ведущий видит «Кирилл —
    // 41 %», спрашивает «за какую сторону», отвечает себе и спрашивает то же про следующего.
    // Экран стоил бы каждому такому вопросу полного пересчёта архива — `MafiaApp` сворачивает
    // его в `LaunchedEffect` при входе на статистику, — а лист экрана не покидает.
    var opened: PlayerStats? by remember { mutableStateOf<PlayerStats?>(null) }

    // Task 19, Stage 3: resolved once here — the composable scope `StatsText.kt`'s plain
    // functions do not have — and passed down to them and to the rows below.
    val words = statsWords()

    val bottom = bottomInsets()
    Box(modifier = modifier.fillMaxSize()) {
    // Поле снизу не кладётся на колонку: оно обрезало бы список так же, как отступ окна.
    // Снаружи — только полоса кнопок, если режим кнопочный ([[the-system-bars#A list runs under the gesture indicator and stops above three buttons]]).
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 24.dp)
            .padding(bottom = bottom.outer),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackArrow(onClick = onBack, modifier = Modifier.padding(end = 8.dp))
            Text(text = stringResource(R.string.stats_title), style = MafiaType.cue, color = LocalMafiaColors.current.text)
        }

        // Счётчик появляется, только когда есть что считать: «в счёт: 0 партий из 0»
        // над словами «партий пока нет» — это одно и то же, сказанное дважды.
        if (state.total > 0) {
            Text(
                text = statsScope(state.counted, state.total, state.unfinished, state.unreadable, state.guestOnly, words = words),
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
                title = stringResource(R.string.stats_empty_club_title),
                // Подсказка называет **дверь**, а не комнату: ведущий ищет глазами кнопку
                // на главном экране, и она подписана «Игроки клуба». Имя комнаты («Игроки»)
                // он увидит, только когда уже дойдёт.
                hint = stringResource(R.string.stats_empty_club_hint, stringResource(MainMenu.clubRes)),
            )

            state.counted == 0 -> EmptyNote(
                title = stringResource(R.string.stats_empty_counted_title),
                hint = stringResource(R.string.stats_empty_counted_hint),
            )

            else -> BoxWithConstraints(modifier = Modifier.padding(top = 8.dp)) {
                // Колонки меряются по содержимому таблицы, а строки таблицы получают одну
                // ширину и одну прокрутку вбок: шапка и числа обязаны ехать вместе, иначе
                // «партий» перестаёт стоять над своей колонкой.
                val columns = rememberStatsColumns(state.table, MafiaType.micro, FIGURE, MafiaType.label)
                val tableWidth = StatsColumns.tableWidth(maxWidth, columns.name, columns.count, columns.rate)
                val sideways = rememberScrollState()

                LazyColumn(
                    // Внутрь списка: поле экрана снизу и жестовый индикатор.
                    contentPadding = PaddingValues(bottom = 24.dp + bottom.underBar),
                ) {
                    if (state.notCalled.isNotEmpty()) {
                        // The two keys below are internal Compose item identity, never shown —
                        // Task 19, Stage 3 moves visible text, and these were never that.
                        item(key = "not-called-header") {
                            SectionTitle(text = stringResource(R.string.stats_not_called_title), top = 16.dp)
                        }

                        items(state.notCalled, key = { "call-${it.playerId}" }) { player ->
                            NotCalledRow(player, state.zone, state.today, words)
                        }
                    }

                    item(key = "table-header") { TableHeader(columns, tableWidth, sideways) }

                    itemsIndexed(state.table, key = { _, it -> it.playerId }) { index, player ->
                        PlayerRow(player, columns, tableWidth, sideways, onOpen = { opened = player })
                        if (index < state.table.lastIndex) {
                            HorizontalDivider(color = LocalMafiaColors.current.hairline)
                        }
                    }
                }
            }
        }
    }

        // Свежая карточка на каждый пересчёт: таблица приходит новой при обновлении, и лист,
        // державший прежний объект, показывал бы числа до пересчёта.
        opened?.let { player ->
            val fresh = state.table.firstOrNull { it.playerId == player.playerId } ?: player
            RisingSheet(visible = true, onDismiss = { opened = null }) {
                PlayerCard(player = fresh, state = state, words = words)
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
private fun NotCalledRow(player: PlayerStats, zone: ZoneId, today: LocalDate, words: StatsWords) {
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
            text = lastCalledLine(player.lastPlayedAt, zone, today, words),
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
            text = stringResource(R.string.stats_column_player),
            style = MafiaType.label,
            color = LocalMafiaColors.current.textInert,
            modifier = Modifier.weight(1f),
        )
        COUNT_HEADER_RES.forEach { res ->
            HeaderCell(text = stringResource(res), width = columns.count, color = LocalMafiaColors.current.textInert)
        }
        HeaderCell(text = stringResource(SHARE_HEADER_RES), width = columns.rate, color = LocalMafiaColors.current.textInert)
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
    onOpen: () -> Unit,
) {
    Row(
        modifier = Modifier
            .horizontalScroll(sideways)
            .width(tableWidth)
            // Строка — дверь, и потому её пол — `ListRow.FLOOR`, не ниже цели касания. Действие тут одно
            // на строку и повторяется во всех четырнадцати; слово, повторённое четырнадцать
            // раз, перестаёт называть — поэтому кнопки «Подробнее» нет, а есть тап по строке,
            // как в клубе.
            .heightIn(min = ListRow.FLOOR)
            .clickable(onClick = onOpen, onClickLabel = stringResource(R.string.stats_row_a11y, player.name))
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

/**
 * Колонка числа в листе игрока. По самому длинному заголовку («партий»), а не по числу:
 * чисел там не больше двух знаков, а шапка обязана встать над своим столбцом целиком.
 */
private val FIGURE_COL = 44.dp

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

/**
 * Карточка игрока: **та же таблица, только строки в ней фракции, а не люди**.
 *
 * Тот же порядок колонок, та же правая выключка, та же полоска — и поля те же 24 dp, что
 * у экрана, поэтому колонки карточки стоят под колонками таблицы. Ведущий учит одну таблицу.
 *
 * **Шапка колонок есть, и это не педантизм.** «12 · 9» различаются только тем, что первое
 * больше, и без слова над ними это ребус ровно в тот момент, когда числа перестают говорить
 * сами. Назвать числа словами в строке («12 партий · 9 побед») читалось бы без шапки, но
 * перестало бы быть колонкой: три строки не выстроились бы, и сравнить их взглядом стало бы
 * нельзя. Ради колонки таблица и заведена.
 *
 * **Три строки в сумме дают ту строку таблицы, по которой ведущий сюда нажал.** Разойдись
 * сумма — это будет видно глазом, и ради этого разбивка стоит столбиком.
 */
@Composable
private fun PlayerCard(player: PlayerStats, state: StatsUiState, words: StatsWords) {
    val colors = LocalMafiaColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = player.name,
            style = MafiaType.cue,
            color = if (player.active) colors.text else colors.textDim,
            modifier = Modifier.padding(top = 8.dp),
        )

        if (player.games == 0) {
            // **Три прочерка вместо разбивки не рисуются.** Три прочерка — это не «данных
            // нет», это «мы посчитали, и вышло ничего»; ведущий прочтёт их как результат.
            // Разбивка здесь именно отсутствующая, а не пустая.
            Text(
                text = stringResource(R.string.stats_card_no_games),
                style = MafiaType.label,
                color = colors.textDim,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = stringResource(R.string.stats_card_breakdown_hint),
                style = MafiaType.micro,
                color = colors.textInert,
                modifier = Modifier.padding(top = 12.dp),
            )
            // Ведущий, помнящий, что человек играл вчера, прочтёт «партий пока нет» как
            // потерю. Строка идёт из свода по клубу, а не из данных игрока: про него самого
            // приложение ничего такого не знает.
            if (state.unfinished > 0 || state.unreadable > 0) {
                Text(
                    text = stringResource(R.string.stats_card_partial_prefix) +
                        statsScope(state.counted, state.total, state.unfinished, state.unreadable, state.guestOnly, words = words),
                    style = MafiaType.micro,
                    color = colors.textInert,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            return@Column
        }

        // Точное число доли стоит здесь, и это оборотная сторона довода за полоску: полоска
        // сравнивается поперёк столбца без чтения, а точное число нужно там, где по нему
        // считают, — и считают по нему тут.
        Text(
            text = stringResource(R.string.stats_card_summary, player.games, player.wins, percentText(player.winRate)),
            style = MafiaType.label,
            color = colors.textDim,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            text = lastCalledLine(player.lastPlayedAt, state.zone, state.today, words) +
                if (player.active) "" else stringResource(R.string.stats_card_retired_suffix),
            style = MafiaType.micro,
            color = colors.textInert,
            modifier = Modifier.padding(top = 4.dp),
        )

        FactionTable(player, Modifier.padding(top = 24.dp))

        SectionTitle(text = stringResource(R.string.stats_section_roles), top = 24.dp, bottom = 8.dp)
        // Список идёт целиком, без предела: строка таблицы отвечает «кем его обычно ставят»,
        // карточка — «кем его ставили». Одной строкой список не собирается: перенесённая
        // строка перестаёт быть колонкой.
        player.roles.forEach { tally ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(text = tally.name, style = MafiaType.note, color = colors.text, modifier = Modifier.weight(1f))
                Text(text = "${tally.games}", style = FIGURE, color = colors.textDim)
            }
        }
    }
}

/**
 * Разбивка по сторонам: и числа, и полоска.
 *
 * **Знак и слово стоят вместе, и только здесь.** После сокращения таблицы фракционные знаки
 * ушли из её шапки вместе со своими колонками, и карточка осталась единственным местом
 * экрана, где фракция вообще названа. Это словарь классификации, а не ответ проверки —
 * тот случай, который отделяется от «сообщить про человека, что он такой-то» ([[how-the-words-are-chosen#One fact has one name, and a verdict is not a colour]]).
 *
 * **Три строки остаются даже у того, кто играл за одну сторону.** Убрать пустые значило бы
 * сказать «он бывает только красным», то есть высказаться о будущем. Прочерк — прямой пример
 * `textInert` ([[light-colour-and-type#Inert is only for what cannot be touched]]).
 */
@Composable
private fun FactionTable(player: PlayerStats, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    val rows = listOf(
        Faction.RED to player.red,
        Faction.BLACK to player.black,
        Faction.NEUTRAL to player.neutral,
    )

    Column(modifier = modifier.fillMaxWidth()) {
        // **Заголовок стоит над своей колонкой, а не над соседней.** Пока «партий» тянулось
        // весом, оно прижималось к левому краю — то есть вставало над фракциями, а числа
        // партий шли под словом «побед». Шапка и строка обязаны иметь одну разметку:
        // одинаковые ширины и одинаковый порядок.
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(R.string.stats_column_games),
                style = MafiaType.micro,
                color = colors.textInert,
                textAlign = TextAlign.End,
                modifier = Modifier.width(FIGURE_COL),
            )
            Text(
                text = stringResource(R.string.stats_column_wins),
                style = MafiaType.micro,
                color = colors.textInert,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 8.dp).width(FIGURE_COL),
            )
            Text(
                text = stringResource(SHARE_HEADER_RES),
                style = MafiaType.micro,
                color = colors.textInert,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 8.dp).width(FIGURE_COL + 8.dp + SHARE_BAR),
            )
        }

        rows.forEachIndexed { index, (faction, record) ->
            // Линия между строками и только между: список кончается элементом, а не
            // разделителем (правило всех списков приложения).
            if (index > 0) HorizontalDivider(color = colors.hairline)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FactionGlyph(faction = faction, modifier = Modifier.padding(end = 8.dp))
                Text(
                    text = factionLabel(faction, factionWords()),
                    style = MafiaType.note,
                    color = colors.text,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${record.games}",
                    style = FIGURE,
                    color = colors.textDim,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(FIGURE_COL),
                )
                Text(
                    text = "${record.wins}",
                    style = FIGURE,
                    color = colors.textDim,
                    textAlign = TextAlign.End,
                    modifier = Modifier.padding(start = 8.dp).width(FIGURE_COL),
                )
                Text(
                    text = percentText(record.winRate),
                    style = FIGURE,
                    // Ярче становится число, а не строка и не полоска: светлотой
                    // выделяется выброс, а выброс — это доля, а не фракция.
                    color = if (record.outlier) colors.text else colors.textDim,
                    textAlign = TextAlign.End,
                    modifier = Modifier.padding(start = 8.dp).width(FIGURE_COL),
                )
                // Полоска только там, где есть что сравнивать: одна партия даёт 0 % или 100 %
                // всегда, и полоска во всю строку после единственной партии — самая обидная
                // ложь, которую этот экран умеет сказать. Число при этом остаётся.
                Box(modifier = Modifier.padding(start = 8.dp).width(SHARE_BAR)) {
                    if (record.games >= OUTLIER_MIN_GAMES) {
                        ShareBar(wins = record.wins, games = record.games, width = SHARE_BAR)
                    }
                }
            }
        }
    }
}
