# Spec: No standstill when the bar passes the microphone

**Status:** approved by the owner on 2026-12-28 with all recommendations. Measured, and the fast version is built. The owner has not tried it yet. Wish 3 of `0024-the-28-wishes.md`.

## What this feature is for

When a tab is tapped, the mark in the bar glides to it and passes below the microphone. On the way it can stand still for a moment, up to 0.6 seconds when the Trek tab is left. It should glide evenly.

## What is known

- The new page is built in the same moment in which the mark sets off. While the phone builds, it cannot draw the next picture, so the mark waits. This is the most likely cause, but it is not proven.
- The phone has always had a **test version** of the app. Android runs it more slowly than the version that people will get from the store. How much of the standstill comes from that was never measured.

## What the user sees

The same movement as today, with the same way, speed and look, but without the standstill. Nothing else changes.

## The rules

1. **Measure first.** The longest standstill for each change between two tabs is measured in the test version and in a fast version, which is built like the one for the store.
2. **Repair only what the numbers show.** In this order: build less of the new page in the first moment and the rest right after; then do work that is not needed for drawing somewhere else.
3. **No page is kept ready in memory all the time**, because the app must stay light (wish 28). If nothing else helps, the owner is asked first.
4. The SOS button and the microphone work from the first moment, also while the mark moves. If a repair would make the SOS button appear later on a page, it is not done.
5. The goal: in the fast version, no standstill longer than 0.1 seconds. This is a goal and no promise. If it is not reached, the owner gets the numbers and decides.

## When things go wrong

| What happens | What the app does |
|---|---|
| The phone is busy with something else | The mark goes on from where it stands and does not jump, as today |
| Animations are off in the phone | The next tab is there at once, as today |
| A tab is tapped while the mark still moves | It turns to the new tab, as today |

## How we will test it

**Claude, on the PC:** all automatic tests, and new ones: the SOS button and the microphone are there from the first picture of every tab, and the whole page is there right after it. The standstill is measured on a virtual phone, before and after, five times for each change. The size of the app and its memory are compared too.

**The owner, on the Xiaomi (5 minutes):**

1. Install the fast version. It goes over the one of today, and all treks stay.
2. Tap through all tabs, there and back, three times. Watch the mark at the microphone.
3. Say whether it is smooth, better or the same.

## What the owner needs to do first

Nothing.

## Not in this feature

New movements or another look. The same smooth movements everywhere are wish 19.

## Choices that need approval

| | Question | Recommendation |
|---|---|---|
| 1 | May Claude use one virtual phone on this PC to measure? | Yes. Without it, nobody can show that it got better |
| 2 | May there be a fast version for the owner's phone, made only for testing and never for the store? | Yes. Then the owner judges what people will really get |
| 3 | Is it finished at 0.1 seconds or less, or when the owner says that it is smooth? | Whichever comes first |

## What the measurement showed

On the virtual phone, five times for each change between two tabs, on 2026-12-28. The number is the longest time that one picture took, in seconds, in the middle one of the five tries.

| Change | Test version of today | Fast version |
|---|---|---|
| Trek to Squad | 0.14 | 0.09 |
| Trek to History | 0.29 | 0.10 |
| Trek to Profile | 0.27 | 0.12 |
| Squad to Trek | 0.24 | 0.11 |
| History to Trek | 0.24 | 0.10 |
| Profile to Trek | 0.22 | 0.14 |
| Squad to History | 0.34 | 0.07 |
| Squad to Profile | 0.29 | 0.07 |
| History to Squad | 0.12 | 0.05 |
| History to Profile | 0.30 | 0.09 |
| Profile to Squad | 0.10 | 0.04 |
| Profile to History | 0.29 | 0.09 |

- **Most of the standstill comes from the test version.** Android runs it more slowly. The version for the store does not have this.
- **The goal of 0.1 seconds is met for 7 of the 12 changes.** The other five all have to do with the Trek tab. They are just above it, at 0.101 to 0.135. The slowest single try of the fast version was 0.14. This virtual phone is slow at drawing, so only a real phone can show how it feels.
- Freshly installed, the fast version stood still for up to about 0.4 seconds. Android prepares an app in the background, mostly at night while it is charged. So it is tested only after that was done by hand.
- With the Trek tab, what is left is mostly building the page. The map needs about 0.03 seconds to stop. Stopping it later was considered and left out: taps on the new page would have done nothing for a second.
- One small repair in the drawing of the mark: Android 17 copied its whole outline for each point. It saves work in every picture, but changed the numbers too little to prove it.
- Size of the app: 56 MB instead of 110 MB. Memory: about 210 MB instead of 330 MB. Both come from the fast version, not from the repair.

The fast version is built with `./gradlew :app:assembleFast`. It has the same signature as the test version, so it can be installed over it with `adb install -r`, and all treks stay. After that: `adb shell cmd package compile -m speed-profile -f com.trektalk.app`.
