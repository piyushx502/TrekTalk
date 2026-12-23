# Spec: New History screen

**Status:** the owner approved the drawings on 2026-12-23, with way C for the folding cards, and asked to build, test and merge it. Built on 2026-12-24 and tried on a virtual phone, not yet on real phones.

**Changed since:** the page of a trek is now described in [spec 0012](0012-trek-page.md): the opening, the sheet, the numbers, the climb and the place of **Export GPX**. Where the two differ, 0012 counts. The Maps tab named below is gone: the offline maps are opened from Profile and have the new look too, see [spec 0013](0013-profile-screen.md).

## What this feature is for

History gets the look of the floating navbar. You recognise a trek by its route and its distance, not only by its date. It is the second part of the new look; the other screens follow.

## What the user sees

1. **The list.** The page is warm cream, in dark mode a very dark green. **History** stands still at the top.
2. **A card for each trek,** without a line or a shadow. On the left is a small map with the route on it, dark green with a white edge. The owner asked for the map on 2026-12-23, after the drawings. Beside it are the day, the distance in large numbers, the time, and the climb, such as **732 m up**.
3. **The month** stands above its cards with its total, such as **3 treks, 14.23 km**. It stays locked below **History** until its last card is gone. Then the next month takes its place, and the older one disappears.
4. **Folding.** A card that reaches the line below the month, or the line above the navbar, folds. The day, the time and the climb fade, the route and the distance get smaller, and in the end the slim strip closes. Scrolling back unfolds it.
5. **Opening a trek.** The card slowly grows into the page of the trek. Then the route draws itself on the map from the start to the end, and the climb with it. Going back, the page shrinks into its card again.
6. **The page of a trek.** The map is at the top. A rounded sheet lies over its lower edge with the date, the start and the mode, the distance, the time, the average pace, the elevation gain, the climb and **Export GPX**. The route is dark green with a white edge.
7. **The climb** shows its highest and its lowest place. A finger that slides along it marks the place on the climb and on the map, and the line below says how high it is and how far from the start.
8. **Before the first trek:** a drawing of a path over hills, **No treks yet**, and **Go to the Trek tab**.

## The rules

1. Distance and climb are the same numbers as on the page of the trek. Only finished treks are shown.
2. They are worked out in the background when History is opened for the first time, the newest trek first, and remembered until the app is closed. Until then a card shows its day and its time. A month shows its kilometres once all its treks are known.
3. Folding follows the finger. It never moves by itself.
4. A tap on a folded card first unfolds it, then opens it.
5. A card takes 0.85 seconds to grow, and the same to shrink. The route takes 1.7 seconds. It is drawn once each time a trek is opened, and not again after the phone is turned. These are exceptions to the half second of the Handset look, like the navbar. All movement is even and does not go past its end. A tap leaves no see-through mark.
6. A touch on the climb finishes the drawing at once.
7. With the phone's animations off, everything is there at once.
8. The map stays light in dark mode. **Export GPX** is mint there, because dark green could not be seen.
9. Texts have a contrast of at least 4.5, and routes at least 3.
10. A screen reader reads the full date, the distance, the time and the climb of a card.

11. The small maps come from the same source as the large one, and are kept until the app is closed. The list does not name the source, and the trek page has no MapLibre logo (the owner's choice). The small **i** on the map of a trek names the source, because its terms ask for that. A small map needs signal, or an area that was seen or downloaded before.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal, and the area was not downloaded | The route is drawn without a map behind it, as now |
| No map picture for a card | The route is shown on plain mint |
| The map takes long to load | After 1.5 seconds the page shows what there is |
| The phone knew no heights | No climb is shown, and the elevation gain is a dash. The card leaves the climb out |
| A trek has only one position | The card shows a dot and 0.00 km |
| The card is no longer in sight when you go back | The page fades, and the list is there |
| Large text or a small phone | The sheet scrolls, and **Export GPX** stays in sight |

## How we will test it

**Claude, on the PC:** all earlier tests; new tests for the numbers and the small routes, the month totals, folding at both lines, the locked month, opening and going back, screen readers, and contrast; pictures in light and dark mode, with text at 200%, on its side and on a small phone; and a look at it on a virtual phone.

**The owner, on real phones (10 minutes):**

1. Scroll slowly and fast. Is folding smooth under the thumb?
2. Open a trek, look at the route drawing itself, and go back, also by swiping from the edge.
3. Slide along the climb.
4. Look at the list in bright sun, then in dark mode.
5. Export a GPX file.
6. Look at the small maps on the cards. Can you recognise your treks?

## What the owner needs to do first

Nothing.

## Not in this feature

- Deleting, naming or searching treks.
- The new look on the Trek, Squad and Maps tabs. The route on the Trek tab stays blue until its redesign.

## Choices that need approval

None. One difference from the drawings: the map begins below the phone's own bar with the clock, not behind it, because the SOS notices need that place.
