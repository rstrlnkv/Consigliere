# Three positions on errors

Three layers behave differently on the same malformed input, and the difference between
them is designed:

| layer | on bad input | why |
|---|---|---|
| `engine/src/main/kotlin/me/strlnkv/mafia/engine/GameReducer.kt` | tolerates | the log may have arrived from an archive written by another version, and killing it loses the game |
| `engine/src/main/kotlin/me/strlnkv/mafia/engine/Game.kt` — the facade | refuses loudly | screen calls arrive here, and a silently swallowed wrong move is a wrong game |
| `engine/src/main/kotlin/me/strlnkv/mafia/engine/EventCodec.kt` | refuses to read | a corrupted archive is better left unopened than opened half-way |

The positions are visible in the code as counts:

```bash
command grep -cE 'require\(|error\(|check\(' \
  engine/src/main/kotlin/me/strlnkv/mafia/engine/GameReducer.kt
command grep -cE 'require\(|error\(|check\(' \
  engine/src/main/kotlin/me/strlnkv/mafia/engine/Game.kt
```

`EventCodec.decode` reads the envelope version in a separate pass before parsing the
events, so an archive written by a newer application says "written by a newer version"
instead of failing as a serialization error; an unknown event type at a known version is
re-thrown as `IllegalArgumentException` with a sentence about the record rather than
about JSON.

Each position holds only inside its own layer. A strict parse taken at the storage boundary
instead, inside a `Flow.map`, kills the screen for the life of the install rather than for
one read. A warning in the reducer that some shape of input has since made unreachable is
dead code, while the facade's refusal of the same shape is not: the screen can be wrong, and
an impossible state must not reach the archive.

Before a game starts the roster is judged the same way. `RosterValidator` separates errors
from warnings and runs `RoleValidator` on every role in the roster, because a broken role
would otherwise pass the setup silently and bring the engine down in the first night. The setup screen
holds the start on any error; the facade refuses only what makes a game uncomputable and
lets through what is merely unwise, so a table with no black is held at the start by the
screen (`NoBlack` is a `RosterError`). The engine is not so lenient with it: with no black and
no neutral either, `WinChecker.check` returns the red win at once and the facade refuses to
commit a night; only a table with a neutral plays on. The role form derives priority from the action, which
makes the range check on priority unreachable from the screen, and the check stays in the
validator, which does not take the form's word for it.
