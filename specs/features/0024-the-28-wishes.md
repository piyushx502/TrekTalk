# Spec: The owner's 28 wishes, in 8 rounds

**Status:** waiting for the owner's approval. The order of the rounds was approved on 2026-12-27. Round 2 and the new name **Tracking mode** (part of 18) were approved and built on 2026-12-27. The automatic tests pass; not yet tried by the owner. On 2026-12-27 the owner approved wishes 12, 13, 24, 1 and 4 as the next step, with the logo of today; a new logo comes later and is swapped in one place. These five are built and the automatic tests pass; not yet tried on a phone. On 2026-12-28 the owner approved wishes 10, 14 and 25 (`0028-emergency-contacts-and-sliding-tabs.md`). They are built, the automatic tests pass, and the owner checked them on the Xiaomi on 2026-12-28. Everything else is not started.

**How to read this:** it says how each wish was understood. **Assumed** marks a guess, because the wish can mean different things. All guesses stand together at the end, as questions.

**What comes after the yes:** the small wishes can be built from this page. Rounds 3, 5, 6 and 7, and the bigger map (16), first get drawings or a detailed spec of their own.

## What this feature is for

The app works, but parts of it feel crowded, plain or jerky, and some things are missing. These rounds make an SOS easier to send and to notice, tidy the screens, and let a squad trek together.

## Rules for every round

1. **SOS first.** Nothing makes an SOS slower, harder to reach or easier to start by mistake.
2. **Light (wish 28).** Before and after each round we measure the size of the app, its memory, and the late pictures during movements. If one gets clearly worse, it is repaired or the owner decides. Pictures are drawn as shapes where possible, and nothing moves while it is out of sight.
3. Movements stop if the phone's animations are off. Text at 200%, light, dark, sideways and screen readers keep working.
4. No update deletes a trek, a chat or the emergency contact.
5. Changes on the real server are tested on the PC first, and the owner is asked before each one.
6. Every wish is ready only when its tests pass. "Works on a phone" is said only after the owner has tried it.

## Round 1: SOS and safety

**8 + 11. SOS while TrekTalk is closed.** *Assumed: both receiving and sending.*

- **Receiving** is built already: a loud alarm, also on silent. It has never been seen on a real phone. So the first step is a test, and then we repair what it shows.
- **Sending:** two short ways to the SOS button. During a trek, the recording notification gets **SOS**. At any time, holding the TrekTalk icon offers **SOS**. Both open the page with the SOS button. It must still be held for 3 seconds, or 5 without a trek. A single tap never sends one.
- **In the chat** of each squad that gets the SOS, a red line says **Ravi needs help**. A tap opens the SOS with the map. Later it says **Ravi is safe**. This also works for a phone that was off. Today the chat shows nothing about an SOS.
- The chat line comes from the SOS itself. It is no second message, so it cannot delay the SOS. The SOS notification stays the only alarm.

**12. "Does this phone ring?"** *Assumed: keep it, make sure that it works, and make it easier to find.* It is in Trek check today. It also gets a row under safety in Profile.

**10. Several emergency contacts.** A **+** adds more, up to 5. Each has a name (optional) and a number, and can be changed or removed. In an SOS, all of them get the text, in the order of the list. The SOS page shows for each one whether the text was sent. The contact saved today becomes the first. More people mean more paid texts: up to three for each person and SOS. All tries together stay below Android's limit of 30 texts in half an hour.

**14. Contacts of the phone.** **Choose from contacts** opens the phone's own contact list, only when you add an emergency contact. TrekTalk sees only the person you choose, and never asks for access to all contacts. Typing a number still works.

## Round 2: Quick wins

| | What the user sees |
|---|---|
| **5. Export GPX** | The large button on the trek page goes away. A **⋯** at the top opens a menu with **Export GPX** and **Delete trek** |
| **6. Xiaomi** | The word is not in About. It is in the battery advice of Trek check. It becomes: **Open Battery and choose Unrestricted or No restrictions.** The advice itself stays, because it helps an SOS to arrive |
| **17. Delete a trek** | From the **⋯** menu, after the question **Delete this trek? It cannot be brought back.** Route, totals and records change with it. A running trek cannot be deleted. Nothing changes for the squad |
| **9. Date filter** | A button in History offers **This week**, **This month**, **This year** and **Choose dates**. The list and its totals show only that time. The chosen filter is always in sight, with a cross to end it. No hits: **No treks in this time** |
| **20. Swipe to reply** | Pulling a message to the right starts a reply, with a small arrow and a short vibration. Letting go early does nothing. Holding a message still offers **Reply**. Not in a deleted squad |

