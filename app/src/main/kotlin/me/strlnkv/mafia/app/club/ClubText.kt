package me.strlnkv.mafia.app.club

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.countingResources
import me.strlnkv.mafia.app.stats.PlayerStats
import me.strlnkv.mafia.app.common.percentText
import me.strlnkv.mafia.data.Gender

/**
 * Words to what the club knows by numbers. The same trick as `ArchiveText` and `StatsText`:
 * the counting code knows nothing of language and should not.
 *
 * The percent formatting is borrowed from there whole, not rewritten here: the rule is one
 * per app, and a second copy of it would drift from the first silently.
 */

/**
 * Words [clubCount]/[clubRecord]/[clubDeleteWarning] need but have no `Context` to resolve —
 * resolved once by the composable caller ([clubWords]) and handed down, the same shape
 * `StatsWords`/`MainViewModel.unreadable` already draw for a caller with no scope of its own.
 *
 * [personCount]/[gameCount]/[playedWord] read the platform's own `<plurals>` resource —
 * `Resources.getQuantityString` — so the device's own plural rule picks the form. [personCount]
 * and [gameCount] carry the count themselves, with `%d`:
 * one resolved phrase, not a number glued to a word by `+`. [playedWord] carries no count at
 * all — the verb it picks between agrees with the numeral but never names it. Each is a plain
 * function of the count rather than a fixed `String`, because the count is only known when
 * [clubCount]/[clubRecord]/[clubDeleteWarning] are called, not when [clubWords] resolves it.
 */
data class ClubWords(
    /** "14 people" — the whole "count + word" phrase, one `<plurals>` resource with `%d`. */
    val personCount: (Int) -> String,
    /** "18 games" — the same shape, read by both [clubRecord] and [clubDeleteWarning]. */
    val gameCount: (Int) -> String,
    /** "No games played: nothing to lose" — the games == 0 case of [clubDeleteWarning]. */
    val noGames: String,
    /** "Played" — the verb [clubDeleteWarning] agrees with the numeral. */
    val playedWord: (Int) -> String,
    /** What the statistics lose — the clause [clubDeleteWarning] agrees with the person's gender. */
    val statsWillGo: GenderedPhrase,
)

@Composable
fun clubWords(): ClubWords {
    // Resources.getQuantityString needs a Context the plain functions in ClubWords do not
    // have; grabbed once here and closed over, rather than reached for anew on every call.
    // `countingResources()`, not `LocalContext.current.resources`: `getQuantityText` picks
    // the `<item quantity="…">` by the configuration's own locale, which on a phone matching
    // neither pack is a language none of these words is written in (common/ResourceLanguage.kt).
    val resources = countingResources()
    return ClubWords(
        personCount = { n -> resources.getQuantityString(R.plurals.club_person_count, n, n) },
        gameCount = { n -> resources.getQuantityString(R.plurals.club_game_count, n, n) },
        noGames = stringResource(R.string.club_delete_no_games),
        playedWord = { n -> resources.getQuantityString(R.plurals.club_played, n) },
        statsWillGo = GenderedPhrase(
            stringResource(R.string.club_stats_will_go_m),
            stringResource(R.string.club_stats_will_go_f),
            stringResource(R.string.club_stats_will_go_genderless),
        ),
    )
}

/** «14 человек» — сколько людей в клубе. Стоит в шапке экрана и в подписи секции. */
fun clubCount(people: Int, words: ClubWords): String = words.personCount(people)

/**
 * Вторая строка строки клуба: сколько человек сыграл и сколько из этого выиграл.
 *
 * **Строка моноширинная, и в ней только числа** (макет §02). Числа партий выстраиваются
 * в колонку вдоль списка, и клуб читается таблицей, не читаясь словами; всё, что про
 * человека, а не про его счёт, — имя за столом, отставка — стоит строкой выше и туда
 * не лезет.
 *
 * У игрока без единой партии процента нет вовсе, и прочерк на его месте здесь не нужен:
 * в таблице статистики прочерк держит колонку, а тут держать нечего. «0 партий» — это
 * не ноль процентов, это отсутствие партий, и сказано ровно оно.
 */
fun clubRecord(games: Int, winRate: Double?, words: ClubWords): String {
    val played = words.gameCount(games)
    return if (games == 0) played else "$played · ${percentText(winRate)}"
}

/** То же по строке свода. `null` — клуб ещё не считали: молчание вместо выдуманного нуля. */
fun clubRecord(stats: PlayerStats?, words: ClubWords): String? = stats?.let { clubRecord(it.games, it.winRate, words) }

/**
 * Что теряет ведущий, удаляя игрока, — **числом, а не предупреждением вообще**.
 *
 * «Точно удалить?» не отвечает ни на один вопрос: у человека без единой партии терять
 * нечего, у человека с восемнадцатью — пропадает восемнадцать строк истории. Диалог
 * говорит ровно то, что случится, и разное в трёх случаях.
 *
 * - **Партии есть.** «Сыграно 18 партий, статистика по нему пропадёт» — партии в архиве
 *   остаются, но свод считает по клубу, и человека, которого в клубе нет, в таблице
 *   не будет.
 * - **Партий нет.** «Статистика пропадёт» здесь — неправда, и вторая фраза другая:
 *   терять нечего, и сказано именно это. Тревожить ведущего словами про потерю там,
 *   где потери нет, — способ научить его не читать диалоги.
 * - **Числа нет** ([games] `null`, клуб прочитан, а архив ещё не свёрнут). Тогда молчание:
 *   диалог, который в этом месте выдумает ноль, соврёт в самую опасную сторону — скажет
 *   «терять нечего» человеку с восемнадцатью партиями.
 *
 * Число берётся из свода статистики — того же, что стоит второй строкой в строке клуба.
 * Второй счётчик разошёлся бы с первым молча.
 *
 * Род согласуется, а не угадывается: «статистика по нему» на женском имени — тот же класс
 * ошибки, что «Лена изгнан» (см. [GenderedPhrase]). У игрока без спрошенного рода фраза
 * строится по-другому и рода не называет вовсе.
 */
fun clubDeleteWarning(games: Int?, gender: Gender?, words: ClubWords): String? = when {
    games == null -> null
    games == 0 -> words.noGames
    else -> "${words.playedWord(games)} ${words.gameCount(games)}, " + words.statsWillGo.forGender(gender)
}
