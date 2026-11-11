package me.strlnkv.mafia.app.stats

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.archive.eveningTitle
import me.strlnkv.mafia.app.common.countingResources
import me.strlnkv.mafia.app.common.resourceLocale

/**
 * Русские слова к тому, что [StatsTally] знает числами. Тот же приём, что в `ArchiveText`
 * и `NightText`: считающий код про язык не знает и знать не должен.
 *
 * The calendar caption ([eveningTitle], imported below) is borrowed from `ArchiveText.kt`
 * whole rather than rewritten here: the rule is one per app, and a second copy of it would
 * drift from the first silently. Numeral agreement is not borrowed from there — it reads
 * the platform's own `<plurals>` resources directly through [StatsWords], the same way
 * `archive/ArchiveWords.kt` and `club/ClubText.kt` each resolve their own.
 */

/**
 * Words [statsScope]/[lastCalledText]/[lastCalledLine] need but have no `Context` to resolve —
 * Task 19, Stage 3: resolved once by the composable caller ([statsWords]) and handed down, the
 * same shape `MainViewModel.unreadable` already draws for a caller with no scope of its own.
 *
 * [gameCount] reads the platform's own `<plurals>` resource — `Resources.getQuantityString` on
 * the resources of [locale]'s own pack, so the rule that picks the form is the rule of the
 * language the phrase is written in; it carries the count itself, with `%d`.
 * [guestOnlyVerb]/[unfinishedVerb]/[unreadableVerb]
 * read a `<plurals>` too, but carry no count at all — the verb each picks between agrees with
 * the numeral but never names it, the same shape `club/ClubText.kt`'s `playedWord` already
 * draws — so [count] still glues the digit (or [one]) on in front by hand.
 */
data class StatsWords(
    /**
     * The language every field below is written in — the pack's own, from
     * `common/ResourceLanguage.kt`'s `resourceLocale()`, never the phone's. Carried for the
     * same reason `archive/ArchiveWords.kt` carries one: [lastCalledText] hands it to the
     * calendar caption it borrows, and a date in a language no word beside it is written in is
     * the defect this field closes.
     */
    val locale: Locale,
    /** "in count: %1$s of %2$d" — %1$s is [gameCount]'s own resolved "count + word" phrase. */
    val countedTemplate: String,
    /** "4 games" — the whole "count + word" phrase, one `<plurals>` resource with `%d`. */
    val gameCount: (Int) -> String,
    /** «одна» — the count()==1 case names the unit by word, not by digit (see [count]). */
    val one: String,
    val guestOnlyVerb: (Int) -> String,
    val unfinishedVerb: (Int) -> String,
    val unreadableVerb: (Int) -> String,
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
fun statsWords(): StatsWords {
    // Resources.getQuantityString needs a Context the plain functions in StatsWords do not
    // have; grabbed once here and closed over, the same shape club/ClubText.kt's clubWords()
    // and archive/ArchiveWords.kt's archiveWords() already draw (Task 19, Stage 4, part A).
    // `countingResources()`, not `LocalContext.current.resources`: `getQuantityText` picks
    // the `<item quantity="…">` by the configuration's own locale, which on a phone matching
    // neither pack is a language none of these words is written in (common/ResourceLanguage.kt).
    val resources = countingResources()
    return StatsWords(
        locale = resourceLocale(),
        countedTemplate = stringResource(R.string.stats_counted_template),
        gameCount = { n -> resources.getQuantityString(R.plurals.stats_game_count, n, n) },
        one = stringResource(R.string.stats_one),
        guestOnlyVerb = { n -> resources.getQuantityString(R.plurals.stats_guest_only, n) },
        unfinishedVerb = { n -> resources.getQuantityString(R.plurals.stats_unfinished, n) },
        unreadableVerb = { n -> resources.getQuantityString(R.plurals.stats_unreadable, n) },
        never = stringResource(R.string.stats_never),
        lastCalledPrefix = stringResource(R.string.stats_last_called_prefix),
        today = stringResource(R.string.archive_today_mid_sentence),
        yesterday = stringResource(R.string.archive_yesterday_mid_sentence),
    )
}

/**
 * Счётчик наверху: сколько партий пошло в счёт и куда делись остальные.
 *
 * Причины названы поимённо, а не свёрнуты в одно число. Тихо не считать незакрытые и
 * нечитаемые значит показать «в счёт: 4 из 14» без единого слова о том, что стало с
 * десятью, — и ведущий будет думать, что приложение потеряло его партии.
 *
 * The predicate agrees with the count through the same `<plurals>` resource as everything
 * else ([StatsWords]'s [guestOnlyVerb]/[unfinishedVerb]/[unreadableVerb]), not through
 * "one or all the rest": the twenty-first unfinished game is still one game, and treating
 * 21 as "many" would break exactly when the archive grows to its ordinary size. For the
 * owner's own archive unfinished games are the majority, so this is not an edge — it is
 * the working number.
 */
fun statsScope(
    counted: Int,
    total: Int,
    unfinished: Int,
    unreadable: Int,
    guestOnly: Int = 0,
    words: StatsWords,
): String = buildList {
    add(words.countedTemplate.format(words.gameCount(counted), total))
    // Гостевая партия — закрытая и читаемая, но приписать её в клубе некому. Молчать
    // о ней нельзя по той же причине, по какой не молчат о незакрытой: без этого слова
    // «в счёт: 2 партии из 3» выглядит потерей.
    if (guestOnly > 0) add(count(guestOnly, words.guestOnlyVerb, words.one))
    if (unfinished > 0) add(count(unfinished, words.unfinishedVerb, words.one))
    if (unreadable > 0) add(count(unreadable, words.unreadableVerb, words.one))
}.joinToString(" · ")

/**
 * «Одна не закрыта», «2 не закрыты», «21 не закрыта». Единица названа словом, а не цифрой:
 * «1 не закрыта» рядом с «в счёт: 3 партии» читается как обрывок таблицы, а не как фраза.
 * Дальше первой единицы число уже несёт смысл само, и цифра честнее слова.
 */
private fun count(n: Int, verb: (Int) -> String, oneWord: String): String {
    val word = verb(n)
    return if (n == 1) "$oneWord $word" else "$n $word"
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
    return eveningTitle(date, today, words.today, words.yesterday, words.locale)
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
 * Тире держит пропуск сказуемого — третий из четырёх законных случаев ([[how-the-words-are-chosen#Where a dash is lawful]]).
 */
fun lastCalledLine(at: Long?, zone: ZoneId, today: LocalDate, words: StatsWords): String =
    words.lastCalledPrefix + lastCalledText(at, zone, today, words)
