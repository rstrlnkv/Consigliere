# The interface

Compose, one dark theme, `minSdk = 26` against `compileSdk = 37` and `targetSdk = 37`
(`app/build.gradle.kts:517,513,518`).

There are no icon assets inside the interface. `ls app/src/main/res/drawable/` lists launcher
layers only; every sign inside the application is either typed text or drawn in a
`Canvas`:

```bash
command grep -rl 'Canvas' app/src/main/kotlin | sort
```

## Visible text and its language

Two font families ship in `app/src/main/res/font/`: Golos Text and IBM Plex Mono
(`ls app/src/main/res/font/`). `ls app/src/main/res/values/` lists colors.xml,
themes.xml and a string pack per screen — strings.xml for what belongs to no screen, strings_<area>.xml for each
one — with a Russian counterpart of every pack in `values-ru/`, and together they hold
every visible string of the app; the resource merger folds the packs of a directory into
one table, so the split is about who edits which file and nothing else. What stays in
Kotlin beside a screen is the machinery that shapes a word rather than the word itself —
declension, transliteration, and the samples the type metrics are measured on. A plural
form is a `<plurals>` element in the pack, a gendered form comes from
`app/src/main/kotlin/me/strlnkv/mafia/app/common/Gendered.kt`, and the language a plural
is counted in comes from `app/src/main/kotlin/me/strlnkv/mafia/app/common/ResourceLanguage.kt`; the three are
the parts of one mechanism, so a form spelled by hand beside one screen is a form no other screen gets.

Android's resource resolution decides which of the two packs answers, but it never says
so out loud — so `app/src/main/res/values/strings.xml`'s `resources_language` key does:
the one `<string>` in the tree that carries no visible text, filled with the pack's own
BCP 47 tag, one per pack. `app/src/main/kotlin/me/strlnkv/mafia/app/common/ResourceLanguage.kt`
reads that key back through `stringResource`, and every plural count and every
`DateTimeFormatter` the app builds takes its language from what that read returns rather
than from the phone's configuration.

How a string is worded, as distinct from where it is kept, is `ARCHITECTURE.md § How the words are chosen`.

## Ripple is extinguished whole

`app/src/main/kotlin/me/strlnkv/mafia/app/theme/Theme.kt:290` provides `LocalIndication`
with `MafiaIndication` and `LocalRippleConfiguration` with `null`.
`MafiaIndication` is an `IndicationNodeFactory` declared at
`app/src/main/kotlin/me/strlnkv/mafia/app/theme/Indication.kt:42`; it carries the haptic
click and nothing visual. Where a touch target answers with a shape change on press, it is a
per-component matter and happens in one frame without settling
(`app/src/main/kotlin/me/strlnkv/mafia/app/common/Buttons.kt:116-133`); the seat tile answers
with haptic feedback only, and the role card of the deal with neither.
`app/src/test/kotlin/me/strlnkv/mafia/app/common/PressFeedbackTest.kt` holds those answers for
the files it names: the two with a raw gesture, the deal card without haptic, the seat tile
without a morph, and the three that morph; a target it does not name answers through
`MafiaIndication` and is in no list.

A ripple is moving light on a screen whose light is counted
(`ARCHITECTURE.md § Light is the budget`): it blooms under the finger a beat after the press and
keeps moving. The morph moves no light, though a filled button's squarer pressed corner adds
a little fill, as the note at `Buttons.kt` says. The radii it moves between are those of
`ARCHITECTURE.md § Each component has its own pair of radii`.

## Reference screens are separate activities, game screens are states of one

That is a
decision about motion rather than about architecture, and it shapes navigation.
`app/src/main/AndroidManifest.xml` declares the activities this prints the count of:

```bash
command grep -c '<activity' app/src/main/AndroidManifest.xml
```

Why motion decides this is `MOTION_SPEC.md § What was handed to the system`.

`Screen` (`app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt:8-26`) therefore
describes only the screens of `MainActivity`, and `SCREEN_NAMES`
(`app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt:37-46`) gives each a saved name,
which `app/src/test/kotlin/me/strlnkv/mafia/app/ScreenSaverTest.kt` watches.

Consequences of that split are easy to forget:

