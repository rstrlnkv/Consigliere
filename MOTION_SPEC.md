# Mafia — motion

What motion the application has and how it is chosen. It is a declared addition to
`ARCHITECTURE.md`, which names it. The orders that came out of the same analysis live in
`CLAUDE.md`, and their reasons here; the editions that failed are recorded with the roles
that meet them.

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

`app/src/test/kotlin/me/strlnkv/mafia/app/theme/NoMotionTest.kt` is the gate back. It
fails on the first Compose call that starts motion it finds in `:app`, read from both
`app/src/main/kotlin` and `app/src/debug/kotlin` (`AppSourceTree.appFiles()`), and on any
removed motion file or name coming back; the lists, and why they carry no exception, are its
own. Comments are stripped before matching, so writing about the removed motion in KDoc is
legal while calling it is not.

## What was read, and what follows from it

The analysis cites pages of Android documentation. Their content is not verifiable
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
five times — leading the screen by the finger needs exactly the interception the decisive
line says silences the system, and it also introduces a second source of truth about which
screen is visible; or the application leaves the gesture alone, in which case the system plays
back-to-home by itself and, inside the application, a handler pops a screen off the stack
while the motion is played by the *consequence* rather than by the gesture. The second
was taken.

Some of those pages also fixed the choice of API for the day motion returns:
`AnimatedVisibility` for appearance, `AnimatedContent` for a change of content,
`animate*AsState` for a single value, `updateTransition` for dependent values,
`animateItem()` for lists, `Animatable` for a gesture; and for lists, a key per item is
what makes `animateItem()` work.

## How motion is chosen

The host works fast, in half-darkness, often one-handed. Motion is admissible when it
*reports a change of state* or *joins two screens*; anything merely pretty is refused. The
refusals are orders in `CLAUDE.md`, and their reasons are
`MOTION_SPEC.md § What is refused, and why`.

The rules that follow came out of the documentation, and they agreed with the visual system's own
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
4. **Feedback comes from system types, and rarely.** The constants in use are what
   `command grep -rhoE 'HapticFeedbackType\.[A-Za-z]+' app/src/main/kotlin | sort | uniq -c`
   prints.

The rules group springs by what they move, and that is deliberate. A set named by what its
members happen to do — "the springs that overshoot", used as "the spatial springs" — once
forbade exactly what the first bounce-free surface needed. Physics decides what a spring
does; what it moves is a decision about the surface. The one rule that genuinely follows
from the physics is the first: opacity has no mass, so it takes no spring with bounce.

The spring table is the settling time to 0.2 %. It was computed by a test and lived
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
done — separate activities in `app/src/main/AndroidManifest.xml`
(`command grep -c '<activity' app/src/main/AndroidManifest.xml`) instead of branches of a
`when` — and the system draws the transition between them as it did for debug. The
application still writes no animation.

The screen, phase and game-entry transitions an earlier edition catalogued (readable with
`git show 9ceee15:MOTION_SPEC.md`) were handed to the system wherever screens became
windows.

The question that found it was why the debug screen already moved as wanted when the
screens built to do the same did not; it took one round and removed five editions. The
absence of animation is itself a decision taken after those five, so a proposal that needs
motion starts as a conversation about motion, before any screen is designed around it.

## What is left: the phases of a game

Inside `MainActivity` the phases of one game remain, and there is no motion there. The
screens it shows are the declarations of `Screen` in
`app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt`, the phase screens among them.

They cannot be split into windows: back does not travel between phases, so this is not
navigation. Motion there would have to be designed afresh, on a different argument — not
"a transition between screens" but "a change of state of one screen".

## What is refused, and why

The refusals are older than any table that records them, and a table survives fewer edits
than the reason under it. The shape table that keeps the seat tile from morphing means
nothing until the line under it is read: choosing a tile is an instant inversion, because
the haptic answer and the pixel arrive in the same frame.

That is the first refusal — no motion between a press and its answer. A tile inverts and
answers with the haptic in the same frame, so any spring there is a delay between the finger
and the answer. A vote tally is a fact rather than an event, and a counter running up makes
the host wait for it while reading worse in darkness than a still number; a pause on the
sheriff's or the don's result hides the answer from the host himself; and feedback on every
touch ticks away where he does not want attention drawn, which is why vibration stays at
what is needed.

The role reveal is never animated, on the deal or on a long press: a fraction of a second of
a half-transparent role is visible to the neighbour.

No light is added that carries no message; why light is counted is
`ARCHITECTURE.md § Light is the budget`, and why the ripple is gone,
`ARCHITECTURE.md § Ripple is extinguished whole`. A skeleton or a loading shimmer has nothing to
say, since the snapshot is read before the screen changes, and in darkness a pulsing
skeleton is light for its own sake. The timer has no ring or bar: continuous motion in
darkness pulls the host's attention where the digits, the colour and the gong already carry
the state. Scrolling moves no parallax, scale or background, which is merely pretty and at
120 Hz also expensive, the more so in a debug build, whose slowness
is accounted for in `MOTION_SPEC.md § Measuring motion`. There is no theme
animation and no dynamic colour, there being one theme, dark.

Nothing is animated that did not happen. The layout mode between grid, list and compact
scale is chosen by screen size once per game, so "rebuilding smoothly" would imply it changes
mid-game. A list stands whole from the first frame, because staggering rows in was defect
number one: the same opening looked different each time. Launch is not animated: the
starting window is already the background colour, and every millisecond before the main
screen is waiting. The phases of a game share no element, because they are irreversible:
there is no "same thing" between them, and a container transform would promise a way back.

The premise of a rule is checked as well as its derivation. Physics protects against
arbitrary numbers and not against a false premise: "in darkness the host waits motion out"
put the host in the audience, when he is navigating. A conclusion drawn from a picture is
therefore held as a prediction, which one screenshot refutes together with its premise,
and not as a rule, which outlives the premise it came from.

## Measuring motion

Motion is judged on a release build only. Compose in debug is an order of magnitude slower,
through composition instrumentation, the absence of R8 and the absence of baseline profiles,
so a gesture measured on debug measures the debug build.

A movement's duration is read from `dumpsys gfxinfo <package> framestats`, not derived:
Compose ends a spring on its own velocity threshold before the mathematical settling, and a
model of the settling and the phone once disagreed by about a third of the duration.

When the animated number is normalised — a fraction of the path rather than pixels — the
default `visibilityThreshold` of one hundredth is invisible in pixels but a per cent of the
path, and it once stopped a sheet short of home by a visible margin. The threshold belongs on
the spring specification and not on the `Animatable`: a spring specification carries its own
threshold, which wins under `animateTo` silently, with no error and no warning. Threshold and
stiffness move together and from measurement, because the settling formula knows neither how
Compose ends a spring nor what threshold it was given; lowering the threshold alone once
lengthened a movement by more than half by drawing its last points.

Motion is accepted by what is in the window and not by how much changed in it. The difference
between frames and the amount of ink are two metrics from one hypothesis, that is one metric,
and both passed a name showing neither its beginning nor its end. The movement next to the
one complained about is measured before either is fixed: the complaint named the board
arriving, while the night wizard's ordinary step was torn as well — which is the whole
screen.

When an edit that should have helped did not, the animated quantity is logged. Points
collapsed into one frame are invisible on a still image, and only the log said at what value
the animation stopped. The behaviour is checked rather than the input: reading a setting back
and seeing the right value proves nothing when a cache sits between the value and the
behaviour, and the code's own comment about that cache was false.
