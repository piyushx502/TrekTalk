# Spec: New Trek screen

**Status:** the owner answered the eight style questions on 2026-12-25. On 2026-12-26 the owner moved SOS to the top right and **Show my location** down to the sheet, and then approved this text and the drawings T1 to T22. It is built, and the automatic tests pass. It is not yet tested on real phones.

**Changed on 2026-12-30** by [spec 0034](0034-one-trek-for-the-squad.md): how many are on the trek below the name of the squad, the list of them, and the card with **Join**.

## What this feature is for

The Trek tab gets the look of History, Squad and Profile. It is the last main tab in the old olive look. Recording, squads and SOS work exactly as before.

## What the user sees

1. **The map** reaches up to the top of the screen. Below it lies one rounded cream sheet, in dark mode very dark green. It stands still and cannot be dragged.
2. **SOS** is at the top right, on the map. The olive corner around it is gone.
3. **On the map** are a sign for **Show my location** at the right, just above the sheet, and, while recording, the name of the squad at the top left. Your route is dark green with a white edge, as in History. The other people look as before.
4. **Before a trek (T1, T2):** Trek check, the two ways to record as two cards side by side, and **Start trek**. The chosen card is mint and has a tick.
5. **Choosing the squad (T3):** the sheet from [spec 0015](0015-squad-list.md), unchanged.
6. **While recording (T4):** **Recording** with the mode below it, then the distance and the time in large numbers. Below them are two tiles, **Average pace** and **Up**, then **Climb so far** in one green, with the marks for the kilometres as now and a dot where you are, and **Finish trek**.
7. **A tap on a person (T5)** opens a white card beside SOS, with the name, how far away they are, when they were last seen, and their battery.
8. **Interrupted (T10):** TrekTalk has no pause. If the recording stopped, for example because the phone was restarted, the sheet says so and offers **Continue** and **Finish trek**.
9. **Finishing (T11)** asks as before.
10. **Before the first trek (T12):** a drawing of hills, why the location is needed, and **Allow**. SOS is at the top right there too. If you refused, there is no drawing. A small card with an amber sign says **Location not allowed. A trek needs your precise location.** A second card, **If Allow does nothing**, has four short steps, and **Open settings** stands below **Allow** (T21, T22, improved on the owner's wish on 2026-12-26).
11. **The Trek check page (T13)** already has the new look and stays as it is.

## The rules

**What stays the same**

1. Every function of today is still there, with one addition: the line in rule 5.
2. Holding SOS, who gets it, how long it takes and what comes afterwards do not change. While a sheet is open, SOS stays bright at the same place above it.
3. The words stay the same, except that **Elevation gain** is now called **Up**, as in History. The small ruler marks beside the modes go away, because the words say the same.
4. The map stays light in dark mode.

**The new line**

5. During a trek with a squad, **No connection. Your trek is still being recorded.** takes the place of the mode below **Recording**, once the squad could not be reached for 10 seconds. It disappears as soon as the connection is back. It is amber with a triangle.
   It does not appear with **Only me**, before a trek, or during the first attempt to connect. It does not appear while a message about GPS or the location is shown, because that is more important. During your own SOS it does not appear either, because the red bar says whether the SOS was sent. A recording that an SOS started has no squad, so it never appears there.

**SOS**

6. Nothing ever lies over SOS: no card, no name, no message and no part of the sheet. The name of the squad and the card of a person end before it. With very large text the name of the squad may take two lines; a longer name is cut.
7. **SOS stays at one place** before, during and after a trek, and while a sheet is open. Only the red bar of an SOS, yours or somebody else's, moves it down, so that the bar does not cover it. A bar that arrives while a finger is on SOS waits until the finger is up; the alarm itself does not wait. During a recording the sheet also keeps its height, so **Show my location** stays where it is: messages take the place of a line that is already there, the reason why a trek cannot be finished during an SOS stands inside the pale button, and the climb has its place from the start, with a pale line until there is something to show.
8. Apart from that, SOS changes its place only when the phone is turned or the size of the text is changed. It is then at its new place at once and never glides. While a finger is on SOS, nothing moves, and a second finger cannot leave the page, because that would stop the SOS.
9. The sheet is at most 60% of the height above the tabs, and the map always keeps enough room for SOS and, below it, **Show my location**. What does not fit scrolls inside the sheet. **Start trek** and **Finish trek** stay in sight.

**Movement**

10. When a trek starts or ends, the sheet glides to its new height in 0.46 seconds, like the other sheets, and its content fades. The movement is even and does not go past its end. **Show my location** goes with the sheet. SOS stands still and can be held at every moment.
11. A tap leaves no flash. A pressed button only changes its colour a little.
12. The map is drawn in its new size only once, not in every step of the movement.
13. With the phone's animations off, everything is there at once.

**Reading and touching**

14. With very large text (T16, T17), the mode cards, the numbers and the tiles stand below each other, and the climb is left out so that the map keeps its room.
15. On its side (T18, T19) and on a tablet, the sheet stands to the right of the map, SOS is at the top right of the map, and **Show my location** at its bottom right. On a low screen the climb is left out, as now.
16. Texts have a contrast of at least 4.5, signs and routes at least 3. Nothing that can be touched is smaller than 48. Everything works with a screen reader, which reads changes such as the new line once.
17. Your own place is in the middle of the part of the map that can be seen, unless the map shows a place that you opened, such as that of an SOS. The small **i** that names the source of the map stays in sight, because its terms ask for that. The MapLibre logo goes away, as in History.

## When things go wrong

| What happens | What the app does |
|---|---|
| No GPS position yet (T6) | **Recording. Waiting for GPS; this is faster under open sky.** The distance is 0.00, the pace is a dash and **Up** is 0 m, as now |
| Location is switched off (T7) | An amber message takes the place of **Recording**. The numbers so far stay |
| No connection (T8) | The new line. The map may be empty where it was not downloaded, but your route is still drawn |
| During your SOS (T9) | The red bar is at the top as now. The squad cannot be changed, and **Finish trek** is pale, with the reason inside it |
| Location was refused | The page says so in a small card, with the steps to allow it, and adds **Open settings** (T21) |
| You were removed from the squad of the trek | The app asks **Who are you trekking with?** again, as now |
| No heights are known, or the way is still short | The place of the climb shows only a pale line |

**Known limit, as today:** if GPS worked and is then lost for a long time, for example in a gorge, the screen still says **Recording**. See the decision at the end.

## How we will test it

**Claude, on the PC:** all earlier tests, changed only where they describe the old look; new tests that SOS is never covered, that it is at exactly the same place before, during and after a trek and while a sheet is open, that a red bar never covers it, that nothing moves while a finger is on it, that the new line appears and disappears at the right moments, that nothing of the old state can be tapped while it fades, that there is only one map and one SOS button, for animations off, for screen readers and for contrast; and pictures of every state in light and dark mode, with text at 200%, on its side, on a small phone and on a tablet. A last helper only checks. Claude asks the owner before using a phone, real or virtual.

**The owner, on a real phone (10 minutes). Never call 112 as a test:**

1. Look at the Trek tab outside in bright sun, then in dark mode.
2. Start a trek with a squad. Does the sheet move calmly?
3. Reach SOS at the top right with the hand that holds the phone, before and during the trek. Hold it only for a moment and let go.
4. Switch on airplane mode during the trek. The new line should appear after some seconds, and SOS should not move. Switch it off again, and the line should go away.
5. Tap a person on the map, then change the squad with its name.
6. Turn the phone on its side.
7. Finish the trek and look at it in History.

## What the owner needs to do first

Nothing.

## Not in this feature

- A warning when GPS is lost during a trek, see the end.
- A pause button, dragging the sheet, and new numbers.
- The red alarm and the page of your own SOS.
- The alarm test with the app closed, and the photos.

**Documents to change when it is built:** `design-system.md` (the olive look and the blue route end), the plan and `docs/phone-tests.md`.

## Decided

1. **GPS lost during a trek.** Today nothing tells you. A line such as **No GPS for 3 minutes** would be a new function. The owner decided on 2026-12-26 that it comes later as its own step, because the right waiting time has to be tried on real treks.
2. **The tabs stay on the left** when the phone is on its side.
