# Mafia — architecture

Mafia is a host's console for the tabletop game Mafia: it deals the roles, runs the
night, resolves the votes and keeps the record of a game. One person, one phone, a dark
room, offline, with vibration as the single permission. The program is three Gradle
modules declared in `settings.gradle.kts` — `:engine`, the rules of the game in plain
Kotlin; `:data`, Room and DataStore; `:app`, a Compose interface in one dark theme. The
application label at `app/src/main/AndroidManifest.xml:13` is the Russian spelling of
Consigliere, which is also the repository's name.

## Three modules, and why three

`settings.gradle.kts` includes exactly three, and their weight is counted rather than
written down:

```bash
command grep -n include settings.gradle.kts
for m in engine data app; do
  echo "$m $(find $m/src/main -name '*.kt' -not -path '*/build/*' | wc -l) files, \
$(find $m/src/main -name '*.kt' -not -path '*/build/*' -exec cat {} + | wc -l) lines"
done
```

`:engine` holds the rules and nothing of Android. `engine/build.gradle.kts` applies only
`kotlin.jvm` and `kotlin.serialization`, so Android is not on its classpath at all:
`command grep -rn 'import android' engine/src/main/kotlin/ | wc -l` prints `0`.

That boundary is two checks rather than a preference, and both sit in
`engine/src/test/kotlin/me/strlnkv/mafia/engine/PurityTest.kt`. The first walks
`engine/src/main/kotlin` and collects any file whose line begins `import android`. The
second reads `engine/build.gradle.kts` and fails on the substring `android` in any case;
its own comment explains why the second is the load-bearing one — with Android absent
from the classpath an import would not compile, so the hole that matters is the
dependency that would make such imports resolve again.

The reverse boundary is written down as a list of names.
`app/src/test/kotlin/me/strlnkv/mafia/app/ArchitectureTest.kt` names four rule types —
`NightResolver`, `VoteResolver`, `WinChecker`, `NightPlanner` — and the finite set of
`:app` files allowed to reach them, each with the reason it is on the list:

```
app/src/main/kotlin/me/strlnkv/mafia/app/GameSession.kt
app/src/main/kotlin/me/strlnkv/mafia/app/vote/VoteController.kt
app/src/main/kotlin/me/strlnkv/mafia/app/night/NightViewModel.kt
app/src/main/kotlin/me/strlnkv/mafia/app/deal/DealViewModel.kt
app/src/main/kotlin/me/strlnkv/mafia/app/night/NightBoard.kt
```

The fifth is the board's own prediction: `NightBoard.kt` calls `NightResolver.resolve`
(`app/src/main/kotlin/me/strlnkv/mafia/app/night/NightBoard.kt:215`) to show what the
engine would compute if the night ended now, with the same resolver that ends it — a
second calculation on the board would be a second telling of the night's rules, diverging
from the first exactly the day those rules change.

It reads source text rather than byte-code, because an unused `import` is dropped by the
compiler and an unused import is exactly the first step the ban exists against.

**The dependency graph is not the import graph.** `:app` declares one project
dependency, `implementation(project(":data"))` at `app/build.gradle.kts:574`, and
imports the engine types this command counts:

```bash
command grep -rhoE 'import me\.strlnkv\.mafia\.engine\.[A-Za-z0-9_.]+' \
  app/src/main/kotlin/ | sort -u | wc -l
```

They resolve because `:data` exports the engine onward: `api(project(":engine"))` at
`data/build.gradle.kts:37`. The engine is therefore on `:app`'s compile classpath by
`:data`'s choice and not by `:app`'s own declaration, which is why the rule types are
reachable from any file in `:app` and why `ArchitectureTest` — a list of names, not the
build file — is what holds that line.

`:data` carries no Compose: `command grep -rn 'androidx.compose' data/src/main/ | wc -l`
prints `0`.

**What crosses the boundary is repositories and values, not the database.** What `:app`
actually imports from `me.strlnkv.mafia.data` is the command that names it, not a
document's guess:

```bash
command grep -rhoE 'import me\.strlnkv\.mafia\.data\.[A-Za-z0-9_.]+' app/src/main/kotlin/ \
  | sort -u
```

`ArchivedGame`, `ClubPlayer`, `GameArchive`, `PlayerRepository`, `CustomRoleRepository`,
`SettingsRepository`, `MafiaData` and `HostSettings` are the repositories and the plain
data the screens hold; `Gender`, the `MAX_*`/`MIN_*` constants and
`gameBrightnessOrDefault` are values, not access to storage. `DataImport` fits neither
row. It is the reading half of the export/import pair, and no matching `DataExporter`
import exists because writing an export calls a method on a `MafiaData` field rather
than naming the exporter's own type. The Settings screen calls
`data.import.fromJson(text)` directly at
`app/src/main/kotlin/me/strlnkv/mafia/app/settings/SettingsActivity.kt:312`. `Room`'s own types —
`MafiaDatabase`, the DAOs, the `@Entity` classes — stay `internal` to `:data`, closed to
`:app` by the compiler rather than by convention:

