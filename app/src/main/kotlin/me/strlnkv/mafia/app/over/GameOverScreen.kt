package me.strlnkv.mafia.app.over

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.SeatGrid
import me.strlnkv.mafia.app.common.SeatTile
import me.strlnkv.mafia.app.common.SeatView
import me.strlnkv.mafia.app.common.ViewToggle
import me.strlnkv.mafia.app.common.factionColor
import me.strlnkv.mafia.app.common.rememberSeatColumn
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.WinState

/**
 * Конец партии — победитель и раскрытие всех ролей.
 *
 * Единственный экран приложения, предназначенный для показа столу ([[what-the-room-decides#The board and the breakdown are for the host alone]]):
 * телефон тут как раз поворачивают.
 *
 * Исход берётся из [WinState] движка и только оттуда. Правила победы живут в `WinChecker`,
 * и экран, который считал бы живых чёрных сам, был бы вторым их изложением — расходящимся
 * с первым ровно в тот день, когда правила поправят.
 *
 * Победитель стоит с первого кадра: внутри `MainActivity` движения нет вовсе
 * ([[motion-spec#The state of it]]).
 *
 * **Куда ведут двери.**
 *
 * [onArchive] — в **список** архива, а не в карточку этой партии. Партию уже записал
 * `GameSession.finish`, и в списке она стоит первой строкой сегодняшнего вечера: до карточки
 * оттуда одно касание, а до всех остальных партий вечера — тоже одно. Карточка прямо отсюда
 * стоила бы дороже, чем экономит: её собирает `ArchiveViewModel.open` по строке списка,
 * которая уже знает исход, и собрать вторую такую строку здесь значило бы вывести причину
 * конца партии второй раз — тем самым выводом, который в архиве уже сделан.
 *
 * [onNewGame] — та же дверь, что «Новая партия» на главном экране: сборка стола
 * (`TableSetupViewModel.forNewTable`), а не сразу партия. Стол приезжает уже собранным —
 * состав, число мест и переключатели помнит `rememberTable`, — но рассадка у следующей
 * партии своя: за столом пересаживаются, кто-то уходит, кто-то приходит. Партия, начатая
 * отсюда молча, села бы вчерашней рассадкой и раздала бы роли не тем людям.
 */
