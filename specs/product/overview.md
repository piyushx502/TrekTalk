# Product overview

## What TrekTalk is

An Android app for small groups on a trek. It records the route, shows where the others are, carries short voice messages and calls the squad for help. The server cannot read any of it.

## Who it is for

- Groups of 2 to 12 people who walk together or in smaller parties.
- People who often have weak signal or none.
- People who do not want an account or advertising.

A person who walks alone can use recording, history and offline maps without a squad.

## What it does

| Feature | In one sentence | Spec |
|---|---|---|
| Recording and history | Records the route with the screen locked, and keeps every trek on the phone | [0001](../features/0001-recording-and-history.md) |
| Message format | Locks everything a squad sends | [0002](../features/0002-message-format.md) |
| Squads and invites | Brings up to 12 phones together with a QR code or link | [0003](../features/0003-squads-and-invites.md) |
| Join approval | The creator or an admin accepts each person, and can remove them | [0004](../features/0004-join-approval.md) |
| Near-live voice | Hold a button and talk; who missed it gets the recording | [0005](../features/0005-near-live-voice.md) |
| Squad map and SOS | Shows the others on the map, and sends an alarm to all of them | [0006](../features/0006-squad-map-and-sos.md) |
| Offline maps and export | Map without signal, and routes for other apps | [0007](../features/0007-offline-maps-and-export.md) |
| Trek readiness | Checks the phone before a trek, and explains privacy | [0008](../features/0008-trek-readiness-and-release.md) |

## What it does not do

- It does not replace emergency services, and it does not call or text anyone by itself.
- It does not reach anyone without mobile signal or Wi-Fi.
- It gives no alert while the app is closed. A phone receives voice and SOS only with TrekTalk on screen or while recording.
- It has no contour lines, no route planning and no public profiles.
- It does not run on an iPhone.

## Later

A watch app and off-grid radio are in the [plan](../../IMPLEMENTATION_PLAN.md). Both need hardware that is not here yet.

## Where it stands

All phone features are written and pass the automatic tests. Most of them are not yet tested on real phones, and nobody outside the project has reviewed the security. The plan has the current status.