```bash
command grep -rn '^internal ' data/src/main/kotlin/me/strlnkv/mafia/data/*.kt | wc -l
```

so a screen cannot import them even by qualified name. The check that holds this line is
`app/src/test/kotlin/me/strlnkv/mafia/app/ArchitectureTest.kt`'s `screens talk to
repositories, not to the database`, which fails a screen file that imports
`androidx.room` directly.

## A game is a list of events

No game state is stored. What is stored is the event log — `GameEvent`, declared in
`engine/src/main/kotlin/me/strlnkv/mafia/engine/GameEvent.kt` as a sealed interface with
nine cases (`TableSet`, `RolesAssigned`, `NightResolved`, `VoteResolved`, `VoteSkipped`,
`DayEnded`, `PlayerRemoved`, `FoulGiven`, `GameFinished`) — and `GameState` is its fold,
computed by `engine/src/main/kotlin/me/strlnkv/mafia/engine/GameReducer.kt`.

Almost everything else follows from that one decision:

- Undo is dropping the last event rather than inverting an action.
  `engine/src/main/kotlin/me/strlnkv/mafia/engine/Game.kt:162` removes the last entry of
  the log and re-folds the whole thing; its own comment says only the last event is
  undoable, since anything after it was computed against a history that would no longer
  exist.
- The archive keeps the log rather than a snapshot, so a game can be finished from any
  point.
- The night summary and the board show the same thing, computed from one log by
  different code.

`Engine.SCHEMA_VERSION`
(`engine/src/main/kotlin/me/strlnkv/mafia/engine/Engine.kt:23`) stands at `4`. It rises
on a new event type rather than on a new field with a default: an old log survives a
defaulted field and does not survive an unknown type, and the version says which of the
two happened. `engine/src/main/kotlin/me/strlnkv/mafia/engine/GameState.kt:16` carries
the same rule in prose.

## Three positions on errors

Three layers behave differently on the same malformed input, and the difference between
them is designed:

| layer | on bad input | why |
|---|---|---|
| `engine/src/main/kotlin/me/strlnkv/mafia/engine/GameReducer.kt` | tolerates | the log may have arrived from an archive written by another version, and killing it loses the game |
| `engine/src/main/kotlin/me/strlnkv/mafia/engine/Game.kt` — the facade | refuses loudly | screen calls arrive here, and a silently swallowed wrong move is a wrong game |
| `engine/src/main/kotlin/me/strlnkv/mafia/engine/EventCodec.kt` | refuses to read | a corrupted archive is better left unopened than opened half-way |

The positions are visible in the code as counts:

```bash
command grep -cE 'require\(|error\(|check\(' \
  engine/src/main/kotlin/me/strlnkv/mafia/engine/GameReducer.kt
command grep -cE 'require\(|error\(|check\(' \
  engine/src/main/kotlin/me/strlnkv/mafia/engine/Game.kt
```

`EventCodec.decode` reads the envelope version in a separate pass before parsing the
events, so an archive written by a newer application says "written by a newer version"
instead of failing as a serialization error; an unknown event type at a known version is
re-thrown as `IllegalArgumentException` with a sentence about the record rather than
about JSON.

## What computes what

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
  `wakeOrder` is the single ordering in the engine, ties broken by role id and then by
  ability number
  (`engine/src/main/kotlin/me/strlnkv/mafia/engine/NightPlanner.kt:52,103`); `introOrder`
  (`engine/src/main/kotlin/me/strlnkv/mafia/engine/NightPlanner.kt:62`) is the
  acquaintance-night variant, and `allowedTargets`
  (`engine/src/main/kotlin/me/strlnkv/mafia/engine/NightPlanner.kt:169`) says what a step
  may aim at;
- `engine/src/main/kotlin/me/strlnkv/mafia/engine/NightResolver.kt` — the night pipeline:
  blocks, then checks, then protection, then shots;
- `engine/src/main/kotlin/me/strlnkv/mafia/engine/VoteResolver.kt` — the round, the
  shootout, "raise everyone", the town's refusal. Its four day outcomes are the enum
  `VoteEnd { ELIMINATED, NOBODY_VOTED, TIE_UNRESOLVED, PROTECTED }`
  (`engine/src/main/kotlin/me/strlnkv/mafia/engine/Vote.kt:23`);
- `engine/src/main/kotlin/me/strlnkv/mafia/engine/WinChecker.kt` — the four endings
  `PARITY`, `TABLE_CLEARED`, `LAST_NEUTRAL`, `NO_ONE_ALIVE`, declared in
  `engine/src/main/kotlin/me/strlnkv/mafia/engine/GameEnding.kt:25-34`.

The role catalogue holds twenty-one built-in roles and their ids are already English —
civilian, sheriff, doctor, bodyguard, defender, immortal, seer, gunman, mayor, judge,
beauty, sheriff-shooter, mafia, don, courtesan, lawyer, godfather, silent, thief,
lawyer-checker, maniac:

```bash
command grep -cE 'val [A-Z_]+ = RoleId\(' \
  engine/src/main/kotlin/me/strlnkv/mafia/engine/RoleCatalog.kt
