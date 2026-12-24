# Spec: Improved trek page

**Status:** the owner approved the drawings and this description on 2026-12-24. Built on the branch `trek-page`, and waiting for the test on real phones.

**Changed since:** the Maps tab named below is gone. The offline maps are opened from Profile and have the new look too, see [spec 0013](0013-profile-screen.md).

## What this feature is for

The page of a finished trek in History shows more of the map, more numbers, and where the trek was hard.

## What the user sees

1. **The sheet can be dragged.** It has a small handle and three places: in the middle, up with more numbers, and down with nearly the whole map. The date and the distance always stay in sight. A tap on the handle moves it as well.
2. **The opening.** The card grows into the page, as now. Then the map starts close at the beginning and moves along while the route is drawn, and slowly zooms out until all of it can be seen. The climb is drawn at the same time. This takes about 4 seconds. A short tap skips it, and it then ends softly. Sliding along the climb, dragging the sheet and scrolling do not end it. While a finger slides along the climb, the mark and the map follow the finger, and the route and the climb go on drawing themselves.
3. **Tiles.** The distance is large at the top. Below it are tiles with a simple icon: **Time**, **Average pace**, **Up**, **Down** and **Highest**.
4. **Steepness.** The climb and the route have three greens: **Flat**, **Sloping** and **Steep**. A line below the climb explains them.
5. **Signs on the map:** a ring for the start, a flag for the end, and a label with the height at the highest place.
6. **Sliding along the climb.** The mark glides with the finger, without jumps, on the climb and on the map (the owner asked for this on 2026-12-24). A label follows the finger with the height, the distance and the time of day. The map comes closer and moves along, and the rest of the route turns pale. Soon after the finger is lifted, the map shows the whole route again, and the place stays marked. A tap on the map removes the mark.
7. **Each kilometre** has a bar with its pace, and beside it how much higher or lower it ended. A longer bar is faster, and the fastest is marked. A tap shows that kilometre on the map, with its row still in sight. A second tap shows the whole route again.
8. **Folding.** When the details are scrolled, they fold like the cards in History: at the line below the date, and at the line above the navbar. They get flatter, fade and close, and unfold on the way back.
9. **Export GPX** is at the end of the details. Before, it was always in sight.

## The rules

1. Time, distance, average pace and **Up** are the same numbers as now. **Down** is worked out in the same way as **Up**.
2. The highest place is the highest point of the climb as it is drawn, so one wrong GPS height does not count.
3. The pace of a kilometre includes rests, like the average pace.
4. The last part of a trek, if it is shorter than a kilometre, has its own row with its length, such as **0.4 km**, if it is at least 100 metres. It is never marked as the fastest. With only one full kilometre, nothing is marked.
5. Flat is less than 9 metres up or down in 100 metres, steep is 22 metres or more. Pieces that are too short to see take the colour beside them.
6. In dark mode the climb gets lighter where it is steep, because dark green could not be seen there. The map stays light, so on the map steep is always dark.
7. Folding follows the finger and never moves by itself. The first tap on something folded only unfolds it.
8. The movement is slow and even, and does not go past its end. A tap leaves no see-through mark. The opening plays once each time a trek is opened, and not again after the phone is turned.
9. With the phone's animations off, everything is there at once, and nothing folds little by little.
10. On its side, and on a wide screen, the sheet stands beside the map and cannot be dragged.
11. Everything can be used without dragging: a screen reader can move the sheet and the place on the climb, and reads each kilometre as one sentence.
12. Texts have a contrast of at least 4.5, and routes at least 3. Colour is never the only sign: the climb also shows its shape, and the fastest kilometre has the word.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal, and the area was not downloaded | The route and its signs are drawn without a map behind them |
| The map takes long to load | After 1.5 seconds the opening plays with what there is |
| The phone knew no heights | No climb, no steepness and no highest sign. The route is dark green. **Up**, **Down** and **Highest** are a dash, and the kilometres show only their pace |
| A trek shorter than 100 metres | No kilometres are shown |
| Start and end are in the same place | The flag lies over the ring |
| A very long trek with many kilometres | All are in the list, which scrolls and folds |
| Large text or a small phone | Tiles go below each other when they need more room |

## How we will test it

**Claude, on the PC:** all earlier tests; new tests for the descent, the kilometres, the steepness and the highest place, for the three places of the sheet, folding at both lines, sliding, tapping a kilometre, skipping the opening, animations off, screen readers and contrast; pictures in light and dark mode, with text at 200%, on its side and on a small phone; and a look at it on a virtual phone.

**The owner, on real phones (10 minutes):**

1. Open a trek and watch the opening. Open it again and skip it with a tap. Open it once more and slide along the climb meanwhile.
2. Drag the sheet up and down, slowly and fast.
3. Scroll the details. Is the folding smooth under the thumb?
4. Slide along the climb, then tap some kilometres.
5. Look at the map in bright sun. Can you tell the three greens apart?

## What the owner needs to do first

Nothing.

## Not in this feature

- Moving and resting time.
- Deleting, naming or searching treks.
- The new look on the Trek, Squad and Maps tabs.

## Choices that need approval

1. **Export GPX** is no longer always in sight, as in the drawings.
2. The kilometre rules 3 and 4, and the limits for steep in rule 5.
