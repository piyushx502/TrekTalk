# 7. How the app is woken

**Status:** chosen while building [spec 0019](../../specs/features/0019-notifications.md), which the owner approved on 2026-12-24

## Why a decision was needed

[Record 6](0006-firebase-for-notifications.md) says what goes through Google. This one says what the phone does with it. Android gives a closed app only a few seconds, and an SOS has to ring for minutes.

## Decision

| Question | Answer |
|---|---|
| Library | `firebase-messaging` 26.0.3 with `firebase-installations` 20.0.1. No Analytics |
| Start | Firebase's own start with the app is taken out of the manifest. `GooglePushPhone` starts it, only in a squad and with the permission |
| Address | `FirebaseMessaging.register()`, then the Firebase installation ID. If Google changes it, `onRegistered` tells the app |
| Giving it up | `unregister()`, and the installation ID is deleted too. The first alone would leave the ID at Google |
| Receiving | Only in `SignalService`. It waits at most 4.5 seconds, because the next signal, which may be an SOS, waits behind it |
| The alarm of a closed app | `AlarmService`, a foreground service of the type `shortService`. Android ends it after 3 minutes, so it stops by itself after 170 seconds |
| If Android refuses the service | The notification itself plays the alarm, through a second channel with its own sound |
| Weekly renewal | A job of Android. No further library |

**Two channels for SOS.** The sound of a channel can never be changed. The old one is silent, because the app plays the siren itself. The new one has a sound, for when Android must play it. Android's settings therefore show both, and Trek check warns if either is off.

**Without the Firebase file** the build leaves out Google's plugin. The app works, and Trek check says that this copy was made without notifications.

## What Google's and Android's pages said on 2026-12-24

- `getToken` and `onNewToken` are outdated since version 25.1.0 ([addresses](https://firebase.google.com/docs/cloud-messaging/migrate/tokens-to-fids)).
- `RemoteNotification` was still a preview ([page](https://firebase.google.com/docs/cloud-messaging/send/v2-api)).
- A message with high priority may start a foreground service from the background, but not one for location or microphone ([page](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)). Google can lower the priority of apps that show nothing.
- `shortService` lasts about 3 minutes, needs no permission of its own, and must stop in `onTimeout` ([page](https://developer.android.com/develop/background-work/services/fgs/service-types)).
- After deletion, Google may need up to 180 days to remove an installation ID. One that is not used for 270 days no longer works.

## What else was possible

- **The recording service.** Android does not let a closed app start a service for the location.
- **A full-screen alarm.** Google Play gives that permission only to alarm clocks and calling apps.
- **Only a notification with a sound.** It cannot be stopped from inside the app and does not raise the volume.

## What follows

- If `RemoteNotification` is released, only `SignalService` changes here.
- `SosAlarm` is the only part that switches the siren, so an SOS never rings twice.
- None of this was tried with Google's real service yet. That needs a virtual or real phone.