```

`RoleCatalog` refuses construction when one id appears twice, and it tracks `overridden`
— built-in roles the host has edited, which stay built-in and carry the host's fields.
The suggester reaches eight of the twenty-one:

```bash
command grep -oE 'BuiltInRoles\.[A-Z_]+' \
  engine/src/main/kotlin/me/strlnkv/mafia/engine/RosterSuggester.kt | sort -u | wc -l
```

The pipeline order is read out of the engine rather than restated in the interface: the
board shows the stages `NightResolver` computes, in the order it computes them.

## Data

Room stands at version 4
(`data/src/main/kotlin/me/strlnkv/mafia/data/MafiaDatabase.kt:8`) with three migrations —
`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4` — declared in
`data/src/main/kotlin/me/strlnkv/mafia/data/Migrations.kt` and registered at
`data/src/main/kotlin/me/strlnkv/mafia/data/DataModule.kt:50`. `MIGRATION_3_4` adds the
player's surname. The schemas are frozen as files, one per version:

```bash
ls data/schemas/me.strlnkv.mafia.data.MafiaDatabase/
```

The database is built without `fallbackToDestructiveMigration`, and the absence is
deliberate: `data/src/main/kotlin/me/strlnkv/mafia/data/DataModule.kt:47` carries the
reason in a comment — the host's archive holds club evenings that exist nowhere else —
and `data/src/test/kotlin/me/strlnkv/mafia/data/PlayerMigrationTest.kt:461` records that
a migration gap is a test failure rather than a wipe.

Settings are DataStore preferences, declared as keys at
`data/src/main/kotlin/me/strlnkv/mafia/data/SettingsRepository.kt:58-73`: the table
defaults (`last_player_count`, `deal_mode`, `last_roster`, `hidden_roles`), the rule
switches (`first_night_is_intro`, `first_day_no_vote`, `raise_all_on_tie`,
`skip_vote_on_majority`, `faction_may_shoot_its_own`, `foul_limit`, `speech_seconds`,
`vote_by_count`) and the physical ones (`keep_screen_on`, `game_brightness`,
`ignore_system_font_scale_in_game`, `do_not_disturb_offered`). The host-facing shape of
the same settings sits in `data/src/main/kotlin/me/strlnkv/mafia/data/HostSettings.kt`.

`android:allowBackup="true"` is declared together with
`android:dataExtractionRules="@xml/data_extraction_rules"`
(`app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/data_extraction_rules.xml`).
The two channels the platform separates are decided separately: cloud backup is
excluded entirely, so `mafia.db` and the DataStore preferences never leave for the
account, while a transfer to a new phone carries `mafia.db` and the preferences across,
because a phone change is the one case the archive has to survive. One edge follows
from that same file: a transfer restoring onto an *older* build hands that build a
schema newer than any of its own migrations, and the absence of
`fallbackToDestructiveMigration` two paragraphs above means the app then does not
open, rather than opening with the club's evenings silently gone.

`DataExporter`/`DataImport`
(`data/src/main/kotlin/me/strlnkv/mafia/data/DataExport.kt`,
`data/src/main/kotlin/me/strlnkv/mafia/data/DataImport.kt`) are the pair behind the
Settings screen's export and import: one file holds the club, the archived games
(as the exact event text already in `mafia.db`, not reassembled from a decoded
`Game`), the custom roles and the hidden roles. It is pretty-printed rather than
minified, because the reason to export at all is to open the file and look at it.
Reading it back is a restore, not a merge: `DataImport` decodes and validates the
whole file — the outer format version, every game's event schema, every role's
JSON, and any id repeated inside the file itself — before writing a single row, and
replaces the players, the archive and the custom roles with what the file holds
rather than combining the two. A file that fails any of those checks is rejected
whole; nothing from it reaches the database.

Validating the file alone is not the whole check: a file with no rows of some kind
would pass every one of those and still, on the phone it lands on, replace that
whole kind with nothing. `DataImport` reads how many rows of each kind the phone
already holds from inside the same transaction that would wipe them — after the
file's own checks, immediately before the wipe — and refuses to write at all if the
file is empty in every kind (`ImportProblem.NothingToRestore`) or empty in a kind
the phone is not (`ImportProblem.WouldOnlyErase`, one per kind). The transaction
returns the refusal rather than throwing it, so a genuine write failure still
reaches the caller as a thrown exception and an erasure refusal never does.

## The interface

Compose, one dark theme, `minSdk = 26` against `compileSdk = 37` and `targetSdk = 37`
(`app/build.gradle.kts:517,513,518`).

There are no icon assets inside the interface. `app/src/main/res/drawable/` holds three
files and all three are launcher layers; every sign inside the application is either
typed text or drawn in a `Canvas`:

```
app/src/main/kotlin/me/strlnkv/mafia/app/common/RoleGlyph.kt
app/src/main/kotlin/me/strlnkv/mafia/app/common/ControlGlyph.kt
app/src/main/kotlin/me/strlnkv/mafia/app/common/MenuGlyph.kt
app/src/main/kotlin/me/strlnkv/mafia/app/common/Spine.kt
app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGrid.kt
app/src/main/kotlin/me/strlnkv/mafia/app/setup/SeatingScreen.kt
```

Two font families ship in `app/src/main/res/font/`: Golos Text and IBM Plex Mono in two
weights. `ls app/src/main/res/values/` lists colors.xml, themes.xml and a string pack
per screen — strings.xml for what belongs to no screen, strings_<area>.xml for each
one — with a Russian counterpart of every pack in `values-ru/`, and together they hold
every visible string of the app; the resource merger folds the packs of a directory into
one table, so the split is about who edits which file and nothing else. What stays in
Kotlin beside a screen is the machinery that shapes a word rather than the word itself —
declension, transliteration, and the samples the type metrics are measured on.

Android's resource resolution decides which of the two packs answers, but it never says
so out loud — so `app/src/main/res/values/strings.xml`'s `resources_language` key does:
the one `<string>` in the tree that carries no visible text, filled with the pack's own
BCP 47 tag, one per pack. `app/src/main/kotlin/me/strlnkv/mafia/app/common/ResourceLanguage.kt`
reads that key back through `stringResource`, and every plural count and every
`DateTimeFormatter` the app builds takes its language from what that read returns rather
than from the phone's configuration, which is a different question answered by a
different mechanism below.

**Ripple is extinguished whole.**
`app/src/main/kotlin/me/strlnkv/mafia/app/theme/Theme.kt:290` provides `LocalIndication`
with `MafiaIndication` and `LocalRippleConfiguration` with `null`, both *inside*
`MaterialTheme` rather than around it, since `MaterialTheme` installs its own ripple into
`LocalIndication`. `MafiaIndication` is an `IndicationNodeFactory` declared at
`app/src/main/kotlin/me/strlnkv/mafia/app/theme/Indication.kt:42`; it carries the haptic
click and nothing visual, because an indication node sits after the shape in the modifier
chain and cannot morph it. The shape change on press is a per-component matter and
happens in one frame without settling
(`app/src/main/kotlin/me/strlnkv/mafia/app/common/Buttons.kt:116-133`).
`app/src/test/kotlin/me/strlnkv/mafia/app/common/PressFeedbackTest.kt` is the registry of
which touch target answers with what. Haptics are system constants only, and five are in
use: `Confirm` twice, `ContextClick` twice, `LongPress`, `Reject`, `SegmentTick`.

**The application writes no animation, and motion exists anyway.** The full account is in
`MOTION_SPEC.md`; the short of it is that the springs, the `reduceMotion` flag and the
motion files were removed from the tree rather than switched off, and
`app/src/test/kotlin/me/strlnkv/mafia/app/theme/NoMotionTest.kt` is the gate back, reading
both source sets through `AppSourceTree.appFiles()` — `app/src/main/kotlin` and
`app/src/debug/kotlin`.

**Reference screens are separate activities; game screens are states of one.** That is a
decision about motion rather than about architecture, and it shapes navigation.
`app/src/main/AndroidManifest.xml` declares nine activities: `.MainActivity` plus
`.settings.SettingsActivity`, `.settings.AboutActivity`, `.settings.RulesActivity`,
`.club.ClubActivity`, `.stats.StatsActivity`, `.archive.ArchiveActivity`,
`.roles.RolesActivity`, `.roles.RoleEditorActivity`. Motion between them is drawn by the
system, since cross-activity predictive-back animations are on by default from Android
16. Inside one activity no such transition exists, because from the system's point of
view the window has not changed.

`Screen` therefore describes only the screens of `MainActivity` — the main one and seven
of the game. `app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt:8-25` declares `Main,
Seating, TableSetup, Dealing, Night, NightSummary, Vote, GameOver`, and `SCREEN_NAMES`
(`app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt:37-45`) gives each a saved name —
`main`, `seating`, `table-setup`, `dealing`, `night`, `night-summary`, `vote`,
`game-over` — which
`app/src/test/kotlin/me/strlnkv/mafia/app/ScreenSaverTest.kt` watches.

Three consequences of that split are easy to forget:

- **Back handlers.** The reference activities carry none, since an enabled `BackHandler`
  silences the system animation and the arrow calls `finish()`;
  `app/src/main/kotlin/me/strlnkv/mafia/app/settings/SettingsActivity.kt:254` states this
  in place. The one handler in a reference activity belongs to the archive's game-card
  sheet and is live only while the sheet is open
  (`app/src/main/kotlin/me/strlnkv/mafia/app/archive/ArchiveActivity.kt:74`). Inside
  `MainActivity` handlers exist for the board and for in-game sheets
  (`app/src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt:583,598`,
  `app/src/main/kotlin/me/strlnkv/mafia/app/vote/VoteScreen.kt:1085,1329`,
  `app/src/main/kotlin/me/strlnkv/mafia/app/common/FoulSheet.kt:59`).
- **The main activity resumes a game and the archive does not.** `ArchiveActivity`
  returns the identifier as a result
  (`app/src/main/kotlin/me/strlnkv/mafia/app/archive/ArchiveActivity.kt:113`,
  `EXTRA_RESUME_GAME = "me.strlnkv.mafia.archive.RESUME_GAME"`), and
  `app/src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt:425` reads it; the session and the
  game screens live in `MainActivity`, so a game cannot end up open in two windows.
- **One window setup for all.**
  `app/src/main/kotlin/me/strlnkv/mafia/app/common/MafiaWindow.kt` is the single
  definition, and all nine activities reference it.

**The layout of the game screens is computed ahead and identically.** The seat grid is
given its form from outside as `SeatGridForm`, declared in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGridMetrics.kt`, so the day and the
night compute one geometry rather than two similar ones; when the frame comes out a
couple of dp short of the computed size, `SeatGridForm.fitInto`
(`app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGridMetrics.kt:196`) shrinks the
grid instead of cropping it.

