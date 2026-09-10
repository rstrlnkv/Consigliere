package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.AbilityWords

/**
 * `AbilityWords`, read from `values-ru/strings.xml` by key — the shared fixture `nightCopy`'s
 * callers in this package need, since a plain-JVM test has no `Context` to resolve
 * `abilityWords()` with (Task 19, Stage 3). One object, not one copy per test file: the same
 * shape `AppSourceTree.russianString` already draws for `AppIdentityTest`, borrowed rather
 * than written again in `FactionWordTest`, `NightLineWidthTest` and `NightViewModelTest`.
 */
internal fun testAbilityWords(): AbilityWords = AbilityWords(
    cadenceEveryNight = AppSourceTree.russianString("ability_cadence_every_night"),
    cadenceOncePerGame = AppSourceTree.russianString("ability_cadence_once_per_game"),
    briefingTonight = AppSourceTree.russianString("ability_briefing_tonight"),
    briefingExtra = AppSourceTree.russianString("ability_briefing_extra"),
    briefingKnow = AppSourceTree.russianString("ability_briefing_know"),
    sleepNoWake = AppSourceTree.russianString("ability_sleep_no_wake"),
    extraPrefix = AppSourceTree.russianString("ability_extra_prefix"),
    wakesWithFaction = AppSourceTree.russianString("ability_wakes_with_faction"),
    targetOnePlayer = AppSourceTree.russianString("ability_target_one_player"),
    protectVoteTail = AppSourceTree.russianString("ability_protect_vote_tail"),
    andConjunction = AppSourceTree.russianString("ability_and_conjunction"),
    verbAttack = AppSourceTree.russianString("ability_verb_attack"),
    verbCheck = AppSourceTree.russianString("ability_verb_check"),
    verbBlock = AppSourceTree.russianString("ability_verb_block"),
    verbProtectNight = AppSourceTree.russianString("ability_verb_protect_night"),
    verbProtectVote = AppSourceTree.russianString("ability_verb_protect_vote"),
    revealsExactRole = AppSourceTree.russianString("ability_reveals_exact_role"),
    revealsWhetherTemplate = AppSourceTree.russianString("ability_reveals_whether_template"),
    checkShowsTemplate = AppSourceTree.russianString("ability_check_shows_template"),
    survivesFirstAttack = AppSourceTree.russianString("ability_survives_first_attack"),
    immuneToBlock = AppSourceTree.russianString("ability_immune_to_block"),
    doubleVote = AppSourceTree.russianString("ability_double_vote"),
)
