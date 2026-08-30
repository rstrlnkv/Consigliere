package me.strlnkv.mafia.app.archive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.ZoneId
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
                        text = eveningTitle(evening.date, state.today),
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
 * Строка партии. У нечитаемой нет ни одной двери, и это правильное состояние, а не
 * недоделанное: единственная сегодняшняя причина — запись сделана более новой сборкой,
 * данные при этом целы, и «Удалить» уничтожило бы восстановимое. Янтарь, а не красный:
 * партия не потеряна, доступ к ней отложен.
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
