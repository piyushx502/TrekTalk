# Spec: Squad list and choosing the squad of a trek

**Status:** the owner approved this text on 2026-12-24, including all five recommendations at the end. The owner approved the drawings S18 to S26 on the same day. Built, and tried on a virtual phone on 2026-12-24, not yet on real phones.

**Changed on 2026-12-30** by [spec 0034](0034-one-trek-for-the-squad.md): the names with ticks when a trek starts, joining a trek that runs already, and the people on the map without an own trek.

**Changes when built:** the words "one squad" in [spec 0003](0003-squads-and-invites.md) and [spec 0004](0004-join-approval.md), and rule 2 of [spec 0014](0014-several-squads-and-safe-sos.md) (which squad a trek belongs to). Drawings: boards S1, S8, S9, S12 and S14, with the SOS button of S16.

## What this feature is for

You can be in many squads at once, for example family, friends and a trek group. This part shows them in one list, gives each a name and a picture, and asks at the start of a trek which squad comes along. It is the second of six parts. The chat comes in the next one.

## What the user sees

**The list (S1, S14).** The Squad tab has the page and the folding cards of History. **Trekking now** is at the top with the squad of the running trek. Below it come the **Other squads**. Each card has the picture or a coloured tile with the first letter, the name, and for example **4 of 6 online**. Small signs show that a squad is pinned or muted. A number shows missed talks and people who want to join. The last message takes the place of **4 of 6 online** when the chat is ready.

**No squad yet (S12).** A drawing, **Create a squad** and **Join with an invite**.

**The plus button** opens a sheet with the same two choices.

- **Create a squad** asks for the squad's name, and for your name if it is missing. A colour is already chosen. Then the invite is shown.
- **Join with an invite** works as today: scan or paste, then wait to be accepted. A card **Waiting to be accepted** with your number stands in the list meanwhile. You stay in all your other squads.

**Details (S8).** A tap on a card opens a sheet to drag up. From 0016 on, a tap opens the chat, and a tap on the name there opens this sheet. It has:

- the picture, the name, **6 people, 4 online**, and a button for the invite
- people who want to join, with their number, **Decline** and **Accept**
- **People**, with role, last seen and battery. A tap on a person offers what the Squad tab offers today, such as **Make admin**
- **Missed talks**, until they move into the chat with spec 0017
- **Mute messages**, **Keep at the top** and **Leave squad**

**Name and picture.** The creator and admins tap the name or picture in the details. A sheet offers the name, six colours, **Choose a photo** and **Remove photo**.

**Starting a trek (S9).** After **Start trek**, a sheet asks **Who are you trekking with?** It lists your squads and **Only me**. The squad of your last trek is already ticked, so a second tap on **Start trek** is enough. While recording, the Trek tab shows the name of the squad, or **Only me**.

**"Only me" without an emergency contact.** The app asks for a phone number, because nobody else would get an SOS. **Skip** starts the trek without one.

## The rules

**Squads**

1. You can be in any number of squads. You can be the creator of 20 at most, which is the limit on the server today. Each squad has up to 12 phones.
2. Pinned squads come first, then the others by their latest event: a talk, a request, or the day you joined. The squad of the running trek is always at the top.
3. You can wait for one squad at a time. Asking to join another takes the first request back, and the app says so before.
4. Leaving asks first and names the squad. It affects only that squad.

**Name and picture**

5. A name has 1 to 30 characters. Two squads may have the same name.
6. Everyone in the squad sees the same name, colour and picture. Pin and mute are only yours, stay on this phone, and nobody is told. Since [spec 0019](0019-notifications.md) our server knows which squads you muted, if you allow notifications. The squad is still not told.
7. A photo is cut to a small square and made smaller on the phone, to about 10 KB. Its hidden details, such as the place where it was taken, are removed. The app uses Android's photo picker, so it needs no permission and sees only the photo you choose.
8. Name, colour and picture are locked on the phone. The server cannot read them.
9. A phone downloads a picture once, and again only after it was changed.
10. A squad from before this update has no name. Until it gets one, it shows the names of its members, such as **Ravi, Meera**.

**The squad of a trek**

11. Only the chosen squad gets your live position, your live talk and your SOS. With **Only me**, no squad gets any of them. Your other squads still see your name, battery and when you were last online.
12. The choice belongs to one trek. It survives closing the app and restarting the phone, and ends when the trek ends.
13. The question comes at every start, also with only one squad. Without any squad it is left out, and the trek counts as **Only me**.
14. During a trek, the Trek map shows the people of the chosen squad. Without a trek, it shows people from all your squads who share their position.
15. A recording that was started by an SOS has no chosen squad. Another SOS during it goes to all squads again, after 5 seconds of holding.

**Talk**

