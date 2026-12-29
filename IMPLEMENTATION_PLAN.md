# TrekTalk Implementation Plan

This is the only current plan. It is written so a new Claude session can start from it with no other context. The app is built **from scratch** in this folder. Older plan files elsewhere are out of date.

**Goal:** a phone app with near-live squad voice, teammate positions and SOS over 4G/5G. A watch app and off-grid LoRa radio come later, when the owner has the hardware.

## Status

Update this list at the end of every step.

- [x] Step 1: New project (opened on both phones, 2026-12-22)
- [x] Step 2: GPS tracking, map and history
- [x] Step 3: Message format and encryption
- [ ] Step 4: Supabase connection and invites (built; automatic tests pass, including two virtual phones; not yet tested on real phones)
- [ ] Step 5: Near-live voice (built; automatic tests pass, including two virtual phones; not yet tested on real phones)
- [ ] Step 6: Squad map and SOS (built; automatic tests pass, including two virtual phones; not yet tested on real phones)
- [ ] Step 7: Offline maps and export (built; automatic tests pass, including a virtual phone in airplane mode; not yet tested on real phones)
- [ ] Step 8: Two-phone trek test (the PC part is done; the test on real phones is not)
- [ ] New look "Handset" (built on this PC, replaces the earlier look "Route card"; automatic tests pass and it was tried on a virtual phone; not yet tested on real phones or put on GitHub). The spec is `specs/features/0009-handset-look.md`, the rules are in `specs/conventions/design-system.md`
- [ ] Floating tabs with Talk in the middle (built on this PC; automatic tests pass and it was tried on a virtual phone; not yet tested on real phones or put on GitHub). The spec is `specs/features/0010-floating-navbar.md`. It is the first part of a completely new look; the other screens follow, each with its own spec
- [ ] New History screen (built; automatic tests pass and it was tried on a virtual phone; not yet tested on real phones). The spec is `specs/features/0011-history-screen.md`. It is the second part of the new look
- [ ] Improved trek page in History: a sheet to drag, tiles, each kilometre, steepness, and a map that follows the route (built on the branch `trek-page`; not yet tested on real phones). The spec is `specs/features/0012-trek-page.md`
- [ ] New Profile tab with name, totals, records and settings; the offline maps are opened from it and have the new look (built on the branch `profile-screen` and installed on the owner's phone; the phone tests are still open). The spec is `specs/features/0013-profile-screen.md`. It is the third part of the new look
- [ ] Several squads and safe SOS (built and merged into `main`; automatic tests pass, and it was tried on a virtual phone, including the update from 0.8.0; not yet tested on real phones). The spec is `specs/features/0014-several-squads-and-safe-sos.md`. It is the first of six parts of the new Squad screen with chat. Several squads are switched on by spec 0015
- [ ] Squad list and choosing the squad of a trek (the spec `specs/features/0015-squad-list.md` and its drawings are approved; built; automatic tests pass, and it was tried on a virtual phone with the real server, including the update from 0.8.0, names and photos, and SOS; not yet tested on real phones or between two phones). `supabase/squad-looks.sql` is active on the real project
- [ ] Squad chat (the spec `specs/features/0016-squad-chat.md` is approved, with text and voice together; built on the branch `squad-messages`; automatic tests pass, and it was tried on one virtual phone, including the update from 0.8.0; not yet tested on real phones or between two phones). `supabase/chat.sql` is active on the real project. The handover is `docs/handover-squad-chat.md`
- [ ] Automatic text to the emergency contact during an SOS (the spec `specs/features/0020-automatic-emergency-text.md` is built and part of the branch `squad-messages`, with a new sheet for the emergency contact; automatic tests pass; not yet tested on real phones, see `docs/phone-tests.md`). Google Play must allow the SMS permission, see `docs/google-play.md`
- [ ] Notifications while the app is closed (the spec `specs/features/0019-notifications.md` is approved; the app and the server part are built on the branch `closed-app-notifications`; automatic tests pass with a stand-in for Google; not yet tried with Google's real service or on any phone). The owner must first run the server part, see `docs/phone-tests.md`
- [ ] Photos and places in the chat (the spec `specs/features/0018-chat-photos-and-places.md` and boards S36 to S43 are approved; built; automatic tests pass, and it was tried on one virtual phone with the real server, including the update from 0.8.0; not yet tested on real phones or between two phones). `supabase/photos.sql` is on the real project, checked on 2026-12-26
- [ ] New Trek screen (the spec `specs/features/0021-trek-screen.md` and its drawings T1 to T22 are approved; built, and the automatic tests pass; not yet tested on real phones). It is the last main tab in the new look
- [x] Tidier server (the spec `specs/features/0022-server-clean-up.md`; `supabase/clean-up.sql` is on the real project since 2026-12-26 and its checks say yes). `cron.log_statement` is off on the real project since 2026-12-26, so that jobs no longer fill the log
- [ ] Bug fixes and speed (the spec `specs/features/0023-bug-fixes-and-speed.md` with its 28 points is approved; built, and the automatic tests pass; not yet tested on real phones). The tab bar no longer jumps, but it can still stand still for a moment when the Trek tab is left, and no single cause was found
- [ ] The owner's 28 wishes, in 8 rounds (the spec `specs/features/0024-the-28-wishes.md`). Built: the small ones, which are Export GPX and Delete trek in a menu, a date filter in History, swipe to reply, and two texts; then the ring test in Profile, a splash screen, the tracking mode as a default and changeable during a trek, the GPS line before the start, and a widget. Automatic tests pass; not yet tried by the owner. A new logo is still to be chosen; it is swapped in one place. Then up to 5 emergency contacts, **Choose from contacts** and sliding between tabs (`specs/features/0028-emergency-contacts-and-sliding-tabs.md`, approved; built, automatic tests pass; the owner checked it on the Xiaomi on 2026-12-28). The standstill of the tab bar was measured (`specs/features/0029-smooth-tab-bar.md`, approved): most of it comes from the test version, and the owner still has to try the fast version. Next are the short ways to SOS and its line in the chat (`specs/features/0030-sos-while-closed.md`, approved; the short ways and the line in the chat are merged on 2026-12-29, not yet tried on a phone), then the new Profile page (`specs/features/0031-new-profile-page.md`, look B2 Trail, built on the branch `new-profile-page`, not yet tried on a phone) and the picture after it (`specs/features/0026-profile-picture.md`, approved and built on the branch `profile-picture`; automatic tests pass; `supabase/portraits.sql` is not yet on the real project; not yet tried on a phone). On 2026-12-29 the owner asked that an SOS without a trek starts no trek (`specs/features/0032-sos-without-a-trek.md`, approved, built on the branch `sos-without-trek`, not yet tried on a phone). Wish 19, one kind of movement (`specs/features/0033-one-kind-of-movement.md`): the owner liked the drawings on 2026-12-29 and asked for it at once; built on the branch `one-kind-of-movement`; the few movements that stay as before are listed in the spec with the reason; not yet tried on a phone. Wish 27, one trek for the squad (`specs/features/0034-one-trek-for-the-squad.md`, approved, built on the branch `squad-trek`; automatic tests pass; not yet tried on a phone; `supabase/squad-treks.sql` and the new version of `send-notifications` are not on the real project yet). Wish 22, more graphics (`specs/features/0035-more-graphics.md`, the look "Your own mountain", approved on 2026-12-29): built on the branch `more-graphics`, automatic tests pass, not yet tried on a phone. Wish 3 is put aside. The other rounds wait for the owner. Photos in their own Supabase project come later (`specs/features/0025-photos-in-their-own-project.md`)
- [ ] Checks and releases on GitHub (written: separate checks for every pull request, sound and network tests on a virtual phone, draft releases; not yet run on GitHub). A release needs the secrets listed in `docs/google-play.md`
- [ ] Step 9: Release (prepared: texts, storage limits, release build; needs the owner)
- [ ] Step 10: Watch (later, needs a watch)
- [ ] Step 11: Radio (last, needs boards)

**Virtual phones:** the Android 37.1 Play image in the SDK runs with `emulator -gpu host -no-window` (software graphics crash on the map). Two of them plus Gradle use up this PC's memory, so run `./gradlew --stop` first. `app/src/androidTest` must run **only on a virtual phone**: build it with `assembleDebugAndroidTest`, then use `adb -s emulator-5580 install` and `am instrument`. Never use `connectedAndroidTest`, because it uninstalls the app and deletes the treks on a real phone.

**Map tiles:** OpenFreeMap puts a date into each tile address and changes it with every update. `StableTiles` hides the date from the map library, because downloaded areas are found by address and would otherwise go blank after an update.

**Next action:** The owner's tests on real phones, listed in `docs/phone-tests.md`, now with the new look, the new tabs, the new History, Profile and Trek. The notifications (0019) are merged and the server part is active, but nobody has seen a real notification arrive yet. On 2026-12-28 the owner's SOS to a closed phone did not work. No fault was found in the code, the cause is open, and the owner put the search off. Before it goes on: which phone was the receiver, how was it closed, what did the sender show, and is Autostart allowed on the Xiaomi. For one trek for the squad (0034), the owner first says yes to `supabase/squad-treks.sql` and to the new version of the program `send-notifications` (it has the name `dynamic-endpoint` in Supabase), then both phones get the new version, and then comes the section "One trek for the squad" in `docs/phone-tests.md`. A chat text to the closed phone is a better first test of the alarm than the test alarm, which can ring before the app is closed. Before the next release, store `google-services.json` on GitHub as a secret and let the release use it. Photos and places (0018) are built: `supabase/photos.sql` is active, and the owner tries them between two phones. The Trek screen (0021) has the new look: the owner tests it with the section "The new Trek screen" in `docs/phone-tests.md`. The drawings (0035) are merged and wait for the section "Your own mountain" there. The bug fixes (0023) wait for the owner's merge and for the section "After the bug fixes" in `docs/phone-tests.md`. Known and open: the app closed once inside the map library during quick tab changes; the likely cause is removed, but it is not proven. An SOS is not passed on by itself to a squad that the user has left and joined again during it, only with "Tell my squad". An SOS over plain HTTP when only the live connection is blocked is recommended as the next own spec. A warning when GPS is lost during a trek comes later as its own step, because the waiting time has to be tried on real treks. All phone-app features are written, up to version 0.8.0, and every finished phase is merged into `main` in the private GitHub repository `piyushx502/TrekTalk`.

1. Done: the owner ran `supabase/storage-limits.sql` and `supabase/leaving-and-new-members.sql` in Supabase. All six live tests pass with them on the real project (2026-12-24).
2. The owner connects both phones by USB. Claude checks that no trek is being recorded, then installs 0.8.0 with `adb install -r`. Both phones still have 0.3.0.
3. The owner goes through `docs/phone-tests.md`, and Claude fixes what it finds.
4. Release: `docs/google-play.md`. The owner creates the signing key, fills in the contact in `docs/privacy-policy.md`, and arranges an independent review.

**The new Squad screen, in parts,** each with its own spec, approval and pull request: 0014 several squads and safe SOS; 0015 the list of squads, their details and choosing the squad of a trek; 0016 chat with text and voice (0017 is part of it since 2026-12-24); then 0019 push notifications with Firebase (`specs/features/0019-notifications.md`, approved and built on 2026-12-24); then 0018 photos and places. Since 0015, `SquadRepository.chooseCompany` is called with each trek and cleared when it ends, or an old "Only me" would apply to the next SOS.

**Results from real phones so far (0.3.0):** the update from 0.2.0 kept every trek and point on both phones. The Xiaomi made a 31-minute Endurance recording with 155 points and no gap over 24 s, but stayed within 9 m, so the route is untested. The 30-minute walk with locked screens is still needed for Steps 2 and 3.

**Tests on the PC (2026-12-23):**

- Six simulated phones through the real project for a minute, with positions and talk: 76 messages sent, all 380 expected copies received. Six people use about 15,000 messages an hour without talk, so the free 2 million last about 130 hours a month.
- A simulated 6-hour trek of three phones with bad signal lost no point and no talk, and memory did not grow (`LongTrekTest`).
- The release build works on a virtual phone: map, squad, voice, SOS, offline maps and export. Unencrypted traffic is refused (`NetworkTest`).
- Repeat the live tests with `./gradlew :shared:testAndroidHostTest --tests '*SupabaseLiveTest' -PliveSupabase`. Together they need about 31 anonymous sign-ins, and Supabase allows 30 an hour.

**Found in the whole-app review and fixed:** one wrong GPS point that claimed to be exact could add thousands of kilometres to a trek. Points that nobody could have reached at 250 km/h are now left out of the map line and the distance, unless five in a row agree. They stay saved on the phone. The GPX file has the same route as the map, without them.

**Known and accepted:** a member could pretend to be another member, because a squad shares one key. Somebody who creates many anonymous users could still fill the free database. Since 2026-12-27 a finished trek can be deleted from its page.

## Who does what

- **Claude** writes all code and tests. The owner does not write code, so explain in plain language and give exact clicks or commands.
- **The owner** tests on real phones, creates accounts, and approves decisions.
- **Available now:** a Windows 11 PC and two phones on Android 10 or newer. Phone 1 is a Xiaomi 22111317PI on Android 14; it connects over USB and accepts installs, but blocks simulated taps. Phone 2 is a Samsung SM-E236B on Android 14; it accepts installs and simulated taps over USB. It has a Secure Folder, so add `--user 0` to `pm list packages`.
- **Not available:** a server, a Wear OS watch, and LoRa boards. Do not design anything in Steps 1-9 that needs them.

### Working rules

1. One Git branch per step. Name branches and commits after the feature, never a step number, and never credit Claude. Commit working states. When all automatic tests pass, push the finished phase and merge it into `main` (the owner approved this on 2026-12-22). Say clearly what is not yet tested on phones.
2. Before writing code for a step, write a short plain-language spec in `specs/features/`, named like `specs/features/0002-message-format.md`. `specs/features/_TEMPLATE.md` is the pattern. It covers what the user sees, the rules, what happens when things go wrong, and how we will test it. Wait for the owner's approval before coding. This applies from Step 3; Step 2 was already written when the rule was added on 2026-12-22.
3. A step is finished only when its "Done when" list passes. Give the owner an installable APK and a short test list, then wait for the results.
4. Never claim something works on a phone unless the owner has tested it there. GPS, 4G, microphone, battery and Bluetooth cannot be checked on this PC.
5. Never print, commit or ask for secret keys. Keys live in `local.properties`, which Git ignores.
6. Check library versions and APIs in official documentation before using them. Code and SQL in this plan have not been run.
7. Ask before adding features or changing a decision below.

## Decisions already made

| Decision | Reason |
|---|---|
| Start from scratch | The owner's choice. Do not copy the old TrekTalk code unless the owner agrees |
| Supabase, not our own server | The owner has no server |
| Voice sent in half-second pieces | Fully live audio would use too many messages on Supabase's free plan |
| MapLibre, not Google Maps | Maps must work without signal |
| OpenFreeMap for map data (chosen by Claude on 2026-12-22; the owner can change it) | No account or key, commercial use allowed. Its terms allow offline downloads of up to 3,000 tiles and 50 MB each, with a unique User-Agent, and require the person integrating it to be 18 or older. MapTiler and the cheaper Thunderforest plans forbid area downloads; the free Stadia plan is non-commercial only. It has no contour lines |
| GPS directly, not Google location services | Works without signal or Google services |
| Meshtastic LoRa boards, not nRF24 with custom ESP32 firmware | Ready-made firmware, and radios pass messages on for each other |
| No voice over radio | LoRa is too slow. Radio carries positions, SOS and short text |
| Watch and radio last | The owner has no hardware for them, and wants radio at the end |
| Light or dark: the app follows the phone, unless the user chooses **Always light** or **Always dark** in Profile | The owner's choice on 2026-12-24. Before, the app always followed the phone |
| Heart rate is never sent to the squad | Privacy |

**Still open:** whether TrekTalk can be open source. Meshtastic's message definitions are GPL-3.0. Settle this before Step 11.

## Starting point

This folder has its own Git repository. `AGENTS.md` lists what is where.

- **Old project:** all branches are on GitHub at `piyushx502/TrekTalk-Prototype` (checked 2026-12-22). Treat it as read-only. Never push to it.
- **PC setup:** use Android Studio's Java at `C:\Program Files\Android\Android Studio\jbr`. The SDK is at `%LOCALAPPDATA%\Android\Sdk`, with `adb` in `platform-tools` and platforms up to Android 37. The virtual phones are described under Status. Docker is not installed.

### Project setup

- Kotlin, Jetpack Compose with Material 3, coroutines, Room, Koin, and a Gradle version catalog. `build-logic/` holds the settings that all modules share.
- Modules: `:app` (starts everything, recording service, sound, alarm), `:core:design` (colours, map, common parts), `:shared` (Kotlin Multiplatform: rules, encryption, storage, network, screen states) and one for each feature: `:trek`, `:squad`, `:sos`, `:history`, `:maps`, `:profile`. See `specs/architecture/current.md`. Add `:wear` in Step 10 and a radio module in Step 11, not before.
- Package `com.trektalk.app`, minSdk 29 (needed by the built-in Opus encoder), targetSdk as Google Play currently requires.
- Choose versions that work together, checking `supabase-kt` 3.x first because it limits the Kotlin and Ktor versions. Pin them all.
- **Pinned in Step 1:** AGP 9.3.3, Gradle 9.5.1, Kotlin 2.4.21 (matches `supabase-kt` 3.9.0) and Compose BOM 2026.09.00. Android Studio 2026.1.3 supports AGP only up to 9.3, and newer Compose needs API 37.1, which needs Android Studio 2026.1.4. Update Android Studio before raising these.
- Block unencrypted traffic from the first build.
- Android backup and device transfer are off, so treks and squad keys stay on the phone.

## Shared design

### Message format (in `:shared`)

One encrypted format is used on every link, so a relay can pass on the same bytes without decrypting them.

| Field | Size | Notes |
|---|---|---|
| Version, type | 1 + 1 byte | Readable but protected |
| `senderId` | 8 bytes | Random, created once per install and squad |
| `session` | 4 bytes | Random, new each time the app starts |
| `seq` | 4 bytes | Counts up within a session |
| `time` | 4 bytes | Unix seconds when the content was captured, not sent |
| IV | 12 bytes | Random for every message |
| Encrypted content | varies | AES-128-GCM |
| Tag | 16 bytes | Also protects every field above |

Overhead is 50 bytes. Derive the encryption key from `squadKey` with HKDF. Radio messages must stay under 200 bytes in total.

| Type | Content |
|---|---|
| `LOCATION` | Latitude, longitude, accuracy, speed, bearing, battery |
| `PRESENCE` | Name, battery, connected links |
| `VOICE_CHUNK` | `talkId`, index, last-piece flag, Opus packets (length-prefixed) |
| `VOICE_CLIP` | `talkId` and the complete talk, for people who missed it |
| `SOS` | `sosId`, position, reason |
| `SOS_ACK` | Sender being answered, `sosId` |
| `SOS_CLEAR` | `sosId` |
| `TEXT` | Short text, used by radio in Step 11 |

### Receiving rules

- Check the tag first. Then accept each `(senderId, session, seq)` once, whichever way it arrived. Store accepted IDs in Room so a restart does not forget them.
- An older `LOCATION` never replaces a newer one. Always show its age.
- An SOS more than 10 minutes old is labelled "old SOS" and does not sound the alarm by itself.
- One malformed message must never stop the receiving loop.
- **Known limit:** everyone in a squad shares one key, so a member could pretend to be another member.

### Invites

- An invite holds `roomId` (random UUID, lowercase with hyphens), `joinSecret` and `requestKey` (128 random bits each). It only lets someone ask to join. The creator or an admin must accept them (`specs/features/0004-join-approval.md`).
- Share it as a QR code or `trektalk://join#r=...&j=...&k=...`. Supabase receives `roomId` and `joinSecret`, but never `requestKey` or a readable squad key.
- Each phone has its own P-256 key pair for each squad. Its card (public key, `senderId`, name) is locked with `requestKey`, and the squad key is locked for each member's public key. `InviteLock` in `:shared` does both.
- Removing someone makes a new squad key with a higher version. Live messages with an older key are accepted for 2 more minutes, stored ones as long as they are kept.
- Protect stored keys with the Android Keystore.
- If an invite leaks, decline the requests of people you do not know. Someone accepted by mistake can be removed.

## Steps

### Step 1: New project

- Create the project in this folder with a Gradle wrapper, the two modules, a basic theme and navigation, and one test in each module.
- Start Git with a `.gitignore` that covers `local.properties`, signing files and build output, before the first commit.
- Ask whether the owner wants a new GitHub repository, and whether it should be private.
- Show the owner how to install an APK. If the old TrekTalk app is installed, ask them to uninstall it first; its saved treks will be lost.

**Done when:** `./gradlew test` passes, and the empty app opens on both phones.

### Step 2: GPS tracking, map and history

**Owner first:** nothing. OpenFreeMap needs no account (see Decisions).

- Location and notification permissions, with clear explanations.
- A foreground service of type `location` that records with the screen locked. Endurance mode (about 12 seconds, the default) and Performance mode (3 seconds).
- MapLibre map with position and live trail. Show distance, pace, time and elevation gain.
- Save every point to Room as it arrives. Recover an unfinished trek after the app is killed.
- History list and trek details.

**Done when:** both phones record a 30-minute walk with the screen locked, with a sensible route and no gaps, and it appears in history.

### Step 3: Message format and encryption

- Build the format, encryption and receiving rules in `:shared`.
- Add Room tables for unsent messages (outbox) and accepted message IDs, with a migration test so saved treks survive the update.

**Done when:** tests cover known encryption vectors, changed bytes, wrong keys, duplicates, replays after restart, and out-of-order positions.

### Step 4: Supabase connection and invites

**Owner first:** create a free Supabase project in Mumbai (`ap-south-1`). Turn on anonymous sign-in, turn off public Realtime access, and run `supabase/setup.sql`, then `supabase/join-approval.sql`. Put `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY` in `local.properties`. Guide the owner through each screen.

- Use the stable `supabase-kt` 3.x line (`io.github.jan-tennert.supabase`). Version 4 was still alpha on 2026-12-22.
- Add a transport interface with a `SupabaseTransport` behind it. Later, radio plugs into the same interface.
- Use private channel `squad:<roomId>` with event `f` for messages and event `c` when somebody changed who is in the squad. `supabase-kt` 3.9.0 can send binary, so messages are sent as raw bytes. Stored messages are Base64 text.
- **Order when connecting:** sign in anonymously, join the squad, subscribe, fetch missed messages, then send `PRESENCE`. Teammates answer with their last position, keeping its original time.
- Reconnect with increasing delays up to 16 seconds. Never collect the channel twice.
- `supabase-kt` keeps reconnecting by itself until its client is closed, so `SupabaseTransport` uses one client for each connection.
- **Missed messages:** Supabase Broadcast reaches only connected phones, and its replay feature did not support Kotlin when checked. Store `VOICE_CLIP`, `SOS`, `SOS_ACK` and `SOS_CLEAR` in `squad_messages`. After reconnecting, fetch rows since the last sync with a 1-minute overlap.
- Build the squad screen: create, join by QR or link, member list, leave.

**Done when:** two phones on different networks join by QR and see each other. A non-member cannot read or send. A phone reconnects after airplane mode without duplicates.

The database commands began with `supabase/setup.sql` and then `supabase/join-approval.sql`, each run once in this order. All files and their order are in `specs/architecture/api-contract.md`; all of them are on the real project since 2026-12-26; the last is `supabase/clean-up.sql`. They include `leave_squad`, which also deletes a squad when its last member leaves.

### Step 5: Near-live voice

- Build capture, playback and a hold-to-talk button with vibration. Use Opus at 16 kHz and 16 kbps.
- Send a `VOICE_CHUNK` about every 500 ms. Buffer a little before playing so uneven 4G does not cause gaps.
- Limit each talk to 15 seconds. Show "channel busy" while pieces are arriving. If two people talk at once, play one and then the other.
- After each talk, store the whole recording as one `VOICE_CLIP`, through the outbox. Phones that heard every piece ignore it; others list it as a missed clip.
- Show Waiting, Sent or Not sent. "Sent" means stored on Supabase, not heard. Unsent talk expires after 30 minutes.
- Lower music while voice plays. Record only while the app is on screen; receiving must work with the screen locked.

**Done when:** on 4G, voice starts within about 2 seconds, and a phone that was offline for 5 minutes gets every missed clip exactly once.

### Step 6: Squad map and SOS

- Send positions about every 12 seconds (Endurance, the default) or 3 seconds (Performance). Send `PRESENCE` every 30 seconds.
- Show teammate markers with name, direction, battery and age, such as "seen 12 min ago". Fade them after 2 minutes and grey them after 10.
- **SOS:** hold for 3 seconds. Save it first, then send every 30 seconds until cleared. Show who has acknowledged it. After the first acknowledgement, slow to every 2 minutes.
- **SOS without signal:** show "NOT SENT, still trying" and keep retrying, even after the app restarts. After 30 seconds, offer "Call 112" and a pre-filled SMS to an emergency contact. Since spec 0020 the text sends itself if the user allows it; otherwise the user presses send.
- State clearly that this does not replace emergency services.

**Done when:** both phones show each other moving, and an SOS made in airplane mode is delivered after signal returns, including after the app was killed and reopened.

### Step 7: Offline maps and export

- Never bulk-download from public OpenStreetMap servers. Use the provider chosen in Step 2.
- Add area download with size shown, and storage management.
- Add GPX export.

**Done when:** a downloaded area and the trail display correctly in airplane mode, and an exported GPX opens in another app.

### Step 8: Two-phone trek test

- Simulate four more members from the PC and compare message counts with the limits below.
- Give the owner a checklist: voice delay, weak-signal areas, locked screen for 2 hours, battery use, SOS, and offline map. Tell the owner to use a test SOS only between the two phones and never to call 112 as a test.
- Fix what the test finds, then repeat it.

**Done when:** a trek of 3 hours or more finishes with no lost track, no silent message loss, and battery use the owner accepts. The phone app is then complete.

### Step 9: Release (later)

- Confirm that unencrypted traffic is blocked, and check R8 with a real release build.
- Get an independent review of the encryption, database rules and SOS before strangers rely on them.
- Limit how much each user can store, so nobody can fill the database.
- Prepare the privacy policy (including messages kept for 15 days), Play Store declarations and signing. Check whether the free Supabase plan is enough.

### Step 10: Watch (later)

Needs a Wear OS 3 or newer watch. An emulator can check only screens and messages.

- Add the `:wear` module, the phone-side Data Layer receiver, and live stats on the watch.
- Save heart rate in its own Room table and match it to the route by time. Add it to history and GPX.
- Heart rate arrives about every 5 seconds at best with the screen off (`BatchingMode.HEART_RATE_5_SECONDS`, if supported). Otherwise it can come minutes late, so store measured times and show the reading's age.
- Add wrist push-to-talk, recorded by the watch while its app is open, and watch SOS. Disable both when the phone is unreachable.
- High-heart-rate alerts warn only the wearer by default.

### Step 11: Radio (last)

Needs two Meshtastic boards for 865-867 MHz, or three to test relaying. Confirm India's current LoRa rules before outdoor use, and set the region to `IN`.

- Connect over Bluetooth using Meshtastic's client API and private app port 256 or higher. Its encoded payload limit is 239 bytes.
- Send the same encrypted messages: positions, SOS and short text. Send on every connected link at once; receivers drop duplicates.
- A phone with both links passes messages between radio and internet automatically.
- Send positions less often than on the internet. Measure range before promising it to anyone.
- Keep Meshtastic code in its own module because of its GPL-3.0 licence.

## Supabase free-plan limits

- 100 messages per second and 200 connections across all squads; 2 million messages a month. Check these again in Step 4.
- One broadcast in a squad of N counts as about N messages: one sent, the rest received. Confirm this on the dashboard.
- **Estimate for six people:** positions every 12 seconds use about 3 messages a second, and someone talking adds about 12.
- Free projects may pause when unused, so open the app the day before a trek.

## Main risks

| Risk | How it is handled |
|---|---|
| Phone makers stop background apps | 2-hour locked-screen test on both phones in Step 8 |
| Encryption or database rules contain a mistake | Tests in Steps 3 and 4, outside review in Step 9 |
| SOS looks sent when it was not | Clear status and airplane-mode tests in Step 6 |
| A new step breaks an earlier one | Run all tests before and after every step |
| Free plan is not enough | Load test in Step 8; fewer updates first, then the paid plan |
| Reinstalling creates a new anonymous user | It uses another of the 12 squad places; start a new squad if full |
