# The system bars

The application stands on a warm near-black, and the system draws bars at the top and the
bottom of every screen. These sections give why the bars are transparent, what may stand under
them, and who measures the difference between one phone's bars and another's. The window is set
up in one place, `app/src/main/kotlin/me/strlnkv/mafia/app/common/MafiaWindow.kt`.

## The bars are removed, not painted

A bar the system draws is true black, and on OLED in a dark room that is a cold seam across the
screen. A bar cannot be painted on current Android, so the bars are made transparent and the
application draws its own ground under them (`applyMafiaWindow`, and the theme in
`app/src/main/res/values/themes.xml` for the window before the first frame). Contrast
enforcement is switched off, or the system lays its own scrim over a transparent bar in
three-button mode. The icons are set light explicitly, and the clock stays on purpose: the host
reads the length of the game from it.

## A list runs under the gesture indicator and stops above three buttons

A transparent bar with nothing under it is indistinguishable from a painted one. In gesture mode
the scroll therefore runs under the indicator; in three-button mode it stops above the buttons,
because rows under them would have the icons over the text and the system scrim meant for that
draws the very seam. The two modes are told apart by an inset, not by a guess, and the two
numbers, `BottomInsets.outer` and `BottomInsets.underBar`, are computed once for the whole
application by `bottomInsets`. Which of the two is taken outside the
scroll and which is given to it is told by the doc comment of `BottomInsets` in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/MafiaWindow.kt`.

## A sheet drawn outside the insets reaches the bottom edge and its content steps back

A sheet that stepped back together with its background would leave a strip of ground under
itself and its own surface right above it. A near-black seam is judged by emitted light, not by
contrast ratio, and is visible in a dark room. So the surface is drawn to the edge and only the
content keeps the inset. `RisingSheet` in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/RisingSheet.kt` paints its surface over the
whole bottom and pads nothing at the bottom itself (at the top the full-height form pads
by the status inset and the peek); the content is left to carry the bottom. What decides it is where the sheet is drawn.
A sheet drawn outside the application's safe-drawing padding in `MafiaApp.kt` reaches the
edge; one drawn inside that padding stops above the bar, whatever it is made of. Among the
sheets of game screens only the night board's stands outside, and its content adds the
safe-drawing bottom inset
(`app/src/main/kotlin/me/strlnkv/mafia/app/night/NightBoard.kt`): the board steps back by the inset itself. The sheets of the archive,
the statistics and the role list stand in reference activities whose frame leaves the bottom
to the screen, so their surfaces reach the edge, but their content closes with a constant
margin and no inset. The vote stands inside the padding, so the surfaces it raises stop above
the bar: the count picker, the picker sheets, the foul sheet and the card of the vote's
screen. Of these only the count picker is a bottom sheet; the picker sheets
and the foul sheet fill the padded area, so they stop above the bar because of the padding.

## The navigation mode is measured, not assumed

The bottom inset differs between gestures and three buttons by more than the first concession of
a short screen is worth, so one phone in the hands of two hosts is two different screens.
Whether a table fits, and which type scale applies, is decided by the measured available
height. The game screens have their insets subtracted once, outside them, by the
application's own frame in `MafiaApp.kt`; a reference activity's `MafiaWindowFrame` subtracts
the top and the sides, and, where it is given `bottomInset = false`, leaves the bottom to the
screen, which takes it from `bottomInsets` (a screen with a pinned button takes
`WindowInsets.navigationBars` for it). A second subtraction would part from the first on the
next phone. A
screen that needs the height asks the layout for it
(`app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt`), and the type scale takes that
same height in `GameTypeScale.forAvailableHeight`.
