# The game screens on any phone

The host works the game screens in the dark, by thumb, in the middle of a phrase, and the
phone in his hand is not one the application was drawn on. These sections give the reasons the
layout of those screens stands on: where the seat grid stands and what holds it still, what a
short screen takes from the rest to keep it, and where the application will not take. How the
geometry is handed to the grid is `ARCHITECTURE.md § The layout of the game screens is computed ahead and identically`; the tile itself is `ARCHITECTURE.md § The seat tile`.

## The seat grid stands at the bottom, above the buttons

The thumb reaches the lower third of the screen without a change of grip, and a change of grip
in a dark room is a dropped phone. So the grid is pinned to the bottom of whatever frame it is
given, on every screen where tiles are pressed; a frame taller than the grid leaves its spare
height above the grid, never below. The table shown after a game is read, not pressed, and
stands at the top of its remainder. The pin is in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGrid.kt` and the exception in
`app/src/main/kotlin/me/strlnkv/mafia/app/over/GameOverScreen.kt`.

## Pinned header slots hold the seat grid still

Every slot above the grid has a height that does not depend on the step being shown, so the
grid stands in one place through all the steps of a night and a seat's learned position stays
learned. The layout is decided by the table, the screen and the type scale, never by the open
step; whatever appears between steps takes an existing line instead of adding one. The sum of
the fixed parts is added up in one function, `NightRhythm.headerAndControls`, because whoever
counts the header twice gets two numbers that part silently.

## A pinned slot reserves the most it will ever show

The worst screen for a pinned slot is not the narrowest one but the one where its content
changes its number of rows between steps. A slot therefore reserves the tallest content any
step of this night will put in it, measured at the real width, and an absent line keeps its
empty place. `pinnedHeaderSlot` in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/GameScale.kt` takes the current step and the
others on equal terms, so that an edit which starts measuring only the current one shows;
the vote's titles and the deal's cue are fed to it, and the night reaches the same maximum over
the steps of the night by its own measurement of the cue, the action and the question (`slotRows` in
`app/src/main/kotlin/me/strlnkv/mafia/app/night/NightScreen.kt`). Where the maximum has no
bound, the content is bounded in the data, not in the slot.

## One gap inside a group, a wider one around it

Two gaps carry all the grouping of a header: the narrow one joins lines into one group, the
wide one separates groups. The wide gap, `NightRhythm.GAP_AROUND_GROUP`, is the first rung
of the header, the first thing the header gives up once the tile's height has paid what it can;
the narrow one, `NightRhythm.GAP_INSIDE_GROUP`, is never given up, because it is the
grouping.

## Nothing is clipped in silence

A cut label reads as a fault, and a cut list lies about what it holds. Text that outgrows its
place stays whole and visible: it wraps, the row breaks into a column, the button grows, the
table scrolls, or what is not text gives way. A pinned height therefore is a minimum, never a
height together with a clip, and a line count is measured rather than assumed to be one. The
night's line in `app/src/main/kotlin/me/strlnkv/mafia/app/night/NightScreen.kt` holds its slot
with `heightIn` and no clip; the row of controls in
`app/src/main/kotlin/me/strlnkv/mafia/app/night/NightControls.kt` breaks into two storeys
instead of taking a line from the step's main button.

## A slot is measured from its text, not computed from its type size

