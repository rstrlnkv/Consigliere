package me.strlnkv.mafia.app.archive

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.SectionTitle
import me.strlnkv.mafia.app.common.SpineItem
import me.strlnkv.mafia.app.common.rememberSeatColumn
import me.strlnkv.mafia.app.over.FateHeader
import me.strlnkv.mafia.app.over.FateRow
import me.strlnkv.mafia.app.over.rememberFateColumns
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Карточка партии: весь её ход по фазам — рассадка, ночи с заявками и исходом, дни
 * с голосованиями, конец.
 *
 * Спина с точками — та же, что на доске ночи: там она держала порядок разрешения внутри
 * ночи, здесь — порядок фаз всей партии. Пустая точка у фазы значит, что она прошла
 * без выбывших.
 *
 * Ни одной своей формулировки про конец партии: причина приходит из `ArchiveText` тем же
 * текстом, что стоит второй строкой в списке архива.
 *
 * Краска, шрифты и формы Material 3 сюда ещё не натянуты — это отдельный проход.
 */
@Composable
fun GameCardScreen(
    card: GameCard,
    modifier: Modifier = Modifier,
) {
    val words = archiveWords()

    // Столбец номера один на весь список раскрытия и считается по самому широкому номеру
    // стола: список, у которого он взят числом, переезжает между местами 9 и 10.
    val numberColumn = rememberSeatColumn(card.fates.map { it.seat.value })
    val fateColumns = rememberFateColumns(card.fates)

    LazyColumn(modifier = modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    // **Первая буква поднимается здесь, а не в словаре.** `winnerText`
                    // отдаёт «победила мафия» строчной, и это верно там, где она стоит
                    // подписью после знака фракции в строке архива. Заголовком карточки
                    // та же строка читалась обрывком — будто начало фразы уехало вверх.
                    //
                    // Словарь при этом остаётся один: два — «для строки» и «для заголовка» —
                    // разошлись бы на первой же правке, и заметить это можно было бы только
                    // положив список и карточку рядом, чего не бывает.
                    Text(
                        text = (card.winner ?: words.noWinnerLabel).replaceFirstChar(Char::uppercase),
                        style = MafiaType.cue,
                        color = LocalMafiaColors.current.text,
                    )
                    Text(
                        text = card.outcome,
                        style = MafiaType.body,
                        color = LocalMafiaColors.current.textDim,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        text = card.counters,
                        style = MafiaType.micro,
                        color = LocalMafiaColors.current.textInert,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                // **Возврата в шапке нет.** Карточка стала листом
                // (`ARCHITECTURE.md § Reference screens are separate activities, game screens are states of one`),
                // а у листа три выхода и без кнопки: свайп вниз, касание полоски архива над ним
                // и системное «назад». Четвёртая дверь только объясняла бы три остальных.
            }
        }

        phaseSpine(card, words)

        // Заголовок раздела остаётся: в карточке партии раскрытие — один блок из многих,
        // и без него таблица начиналась бы прямо под лентой фаз. На экране конца партии
        // раскрытие единственное, и там подпись снята.
        item {
            SectionTitle(text = words.allRolesSection, bottom = 0.dp)
        }
        item { FateHeader(numberColumn, fateColumns) }

        itemsIndexed(card.fates, key = { _, it -> it.seat.value }) { index, fate ->
            FateRow(fate, numberColumn, fateColumns)
            if (index < card.fates.lastIndex) {
                HorizontalDivider(color = LocalMafiaColors.current.hairline)
            }
        }

        item { Column(modifier = Modifier.padding(bottom = 24.dp)) {} }
    }
}

/**
 * Фазы на спине. Последняя точка — последняя фаза партии, какой бы та ни была: у незакрытой
 * партии спина просто обрывается там, где партию оставили, и подписывает это словами.
 * Дорисовать ей «Конец партии» значило бы дописать за ведущего конец, которого не было.
 */
private fun LazyListScope.phaseSpine(card: GameCard, words: ArchiveWords) {
    card.phases.forEachIndexed { index, phase ->
        item(key = "phase $index ${phase.title}") {
            SpineItem(
                filled = phase.gone.isNotEmpty(),
                first = index == 0,
                last = index == card.phases.lastIndex && card.finished,
                modifier = Modifier.padding(top = if (index == 0) 24.dp else 0.dp),
            ) {
                Text(text = phase.title, style = MafiaType.body, color = LocalMafiaColors.current.text)

                phase.lines.forEach { line ->
                    Text(
                        text = line,
                        style = MafiaType.micro,
                        color = LocalMafiaColors.current.textDim,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }

                phase.sections.forEach { section ->
                    Text(
                        text = section.title,
                        style = MafiaType.label,
                        color = LocalMafiaColors.current.textInert,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    section.lines.forEachIndexed { index, line ->
                        Text(
                            text = line,
                            style = MafiaType.micro,
                            color = LocalMafiaColors.current.textDim,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        // Врезка разбора («Глеб — Крёстный. Проверка показала не то, что
                        // есть.») доезжает и сюда. Оба читателя ночи собирают её одним `buildSections`,
                        // и молча потерять её здесь было бы хуже, чем показать мельче:
                        // карточку открывают месяц спустя, когда сверить не с чем.
                        //
                        // Отступом и светлотой, а не линейкой: спина карточки уже собрана
                        // из линеек, и шестая рядом с ними перестаёт что-либо значить.
                        section.asides[index]?.let { aside ->
                            Text(
                                text = aside,
                                style = MafiaType.micro,
                                color = LocalMafiaColors.current.textInert,
                                modifier = Modifier.padding(start = 12.dp, top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (!card.finished) {
        item {
            Text(
                text = words.leftOffNote,
                style = MafiaType.micro,
                color = LocalMafiaColors.current.warn,
                modifier = Modifier.padding(start = 32.dp, bottom = 8.dp),
            )
        }
    }
}
