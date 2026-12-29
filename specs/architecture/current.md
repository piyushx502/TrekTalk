# How the app is built

TrekTalk is one Android app made of nine modules. The server is a Supabase project; its only program of our own wakes closed phones. See [api-contract.md](api-contract.md) for how the two talk, and [target.md](target.md) for the rules this layout must keep.

## Modules

| Module | Package | Holds | May use |
|---|---|---|---|
| `:app` | `com.trektalk.app` | Start of the app, tabs and navigation, and everything that needs an Android service or device: recording, sound, SOS alarm, offline map downloads | All others |
| `:core:design` | `com.trektalk.design` | Theme, map view, common parts and texts | No other module |
| `:shared` | `com.trektalk.shared` | Rules, encryption, storage, network, screen states | No other module |
| `:trek` | `com.trektalk.trek` | Trek tab, trek check, privacy page | `:core:design`, `:shared` |
| `:squad` | `com.trektalk.squad` | Squad tab, invites, voice | `:core:design`, `:shared` |
| `:sos` | `com.trektalk.sos` | SOS button, SOS screens, emergency contact | `:core:design`, `:shared` |
| `:history` | `com.trektalk.history` | List of treks, trek details, export | `:core:design`, `:shared` |
| `:maps` | `com.trektalk.maps` | Offline areas | `:core:design`, `:shared` |
| `:profile` | `com.trektalk.profile` | Profile tab: name, totals, records, settings, and About TrekTalk | `:core:design`, `:shared` |

```mermaid
graph TD
    app[":app"] --> trek[":trek"] & squad[":squad"] & sos[":sos"] & history[":history"] & maps[":maps"] & profile[":profile"]
    trek & squad & sos & history & maps & profile --> design[":core:design"]
    trek & squad & sos & history & maps & profile --> shared[":shared"]
```

`:app` also uses `:core:design` and `:shared` directly.

Feature modules do not know each other. When one shows a part of another, `:app` hands it over. The SOS button on the Trek tab is an example: `:trek` only leaves a place for it. In the same way, `:app` opens the offline maps, Trek check and Privacy from Profile.

`build-logic/` holds the settings that all modules share: `trektalk.kmp.library` for `:shared`, `trektalk.android.compose` for `:core:design`, `trektalk.android.feature` for the features. Library versions are only in `gradle/libs.versions.toml`.

## Inside `:shared`

A Kotlin Multiplatform module with one target, Android. Nearly everything is in `commonMain`, which has no Android or Java types. `androidMain` holds what only Android can do.

| Package | Holds | Main names |
|---|---|---|
| `domain` | The rules. No storage, no network | `Trek`, `trackStats`, `gpx`, `MessageReceiver`, `MessageCrypto`, `Invite`, `InviteLock`, `LiveTalks`, `TalkCutter`, `markers`, `TrekTotals` |
| `storage` | The database and small settings | `TrekDatabase`, `LocalSettings`, `SecretBox` |
| `network` | The server and its errors | `SupabaseTransport`, `AppError` |
| `data` | Brings rules, storage and network together | `TrekRepository`, `TrekRecorder`, `SquadRepository`, `SquadSession`, `SquadMap`, `Voice`, `SosCenter`, `AppSettings` |
| `presentation` | One view model for each screen or part of it | `TrekViewModel`, `HistoryViewModel`, `TrekDetailsViewModel`, `SquadViewModel`, `VoiceViewModel`, `SosViewModel`, `OfflineMapsViewModel`, `ProfileViewModel` |
| `di` | Connects the parts with Koin | `sharedModule`, `androidSharedModule`, `SharedConfig` |

`TrekTotals` (in `domain/trek`) has the totals, the months of this year and the records of all finished treks. It is worked out from the same numbers as History and not saved. `AppSettings` (in `data/settings`) has the usual recording mode, the choice of light or dark, and when photos are loaded.

`domain` uses none of the others. `presentation` uses `data` and `domain`, never the server directly.

What the phone itself must do is described in `:shared` by interfaces and written in `:app`: `Microphone`, `Loudspeaker`, `OfflineMaps`, `PhoneStatus`, `AppVisibility`, `TrackingControl`, `PushPhone`, `NoticeBoard`, `Siren`, `PhoneNetwork`, `PhotoAlbums`, `PlaceFinder` and `PhotoAlarm`.

## Inside `:app`

| Package | Holds |
|---|---|
| `tracking` | The recording service (`TrackingService`) |
| `voice` | `PhoneMicrophone`, `PhoneLoudspeaker`, `PhoneLoudness` and the Opus encoder of Android |
| `sos` | `SosRinger`: the noise of the alarm |
| `push` | Notifications and signals from Google: `SignalService`, `GooglePushPhone`, `PhoneNoticeBoard`, `PhoneSiren`, `AlarmService`, `RenewJob`, `PhotoAlarmReceiver`, and what a tap opens (`Tap`) |
| `map` | Offline areas (`PhoneOfflineMaps`), and `StableTiles`, which keeps the addresses of map tiles the same after an update of the map |
| `phone` | Battery, last known places, whether the app is on screen and whether the network is free (`AndroidPhoneNetwork`), the gallery (`PhonePhotoAlbums`), and where the phone is now (`PhonePlaceFinder`) |
| `view` | The four tabs with Talk in the middle, and the navigation between all screens |
| `di` | Tells Koin about all of the above |

