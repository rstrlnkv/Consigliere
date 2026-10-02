# Mafia — how to work here

Orders, each with the address of its reason. `ARCHITECTURE.md` describes how Mafia is built and `MOTION_SPEC.md`, its declared addition, describes its motion; nothing here repeats them; a rule without a reason is litter, delete it. After an arrow, § X is a heading of `ARCHITECTURE.md` or of one of its pages, a sign after the name `MOTION_SPEC.md` names a heading there, and a backticked file's doc comment holds the reason.

## Commands

- Run `./gradlew test lint`, never `test` alone, before a commit and before any build handed to a person → § Why test and lint run together.
- Set `ANDROID_SERIAL=<serial>` before any Gradle install task, and install only the debug variant on the owner's phone → § Which device an install reaches.
- Take a built APK from `builds/` at the project root → § Where a built APK lands.
- Read the shipping version with `command grep -n 'val appVersion' app/build.gradle.kts` → § The version and the build number.
- Give any count of the tree as the command that counts it, as `command grep -rh '@Test' <module>/src/test --include='*.kt' | wc -l` counts the checks → § How these pages are kept.
- Exclude `.claude/worktrees/` and `build/` from every `find` and `grep -r` taken from the tree root → `DocAddresses.kt`.
- Ask "what happens if" with `./gradlew :engine:play`, through the same `Game` facade the application uses, and move into a check what the bench answered twice → § The engine plays without the application.
- Grow the archive corpus by adding a seed to the list in `ArchiveCorpusTest.kt` and running `./gradlew :engine:record` → § The layers of engine checking.
- Do not run the suite with `RECORD=1` to make a corpus check pass; re-record deliberately, in its own commit, and say in the message what changed and why the old reading was wrong → `ArchiveCorpusTest.kt`.
- Measure the dealing screen with `uiautomator dump`, never with a screenshot → § Measuring on a device.
- Accept any movement on a release build, never on a debug one → MOTION_SPEC.md § Measuring motion.
- Take a movement's duration from `dumpsys gfxinfo <package> framestats` rather than deriving it → MOTION_SPEC.md § Measuring motion.
- Set the device's geometry and read it back inside the command that takes the measurement, and calibrate a screenshot ruler on an element whose size is a constant → § Measuring on a device.
- Drive one phone from one session, and put parallel work in `git worktree` copies, each with a `local.properties` of its own → § Measuring on a device.
- Do not type into this app with `adb shell input text` → § Measuring on a device.
- Touch no other application's data and none of the phone's settings while measuring, and say out loud before clearing this app's data or reinstalling rather than updating → § The only copy of the archive.

## Before you touch the code

- Work in this tree goes through lead — Use lead: and the task; keep the superpowers skills for thinking, never run a plan through subagent-driven-development or executing-plans, and put a spec or plan in docs/specs, never in docs/superpowers → § What else to read.
- Read `ARCHITECTURE.md` before changing the code and `MOTION_SPEC.md` before changing anything about animation → § What else to read.
- Walk a document backwards: list what it declares, then look for each item in the code → § How these pages are kept.
- Ask why a rule forbids a thing, not whether the thing is allowed → MOTION_SPEC.md § What is refused, and why.
- Look for the line about this thing first when an edit is being made "by the rule" → § How these pages are kept.
- Take the layout, the sizes and the states from a mock-up, and modality, motion and layers from the code → § The drawn screens.
- Check what a rule is derived from, not only the derivation, and state a conclusion drawn from a picture as a testable prediction, not as a rule → MOTION_SPEC.md § What is refused, and why.
- Ask what makes the neighbour different when something next door already does what you are about to build → MOTION_SPEC.md § What was handed to the system.
- Do not name a set by what its members happen to do → MOTION_SPEC.md § How motion is chosen.
- Prove a check can fail before believing it passed: make the change it exists to catch, require the red without `--rerun-tasks`, and undo the mutation from a copy of the file, never with `git checkout` → § What makes a check.
- Read the message of a red test before rolling anything back → § What makes a check.
- Ask what stores a value before designing anything that needs one stored → § A game is a list of events.
- Do not weigh an idea by the arithmetic it saves the host, and ask whether it is about rules or about hosting before pricing it by the screens it adds → § What an idea costs.

## What not to do, and what breaks if you do

