# TrekTalk

TrekTalk is an Android app for small groups on a trek. It records your route, shows where the others are, carries short voice messages and calls your squad for help. What a squad sends is encrypted on the phone, and the server cannot read it. There is no account, no advertising and no analytics.

It is made for groups of 2 to 12 people, also where the signal is weak. If you walk alone, you can use recording, history and offline maps without a squad.

> **TrekTalk does not replace emergency services.** In an emergency, call 112. An SOS in the app reaches only your squad, and only with mobile signal or Wi-Fi.

## What it can do

- **Record a trek** with the screen locked, and show distance, time, pace and elevation gain. Every position is saved on the phone as it arrives.
- **Look back** at past treks and their climb, and export a trek as a GPX file for other map apps.
- **Use maps without signal**, after downloading an area.
- **See your totals and records** in Profile, worked out on the phone.
- **Form a squad** with a QR code or a shared invite. The creator or an admin accepts each person and can remove them.
- **See the others on the map**, always with the age of their position. Positions are shared only while recording a trek or during your own SOS.
- **Chat with the squad**: texts, voice messages, photos and the place where you are, kept for 15 days. Photos can be saved in the gallery.
- **Hold a button and talk** for up to 15 seconds. Who missed it can listen for 15 days.
- **Send an SOS** by holding a button for 3 seconds. The app says clearly if it was not sent, and keeps trying.
- **Check the phone before a trek**, for example its battery and location settings.

A phone plays live talks only with TrekTalk on screen or while recording. While it is closed, an SOS and messages come as notifications, if the phone has Google services. There are no contour lines, no route planning and no iPhone version. The [user guide](docs/user-guide.md) explains how to use everything.

## Status

The version is **0.8.0**. It is not published on Google Play.

| What | Where it stands |
|---|---|
| Features for the phone | All written |
| Tests on the PC | Automatic tests, simulated phones and virtual phones cover most of the app |
| Tests on real phones | Only an early version, 0.3.0: an update that kept all treks, and a 31-minute recording that hardly moved |
| **Not yet tested on real phones** | Squads, photos and places in the chat, voice over mobile data, positions of others, SOS, offline maps, GPX export, the new look, long recordings and battery use |
| Security | **No independent expert has reviewed it.** Until then, strangers should not rely on it |

One known limit: all members of a squad share one key, so a member could pretend to be another member. More are listed under [security and privacy](specs/conventions/security-privacy.md).

The [plan](IMPLEMENTATION_PLAN.md) has the current status and the next action. The tests that are still open are in the [phone tests](docs/phone-tests.md). A watch app and off-grid radio are planned for later.

## How it works

