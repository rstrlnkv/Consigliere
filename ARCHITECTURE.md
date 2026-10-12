# Mafia — architecture

Mafia is a host's console for the tabletop game Mafia: it deals the roles, runs the
night, resolves the votes and keeps the record of a game. One person, one phone, a dark
room, offline, with vibration as the single permission. The program is split into Gradle
modules declared in `settings.gradle.kts` — `:engine`, the rules of the game in plain
Kotlin; `:data`, Room and DataStore; `:app`, a Compose interface in one dark theme. The
application label at `app/src/main/AndroidManifest.xml:13` is the string `app_name`, which
the base pack spells Consigliere, the repository's name, and the Russian pack
«Консильери».

## How these pages are kept

A page holds one subject and the hub links it; a part of that subject is a heading on the
page, and a part pointed at as a subject of its own is a page. A page's H1 is its link text
here and its file name is that H1 in UpperCamelCase. Every heading is unique across the hub,
the pages and `MOTION_SPEC.md`, and a page's line in its group names every heading under its H1.
Whatever names a heading — a page, the hub, `README.md`, a doc comment — writes
it the way `ARCHITECTURE.md § Data`, say, is written, and a heading of the motion document
the same way, as in `MOTION_SPEC.md § How motion is chosen`; `CLAUDE.md` writes the short
form, an arrow and the section sign before a heading of `ARCHITECTURE.md` or of one of its pages,
because its header already says what a sign after an arrow names;
"see X", a quoted heading, "above" and "this document" are not addresses. A reason tied
to one file lives in that file's doc comment, not on a page. A number after the section sign
belongs to a document that numbers its own sections — a working paper named by its path under
`docs/`, or a mock-up under `docs/design/` named by its file or by the word for it — and stands
right beside that name; code writes the sign in no other form, and
`app/src/test/kotlin/me/strlnkv/mafia/app/SectionPointerTest.kt` refuses a comment that does.
A page without a part under its H1 can only be read whole, so it stays inside a ceiling of
its own, the standard's rough size for one page, read as a byte count declared beside the check
in `app/src/test/kotlin/me/strlnkv/mafia/app/DocPagesTest.kt`; a page that has parts is read
by them and is not measured.

These pages describe and `CLAUDE.md` orders. A sentence that tells what to do and why belongs
there, a sentence explaining how something is built belongs here, and holding the two genres
apart is what stops either from being read twice.

A count of the tree is written as the command that counts it —
`command grep -rh '@Test' <module>/src/test --include='*.kt' | wc -l` is the number of
checks — because a figure copied into prose goes stale silently while the command stays
right. For the same reason a name stays in these pages only while the tree has it.

A document is checked by walking it backwards: what it declares is listed first, then each
item is looked for in the code. Reading straight through makes the eye agree with every
paragraph in turn, and that is how a section promising a "do not disturb" offer read for half
a year as a description when it was half a plan. The same blindness runs the other way: a
new thing is compared with no document, including the one that already describes it, which
is how a sheet took a spring the motion document had already chosen for it — so the line
about a thing is looked up before an edit is made "by the rule".

## Where things are

| What a change touches | Where it lives |
|---|---|
| a rule of the game | `engine/src/main/kotlin/me/strlnkv/mafia/engine/` |
| a check of a rule, the fuzzers, the corpus | `engine/src/test/kotlin/me/strlnkv/mafia/engine/` |
| the bench | `engine/src/test/kotlin/me/strlnkv/mafia/engine/play/` |
| storage, export and import | `data/src/main/kotlin/me/strlnkv/mafia/data/` |
| a screen | `app/src/main/kotlin/me/strlnkv/mafia/app/` |
| shared code no screen owns | `app/src/main/kotlin/me/strlnkv/mafia/app/common/` |
| the theme | `app/src/main/kotlin/me/strlnkv/mafia/app/theme/` |
| visible text | `app/src/main/res/values/`, `app/src/main/res/values-ru/` |
| debug tooling | `app/src/debug/kotlin/me/strlnkv/mafia/app/debug/` |
| checks that read the source | `app/src/test/kotlin/me/strlnkv/mafia/app/` |

