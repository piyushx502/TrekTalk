# Spec: A picture for each person

**Status:** approved by the owner on 2026-12-29, with A, B and C, and built. Not yet tested on a real phone or between two phones. `supabase/portraits.sql` is **not yet on the real project**. Wish 15 of [spec 0024](0024-the-28-wishes.md). The [drawings](https://claude.ai/artifact/1TXpV37MFP7S8uLoayGZRp) show choosing the picture, the map, the chat and the list of people.

## What this feature is for

You see at a glance who is where and who writes. On the map, a face is found faster than a name.

## What the user sees

1. **In Profile,** a tap on the picture beside your name offers **Choose a photo**, **Take a photo** and **Remove photo**. You move and enlarge the photo until it fits. Below stands: **All your squads see this picture.**
2. **On the map,** your picture stands in place of your marker, and those of the others in place of theirs.
3. **In the squad,** it is in the list of people and beside the messages in the chat.
4. **Without a picture,** the first letter of the name stands there.

## The rules

1. **The shape is a square with round corners.** On the map only an SOS is a circle, and that stays so. *(Changed on 2027-01-01: people are round everywhere, see [spec 0039](0039-circles-on-the-map.md).)*
2. The direction, the name and the age stay visible. A fresh position has a coloured frame. After 2 minutes the picture is paler, after 10 minutes it is grey.
3. **In an SOS there is no picture on the map.** The red circle with the exclamation mark stands there, with the name, as today.
4. The app makes the picture small, about 10 KB, and removes hidden details such as the place where it was taken.
5. It is locked on the phone for each squad. The server cannot read it.
6. One picture for all squads. Only you can change or remove yours.
7. Whoever leaves or is removed gets no new pictures, and the others no longer see theirs. The server deletes it.
8. Pictures load only when nothing more urgent needs the line, each only once, and again only after a change. An SOS never waits for one.
9. Notifications and the SOS alarm show no picture.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal | Your picture is on your phone at once. The squads get it when there is a connection |
| The photo cannot be read | The app says so. The old picture stays |
| A picture cannot be loaded | The first letter stands there. The app tries again later |
| Somebody has an older version | Everything works for them, without pictures |
| The new server file has not been run | Your picture is only on your phone, and the app says so |
| Two people stand at the same place | As today, one lies over the other. An SOS is always on top |

## How we will test it

**Claude, on the PC:** two and three simulated phones: set, change, remove, leave, be removed, a new key, no signal. A stranger gets no picture. An SOS leaves at once while pictures wait. Pictures of the map markers in all states, light and dark. Memory with 12 people.

**The owner, on both phones (5 minutes):** choose a picture and look at the other phone: map, people and chat. Change it, then remove it.

## What the owner needs to do first

Nothing for the approval. Later, one new file is run on the real server. Claude asks before that and gives the exact steps.

## Not in this feature

- Different pictures for different squads.
- The new Profile design. This only adds the picture to the page as it is.

## The choices

All three were answered with yes.

| | Question | Recommended |
|---|---|---|
| A | A square with round corners instead of a circle, because only an SOS is round? | Yes |
| B | In an SOS the red sign instead of the picture? | Yes |
