# The seat tile

A seat tile is read at the edge of the eye, in a dark room, between two phrases. These sections
give what a tile says and through which channel it says it; where the grid of tiles stands is
`ARCHITECTURE.md § The game screens on any phone`.

## On a seat tile the name leads and the number is a mark

The number repeats what the grid already says by position; the name says nothing but itself and
nothing can stand in for it. So the name stands in the middle of the tile and takes the lightest
ink, and the number is a small mark in a corner, mirroring the faction sign. On a tile squeezed
to its floor the name is centred in what is left under the number, never under it
(`SeatNameRule.nameTop`). The tile's type sizes are roles inside one component and are kept with
it, in `SeatTileType`, not in the type scale. The ink of each state is `seatTileInk` in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatTileInk.kt`.

## A seat tile's states are dealt by peripheral legibility

Channels are ranked by how well the edge of the eye reads them: the fill of the whole tile, then
the border, then position, then the lightness of the text, then a small sign. States are dealt
in that order, and a tile is in exactly one, which is why "selected" is an inversion and not a
thicker frame, and why "dead" and "ineligible" are told apart by the border and not by colour
alone (`app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatTileInk.kt`).

## The acting ruler marks the seats the line does not name

The ruler is a channel beside the states, not one more `SeatState`: a strip along the bottom edge drawn
inside the tile so that it reads as part of it. It gives way to a dead seat, which does not act,
and to a selected one, whose inverted fill would swallow it; it stays on a seat that cannot be
chosen on this step, because "not a target" and "acts now" are different answers and the tile
carries both. The spoken line names a group or a role, and that word is an address only when one
seat bears it; the ruler is shown, `actingRulerShown`, when the word is borne by more than one
seat, and then only on the seats being asked now. A lone survivor of a group gets no ruler: the
line already points at him.

## A seat's name is drawn whole or start-first, and never vanishes

A cut name lies about its length, and an empty tile says nothing at the moment the host calls by
name. A name that fits is drawn whole; a longer one stands with its start showing and its edges
faded, the fade on the right meaning "longer than the window". Only an empty or blank name is not drawn
(`SeatNameFit`). The room is the tile less its inner margins (`SeatNameRule.room`), so the same
name fits on one width and not on another. The cure is in the data: a club player has a short
name for the table, and that is the name the seating takes. One rule serves the tile and the
seating chip, `SeatNameRule.fitInWindow`, each with its own window, drawn by `ScrollingName` in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/ScrollingName.kt`.

## The vote tile keeps the night tile's geometry

The number stays in its corner; the count stands in the middle above the name, and the name runs under it across the tile. No
votes is a dash, not a zero, so any lit digit means there are votes and the host looks for
light. The vote face is drawn in `app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGrid.kt`
beside the night face.
