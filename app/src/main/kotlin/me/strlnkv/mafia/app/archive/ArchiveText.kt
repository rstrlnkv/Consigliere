package me.strlnkv.mafia.app.archive

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import me.strlnkv.mafia.engine.EndingCause
import me.strlnkv.mafia.app.common.factionLabel
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEnding
import me.strlnkv.mafia.engine.Phase

/**
 * Русские слова к тому, что архив знает структурой. Тот же приём, что в `night/NightText.kt`
 * и в падежах имён: движок про русский язык не знает и знать не должен — `EndingCause`
 * называет сработавшее правило, а фразу к нему подбирает экран.
 *
 * Словарь второй строки — ровно пять значений, по одному на каждый исход `WinChecker`
 * плюс «партия не кончилась». Шестого нет и не должно появиться: фраза, которой не
 * соответствует ни одно правило, — это факт, выдуманный приложением.
 */

private val russian: Locale = Locale.Builder().setLanguage("ru").build()

/** Вторая строка партии: почему она кончилась — или почему её строка не открывается. */
fun outcomeLine(outcome: ArchiveOutcome): String = when (outcome) {
    is ArchiveOutcome.Ended -> causeLine(outcome.ending)
    is ArchiveOutcome.Interrupted -> "прервана ${phasePhrase(outcome.at)}"
    is ArchiveOutcome.Unreadable ->
        if (outcome.recordedByNewerBuild) "записана более новой версией приложения"
        else "запись не читается"
}

/**
 * Что делать с нечитаемой строкой — и это подсказка, а не кнопка. Удалять здесь нечего:
 * данные целы, испорчено только чтение, и «Удалить» уничтожило бы восстановимое.
 */
fun unreadableHint(outcome: ArchiveOutcome.Unreadable): String =
    if (outcome.recordedByNewerBuild) "обнови приложение — она откроется, данные целы"
    else "данные на месте, разобрать их эта сборка не смогла"

/**
 * Заголовок вопроса перед удалением.
 *
 * **Незакрытая партия названа незакрытой, и это не педантизм.** «Продолжить» помечает ровно
 * одну строку на весь архив, и это та самая партия, за которую ведущий сядет обратно после
 * перерыва. Вопрос «удалить партию?» на ней сказал бы правду и умолчал о последствии:
 * согласившийся получил бы не минус строку в списке, а конец идущей игры.
 */
fun deleteTitle(entry: ArchiveEntry): String =
    if (entry.resumable) "Удалить незакрытую партию?" else "Удалить партию?"

/**
 * Что стоит под заголовком: сперва какая это партия, потом чем за неё заплатят.
 *
 * Первой строкой — те же слова, которыми партия названа в списке. Ведущий позвал вопрос
 * из строки и должен узнать в вопросе её, а не сверять время по памяти.
 *
 * Статистика названа вместе с архивом: партия уходит из неё тоже, а узнать об этом
 * из слова «удалить» неоткуда.
 */
fun deleteBody(entry: ArchiveEntry, zone: ZoneId): List<String> = buildList {
    add("${gameLine(entry, zone)} · ${outcomeLine(entry.outcome)}")
    if (entry.resumable) {
        add("Она не доиграна, и это её предлагает «Продолжить». После удаления доигрывать будет нечего.")
    }
    add("Партия исчезнет из архива и из статистики. Отменить это нельзя.")
}

/**
 * `TABLE_CLEARED` говорит **«мафии не осталось»**, а не «чёрных».
 *
 * Строка про конкретную партию, а не про имя группы на игровом экране, и §8 запрещает
 * называть цвет там, где приложение сообщает факт: у одного факта одно имя, и ведущий
 * не должен держать «Мафии нет» в мастере и «чёрные» в архиве. Довод сильнее ещё и
 * арифметикой: цветовой словарь не покрывает область — у нейтрала цвета нет вовсе,
 * и `LAST_NEUTRAL` рядом уже говорит выводом.
 */
