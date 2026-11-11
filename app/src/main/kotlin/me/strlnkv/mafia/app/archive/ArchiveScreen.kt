package me.strlnkv.mafia.app.archive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import me.strlnkv.mafia.app.common.BackArrow
import me.strlnkv.mafia.app.common.bottomInsets
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.factionWords
import me.strlnkv.mafia.app.common.ListModeButton
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.SectionTitle
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import androidx.compose.foundation.layout.PaddingValues

/**
 * Архив партий: ни одна сыгранная партия не теряется.
 *
 * Список разрезан **по вечерам**, а не одним потоком: мафию играют вечерами по три-четыре
 * партии, и «31 партия» — не та единица, которой ведущий помнит свою историю. Вторая строка
 * называет причину конца, а не время: через месяц партию узнают по ней.
 *
 * Краска, шрифты и формы Material 3 сюда ещё не натянуты — это отдельный проход. Здесь
 * взято только устройство экрана, менять которое потом значило бы переписать его целиком.
 *
 * **Удаление живёт за режимом правки — тем же, что у клуба и у библиотеки ролей.** Довод
 * у всех трёх один и тот же: это списки, которые **читают**, а рядом стоят экраны, которые
 * заполняют, — у состава стола и у рассадки управление стоит всегда, потому что там ничего
 * и не читают. Слово «Удалить», повторённое вдоль тридцати одной строки, перестало бы
 * называть ([[signs-and-glyphs#Words name an action and a sign repeats it]]) и начало бы
 * кричать, а кричит оно про необратимое действие. Режим стоит тут ещё и второй службой: до удаления ведущий делает лишний
 * осознанный шаг, и это ровно тот шаг, которого разрушающему действию не хватает.
 *
 * Тап по строке открывает карточку в обоих видах: прятать разбор за режим значило бы
 * потерять то, ради чего архив и заводился. А «Продолжить» в правке уступает место
 * «Удалить»: две двери в одной строке 56 dp не встают, и правка — про список, а не про
 * возвращение за стол.
 */
@Composable
fun ArchiveScreen(
    onBack: () -> Unit,
    state: ArchiveUiState,
    onResume: (String) -> Unit,
    /** Карточка партии. Записью, а не идентификатором: итог строка уже знает. */
    onOpen: (ArchiveEntry) -> Unit,
    /** Удалить насовсем. Спрашивается до того, как сюда дойдёт ([DeleteQuestion]). */
    onDelete: (ArchiveEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val words = archiveWords()

    // Вид не переживает уход с экрана — намеренно, как и в клубе: правка кончается вместе
    // с делом, ради которого её открыли.
    var editing by remember { mutableStateOf(false) }
    // Какую партию спрашивают удалить. Ключей у `remember` тут нет: вопрос живёт ровно
    // столько, сколько открыт, и закрывается через `asking = null`, унося состояние с собой.
    var asking by remember { mutableStateOf<ArchiveEntry?>(null) }

    val bottom = bottomInsets()
    // Поле снизу не кладётся на колонку: оно обрезало бы список так же, как отступ окна.
    // Снаружи — только полоса кнопок, если режим кнопочный ([[the-system-bars#A list runs under the gesture indicator and stops above three buttons]]).
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 24.dp)
            .padding(bottom = bottom.outer),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackArrow(onClick = onBack, modifier = Modifier.padding(end = 8.dp))
            Text(
                text = words.title,
                style = MafiaType.cue,
                color = LocalMafiaColors.current.text,
                modifier = Modifier.weight(1f),
            )
            // Править нечего, пока нечего и удалять: у архива из одних нечитаемых записей
            // переключатель был бы дверью в комнату без единой кнопки.
            if (state.evenings.any { evening -> evening.games.any { it.deletable } }) {
                ListModeButton(editing = editing, onClick = { editing = !editing })
            }
        }

        // Счётчик появляется, только когда есть что считать: «0 партий» над словами
        // «партий пока нет» — это одно и то же, сказанное дважды.
        if (state.total > 0) {
            SectionTitle(text = archiveCount(state.total, state.unreadable, words), top = 4.dp, bottom = 0.dp)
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
                Text(text = words.emptyTitle, style = MafiaType.body, color = LocalMafiaColors.current.text)
                Text(
                    text = words.emptyHint,
                    style = MafiaType.micro,
                    color = LocalMafiaColors.current.textDim,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.padding(top = 8.dp),
            // Внутрь списка: поле экрана снизу и жестовый индикатор, под который строки уходят.
            contentPadding = PaddingValues(bottom = 24.dp + bottom.underBar),
        ) {
            state.evenings.forEach { evening ->
                item(key = "evening ${evening.date}") {
                    SectionTitle(text = eveningHeading(evening.date, state.today, evening.games.size, words))
                }

                itemsIndexed(evening.games, key = { _, it -> it.id }) { index, entry ->
                    ArchiveGameRow(
                        entry = entry,
                        zone = state.zone,
                        editing = editing,
                        words = words,
                        onResume = { onResume(entry.id) },
                        onOpen = { onOpen(entry) },
                        onAskDelete = { asking = entry },
                    )
                    if (index < evening.games.lastIndex) {
                        HorizontalDivider(color = LocalMafiaColors.current.hairline)
                    }
                
                }
            }
        }
    }

    asking?.let { entry ->
        DeleteQuestion(
            entry = entry,
            zone = state.zone,
            words = words,
            onConfirm = {
                onDelete(entry)
                asking = null
            },
            onDismiss = { asking = null },
        )
    }
}

