# How the checking is arranged

The checking is `test` together with `lint`, over every module `settings.gradle.kts` includes, and they do not share one test
framework: `:engine` and `:app` run on JUnit 5, while `:data` runs JUnit 4 with Robolectric —
`command grep -n useJUnitPlatform engine/build.gradle.kts app/build.gradle.kts data/build.gradle.kts`
names the build files that switch to the JUnit Platform. A JUnit 5 construct therefore
compiles in the modules on JUnit 5 and not in `:data`, and the failure reads as a missing dependency
rather than as a wrong framework.

The number of checks is a count rather than a constant:

```bash
for m in engine data app; do
  echo "$m $(command grep -rh '@Test' $m/src/test --include='*.kt' | wc -l)"
done
```

## Why test and lint run together

The tests run on the JVM, where `android.*` is a stub, so a call that does not exist at
`minSdk` is invisible to them by construction. That is how `Activity.getDisplay()`, an API 30
call, reached a tree at `minSdk 26` with the suite green; lint is what said so.
`app/src/test/kotlin/me/strlnkv/mafia/app/ApiLevelTest.kt` guards the same danger for
`java.time` on the JVM side of `test`.

Lint's two translation checks need no configuration to be felt: `MissingTranslation`
ships here as an error and `ExtraTranslation` as a fatal, so a key that stands in one of
the two packs and not in the other aborts `./gradlew test lint` by itself, while
`StringFormatCount` is raised by hand at `app/build.gradle.kts:565` precisely because it,
unlike those two, ships as a warning that reaches the report without failing the build.

## The layers of engine checking

Each layer answers its own question and none replaces its neighbour. The order is not
accidental: cheap and narrow at the top, expensive and broad at the bottom.

| layer | question | cost |
|---|---|---|
| rules — the `*Test` files in `engine/src/test/kotlin/me/strlnkv/mafia/engine/` | is one rule right | changes together with the rule |
| legal fuzzing — `engine/src/test/kotlin/me/strlnkv/mafia/engine/GameFuzzTest.kt` | does every game end, does the archive survive | a run of games per seed (`GameFuzzTest.kt:15`); malformed input is invisible to it by construction |
| invariants — `engine/src/test/kotlin/me/strlnkv/mafia/engine/InvariantFuzzTest.kt` | do the properties hold at every step rather than at the end | a run of games (`InvariantFuzzTest.kt:289`); the properties are the numbered comments in `checkStep`, not a count written here: `awk 'NR>=54&&NR<=122' engine/src/test/kotlin/me/strlnkv/mafia/engine/InvariantFuzzTest.kt \| command grep -cE '^\s+// [0-9]+\.'` |
| hostile fuzzing — `engine/src/test/kotlin/me/strlnkv/mafia/engine/FacadeFuzzTest.kt` | does the facade refuse rather than fall over | a run of seeds (`FacadeFuzzTest.kt:148`), of which the ones that produce a genuinely illegal request must be refused — the floor is `FacadeFuzzTest.kt:61`; the loop leaves early on a seed that is not night, has nothing to spoil, or spoils into something legal |
| fuzz coverage — `engine/src/test/kotlin/me/strlnkv/mafia/engine/FuzzCoverageTest.kt` | does its own run reach every role, action and day outcome | a run of games (`FuzzCoverageTest.kt:178`), counted inside its own loop — a neighbour that narrows its roster does not turn this layer red |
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
narrowing a neighbour's roster leaves this layer green.

The corpus is not replaceable by fuzzing: fuzzing plays games with today's engine, so if
the fold drifts the fuzzing drifts with it and stays green. An archived game was recorded
once and its right answer is known in advance, which makes the corpus the only layer that
catches a silent change of meaning in old records. It grows by addition — the `record`
task in `engine/build.gradle.kts` refuses to overwrite a recording that already exists, so
the corpus does not move with every build. A recording written at a version older than
`Engine.SCHEMA_VERSION` that still folds the same is the layer working, not the layer being
stale; `ls engine/src/test/resources/corpus` lists what it holds. Widening it is a decision
about how much of a frozen layer is worth freezing, made by adding a seed to the list in
`engine/src/test/kotlin/me/strlnkv/mafia/engine/ArchiveCorpusTest.kt` and running
`./gradlew :engine:record`, which adds without touching what is there.

## The engine plays without the application

`:engine` is clean Kotlin, so a game can be played inside it in a second. The bench is
`engine/src/test/kotlin/me/strlnkv/mafia/engine/play/`, and `engine/build.gradle.kts`
registers the `JavaExec` tasks that run outside the suite: `./gradlew :engine:play` and
`./gradlew :engine:record`.

