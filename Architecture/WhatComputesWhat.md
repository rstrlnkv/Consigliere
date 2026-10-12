# What computes what

```
seating → table composition → dealing → acquaintance night → day → night → … → end
```

Every stage lives in `engine/src/main/kotlin/me/strlnkv/mafia/engine/`:

- `engine/src/main/kotlin/me/strlnkv/mafia/engine/RosterSuggester.kt` — which roster to
  propose for N players;
- `engine/src/main/kotlin/me/strlnkv/mafia/engine/RosterValidator.kt` and
  `engine/src/main/kotlin/me/strlnkv/mafia/engine/RoleValidator.kt` — whether this roster
  and this role are playable;
- `engine/src/main/kotlin/me/strlnkv/mafia/engine/RoleDealer.kt` — the deal, or the
  host's manual entry when the cards were dealt by hand;
- `engine/src/main/kotlin/me/strlnkv/mafia/engine/NightPlanner.kt` — the waking order.
  `Role.wakeOrder` (`engine/src/main/kotlin/me/strlnkv/mafia/engine/Role.kt:111`) is read
  by the single ordering in the engine, ties broken by role id and then by ability number
  (`engine/src/main/kotlin/me/strlnkv/mafia/engine/NightPlanner.kt:52,103`);
  `NightPlanner.introOrder`
  (`engine/src/main/kotlin/me/strlnkv/mafia/engine/NightPlanner.kt:62`) is the
  acquaintance-night variant, and `allowedTargets`
  (`engine/src/main/kotlin/me/strlnkv/mafia/engine/NightPlanner.kt:169`) says what a step
  may aim at;
- `engine/src/main/kotlin/me/strlnkv/mafia/engine/NightResolver.kt` — the night pipeline:
  blocks, then checks, then protection, then shots;
- `engine/src/main/kotlin/me/strlnkv/mafia/engine/VoteResolver.kt` — the round, the
  shootout, "raise everyone", the town's refusal. Its day outcomes are `VoteEnd`
  (`engine/src/main/kotlin/me/strlnkv/mafia/engine/Vote.kt:23`);
- `engine/src/main/kotlin/me/strlnkv/mafia/engine/WinChecker.kt` — the endings
  `PARITY`, `TABLE_CLEARED`, `LAST_NEUTRAL`, `NO_ONE_ALIVE`, declared in
  `engine/src/main/kotlin/me/strlnkv/mafia/engine/GameEnding.kt:25-34`.

The pipeline order is read out of the engine rather than restated in the interface: the
board shows the stages `NightResolver` computes, in the order it computes them.

## The role catalogue

The built-in roles' ids are already English, and how many there are is:

```bash
command grep -cE 'val [A-Z_]+ = RoleId\(' \
  engine/src/main/kotlin/me/strlnkv/mafia/engine/RoleCatalog.kt
```

`RoleCatalog` refuses construction when one id appears twice, and it tracks `overridden`
— built-in roles the host has edited, which stay built-in and carry the host's fields.
How many built-in roles the suggester reaches:

```bash
command grep -oE 'BuiltInRoles\.[A-Z_]+' \
  engine/src/main/kotlin/me/strlnkv/mafia/engine/RosterSuggester.kt | sort -u | wc -l
```

A role is data. The rules work from the kind of an action and its priority and know no role
by name: the name of the built-in set appears in the engine's main source only in the
catalogue and in the suggester, and in no file that resolves a night, a vote or an ending:

```bash
command grep -c 'BuiltInRoles' engine/src/main/kotlin/me/strlnkv/mafia/engine/*.kt \
  | command grep -v ':0'
```

That does not make every role the host can write playable: `RoleValidator` names the shapes
the engine cannot express, and a roster holding one is refused as `RosterError.UnusableRole`.

The editor is a form over the fields of a role with at most two abilities: two cover every
role the game knows and a third makes the form unreadable, and `RoleValidator.validate` holds
that limit. Priority has no field in the form. It follows from the action (`priorityOf` in
`app/src/main/kotlin/me/strlnkv/mafia/app/roles/RoleDraft.kt`), because the night has a few
stages and a number between them could only be a mistake. What that leaves to the validator is
in `ARCHITECTURE.md § Three positions on errors`.

A built-in role cannot be deleted but can be edited. A stored role that is marked as an
edit of a built-in (`builtIn = true`) overrides it in place (`RoleCatalog.withOverrides`),
and removing the override returns the
original, because the original lives in the build and not in the host's database. So the
promise that a built-in role cannot be deleted holds while every edit stays visible and
reversible.

