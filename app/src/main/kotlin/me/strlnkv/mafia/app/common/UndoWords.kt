package me.strlnkv.mafia.app.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.strlnkv.mafia.app.R

/**
 * Два слова отмены — рядом, и это главное в этом файле.
 *
 * **Разными словами, а не разным окончанием.** Раньше на круге стояло «Отменить голос»,
 * а на экране исхода — «отменить голосование»: два разных действия, различимых одним
 * суффиксом и регистром первой буквы. Боковым зрением в тёмной комнате это одна и та же
 * надпись, а действия у них противоположные по цене — снять одну руку против переиграть
 * весь день.
 *
 * Теперь общих слов ноль. Стоят они вместе намеренно: их читают рядом, и разойтись они
 * должны на глаз, а не по коду.
 *
 * Живут в общем, а не в ритме дня: «переиграть день» стоит и на мастере ночи. Пока слово
 * лежало у дня, ночь импортировала день, а день импортировал у ночи меры ленты — два экрана
 * держались кольцом ради двух слов и двух чисел.
 *
 * Resolved once by every calling composable ([undoWords]) — Task 19, Stage 3: the same trick
 * [AbilityWords]/[FactionWords] already draw.
 */
data class UndoWords(
    /** Снять одну поднятую руку. Словарь взят с листа выбора — там ведущий и «отмечает руки». */
    val vote: String,
    /** Переиграть весь день целиком. */
    val day: String,
)

@Composable
fun undoWords(): UndoWords = UndoWords(
    vote = stringResource(R.string.common_undo_vote),
    day = stringResource(R.string.common_undo_day),
)