Slots are given in dp and their text in sp, and from Android 14 the system font scale is not
linear: large sizes grow less than small ones. The application lives on both sides of that
boundary, so a threshold cannot be computed. What a slot holds is measured with the same text
measurer that draws it, at the real scale, and where the number of rows depends on the width,
at the real width (`measuredTextHeight`; `measuredRowsHeight` measures a sample row where the
rows are given in advance, both in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/GameScale.kt`). A drawn line height is a floor,
not the answer, since the font asks more for ascenders and descenders than the type scale
declares.

## Which screens may ignore the system font scale

The settings switch lets the game screens ignore the system scale whole, so a host at a large
scale keeps a layout he has learned. The list of those screens is the enum `ScaledGameScreen`,
kept against the mock-up numbers, not from memory. It is a registry of call sites: `GameScreenScale`
does not read the member it is given, and `GameScaleTest` holds that every member is wrapped
somewhere. It holds the screens with a pinned slot and also surfaces with nothing to pin: the
night board, the foul sheet, the night summary and the game-over screen. `PinnedHeaderTest`
sorts every member into a pinned slot or a stated reason for having none. The night board's
sheet is drawn outside the night screen's wrapper, so it has a wrapper of its own to stand at
the same scale as the screen it rises over, and two scales are not seen at once; that reason
holds for the board alone. The vote's two pickers and the foul sheet are called inside
the vote screen, which the `VOTE` wrapper already holds, so theirs are nested inside it. A table is never refused. The one refusal, `GameFontScaleRefusal`, is shown by
the night and the vote screens only when the system scale alone is to blame: a refusal that
offers this switch would mislead if the tile stands on its floor at scale 1.0 as well, since
the phone is then at fault, not the font, and the host gets a scrolling grid instead of a
button that would mend nothing. The reason is stated at `NightScreen.kt`, beside the
recomputation at scale 1.0.

## The tile takes its width from the screen and its height from the remainder

The row fills the whole content width: the tile has neither a ceiling nor a floor on that axis
(`SeatGridMetrics.tileWidthOnScreen`), because either would leave a hole inside the row. What
keeps the first seat under the thumb on a wide screen is a ceiling on the content,
`SeatGridMetrics.CONTENT_CEILING`. The height is what is left of the available height after the
fixed parts, with the drawn proportion as its ceiling (`SeatGridMetrics.tileHeight`), so a tile
grows wider than tall when height is short, and the name, which runs across, gains from that.
In the ordinary grid the number of columns is a function of the table alone,
`SeatGridMetrics.columns`; the one other form is the rebuilt grid below. That the form is
computed once and handed to the grid is
`ARCHITECTURE.md § The layout of the game screens is computed ahead and identically`.

## A seat keeps its place from step to step and from game to game

The host finds a seat by where it lies; the order is row by row and is the seating order, so
the number repeats what the position already says. The ordinary grid's columns and rows are
fixed by the table, and what gives way when a frame comes out short is in
`ARCHITECTURE.md § The layout of the game screens is computed ahead and identically`. The
facade keeps the order of seats for the same reason
(`engine/src/main/kotlin/me/strlnkv/mafia/engine/Game.kt`), so every screen reads the list as
it is, and the day's grid is the night's grid.

## A short screen is paid for in a fixed order, and refusal is not in it

A host cannot send a player away because the phone is short, so a table is shown on every
device the application starts on. Room for the grid is taken in one order, cheapest first: the
tile's height down to its target, then the header rung by rung, then the grid rebuilt in two
rows with the header's rungs tried again from the top, then the tile on its floor. The order is
fixed so the same table on the same phone looks the same from game to game, and it is written
once, in `GridLadder.climb`, for the night, the vote and the sheets alike. A rung is worth what
it removes, measured, not a figure written down. The ladder has no refusal in it; the one
refusal that exists belongs to the font scale and is described under
`ARCHITECTURE.md § Which screens may ignore the system font scale`. The night's rungs are listed
top to bottom in `NightRhythm`.

## Two rows scrolling sideways rather than a grid scrolling down

Under a sideways scroll a seat never changes its row; a scroll downwards takes both its row and
its column away. Two rows face to face are also a real table. The tile keeps the width computed
for the ordinary grid, so its size does not announce that something gave way. The form carries
this as `SeatGridForm.sideScroll`.

## Where the concessions end, the grid scrolls inside its frame

When even the last rung leaves less than the tile's floor asks, the grid gets a frame no taller
than what the header left and scrolls inside it, keeping the form it had reached. Given its own
height instead, the grid would take the difference from the header, which would lose its last
slot without a word. A header that does not fit by itself scrolls too. Large type may cost
seeing all the seats at once; it does not cost the game. The frame and the cramped header are
`NightLayout.gridBox` and `NightLayout.headerCramped`, and the last branch of `GridLadder.climb`
is the one that sets the grid scrolling.

## A touch target keeps its floor where the drawing is smaller

What is pressed and what is drawn are different sizes: the press is taken from the whole slot
even where the sign in it is smaller (the circle at the end of a list row is drawn smaller than
the slot it is pressed in). A tile's floor is the measured sum of what its mode shows, and the
touch minimum is only the lower bound of that sum, since a figure right for a tile holding one
name is wrong for a tile holding a count and a name: `SeatGridMetrics.tileFloor` over
`SeatGridMetrics.FLOOR`.

## An edge that hides more is feathered

A cut edge without a fade reads as the end of the list. "There are no more seats" and "the
seats are out of sight" are different answers to one glance, told apart in the dark only by that
strip. The bottom edge is faded by `BottomFeather` and the right edge of the sideways grid by
its own strip in `app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGrid.kt`. One edge gets
one fade, declared once, since two conditions can both hold on a cramped screen: the form's
prediction that it scrolls and the frame's own height. The phase ribbon has a third, on its
right edge in `app/src/main/kotlin/me/strlnkv/mafia/app/common/PhaseRibbon.kt`: its columns
are a row that scrolls sideways, standing with the current column at the left edge, so what
lies past the right edge is the steps still to come. That strip is drawn always, not on a
condition: on a wide screen, where every column fits, it fades into the bare ground.

## Type and slots shrink together below one measured height

Type sizes chosen for a tall screen eat the height a short one lacks. Below one threshold of
available height, `GameTypeScale.THRESHOLD`, the game screens switch to a compact scale, and
each slot shrinks with the type that stands in it, or the saving would go into air. The switch
is made by the measured available height, `GameTypeScale.forAvailableHeight`, never by a device
model, because the navigation mode changes that height on one and the same phone; the system
font scale is applied on top of the scale, not instead of it.

## The phase ribbon shows the shape of the whole night

A flat list of names answers only "where am I"; columns by phase also answer "what will happen
tonight", including the steps the engine's plan has already dropped. The phases are not
invented: the tens of `wakeOrder` give the group and the units the order inside it. The ribbon
is a row of columns that scrolls sideways when they do not all fit. It is pinned at the height
of `NightRhythm.RIBBON_ROLES` rows of roles, and a taller column scrolls inside itself, so whether a table fits never depends on the role editor. On the last rung of the
header the role names go and the column heads stay (`ribbonRows` in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/PhaseRibbon.kt`).

## The phase ribbon stands off the status inset

The top edge is the only place where the application's content borders pixels it does not own,
and a ribbon set flush under the inset reads as part of the system bar. The space above the
ribbon is therefore two numbers kept apart: the rhythm's own top padding, `NightRhythm.TOP_PAD`,
and the boundary with the system, `NightRhythm.TOP_GAP`, so the next edit knows which of the two
it moves. The night's header stands off by their sum.

## A check's answer lives in the question's slot

A separate answer card would have to be reserved for the whole night, since a card that appears
moves the grid between steps. Question and answer are one turn of talk and take one line. The
answer does not raise its voice: the change of state is carried by a sign appearing and by the
text's lightness, not by size. The name is not repeated, because the checked tile is already
inverted in the grid.

## The night's line is laid out as it is spoken

The wake verb stands above and quieter, the group's name below at full weight: the host looks up
in mid-phrase and has to catch the name. That is why the verb's row is the first text a short
screen takes, after the wide gap. A collective step is captioned by its faction, since the
engine does not keep one representative role from night to night. The tail of the caption of an individual step says how
often the action may be used, when that is not every night, and the position among several
bearers of the role; a collective step has no tail. It names no actor, because the line above
has already named who acts.
