# Spec: One kind of movement

**Status:** the owner looked at the drawings of the movements on 2026-12-29, said that they are good, and asked for them to be built at once. Wish 19 of `0024-the-28-wishes.md`. Wish 3 (the standstill at the microphone) is put aside.

## What the user sees

Everything in the app moves like the mark in the tab bar: it gathers, glides evenly, then opens out. Short ways take less time than long ones. Nothing goes past its end or jumps, and it can turn around halfway.

- **Pages** grow out of the card, row or tile that was tapped, and go back into it.
- **Menus** grow out of their button. **Sheets** rise and sink evenly.
- **Choices:** the mark flows from one choice to the next.
- **Lists:** something new gets its room first and then appears. When something goes, the others close the gap.
- **Words and signs** that change make way for each other.

## The rules

1. SOS stays as it is: the button, its fill of 3 or 5 seconds, its pages and its alarm. No movement may cover it, move it, or make it wait.
2. Running numbers, the maps and the route that draws itself stay as they are. The map of the Trek tab cannot move, because Android draws it apart.
3. What is touched works at once and does not wait for a movement. What is going away cannot be touched.
4. With the phone's animations off, everything is there at once.
5. No see-through flash. No new looks: colours, shapes and places stay.
6. The keyboard is moved by Android; the page only follows it.

## When things go wrong

| What happens | What the app does |
|---|---|
| Something is tapped again halfway | It turns around from where it is |
| The phone is turned during a movement | The page is there at once |
| The card of a page no longer exists | The page only fades |

## How we will test it

All earlier automatic tests, and new ones for the shared movement: it never passes its end, a turn has no jump, and the edges of a growing page arrive. The owner looks at it on the Xiaomi.

## Not in this feature

Wish 3. A page that follows the finger between two tabs, beyond what the bar does today.

## What the last look at the code added

- A squad that is held down offers its choices in a menu that grows out of its row, no longer in a sheet.
- Creating or joining a squad, and the code after it, are one sheet whose content changes. The same holds for the question about the emergency contact before a trek.

## Not like the drawings, on purpose

| Movement | What it does now | Why |
|---|---|---|
| The Squad page from another tab | The list glides in below the head | The SOS button stands in the head and may not move |
| The trek check, opened on Trek | It is there at once, as before | Otherwise SOS could be held on a page that is about to go |
| A finger that slides over the tabs | The mark follows it, the page glides when it lifts | The next page does not exist before that, and Squad would move SOS |
| The start of the app | As before | A movement of our own would lie over SOS |
| Light and dark | Changes at once | All pages would be drawn anew in every picture, which would stutter |
| The chosen days in the dates window | Change at once | Android's own calendar draws them |
| The chosen kilometre on the map | Changes at once | Maps stay as they are; its row in the list flows |
| Talk key and send key | Change softly, without a gap | The talk key must never wait |
| After sharing a trek | No message | The app has none there, only Android's own window |
| Pages of Profile | Grow out of the point of the finger, not of the whole card | The liquid edge is the same |
| After the location is allowed | Only the ground of the question sinks and uncovers the map | The whole page has SOS on it, which may not move |