16. You can talk only during a trek with a squad. Until spec 0017, someone with exactly one squad can also talk without a trek. Otherwise the Talk button is dimmed, and a tap says why.
17. During a trek, only talks of the chosen squad play aloud. Talks of other squads wait in **Missed talks**.
18. Without a trek, talks of all squads that are not muted play aloud, one after the other.

**Mute**

19. A muted squad plays nothing aloud, and its card shows no number for talks. Requests to join still show. **An SOS always rings, muted or not.** While you trek with a muted squad, its live talk plays aloud.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal | The list, names, pictures and choosing a squad all work. A line says **No connection** |
| No signal while changing the name or picture | Says that it could not be saved. The old one stays |
| Two admins change the name at the same time | The later one counts, for everyone |
| The photo cannot be read | Says so. The old picture stays |
| You were removed from a squad | The squad disappears from the list, and a message names it |
| You leave, or are removed from, the squad of the running trek | The trek goes on, and nobody gets your position. The app asks **Who are you trekking with?** again. Until you answer, an SOS goes to all your remaining squads |
| The same happens during an SOS that only this squad gets | If you were removed, all your other squads get the SOS at once. If you left by yourself, a button offers **Also tell my squads** |
| An interrupted trek goes on, but has no squad, for example after an update | The app asks **Who are you trekking with?** first |
| You choose the wrong squad, or **Only me**, by mistake | A tap on the name on the Trek tab changes it, after a question. Not during an SOS |
| The app is closed while the sheet is open | No trek has started |
| A phone still has 0.8.0 | It stays in the squad and gets SOS and talk as before, but sees no name or picture |
| The database file has not been run yet | Everything works, except that names and pictures cannot be saved. The app says so |

## How we will test it

**Claude, on the PC:**

- With no, one, two and twenty squads: the order of the list, pin, mute, leaving and being removed.
- Position, talk and SOS reach only the chosen squad, and with **Only me** no squad.
- The choice survives a restart, and never carries over to the next trek or the next SOS.
- A muted squad stays silent, but its SOS rings.
- Two squads talk at once. Nothing is mixed or lost.
- The name and picture never appear in readable form in what is sent, or in the log. A photo loses its hidden details.
- The database file, first on a local database only: only the creator and admins can change the name, and strangers can read nothing.
- The update keeps the squad and every trek. All screens in light, dark, sideways, and with text at 200%.

**The owner, with both phones (about 20 minutes). Never call 112 as a test:**

1. Update both phones. The squad and all treks should still be there.
2. Give the squad a name and a photo. The other phone should show them.
3. Create a second squad and let the other phone join it.
4. Start a trek with one of the two squads. Talk, and check the position on the other phone.
5. Mute that squad on the other phone and send a test SOS. It should ring. Tap **I am safe**.
6. Start a trek with **Only me**. The other phone should not get your position.
7. Hold SOS for 3 seconds. Only the text to your emergency contact should open. Do not send it.

## What the owner needs to do first

Nothing before the building starts. When the code is ready, run one new database file in Supabase. It adds the place for the locked name and picture. Claude gives the exact steps.

## Not in this feature

Chat, search and the last message on a card (0016), voice messages (0017), photos in the chat (0018), and notifications while the app is closed (0019). The list has no search button until 0016. The navbar stays as it is.

**Important limit until [spec 0019](0019-notifications.md):** a closed app receives no SOS.

## Choices approved with this spec

The recommendation counts in each of them.

1. **Who can change the squad's name and picture?** Recommended: the creator and admins, as with accepting people. The other way is everybody in the squad.
2. **Changing the squad during a trek.** You decided that it is chosen at the start. If the wrong one is ticked, an SOS would go to the wrong people for the whole trek. Recommended: allow the change with a tap on the squad's name on the Trek tab, with a question first, but never during an SOS. The other way is to finish the trek and start a new one.
3. **No talk without a trek, already from this part on.** This follows from your decision, but today you can talk without a trek. Voice messages come only with 0017, so until then there would be no way to speak without a trek. Recommended: keep today's talk without a trek for people with exactly one squad until 0017, and apply rule 16 to everyone else.
4. **A muted squad that you trek with.** Recommended: its live talk plays aloud during that trek, because you chose to walk with these people. Afterwards it is muted again. This would be an exception to rule 19.
5. **The map without a trek.** Recommended: it shows people from all your squads who share their position with you. The other way is to show nobody.

**Drawings added after this text was approved,** approved by the owner on 2026-12-24: S18 the plus button, S19 creating a squad, S20 the invite, S21 waiting to be accepted, S22 and S26 name and picture, S23 "Only me" without an emergency contact, S24 the squad's name on the Trek tab, S25 changing the squad during a trek.