/**
 * Вопрос перед необратимым действием.
 *
 * Слова живут в [deleteTitle] и [deleteBody], а не в разметке: у незакрытой партии вопрос
 * другой, и проверять это на снимке экрана значило бы не проверять вовсе.
 *
 * «Отмена» осталась текстовой — отмена в диалоге единственное место, где текстовый стиль
 * законен ([[buttons-and-shapes#At most one filled button on a screen]]). Главное действие названо глаголом, а не «Да»: «Да» верно
 * в любом диалоге и потому не говорит, на что соглашаются.
 */
@Composable
private fun DeleteQuestion(
    entry: ArchiveEntry,
    zone: ZoneId,
    words: ArchiveWords,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(deleteTitle(entry, words)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                deleteBody(entry, zone, words, factionWords()).forEach { line ->
                    Text(text = line, style = MafiaType.body, color = LocalMafiaColors.current.text)
                }
            }
        },
        confirmButton = { MafiaButton(text = words.deleteAction, onClick = onConfirm, size = MafiaButtonSize.S) },
        dismissButton = { TextButton(onClick = onDismiss) { Text(words.cancelAction) } },
    )
}

/**
 * Знак победителя в начале строки.
 *
 * **Слот занят всегда, и у партии без победителя тоже.** Прочерк держит колонку, в которую
 * выстраиваются знаки: без него ромбы и круги разъехались бы по горизонтали вслед за тем,
 * есть у партии победитель или нет, — и опора для беглого взгляда пропала бы ровно там,
 * ради чего она заводилась.
 *
 * Прочерк, а не четвёртый силуэт: алфавит фракций закрыт тремя примитивами
 * ([[signs-and-glyphs#Faction by silhouette and role by one mark]]), и знак «победителя нет»
 * в нём был бы четвёртой вещью для заучивания. Треугольник тут занят
 * нейтралом, и поставить его в смысле «никто» значило бы сказать «победил маньяк».
 *
 * **Словами победитель назван для TalkBack.** Знак экономит место на экране, а не смысл —
 * то же правило, что у знака в строке списка.
 */
@Composable
private fun WinnerMark(outcome: ArchiveOutcome, words: ArchiveWords) {
    val winner = (outcome as? ArchiveOutcome.Ended)?.ending?.winner
    val label = markLabel(outcome, words)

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
 * недоделанное: причин нечитаемости три (`ArchiveEntry.deletable`), и во всех «Удалить»
 * стёрло бы запись без возврата. Янтарь, а не красный: запись на месте, эта сборка
 * её не читает.
 *
 * **Строку ведёт фракционный знак победителя.** Это дневной экран, и цвет здесь ничего
 * не стоит: световой бюджет защищает ночь, а не архив. Три знака дают списку единственную
 * опору для беглого взгляда — вечер, где три ромба подряд, виден не читая.
 *
 * **Карточка открывается тапом по строке, а не кнопкой «Карточка».** Она есть у каждой
 * читаемой партии, то есть у всех строк архива сразу; слово, повторённое вдоль всего списка,
 * перестаёт называть ([[signs-and-glyphs#Words name an action and a sign repeats it]]).
 * «Продолжить» осталось словом, и держится это не на удаче: продолжают последнюю
 * незакрытую партию, и `ArchiveEntry.resumable` помечает ровно одну строку на весь список. Действие тут называют, а не повторяют.
 */
@Composable
private fun ArchiveGameRow(
    entry: ArchiveEntry,
    zone: ZoneId,
    editing: Boolean,
    words: ArchiveWords,
    onResume: () -> Unit,
    onOpen: () -> Unit,
    onAskDelete: () -> Unit,
) {
    val unreadable = entry.outcome as? ArchiveOutcome.Unreadable

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(
                if (entry.openable) {
                    Modifier.clickable(onClick = onOpen, onClickLabel = words.openCardLabel)
                } else {
                    Modifier
                },
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WinnerMark(entry.outcome, words)

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = gameLine(entry, zone, words, factionWords()),
                style = MafiaType.body,
                color = if (unreadable != null) LocalMafiaColors.current.textDim else LocalMafiaColors.current.text,
            )
            Text(
                text = outcomeLine(entry.outcome, words),
                style = MafiaType.micro,
                color = if (unreadable != null) LocalMafiaColors.current.warn else LocalMafiaColors.current.textDim,
            )
            unreadable?.let {
                Text(text = unreadableHint(it, words), style = MafiaType.micro, color = LocalMafiaColors.current.textDim)
            }
        }

        // Брошенная партия несёт одну дверь, последняя незакрытая — обе. Разбор открывается
        // тапом по строке у всех читаемых одинаково, а «Продолжить» стоит словом: второй
        // такой строки в списке нет по построению, а не по стечению обстоятельств.
        //
        // В правке на этом месте стоит «Удалить» — и у нечитаемой строки не стоит ничего.
        // Запись на месте, эта сборка её не читает, а «Удалить» стёрло бы её без возврата
        // (`ArchiveEntry.deletable`).
        when {
            editing && entry.deletable ->
                MafiaOutlinedButton(text = words.deleteAction, onClick = onAskDelete, size = MafiaButtonSize.S)

            !editing && entry.resumable ->
                MafiaOutlinedButton(text = words.resumeAction, onClick = onResume, size = MafiaButtonSize.S)
        }
    }
}
