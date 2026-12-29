# Spec: SOS while TrekTalk is closed, and its line in the chat

**Status:** approved by the owner on 2026-12-28 with all recommendations. Part 1, the two short ways, is built and its automatic tests pass; not yet tried on a phone. Part 2, the line in the chat, is built in look A, the red ground, which the owner chose on 2026-12-29 from the [drawing](https://claude.ai/artifact/Adpkf6CRKnznhToEMayt2q). Its automatic tests pass; not yet tried on a phone. On 2026-12-28 step 1 of the test did not work and the cause is not known; the owner put that search off. Wishes 8 and 11 of `0024-the-28-wishes.md`. It comes after wish 3 (`0029-smooth-tab-bar.md`).

## What this feature is for

In an emergency every second counts, also if TrekTalk is not open. This makes the way to the SOS button shorter. It also leaves a line in the squad's chat, so that somebody who missed the alarm still sees that a friend needs help.

## What is there already

- **Receiving:** if somebody sends an SOS, a closed phone rings loudly, also on silent. This is built, but nobody has seen it on a real phone yet.
- **Sending:** the widget has an **SOS** that opens the app at the SOS button.
- **The chat** shows nothing about an SOS.

## What the user sees

**1. Two more short ways to the SOS button**

- **During a trek,** the notification of the recording has **SOS**.
- **At any time,** hold the TrekTalk icon on the home screen and choose **SOS**.

Both only open the app at the SOS button. It must still be held, for 3 seconds, or for 5 seconds if it goes to all squads. If the phone is locked, it asks to be unlocked first.

**2. A red line in the chat** of every squad that got the SOS, at the time when it began

| When | The others read | The person reads |
|---|---|---|
| The SOS goes on | **Ravi needs help** | **You asked for help** |
| It is over | **Ravi is safe**, no longer red | **You are safe**, no longer red |

- A tap on the line of an SOS that goes on opens the SOS with the map. After it is over, a tap does nothing.
- It is one line that changes, not two.
- The list of squads shows it too, as the newest line of that chat.

The owner sees a drawing of the line, light and dark, before it is built.

## The rules

1. **A single tap never sends an SOS.** Neither the notification nor the icon can start one.
2. **The line is made on each phone from the SOS that arrived.** It is no second message. So it cannot delay the SOS, costs nothing on the server, and the server does not change.
3. The alarm stays the only sound. The line makes none and does not count as an unread message.
4. An SOS that arrives late, because the phone was off, also gets its line, at the time when it began. That works for up to 2 days, because an SOS is accepted for no longer. This is as today.
5. If the SOS is started with "Only me", no squad gets it, and no chat has a line.
6. The line stays as long as the messages of the chat, which is 15 days. Today the phone forgets an SOS after 2 days, so it has to keep the line for itself. The update adds this place and leaves treks and chats as they are. The line cannot be answered, deleted or given a reaction.
7. An SOS is shown as over only if **I am safe** has really arrived. Until then the line stays red and says how long ago the last sign of it was.

## When things go wrong

| What happens | What the app does |
|---|---|
| The phone was off or had no signal | The line comes as soon as the phone is connected. An old SOS does not ring, as today |
| The phone was off for more than 2 days | The SOS and its line never come to this phone, as today |
| "I am safe" never arrives | The line stays red, with the time of the last sign |
| No sign for more than 2 days | The line stays red. The phone has deleted the place by then, so a tap opens nothing and the arrow is gone |
| The SOS never reached the server | No chat has a line, because no squad got it |
| The person has left the squad | The line stays, with the name |
| The phone does not offer anything when the icon is held | The widget and the app itself still have the SOS button |
| Notifications are switched off | There is no SOS in the notification. The other ways stay |

## How we will test it

**Claude, on the PC:** no way in starts an SOS by itself; the SOS leaves as fast with the line as without it; one line for each SOS, also if it is sent again and again; a late SOS; two squads with the same person; an update keeps chats and treks. Pictures of the line in light, dark, with large text and sideways.

**The owner, on two phones in the same squad (about 20 minutes).** Tell everybody in the squad before. Never call 112 as a test.

1. Phone B: close TrekTalk and lock the phone. Phone A: hold SOS. **Does B ring?** Try it again with B on silent.
2. Tap the notification on B. It opens the SOS with the map.
3. Open the chat on B. It has the red line. Tap **I am safe** on A. The line changes.
4. Switch B off, send an SOS from A and end it, then switch B on. The chat has the line, and B does not ring.
5. Start a trek on A, lock it, and tap **SOS** in the notification. It opens the button and sends nothing by itself.
6. Hold the TrekTalk icon and choose **SOS**. It is the same.

If B does not ring in step 1, that is repaired first, before anything else in this spec.

## What the owner needs to do first

Step 1 of the test works with the version of today. It can be done before any code is written, and shows whether the receiving needs a repair.

## Not in this feature

- An SOS by a single tap, by the volume keys or by shaking, because it would start by mistake.
- An SOS from the locked phone without unlocking it.
- A promise that an SOS arrives. Phone makers can stop an app, and there may be no signal.

## Choices that need approval

| | Question | Recommendation |
|---|---|---|
| 1 | SOS in the notification of the trek, and when the icon is held? | Yes, both |
| 2 | One line that changes from **needs help** to **is safe**, instead of two lines? | Yes. Nobody then finds an old red line and gets a fright |
| 3 | Does the person who needs help see a line in the chat too? | Yes, then everybody sees the same chat |
| 4 | May the line stay silent and not count as unread? | Yes. The alarm is already there, and it must stay the only one |
