# Architecture

A short map for someone reading the code for the first time.

## Bird's-eye view

Mafia is an Android app for the host of the tabletop game: it deals roles, runs the
night, resolves votes and keeps an archive. One person uses one phone, and the app makes
no network request. The game's rules live in a plain Kotlin module that knows nothing of
Android; a storage module keeps the club's data; the app module draws the screens.

```
:engine   rules, events, the fold      (JVM only)
:data     Room, DataStore, export      (Android library, exports :engine)
:app      screens, theme, activities   (depends on :data)
```

`settings.gradle.kts` names the three modules.

## The modules

**`:engine`** (`engine/src/main/kotlin/me/strlnkv/mafia/engine/`) owns the rules. `Game.kt`
is the facade the app talks to; `GameEvent.kt` declares the events; `GameReducer.kt` folds
them into `GameState.kt`. The night is `NightPlanner.kt` (order) and `NightResolver.kt`
(outcome), voting is `VoteResolver.kt`, the end of a game `WinChecker.kt`; roles are in
`Role.kt` and `RoleCatalog.kt`; `EventCodec.kt` writes and reads the log as JSON.

**`:data`** (`data/src/main/kotlin/me/strlnkv/mafia/data/`) owns what survives a restart:
the Room database (`MafiaDatabase.kt`, `Migrations.kt`, the `*Dao.kt` and `*Entity.kt`
files), preferences (`HostSettings.kt`, `SettingsRepository.kt`) and the JSON export and
import of the whole archive (`DataExport.kt`, `DataImport.kt`). It declares
`api(project(":engine"))` in `data/build.gradle.kts`, so `:app` sees the engine through it.

**`:app`** (`app/src/main/kotlin/me/strlnkv/mafia/app/`) owns what is drawn. `MainActivity.kt`
hosts the game screens as states of one activity (`AppState.kt` lists them); the
reference screens (settings, club, archive, statistics, roles) are activities of their
own. Each screen has its package: `main`, `setup`, `deal`, `night`, `vote`, `over`,
`club`, `archive`, `stats`, `roles`, `settings`; `theme` and `common` are shared.

## Where things live

- Visible text: `app/src/main/res/values/` (English, the default) and
  `app/src/main/res/values-ru/` (Russian), one pack file per screen in each.
- Fonts: `app/src/main/res/font/`; their licences in `app/src/main/assets/licenses/`.
- Database schemas, one file per version: `data/schemas/me.strlnkv.mafia.data.MafiaDatabase/`.
- Built APKs land in `builds/` at the root (not in the history).
- Debug-only tooling: the `app/src/debug` source set.

## Invariants

- **The engine knows no Android.** `engine/build.gradle.kts` applies only the JVM and
  serialization plugins; `engine/src/test/kotlin/me/strlnkv/mafia/engine/PurityTest.kt`
  fails on an `import android` in the engine or on `android` in that build file.
- **A game is a list of events.** No game state is stored: the archive keeps the event
  log and `GameState` is its fold. One press of the host writes one event; undo drops
  the last event. `Engine.SCHEMA_VERSION` (`engine/src/main/kotlin/me/strlnkv/mafia/engine/Engine.kt`)
  rises when a new event type is added, never for a new field with a default, so an old
  log still reads.
- **Screens do not call the rules directly**, except from the files that
  `app/src/test/kotlin/me/strlnkv/mafia/app/ArchitectureTest.kt` lists for
  `NightResolver`, `VoteResolver`, `WinChecker` and `NightPlanner`, each with its reason.
  A new caller is a decision recorded there.
- **Room migrations are written by hand.** The database is never built with
  `fallbackToDestructiveMigration`, because the archive exists nowhere else; every schema
  change has a migration in `Migrations.kt` and a frozen schema file.
- **Offline.** The app makes no network request; the club's history is excluded from
  cloud backup.

## Checking

`./gradlew test lint` runs the unit tests of all three modules and Android lint; run both
together, because the JVM tests stub `android.*` and only lint sees the API level.
