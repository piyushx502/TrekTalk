# Spec: New Profile page

**Status:** approved by the owner on 2026-12-29 and built. Not yet tested on a real phone. The owner chose the look **B2 Trail** on 2026-12-29 from the [drawings](https://claude.ai/artifact/1TXpV37MFP7S8uLoayGZRp). Wishes 7 and 26 of `0024-the-28-wishes.md`. The picture of a person (wish 15) comes after it, in `0026-profile-picture.md`.

## What this feature is for

Profile has seven cards below each other today. The new page shows only what you look at often: you, your totals and your safety. The rest is one tap away.

## What the user sees

1. **At the top, a mountain landscape** with the first letter of your name, large, and your name below it. A tap on either changes the name, as today.
2. **A dotted path** leads up to you. Your totals are places along it: **All your treks** (kilometres), **Treks** and **Climb**. A tap on **Treks** opens History, as today.
3. **Safety:** **Emergency contacts**, **Text during an SOS** and **Trek check**, with their warnings.
4. **Two tiles:** **Statistics** and **Settings**.
5. **The page Statistics:** the total time, the year with its months and days, and your records. They work as today.
6. **The page Settings:** **Offline maps**, **Tracking mode**, **Light or dark**, **Loading photos**, **Does this phone ring?**, **Privacy** and **About TrekTalk**. They work as today.
7. **In dark mode** the landscape is a night with stars.

## The rules

1. **No function goes away,** and no number is worked out in a new way.
2. A warning about safety is always on the first page, never only in Settings.
3. The landscape is drawn as shapes, not as a photo. Nothing in it moves by itself, so it costs no battery.
4. Going back from Statistics or Settings leads to Profile at the same place. A tap on the Profile tab always shows Profile itself.
5. Whatever led to Offline maps, Trek check or Privacy before still does, also from other tabs and notifications.
6. With large text or on its side, the totals stand below each other without the path, so that nothing overlaps. A long name keeps the path, because the path begins below the name.
7. A screen reader reads name, totals, safety, Statistics, Settings, in this order, and skips the landscape.

## When things go wrong

| What happens | What the app does |
|---|---|
| No treks yet | The landscape without places, **No treks yet**, and the button to the Trek tab |
| The totals are still being worked out | A dash at each place, as today |
| No name yet | A person instead of the letter, and **Tap to add your name** |
| No emergency contact | **Not set yet**, with a triangle, as today |
| A map is being downloaded | Offline maps in Settings shows the progress. The download goes on |

## How we will test it

**Claude, on the PC:** all earlier tests; new ones that every function of today can still be reached, for the way back, for large numbers and long names, and for the screen reader; the contrast of all colours; pictures of the three pages in light, dark, with large text, on its side and on a small phone; size and memory before and after.

**The owner, on the phone (5 minutes):** look at Profile in light and dark; open Statistics, a month and a record; open Settings and each row; go back each time.

## What the owner needs to do first

Nothing. The server does not change.

## Choices, approved on 2026-12-29

| | Question | Recommendation |
|---|---|---|
| 1 | The total **Time** moves to Statistics, because the path has room for three places? | Yes |
| 2 | **Offline maps** moves to Settings, so it is one tap farther away? | Yes, it is needed before a trek and not during one |
