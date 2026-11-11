# Mafia — the host's console

An Android app for whoever runs the tabletop game of Mafia: deal the roles, run the
night, resolve the votes, keep the record. One person, one phone, a dark room.

![Version](https://img.shields.io/badge/version-0.2.1-informational)
![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-lightgrey)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-blue)

## Install

The tag `v0.2.1` and a GitHub release of the same name exist, but the release carries
no APK and there is no store listing, so the only way in is to build it and put it on
the phone yourself. The repository is `Consigliere` — the app itself
is labelled «Консильери» on the phone, and this document calls the project Mafia; one
thing, three names, said once here.

You also need an Android SDK on the machine and a `local.properties` pointing
`sdk.dir` at it (or `ANDROID_HOME` in the environment) — Gradle stops before the first
line of code without it, and it is gitignored because it names a path on this machine
and not on the next one.

```bash
git clone https://github.com/rstrlnkv/Consigliere.git && cd Consigliere
ANDROID_SERIAL=<serial> ./gradlew :app:installDebug
```

`ANDROID_SERIAL` is mandatory: without it Gradle installs on every attached device at
once. Install the debug variant — the release one is built for measuring frame rate,
not for daily use; debug and release share one `applicationId` and the release is
signed with the debug config, so either one put over the other is an ordinary in-place
update and the archive survives it.

To keep the package instead of installing it, `./gradlew :app:assembleDebug` leaves it
in `builds/` at the project root as `consigliere-<version>-<build>-<variant>.apk`, so
the version and the build are readable off the name and two builds sit side by side.
That folder is not in the history.

## Features

- **Sets up the table** — seating by list, or by a picture of the table for up to
  sixteen players (past that no shape holds it, so the list is the only view), the
  roster of roles, the rules of the evening: foul threshold, whether the first night
  is an introduction, whether the first day votes, whether the city may refuse to
  vote.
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
  gong — a tone and a vibration together — at the end.
- **Remembers** — a club of players, an archive of evenings, statistics, and the
  host's own roles. The roles from the standard box are built in; custom ones are
  written in the role editor, and a built-in one that was edited can be returned to
  its original.
- **Exports and reads back its own data** — the club, the archive and the custom
  roles write out to one JSON file from Settings, and the same screen reads that
  file back, replacing what is on the phone.

## Requirements

Android 8.0 (API 26) or later — `minSdk = 26`; built against `compileSdk = 37`.

Offline by construction: the app itself makes no network request of any kind, and the
club's history is excluded from cloud backup — a transfer to a new phone carries it
across, and nothing else does. Two doors still let the host send or bring in data
himself: the system mail composer for feedback, and the system file picker for
exporting and importing the archive; neither is the app reaching the network on its
own. The manifest declares one permission, `android.permission.VIBRATE`, for the
vibration half of the gong at the end of a speech; it is granted with the install and
asks nothing.

The interface speaks the phone's language: English is the project's primary language
and the shipped default, held in `app/src/main/res/values/`, and Russian sits in
`app/src/main/res/values-ru/` — a pack file per screen in each — so a phone matching
neither reads English. The migration onto that mechanism is finished: every screen's
visible text lives in a pack in both source sets, and only word-shaping code —
declension rules, a transliteration table, and the samples a type metric is measured
against — is still written in Kotlin.

## Build from source

JDK 21, Gradle 9.7.1 via the wrapper, Kotlin 2.2, AGP 9.3.

```bash
./gradlew test lint     # always both: the JVM tests stub android.*, only lint sees the API level
./gradlew :app:assembleDebug
```

The architecture pages (`<Core>/consigliere/docs/architecture.md`) describe how it is built,
`<Core>/consigliere/CLAUDE.md` says how to work in this tree and why each rule is there.
A [[x]] in a comment names the page `<Core>/consigliere/docs/…/x.md`.

## Licence

The project has no licence file, so no licence is granted; all rights are reserved
until the owner chooses one.

The bundled fonts, Golos Text and IBM Plex Mono, are under the SIL Open Font License
and keep their own terms; the licence text for each sits in
`app/src/main/assets/licenses/`.