`FLAG_SECURE` is set on the whole dealing screen rather than on the reveal card alone
(`app/src/main/kotlin/me/strlnkv/mafia/app/deal/DealScreen.kt:108`) and cleared on the way
out (`:110`); the reason at
`app/src/main/kotlin/me/strlnkv/mafia/app/deal/DealScreen.kt:66` is the task snapshot.

**The debug source set writes into the owner's own database, and keeps a receipt.**
`app/src/debug/kotlin/me/strlnkv/mafia/app/debug/DebugActivity.kt` and
`app/src/debug/kotlin/me/strlnkv/mafia/app/debug/RandomData.kt`
hold the "Отладка" screen, reached from Settings through `DebugDoor` — the whole set does
not exist in a release build, so a release manifest carries no reference to it and
`DebugDoor.entry` resolves to `null` there. `DebugActivity` opens `MafiaData` the same way
`MainActivity` does, so the club and archive it shows and writes are the ones on the
phone, not a sandbox copy — a separate debug database would leave the debug build, the
one variant installed on the owner's phone (`CLAUDE.md:8`), unable to see his real club.
Every player and game the screen creates is appended to
`context.filesDir/debug-generated.txt`, a plain text ledger that lives only in this source
set; the "Убрать созданное" button reads that file, deletes exactly the ids it names
through `GameArchive.delete` and `PlayerRepository.delete`, and clears the ledger, so what
this screen invented can be told apart from what was played and taken back as a whole.

