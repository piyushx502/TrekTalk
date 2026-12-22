# Design conventions

Everything here is in `:core:design`. The look is Material 3 with TrekTalk's own colours.

## Colours

| Colour | Light | Dark | Used for |
|---|---|---|---|
| Primary | `#1F6B45` | `#8FD6AC` | Main buttons, "Recording", "Ready" |
| Primary container | `#B9F0CC` | `#005230` | Highlighted areas |
| Secondary container | `#D3E8D8` | `#364B3D` | Selected tab and choice |
| SOS red | `#B3261E` | `#B3261E` | Everything about an SOS |

- All other colours are those of Material 3.
- The app follows the phone's light or dark mode. Colours are not taken from the wallpaper, so the app looks the same on every phone.
- **SOS red is only for SOS.** Other problems use the theme's error colour.
- Colour is never the only sign. A text or shape says the same.
- A colour is written down once, in `Color.kt`. Screens use names, not numbers.

## Text and shapes

The sizes, weights and corners of Material 3. Titles use `titleMedium` or `headlineSmall`, the numbers of a trek `titleLarge`, explanations `bodySmall`.

## Shared parts

| Part | What it shows |
|---|---|
| `TrekTalkTheme` | Colours, text styles and shapes. Wraps the whole app |
| `TrackMap` | The map with a route, this phone's position and the other members |
| `FramedMap` | The map with a frame, to choose an area |
| `StatsRow` | Distance, time, average pace and elevation gain |
| `formatDistance`, `formatDuration`, `formatPace`, `formatElevation`, `formatAway`, `agoText` | Numbers and times in the phone's own style |

A part belongs here if two features use it. They get plain values, such as `MapPoint` and `MapMarker`, and know nothing about squads or treks.

## Markers on the map

| Look | Meaning |
|---|---|
| Blue | Heard from within the last 2 minutes |
| Blue, faded | 2 to 10 minutes ago |
| Grey | More than 10 minutes ago |
| SOS red | This person sent an SOS |

A marker always has a name. It never disappears without a reason, because the last known place matters.

## Words on the screen

- Short and plain. Say what happened, then what to do: "Location is off. Turn it on to continue recording."
- A button says what it does: **Finish trek**, not "OK".
- Never promise more than is known. **Sent** is not "received".
- Ask before anything that cannot be undone: finish, leave, remove, delete, end an SOS.
- Every icon without a visible label has a description for screen readers.

## Used outdoors

- The most important button is wide and at the bottom, within reach of a thumb.
- The SOS button must be held for 3 seconds, and a ring shows how far it is.
- Vibration marks the start and end of a talk and of holding SOS, because the screen is hard to read in the sun.
