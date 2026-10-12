# Signs and glyphs

The host has to read a faction or a role at a glance, in the dark, and a screen that
players can see over the host's shoulder must not give either away. The reasons are for
the alphabet of signs, for the places it may stand, and for the places where a
word is used instead. A sign here costs light like any other drawing, so the budget
(`ARCHITECTURE.md § Light is the budget`) applies to every shape of the alphabet. The drawing
is in `app/src/main/kotlin/me/strlnkv/mafia/app/common/RoleGlyph.kt`; the numbers are not
repeated here.

## Faction by silhouette and role by one mark

The message of a faction sign is carried by its silhouette, and colour only reinforces it.
The silhouettes of the factions (the enum `Primitive` in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/RoleGlyph.kt`) are told apart along the
blue–yellow axis that the common forms of colour blindness keep, so a reader who loses the
colour still keeps the shape. A role is the same primitive plus one addition from a closed
dictionary, and each addition means the same thing across the whole set. A solid primitive
is the basic role of a faction; every other role wears an outline plus an addition
(`app/src/test/kotlin/me/strlnkv/mafia/app/common/RoleGlyphTest.kt` holds it). Free-standing
silhouettes for every role would be that many things to learn; the primitives and a
dictionary are learned once.

The dictionary has no counting reading. A sign that says "two dots, two votes" teaches the
host to count, and then the sheriff's single dot reads as "once", which is false: roles are
told apart by the place and the size of the addition, not by how many there are. The
alphabet is closed in the same way: "no winner" in the archive is a dash
(`app/src/main/kotlin/me/strlnkv/mafia/app/archive/ArchiveScreen.kt`), not a silhouette of
its own. The dictionary is not tabulated here; the enum `Mark` in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/RoleGlyph.kt` is its only home.

## A sign follows what the role does

A sign is derived from what the role does, so one sign on two roles is a truth
about them rather than an accident of drawing. The list of such coincidences is closed, and
it is kept together with the reason for each in
`app/src/test/kotlin/me/strlnkv/mafia/app/common/RoleGlyphTest.kt`; a new coincidence is an
entry there with its reason, not a side effect of a new role. How often an ability may be
used does not enter the sign. A passive comes before an ability: a role with a passive wears the sign of
the passive, and only a role without one wears the sign of its first ability that is not the
baseline of its faction. `roleMark` in `app/src/main/kotlin/me/strlnkv/mafia/app/common/RoleGlyph.kt` does not read
`Role.wakeOrder`; that the sign agrees with the decade the role wakes in is held by
`RoleGlyphTest.kt` for every role with more than one ability beyond the baseline of its
faction, and the test names those roles itself.

## Where a role sign may stand

A role sign stands only where the screen is in the hands of one person, and never without
the name of the role in the same block. The second half is what pays for
the coincidences of roles on one sign: while a word stands beside the sign, two roles with
one sign are no confusion, and without the word every coincidence would become a defect at
once, with no line of any sign changed. The list of surfaces is closed: `app/src/test/kotlin/me/strlnkv/mafia/app/common/RoleGlyphTest.kt`
reads the source for the files that draw a role sign, so a new place is an entry made there
with its reason.

## A seat tile is read over a shoulder

The tile of a seat carries neither the sign of a role nor its name, and at night it does not
carry even the faction sign of the seats being checked: a neighbour reads the tile as easily
as the host does, and a blue diamond gives the mafia away as well as a word. Only a long
press shows the exact role. The gesture is one, and the screen decides what it opens.

On the night screen and on the table of the game-over screen the tile has no long-press
handler of its own, so the role shows as a pill on the tile while the finger is down; the
mechanics are in `app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGrid.kt`. On the vote
the same gesture opens `SeatActionLayer`, the seat's card with the role named and the foul
button, in `app/src/main/kotlin/me/strlnkv/mafia/app/vote/VoteScreen.kt`. A tile that has a
role to show and a foul to give would have two meanings for one press, so the vote gives the
gesture to the card. The gesture lives only on a tile that can be pressed; a seat that is
not admissible or is dead gives none
(`app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatTileInk.kt`).

## A modifier sits off centre or is asymmetric

A centred closed mark inside a primitive is always somebody's system control: the plus in a
circle, the two bars of pause, the chevron of an expanding circle, the dot of a radio
button, the ring in a ring, the three dots in a row. A role drawn that way would be read as
a button. So the addition sits off the centre of its primitive, or fails to be mirrored onto
itself across at least one of the two axes.

The rule is held by a measurement on the raster of each mark: a mark is taken for a system
control when the centroid of its ink stands near the centre of the primitive and the ink is
mirrored onto itself across both the horizontal and the vertical axis; a single stroke leaving
the primitive is not judged by it. The composition of the app's own mark is
repeated by no role (`app/src/test/kotlin/me/strlnkv/mafia/app/common/RoleGlyphTest.kt`).

## Primitives are equalised by emitted light

The shared frame is a container and not a measure: an equal bounding box gives unequal
areas, and an equal area gives unequal light, because yellow is lighter than either of the
other two. So the primitives take their shares of the frame so that they emit the same, and a primitive is drawn by one piece of code. A second figure that is
"almost the same" would drift from the first silently, one edit at a time.

This follows from the equalisation; no check forbids a second drawing in general. What holds
it is that `primitivePath` is private in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/RoleGlyph.kt`, and that the checks measure
through `primitiveArea` and `primitiveReach`
(`app/src/test/kotlin/me/strlnkv/mafia/app/common/RoleGlyphTest.kt` and
`app/src/test/kotlin/me/strlnkv/mafia/app/common/MenuGlyphTest.kt`) or read the source text
(`app/src/test/kotlin/me/strlnkv/mafia/app/roles/RoleEditorScreenTest.kt`). `FactionGlyph`,
the faction mark on a tile, is declared in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGrid.kt` and takes its silhouettes
from the same code, so the mark on a tile and the sign of a role are one figure.

## Words name an action and a sign repeats it

A word beats a silhouette that has to be learned. The border of the rule runs along
repetition. A word
repeated down a whole list stops naming and begins to be noise, so a row of a list that is
read more often than it is edited carries no control until the list is called into editing;
help is not a control and is not counted as one.

The signs on rows and the drawings on controls are each a closed set, and a new member is
a decision rather than a convenience. The signs of a row are the typography of the font
(`RowSign`), the drawings of controls are the closed set `ControlMark`, and a word stands
under every navigation drawing. The checks are in
`app/src/test/kotlin/me/strlnkv/mafia/app/common/ListRowTest.kt`,
`app/src/test/kotlin/me/strlnkv/mafia/app/common/ListModeTest.kt` and
`app/src/test/kotlin/me/strlnkv/mafia/app/common/MenuGlyphTest.kt`.