## Registries instead of a promise

A rule that no type can express is closed here by a registry — a test that lists who is
allowed and fails on any new violator. A registry is shaped as a list of who may, rather
than as a prohibition, so a new violator is a diff against a list rather than an argument
about intent. The registries in the tree are the ones this command names:

```bash
command grep -rlnE 'реестр|registry' app/src/test --include='*.kt' | sort
ls app/src/test/kotlin/me/strlnkv/mafia/app/common/CaptionRegistryTest.kt
```

— that second line because `CaptionRegistryTest` is a registry by name and holds no
occurrence of the word. The table below is the explanation and not the census, and keeps
only the ones worth walking through in prose:

| registry | what it holds |
|---|---|
| `app/src/test/kotlin/me/strlnkv/mafia/app/common/ButtonRegistryTest.kt` | one filled button per screen; the FAB is a list-screen device |
| `app/src/test/kotlin/me/strlnkv/mafia/app/theme/NoMotionTest.kt` | `:app` contains no call that starts an animation, read from `app/src/main/kotlin` and `app/src/debug/kotlin` |
| `app/src/test/kotlin/me/strlnkv/mafia/app/common/PressFeedbackTest.kt` | every touch target answers; the raw gesture is allowed in two places |
| `app/src/test/kotlin/me/strlnkv/mafia/app/common/BackReachTest.kt` | a back arrow on every reference screen and none on the game ones |
| `app/src/test/kotlin/me/strlnkv/mafia/app/common/BottomRowTest.kt` | the bottom row is one line of one geometry |
| `app/src/test/kotlin/me/strlnkv/mafia/app/theme/TypeScaleTest.kt` | the theme's sizes match the table, with no dead steps |
| `app/src/test/kotlin/me/strlnkv/mafia/app/AccessibleTargetsTest.kt` | a drawn button names itself, not only its action |
| `app/src/test/kotlin/me/strlnkv/mafia/app/ScreenSaverTest.kt` | every screen has a saved name |

`BackReachTest` keeps its two lists by hand — which screens carry the arrow and which must
not — and says so in place: whether a file is a reference screen does not follow from its
text. A third check in the same file holds the two lists to that limit: their union must
account for every screen under `app/src/main/kotlin/me/strlnkv/mafia/app/` that draws the
arrow, so a screen that belongs to neither list is a red test rather than a silent gap.