## Inside a feature module

- `view/screens`: a `…Route` connects a view model and Android's permission questions to a `…Screen`. The screen only gets values and functions.
- `view/components`: parts of a screen.
- `view/navigation`: the places that can be opened, and one function that adds them to the app.
- `view/util`: small helpers.

## How a screen works

1. A view model offers one `state`. It holds everything the screen shows and never changes in place; a new one replaces it.
2. The screen calls named functions, such as `start()` or `accept(request)`.
3. Things that happen once, such as an error message, come through `effects`.

## Recording a trek

1. The user taps **Start trek**. `TrekViewModel` asks `TrackingControl`, and the recording service of `:app` starts with a notification.
2. GPS gives a position every 3 or 12 seconds. `TrekRecorder` saves it at once and passes it to `SquadMap`.
3. The map and the numbers watch the database, so they always show what is really saved.
4. If Android stops the app, the trek stays unfinished in the database. The service or the user continues it.

## Being in a squad

`SquadRepository` knows the current squad. While the phone should be connected, it keeps one `SquadSession` running:

1. Ask the server who is in the squad and which key is current.
2. Open the live channel.
3. Fetch stored messages since the last time, with one minute of overlap.
4. Report name and battery, then again every 30 seconds.
5. Send what waits in the outbox. SOS messages have their own way, so a long talk cannot hold them up.

If the connection is lost, it tries again after 1, 2, 4, 8 and then every 16 seconds.

The phone is connected while the app is on screen, while a trek is being recorded, or during its own SOS. While "I am safe" or an answer to an SOS still waits to be sent, it stays connected for up to 15 minutes more.

**Receiving.** `MessageReceiver` checks a message, then hands it on exactly once. Remembering its number and saving its content happen in one database step, so closing the app in between loses nothing. `Voice`, `SquadMap` and `SosCenter` each take what concerns them.

**Sending.** Positions, reports and pieces of voice go only to phones that are connected now. Whole talks, everything in a chat and everything about an SOS go through the outbox, are stored on the server and are then sent live as well.

## While the app is closed

1. Google wakes the app with the kind of signal and the time. `SignalService` hands it to `PushSignals`.
2. For an SOS, `SosAlarm` starts the siren at once, with the general text. `AlarmService` keeps the app running for up to 3 minutes.
3. `SquadRepository.fetchOnce` asks the server once, SOS first, without a live connection.
4. `Notices` compares what is saved with what is shown, and changes the notifications to match. It works the same way while the app is connected, so nothing appears twice.

`SosAlarm` alone switches the siren, for the open and the closed app. `PushAddress` keeps the phone's address on the server, or takes it back. Why it is built this way is in [record 7](../../docs/adr/0007-waking-a-closed-app.md).

## Before photos are deleted

The server cannot know which photos were saved, so each phone warns by itself. `PhotoWarnings` reads the unsaved photos that are deleted today or tomorrow and shows one notification for each squad. `PhotoTimes` has the rule: from 9:00 to 21:00, once a day. Only if the photos would be gone by the morning does it come at night, without a sound. If the user has switched these notifications off, `PhotoWarningState` says so and the chat shows a line instead.

After each look, `PhotoWarnings` plans the next one with `PhotoAlarm`. In `:app` that is an alarm of Android that need not be exact. It also wakes a closed app, about five times a day, and only while the phone is in a squad. `PhotoAlarmReceiver` looks again after a restart of the phone and after an update, because Android has then forgotten the alarm.

## What is saved on the phone

The database file is `treks.db`, version 12. Its tables, with the layout of every version, are in `shared/schemas/`.

| Table | Holds |
|---|---|
| `treks`, `track_points` | The recorded treks |
| `outbox` | Locked messages that wait to be stored on the server |
| `accepted_messages` | Numbers of messages already handled, for as long as such a message is accepted: 48 hours, or 15 days for talks and chat |
| `members`, `positions` | The squad and where its members were last |
| `voice_messages` | Received talks, for 15 days |
| `chat_messages`, `chat_sounds`, `chat_words` | What was written and recorded, its sound, and the words for the search, for 15 days |
| `chat_photos`, `chat_places` | The small photos of the chats, with what the gallery calls a saved copy, and the places that were sent. They go away with their message |
| `chat_reactions`, `chat_receipts`, `chat_deletions` | Reactions, who has read how far, and what was deleted |
| `trek_notes` | What was said about treks with a squad, for 15 days. The trek that is running is worked out from it |
| `chat_people`, `chat_rooms` | Names of the writers, also after they left, and how far each chat was read and fetched |
| `squad_cards` | The name, colour and picture of each squad |
| `own_sos`, `sos_answers`, `sos_alerts` | This phone's SOS and those of others |

The squad's invite and keys are in the app's settings, locked with a key from the Android Keystore. Your name and the emergency contact are there too, without that extra lock, and so are the usual recording mode, the choice of light or dark and when photos are loaded. So are the address for notifications and what was already shown. Downloaded maps are kept by the map library.

The names of the database file and of the settings must never change. An update would otherwise start empty.

## Without a server

The server address comes from `local.properties` when the app is built. If it is missing, `SharedConfig.hasServer` is false. The Squad tab then says that squads are not set up, and everything else works.

The file from Firebase, `app/google-services.json`, is also optional. Without it nothing can wake the closed app, and Trek check says so.