private fun causeLine(ending: GameEnding): String = when (ending.cause) {
    EndingCause.PARITY -> "паритет ${phasePhrase(ending.at)}"
    EndingCause.TABLE_CLEARED -> "мафии не осталось"
    EndingCause.LAST_NEUTRAL -> "остался последним"
    EndingCause.NO_ONE_ALIVE -> "живых не осталось"
}

/**
 * Первая строка: кто победил, когда началась и сколько играло.
 *
 * **Победитель назван одним словом, а не фразой** — и прежний довод против слова этим
 * не отменяется, а уточняется. Довод был такой: «победила мафия», повторённое вдоль всего
 * архива, читать приходится, а три ромба подряд видны не читая. Он верен ровно про фразу:
 * длинная, она становится текстурой и съедает начало строки, где стоит время.
 *
 * Одно слово ведёт себя иначе. «Чёрные» стоит первым, выравнивается в столбец и читается
 * тем же беглым взглядом, что и знак, — а знак остаётся на месте и по-прежнему держит
 * опору для взгляда. Слово нужно там, где знака мало: у нечитаемой записи знака нет вовсе,
 * а у ничьей он молчит.
 */
fun gameLine(entry: ArchiveEntry, zone: ZoneId): String {
    // Победитель есть только у доигранной партии: у прерванной его нет вовсе,
    // у ничьей — нет ни у кого, а нечитаемую разбирать нечем.
    val winner = (entry.outcome as? ArchiveOutcome.Ended)?.ending?.winner?.let { factionLabel(it) }
    val tail = "${timeText(entry.startedAt, zone)} · ${playersText(entry.playerCount)}"
    return if (winner == null) tail else "$winner · $tail"
}

/**
 * Кто победил, словами. Подпись фракционного знака в строке архива и строка карточки партии.
 *
 * Незакрытая партия победителя не имеет вовсе — ради неё архив и затевался; `null` здесь
 * значит ничью: живых не осталось, партия сыграна, победы нет ни у кого.
 */
fun winnerText(winner: Faction?): String = when (winner) {
    Faction.RED -> "победил город"
    Faction.BLACK -> "победила мафия"
    Faction.NEUTRAL -> "победил нейтрал"
    null -> "ничья"
}

/**
 * Подпись фракционного знака в строке — та самая, которую прочитает TalkBack.
 *
 * У партии без победителя знака нет, а подпись есть: строка, у которой слот знака молчит,
 * прочиталась бы вслух так, будто про её исход неизвестно ничего. Слова здесь короткие
 * и про строку целиком — подробности живут во второй строке, и повторять их знаку незачем.
 */
fun markLabel(outcome: ArchiveOutcome): String = when (outcome) {
    is ArchiveOutcome.Ended -> winnerText(outcome.ending.winner)
    is ArchiveOutcome.Interrupted -> "не доиграна"
    is ArchiveOutcome.Unreadable -> "не открывается"
}

fun playersText(count: Int): String = "$count ${plural(count, "игрок", "игрока", "игроков")}"

fun timeText(startedAt: Long, zone: ZoneId): String =
    TIME.format(Instant.ofEpochMilli(startedAt).atZone(zone))

/**
 * Счётчик наверху. Нечитаемые названы прямо в нём: если их тихо не считать, счётчик скажет
 * 31, а видно будет 30, и никто не узнает, куда делась партия.
 */
fun archiveCount(total: Int, unreadable: Int): String {
    val games = "$total ${plural(total, "партия", "партии", "партий")}"
    return when {
        unreadable == 0 -> games
        unreadable == 1 -> "$games · одна не читается"
        else -> "$games · $unreadable не читаются"
    }
}

/**
 * Счётчики карточки партии — отдельной строкой, а не в одной с причиной конца.
 *
 * Причина и числа отвечают на разные вопросы, и склеенные в одну строку числа теснят
 * именно причину: дизайн-сессия уже поймала карточку, где «ночь 4» вытеснила «паритет
 * на четвёртой ночи».
 */
