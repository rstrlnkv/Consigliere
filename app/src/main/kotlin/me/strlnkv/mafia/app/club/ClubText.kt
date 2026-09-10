package me.strlnkv.mafia.app.club

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.plural
import me.strlnkv.mafia.app.stats.PlayerStats
import me.strlnkv.mafia.app.common.percentText
import me.strlnkv.mafia.data.Gender

/**
 * Русские слова к тому, что клуб знает числами. Тот же приём, что в `ArchiveText`
 * и `StatsText`: считающий код про язык не знает и знать не должен.
 *
 * Склонение числительных и запись процента берутся оттуда же целиком, а не переписываются
 * здесь: правило одно на приложение, и вторая его копия разошлась бы с первой молча.
 */

/**
 * Words [clubCount]/[clubRecord]/[clubDeleteWarning] need but have no `Context` to resolve —
 * Task 19, Stage 3: resolved once by the composable caller ([clubWords]) and handed down, the
 * same shape `StatsWords`/`MainViewModel.unreadable` already draw for a caller with no scope
 * of its own.
 *
 * [personOne]/[personFew]/[personMany] and [gameOne]/[gameFew]/[gameMany] are still picked
 * between by [plural] exactly as before — a verb agreeing with a numeral, a noun agreeing
 * with the numeral, and a clause agreeing with the person in [clubDeleteWarning] stay
 * assembled with `+` exactly as they were. That assembly is Stage 4's `<plurals>` work to
 * change, not this commit's: only the literals [plural] picks between moved into resources.
 */
data class ClubWords(
    val personOne: String,
    val personFew: String,
    val personMany: String,
    val gameOne: String,
    val gameFew: String,
    val gameMany: String,
    /** «Сыгранных партий нет: терять нечего» — the games == 0 case of [clubDeleteWarning]. */
    val noGames: String,
    /** «Сыграна»/«Сыграно»/«Сыграно» — the verb [playedWord] agrees with the numeral. */
    val playedOne: String,
    val playedFew: String,
    val playedMany: String,
    /** What the statistics lose — the clause [clubDeleteWarning] agrees with the person's gender. */
    val statsWillGo: GenderedPhrase,
)

@Composable
fun clubWords(): ClubWords = ClubWords(
    personOne = stringResource(R.string.club_person_one),
    personFew = stringResource(R.string.club_person_few),
    personMany = stringResource(R.string.club_person_many),
    gameOne = stringResource(R.string.club_game_one),
    gameFew = stringResource(R.string.club_game_few),
    gameMany = stringResource(R.string.club_game_many),
    noGames = stringResource(R.string.club_delete_no_games),
    playedOne = stringResource(R.string.club_played_one),
    playedFew = stringResource(R.string.club_played_few),
    playedMany = stringResource(R.string.club_played_many),
    statsWillGo = GenderedPhrase(
        stringResource(R.string.club_stats_will_go_m),
        stringResource(R.string.club_stats_will_go_f),
        stringResource(R.string.club_stats_will_go_genderless),
    ),
)

/** «14 человек» — сколько людей в клубе. Стоит в шапке экрана и в подписи секции. */
fun clubCount(people: Int, words: ClubWords): String =
    "$people ${plural(people, words.personOne, words.personFew, words.personMany)}"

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
    val played = "$games ${plural(games, words.gameOne, words.gameFew, words.gameMany)}"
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
    else -> "${playedWord(games, words)} $games ${plural(games, words.gameOne, words.gameFew, words.gameMany)}, " +
        words.statsWillGo.forGender(gender)
}

/** «Сыграна 1 партия», «Сыграно 2 партии»: с числительным согласуется и глагол. */
private fun playedWord(games: Int, words: ClubWords): String =
    plural(games, words.playedOne, words.playedFew, words.playedMany)
