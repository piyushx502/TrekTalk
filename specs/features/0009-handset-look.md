# Spec: The "Handset" look

**Status:** the owner asked on 2026-12-23 for a complete redesign, built without stopping for approval. Choices that add something new are listed at the end and are not built until the owner agrees.

## What this feature is for

The app gets a look of its own that is quick to read in the sun and easy to use with one hand. It replaces the "Route card" look. Nothing the app can do is lost.

## The idea

TrekTalk looks and works like a well-made field radio.

- **The deck.** The controls stand on a lichen-coloured area at the bottom, within reach of a thumb. Everything above it only shows something.
- **Keys.** What can be pressed has a hard lower edge and goes down under the finger. What has no edge cannot be pressed.
- **Shapes.** **Start trek** has a point, **Hold to talk** is round at the bottom, **Finish trek** is square. Only the SOS button is a circle.
- **One ruler.** Things that are measured stand on the same kind of ruler: the 15 seconds of a talk, how long ago somebody was seen, the climb of a trek, a map download.

## What the user sees

1. **Trek, before:** the map, and on the deck the trek check, the two ways to record and **Start trek**. The SOS button has its own raised corner of the deck.
2. **Trek, recording:** distance, time, pace and climb above the map, and **Finish trek** on the deck.
3. **Squad:** the members, each with a ruler that shows how long ago they were seen. Missed talks and **Hold to talk** are on the deck. While talking, the ruler fills up to 15 seconds.
4. **History:** treks grouped by month, with the time each one took.
5. **Trek details:** the map, the figures and the climb of the trek. Sliding a finger along the climb shows the height at that place and marks it on the map.
6. **SOS:** still red over everything, with larger facts. If both positions are known, it also shows the direction of the person who needs help.
7. **Offline maps, trek check, privacy and all dialogs** use the same parts.

## The rules

1. SOS red is used only for an SOS. The talk button is never red.
2. Texts have a contrast of at least 4.5, borders of controls at least 3, in light and dark mode.
3. Nothing that can be touched is smaller than 48 dp. The main keys are at least 64 dp high, the talk key at least 96 dp.
4. Every screen works with text at 200%, on its side and on a tablet.
5. Holding SOS takes 3 seconds at every animation speed. **Call 112** keeps its place.
6. The app never shows something it does not know. The talk ruler shows time, not loudness, because the loudness is not measured. A direction is shown from north, because the app has no compass.
7. Movement answers a touch or explains a change, and is over in less than half a second. A climb may take a little longer to be drawn, once. Nothing moves all the time, except a bar while the app is busy.

## When things go wrong

| What happens | What the app does |
|---|---|
| The phone's animations are off | Everything appears at once and still works |
| A trek has no heights, or too few | There is no climb to show, and the figures stand alone |
| No signal, no location, no squad | The same messages as before, in the new look |

## How we will test it

**Claude, on the PC:** all earlier tests, new tests for the climb, for the place of **Call 112** and for the contrast of the colours, and pictures of the screens on a virtual phone in light, dark and with large text.

**The owner, on real phones:** the list in `docs/phone-tests.md`, and a look at the app in bright sun and with gloves (10 minutes).

## What the owner needs to do first

Nothing.

## Not in this feature

New functions. The mockups showed some that are not built: talking from the Trek tab, an "I am coming" answer, a button to silence an alarm, names for treks, and contour lines on the map.

## Choices that need approval

1. **Distance, climb and a small route drawing for each trek in History.** The numbers are saved, but this screen does not get them yet. Recommended, because treks then can be told apart.