- **The app** is written in Kotlin with Jetpack Compose. It needs Android 10 or newer.
- **The server** is a [Supabase](https://supabase.com) project. It passes messages on and stores chat messages, talks and SOS alerts for 15 days, all of them locked. The only program of our own there wakes closed phones.
- **The map** is drawn by [MapLibre](https://maplibre.org) with data from [OpenFreeMap](https://openfreemap.org). It needs no account or key.
- **The encryption** is end to end, with published standards (AES-GCM, HKDF and P-256). The squad's keys stay on the members' phones, locked by the Android Keystore. The server gets them only in locked form.

The code is split into nine modules:

| Module | What it holds |
|---|---|
| `app` | Starts everything. Recording service, sound, SOS alarm, map downloads and the tabs |
| `core/design` | Colours, text styles, the map view and common parts |
| `shared` | Everything without a screen: rules, encryption, storage, network |
| `trek`, `squad`, `sos`, `history`, `maps`, `profile` | The screens of one feature each |

More: [how the app is built](specs/architecture/current.md) and [how it talks to the server](specs/architecture/api-contract.md).

## Build and test it

You need [Android Studio](https://developer.android.com/studio) 2026.1.3 or newer with the Android SDK. Android Studio brings the right Java. On Windows, open Git Bash in the project folder:

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"

./gradlew :app:assembleDebug                              # build the app
./gradlew testDebugUnitTest :shared:testAndroidHostTest   # all automatic tests
./gradlew detekt :app:lintDebug                           # style and Android checks
```

The finished app is then `app/build/outputs/apk/debug/app-debug.apk`.

**Without `local.properties`** the app builds too. Squads are switched off, and everything else works. If Gradle cannot find the Android SDK, open the project in Android Studio once, or set `ANDROID_HOME` to the SDK's folder.

**With squads**, the file `local.properties` in the project folder needs two values from your Supabase project:

- `SUPABASE_URL`: the address of the project
- `SUPABASE_PUBLISHABLE_KEY`: its publishable key, never the secret key

Git ignores this file. Never commit it or paste its values anywhere.

> **Careful with real phones.** Uninstalling TrekTalk deletes all treks on that phone. Never run `connectedAndroidTest` there, because it uninstalls the app. Read [testing](specs/conventions/testing.md) before you connect a phone.

## Set up the server

This is needed only once, and only for squads.

1. Create a project in Supabase. The free plan is enough for tests and a few squads.
2. Allow anonymous sign-ins, and turn off public access to Realtime.
3. Open **SQL Editor** and run these files, each once and in this order. The last three have steps of their own in the [phone tests](docs/phone-tests.md):
   1. [`supabase/setup.sql`](supabase/setup.sql)
   2. [`supabase/join-approval.sql`](supabase/join-approval.sql), which deletes any squads made before it
   3. [`supabase/storage-limits.sql`](supabase/storage-limits.sql), which limits how much one person can store
   4. [`supabase/leaving-and-new-members.sql`](supabase/leaving-and-new-members.sql), for a new key when somebody leaves
   5. [`supabase/indexes-and-checks.sql`](supabase/indexes-and-checks.sql), for speed and stricter checks
   6. [`supabase/squad-looks.sql`](supabase/squad-looks.sql), for names and pictures of squads
   7. [`supabase/chat.sql`](supabase/chat.sql), which makes room for the chat and keeps messages 15 days
   8. [`supabase/notifications.sql`](supabase/notifications.sql), which wakes closed phones. It also needs a small program and a key from Google
   9. [`supabase/photos.sql`](supabase/photos.sql), which gives photos their own space. Run it when nobody is on a trek
   10. [`supabase/clean-up.sql`](supabase/clean-up.sql), which makes one clean-up an hour out of four
4. Put the two values into `local.properties` and build the app again.

A free project pauses after a week without use, so open the app the day before a trek.

## Checks and releases on GitHub

| Workflow | When it runs | What it does |
|---|---|---|
| [Checks](.github/workflows/checks.yml) | Every pull request and every change on `main` | Checks the build files, code style and Android rules, runs the automatic tests, and builds the debug and release versions. A pull request that changes only texts is not built |
| [Virtual phone](.github/workflows/virtual-phone.yml) | When voice, network rules or their tests change, before a release, and by hand | Tests sound and network rules on a virtual phone |
| [Release](.github/workflows/release.yml) | By hand, or when a version tag such as `v0.8.0` is pushed | Runs all checks again, builds the files and makes a **draft** |

A person must publish the draft. Nothing is uploaded to Google Play. The steps, and the secrets that GitHub needs, are in [release and Google Play](docs/google-play.md).

## Privacy

Treks with their totals and records, downloaded maps, the emergency contact and the app's settings stay on the phone. Names, positions, messages, photos, voice and SOS can be read only by the squad. Supabase still sees internet addresses, which squad a phone is in, and the time, type and size of messages. OpenFreeMap sees internet addresses and which parts of the map are loaded.

The details are in the [privacy policy](docs/privacy-policy.md). It is a draft until the owner has filled in the contact.

## Where to find more

| If you want to | Read |
|---|---|
| Use the app | [User guide](docs/user-guide.md) |
| Know what the app is for, and what it must do | [Overview](specs/product/overview.md) and [requirements](specs/product/requirements.md) |
| Know what must never change | [Constitution](specs/constitution.md) |
| Work on the code | [AGENTS.md](AGENTS.md), then the rules in [CLAUDE.md](CLAUDE.md) |
| Read the rules of one feature | [Feature specs](specs/features/) |
| Know why a technical decision was made | [Decisions](docs/adr/) |
| Look up a word | [Glossary](specs/glossary.md) |

## Licence and credits

**TrekTalk has no licence yet.** Whether it can be open source is still open, see the [plan](IMPLEMENTATION_PLAN.md). The repository is private.

- Map: OpenFreeMap © OpenMapTiles. Data from OpenStreetMap contributors.
- Font: Anek Latin, under the [SIL Open Font License](core/design/src/main/assets/licenses/anek-latin-OFL.txt).
- Icons: Material Symbols, under the [Apache License 2.0](core/design/src/main/assets/licenses/material-symbols-LICENSE.txt).
