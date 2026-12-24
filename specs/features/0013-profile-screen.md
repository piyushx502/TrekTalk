# Spec: Profile screen

**Status:** the owner approved the drawings P1 to P17 and this text on 2026-12-24, and asked that privacy is covered too. Built, and installed on the owner's phone; the list in `docs/phone-tests.md` is still open.

## What this feature is for

One place for what belongs to you: your name, your totals and records, your safety settings and your offline maps. It takes the place of the Maps tab, because maps are downloaded before a trek and not needed at every moment. It is the third part of the new look, after the navbar and History.

## What the user sees

1. **The tabs** are now Trek, Squad, **Talk**, History, **Profile**. Profile is at the far right, with an icon of one person. Talk stays in the middle and works as before.
2. **Profile** has the page and the cards of History. The title stands still at the top. Cards fold below it and above the navbar.
3. **Your name** is on a dark green card with its first letter in a mint, rounded square. A tap opens a sheet to change it. Below it stands the distance of all your treks, such as **214.3 km**.
4. **Three tiles:** **Treks**, **Time** and **Climb**, for all treks together.
5. **This year:** the year and its kilometres, and a bar for each of the 12 months. This month is dark green, in dark mode mint. Sliding sideways leads to another year; 2026 is the first, because there was no app before. A tap on a month opens it: its bar spreads out into its days. The days can be moved sideways, a tap on one shows its kilometres, and the small arrow by the name of the month, or going back, leads to the year (the owner, 2026-12-24).
6. **Your records:** **Longest trek**, **Most climb** and **Highest place**, each with its day. A tap opens the page of that trek, and the arrow back leads to Profile. A tap on the tile **Treks** opens the list in History, and going back leads to Profile. (Both asked for by the owner on 2026-12-24.)
7. **Offline maps:** a card with a small map, the number of areas, the space they use, and the progress of a download. A tap opens the offline maps.
8. **Safety:** **Emergency contact**, **Trek check** with the number of points to look at, and **Privacy**.
9. **The app:** **Usual recording mode**, **Light or dark**, and **About TrekTalk** with the version.
10. **Sheets.** The name, the emergency contact, the recording mode, and light or dark open in a rounded sheet that rises slowly from below.
11. **The offline maps pages** get the new look too: the list, a new area, the size check, and the question before deleting. Their words and rules stay the same. The list has an arrow back to Profile.
12. **About TrekTalk** shows the version, what happens to your data, where the map comes from, that TrekTalk does not replace the emergency services, and the licences.
13. **Before the first trek,** Profile says **No treks yet** and has a button to the Trek tab instead of the totals, the months and the records.

## The rules

**Totals and records**

1. They count finished treks only, with the same numbers as History. They are worked out on this phone and never sent.
2. They appear once all treks are worked out. Until then a dash stands there, because a sum that grows would look like a mistake.
3. The time includes rests, as in History. The longest trek is the one with the most kilometres.
4. A trek without heights does not count for the climb and the highest place. If no trek has heights, both show a dash.
5. A trek belongs to the day on which it started. A month opens on today, or on the day of its last trek.

**Name and emergency contact**

6. The name can also be changed while you are in a squad. It cannot be empty, and has the same greatest length as now. The others get the new name with the next report of your phone, which it sends about every 30 seconds while it is connected.
7. The emergency contact is the same number as on the Squad tab, and stays on this phone. It can be changed in both places.

**Settings**

8. The usual recording mode is what the Trek tab starts with. It can still be changed there for one trek, which does not change the usual mode. Without a choice it is **Endurance**. An SOS still records in Endurance.
9. **Light or dark** has **Like the phone**, **Always light** and **Always dark**, and changes the whole app at once. Without a choice it is **Like the phone**. The map stays light, as now.

**Privacy**

10. Totals, records, the usual recording mode and the choice of light or dark stay on this phone. Neither the squad nor the server gets them.
11. Of everything in Profile, the squad sees only your name. The server cannot read it.
12. The page **Privacy** and the privacy policy say this too. No new permission is needed.

**Memory and battery**

- While Profile is open and nobody touches it, it does nothing by itself: it does not look for the position again and again, and draws nothing.
- Of the small map only the strip that is seen is drawn and kept. All small maps together take at most 8 MB, and are dropped when the phone needs the memory.
- During a download, the card changes only when a number on it changes.

**Moving about**

13. A tap on the Profile tab always shows Profile itself, also if the offline maps are open.
14. A download goes on when you leave the page, as now.
15. Trek check and Privacy opened from Profile keep the Profile tab marked, and going back leads to Profile. The button for Trek check on the Trek tab stays. Privacy is only in Profile and no longer in Trek check (the owner, 2026-12-24).
16. No see-through mark after a tap. All movement is slow, even, and does not go past its end. With the phone's animations off, everything is there at once.
17. Everything works with a screen reader, with text at 200%, on its side and on a tablet. A bar says its month and its kilometres.

**What this work does not touch:** the squad module and the database. The two new settings are kept in the phone's small settings, not in the database.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal | Profile works. A card without a map picture is plain mint |
| No name yet | A person instead of the letter, and **Tap to add your name** |
| The name is empty or too long | The sheet says so, and the name cannot be saved |
| No emergency contact | **Not set yet**, with a triangle |
| No treks this year | The year with 0 km and flat bars |
| A download stops or waits for signal | The card says so, in the same words as the offline maps |
| The app is closed while a sheet is open | Nothing changes until you save |
| The app was built without a squad server | The name cannot be changed, because nobody would see it |

## How we will test it

**Claude, on the PC:** all earlier tests; new tests for the totals, the months, the records, both settings, the order of the tabs, the way back, the name and screen readers; the contrast of all colours; and pictures of every page in light and dark mode, with large text, on its side and on a small phone. Claude asks the owner before using the virtual phone.

**The owner, on real phones (10 minutes):**

1. Go through all tabs. Is Profile where your thumb expects it?
2. Compare the totals with History.
3. Change your name while both phones are in a squad. Does the other phone show it within a minute?
4. Choose **Performance** as the usual mode, close the app, and look at the Trek tab.
5. Try **Always light** and **Always dark**.
6. Download an area, go back to Profile, and watch the progress.
7. Open Offline maps, then tap the Profile tab.

## What the owner needs to do first

Nothing.

## Not in this feature

- An account, a photo, or a profile that others can open.
- Miles, other languages, and deleting single treks.
- The new look on the Trek and Squad tabs.

## Choices that were approved

1. **Light or dark** changes the earlier decision that the app always follows the phone. The owner chose this on 2026-12-24.
2. **Trek check and Privacy have the new look too.** At first they kept the old one. On 2026-12-24 the owner asked for it and chose: a dark green card at the top with **3 of 5 ready** and a bar; a card for each open point with its button; one card for all that is ready; and for Privacy a card each for this phone, the squad, the server, the map and deleting, with an icon in a mint square. The words of Privacy are the same as before. Trek check looks the same when opened from the Trek tab.