## How the checking is arranged

The build is Gradle with the Android application plugin on `:app`
(`app/build.gradle.kts:2-3`), `kotlin.jvm` on `:engine`, JVM toolchain 21. The checking
is `test` together with `lint`, and the pair is not decoration: the tests run on the JVM
where `android.*` is a stub, so a call that does not exist at `minSdk` is invisible to
them by construction. That is how `Activity.getDisplay()`, an API 30 call, reached a
project at `minSdk 26`; the trace is at
`app/src/main/kotlin/me/strlnkv/mafia/app/MainActivity.kt:126` and
`app/src/main/kotlin/me/strlnkv/mafia/app/common/MafiaWindow.kt:73`. Lint is what caught
that one; `app/src/test/kotlin/me/strlnkv/mafia/app/ApiLevelTest.kt` guards the same
danger for `java.time` on the JVM side of `test`, against a closed, named list of the
calls `minSdk 26` actually has — `LocalDate.EPOCH` (Java 9, API 36) reached two screen
models this way and was found on an emulator, not by either check.

Lint's two translation checks need no configuration to be felt: `MissingTranslation`
ships here as an error and `ExtraTranslation` as a fatal, so a key that stands in one of
the two packs and not in the other aborts `./gradlew test lint` by itself, while
`StringFormatCount` is raised by hand at `app/build.gradle.kts:565` precisely because it,
unlike those two, ships as a warning that reaches the report without failing the build.

The number of checks is a count rather than a constant:

```bash
for m in engine data app; do
  echo "$m $(command grep -rh '@Test' $m/src/test --include='*.kt' | wc -l)"
done
```

### The seven layers of engine checking

Each layer answers its own question and none replaces its neighbour. The order is not
accidental: cheap and narrow at the top, expensive and broad at the bottom.

| layer | question | cost |
|---|---|---|
| rules — the `*Test` files in `engine/src/test/kotlin/me/strlnkv/mafia/engine/` | is one rule right | changes together with the rule |
| legal fuzzing — `engine/src/test/kotlin/me/strlnkv/mafia/engine/GameFuzzTest.kt` | does every game end, does the archive survive | 2000 games per seed (`GameFuzzTest.kt:15`); malformed input is invisible to it by construction |
| invariants — `engine/src/test/kotlin/me/strlnkv/mafia/engine/InvariantFuzzTest.kt` | do the properties hold at every step rather than at the end | 1000 games (`InvariantFuzzTest.kt:289`); the properties are the numbered comments in `checkStep`, not a count written here: `awk 'NR>=54&&NR<=122' engine/src/test/kotlin/me/strlnkv/mafia/engine/InvariantFuzzTest.kt \| command grep -cE '^\s+// [0-9]+\.'` |
| hostile fuzzing — `engine/src/test/kotlin/me/strlnkv/mafia/engine/FacadeFuzzTest.kt` | does the facade refuse rather than fall over | five hundred seeds (`FacadeFuzzTest.kt:148`), of which the ones that produce a genuinely illegal request must be refused — the floor is `FacadeFuzzTest.kt:61`; the loop leaves early on a seed that is not night, has nothing to spoil, or spoils into something legal |
| fuzz coverage — `engine/src/test/kotlin/me/strlnkv/mafia/engine/FuzzCoverageTest.kt` | does its own run reach every role, action and day outcome | 800 games (`FuzzCoverageTest.kt:178`), counted inside its own loop — a neighbour that narrows its roster does not turn this layer red |
| corpus — `engine/src/test/kotlin/me/strlnkv/mafia/engine/ArchiveCorpusTest.kt` | does a recorded game fold into the same thing | filled by hand through the `:engine:record` task; `ls engine/src/test/resources/corpus \| wc -l` |
| a live game — `engine/src/test/kotlin/me/strlnkv/mafia/engine/play/` | how does it actually play | expensive; finds what nobody thought to assert |

Legal fuzzing does not replace hostile fuzzing: `GameFuzzTest` builds nights *from the
plan* (`NightPlanner.plan` and `allowedTargets`), so by definition it feeds only what is
already allowed, and every facade hole found by review lay exactly where it does not go.

Invariants sit apart from rules because a rule — "the sheriff sees the don as black" —
changes with the rule, while an invariant — "the dead stay dead" — holds under any rules;
and checking invariants at the end of a game is pointless, since a game where a corpse
rose on the third night and died again on the fifth looks flawless at the end.

Fuzz coverage is an assertion about its own run rather than a report on its neighbours:
it fills its counters inside its own `repeat(GAMES)` (`FuzzCoverageTest.kt:41-135`), so
narrowing a neighbour's roster leaves this layer green. `RosterSuggester` reaches eight
roles of twenty-one, so while the whole of the
fuzzing drew its tables through it, thirteen mechanics went unexercised — every one-shot
ability, every passive, the lawyer, the judge, the beauty with a shared goal. The same
measurement found the day going one way only: nominate one, hang them. Two of the four
`VoteEnd` outcomes occurred; the shootout, "raise everyone", an unresolved tie, a nil
round and the town's refusal did not occur once, and the whole of `VoteResolver` rested
on individual tests.

