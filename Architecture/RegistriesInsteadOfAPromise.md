# Registries instead of a promise

A rule that no type can express is closed here by a registry — a test that lists who is
allowed and fails on any new violator. A registry is shaped as a list of who may, rather
than as a prohibition, so a new violator is a diff against a list rather than an argument
about intent. The registries in the tree are the ones this command names:

```bash
command grep -rlnE 'реестр|registry' app/src/test --include='*.kt' | sort
ls app/src/test/kotlin/me/strlnkv/mafia/app/common/CaptionRegistryTest.kt
```

— that second line because `CaptionRegistryTest` is a registry by name and holds no
occurrence of the word. The table is the explanation and not the census, and keeps
only the ones worth walking through in prose:

| registry | what it holds |
|---|---|
| `app/src/test/kotlin/me/strlnkv/mafia/app/common/ButtonRegistryTest.kt` | one filled button per screen; the FAB is a list-screen device |
| `app/src/test/kotlin/me/strlnkv/mafia/app/theme/NoMotionTest.kt` | `:app` contains no call that starts an animation, read from `app/src/main/kotlin` and `app/src/debug/kotlin` |
| `app/src/test/kotlin/me/strlnkv/mafia/app/common/PressFeedbackTest.kt` | every touch target answers; the raw gesture is allowed only where it lists |
| `app/src/test/kotlin/me/strlnkv/mafia/app/common/BackReachTest.kt` | a back arrow on every reference screen and none on the game ones |
| `app/src/test/kotlin/me/strlnkv/mafia/app/common/BottomRowTest.kt` | the bottom row is one line of one geometry |
| `app/src/test/kotlin/me/strlnkv/mafia/app/theme/TypeScaleTest.kt` | the theme's sizes match the table, with no dead steps |
| `app/src/test/kotlin/me/strlnkv/mafia/app/AccessibleTargetsTest.kt` | a drawn button names itself, not only its action |
| `app/src/test/kotlin/me/strlnkv/mafia/app/ScreenSaverTest.kt` | every screen has a saved name |

`BackReachTest` keeps its two lists by hand — which screens carry the arrow and which must
not — and says so in place: whether a file is a reference screen does not follow from its
text. Another check in the same file holds the two lists to that limit: their union must
account for every screen under `app/src/main/kotlin/me/strlnkv/mafia/app/` that draws the
arrow, so a screen that belongs to neither list is a red test rather than a silent gap.

A registry fails on the next violator whoever writes it. A check that needs a list of
exceptions is the opposite shape — a rule with more exceptions than cases is checking
something other than what it is named for, and a list of exceptions lives exactly until the
next file that is not on it.