## Round 3: Smooth movement

**3. Lag past the microphone.** We measure on a virtual phone first, then repair, and compare. Known so far: the phone stands still for about 0.2 to 0.5 seconds while the new page is built. No single cause was found, so a full repair is not promised. The look of the approved movement stays.

**19. One kind of movement.** The movement of the tab bar becomes the model for the whole app: slow, even, never jumping, and able to turn around halfway. We first list every movement: pages, sheets, cards, menus, chat, keys. Then the owner sees examples, and after the yes all of them change. SOS, running numbers and the maps stay as calm as now.

**25. Sliding between tabs.** A slide to the side opens the next tab, and the container in the bar follows the finger. Tapping still works.

- **No sliding on a map or inside a chat** (decided by the owner). From the Trek map you still tap the bar.
- Also none while SOS or Talk is held, in an open sheet or page, or where something else already moves sideways, such as the months in Profile.

## Round 4: Trek screen

**16. Bigger map.** The map fills the screen. The lower part shrinks to a small strip with the most important numbers, and is pulled up for the rest. SOS and **Show my location** always stay free. Built on 2026-12-28 for a running trek, at the owner's wish in pull request 24: a handle pushes the panel down to a strip with distance and time, and pulls it up again. A problem such as **Location is off** shows in the strip too. **Finish trek** is in the whole panel.

**18 + 24. Tracking mode.** **Usual recording mode** is now called **Tracking mode**. **Endurance** and **Performance** keep their names. The setting offers **Endurance**, **Performance** and **Ask every time**.

- With a default, the choice disappears from the start of a trek. Without one, the app asks, as today.
- During a trek, the mode can be changed on the Trek tab. It counts from the next position and only for this trek. The recording has no gap.
- History shows the mode that was used last.

**1. GPS calibration.** *Assumed: the first position is inexact, or the direction is wrong.* A phone cannot calibrate GPS itself. What the app can do:

- Before the start it shows how exact the position is: **Looking for GPS**, **GPS inexact, 40 m**, **GPS ready, 6 m**. You can always start at once.
- If the phone reports a poor compass, a hint shows how to move it in a figure of eight.

## Round 5: Squad treks

**27. One trek for the squad.** *Assumed, as follows.*

1. Whoever starts a trek with a squad ticks who is coming along. Everybody is ticked at first.
2. Those people get a notification: **Ravi starts a trek with Family. Are you coming?** with **Join** and **Not now**. Each phone starts its own recording only after **Join**. Nobody can switch on the position of another person.
3. The starter does not have to wait. Whoever has not answered can still join while the trek runs.
4. The squad and its chat show **Trek is running**, who started it and who is with them. Everybody in the squad may see this and look at the map, also those who stay at home.
5. While it runs, nobody can start a second trek with this squad. The app offers **Join the trek** instead. **Only me** and other squads still work.
6. Each person finishes for themselves. The squad's trek is over when the last one has finished, or after 12 hours without a sign of anybody. (Changed on 2026-12-29: the app never says that it is over without everybody having finished. The approved rules and what was built are in [spec 0034](0034-one-trek-for-the-squad.md).)
7. An SOS goes to the whole squad, as today, also to those who stayed at home.

This changes the privacy text: who is on the trek becomes visible to the squad. The server still cannot read names or positions.

## Round 6: Profile and pictures

**7 + 26. New Profile.** Today seven cards stand below each other. The new page has only what is looked at often: you with your picture, your totals, and one card for safety. Year and records move to a page **Statistics**, and the rest to a page **Settings**. No function goes away. The owner gets at least two drawn ideas to choose from.

**15. Profile picture.** You choose a photo, cut it round, or remove it. Your squads see it in the list of people, in the chat, and **on the map in place of the marker**, for you and for the others. Without a photo, the first letter stands there.

- Direction, age and fading stay visible around the picture. In an SOS the marker is clearly red.
- The details are in [spec 0026](0026-profile-picture.md). It is made small, about 10 KB, and loses its hidden details. It is locked, so the server cannot read it. After you leave a squad, new members there do not get it.

## Round 7: New look

**22. More graphics.** Drawings that fit a trek, such as hills, paths, weather and camps, on empty pages, heads of pages, and at the end of a trek. The Trek tab stays calm, because it is read while walking in the sun. The details are in [spec 0035](0035-more-graphics.md).

