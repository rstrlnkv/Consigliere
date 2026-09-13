# Mafia — motion

What motion the application has and how it is chosen. It is a declared addition to
`ARCHITECTURE.md`, which names it. The orders that came out of the same analysis — what
is refused and why — live in `CLAUDE.md`; the editions that failed are recorded with the
roles that meet them.

Several source files cite this document by a section number that belongs to an earlier
edition, `MOTION_SPEC.md §10`, and two cite motion groups `A8` and `A14` that were
removed together with the edition that defined them. This document carries named sections
and no numbers, so those citations point at nothing:

```
app/src/main/AndroidManifest.xml:35
app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt:6
app/src/main/kotlin/me/strlnkv/mafia/app/settings/SettingsActivity.kt:248
app/src/debug/kotlin/me/strlnkv/mafia/app/debug/DebugActivity.kt:173
app/src/test/kotlin/me/strlnkv/mafia/app/settings/AboutFactsTest.kt:135
app/src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt:275
app/src/main/kotlin/me/strlnkv/mafia/app/common/SpeechTimer.kt:64
```

## The state of it

The application writes no line of animation. Motion between the reference screens is
drawn by the system, because those screens are separate activities and Android 16's
cross-activity predictive-back transitions are on by default. Inside `MainActivity` there
is no motion at all, and how to move the phases of a game is an open question.

The removal was physical rather than switched off:

```bash
ls app/src/main/kotlin/me/strlnkv/mafia/app/theme/
command grep -rn 'MotionScheme\|expressive()' app/src/main/ | wc -l
command grep -rni 'reducemotion' app/src/main/ | wc -l
command grep -rn 'PredictiveBackHandler\|SeekableTransitionState\|rememberTransition' \
  app/src/main/ | wc -l
```

`app/src/test/kotlin/me/strlnkv/mafia/app/theme/NoMotionTest.kt` is the gate back. Its
first test lists nineteen Compose calls that start motion — `animateDpAsState(`,
`animateFloatAsState(`, `animateIntAsState(`, `animateColorAsState(`,
`animateContentSize(`, `AnimatedContent(`, `AnimatedVisibility(`, `Crossfade(`,
`Animatable(`, `updateTransition(`, `rememberTransition(`, `rememberInfiniteTransition(`,
`SeekableTransitionState(`, `PredictiveBackHandler(`, `animateTo(`, `spring(`, `tween(`,
`keyframes(`, `snap(` — and fails on the first one it finds in `:app`, read from both
`app/src/main/kotlin` and `app/src/debug/kotlin` (`AppSourceTree.appFiles()`). Its second test
asserts that four deleted files stay deleted:

```
app/src/main/kotlin/me/strlnkv/mafia/app/theme/Motion.kt
app/src/main/kotlin/me/strlnkv/mafia/app/theme/ReduceMotion.kt
app/src/main/kotlin/me/strlnkv/mafia/app/common/ScreenTransitions.kt
app/src/main/kotlin/me/strlnkv/mafia/app/common/ScreenMotion.kt
```

and that four names stay absent — `MafiaSpring`, `motionSpec`, `LocalReduceMotion`,
`MafiaMotionSteps`. Comments are stripped before matching, so writing about the removed
motion in KDoc is legal while calling it is not. The list carries no exceptions on
purpose: dragging a sheet or a chip does not count as motion, because those follow the
finger — a fraction of the path added by the gesture, with no spring settling it — and
they call none of the nineteen.

## What was read, and what follows from it

The analysis cites six pages of Android documentation. Their content is not verifiable
against the tree; what is verifiable is what the code did with the decisive one.

The decisive line is that an `OnBackPressedCallback` or `OnBackInvokedCallback` at
`PRIORITY_DEFAULT` or `PRIORITY_OVERLAY` stops the predictive-back animations from
running, leaving the application to handle the back event itself.
`PRIORITY_SYSTEM_NAVIGATION_OBSERVER`, from Android 16, does not consume the event, and
navigation cannot be built on it either. Alongside it: predictive back and system
animations are enabled by default; intercepting back at the root activity disables the
back-to-home animation, and intercepting it at an activity disables the cross-activity
one; for applications targeting API 36 the back-to-home, cross-task and cross-activity
animations are on by default, `onBackPressed` is no longer called and `KEYCODE_BACK` is
no longer dispatched.

