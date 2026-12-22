# Requirements

What the app must do, in short. The specs have the details and the exact numbers. If this page and a spec disagree, the spec wins.

**Tested on the PC** means that automatic tests or virtual phones cover it. **Tested by the owner** means on real phones, as recorded in the [plan](../../IMPLEMENTATION_PLAN.md).

| Number | The app must | Spec | Tested on the PC | Tested by the owner |
|---|---|---|---|---|
| R1 | Record a trek with the screen locked | [0001](../features/0001-recording-and-history.md) | Partly: GPS needs a real phone | Partly: 31 minutes indoors |
| R2 | Lose no saved position when it is stopped or updated | [0001](../features/0001-recording-and-history.md) | Yes | The update from 0.2.0 to 0.3.0 |
| R3 | Show distance, time, pace and elevation gain, without counting GPS errors | [0001](../features/0001-recording-and-history.md) | Yes | No |
| R4 | Lock every message so that only the squad can read it | [0002](../features/0002-message-format.md) | Yes | Cannot be seen on a phone |
| R5 | Handle every message once, also after a restart | [0002](../features/0002-message-format.md) | Yes | No |
| R6 | Let up to 12 phones form a squad with a QR code or link | [0003](../features/0003-squads-and-invites.md) | Yes | No |
| R7 | Reconnect by itself and fetch what was missed | [0003](../features/0003-squads-and-invites.md) | Yes | No |
| R8 | Let nobody in without the creator's or an admin's approval | [0004](../features/0004-join-approval.md) | Yes | No |
| R9 | Shut out a removed person from everything sent afterwards | [0004](../features/0004-join-approval.md) | Yes | No |
| R10 | Carry voice with about 2 seconds of delay on 4G | [0005](../features/0005-near-live-voice.md) | Partly: 4G needs a real phone | No |
| R11 | List each missed talk exactly once | [0005](../features/0005-near-live-voice.md) | Yes | No |
| R12 | Show the others on the map with the age of their position | [0006](../features/0006-squad-map-and-sos.md) | Yes | No |
| R13 | Keep sending an SOS until it is ended, also after a restart | [0006](../features/0006-squad-map-and-sos.md) | Yes | No |
| R14 | Never say that an SOS was sent when it was not | [0006](../features/0006-squad-map-and-sos.md) | Yes | No |
| R15 | Show downloaded maps without signal | [0007](../features/0007-offline-maps-and-export.md) | Yes, in airplane mode on a virtual phone | No |
| R16 | Export a trek as a GPX file that other apps can open | [0007](../features/0007-offline-maps-and-export.md) | The file follows the official rules | No |
| R17 | Show before a trek what is not set up right | [0008](../features/0008-trek-readiness-and-release.md) | No automatic test | No |
| R18 | Refuse unencrypted traffic | [0008](../features/0008-trek-readiness-and-release.md) | Yes, on a virtual phone | No |
| R19 | Last a trek of 3 hours or more without losing track or messages silently | [0008](../features/0008-trek-readiness-and-release.md) | A simulated trek of 6 hours | No |

The owner's tests are listed in [docs/phone-tests.md](../../docs/phone-tests.md).
