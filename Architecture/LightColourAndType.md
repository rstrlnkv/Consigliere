# Light, colour and type

The screen of this app is looked at in a dim room, by a host whose face it lights and
whose eyes it must not dazzle. What is allowed
to be bright, what a colour is allowed to mean and how the text is set all follow from
that. The numbers themselves — the palette, the contrast ratios, the sizes — are not repeated here; they
live in `app/src/main/kotlin/me/strlnkv/mafia/app/theme/Theme.kt`, and
`app/src/test/kotlin/me/strlnkv/mafia/app/theme/MafiaThemeTest.kt` holds them.

## Light is the budget

What a screen costs the host is the light it emits, which is area times brightness: it
lights the host's face for the players across the table and breaks the eye's adaptation to
the dark. So a solid bone-coloured fill goes only to what the host has chosen — a selected
tile, a segment of a toggle, a chip lifted on the seating scheme, say — and to the main action
of a screen (the filled button, the floating button, the card that resumes a game on the
main screen, say), and all of it wears the same colour,
because it is one event, a decision the host has made. The small marks that show a setting, a
position or a count are filled in that colour too, as the selected option dot of the role
editor, the switch and the slider are. Two marks of a tile are the exception: the acting ruler
takes the colour of the faction and the foul dots the ink of the tile's number. A second accent
would be a brand colour, and a brand colour is light with no message.

Hierarchy is carried by hairlines and by spacing, not by tonal elevation. Material lifts a
surface by lightening it, and every such step is one more light turned toward the host, so
the scheme collapses its surface roles onto the ground and a single raised step. For the
same reason nothing casts a shadow: a shadow is drawn by lightening what is around it.

The background is a warm near-black and there is no light theme; the app does not ask the
system which one the phone prefers. On the night screen light does not grow without a named
reason.

## Red means a faction and never an error

Red belongs to a faction, so it cannot also mean that something went wrong. The scheme's
`error` role is therefore the same amber as a warning, and nothing in the application draws
a fault in red. Faction colours live beside the scheme rather than inside it, because
Material has no slot for allegiance: it is not a state and not an accent, it is
membership. The group headline of table setup
(`app/src/main/kotlin/me/strlnkv/mafia/app/common/FactionHeadline.kt`) draws its faction
sign in `textDim` and not in the faction colour, because the pale gold of the neutral
faction would stand beside the warning block that owns amber; the faction is carried there
by the figure and the grouping.

The scheme sets `error` to the warning amber in `Theme.kt`, and a game screen draws a
fault in that amber, never in red. A refused move is a bar at the foot of the screen with its
message in amber (`MoveErrorBar` in `app/src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt`);
the deal screen prints its error, and the vote screen its line about a missed skip, in the same
amber. The rule about red holds.

## Inert is only for what cannot be touched

`textInert` is the colour of what cannot be touched, and it stands below the readable floor
on purpose. On a seat tile it is worn by the dead seat alone, and a button wears it on the
label when it is disabled. A seat that is merely not allowed in this step is a live person
who becomes available again, so it stays on `textDim`: a reader in a dark room cannot tell a
low contrast chosen on purpose from one that slipped. "Dead" and "not allowed in this step"
are different states, and each is set by its own tokens — opacity is never a state, because
it makes a thing look unfinished rather than unavailable.

The reference screens also set informing text in `textInert`, among others: the column headings of
`app/src/main/kotlin/me/strlnkv/mafia/app/stats/StatsScreen.kt`, the counters of
`app/src/main/kotlin/me/strlnkv/mafia/app/archive/GameCardScreen.kt`, and the arrows and
unlit stages of `app/src/main/kotlin/me/strlnkv/mafia/app/roles/RoleEditorScreen.kt`. The
checks hold the rule on the seat tile only; no check holds it on the button or on these screens.

The mark that a row can be chosen is set in the `border` token and not in the hairline of a
divider: in `app/src/main/kotlin/me/strlnkv/mafia/app/roles/RoleEditorScreen.kt` the
unselected dot of an option is the only sign that the row can be chosen, and a hairline would be too faint for it. The choice of the token is all that establishes this; no check holds it. The rule
speaks of the state, not of how a dead seat is drawn: that drawing is the seat grid's own
(`app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGrid.kt`) and may change without the
rule changing. `app/src/test/kotlin/me/strlnkv/mafia/app/theme/MafiaThemeTest.kt` holds that
the colours which speak clear the readable floor against the ground and `textInert` does
not; `app/src/test/kotlin/me/strlnkv/mafia/app/common/SeatGridTest.kt` holds that a tile
wears `textInert` on its number and name only when the seat is dead.

## One typeface for language and one for figures

Golos Text is language; IBM Plex Mono is figures that stand in columns. Tabular width is
needed by the digit, so a number's digits go to Plex Mono while its space and its percent
sign go to Golos: a mono space between a number and its sign opens a gap as wide as a digit. The mechanics
are in `app/src/main/kotlin/me/strlnkv/mafia/app/settings/SettingsText.kt`.

Golos takes its weight from the axis of one variable file, and the axis is set by hand,
because a declaration that leaves it untouched compiles, runs and draws every weight as one,
and the loss shows only as "the font is just like that". The mechanics are in
`app/src/main/kotlin/me/strlnkv/mafia/app/theme/Fonts.kt`. Plex Mono has fixed widths by its
nature and nothing to switch on. `tnum` is therefore set only where digits are set in Golos,
as in the vote score and the speech timer, and nowhere else.

## The type scale

The scale is closed. A step nobody calls looks like part of the scale and is checked by no
screen, so the theme holds the steps in use, and
`app/src/test/kotlin/me/strlnkv/mafia/app/theme/TypeScaleTest.kt` fails on one that no code
calls. A component may copy a step and give the copy a size of its own, as `SeatTileType`
does in `app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGrid.kt`; such a size lives in
the component's own object and is not a step of the scale.

The scale is laid onto the Material roles, because a role left unset is filled in by
Material, and the fill is a size nobody chose. The numbers are in `MafiaType`.
`app/src/test/kotlin/me/strlnkv/mafia/app/theme/TypeScaleTest.kt` holds that every step
stands in the table of `docs/specs/2026-08-30-visual-system.md` with the size the theme
gives it, that the table names no step the theme lacks, and that some code calls every step;
`app/src/test/kotlin/me/strlnkv/mafia/app/theme/MafiaThemeTest.kt` holds the size and line
height of every step against a map written in the test itself, and that the Material roles
are laid onto the steps. The count of steps is the one this command prints:

```bash
command grep -c '^    val [a-zA-Z]* = TextStyle(' app/src/main/kotlin/me/strlnkv/mafia/app/theme/Theme.kt
```