From that follows the sentence the whole present shape grows out of: **there is no system
return animation inside a single Activity.** Back-to-home, cross-task and cross-activity
are transitions between tasks and activities, and the application had one activity with
screens inside it. So the choice lay between two things — the application draws the
return itself, leading the screen by the finger, which was attempted five times and broke
five times; or the application leaves the gesture alone, in which case the system plays
back-to-home by itself and, inside the application, a handler pops a screen off the stack
while the motion is played by the *consequence* rather than by the gesture. The second
was taken.

Two of the pages also fixed the choice of API for the day motion returns:
`AnimatedVisibility` for appearance, `AnimatedContent` for a change of content,
`animate*AsState` for a single value, `updateTransition` for dependent values,
`animateItem()` for lists, `Animatable` for a gesture; and for lists, a key per item is
what makes `animateItem()` work.

## How motion is chosen

The host works fast, in half-darkness, often one-handed. Motion is admissible when it
*reports a change of state* or *joins two screens*; anything merely pretty is refused,
and the refusals with their reasons are orders, so they live in `CLAUDE.md`.

Four rules come out of the documentation, and they agreed with the visual system's own
section on motion:

1. **Position and size take a spatial spring, colour and opacity an effects spring.** A
   spatial scheme may change shape or bounds and an effects scheme does not; overshoot
   reads as mass, and opacity has no mass.
2. **The scheme is `expressive()`, and only on screens seen in light.** Expressive is for
   prominent elements and hero interactions, standard for utilitarian recurring ones. The
   game screens are recurring by definition, yet the project had already set them to
   `defaultSpatial` at 0.8/380 by the owner's decision, and in darkness a
   one-and-a-half-percent overshoot is invisible.
3. **The outgoing screen does not shift.** M3's forward and backward guidance for Android
   has the screens fade as they slide, which reduces the amount of motion.
4. **Feedback comes from system types, and rarely.** Five system haptic constants are in
   use across `:app`: `Confirm` twice, `ContextClick` twice, `LongPress`, `Reject`,
   `SegmentTick`.

A fifth line of the same analysis is an order and lives in `CLAUDE.md`: it concerns
leaving the back gesture alone rather than intercepting it for the sake of an animation.

The spring table below is the settling time to 0.2 %. It was computed by a test and lived
in a file that was deleted along with the motion:

```
app/src/main/kotlin/me/strlnkv/mafia/app/theme/Motion.kt
```

The numbers survive here because their source no longer exists.

| spring | ζ | k | ms |
|---|---|---|---|
| fastSpatial | 0.6 | 800 | 348 |
| defaultSpatial | 0.8 | 380 | 412 |
| fastEffects | 1.0 | 3800 | 138 |
| defaultEffects | 1.0 | 1600 | 212 |
| slowEffects | 1.0 | 800 | 300 |
| slowSettle — the project's own | 1.0 | 500 | 378, about 480 on screen |

## What was handed to the system

The finding came from one observation: in one place the application already had exactly
the animation it wanted — entering the debug screen and coming back. Debug was a separate
Activity and the system drew the transition. The application wrote no animation for it; a
search across the animation APIs returned zero.

The consequence explains five failures at once: there is no system transition inside a
single Activity. Five editions in a row drew by hand what was working by itself next
door.

The owner's decision was that the reference screens become separate activities. That was
done — nine activities in `app/src/main/AndroidManifest.xml` instead of eight branches of
a `when` — and the system draws the transition between them as it did for debug. The
application still writes no animation.

For this document it means that the earlier catalogue of screen, phase and game-entry
transitions is largely unnecessary: those transitions were handed to the system wherever
screens became windows.

## What is left: the phases of a game

Inside `MainActivity` the phases of one game remain — night, night summary, day, vote,
result — and there is no motion there.
`app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt:8-25` names them as `Screen`:
`Main, Seating, TableSetup, Dealing, Night, NightSummary, Vote, GameOver`.

They cannot be split into windows: back does not travel between phases, so this is not
navigation. Motion there would have to be designed afresh, on a different argument — not
"a transition between screens" but "a change of state of one screen". The earlier
catalogue described the first and is therefore of no use here; it was removed together
with the edition it described.
