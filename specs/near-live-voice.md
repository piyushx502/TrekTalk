# Spec: Near-live voice

**Status:** approved by the owner on 2026-12-22.

## What this feature is for

Hold a button and talk. The squad hears you a moment later, like on a walkie-talkie. People without signal get the recording when they are back.

## What the user sees

- A large **Hold to talk** button on the Squad tab. The phone vibrates when it starts recording and when it stops.
- While you talk: the seconds left. Afterwards: **Waiting**, **Sent** or **Not sent**.
- While someone else talks: **Ravi is talking**, and the button shows **Channel busy**.
- **Missed messages:** a list with the name, time and length, and a play button for each. New ones are marked.
- The first time, the app explains why it needs the microphone, then asks.

## The rules

1. A talk lasts at most 15 seconds, then stops by itself. Letting go within half a second sends nothing.
2. Voice is sent in pieces of about half a second and starts playing after a short buffer. The aim is under 2 seconds of delay on 4G.
3. The microphone is used only while you hold the button with the app on screen.
4. Others hear you if TrekTalk is on their screen or they are recording a trek, also with the screen locked.
5. After each talk, the whole recording is also stored in locked form on Supabase for 24 hours. Phones that heard every piece ignore it. Others list it as missed.
6. **Sent** means it is stored on Supabase. It does not mean that somebody heard it.
7. If two people talk at once, the talks are played one after the other.
8. Music gets quieter while a talk plays. Nothing plays by itself during a phone call; the talk goes to the missed list.
9. Received talks are kept on the phone for 24 hours, then deleted. Your own are not kept once they are sent.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal while talking | Keeps the recording, shows **Waiting** and sends it when signal returns |
| Still no signal after 30 minutes | Shows **Not sent** and drops it, because old talk confuses people |
| Signal drops in the middle of a talk | Listeners hear what arrived. The full recording is listed as missed later |
| The rest of a talk never arrives | After 3 seconds the channel is free again |
| The microphone is refused or used by another app | Says so. Listening still works |
| A phone call comes in, or you leave the app while talking | The talk stops there and is sent as it is |
| The app is closed while a talk waits | It is sent the next time the app connects, if it is not older than 30 minutes |

## How we will test it

**Claude, on the PC:** splitting and joining talks; missing, late, repeated and mixed pieces; two talkers at once; the 15-second and 30-minute limits; missed talks listed exactly once, also after a restart; a real 15-second talk through Supabase, with the delay measured.

**The owner, with both phones:**

1. Talk from each phone on mobile data. Judge the delay and the sound.
2. Lock one phone while it records a trek, and talk from the other.
3. Put one phone in airplane mode for 5 minutes and send three talks. Each should be listed as missed exactly once.
4. Play music on one phone and talk from the other.

## Not in this feature

Headset buttons, calls with everyone talking at once, saving talks for longer, and voice over radio.