`Table` assembles a table by listing "seat — role", the night is written in the words of
what happens, and the state is read back as a transcript. Every move goes through the
same `Game` facade the application uses, since a bench that bypassed the facade would
show a different game than the one played; `nightRaw` and `claimRaw` exist to demonstrate
what the facade lets through, declared in
`engine/src/test/kotlin/me/strlnkv/mafia/engine/play/Table.kt:82,117` and called from
`engine/src/test/kotlin/me/strlnkv/mafia/engine/play/NightDoorTest.kt:41,67,89,110` and
`engine/src/test/kotlin/me/strlnkv/mafia/engine/play/DuplicateRolesTest.kt:172`. The `play` task
asserts nothing — it prints and stays quiet, which is the shape of an answer to "what
happens if", where the expected value is not yet known. A question the bench has answered
twice has an expected value by then, and from then on it belongs in a check. The bench lives
in the test sources deliberately: it adds nothing to the engine and stays out of the
application build.

## What makes a check

A check that has never been seen red is not yet a check. The proof is a mutation — the
change the check exists to catch — and the red has to arrive without `--rerun-tasks`: a red
that needs the flag means the task did not notice the change by itself, which is a missing
input declaration and not a working check. Moving a call to where somebody will one day move
it catches more than removing it. The mutated file is restored from a copy, because
`git checkout` on its path restores to `HEAD` and also erases the unsaved edit being tested.

A red test is read before anything is rolled back: "the test is red" and "the edit is
wrong" are different statements, and tests once saying "expected X, got X−2" confirmed
that an edit had done exactly what it meant to.

A check asserts about structure and not about a value. A green test on quantities can pass
by luck; the sentence that holds is "both branches do the same work" rather than "the
answer arrived in time". A constant pinned in a check goes red on any lawful edit and stays
silent when compatibility actually breaks, which is why a check reads
`Engine.SCHEMA_VERSION` rather than the number it currently holds, and why a value a check
needs is taken from its declaration: if changing a quantity breaks nothing, nothing stands
on it.

A source assertion is anchored on the call or the branch, never on a bare name. A substring
has superstrings: `unregisterContentObserver` kept a check green over a removed subscription,
exactly as `tile.noteShort` kept one green over a switched-off substitution.

A check about a group belongs to the group. A check of one half of a duplicated decision
confirms its own half however far the halves have drifted, so both halves are driven to the
same state and one answer is required. A mechanism nobody wired is caught by a check on the
caller, because a test on the callee passes with no caller at all; mechanisms
were built, covered and dead that way.

A step several checks share is written once, in one object, and a merge of duplicates is
judged by what would drift rather than by the line count: copies of one correct loop do
not err, they diverge, and a merged file that comes out longer can still remove the copies
that would have drifted.

## Checks that read the source

A check that reads source text from disk is green over everything when it finds no source,
so each one carries a canary, and the root it reads from resolves on a miss to a path that
cannot exist and fails loudly rather than reading nothing;
`app/src/test/kotlin/me/strlnkv/mafia/app/AppSourceTree.kt` is that root for the checks of
`:app`. The files such a check reads are declared as inputs of the test task with
`inputs.files` or `inputs.dir`, in the `tasks.withType<Test>` block of `app/build.gradle.kts`.
`dependsOn` is an ordering and not an input declaration: under it tests reading files
from disk passed while never running, because an edit to what they read left the task
up to date.

## Measuring on a device

The accessibility tree is taken with `uiautomator dump`. There are no endless animations
left in the application, so system animations need not be silenced for the dump to
settle. The dealing screen sets `FLAG_SECURE`, and the acquaintance night of a manual deal
is drawn inside it (`IntroNight` in `app/src/main/kotlin/me/strlnkv/mafia/app/deal/DealScreen.kt`),
so a screenshot of either comes out black and both can be measured only through the tree.
On the owner's phone `screenrecord` is blocked by the manufacturer, which is a fact about
that one device and is recorded here because nothing on the build machine prints it.

A measurement's conditions include the device's geometry. A session tidying the phone back
to its defaults does not spoil a neighbour's run, it swaps the neighbour's conditions, so a
geometry set in one command and measured in the next is not the geometry measured. The two
density readings differ as well: `dumpsys display` reports the physical density and
`wm density` the effective one, and an override between them once made every earlier
estimate low by the ratio of the two. A screenshot ruler is only as good as the element it
is calibrated on, which is why that element is one whose size is a constant.

One phone answers one session. Two sessions on one phone return garbage rather than half a
result — taps land on the wrong screen, letters appear in fields by themselves, the app
restarts mid-check. Parallel work therefore lives in `git worktree` copies, and each copy
needs a `local.properties` of its own: the file is ignored by git, and without it Gradle
stops before the first line of code.

`adb shell input text` throws on Cyrillic in the shell, and focusing a field in this app
scrolls the list by several hundred pixels, so coordinates taken before the keyboard opened
glue several fields into one.

A row of text is a measurement, not `lineHeight` times the number of rows: the faces' own
metrics beat the declaration in both directions, Golos Text drawing under it and IBM Plex
Mono over it. A gesture is accepted only once it works from every area it can start in: the
sheet's drag once hung on its handle, so swipes from the list and the handle closed it
while one from its header, a third of its height, did not.