@Composable
fun GameOverScreen(
    win: WinState,
    players: List<PlayerState>,
    events: List<GameEvent>,
    catalog: RoleCatalog,
    /** Род по местам — им согласуются роль и судьба в раскрытии (`gendersBySeat`). */
    genders: Map<SeatNo, Gender>,
    onArchive: () -> Unit,
    onNewGame: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fateWords = seatFateWords()
    val fates = remember(players, events, genders, fateWords) { seatFates(players, events, catalog, genders, fateWords) }
    val winWords = winnerWords()

    // Вид живёт столько же, сколько экран: раскрытие смотрят один раз и подряд, и
    // возвращать ведущего туда, где он смотрел прошлую партию, тут нечего.
    var view by remember { mutableStateOf(SeatView.LIST) }

    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.over_title),
                style = MafiaType.label,
                color = LocalMafiaColors.current.textDim,
            )
            // **Переключатель стоит в строке победителя, а не своей строкой.** Своей он
            // растянулся бы по ширине экрана и весил бы как раздел, хотя переключает вид
            // одного списка. Тот же угол и тот же знак, что на рассадке: ведущий учит
            // переключатель один раз.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = winnerLine(win, winWords),
                    style = MafiaType.result,
                    color = winnerColor(win),
                    modifier = Modifier.weight(1f),
                )
                ViewToggle(current = view, onSelect = { view = it })
            }
        }

        // Столбец номера один на весь стол и считается по самому широкому номеру.
        val numberColumn = rememberSeatColumn(fates.map { it.seat.value })
        val columns = rememberFateColumns(fates)

        // Подписи «все роли» больше нет: у таблицы появились заголовки колонок, и подпись
        // над ними называла бы список второй раз — причём хуже, чем он называет себя сам.
        when (view) {
            SeatView.LIST -> {
                FateHeader(
                    numberColumn = numberColumn,
                    columns = columns,
                    modifier = Modifier.padding(top = 24.dp),
                )

                LazyColumn(modifier = Modifier.weight(1f)) {
                    itemsIndexed(fates, key = { _, it -> it.seat.value }) { index, fate ->
                        FateRow(fate, numberColumn, columns)
                        if (index < fates.lastIndex) {
                            HorizontalDivider(color = LocalMafiaColors.current.hairline)
                        }
                    }
                }
            }

            // **Под кольцом стоит имя, а не роль.** За столом ищут человека, а фракцию
            // уже несёт цвет кольца; роль остаётся под долгим нажатием — тем же жестом,
            // каким её показывает плитка везде.
            // **Стол здесь стоит вверху остатка, а не внизу.** Сетка прижата к низу
            // рамки везде ([[the-game-screens-on-any-phone#The seat grid stands at the bottom, above the buttons]]): на ночи и на голосовании по плиткам попадают пальцем,
            // и низ экрана — то место, куда палец дотягивается не перехватывая телефон.
            // После партии по плиткам не попадают: стол читают. Прижатый к низу, он
            // оставлял на 411 × 891 полтысячи dp пустоты под заголовком, и переключатель
            // вида уводил таблицу с её места на пол-экрана вниз — один и тот же список
            // мест в двух видах начинался на разной высоте. Рамка отдаётся `Box`, чтобы
            // сетка получила свободную высоту и встала под заголовок.
            SeatView.TABLE -> Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 24.dp)) {
                SeatGrid(
                    tiles = fates.map { fate ->
                        SeatTile(
                            seatNo = fate.seat,
                            name = fate.name,
                            faction = fate.faction,
                            dead = !fate.alive,
                            roleName = fate.roleName,
                        )
                    },
                    onTap = {},
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }

        // Две двери, а не одна (макет 13). Ведущий после партии делает ровно одно из двух,
        // и обе двери равноправны по частоте — но не по весу: за столом ждут следующую
        // партию, а разбор смотрят, когда все разойдутся. Поэтому правило об одной залитой кнопке ([[buttons-and-shapes#At most one filled button on a screen]]) отдаёт единственную
        // заливку «Ещё партии», а «В архив» остаётся контурной.
        //
        // **Столбцом, а не рядом, и это замер, а не вкус.** Ряд из двух M-кнопок макет
        // рисует на 360, где половина ряда 150 dp, а «Ещё партия» просит 143.3 вместе
        // с полями ступени: запас 6.7 dp кончается на первом же щелчке системного шрифта
        // (1.15 просит 157.6), а на самом узком телефоне проекта — 320 — ряд не встаёт
        // и при масштабе 1 (`GameOverScreenTest`). Обрезанная подпись хуже переноса.
        MafiaOutlinedButton(
            text = stringResource(R.string.over_archive),
            onClick = onArchive,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )

        MafiaButton(
            text = stringResource(R.string.over_new_game),
            onClick = onNewGame,
            modifier = Modifier.fillMaxWidth().padding(top = GameOver.GAP),
        )
    }
}

/** Числа экрана конца партии — там, где по ним меряет `GameOverScreenTest`. */
internal object GameOver {

    /** Зазор между дверями. 12 dp — то же число, что макет 13 кладёт между кнопками ряда. */
    val GAP: Dp = 12.dp
}

internal fun winnerLine(win: WinState, words: WinnerWords): String = when (win) {
    is WinState.Won -> when (win.faction) {
        Faction.RED -> words.wonRed
        Faction.BLACK -> words.wonBlack
        Faction.NEUTRAL -> words.wonNeutral
    }
    WinState.Draw -> words.draw
    // Сюда партия попасть не должна: экран открывается после `Game.finish`, а тот
    // отказывается закрывать нерешённую партию. Но врать про победителя хуже, чем
    // показать ведущему, что приложение привело его не туда.
    WinState.Continue -> words.notFinished
}

/**
 * Words [winnerLine] needs — Task 19, Stage 3: a plain function has no `Context` of its own,
 * so the composable caller resolves each once via `stringResource` and hands the whole set
 * down, the same shape `MainViewModel.unreadable` already draws for a caller with no scope.
 * A test builds the same shape from `values-ru/` by key instead of keeping a
 * second, hand-typed copy of the word.
 */
internal data class WinnerWords(
    val wonRed: String,
    val wonBlack: String,
    val wonNeutral: String,
    val draw: String,
    val notFinished: String,
)

@Composable
internal fun winnerWords(): WinnerWords = WinnerWords(
    wonRed = stringResource(R.string.over_won_red),
    wonBlack = stringResource(R.string.over_won_black),
    wonNeutral = stringResource(R.string.over_won_neutral),
    draw = stringResource(R.string.over_draw),
    notFinished = stringResource(R.string.over_not_finished),
)

@Composable
@ReadOnlyComposable
internal fun winnerColor(win: WinState): Color =
    if (win is WinState.Won) factionColor(win.faction) else LocalMafiaColors.current.text