The corpus is not replaceable by fuzzing: fuzzing plays games with today's engine, so if
the fold drifts the fuzzing drifts with it and stays green. An archived game was recorded
once and its right answer is known in advance, which makes the corpus the only layer that
catches a silent change of meaning in old records. It grows by addition — the `record`
task in `engine/build.gradle.kts` refuses to overwrite a recording that already exists, so
the corpus does not move with every build.

The five recordings in the tree — `fuzz-3`, `fuzz-17`, `fuzz-42`, `fuzz-101`, `fuzz-777`,
named by the seed that produced them — hold `"version":3` while the engine writes
`SCHEMA_VERSION = 4` (`engine/src/main/kotlin/me/strlnkv/mafia/engine/Engine.kt:23`), and
the current engine still reads and folds every one of them the same way it did when they
were recorded. That gap between the recorded version and the reading engine is the layer
working, not the layer being stale. The five games cover seven roles of the catalogue's
twenty-one — civilian, mafia, sheriff, doctor, don, maniac, courtesan — and all five ended
with a win for BLACK; widening either reach is a decision about how much of a frozen layer
is worth freezing, made by adding a seed to the list in
`engine/src/test/kotlin/me/strlnkv/mafia/engine/ArchiveCorpusTest.kt` and running
`record`, which adds without touching what is there.

### The engine plays without the application

`:engine` is clean Kotlin, so a game can be played inside it in a second. The bench is
`engine/src/test/kotlin/me/strlnkv/mafia/engine/play/`, five files:

```
engine/src/test/kotlin/me/strlnkv/mafia/engine/play/Playground.kt
engine/src/test/kotlin/me/strlnkv/mafia/engine/play/Table.kt
engine/src/test/kotlin/me/strlnkv/mafia/engine/play/StartDoorTest.kt
engine/src/test/kotlin/me/strlnkv/mafia/engine/play/NightDoorTest.kt
engine/src/test/kotlin/me/strlnkv/mafia/engine/play/DuplicateRolesTest.kt
```

`engine/build.gradle.kts` registers two `JavaExec` tasks in the `verification` group:
`play`, whose main class is `me.strlnkv.mafia.engine.play.PlaygroundKt`, and `record`,
whose main class is `me.strlnkv.mafia.engine.ArchiveCorpusTestKt`.

`Table` assembles a table by listing "seat — role", the night is written in the words of
what happens, and the state is read back as a transcript. Every move goes through the
same `Game` facade the application uses, since a bench that bypassed the facade would
show a different game than the one played; `nightRaw` and `claimRaw` exist to demonstrate
what the facade lets through, declared in
`engine/src/test/kotlin/me/strlnkv/mafia/engine/play/Table.kt:82,117` and called from
`engine/src/test/kotlin/me/strlnkv/mafia/engine/play/NightDoorTest.kt:41,67,89,110` and
`engine/src/test/kotlin/me/strlnkv/mafia/engine/play/DuplicateRolesTest.kt:172`. The `play` task
asserts nothing — it prints and stays quiet, which is the shape of an answer to "what
happens if", where the expected value is not yet known. The bench lives in the test
sources deliberately: it adds nothing to the engine and stays out of the application
build.

### Measuring on a device

The accessibility tree is taken with `uiautomator dump`. There are no endless animations
left in the application, so system animations need not be silenced for the dump to
settle. The dealing screen and the acquaintance night set `FLAG_SECURE`, so their
screenshots come out black and they can be measured only through the tree. On the owner's
phone `screenrecord` is blocked by the manufacturer, which is a fact about that one
device and is recorded here because nothing on the build machine prints it.

## Release

