# Data

## Room and its migrations

Room's version is declared at `data/src/main/kotlin/me/strlnkv/mafia/data/MafiaDatabase.kt:8`,
its migrations in `data/src/main/kotlin/me/strlnkv/mafia/data/Migrations.kt`. They are
registered through `addMigrations` at `data/src/main/kotlin/me/strlnkv/mafia/data/DataModule.kt:50`.
The schemas are frozen as files, one per version:

```bash
ls data/schemas/me.strlnkv.mafia.data.MafiaDatabase/
```

The database is built without `fallbackToDestructiveMigration`, and the absence is
deliberate: `data/src/main/kotlin/me/strlnkv/mafia/data/DataModule.kt:47` carries the
reason in a comment — the host's archive holds club evenings that exist nowhere else —
and `data/src/test/kotlin/me/strlnkv/mafia/data/PlayerMigrationTest.kt:461` records that
a migration gap is a test failure rather than a wipe.

## The only copy of the archive

The data directory of the installed app holds the only copy of the club's archive: nothing
else holds one. Clearing this app's data, or reinstalling it rather than updating it, deletes
the evenings for good, and the phone measured on is the owner's own, whose other
applications and settings are his.

`android:allowBackup="true"` is declared together with
`android:dataExtractionRules="@xml/data_extraction_rules"`
(`app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/data_extraction_rules.xml`).
The two channels the platform separates are decided separately: cloud backup is
excluded entirely, so `mafia.db` and the DataStore preferences never leave for the
account, while a transfer to a new phone carries `mafia.db` and the preferences across,
because a phone change is the one case the archive has to survive. One edge follows
from that same file: a transfer restoring onto an *older* build hands that build a
schema newer than any of its own migrations, and the absence of
`fallbackToDestructiveMigration`
(`ARCHITECTURE.md § Room and its migrations`) means the app then does not open, rather
than opening with the club's evenings silently gone.

## Settings in DataStore

Settings are DataStore preferences, declared as keys at
`data/src/main/kotlin/me/strlnkv/mafia/data/SettingsRepository.kt:58-73`,
`last_player_count` through `do_not_disturb_offered`. The host-facing shape of
the same settings sits in `data/src/main/kotlin/me/strlnkv/mafia/data/HostSettings.kt`.

## Export and import

`DataExporter`/`DataImport`
(`data/src/main/kotlin/me/strlnkv/mafia/data/DataExport.kt`,
`data/src/main/kotlin/me/strlnkv/mafia/data/DataImport.kt`) are the pair behind the
Settings screen's export and import: one file holds the club, the archived games
(as the exact event text already in `mafia.db`, not reassembled from a decoded
`Game`), the custom roles and the hidden roles. Reading it back is a restore, not a merge,
refused whole on any bad part — the reasons are `DataImport`'s own doc comment.

Validating the file alone is not the whole check: a file with rows of one kind and none of
another would pass every one of the file's own checks and still, on the phone it lands on,
replace the empty kind with nothing. A file empty in every kind
(`ImportProblem.NothingToRestore`) is one of the file's own checks, refused before the
transaction opens. `DataImport` reads how many rows of each kind the phone already holds from
inside the transaction that would wipe them — immediately before the wipe — and refuses to
write at all if the file is empty in a kind the phone is not (`ImportProblem.WouldOnlyErase`,
one per kind). The transaction
returns the refusal rather than throwing it, so a genuine write failure still
reaches the caller as a thrown exception and an erasure refusal never does.
