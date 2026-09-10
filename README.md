# Mafia — the host's console

An Android app for whoever runs the tabletop game of Mafia: deal the roles, run the
night, resolve the votes, keep the record. One person, one phone, a dark room.

![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-lightgrey)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-blue)

## Install

There is no release, no tag and no store listing yet, so the only way in is to build
it and put it on the phone yourself:

```bash
git clone <this repository> && cd Mafia
ANDROID_SERIAL=<serial> ./gradlew :app:installDebug
```

`ANDROID_SERIAL` is mandatory. Without it Gradle installs on every attached device at
once, and the debug build is the one to install — a release build put over it replaces
the app whose data directory holds the club archive.

To keep the package instead of installing it, `./gradlew :app:assembleDebug` leaves it
in `builds/` at the project root as `consigliere-<version>-<build>-<variant>.apk`, so
the version and the build are readable off the name and two builds sit side by side.
That folder is not in the history.

## Features

- **Sets up the table** — seating by list or by a picture of the table, the roster of
  roles, the rules of the evening: foul threshold, whether the first night is an
  introduction, whether the first day votes, whether the city may refuse to vote.
- **Deals the roles** — by the app, or by hand when the host dealt cards himself
  (`DealMode.MANUAL` / `APP_DEALS`). The dealing screen sets `FLAG_SECURE`, so neither
  a screenshot nor the task-switcher snapshot shows a role.
- **Runs the night** — wakes the roles in the order the engine gives, collects the
  claims and resolves them as one pipeline (blocks → checks → protection → shots),
  then shows the outcome on a board.
- **Resolves the day** — voting rounds, a runoff, "raise all", and the case where
  nobody voted or the eliminated seat was protected.
- **Keeps the fouls** — by the regulations: a count, the table's threshold, removal;
  a disqualifying foul removes the seat at once, whatever the count. A long press on
  a seat opens its card, and the minute of speech is timed in the day's row, with a
  gong on the vibration motor at the end.
- **Remembers** — a club of players, an archive of evenings, statistics, and the
  host's own roles. Twenty-one roles are built in; custom ones are written in the role
  editor, and a built-in one that was edited can be returned to its original.
- **Exports and reads back its own data** — the club, the archive and the custom
  roles write out to one JSON file from Settings, and the same screen reads that
  file back, replacing what is on the phone.

## Requirements

Android 8.0 (API 26) or later — `minSdk = 26`; built against `compileSdk = 37`.

Offline by construction: the app makes no network request of any kind, and the club's
history is excluded from cloud backup. A transfer to a new phone carries it across;
nothing else does. The manifest declares one permission, `android.permission.VIBRATE`,
for the gong at the end of a speech; it is granted with the install and asks nothing.

The interface is Russian. There is no strings.xml and no localisation mechanism in
the tree — the English words in this file are the engine's own identifiers.

## Build from source

JDK 21, Gradle 9.7 via the wrapper, Kotlin 2.2, AGP 9.3.

```bash
./gradlew test lint     # always both: the JVM tests stub android.*, only lint sees the API level
./gradlew :app:assembleDebug
```

Three modules: `:engine` is the rules in pure Kotlin with no `android.*`, where a game
is a log of events and the state is its fold; `:data` is Room and DataStore; `:app` is
Compose, dark theme only. [ARCHITECTURE.md](ARCHITECTURE.md) describes how it is built,
[CLAUDE.md](CLAUDE.md) says how to work in this tree and why each rule is there.

## Licence

The project has no licence file, so no licence is granted; all rights are reserved
until the owner chooses one.

The bundled fonts, Golos Text and IBM Plex Mono, are under the SIL Open Font License
and keep their own terms.
