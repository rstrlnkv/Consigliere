package me.strlnkv.mafia.app.club

import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.plural

/**
 * `ClubWords`, read from `values-ru/strings.xml` by key — the shared fixture this package's
 * tests need for `ClubText.kt`, since a plain-JVM test has no `Context` to resolve
 * `clubWords()`/`Resources.getQuantityString` with. One object, not one copy per test file:
 * the same shape `night/NightTestWords.kt`'s `testNightWords` already draws.
 *
 * Task 19, Stage 4, part A: [personCount]/[gameCount]/[playedWord] are each read a category
 * at a time from a `<plurals>` element ([AppSourceTree.russianPlural]) rather than as three
 * fixed strings — [ruQuantity] picks the category for a given count the same way the platform's
 * own rule does, reusing [plural] (untouched by this migration) rather than restating the CLDR
 * ru rule a second time for a test that exists to prove the resource agrees with it.
 */
internal fun testClubWords(): ClubWords = ClubWords(
    personCount = { n -> AppSourceTree.russianPlural("club_person_count", ruQuantity(n)).format(n) },
    gameCount = { n -> AppSourceTree.russianPlural("club_game_count", ruQuantity(n)).format(n) },
    noGames = AppSourceTree.russianString("club_delete_no_games"),
    playedWord = { n -> AppSourceTree.russianPlural("club_played", ruQuantity(n)) },
    statsWillGo = GenderedPhrase(
        AppSourceTree.russianString("club_stats_will_go_m"),
        AppSourceTree.russianString("club_stats_will_go_f"),
        AppSourceTree.russianString("club_stats_will_go_genderless"),
    ),
)

/** Which of a `<plurals>` element's ru categories [n] selects — [plural] returns the category name itself when
 * handed the three category names in place of the three words it usually picks between. */
private fun ruQuantity(n: Int): String = plural(n, one = "one", few = "few", many = "many")
