# A steadier position

**Status:** the owner asked for it on 2026-12-28, in pull request 24. Built; not yet tried on a phone. On the same day the owner also asked for a better position during a trek.

## Why

GPS is off by some metres, and by more indoors. Each new position is a little elsewhere, so somebody who sits still seems to walk around.

## What the user sees

- After about 5 seconds without movement, the own dot stays where it is, the route does not scribble, and no distance is added.
- When the user walks on, all goes on as before.

## Rules

- The phone's motion sensor says whether the phone is still. It needs no permission. It is read only during a recording, or while a page shows the own position.
- Every position is saved where GPS measured it. Only what is shown and counted is held, also in an exported file.
- The squad and an SOS always get the newest measured position, never a held one.
- The map library reads GPS by itself, and also Wi-Fi and phone masts. Its dot goes through the same hold, and while GPS is fresh the other sources are not used.
- If it is not sure, it counts as moving: no sensor, no news from it for 2 seconds, or GPS measures 1 m/s or more.
- A position more than 75 m away, or twice its own inexactness, is believed even if the phone seems still.
- A position that is twice as exact takes the place of the held one, without adding distance.
- While walking, a position worse than 20 m is left out if one at least twice as exact is not older than 30 seconds. If GPS stays poor for longer, its positions count again, so that no way is missing.
- Older treks are shown with the walking rule too, so their route and distance can change a little. What is saved does not change. Holding only works for treks recorded from now on.

Not built: keeping the GPS chip fully on in Performance mode (Android 12 and newer). It costs clearly more battery, which an SOS needs. Decide after a real walk. Also smoothing the route while walking. The GPS chip already does it, and doing it twice would cut the corners of a winding path.

## Tests

- Automatic: when the phone counts as still, holding and letting go, distance, the measured position for the squad and in the storage, old treks.
- On the phone: see `docs/phone-tests.md`.