- **Back handlers.** The reference activities carry none, since an enabled `BackHandler`
  silences the system animation and the arrow calls `finish()`;
  `app/src/main/kotlin/me/strlnkv/mafia/app/settings/SettingsActivity.kt:254` states this
  in place. The one handler in a reference activity belongs to the archive's game-card
  sheet and is live only while the sheet is open
  (`app/src/main/kotlin/me/strlnkv/mafia/app/archive/ArchiveActivity.kt:74`). Inside
  `MainActivity` handlers exist for the board and for in-game sheets
  (`app/src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt:583,591`,
  `app/src/main/kotlin/me/strlnkv/mafia/app/vote/VoteScreen.kt:1085,1329`,
  `app/src/main/kotlin/me/strlnkv/mafia/app/common/FoulSheet.kt:59`). Inside a game the
  common handler is enabled and returns the same state: `AppState.exitsOnBack` is false while
  a game is on (`app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt:103`), so the handler
  takes the gesture and the application is not left in the middle of a game, and
  `AppState.back` (`app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt:146-151`) answers
  with the state it was given, so back closes a sheet or the board and nothing else. Why it
  does not step a phase back is in `ARCHITECTURE.md § A game is a list of events`. It is
  silent rather than a "leave?" dialog because the dialog would open exactly when the host brushed the edge of
  the screen in front of the table. `app/src/test/kotlin/me/strlnkv/mafia/app/GameLockTest.kt`
  holds the handler that closes the board.
- **The main activity resumes a game and the archive does not.** `ArchiveActivity`
  returns the identifier as a result
  (`app/src/main/kotlin/me/strlnkv/mafia/app/archive/ArchiveActivity.kt:113`,
  `EXTRA_RESUME_GAME = "me.strlnkv.mafia.archive.RESUME_GAME"`), and
  `app/src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt:425` reads it; the session and the
  game screens live in `MainActivity`, so a game cannot end up open in two windows.
- **The game card is a sheet over the archive, not a screen of its own.** One thing opens it,
  a row of the archive list in `ArchiveActivity`; it is read-only and hands nothing back; the
  list stays composed beneath it; and it is left by the sheet's scrim or drag, or by back.
- **One window setup for all.**
  `app/src/main/kotlin/me/strlnkv/mafia/app/common/MafiaWindow.kt` is the single
  definition, and every activity declared in `app/src/main/AndroidManifest.xml` references it: while the setup lived in two copies
  they had already begun to diverge.

## The layout of the game screens is computed ahead and identically

The seat grid is
given its form from outside as `SeatGridForm`, declared in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGridMetrics.kt`, so the day and the
night compute one geometry rather than two similar ones; when the frame comes out a
couple of dp short of the computed size, `SeatGridForm.fitInto`
(`app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGridMetrics.kt:196`) shrinks the
grid instead of cropping it.

Every caller hands the grid a tile for every seat, the dead and the ineligible among them,
because the form is frozen at seating and a seat that cannot be chosen now is a person and not
a hole. `app/src/test/kotlin/me/strlnkv/mafia/app/night/NightTilesTest.kt` holds it for the
night; `SeatGrid` does not check the list it is given.

The bottom margin of a scrolling screen belongs to the scroll — the `contentPadding` of a lazy
list, a `padding` inside `verticalScroll` in a plain column — because, given to the column
around the scroll, it shrinks the viewport and crops the list. A ruler
that is found without looking is shared — the back sign stands in one place on every
reference screen while the title differs on each, so the sign keeps the screen's margin and
the title pays the offset. What the geometry of the game screens is and what a short screen gives up for it is
`ARCHITECTURE.md § The game screens on any phone`; what a scroll runs under is
`ARCHITECTURE.md § The system bars`.

## A state keyed apart from its effect

A `remember(key) { mutableStateOf(...) }` beside an effect keyed on something else splits
one state in two: the key change builds a new state while the effect's callback still writes
the old one.

## The drawn screens

The drawn form of the screens in `docs/design/` is a simplification made on the side that
draws. Layout, sizes and states are read from it; modality, motion and layers are read from
the code.

## The debug source set writes into the owner's own database, and keeps a receipt

`app/src/debug/kotlin/me/strlnkv/mafia/app/debug/DebugActivity.kt` and
`app/src/debug/kotlin/me/strlnkv/mafia/app/debug/RandomData.kt`
hold the "Отладка" screen, reached from Settings through `DebugDoor` — the whole set does
not exist in a release build, so a release manifest carries no reference to it and
`DebugDoor.entry` resolves to `null` there. `DebugActivity` opens `MafiaData` the same way
`MainActivity` does, so the club and archive it shows and writes are the ones on the
phone, not a sandbox copy — a separate debug database would leave the debug build, the
one variant installed on the owner's phone (`CLAUDE.md § Commands`), unable to see his real club.
Every player and game the screen creates is appended to
`context.filesDir/debug-generated.txt`, a plain text ledger that lives only in this source
set; the "Убрать созданное" button reads that file, deletes exactly the ids it names
through `GameArchive.delete` and `PlayerRepository.delete`, and clears the ledger, so what
this screen invented can be told apart from what was played and taken back as a whole.
