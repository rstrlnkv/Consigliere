# Buttons and shapes

A button's size emits no light, and a corner almost none (the squarer pressed corner of a
filled button adds a little fill, as the morph note in `Buttons.kt` says), so the light budget
(`ARCHITECTURE.md § Light is the budget`) does not limit them; it limits the fill. The reasons are for how buttons are sized, shaped and spaced, and for which of them is
allowed a fill. The numbers — heights, paddings, radii — stay out of the prose:
`app/src/main/kotlin/me/strlnkv/mafia/app/common/Buttons.kt` declares them.
`app/src/test/kotlin/me/strlnkv/mafia/app/common/PressFeedbackTest.kt` pins the four heights and
holds the orderings: the heights ascend and differ, type size and padding do not fall along the
ladder, and each step's pressed radius is smaller than its radius at rest.

## The button ladder

The ladder follows Material 3 Expressive up to its large step, because form and size cost no
light; and the hold zone of the deal screen is not a step of the
ladder: it takes whatever height the screen has left
(`app/src/main/kotlin/me/strlnkv/mafia/app/deal/DealScreen.kt`). A step is a height, a padding, a type size and a pair of radii, all as one unit; the code
declares it as `MafiaButtonSize`, with the steps `XS`, `S`, `M` and `L`. A button's type
size follows its step, not the text scale, which is why the sizes sit in the enum and not in
`MafiaType`: mixing them would one day need an explanation of why body text became larger.

A row that is too tight for its buttons takes a tight padding of its own, one literal in
`app/src/main/kotlin/me/strlnkv/mafia/app/night/NightControls.kt`, in place of its step's padding. What shrinks is the padding; the label is never
clipped, because a clipped label on the main action is a silent loss. The ladder's heights are
held by number, and its other fields by order, in
`app/src/test/kotlin/me/strlnkv/mafia/app/common/PressFeedbackTest.kt`; no check counts the steps.

## Each component has its own pair of radii

The pair "at rest → pressed" belongs to a component. The morph is therefore the component's
own work, done beside the button, and not the work of a shared indication: the indication
node stands after the fill in the modifier chain, cannot clip the fill, and does not know
what it decorates. `MafiaIndication` keeps the haptic click and nothing visual.

`Shapes` is not declared in the theme. The scale stands on the open defaults of Material,
and the dependency on someone else's defaults is made visible by a check that fails on the
library's change rather than on ours
(`app/src/test/kotlin/me/strlnkv/mafia/app/theme/MafiaThemeTest.kt`). The sheet, the dialog
and the cards do not morph: they are surfaces looked at, not controls pressed. The sheet
rounds its two top corners (`app/src/main/kotlin/me/strlnkv/mafia/app/common/RisingSheet.kt`),
the role-reveal card of `app/src/main/kotlin/me/strlnkv/mafia/app/deal/DealScreen.kt` and the
seat's card on the vote in `app/src/main/kotlin/me/strlnkv/mafia/app/vote/VoteScreen.kt` have
the same larger radius, each in a private value of its own with nothing that holds the two
together, and the dialogs stand on the default shape of Material.

## The touch target is reserved outside the outline

Material's minimum for an interactive component stands inside `Surface`, under the outline
and the clip, so it would draw every step lower than the minimum as tall as the minimum. The
enforcement is switched off, and the same space is reserved outside the outline: the
drawing stays as declared and the finger still has its target. The mechanics are in
`app/src/main/kotlin/me/strlnkv/mafia/app/common/Buttons.kt`. Since the reserved zones are
wider than the drawing, the caller spaces neighbouring buttons so that the zones do not
overlap.

## At most one filled button on a screen

A fill is the main action, so a second filled button would claim there are two. Zero is
more honest than a main action invented to fill the place. Outline is the default style.
The text style is left for cancel in a dialog only. The tonal and elevated styles are not
used at all, because each is light without a message.

A choice between two is not an action, and it is drawn as an outlined pill (`ChoicePill`)
rather than as a button of the ladder, so that the selected one does not become a second
filled button. A raw Material button brings the library's own radii and its own fill with
it; none of the differences shows on a still frame and all of them return with one import
line, which is why the mechanism is a registry
(`ARCHITECTURE.md § Registries instead of a promise`), held by
`app/src/test/kotlin/me/strlnkv/mafia/app/common/ButtonRegistryTest.kt`.

## A dead button instead of an error

What is unavailable is neither hidden nor reddened. The button keeps an outline in `hairline` with its label in
`textInert`, and the reason stands beside it in plain text on a ruler at the left
(`ReasonLine` in `app/src/main/kotlin/me/strlnkv/mafia/app/common/Captions.kt`; `ReasonNote`
in `app/src/main/kotlin/me/strlnkv/mafia/app/common/GameScale.kt` is its form on the game
scale). A hidden
control is silent, and a dead way forward is louder than a red line. Where a button has
many possible reasons, the reason stands under the button. Where there is exactly one
reason and it concerns a row, it stands under that row, since sending the eye from the
foot of the screen back up to a field costs more than the rule it breaks: the role editor
does this with a role that has no name.

## The floating button starts a new record

The floating button stands where a reference list creates something that does not exist
yet, and nowhere else. It has no shadow,
for the reason a shadow is refused in `ARCHITECTURE.md § Light is the budget`, and one
radius with no morph, since a pair "at rest → pressed" would be invented for it.

The declaration and its callers are the ones this command prints, and
`app/src/test/kotlin/me/strlnkv/mafia/app/common/ButtonRegistryTest.kt` names who may call
it:

```bash
command grep -rl 'MafiaFab(' app/src/main/kotlin --include='*.kt' | sort
```