**13. Splash screen.** The logo with a short movement while the app loads. It adds no waiting time. It never appears before an SOS, an alarm or a tapped notification.

**23. Neon pink, dark (optional).** One more choice under **Appearance**, for Archit. All text stays readable. Red for SOS must be clearly different from the pink. If that fails, the pink changes, not the red.

## Round 8: Extras

**21. Better photos, and no limit on their number.** The owner decided on 2026-12-27 to remove the limit.

| | Today | New |
|---|---|---|
| Size of a photo | up to 90 KB, 1,280 dots | up to 300 KB, 2,048 dots |
| Photos at once | 5 | no limit by TrekTalk. Android's photo chooser can have its own |
| Per person | 40 in an hour, about 100 in 15 days | no limit |
| Per squad | about 250 in 15 days | no limit |
| Deleted after | 15 days | 15 days |

**One limit has to stay:** the server has a fixed amount of space for all users together. If photos could fill it, an SOS could no longer be stored. So photos get a space of their own, and everything else keeps its room. When that space is full, new photos wait and the app says so. Text, voice and SOS go on.

**Upcoming:** the photos get a Supabase project of their own, see [spec 0025](0025-photos-in-their-own-project.md). Larger photos and the end of the limits come together with it, not before.

Phones with an older version cannot show the larger photos. Many photos are made small and sent one after another, so memory does not fill.

**4. Widget** for the home screen. *Assumed content:* without a trek, **Start trek** and **SOS**. During a trek, distance, time and **SOS**. **SOS** only opens the page with the button. No position and no names are shown, because others can see the home screen. It is renewed about once a minute during a trek, and otherwise not at all.

**2. Tutorial.** At the first start, a few short pages: record, squad, talk, SOS, offline maps. **Skip** is always there, and SOS is reachable. It asks for no permission and sends nothing. It can be opened again from Profile. It comes last, because it must show the finished screens.

## When things go wrong

| What happens | What the app does |
|---|---|
| The phone is off or has no signal during an SOS | The alarm comes late or never, as today. The red line is in the chat as soon as the phone is connected |
| One of several emergency texts fails | Only that one is tried again. The others are not sent twice |
| The app is closed while a trek is being deleted | The trek is either there completely or gone completely |
| GPS never gets exact | The trek can still be started and says so |
| Two people start a trek for one squad without signal | Both recordings go on. The earlier one becomes the squad's trek, and the other joins it. No recording is lost |
| The starter's phone goes off | The squad's trek goes on for the others |
| Somebody has an older version | They can start a trek as today. The new phones show it and do not stop it |
| A profile picture cannot be loaded | The first letter stands there |
| The space for photos is full | The photo waits, and the app says so. Text, voice and SOS go on |

## How we will test it

**Claude, on the PC:** all earlier tests in every round, and new ones for each rule above. For SOS: never by a single tap, never late because of the chat line, never twice to a contact. For squad treks: three simulated phones, with and without signal, and two starts at once. Pictures of all changed screens. Measurements before and after.

**The owner, on both real phones:** a short list for each round. The first one is the test alarm with TrekTalk closed and the phone locked. For emergency contacts, use only your own phones, and never call 112 as a test.

## What the owner needs to do first

Answer the questions below. Before round 1 is built, send the test alarm to both phones: **Trek check**, **Does this phone ring?**, **Send a test alarm to this phone**. Then close TrekTalk and lock the phone.

## Not in this feature

- An SOS that is sent by a single tap, or from the locked phone without opening the app.
- Any promise that an SOS arrives.
- Photos that are kept longer than 15 days.
- Starting a recording on the phone of another person.

## Choices that need approval

| | Question | Recommended |
|---|---|---|
| A | **8:** SOS while closed, receive and send as described? | Yes, both |
| B | **12:** keep the ring test and make it easier to find? | Yes |
| C | **1:** show how exact GPS is, and a hint for the compass? Or is something else wrong? | Yes, and tell me what you saw |
| D | **27:** may everybody in the squad see the trek and its map, also those who stay at home? | Yes |
| E | **27:** must each person tap **Join** on their own phone? | Yes. Android and privacy both need it |
| F | **21:** settled on 2026-12-27: photos get a project of their own, later | - |
| G | **10:** at most 5 emergency contacts? | Yes, because of the cost and Android's limit |
| H | One pull request for each round, so that you can test and merge step by step? | Yes |