The version name is a person's decision and the build number is derived, not stored.
`val appVersion = "0.2.0"` sits at `app/build.gradle.kts:12`. The build number is
`git rev-list --count HEAD`, read through a dedicated `providers.exec` at configuration
time (`app/build.gradle.kts:479-487`) rather than `Runtime.exec`, so the read stays
visible to the configuration cache; a stale cache would otherwise go on answering
yesterday's count. `:144-509` runs a sequence of named git calls rather than trusting one
exit value: two environment variables (`GIT_DIR`/`GIT_WORK_TREE`, which would steer every
call at a foreign repository, and `GIT_CONFIG_PARAMETERS`, which git itself uses to carry
a `-c` option to a child process and which outranks the commit-graph pins near the count)
are refused before the first git call is made; the identification of `.git` itself runs
next, still before that first call, since it is pure filesystem reading — a `.git` that
is a symlink is refused outright without ever being followed, since no ordinary checkout,
linked worktree or submodule takes that shape, and for a `.git` that is a gitfile rather
than a directory the target must name this root positively, either as a linked worktree's
own `gitdir` back-pointer or as a submodule's own `core.worktree`, resolved by device and
inode rather than by any name chosen for the target — a target naming neither, the shape
a legitimate `--separate-git-dir` checkout and a redirected `.git` share with nothing on
disk left to tell them apart, is refused either way; `git rev-parse --show-toplevel`
failing outright is what catches `.git` existing as a directory but holding no working
repository — empty, or otherwise missing the state a real checkout always leaves there —
with no `.git` at all (a source tarball, or this tree nested inside another repository's
own working tree with none of its own) caught earlier still, by the identification above
failing to even read it, before `git rev-list --count HEAD` is ever run; its own top level
resolving to a directory other than
this root is caught next; a shallow clone answers `git rev-parse --is-shallow-repository`
with exit `0` and the string `"true"`, and is caught by that answer differing from the
literal `"false"` rather than by any non-zero exit; and only a repository with no commits
yet reaches `git rev-list --count HEAD` itself failing. Each of these throws a
`GradleException` naming the git call and the reason rather than falling back to `1`,
because a `versionCode` of `1` is either refused by a phone already holding a higher one
or, worse, accepted and mistaken for an old build. The scheme is Helm's own, applied here
as the first case of the owner's rule that where two projects solve one problem
differently, Helm's way is the default (`Helm/Scripts/package-app.sh:70` — outside this
tree). The number is monotonic only while the commits under the pushed `main` are never
rewritten; nothing in this build detects a rebase or a force-push, so that has to hold by
discipline. Before this scheme, the number lived in a tracked file the packaging task's
`doLast` rewrote on every build; that rewrite dirtied the tree on ten of the last
forty-two commits before the file was removed, which is the anti-pattern the commit count
replaces.

The assembled APK is copied into `builds/` at the project root under the name
`consigliere-<version>-<build>-<variant>.apk` — `app/build.gradle.kts:686` registers the
copy task, `:690` names the file, and `:693-694` binds it to `assemble*`. The directory is
ignored by git (`.gitignore:12`), because a build's APK is large enough that the history
should not carry one.

Gradle's install tasks act on every device currently attached: with several plugged in
and no `ANDROID_SERIAL` in the environment, one `installDebug` reaches all of them at
once. The variable is Gradle's own and not a project setting —
`command grep -c ANDROID_SERIAL app/build.gradle.kts` prints `0`.

The repository carries no git tags at all (`git tag | wc -l` prints `0`), so `val
appVersion` in `app/build.gradle.kts` is the only release number written down; the build
number is not written down anywhere, being counted afresh from `HEAD` at every
configuration. What a tag would look like is not decided here: `CLAUDE.md:94` orders that
the scheme be agreed with the owner before the first release, and that order — not a
scheme invented in this document — is where the answer belongs once it exists.

The release variant's `signingConfig` is `signingConfigs.getByName("debug")`
(`app/build.gradle.kts:554`) — there is no keystore in the tree and none in the history
(`find . -iname '*.jks' -o -iname '*.keystore' -o -iname 'keystore*'` excluding
`build/` and `.claude/`, and `git log --all --name-only` filtered on `.jks`/`.keystore`,
are both silent), so nothing secret has ever been committed. What the silence does not
establish is that no secret exists under another name. The app's identity is today the
machine's own `~/.android/debug.keystore`, a file that lives outside the repository and
outside its history, so any future update depends on it. Whether to make a release key
or keep the debug identity is the owner's decision.

There is no `LICENSE` file in the tree. The two font families are
under the SIL Open Font Licence, and its text for each sits in
`app/src/main/assets/licenses/` (`OFL-GolosText.txt`, `OFL-IBMPlexMono.txt`).

## What else to read

Two documents stand beside this one in the root of the tree:

- `README.md` — what Mafia is, what it needs, and how it is built and installed.
- `CLAUDE.md` — the commands, what to do before a change, and what not to do with the
  reason it breaks. It is the imperative half of this document.

One addition is declared:

- `MOTION_SPEC.md` — motion: what motion the application has, why it writes none itself,
  what was handed to the system when the reference screens became separate activities,
  the four rules by which motion is chosen, the spring table whose source file no longer
  exists, and the one question left open — the phases of a game inside `MainActivity`.

`docs/` holds the working papers, more detailed than this file wherever they overlap it
and not kept in step with it — the list is the command that reads it, not a count written
here:

```bash
find docs -type f -name '*.md' -not -path '*/.claude/*' | sort
```

Among them, `docs/specs/2026-08-31-phrasebook.md` is cited from production
code rather than only from another document —
`app/src/main/kotlin/me/strlnkv/mafia/app/night/NightQuestions.kt:25` — so a reader who
follows that citation arrives at a file this section used to leave out.

`docs/design/` is the drawn form of the screens, and `screens.html` is one file among
several there:

```bash
find docs/design -type f | sort
```

The rest of the directory is the icon set and the other drawn pages beside the screens
themselves.
