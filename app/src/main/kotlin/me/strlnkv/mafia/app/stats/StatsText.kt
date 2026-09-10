package me.strlnkv.mafia.app.stats

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.archive.eveningTitle
import me.strlnkv.mafia.app.common.plural

/**
 * Русские слова к тому, что [StatsTally] знает числами. Тот же приём, что в `ArchiveText`
 * и `NightText`: считающий код про язык не знает и знать не должен.
 *
 * Склонение числительных и календарные подписи берутся из `ArchiveText` целиком, а не
 * переписываются здесь: правило одно на приложение, и вторая его копия разошлась бы
 * с первой молча.
 */

/**
 * Words [statsScope]/[lastCalledText]/[lastCalledLine] need but have no `Context` to resolve —
 * Task 19, Stage 3: resolved once by the composable caller ([statsWords]) and handed down, the
 * same shape `MainViewModel.unreadable` already draws for a caller with no scope of its own.
 *
 * The numeral-agreement pairs (`gameOne`/`gameFew`/`gameMany`, and so on) are still picked
 * between by [plural] exactly as before — that mechanism is Stage 4's to change, not this
 * commit's, so only the literals it picks between moved into resources; the picking itself is
 * untouched.
 */
data class StatsWords(
    /** «в счёт: %1$d %2$s из %3$d» — %2$s is one of [gameOne]/[gameFew]/[gameMany], picked by [plural]. */
    val countedTemplate: String,
    val gameOne: String,
    val gameFew: String,
    val gameMany: String,
    /** «одна» — the count()==1 case names the unit by word, not by digit (see [count]). */
    val one: String,
    val guestOnlyOne: String,
    val guestOnlyMany: String,
    val unfinishedOne: String,
    val unfinishedMany: String,
    val unreadableOne: String,
    val unreadableMany: String,
    /** «ни разу» — [lastCalledText] with no timestamp at all. */
    val never: String,
    /** «последняя — » — the fixed lead-in [lastCalledLine] puts in front of the date. */
    val lastCalledPrefix: String,
    /**
     * The mid-sentence form `archive/ArchiveText.kt`'s `eveningTitle` needs a caller-supplied
     * pair for (Task 19, Stage 3) — borrowed back from `archive_today_mid_sentence` rather than
     * lower-cased here, since lower-casing a word is a Russian-only assumption and each language
     * carries the form its own sentence needs.
     */
    val today: String,
    val yesterday: String,
)

@Composable
fun statsWords(): StatsWords = StatsWords(
    countedTemplate = stringResource(R.string.stats_counted_template),
    gameOne = stringResource(R.string.stats_game_one),
    gameFew = stringResource(R.string.stats_game_few),
    gameMany = stringResource(R.string.stats_game_many),
    one = stringResource(R.string.stats_one),
    guestOnlyOne = stringResource(R.string.stats_guest_only_one),
    guestOnlyMany = stringResource(R.string.stats_guest_only_many),
    unfinishedOne = stringResource(R.string.stats_unfinished_one),
    unfinishedMany = stringResource(R.string.stats_unfinished_many),
    unreadableOne = stringResource(R.string.stats_unreadable_one),
    unreadableMany = stringResource(R.string.stats_unreadable_many),
    never = stringResource(R.string.stats_never),
    lastCalledPrefix = stringResource(R.string.stats_last_called_prefix),
    today = stringResource(R.string.archive_today_mid_sentence),
    yesterday = stringResource(R.string.archive_yesterday_mid_sentence),
)

/**
 * Счётчик наверху: сколько партий пошло в счёт и куда делись остальные.
 *
 * Причины названы поимённо, а не свёрнуты в одно число. Тихо не считать незакрытые и
 * нечитаемые значит показать «в счёт: 4 из 14» без единого слова о том, что стало с
 * десятью, — и ведущий будет думать, что приложение потеряло его партии.
 *
 * Сказуемое согласуется с числом через тот же [plural], что и всё остальное, а не через
 * «одна или все прочие»: двадцать первая незакрытая партия — одна партия, и «21 не закрыты»
 * сломалось бы ровно тогда, когда архив дорастает до обычного своего размера. У владельца
 * архива незакрытые партии составляют большинство, так что это не край, а рабочее число.
 */
fun statsScope(
    counted: Int,
    total: Int,
    unfinished: Int,
    unreadable: Int,
    guestOnly: Int = 0,
    words: StatsWords,
): String = buildList {
    add(words.countedTemplate.format(counted, plural(counted, words.gameOne, words.gameFew, words.gameMany), total))
    // Гостевая партия — закрытая и читаемая, но приписать её в клубе некому. Молчать
    // о ней нельзя по той же причине, по какой не молчат о незакрытой: без этого слова
    // «в счёт: 2 партии из 3» выглядит потерей.
    if (guestOnly > 0) add(count(guestOnly, words.guestOnlyOne, words.guestOnlyMany, words.one))
    if (unfinished > 0) add(count(unfinished, words.unfinishedOne, words.unfinishedMany, words.one))
    if (unreadable > 0) add(count(unreadable, words.unreadableOne, words.unreadableMany, words.one))
}.joinToString(" · ")

/**
 * «Одна не закрыта», «2 не закрыты», «21 не закрыта». Единица названа словом, а не цифрой:
 * «1 не закрыта» рядом с «в счёт: 3 партии» читается как обрывок таблицы, а не как фраза.
 * Дальше первой единицы число уже несёт смысл само, и цифра честнее слова.
 */
private fun count(n: Int, one: String, many: String, oneWord: String): String {
    val verb = plural(n, one, many, many)
    return if (n == 1) "$oneWord $verb" else "$n $verb"
}

/**
 * Когда игрока звали в последний раз. Календарной подписью — той же, что в архиве:
 * «сегодня», «вчера», «2 августа».
 *
 * `null` сюда не приходит из секции «давно не звали» — туда игрок без партий не попадает.
 * Но таблица ниже показывает весь клуб, и там это обычная строка.
 */
fun lastCalledText(at: Long?, zone: ZoneId, today: LocalDate, words: StatsWords): String {
    val millis = at ?: return words.never
    val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    return eveningTitle(date, today, words.today, words.yesterday)
}

/**
 * Частота ролей одной строкой: «Мафия 3 · Мирный 2 · Шериф 1».
 *
 * Список подрезан: строка под именем отвечает на вопрос «кем его обычно ставят», а не
 * перечисляет всё, что человеку когда-либо выпадало.
 */
fun rolesText(roles: List<RoleTally>, limit: Int = ROLES_SHOWN): String = roles
    .take(limit)
    .joinToString(" · ") { "${it.name} ${it.games}" }

/** Сколько ролей помещается во вторую строку игрока, не превращая её в список. */
private const val ROLES_SHOWN = 3

/**
 * Строка «когда звали последний раз» целиком — со словом, а не только с датой.
 *
 * Собрана здесь, а не на месте вызова: строку печатают два места, секция «давно не звали»
 * и карточка игрока, и собранная дважды она разошлась бы молча — а расходиться ей нельзя,
 * это один и тот же факт про одного и того же человека, показанный на одном экране.
 *
 * Тире держит пропуск сказуемого — третий из законных случаев §9г.
 */
fun lastCalledLine(at: Long?, zone: ZoneId, today: LocalDate, words: StatsWords): String =
    words.lastCalledPrefix + lastCalledText(at, zone, today, words)
