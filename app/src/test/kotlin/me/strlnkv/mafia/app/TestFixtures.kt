package me.strlnkv.mafia.app

import java.time.ZoneId

/**
 * Values several test files used to declare for themselves, kept once. A fixed zone, so
 * a date printed from an instant reads the same on every machine that runs the suite.
 */
internal val TEST_ZONE: ZoneId = ZoneId.of("Europe/Moscow")

/**
 * What a view model's `PLAYER_SAVE_FAILED`/`ARCHIVE_READ_FAILED`-style template falls back to
 * when the caught exception's own `message` is `null`. It is a constructor argument of
 * `ClubViewModel`, `MainViewModel` and `StatsViewModel` (the real word is a string resource),
 * so there is no production value to read: a test double, for the same reason the templates
 * beside it are not the real words.
 */
internal const val REFUSAL_REASON_UNKNOWN = "unknown reason"
