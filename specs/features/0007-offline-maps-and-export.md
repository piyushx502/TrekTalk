# Spec: Offline maps and export

**Status:** approved by the owner on 2026-12-22.

**Changed since:** the offline maps are opened from Profile, no longer from the Trek tab, and have the new look, see [spec 0013](0013-profile-screen.md). Their rules are the same.

## What this feature is for

Use the map without signal, and take a recorded trek to other apps.

## What the user sees

- **Offline maps**, opened from the Trek tab. Move the map until the area fits a frame, give it a name, and see the expected size before tapping **Download**.
- A progress bar with **Cancel**, then a list of areas with their size and a **Delete** button for each.
- In a trek's details: **Export GPX**, which opens Android's share menu.

## The rules

1. One area holds at most 3,000 map tiles and 50 MB. These are the limits of our map provider, OpenFreeMap. If the area is too large, the app says so and asks you to zoom in.
2. Areas are downloaded in full detail, as far as OpenFreeMap offers it.
3. If the phone is on mobile data, the app asks before downloading.
4. Areas stay until you delete them. Deleting asks first.
5. A GPX file contains the route with times and heights, and the trek's date as its name. It contains no names, squad or device details.
6. The file is made on the phone. Nothing is uploaded unless you choose an app that does so.
7. The map credits OpenMapTiles and OpenStreetMap, as their terms require. Since 2026-12-28, at the owner's wish, there is no **i** on the map: the text shows for 6 seconds when a map opens, and is always in **Profile** under TrekTalk. OpenStreetMap allows this after 5 seconds.

## When things go wrong

| What happens | What the app does |
|---|---|
| Signal drops during a download | Pauses and continues by itself while the app is open. Otherwise it continues when you tap **Resume** |
| Too little storage | Says so before starting |
| Outside a downloaded area without signal | The map is empty there, but your position and trail still show |
| A trek has no points | **Export GPX** is not offered |

## How we will test it

**Claude, on the PC:** tile counts and limits; GPX files checked against the official GPX 1.1 rules, also with missing heights and interrupted treks.

**The owner:** download a small area, turn on airplane mode and move around in it. Export a trek and open it in another map app.

## Known limit

OpenFreeMap has no contour lines, so steepness is not visible on the map.
