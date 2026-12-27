# Spec: Several squads and safe SOS

**Status:** approved by the owner on 2026-12-24, including all five choices at the end.

**Changed since:** [Spec 0015](0015-squad-list.md) switches several squads on and brings the choice of the squad for a trek (rule 2). Since [spec 0020](0020-automatic-emergency-text.md) the text to the emergency contact sends itself if the user allows it (rule 15 and choice 3).

**Changes when built:** rule 1 of [spec 0003](0003-squads-and-invites.md) (one squad at a time), and rules 1, 4 and 5 of [spec 0006](0006-squad-map-and-sos.md) (who gets a position and an SOS). Drawings: boards S10, S11, S16 and S17.

## What this feature is for

Later you can be in many squads at once: family, friends, a trek group. This part prepares the app for that and makes SOS safe first. It is the first of six parts. The squad list and the chat come in the next ones.

## What the user sees

Little changes yet. You can still join only one squad, until the squad list is ready (spec 0015).

**The SOS button** becomes a red pill with a warning sign and **SOS**, on every screen that has it. It fills with dark red while you hold it.

**SOS during a trek with a squad:** hold for 3 seconds, as today. Only that squad gets it.

**SOS without a trek:** after 1 second of holding, a card appears: **You are not on a trek. Keep holding to send an SOS to all your squads. Let go to stop.** It counts down. At 5 seconds the SOS is sent.

**SOS on a trek with "Only me":** hold for 3 seconds. No squad gets it. The screen says **Your text is ready to send**, with the largest button **Text my emergency contact**, then **Call 112**.

**After sending to several squads,** the SOS screen says for example **Sent to 4 of 5 squads**, and lists each squad with one of these:

- **NOT SENT, still trying**
- **Sent, nobody has answered**
- **Seen by Ravi**

## The rules

**Squads**

1. A person can be in any number of squads. Each has its own key, members and messages, as today.
2. A trek belongs to one squad or to "Only me". Until spec 0015 brings the choice, a trek belongs to the one squad you are in.
3. Only the trek's squad gets your live position and your live talk.
4. While the app is connected, it is connected to **all** your squads, so an SOS from any of them rings. Squads that are not on your trek use almost none of the free limit.
5. A talk goes to the squad it was started for, to its end.

**SOS**

6. An SOS is saved on the phone before anything is sent, as today. Only with full storage the text to the emergency contact goes out before.
7. Who gets it is fixed when it starts: the trek's squad, all squads, or only the emergency contact. It stays so until **I am safe**. The only exception, since spec 0015: if it turns out that you were removed from the only squad that gets it, or that this squad was deleted, all your other squads get it.
8. An SOS without a trek still starts a recording, so that the phone keeps its position. The SOS still goes to all squads.
9. Each squad gets its own copy, with its own state. A problem in one squad never delays or deletes the SOS for another.
10. **Sent** without a number appears only when every squad has it.
11. The SOS repeats every 30 seconds for one or two squads. With more, each squad gets it every 15 seconds times the number of squads, for example every 75 seconds with five. The server accepts at most 300 urgent messages an hour from one person. The first SOS always goes to every squad at once.
12. After somebody in a squad has seen it, that squad gets it every 2 minutes, or more slowly if rule 11 says so.
13. **I am safe** is told to every squad that may have received the SOS.
14. Someone who shares two squads with you gets one alarm, not two.
15. The app only prepares the text to the emergency contact. **You press send.** The app cannot see whether it was sent, and says so.

**Keys and new members**

16. When someone leaves, the squad gets a new key. The phone of the creator or an admin makes it, the next time one of them is connected. Until then the old key stays in use, but the server already blocks the person who left.
17. New members get only messages stored after they joined.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal | **NOT SENT, still trying** for each squad, for as long as it takes |
| One squad gets the SOS, another does not | Shows both states, and keeps trying for the missing one |
| Nobody has it after 30 seconds | **Call 112** and **Text my emergency contact** become the largest buttons, as today |
| You let go before 5 seconds without a trek | Nothing is sent |
| You are in no squad | Says that nobody will receive it, and offers 112 and the text at once, as today |
| "Only me", but no emergency contact is saved | The text opens without a number, and **Call 112** is the largest button |
| The app is closed or the phone restarts | The SOS continues when TrekTalk runs again, for the same squads |
| You leave a squad during your SOS | That squad is told **I am safe** first, or the app says that it could not tell them |
| The update from the old version fails halfway | The old squad and its key are deleted only after the new copy has been checked |

**Important limit until [spec 0019](0019-notifications.md):** a closed app receives no SOS. Since then it can be woken, but this is never certain.

## How we will test it

**Claude, on the PC:**

- An SOS to one, two and five simulated squads: one without signal, one full of errors, answers from only one, restarts at every point.
- An SOS for one squad never removes the waiting SOS of another.
- With ten squads, the SOS stays under the server's limit for an hour.
- "Only me" sends nothing to any squad.
- Talk stays with its squad when another one is opened.
- A person who leaves cannot read new messages. A new member cannot read old ones.
- The update keeps the squad, its key and every trek, from every earlier version.
- The database file, first on a local database only.

**The owner, with both phones (about 15 minutes). Never call 112 as a test:**

1. Update both phones. The squad and all treks should still be there.
2. During a trek, send a test SOS. The other phone should ring.
3. Without a trek, hold SOS and let go after 3 seconds. Nothing should be sent.
4. Without a trek, hold SOS for 5 seconds. The other phone should ring.

"Only me" and several squads are tested on phones with spec 0015.

## What the owner needs to do first

After approval and when the code is ready: run one new database file in Supabase. Claude gives the exact steps. `supabase/storage-limits.sql` must have been run before it. Both phones should then be updated.

## Not in this feature

The squad list, squad names and pictures, choosing a squad for a trek, chat, and push notifications.

## Choices approved with this spec

1. **The card appears after 1 second** of holding, so that a short touch shows nothing. Recommended.
2. **SOS repeats more slowly with three or more squads** (rule 11). The other way is a higher limit on the server, which makes misuse easier. Recommended: slower.
3. **You press send for the emergency contact** (rule 15). Sending by itself would need permission to send SMS, which Google Play restricts. Recommended: keep pressing send.
4. **A button "Also tell my squads"** on the "Only me" SOS screen. You decided that only the emergency contact gets this SOS, so nothing would happen by itself. It would help if the text cannot be sent, but the internet works. Recommended: yes.
5. **When a trek with "Only me" starts and no emergency contact is saved,** the app asks for one. It can be skipped. Recommended: yes, in spec 0015.
