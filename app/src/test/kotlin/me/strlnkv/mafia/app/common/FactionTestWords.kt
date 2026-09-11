package me.strlnkv.mafia.app.common

import me.strlnkv.mafia.app.AppSourceTree

/**
 * `FactionWords`, read from `values-ru/strings.xml` by key — the shared fixture every package
 * that reads `factionLabel`/`factionVerdict`/`factionActorNoun` needs (Task 19, Stage 3), since
 * a plain-JVM test has no `Context` to resolve `factionWords()` with. One object, not one copy
 * per test file: the same shape `night/NightTestWords.kt`'s `testNightWords` already draws.
 */
internal fun testFactionWords(): FactionWords = FactionWords(
    labelRed = AppSourceTree.russianString("common_faction_label_red"),
    labelBlack = AppSourceTree.russianString("common_faction_label_black"),
    labelNeutral = AppSourceTree.russianString("common_faction_label_neutral"),
    labelMidRed = AppSourceTree.russianString("common_faction_label_mid_red"),
    labelMidBlack = AppSourceTree.russianString("common_faction_label_mid_black"),
    labelMidNeutral = AppSourceTree.russianString("common_faction_label_mid_neutral"),
    verdictRed = AppSourceTree.russianString("common_faction_verdict_red"),
    verdictBlack = AppSourceTree.russianString("common_faction_verdict_black"),
    verdictNeutral = AppSourceTree.russianString("common_faction_verdict_neutral"),
    verdictMidBlack = AppSourceTree.russianString("common_faction_verdict_mid_black"),
    actorRed = AppSourceTree.russianString("common_faction_actor_red"),
    actorBlack = AppSourceTree.russianString("common_faction_actor_black"),
    actorNeutral = AppSourceTree.russianString("common_faction_actor_neutral"),
)
