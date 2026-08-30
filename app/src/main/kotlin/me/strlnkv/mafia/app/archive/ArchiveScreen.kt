package me.strlnkv.mafia.app.archive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Архив партий: ни одна сыгранная партия не теряется.
 *
 * Список разрезан **по вечерам**, а не одним потоком: мафию играют вечерами по три-четыре
 * партии, и «31 партия» — не та единица, которой ведущий помнит свою историю. Вторая строка
 * называет причину конца, а не время: через месяц партию узнают по ней.
 *
 * Краска, шрифты и формы Material 3 сюда ещё не натянуты — это отдельный проход. Здесь
 * взято только устройство экрана, менять которое потом значило бы переписать его целиком.
 */
@Composable
fun ArchiveScreen(
    state: ArchiveUiState,
    onResume: (String) -> Unit,
    /** Карточка партии. Записью, а не идентификатором: итог строка уже знает. */
    onOpen: (ArchiveEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Text(text = "Архив", style = MafiaType.cue, color = LocalMafiaColors.current.text)

        // Счётчик появляется, только когда есть что считать: «0 партий» над словами
        // «партий пока нет» — это одно и то же, сказанное дважды.
        if (state.total > 0) {
            Text(
                text = archiveCount(state.total, state.unreadable),
                style = MafiaType.label,
                color = LocalMafiaColors.current.textDim,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        state.error?.let { message ->
            Text(
                text = message,
                style = MafiaType.body,
                color = LocalMafiaColors.current.warn,
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        // Пустой архив говорит словами: на чистой установке пустой экран читается как поломка.
        if (state.loaded && state.evenings.isEmpty()) {
            Column(
                modifier = Modifier.padding(top = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(text = "Партий пока нет", style = MafiaType.body, color = LocalMafiaColors.current.text)
                Text(
                    text = "Сыгранные партии собираются здесь по вечерам. Сыграй первую.",
                    style = MafiaType.micro,
                    color = LocalMafiaColors.current.textDim,
                )
            }
        }

        LazyColumn(modifier = Modifier.padding(top = 8.dp)) {
            state.evenings.forEach { evening ->
                item(key = "вечер ${evening.date}") {
                    Text(
                        text = eveningHeading(evening.date, state.today, evening.games.size),
                        style = MafiaType.label,
                        color = LocalMafiaColors.current.textDim,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                    )
                }

                items(evening.games, key = { it.id }) { entry ->
                    ArchiveGameRow(
                        entry = entry,
                        zone = state.zone,
                        onResume = { onResume(entry.id) },
                        onOpen = { onOpen(entry) },
                    )
                    HorizontalDivider(color = LocalMafiaColors.current.hairline)
                }
            }
        }
    }
}

/**
 * Знак победителя в начале строки.
 *
 * **Слот занят всегда, и у партии без победителя тоже.** Прочерк держит колонку, в которую
 * выстраиваются знаки: без него ромбы и круги разъехались бы по горизонтали вслед за тем,
 * есть у партии победитель или нет, — и опора для беглого взгляда пропала бы ровно там,
 * ради чего она заводилась.
 *
 * Прочерк, а не четвёртый силуэт: алфавит фракций закрыт тремя примитивами (§5), и знак
 * «победителя нет» в нём был бы четвёртой вещью для заучивания. Треугольник тут занят
 * нейтралом, и поставить его в смысле «никто» значило бы сказать «победил маньяк».
 *
 * **Словами победитель назван для TalkBack.** Знак экономит место на экране, а не смысл —
 * то же правило, что у знака в строке списка.
 */
@Composable
private fun WinnerMark(outcome: ArchiveOutcome) {
    val winner = (outcome as? ArchiveOutcome.Ended)?.ending?.winner
    val label = markLabel(outcome)

    Box(
        modifier = Modifier.padding(end = 12.dp).width(MARK_SLOT).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (winner != null) {
            FactionGlyph(faction = winner)
        } else {
            Text(text = "—", style = MafiaType.micro, color = LocalMafiaColors.current.textInert)
        }
    }
}

/** Ширина слота под знак: 16 dp по макету §14, знак внутри — 10. */
private val MARK_SLOT: Dp = 16.dp

/**
 * Строка партии. У нечитаемой нет ни одной двери, и это правильное состояние, а не
 * недоделанное: единственная сегодняшняя причина — запись сделана более новой сборкой,
 * данные при этом целы, и «Удалить» уничтожило бы восстановимое. Янтарь, а не красный:
 * партия не потеряна, доступ к ней отложен.
 *
 * **Строку ведёт фракционный знак победителя.** Это дневной экран, и цвет здесь ничего
 * не стоит: световой бюджет защищает ночь, а не архив. Три знака дают списку единственную
 * опору для беглого взгляда — вечер, где три ромба подряд, виден не читая.
 *
 * **Карточка открывается тапом по строке, а не кнопкой «Карточка».** Она есть у каждой
 * читаемой партии, то есть у всех строк архива сразу; слово, повторённое вдоль всего списка,
 * перестаёт называть (§5). «Продолжить» осталось словом, и держится это не на удаче:
 * продолжают последнюю незакрытую партию, и `ArchiveEntry.resumable` помечает ровно одну
 * строку на весь список. Действие тут называют, а не повторяют.
 */
@Composable
private fun ArchiveGameRow(entry: ArchiveEntry, zone: ZoneId, onResume: () -> Unit, onOpen: () -> Unit) {
    val unreadable = entry.outcome as? ArchiveOutcome.Unreadable

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(
                if (entry.openable) {
                    Modifier.clickable(onClick = onOpen, onClickLabel = "Карточка партии")
                } else {
                    Modifier
                },
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WinnerMark(entry.outcome)

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = gameLine(entry, zone),
                style = MafiaType.body,
                color = if (unreadable != null) LocalMafiaColors.current.textDim else LocalMafiaColors.current.text,
            )
            Text(
                text = outcomeLine(entry.outcome),
                style = MafiaType.micro,
                color = if (unreadable != null) LocalMafiaColors.current.warn else LocalMafiaColors.current.textDim,
            )
            unreadable?.let {
                Text(text = unreadableHint(it), style = MafiaType.micro, color = LocalMafiaColors.current.textDim)
            }
        }

        // Брошенная партия несёт одну дверь, последняя незакрытая — обе. Разбор открывается
        // тапом по строке у всех читаемых одинаково, а «Продолжить» стоит словом: второй
        // такой строки в списке нет по построению, а не по стечению обстоятельств.
        if (entry.resumable) {
            MafiaOutlinedButton(text = "Продолжить", onClick = onResume, size = MafiaButtonSize.S)
        }
    }
}