- Do not put `android.*` into `:engine`, and do not name a dependency whose coordinates carry the word `android`, in any case, in `engine/build.gradle.kts` → § The engine knows no Android.
- Do not add a caller of `NightResolver`, `VoteResolver`, `WinChecker` or `NightPlanner` inside `:app` without entering it, with its reason, in `ArchitectureTest.kt` → § Who may call the rules.
- Do not restate the engine's ordering in the interface: read the stages from `NightResolver.kt`, ask `NightPlanner.plan` for the order and `NightPlanner.introOrder` for the introduction → `NightPlanner.kt`.
- Do not let common code import a screen package, and put a borrowed word in a common place instead of borrowing it back → `ArchitectureTest.kt`.
- Raise `Engine.SCHEMA_VERSION` on a new event type, never on a new field with a default, and never move it to make a check pass → § A game is a list of events.
- Write one event per press of the host → § A game is a list of events.
- Keep each of the three positions on bad input inside its own layer → § Three positions on errors.
- Delete a warning that a shape of input has made unreachable, and keep the facade's refusal → § Three positions on errors.
- Never show a field that was filled for determinism as a fact → § A game is a list of events.
- Do not build the Room database with `fallbackToDestructiveMigration`, and do not leave a schema change unmigrated → § Room and its migrations.
- Do not put `remember(key) { mutableStateOf(...) }` next to an effect keyed on something else → § A state keyed apart from its effect.
- Do not annotate an enum with `@Serializable` → § A game is a list of events.
- Do not reach for a JUnit 5 construct in `:data` → § How the checking is arranged.
- Resume a game from `MainActivity`, never from the archive → § Reference screens are separate activities, game screens are states of one.
- Set a window up through `MafiaWindow.kt`, and pass `SeatGridForm` into the seat grid from outside → § The layout of the game screens is computed ahead and identically, § Reference screens are separate activities, game screens are states of one.
- Let the drawing side yield when a predicted remainder meets a real one → `SeatGridMetrics.kt`.
- Give the bottom margin to the scroll as `contentPadding`, never to the column around it, and give a shared ruler to whatever is found without looking → § The layout of the game screens is computed ahead and identically.
- Set every surface role of the colour scheme or none → `Theme.kt`.
- Do not remove or narrow `FLAG_SECURE` on the dealing screen → `DealScreen.kt`.
- Refuse motion that is merely pretty, and admit it only where it reports a change of state or joins two screens → MOTION_SPEC.md § How motion is chosen.
- Leave the reference activities without a back handler and never create one to draw something; keep a handler only where it has something to pop, and let it pop silently → MOTION_SPEC.md § What was read, and what follows from it.
- Never put motion between a press and its answer, and do not vibrate beyond what is needed → MOTION_SPEC.md § What is refused, and why.
- Never animate the role reveal, on the deal or on a long press → MOTION_SPEC.md § What is refused, and why.
- Add no light that carries no message → MOTION_SPEC.md § What is refused, and why.
- Do not animate a thing that did not happen → MOTION_SPEC.md § What is refused, and why.
- Leave the game screens on `defaultSpatial` 0.8/380 if motion returns, and keep a key on every list item → MOTION_SPEC.md § How motion is chosen, MOTION_SPEC.md § What was read, and what follows from it.
- Set `visibilityThreshold` yourself whenever the animated number is normalised, put it on the spring and not on the `Animatable`, and edit it and the stiffness together from measurement → MOTION_SPEC.md § Measuring motion.
- Do not put opacity on a spring with bounce → MOTION_SPEC.md § How motion is chosen.
- Do not open a proposal that needs motion with a screen → MOTION_SPEC.md § What was handed to the system.
- Assert about structure and never about a value, and do not pin a constant in a check → § What makes a check.
- Anchor a source assertion on the call or the branch, never on a bare name → § What makes a check.
- Give a source check a canary, and declare its files as Gradle inputs with `inputs.files` or `inputs.dir` → § Checks that read the source.
- Close a rule that no type can express with a registry check written as "do this", enumerating who may, and reject a check that needs a list of exceptions → § Registries instead of a promise.
- Give a check about a group to the group, and catch a mechanism nobody wired with a check on the caller → § What makes a check.
- Write the shared step of a check once in one object, take a value from its declaration, and judge a merge of duplicates by what would drift, not by the line count → § What makes a check.
- Accept motion by what is in the window, not by how much changed in it, and measure the movement next to the one complained about before fixing either → MOTION_SPEC.md § Measuring motion.
- Log the animated quantity when an edit that should have helped did not, and check the behaviour rather than the input → MOTION_SPEC.md § Measuring motion.
- Measure a row of text rather than multiplying `lineHeight` by the rows, and accept a gesture from every area it can start in → § Measuring on a device.

## Where things go

- Take an English term for this game from the engine's own ids and nowhere else → § The engine's ids are the vocabulary.
- Put visible text beside the screen that shows it, in both string packs; take a plural from a `<plurals>` element through `countingResources()`, never through `LocalContext.current.resources`, and a gendered form from `Gendered.kt` → § Visible text and its language.
- Give a new screen of `MainActivity` a `Screen` declaration in `AppState.kt` and a saved name → `ScreenSaverTest.kt`.
- Keep debug tooling in the `app/src/debug` source set and reach it by name → `DebugDoor.kt`.
- Write an order here and a description in `ARCHITECTURE.md` → § How these pages are kept.
- Keep a name in these documents only while the tree has it, write a member as `Type.member` when you want it checked, and never write a count into prose → `DocAddressTest.kt`.

## Shipping — what a person does, not a role

- Do not hand-edit a build number anywhere, and do not add a file for it back → § The version and the build number.
- Never rebase or force-push a branch that has reached the owner's phone, and say so if one has to → § The version and the build number.
- Do not weaken the failure in `app/build.gradle.kts:489-499` to return `1` when `git rev-list` fails → § The version and the build number.
- Agree the tag and release scheme with the owner before the first release → § Tags and the first release.
- Treat a change that would alter the outcome of an archived game as a conversation, not as an edit to an expected file → `ArchiveCorpusTest.kt`.
- Do not revert a commit whose message records the owner's decision → § A commit that records a refusal.
