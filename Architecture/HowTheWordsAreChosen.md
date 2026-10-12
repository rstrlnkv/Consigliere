# How the words are chosen

Where a string is kept is `ARCHITECTURE.md § Visible text and its language`. This page is
about what a string may say and how it is built. Every rule below spares the host a
translation: from a number to a person, from a colour to a verdict, from one name of a thing
to another.

## A name stands where a seat number would

A seat number is a coordinate the grid already gives by position. A line that names a seat
makes the host turn the number back into a person, and the person is the answer. So a line
names the player, and the number stands only where there is no name to give (an empty chair)
or where the seat itself is the subject: seating, an error that identifies a seat. A name is
not said twice by adding its number after it.

`SeatNames` is the one place a screen asks. It hands over the second, accusative form ready
made: `ClubPlayer.accusative` for a club player, the rule in `Accusative.kt` for a guest. For a
nickname `SeatNames.accusative` returns `null`, because a nickname has no second form, and the
caller words the sentence around the gap (see the section on rewriting a phrase below). Held
by `SeatNameTest.kt`, `NicknameTest.kt` and `NightSummaryTest.kt`.

## Where a dash is lawful

A long dash is not a universal joint. It is lawful in four cases: a definition ("this is
that"), a contrast, an omitted predicate, and a consequence. Anywhere else a full stop, a
comma or a colon is more exact.

`DashBudgetTest.kt` holds a ceiling and not a list. Joints arrive one at a time and each looks
harmless, which is how a tree collects dozens of them; with a ceiling, the next one has to
raise the number in that test and name which of the four cases makes it lawful. The number is
not repeated here, because the test is where it is read.

## A caption does not retell its screen

The header has already said which night or which day it is, so a caption carries no night or
day number, and two undo buttons are told apart by the event each takes back. Captions on game
screens stay within two words, because they are read with peripheral vision while the host
looks at the table.

`ButtonLabelTest.kt` holds this for the calls that make buttons. `MainMenuFitTest.kt` holds it
for the cells of the main menu, which are not buttons and would otherwise slip out from under
the rule without anyone deciding that they should.

## One person is addressed, informally

The application speaks to one person whom it knows, in the informal singular (in Russian,
the form «ты»). A mix of the two forms of address cannot be seen one string at a time, which
is why `AddressTest.kt` reads every Russian string at once. It reads them through
`AppStrings.kt` in the test sources, which gathers the Kotlin literals of `:app` and the whole
`values-ru/` pack, where the visible strings live.

The role briefing on the deal card (`roleBriefing` in `AbilityText.kt`) is in the second person
in every line, because its reader is the player who holds the role. The night screens speak of
the holder in the third person, because their reader is the host.

## A phrase that needs data the application may lack is rewritten

A Russian past-tense verb needs a gender and a governed name needs a case, and the application
may have neither. Gender is `Gender?`, `null` for a guest and for a player entered before the
field existed, and a nickname has no second form. Gender is asked when a player is added and
never guessed from the name.

So the sentence gives way, not the word. Either the verb agrees with a subject that is always
known ("the city lost ...", singular, so it changes with neither the number of the dead nor
their gender), or a verbal noun or a nominal construction takes its place: "Sheriff, check
— Gleb"; "out of the game" for "dead"; "shot: Mafia" for a cause of death. Where the gender is
known a gendered form is used (the headline of a night with one death agrees with the dead
player), and the genderless form is the one that must always exist. A masculine form "just in
case" and a bracketed ending are both refused, because each tells a woman at the table that
the application did not think of her.

`GenderedPhrase` in `Gendered.kt` carries the genderless form as a field of its type, so
forgetting to write it does not compile. Held by `NightGenderTest.kt`, `NightAloudTest.kt` and
`NightBoardTest.kt`.

## The name of a role agrees with the player

A role name that is an adjective by nature agrees with the person who holds it, not with
itself. The second form is `Role.nameFeminine`: the catalogue carries it, and the role editor
takes it for the host's own roles. It is a field of the role and not a list of declinable
words kept on a screen, so a role the host invents gets the same treatment as one that ships.
A role without that form never changes.

This is where the gender of a dead player shows in the death line of the breakdown, below the
divider: on the role, not in a verb. Held by `MaskedCheckTest.kt` and `NightGenderTest.kt`.

## One fact has one name, and a verdict is not a colour

What a check says of a player is a verdict: "Mafia", "No mafia", "Neutral". It is never a
colour in the words of a verdict. The host must not translate a colour while the table watches, and the colour
vocabulary does not cover the domain anyway, since a neutral has no colour to translate.

The same words stand wherever the application states that fact about a person: the answer on
the night step, the board, the breakdown (and through its sections the game card), the role
list and the know-line of the role briefing. They all ask `factionVerdict` in
`FactionText.kt`, the night screens through `checkVerdict`; the briefing's line about what a
check asks for takes `FactionWords.verdictMidBlack`, the same verdict set for the middle of a
sentence, directly. The host learns a vocabulary once, and must not reconcile two
names of one thing at one in the morning. Held by `FactionWordTest.kt`: the answer slot, the
breakdown and the game card speak with one dictionary, and no string of the Russian pack names a
player's faction by colour in the masculine singular. Nothing holds the English pack, and the
check lists only the masculine singular forms, so the plural names of groups ("Чёрные",
"Красные") pass it.

The vote's seat card is outside that list: beside the role name it prints the faction through
`voteFactionWord` and the vote's own strings, as the name of a group.

The archive's ending line does not ask that dictionary. It states how one game ended, and has
a key for each cause (`archive/ArchiveText.kt`): "no mafia left", not "the blacks", because a
neutral has no colour to name.

The boundary is between a verdict about a person, which is never a colour, and the name of a
group, which stays: `factionLabel` classifies, `factionActorNoun` names the group that wakes,
and the first line of an archive row names the winner of one game as that group through
`factionLabel` (`archive/ArchiveText.kt`).

## A word two screens say is written once

A word that two screens in different packages ask for lives in `common`, under a resource key
named for the vocabulary and not for either screen (the `ability_` and `common_faction_` keys
of `app/src/main/res/values/strings.xml`), and it reaches each screen through one words type,
`AbilityWords` or `FactionWords`. A literal kept in each screen has nothing to hold the copies
together; one key does. The standing exception is the faction's name: the role list takes it
from the `common_faction_label_mid_` keys, the vote from its own `vote_faction_` keys, with the
same values in both and nothing that holds them together.

The vocabulary is taken from the code, not from the drawn screens: a mock-up shows one
screen's wording at one moment, and the code is where both screens meet.

## The wake signal is fixed and the question varies

The spoken line of the night has two parts under different rules. The wake signal opens a
player's eyes, and the table learns it, so it never varies. The question after it is said
while the player sits up, and one role wakes several times in an evening: a screen that offers
the same question every night makes the host play against it.

A role that has a bank of questions in `NightWords.questionBanks` varies; a role without one
is asked the plain question (`questionFor`) every night. For a role with a bank,
`nightQuestion` in `NightQuestions.kt` gives the first phrase of the bank on the first night and
a seeded choice from the bank afterwards, so undoing a night's resolution redraws the same phrase and not another.

## A collective step is signed by its faction

The engine picks a representative role for the step of a faction and does not keep it from
one night to the next (`NightStep.roleId`; the doc comment in `NightPlanner.kt` says so). A
caption taken from that role would name the don one night and the mafia the next only because
the don died.

So a collective step is signed by faction and action, with the waking seats listed under it.
The caption is not taken from the representative role. `NightPrompt.Collective` still carries
the step, and the screen reads `step.roleId` to choose the question bank, not to print a name.

The board follows the same reasoning: a collective claim names no seat, because the faction
acts and not a player, and a seat chosen from its members would be invented
(`BoardClaim.actorSeat` is `null`).
