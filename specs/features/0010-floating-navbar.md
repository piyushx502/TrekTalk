# Spec: Floating navbar with Talk

**Status:** approved by the owner on 2026-12-23, after trying the drawings.

**Changed since:** the tabs are now Trek, Squad, **Talk**, History, Profile, see [spec 0013](0013-profile-screen.md). Maps is no longer a tab; the offline maps are opened from Profile.

## What this feature is for

The tabs get a new look, and **Talk** moves into the middle of them. You can talk to your squad from every tab, also while you look at the map, without opening Squad first.

It is the first part of a completely new look. The other screens follow later, each with its own spec.

## What the user sees

1. **The bar:** a dark green pill, slightly see-through, that floats above the bottom edge. From left to right: Trek, Squad, **Talk**, Maps, History.
2. **The open tab** stands in a mint, pill-shaped container, with a solid icon and its name beside it. The other tabs have an outlined icon and no name. The icons are drawn for TrekTalk.
3. **Changing tabs:** the name disappears, and the container gets small and glides to the new tab. Only there does it stretch and show the new name.
   **Past Talk,** every part of it hits the button in its turn. Only the part that is at Talk is pushed down into the gap below. What has not arrived yet keeps its shape, and what is through rises again at once. When all of it is through, it stretches.
4. **Talk** is a cream button with only a microphone, no word. It stands a little higher than the bar. It is a rounded square, because only the SOS button is a circle.
5. **While you hold Talk,** the whole bar becomes a timer: **Talking**, the seconds left, and a mint line that fills up. The tabs are back when you let go.
6. **Without a squad,** the same button shows a person with a plus and opens the Squad tab, where you can create or join a squad.
7. **Maps** is a new tab. It opens the offline maps. Their button on the Trek tab goes away.
8. **On the Squad tab,** the large **Hold to talk** key is gone. Missed messages, who is talking, and **Sent** or **Not sent** stay there.
9. **In dark mode,** the bar is almost black-green and Talk is a softer cream.
10. **On a tablet, or with the phone on its side,** the same pill stands upright at the side, in the same order.

## The rules

1. The bar is 76 high, and Talk stands 10 above it. Talk is 66 wide and high. The bar rises around it as one shape, with one outline in one colour. Each tab is at least 48 wide and high.
2. The bar never hides on the app's own pages. A full-screen SOS alarm still covers it.
3. Nothing important lies behind the bar. Lists can be scrolled until their last row is above it, and it never covers the SOS button.
4. All rules for talking stay as they are: at most 15 seconds, less than half a second sends nothing, and the phone vibrates at the start and the end.
5. Talk does not move or get smaller while it is held. Letting go, or sliding the thumb off it, ends the talk.
6. While you talk, the tabs cannot be touched.
7. The Squad tab still has a dot, now mint, while somebody waits to join.
8. The page opens at the tap and never waits for the movement. A tap leaves no see-through mark on the tab; the container that sets off is the answer. Between neighbours, the movement takes up to 0.75 seconds, and past Talk up to 1.2 seconds. If the phone is held up on the way, it ends later by that time instead of jumping (approved by the owner on 2026-12-26). This is an exception to the rule of the Handset look. The owner asked for both on 2026-12-23, after the first version was too fast. It is one even movement without stops or jumps, and at the end the container never moves back. If another tab is tapped on the way, the container turns around from where it is. With the phone's animations off, it is at the new tab at once.
9. Texts and icons have a contrast of at least 4.5, and the container and the edge at least 3, whatever lies behind the bar.
10. Red is still used only for an SOS.
11. A screen reader says the name of every tab and of the middle button (**Hold to talk**, **Join squad** or **Channel busy**), also where no name can be seen. With a screen reader, one tap starts a talk and the next one ends it, as now.
12. With large text, the name of the open tab grows only as far as it fits.

## When things go wrong

| What happens | What the app does |
|---|---|
| Somebody else is talking, or a missed message is playing | Talk is switched off: it loses its cream colour and lies flat. A tap says why in a short message, such as **Ravi is talking** |
| No signal while talking | As now: the talk is kept and sent later. Because **Waiting** is shown on the Squad tab, a short message says so on the other tabs |
| The talk could not be sent within 30 minutes | A short message says so on every tab |
| The microphone was never allowed | The first hold explains why it is needed, then asks. Nothing is recorded yet |
| The microphone is refused | A short message says so, and how to allow it. Listening still works |
| You asked to join, but nobody has accepted you yet | The button keeps the person with a plus and opens Squad, where you see that you are waiting |
| You are removed from the squad while you talk | The talk ends, and the button becomes the person with a plus |
| A phone call comes in, or you leave the app while talking | As now: the talk ends there and is sent as it is |

## How we will test it

**Claude, on the PC:** all earlier tests; new tests for the order of the tabs, for holding and letting go on every tab, for the button without a squad and while somebody else talks, for the seconds, for the movement in both directions and with a second tap on the way, for how evenly the pictures of the movement follow each other on a virtual phone, for screen readers and for the contrast; and pictures in light and dark mode, with text at 200%, on a small phone, on its side and on a tablet.

**The owner, on real phones (15 minutes):**

1. Open every tab with one thumb while walking. Is each icon clear without its name? Does the movement past Talk look smooth?
2. Talk from the Trek tab and from the Maps tab. Does the other phone hear it?
3. Hold Talk for longer than 15 seconds. It must end by itself.
4. Look at the bar in bright sun, then in the dark.
5. Try Talk with gloves. It is smaller than the old key.
6. Leave the squad and tap the middle button. Is it clear what the person with a plus means?

## What the owner needs to do first

Nothing.

## Not in this feature

- New colours for the other screens. Until they are redesigned, the green bar stands on the olive controls of the Trek and Squad tabs, so the map is not visible behind it there.
- Blurred glass.
- Talking with the screen locked, or from outside the app.

## Choices that need approval

None. On 2026-12-23 the owner decided that Talk shows only its icon, and that the offline maps button on the Trek tab goes away.