## Shape

- [The modules, and why these](Architecture/TheModulesAndWhyThese.md) — what each module holds, which check holds each boundary, and what crosses from `:data` into `:app`; § The engine knows no Android, § Who may call the rules, § The dependency graph is not the import graph, § What crosses the boundary is repositories and values, not the database.

## The engine

- [A game is a list of events](Architecture/AGameIsAListOfEvents.md) — why no game state is stored, what follows from the log, and when the schema version rises.
- [Three positions on errors](Architecture/ThreePositionsOnErrors.md) — how the reducer, the facade and the codec each treat bad input, and why differently.
- [What computes what](Architecture/WhatComputesWhat.md) — the stages of a game and the engine file that computes each; § The role catalogue, § The town may refuse to vote, § The win conditions and their order, § The engine's ids are the vocabulary, § What an idea costs.

## The application

- [Data](Architecture/Data.md) — Room, DataStore, backup and export: how the club's only archive is kept and carried; § Room and its migrations, § The only copy of the archive, § Settings in DataStore, § Export and import.
- [The interface](Architecture/TheInterface.md) — the Compose shell: text and its language, press feedback, which screens are activities, the computed layout and the debug set; § Visible text and its language, § Ripple is extinguished whole, § Reference screens are separate activities, game screens are states of one, § The layout of the game screens is computed ahead and identically, § A state keyed apart from its effect, § The drawn screens, § The debug source set writes into the owner's own database, and keeps a receipt.
- [The game screens on any phone](Architecture/TheGameScreensOnAnyPhone.md) — why the seat grid stands where it does, what holds it still, and what a short screen gives up for it; § The seat grid stands at the bottom, above the buttons, § Pinned header slots hold the seat grid still, § A pinned slot reserves the most it will ever show, § One gap inside a group, a wider one around it, § Nothing is clipped in silence, § A slot is measured from its text, not computed from its type size, § Which screens may ignore the system font scale, § The tile takes its width from the screen and its height from the remainder, § A seat keeps its place from step to step and from game to game, § A short screen is paid for in a fixed order, and refusal is not in it, § Two rows scrolling sideways rather than a grid scrolling down, § Where the concessions end, the grid scrolls inside its frame, § A touch target keeps its floor where the drawing is smaller, § An edge that hides more is feathered, § Type and slots shrink together below one measured height, § The phase ribbon shows the shape of the whole night, § The phase ribbon stands off the status inset, § A check's answer lives in the question's slot, § The night's line is laid out as it is spoken.
- [The seat tile](Architecture/TheSeatTile.md) — what a tile says and through which channel; § On a seat tile the name leads and the number is a mark, § A seat tile's states are dealt by peripheral legibility, § The acting ruler marks the seats the line does not name, § A seat's name is drawn whole or start-first, and never vanishes, § The vote tile keeps the night tile's geometry.
- [The system bars](Architecture/TheSystemBars.md) — why the bars are transparent and what may stand under them; § The bars are removed, not painted, § A list runs under the gesture indicator and stops above three buttons, § A sheet drawn outside the insets reaches the bottom edge and its content steps back, § The navigation mode is measured, not assumed.
- [Light, colour and type](Architecture/LightColourAndType.md) — why the screen is lit sparingly, what each colour is allowed to mean, and how the typefaces and the scale of sizes are kept; § Light is the budget, § Red means a faction and never an error, § Inert is only for what cannot be touched, § One typeface for language and one for figures, § The type scale.
- [Buttons and shapes](Architecture/ButtonsAndShapes.md) — the ladder of button sizes, the radii a press moves between, where a finger lands, which button is filled and what a dead one says; § The button ladder, § Each component has its own pair of radii, § The touch target is reserved outside the outline, § At most one filled button on a screen, § A dead button instead of an error, § The floating button starts a new record.
- [Signs and glyphs](Architecture/SignsAndGlyphs.md) — the alphabet of factions and roles, where a sign may be drawn, and where a word is used instead of one; § Faction by silhouette and role by one mark, § A sign follows what the role does, § Where a role sign may stand, § A seat tile is read over a shoulder, § A modifier sits off centre or is asymmetric, § Primitives are equalised by emitted light, § Words name an action and a sign repeats it.
- [How the words are chosen](Architecture/HowTheWordsAreChosen.md) — what a visible string may say and how it is built: names, dashes, captions, address, agreement, and one name for one fact; § A name stands where a seat number would, § Where a dash is lawful, § A caption does not retell its screen, § One person is addressed, informally, § A phrase that needs data the application may lack is rewritten, § The name of a role agrees with the player, § One fact has one name, and a verdict is not a colour, § A word two screens say is written once, § The wake signal is fixed and the question varies, § A collective step is signed by its faction.
- [What the room decides](Architecture/WhatTheRoomDecides.md) — what a dark room and a table watching the host settle on the night screens: what is shown, what is said aloud, and where the hand lands; § The truth on the screen and the truth said aloud differ, § The answer to a check is set in one voice for both outcomes, § Each end of a vote has its own phrase, § The board and the breakdown are for the host alone, § The board is a journal, and the night is ended from its last step, § An empty stage says why it is empty, § The step control is held by its place, not its height, § The window dims when the lamps go out.

