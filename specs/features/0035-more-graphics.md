# Spec: More graphics

**Status:** approved by the owner on 2026-12-29, with yes to both choices at the end. Built on the branch `more-graphics`, automatic tests pass, not yet tried on a phone. On 2026-12-29 the owner chose the idea **Your own mountain** from drawings ("TrekTalk new drawings", https://claude.ai/artifact/1NMzdL2wWbSb3CLmh43WNN), because no two treks look the same. Wish 22 of `0024-the-28-wishes.md`.

## What this feature is for

Some places of the app are plain, and at the end of a trek nothing is shown at all. They get drawings of mountain ridges in evening colours. At the end of a trek, one ridge is the real climb of that trek.

## What the user sees

**The end of a trek.** After **Finish trek**, the lower part of the Trek tab shows a card: the mountain of this trek, **Trek saved**, the distance, the time and the climb, and two buttons, **Look at this trek** and **Close**. A light line draws itself slowly along the climb, once, up to a dot at the highest place and down to the end. **Close** brings back the start.

**The plain places:**

| Place | Drawing |
|---|---|
| History, no trek in the chosen dates | Low ridges, and a dotted mountain that is missing |
| Trek statistics before the first trek | Flat land and a rising sun |
| Search in the chats without a match | Flat land and a magnifying glass |
| The green card at the top of Trek check, Privacy and About | Faint green ridges below the words |

**The old green hills** on three empty pages change to the new style: History before the first trek, offline maps, and the Squad tab without a squad. The question for the location, the background of the chats and the top of Profile stay as they are.

## The rules

1. **SOS first.** The SOS button stays at its place on the map before, during and after the end of a trek. No drawing is behind it, beside it or over it. While a finger holds SOS, nothing changes. If an SOS begins, the card goes away at once.
2. **The mountain is true.** Its line follows the measured heights, as on the page of the trek. A flat walk gives low land, not a high mountain: the ridge reaches its full height only from 500 metres between the lowest and the highest place. The other ridges are only decoration.
3. The card comes only after a trek was saved. It is shown once and is not kept: when the app is closed, it is gone. The trek is in History as always.
4. A second tap that was meant for **Finish trek** presses nothing on the card: its buttons work after 0.7 seconds.
5. Only the line at the end of a trek moves, once, for about 3 seconds. The buttons do not wait for it. With the phone's animations off, all of it is there at once.
6. No drawing of weather. On the trek check it could look like a forecast. The Trek tab stays as calm as it is before and during a trek.
7. The drawings are shapes in code, in the app's own colours, for light and dark. Nothing in them is red. Screen readers skip them, and the words say everything.
8. With very large text, on a low screen or on its side, the drawing gets smaller or is left out. The words and buttons never are.
9. **Light.** We measure the size of the app before and after. The drawings may add at most 50 KB.

## When things go wrong

| What happens | What the app does |
|---|---|
| The trek has no heights, or too few | Low ridges without a line, and a dash for the climb |
| No GPS position was found, so nothing was saved | No card. The start comes back, as today |
| The storage is full and the trek cannot be finished | No card. It stays as today |
| The app is closed while the card is shown | The start is there the next time. The trek is in History |
| The trek is deleted while the card is shown | The card goes away |
| A long trek takes a moment to work out | The words are there first, and the mountain follows |

## How we will test it

**Claude, on the PC:** the line follows the heights, a flat walk stays low, and a trek without heights gets no line. The card comes only after a saved trek and goes away for an SOS, and SOS is at exactly the same place with and without it. Pictures of every place in light and dark, with text at 200%, on a small phone, on its side and from right to left. All earlier tests.

**The owner, on a real phone (about 15 minutes):**
1. Record a short walk with a slope or stairs and finish it. The card comes, and the line draws itself once.
2. Tap **Look at this trek**, go back to the Trek tab, and start a new trek as usual.
3. In History, choose dates without a trek.
4. Search in the chats for a word that nobody wrote.
5. Open Trek check, Privacy and About, in light and in dark.

## What the owner needs to do first

Nothing.

## Not in this feature

The new logo (wish 13), neon pink (wish 23), a picture of the mountain to share, and the mountain on the page of a trek in History.

## Choices that need approval

1. **The three old empty pages change too** (History before the first trek, offline maps, Squad without a squad). Recommended, so that all empty pages look alike.
2. **The sky shows when the trek ended:** pale blue in the morning and by day, warm in the evening, dark lilac at night. Recommended, because it makes treks differ even more. Without it, every sky is the evening sky of the drawings.