fun cardCounters(seats: Int, nights: Int, events: Int): String = listOf(
    "$seats ${plural(seats, "место", "места", "мест")}",
    "$nights ${plural(nights, "ночь", "ночи", "ночей")}",
    "$events ${plural(events, "событие", "события", "событий")}",
).joinToString(" · ")

/** «3 голоса» — в круге голосования и в отказе города голосовать. */
fun votesText(count: Int): String = "$count ${plural(count, "голос", "голоса", "голосов")}"

/**
 * Заголовок вечера в списке: когда это было и сколько партий тогда сыграли.
 *
 * Число стоит здесь, а не в строке партии, потому что вечер — та единица, которой ведущий
 * помнит свою историю: мафию играют вечерами по три-четыре партии, и «31 партия» в шапке
 * на этот вопрос не отвечает.
 */
fun eveningHeading(date: LocalDate, today: LocalDate, games: Int): String =
    "${eveningTitle(date, today)} · $games ${plural(games, "партия", "партии", "партий")}"

/** Сам заголовок без счёта. [today] — вечер, идущий прямо сейчас, а не календарное «сегодня». */
fun eveningTitle(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Сегодня"
    today.minusDays(1) -> "Вчера"
    else -> if (date.year == today.year) DAY.format(date) else DAY_WITH_YEAR.format(date)
}

/**
 * Где партия стояла: «на четвёртой ночи», «во второй день».
 *
 * День и голосование называются одинаково: голосование — часть дня, и отдельная фраза
 * про него в однострочной подписи ничего не уточнила бы.
 */
private fun phasePhrase(phase: Phase): String = when (phase) {
    Phase.Setup -> "до раздачи"
    Phase.RoleAssignment -> "на раздаче"
    is Phase.Night -> "на ${nightOrdinal(phase.n)} ночи"
    is Phase.Day -> dayPhrase(phase.n)
    is Phase.Vote -> dayPhrase(phase.n)
    Phase.Finished -> "в конце партии"
}

/** «во второй день», но «в первый»: «в» перед словом на «в» с согласной становится «во». */
private fun dayPhrase(n: Int): String = "${if (n == 2) "во" else "в"} ${dayOrdinal(n)} день"

private fun nightOrdinal(n: Int): String = FEMININE.getOrElse(n - 1) { "$n-й" }

private fun dayOrdinal(n: Int): String = MASCULINE.getOrElse(n - 1) { "$n-й" }

/** Порядковые женского рода в предложном: «на четвёртой ночи». */
private val FEMININE = listOf(
    "первой", "второй", "третьей", "четвёртой", "пятой",
    "шестой", "седьмой", "восьмой", "девятой", "десятой",
)

/** Порядковые мужского рода в винительном: «во второй день». */
private val MASCULINE = listOf(
    "первый", "второй", "третий", "четвёртый", "пятый",
    "шестой", "седьмой", "восьмой", "девятый", "десятый",
)

private val TIME = DateTimeFormatter.ofPattern("HH:mm", russian)
private val DAY = DateTimeFormatter.ofPattern("d MMMM", russian)
private val DAY_WITH_YEAR = DateTimeFormatter.ofPattern("d MMMM yyyy", russian)

/**
 * 1 партия, 2 партии, 5 партий — включая одиннадцать-четырнадцать, которые всегда «партий».
 *
 * Не `private`: тем же правилом склоняет числа экран статистики. Второй экземпляр этих
 * восьми строк разошёлся бы с этим на первом же исправлении и разошёлся бы молча —
 * правило русских числительных не то, что стоит держать в двух местах.
 */
internal fun plural(n: Int, one: String, few: String, many: String): String {
    if (n % 100 in 11..14) return many
    return when (n % 10) {
        1 -> one
        2, 3, 4 -> few
        else -> many
    }
}
