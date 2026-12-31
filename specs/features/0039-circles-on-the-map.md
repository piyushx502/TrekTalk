# Spec: Circles on the map

**Status:** approved by the owner on 2027-01-01, with one change: the SOS sign stays as it was. Built, and on the owner's Xiaomi since 2027-01-01; not yet tried between two phones. A wish from the owner's list of 2026-12-31. The [drawings](https://claude.ai/artifact/XHkUakbPyWtNPb1VDWrJuV) show the map today and with circles, every sign enlarged, and the lists. It changes rule 1 and choice A of [spec 0026](0026-profile-picture.md), where only an SOS was round.

## What this feature is for

The owner wants people as circles instead of squares, on the map and everywhere else. An SOS was the only circle until now. It stays the only red sign, and the only one with an exclamation mark.

## What the user sees

1. **You:** your picture in a circle with a green frame. Without a picture, the green dot stays as it is today.
2. **The others:** their picture in a circle with a dark frame. Without a picture, a circle with the first letter of the name. Today a small square without a letter stands there.
3. **An SOS:** the same sign as before, a small red circle with a white exclamation mark. The owner decided that. It is half as wide as a person.
4. **Everywhere else** people are round too: in the lists, the chat, Profile and the signs of who is on a trek. Squads stay square, so a circle is always a person.

## The rules

1. Every person on the map is a circle of the same size, with or without a picture. It is as wide as the picture is today. Only your own dot without a picture is smaller.
2. The name stands above the circle, and an arrow at its edge shows the direction. The arrow is a little larger than today. **Without a current location there is only the circle, without an arrow:** for the others as soon as the last news is 2 minutes old, and for you as soon as the phone has lost its location. Today an old arrow stays. It is also missing if the direction is not known.
3. **The age stays visible, and not only by colour:**

| Last heard | With a picture | Without a picture | Name |
|---|---|---|---|
| Just now | Full colours | White letter on a dark circle | White on dark |
| After 2 minutes | Paler | Dark letter on white, dark frame | Dark on white |
| After 10 minutes | Grey | Grey letter on white, grey frame | Grey on white |

4. **Your own circle** stays at the last known place and is paler while the phone has no location. The green dot of somebody without a picture turns grey.
5. **An SOS never shows a picture or a letter.** Nothing else on the map is red. It lies above all people. Its size, its arrow and its colour do not change.
6. During your own SOS, your place is the green dot, as today.
7. The corners of a picture are cut off. The saved picture does not change, and nobody has to choose a new one.
8. A tap on a circle opens the card of the person, as today.

## When things go wrong

| What happens | What the app does |
|---|---|
| The phone has had no location at all yet | You are not on the map, because the app does not know where. The same holds for the others |
| A picture cannot be read or has not arrived | The circle with the first letter stands there |
| Somebody has no name | The circle is empty, in the same colours |
| Two people stand at the same place | As today, one lies over the other. An SOS is always on top |
| Somebody with an SOS stands where you are | The red sign lies in the middle of the larger circle of the person, so both can be seen |
| Somebody has an older version of the app | They still see squares. Nothing else changes |

## How we will test it

**Claude, on the PC:** pictures of every sign in the table and of the lists, and an automatic test that the arrow goes after 2 minutes. All earlier tests. The map itself can only be seen on a phone or a virtual phone.

**The owner, on both phones (about 5 minutes):**

1. Look at your own place on the Trek tab, with a picture and without one.
2. Start a trek on both phones. Is the other person a circle with a name and a direction?
3. Put one phone in airplane mode. After 2 minutes its circle is paler on the other phone and has no arrow, after 10 minutes grey.
4. Switch off the location of a phone. Your own circle stays and loses its arrow.
5. Look at the people in the squad, the chat and Profile: all round, and the squads square.

An SOS is tried only together with Claude, because it alarms the whole squad.

## What the owner needs to do first

Nothing for building. The pictures of the others reach a phone only when `supabase/portraits.sql` is on the real server. Until then, the first letter stands there.

## Not in this feature

- The marks of a route in History, and a place sent in the chat. They are places, not people.
- The pictures of squads. They stay square.

- A larger sign for an SOS. It was drawn, and the owner wants to keep the old one.

## Choices, all decided

| | Question | Answer |
|---|---|---|
| A | Circles for everybody on the map? And a larger SOS with a ring? | Circles yes. The SOS sign stays as it was |
| B | The first letter in the circle of somebody without a picture, instead of a small sign without a letter? | Yes |
| C | The arrow stays while the location is current, and disappears when it is not? | Yes |

**Decided on 2027-01-01:** circles everywhere, not only on the map, and no arrow on somebody without a location.
