# What the room decides

Each section here is a decision made for the night screens: what goes on the glass, what goes
into the air, and where a thumb comes down. The wording of the strings is `ARCHITECTURE.md § How the words are chosen`.

## The truth on the screen and the truth said aloud differ

The night breakdown is split into "Aloud" and "For yourself". On top is a ready phrase the host
reads without thinking; below it is everything else, including what the table must not learn.
Roles and causes of death stand only below the divider. Above the first divider stand the
headline and the tally, or the layout itself would invite reading the roles out.

The headline names the dead only for one death; from two on it gives the count, taken from the pack's `collective` list (words in
Russian, digits in English) and, past the end of that list, from the overflow template in digits, so
that a phrase with several names in it is not read off the top of the screen. The tally line under it is always digits. The names of any
number of the dead stand in the phrase under the caption "Aloud", below the first divider
(`headline` and `phrase` in `NightBreakdown.kt`; `NightAloudTest.kt` holds the switch to the
count). Empty sections are not printed. `nightAloud` and `buildSections`
in `NightBreakdown.kt` live apart from the screen so that a second reader can build the same
sections: the game card reads `buildSections`, and `nightAloud` is read by the night summary
alone.

## The answer to a check is set in one voice for both outcomes

The table reads the host by his screen and his timing, and the answer to a check is where the
screen betrays him most easily. The answer stands in the slot where the question stood, with
the same size, typeface and line height, for either outcome; the screen adds no haptic and no
delay of its own to either. The voice of the text is the same, and the outcomes differ by the
word and by the faction sign, in its shape and in its colour. Of the answer's look
`CheckAnswerTest.kt` holds the ink of the text; the colour of the sign is held by nothing.

Its voice, weight and lightness, is computed from one fact, whether there is an answer yet,
and never from which answer it is. `CheckAnswer` in `NightScreen.kt` is one type so that no
branch can give itself another size. A check for an exact role carries no sign at all, or a
hit would show as the area of a light spot before the word was read.

The screen shows what the checker is shown and adds no correction for a masked role. The
breakdown, read later and alone, may; its correction note is held by `MaskedCheckTest.kt`.

## Each end of a vote has its own phrase

`VoteEnd` has several values, and the town's refusal to vote is one more outcome outside it
(`VoteOutcome.Skipped`). Each has a phrase of its own and not one common "nobody leaves",
because they are different events for the table, and the refusal lies in the archive as an
event of its own.

Screen and speech part only at protection: the title names the protected player to the host,
who announces only that nobody leaves. `outcomeAside` puts a line under the title for every end
but an elimination, and for the refusal; at protection it is the one that says what is spoken
aloud. The phrases are `outcomeTitle` in `VoteScreen.kt`.

## The board and the breakdown are for the host alone

The board shows the role of every seat, the breakdown the roles of those the night involved; both show every check result. The end of the game is the one screen meant to
be turned toward the table. The door to the board is therefore named "Board" and not "show
everyone", a name that would invite lifting the phone over the table.

Neither carries a standing "roles are open" strip. The board is opened several times a night,
and a warning seen every time stops warning and goes on shining.

## The board is a journal, and the night is ended from its last step

The summary and the board do not read the same thing. The night tab of the board resolves
the uncommitted `NightDraft` against the current state, live: claims not yet sent to the engine
are not in the log. The summary, on the live path, shows the outcome that the commit returned,
with the claims taken from the draft before it; only after the activity is recreated is it built
from the recorded `GameEvent.NightResolved`. The game card always reads that event. Looking and committing are different acts, so nothing
on the board ends the night. The night is ended from the last step of the night screen, where
the forward button becomes the finishing one. Ending in the board would make opening a journal
in order to act cost two touches every night.

The finishing step is always one row of back, board and finish, whichever step
`NightControls.fit` has chosen for the row; `fit` is computed from the wider of the two captions,
and `NightControlsTest.kt` measures the caption as it stands and does not pin a word. The header line of the board answers "have I entered everything",
and no line sends the host to the board to finish.

## An empty stage says why it is empty

The board is a ledger of what was entered, so a missing claim is information. A stage whose
role is at the table but made no claim tonight stays on the board and says why
(`BoardStage.emptyReason`, with `BoardStage.emptyDetails` naming seats when nobody can act). A
silent stage leaves the host guessing whether he skipped a step.

Empty and absent differ. The stages of `PIPELINE` always stand, and a stage with no claim
says why in `BoardStage.emptyReason`: no step of its kind in the night (also a game with no
such role), a step still ahead, or a step passed without a claim. Only the block of protection
from the vote is absent when the game has no such role. The roster is frozen at seating, so
blocks do not appear or vanish between nights. `NightPrompt.Empty` is likewise a night with nobody to ask, not a finished run
of steps full of claims. The breakdown answers the question of what happened, and is right to
print no line for a non-event: it did not happen.

## The step control is held by its place, not its height

The control row of a step is size M and pressed to the bottom edge, because the larger size
takes height the grid needs. A blind hit is held by the forward button taking most of the width
and standing where the finger expects it. Exactly one button is filled; every button of
the row is the same height, so the row reads as one strip and not as a stair.

The reserve under the grid is asked of the size itself (`NightRhythm.CONTROLS`,
`IntroRhythm.CONTROLS`) rather than written as a number, so the row and the grid cannot
disagree about the room. A row that no longer fits gives up the gap between its buttons and the padding of their
labels first, then its height, which the grid pays: the last step of `NightControls.fit` puts
the forward button on a floor of its own at full width, where a blind hit finds it more surely
than in a third of the row. The finishing step does not use that floor: it stays one row, and
takes only the height of the chosen step. The side margin of the screen does not change.

## The window dims when the lamps go out

The host's screen is the brightest object at a dark table, and turning it down is cheaper than
repainting it. `screenBrightnessFor` in `GameBrightness.kt` answers how much, as a pure value.

The boundary is the set of screens on which the lamps are out. It begins at the deal, where
role cards are already shown in the dark, and not at "a game is on". Until the settings are
read from disk nothing is dimmed: a default applied a frame early is seen as a flicker. The
level is `HostSettings.gameBrightness`, a knob because rooms differ, and Settings shows it as
a number.
