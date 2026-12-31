# Spec: Sliding from the Trek tab, and round from the last tab to the first

**Status:** approved by the owner on 2026-12-31, with the moving drawing, and built. The automatic tests pass; not yet tried on a phone. Two wishes from the owner's list of 2026-12-28. On 2026-12-31 the owner chose the way round from Profile to Trek, and asked for a real sliding animation there.

## What this feature is for

Spec `0028` switched sliding off on the whole Trek tab, because a finger there moves the map. The owner wants to slide wherever there is no map. The second wish is about the way from the last tab, Profile, to the first, Trek.

## What the user sees

**On the Trek tab**

- A slide to the side on the panel below the map opens the tab beside, and the mark in the bar follows the finger, as on the other tabs. A short, quick swipe is enough. Letting go early goes back.
- This works on the whole panel: before, during and after a trek, and also when the panel is pushed down to its strip.
- The page that asks for the location has no map. There, a slide works everywhere except on SOS.
- On the map nothing changes: a finger moves the map.

**From the last tab to the first**

- On Profile, a slide in the same direction as before leads on to Trek. Profile glides away in the direction of the finger and uncovers Trek. The mark glides back along the whole bar, past Talk, to Trek.
- On the panel of Trek, a slide the other way brings Profile back: it glides in over the map.

**The other ways to and from Trek** get the same movement, or only one of them would slide:

- History glides over the map like Profile, when its tab is tapped.
- When Squad opens, only its list glides in, because SOS stands in the head of the page. When Squad makes way for Trek, it glides away over the map, but its SOS button does not: the one of Trek stands in its place at once.
- After a tap, pages glide in the direction of the tabs in the bar, as between History and Profile today.

## The rules

1. **Where the finger comes down decides.** Begun on the map, it stays with the map, even if it moves onto the panel. Begun on the panel, it may go on over the map.
2. The SOS button, **Show my location**, the sign of the squad and a person's card lie on the map. No slide begins on them.
3. **Up and down stays as it is.** The panel is still pushed down and pulled up, and scrolls when it is too long. Whichever direction is clear first gets the finger until it is lifted. A slanting finger does not change the tab.
4. A slide never presses what is below the finger, such as **Start trek** or **Finish trek**.
5. Nothing slides while SOS or Talk is held, while an SOS page is open, or in a question or sheet that lies over the tab.
6. Changing the tab never stops or changes a trek. It goes on recording.
7. In a wide window the panel stands beside the map. The same rules hold there.
8. In languages that are read from right to left, everything is mirrored.
9. The climb during a trek is only a picture and takes no finger, so a slide works on it too. The climb on a page in History keeps its own sliding.
10. **The map stands still, and the other page glides over it.** Android draws the map apart, so it cannot move with a page.
11. **SOS never moves and never waits.** On the way to Trek or Squad, SOS is in its place from the first moment, nothing lies over it, and it can be held at once.
12. The page glides when the finger lifts. Until then only the mark follows the finger, as on the other tabs. The glide takes about 0.7 seconds, as between the other tabs.
13. The page that goes away takes no touch.

## When things go wrong

| What happens | What the app does |
|---|---|
| The finger turns back or lets go early | The tab stays, and the mark glides back |
| The trek ends or the panel changes during a slide | The slide goes on or the tab stays. Nothing is pressed |
| SOS is held with a second finger during a slide | The slide ends, and the tab stays |
| Another tab is tapped during the glide | It opens from there, without waiting |
| The phone's animations are off | The next tab is there at once |
| The slide begins at the very edge of the screen | Android may take it as its own **Back**, as on the other tabs |

## How we will test it

**Claude, on the PC:** automatic tests for a slide on the panel in each state of a trek, on the strip, and beside the map in a wide window; none that begins on the map or on what lies on it; up, down and slanting; no button pressed by a slide; none while SOS or Talk is held; right to left; round in both directions; SOS in its place, free and working from the first picture of each glide; and no touch for the page that goes.

**The owner, on the Xiaomi (about 5 minutes):**

1. On Trek, slide on the panel to both sides. Then move the map with one finger and enlarge it with two. The tab must stay.
2. Start a trek. Slide away and come back. The time has gone on.
3. Push the panel down and pull it up a few times, also a little slanted. The tab must stay.
4. Slide on the strip, and across **Finish trek**. Nothing is pressed.
5. Slide on from Profile to Trek, and back. Does Profile glide evenly over the map, without a flash or a jump? Then tap through the tabs.

## What the owner needs to do first

Nothing.

## Not in this feature

A page that moves along while the finger is still down; spec `0033` left that out, because it would move SOS. Sliding on the map itself.

## Choices, all approved

**Decided on 2026-12-31:** sliding on past Profile leads round to Trek, with a sliding animation.

**It also leads back, from Trek to Profile:** yes, so that a slide back always undoes a slide. The price: Profile has no SOS button, so after an accidental slide during a trek, SOS is one slide or tap further away. The other neighbour, Squad, has one.
