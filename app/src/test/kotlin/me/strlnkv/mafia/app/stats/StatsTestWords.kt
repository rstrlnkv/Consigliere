package me.strlnkv.mafia.app.stats

import me.strlnkv.mafia.app.AppSourceTree

/**
 * `StatsWords`, read from `values-ru/strings.xml` by key — the shared fixture this package's
 * tests need for `StatsText.kt`, since a plain-JVM test has no `Context` to resolve
 * `statsWords()`/`Resources.getQuantityString` with. The same shape `club/ClubTestWords.kt`'s
 * `testClubWords` already draws.
 *
 * Task 19, Stage 4, part A: [gameCount] and the three verbs are each read a category at a time
 * from a `<plurals>` element ([AppSourceTree.russianPlural]) rather than as fixed strings —
 * [AppSourceTree.russianQuantity] picks the category for a given count the same way the
 * platform's own rule does.
 */
internal fun testStatsWords(): StatsWords = StatsWords(
    locale = AppSourceTree.russianLocale,
    countedTemplate = AppSourceTree.russianString("stats_counted_template"),
    gameCount = { n -> AppSourceTree.russianPlural("stats_game_count", AppSourceTree.russianQuantity(n)).format(n) },
    one = AppSourceTree.russianString("stats_one"),
    guestOnlyVerb = { n -> AppSourceTree.russianPlural("stats_guest_only", AppSourceTree.russianQuantity(n)) },
    unfinishedVerb = { n -> AppSourceTree.russianPlural("stats_unfinished", AppSourceTree.russianQuantity(n)) },
    unreadableVerb = { n -> AppSourceTree.russianPlural("stats_unreadable", AppSourceTree.russianQuantity(n)) },
    never = AppSourceTree.russianString("stats_never"),
    lastCalledPrefix = AppSourceTree.russianString("stats_last_called_prefix"),
    today = AppSourceTree.russianString("archive_today_mid_sentence"),
    yesterday = AppSourceTree.russianString("archive_yesterday_mid_sentence"),
)
