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
  `Role.wakeOrder` (`engine/src/main/kotlin/me/strlnkv/mafia/engine/Role.kt:118`) is read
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
`ARCHITECTURE.md § The seven layers of engine checking`, an idea that adds a rule is cheaper
than it looks and one that adds a screen is dearer. The application helped where counting
is easy and not where hosting is hard, so the arithmetic an idea saves the host weighs
little next to the question of whether it is about the rules or about hosting.