## Checking and shipping

- [Registries instead of a promise](Architecture/RegistriesInsteadOfAPromise.md) — how a rule no type can express is closed by a test that lists who may.
- [How the checking is arranged](Architecture/HowTheCheckingIsArranged.md) — what each layer of checking answers, what makes a check trustworthy, and how a device is measured; § Why test and lint run together, § The layers of engine checking, § The engine plays without the application, § What makes a check, § Checks that read the source, § Measuring on a device.
- [Release](Architecture/Release.md) — where the version lives, how a build is numbered, where it lands and which phone it reaches, and what is left to the owner; § The version and the build number, § Where a built APK lands, § Which device an install reaches, § Tags and the first release, § Signing, § A commit that records a refusal, § Licences.

## What else to read

These documents stand beside `ARCHITECTURE.md` in the root of the tree:

- `README.md` — what Mafia is, what it needs, and how it is built and installed.
- `CLAUDE.md` — the commands, what to do before a change, and what not to do: the orders,
  each with the address of its reason, which is on a page here, in `MOTION_SPEC.md` or in a
  doc comment. It is the imperative half of these pages.

One addition is declared:

- `MOTION_SPEC.md` — motion: what motion the application has, why it writes none itself,
  what was handed to the system when the reference screens became separate activities,
  the rules by which motion is chosen, the spring table whose source file no longer
  exists, what is refused and why, how motion is measured, and the one question left open —
  the phases of a game inside `MainActivity`.

Both `ARCHITECTURE.md` and `MOTION_SPEC.md` exist because the same ground was already paid
for once: the code is changed after the first is read, and anything about animation after
the second, which says why five editions of hand-drawn motion failed so that a sixth is not
a seventh attempt at the same thing.

Work on this tree goes through the crew's lead role. A plan carried out by a skill's own
implementers commits on its own and goes round the engineer, tester and verifier roles, so
the crew's journal records none of it; the skills stay for thinking, and a spec or plan
written for this tree lives in `docs/specs`, never in a `docs/superpowers` directory.

`docs/` holds the working papers, more detailed than these pages wherever they overlap them
and not kept in step with them — the list is the command that reads it, not a count written
here:

```bash
find docs -type f -name '*.md' -not -path '*/.claude/*' | sort
```

Among them, `docs/specs/2026-08-31-phrasebook.md` is cited from production
code rather than only from another document —
`app/src/main/kotlin/me/strlnkv/mafia/app/night/NightQuestions.kt:25`.

`docs/design/` is the drawn form of the screens, and `screens.html` is one file among
several there:

```bash
find docs/design -type f | sort
```

The rest of the directory is the icon set and the other drawn pages beside the screens
themselves.