Override and clash are told apart by declared intent and not by a coinciding id:
`RoleCatalog.withCustom` refuses an id already taken, and `RoleCatalog.withOverrides` refuses
an id the catalogue lacks. A coincidence must not stand in for an edit: a role the host made
builds ago would otherwise replace a built-in the day a later build picked the same id. For
the same reason such a stored role is left out of the catalogue by
`CustomRoleRepository.catalog` rather than allowed to stop every new game, and it stays in
the database, where the list of roles shows it so that the host can rename it.

The list says the promise by its layout and not by a refusal after a press: a built-in row
gets no remove sign in any mode, and
`app/src/test/kotlin/me/strlnkv/mafia/app/common/ListModeTest.kt` holds that for both modes.
An edited built-in row carries the way back beside it only in the editing mode
(`onRevert?.takeIf { editing }` in
`app/src/main/kotlin/me/strlnkv/mafia/app/roles/RoleListScreen.kt`), and no check holds that.

A built-in role can also be put out of use without being deleted. A role listed in
`HostSettings.hiddenRoles` leaves the main list for a counted section below it and is not
offered when the table's roster is built, unless it is already in that roster.

Editing or deleting a role does not rewrite the past: `TableSet` carries the roles of its
game whole, so a sheriff changed today does not change a game played yesterday.

Deleting a host-made role is the one act in the library that nothing restores, so the list
asks first, as the club and the archive ask before theirs — a dialog of the same kind in
each of the club, the archive and the list of roles, not one shared dialog.

## The town may refuse to vote

The refusal is its own event, `VoteSkipped`, and neither a vote with an empty result nor
`DayEnded`: "the town refused", "they voted and nobody left" and "the host closed the day"
are three different facts, for the write-up of a game and for the statistics alike. The
screen follows the log: `VoteOutcome` has a case that `VoteEnd` has no reason for.

The threshold is strictly more than half of the living, counted by heads
(`VoteResolver.skipCarries`). The mayor's double vote is not applied, because the question is
one of procedure and not the choice of a victim; `VoteResolver.weightOf` stays for the round
that does choose. A refusal that does not carry changes nothing: the round stands where it
stood, the raised hands stay, and the question can be put again.

It does not replace the shootout or raise-all. Those decide who leaves and this decides
whether a choice happens at all, so the rounds played before the refusal stay inside the
event.

It is a rule and not advice: `Game.skipVote` refuses a skip below the threshold, a skip at a
table whose switch is off, and a skip on a first day that has no vote. The switch is
`TableConfig.skipVoteOnMajority`, off by default; why a field of the table must have a default
is `ARCHITECTURE.md § A game is a list of events`.

## The win conditions and their order

A neutral is everyone's enemy, another neutral included, and counts with the reds when the
black parity is measured. The order of the checks, and the one pair of them for which it
matters, is held by the doc comment of
`engine/src/main/kotlin/me/strlnkv/mafia/engine/WinChecker.kt`, which is its home.

One neutral, one black and one red is nobody's win: blacks are one against two others, there
is no parity, and the night decides. `engine/src/test/kotlin/me/strlnkv/mafia/engine/GameEndingTest.kt`
and `app/src/test/kotlin/me/strlnkv/mafia/app/over/GameOverScreenTest.kt` each play that table
to its end.

The conditions are fixed and no setting of the table changes them. A tunable condition would
stretch the editor to the rules of victory, which is declined on purpose.

## The engine's ids are the vocabulary

The engine's ids are the program's vocabulary: the `RoleId` values in
`engine/src/main/kotlin/me/strlnkv/mafia/engine/RoleCatalog.kt`, `VoteEnd` in
`engine/src/main/kotlin/me/strlnkv/mafia/engine/Vote.kt:23`, `Role.wakeOrder` and `NightPlanner.introOrder` in
`engine/src/main/kotlin/me/strlnkv/mafia/engine/Role.kt` and
`engine/src/main/kotlin/me/strlnkv/mafia/engine/NightPlanner.kt`, and the screen names in
`app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt`. The string resources hold what a
person reads and the ids hold what the program calls things, and only the second is a
vocabulary: a word taken from an id names exactly one thing everywhere, while a term
invented in a document names nothing the code can be asked about.

## What an idea costs

Because the rules are closed by the engine and covered by the layers in
`ARCHITECTURE.md § The layers of engine checking`, an idea that adds a rule is cheaper
than it looks and one that adds a screen is dearer. The application helped where counting
is easy and not where hosting is hard, so the arithmetic an idea saves the host weighs
little next to the question of whether it is about the rules or about hosting.
