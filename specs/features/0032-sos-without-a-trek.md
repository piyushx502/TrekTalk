# Spec: an SOS without a trek starts no trek

**Status:** approved by the owner on 2026-12-29 and built. Not yet tried on a real phone.
**Changes:** rule 4 of [spec 0006](0006-squad-map-and-sos.md) and point 8 of [spec 0014](0014-several-squads-and-safe-sos.md), which say that an SOS starts a recording.

## What you see

- You hold **SOS** while no trek is recording. The SOS is sent as today.
- **No trek starts.** Nothing appears in History, and the Trek tab still says that no trek is running.
- A notification says **SOS is on. TrekTalk is sending your position.** Tapping it opens the SOS.
- When you end the SOS, the notification goes and TrekTalk stops reading your position.

## Rules

1. The SOS is sent as fast as today, and the button works as today.
2. While the SOS is on, TrekTalk goes on measuring your position with the screen off, as often as in Endurance. Only the newest one is kept, for the SOS. No track is saved.
3. An SOS during a trek changes nothing. A trek that was interrupted is not continued by an SOS; the Trek tab offers it as before.
4. If you start a trek during an SOS, it records as usual. The SOS goes on.

## When things go wrong

| What happens | What TrekTalk does |
|---|---|
| Location permission is missing | The SOS is sent without a new position, and the SOS page asks for the permission, as today |
| Location is switched off | The SOS goes on with the last known position and says how old it is |
| Android stops TrekTalk, or the phone restarts | As today: the SOS goes on when TrekTalk runs again |
| Android refuses to start reading the position | The SOS goes on. A notification asks you to open TrekTalk |

As before, an SOS can fail to arrive.

## How we test it

**Claude, on the PC:** no trek after an SOS without one; the sent position follows the phone; reading stops when the SOS ends; after a restart it goes on; an SOS during a trek is as before; the SOS leaves as fast as before.

**You, with two phones, after telling your squad:** without a trek, send an SOS, lock the phone and walk for 3 minutes. The other phone's map should follow you. End the SOS and look in History: there is no new trek.
