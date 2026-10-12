# A game is a list of events

No game state is stored. What is stored is the event log — `GameEvent`, declared in
`engine/src/main/kotlin/me/strlnkv/mafia/engine/GameEvent.kt` as a sealed interface — and
`GameState` is its fold, computed by
`engine/src/main/kotlin/me/strlnkv/mafia/engine/GameReducer.kt`. How many cases `GameEvent`
has is what this prints:

```bash
command grep -cE ': GameEvent\b' engine/src/main/kotlin/me/strlnkv/mafia/engine/GameEvent.kt
```

Almost everything else follows from that one decision:

- Undo is dropping the last event rather than inverting an action.
  `engine/src/main/kotlin/me/strlnkv/mafia/engine/Game.kt:162` removes the last entry of
  the log and re-folds the whole thing.
- The archive keeps the log rather than a snapshot, so a game can be finished from any
  point.
- What the night summary, the board and the game card read — the draft, the outcome the
  commit returned, or the recorded event — is
  `ARCHITECTURE.md § The board is a journal, and the night is ended from its last step`.
- One press of the host writes one event. Undo takes back one event, and a press that
  wrote `FoulGiven` and then `PlayerRemoved` gave back the player and kept the foul; the
  fold may derive anything the log itself yields.
- A night in progress is a draft and writes nothing until the host ends it, so a step of
  the night goes back freely — a "next" pressed too early is mended by one touch
  (`NightViewModel.previous`) — while a phase does not: between phases an event is already
  written and only undo takes it back. The draft survives the recreation of the activity in
  saved instance state (`nightDraft` in `app/src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt`)
  and is never in the archive.

A field of an event that was filled for determinism is never shown as a fact. `Death.by`
once held a tie-break and the write-up printed it as the hand that fired, with a comment
saying so standing in plain sight and stopping nobody: what protects a field from being
read is the absence of a value and not a comment, so the field is `null` wherever no hand
is known, as its doc comment in
`engine/src/main/kotlin/me/strlnkv/mafia/engine/GameEvent.kt` says.

The only durable objects are the event log and its serialised form in `:data`, so a design
that needs a value of the game stored is a change to the log's schema and not a new field.

`Engine.SCHEMA_VERSION`
(`engine/src/main/kotlin/me/strlnkv/mafia/engine/Engine.kt:23`) rises
on a new event type rather than on a new field with a default: an old log survives a
defaulted field and does not survive an unknown type, and the version says which of the
two happened. `engine/src/main/kotlin/me/strlnkv/mafia/engine/GameState.kt:16` carries
the same rule in prose. The constant is the engine's statement about what an old archive
can still be read as, which a test is not the place to decide; a check that goes red on it
is answered by reading the constant, not by moving it.

The serialised form is written by `kotlinx.serialization`, which writes an enum by its
variant name: a plain `enum class` inside a `@Serializable` class serialises itself, while
an enum annotated `@Serializable` and carrying constructor properties brings the compiler
down with an internal backend error naming a file that is not the one at fault.
