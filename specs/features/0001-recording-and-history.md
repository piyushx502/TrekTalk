# Spec: Recording and history

**Status:** describes the app as it is. The feature was built before specs were required, so this text was written from the app itself and the owner has not approved it.

## What this feature is for

Record a trek with the phone in your pocket, watch the route while you walk, and look at it again later. It works without signal and without a squad.

## What the user sees

**The first time.** The Trek tab explains why the app needs your precise location and notifications, then asks. If you refuse, it says that it cannot record and offers **Open settings**.

**Before a trek**

- The map with your position.
- A choice between **Endurance** and **Performance**, with one line about each.
- **Trek check** (see [0008](0008-trek-readiness-and-release.md)) and **Start trek**.

**While recording**

- The route on the map, and **Recording**. Until the first position is found, it says that it is waiting for GPS.
- Distance, time, average pace and elevation gain.
- A notification, **Recording your trek**, for as long as the recording runs. Tapping it opens the app.
- **Finish trek**, which asks first.

**After an interruption.** The Trek tab says **Your trek was interrupted** and offers **Finish trek** and **Continue**.

**History tab**

- All finished treks, newest first. How they look and move is described in [0011](0011-history-screen.md).
- Tapping one opens the map with the whole route, the same four numbers and **Export GPX** (see [0007](0007-offline-maps-and-export.md)).

## The rules

**Recording**

1. Endurance saves a position about every 12 seconds, Performance every 3 seconds. Endurance is the default.
2. Recording continues with the screen locked and while other apps are open.
3. Every position is saved on the phone as soon as it arrives.
4. There is only one unfinished trek at a time. Starting again continues it, in the mode it was started with.
5. A trek without any position is not kept.
6. An interrupted trek that you finish ends at its last saved position, not at the time you tap the button.
7. A trek cannot be finished during your own SOS, because the recording keeps your position coming (see [0006](0006-squad-map-and-sos.md)).
8. Positions come directly from GPS, not from Google's location service.

**The numbers**

1. Every position stays saved. The rules below only decide what counts for the route on the map and the numbers.
2. A position that is less exact than 50 metres does not count.
3. A position that nobody could have reached at 250 km/h does not count, unless five in a row fit together.
4. Movements under 8 metres are ignored, because GPS wobbles while you stand still. If a position is less exact than 8 metres, the limit is its own accuracy.
5. Heights are averaged over 5 positions, and changes under 8 metres are ignored. Elevation gain adds up only the climbs.
6. Pace is the average over the whole trek. Under 50 metres it shows a dash.

## When things go wrong

| What happens | What the app does |
|---|---|
| Location is switched off when you tap **Start trek** | Says so and offers to open Android's settings. Nothing starts |
| Location is switched off while recording | Says so on the Trek tab. Recording goes on when it is back on |
| GPS finds no position | Keeps waiting and says so |
| Android stops the app | Everything up to then is saved. If Android starts the recording again, the trek continues by itself |
| Android does not allow the recording to start again | A notification asks you to open TrekTalk. The app then offers **Continue** or **Finish trek** |
| The phone switches off | The same: open the app and choose |
| The app is updated | All treks and positions stay |

## How it is tested

**On the PC (automatic tests)**

- `TrekDaoTest`: an unfinished trek after a restart, the end of an interrupted trek, treks without positions.
- `TrackStatsTest`: distance, wrong and inexact positions, standing still, height, pace.
- `MessageStorageTest`: an update from every earlier version of the database keeps every trek and position.
- `LongTrekTest`: a simulated trek of six hours loses no position.

**On real phones (the owner).** One indoor recording of 31 minutes on the Xiaomi had no gap over 24 seconds, but the phone stayed within 9 metres. The 30-minute walk with locked screens is still to be done; see [the phone tests](../../docs/phone-tests.md).

## Known limits

- A single trek cannot be deleted.
- Heights from GPS can be tens of metres wrong.
- Some phone makers stop apps in the background. The battery setting in **Trek check** matters most.
