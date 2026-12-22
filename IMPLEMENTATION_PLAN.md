# TrekTalk Implementation Plan

This is the only current plan. It is written so a new Claude session can start from it with no other context. The app is built **from scratch** in this folder. Older plan files elsewhere are out of date.

**Goal:** a phone app with near-live squad voice, teammate positions and SOS over 4G/5G. A watch app and off-grid LoRa radio come later, when the owner has the hardware.

## Status

Update this list at the end of every step.

- [x] Step 1: New project (opened on both phones, 2026-12-22)
- [ ] Step 2: GPS tracking, map and history
- [ ] Step 3: Message format and encryption
- [ ] Step 4: Supabase connection and invites
- [ ] Step 5: Near-live voice
- [ ] Step 6: Squad map and SOS
- [ ] Step 7: Offline maps and export
- [ ] Step 8: Two-phone trek test
- [ ] Step 9: Release (later)
- [ ] Step 10: Watch (later, needs a watch)
- [ ] Step 11: Radio (last, needs boards)

**Next action:** Owner tests. **Xiaomi (0.3.0):** the map works, the update from 0.2.0 kept every trek and point, and a 31-minute Endurance recording had 155 points with no gap over 24 s. The phone stayed within 9 m, so the route is still untested. **Samsung (0.3.0):** the update from 0.2.0 kept its trek and all 12 points. **Still needed:** a real 30-minute outdoor walk on 0.3.0 with both phones and both screens locked. It finishes the tests for Steps 2 and 3. Code: Step 2 is on branch `gps-tracking`, Step 3 on `message-encryption`; each builds on the one before, and neither is merged. The private GitHub repository is `piyushx502/TrekTalk`; `project-setup` is merged into `main`. Ask before merging. The Step 4 spec is in `specs/squads-and-invites.md` and waits for the owner's approval; do not write Step 4 code before that.

## Who does what

- **Claude** writes all code and tests. The owner does not write code, so explain in plain language and give exact clicks or commands.
- **The owner** tests on real phones, creates accounts, and approves decisions.
- **Available now:** a Windows 11 PC and two phones on Android 10 or newer. Phone 1 is a Xiaomi 22111317PI on Android 14; it connects over USB and accepts installs, but blocks simulated taps. Phone 2 is a Samsung SM-E236B on Android 14; it accepts installs and simulated taps over USB. It has a Secure Folder, so add `--user 0` to `pm list packages`.
- **Not available:** a server, a Wear OS watch, and LoRa boards. Do not design anything in Steps 1-9 that needs them.

### Working rules

1. One Git branch per step, starting from `main`. Name branches and commits after the feature, never a step number, and never credit Claude. Commit working states. Ask before pushing to GitHub or merging.
2. Before writing code for a step, write a short plain-language spec in `specs/`, named like `specs/message-format.md`. It covers what the user sees, the rules, what happens when things go wrong, and how we will test it. Wait for the owner's approval before coding. This applies from Step 3; Step 2 was already written when the rule was added on 2026-12-22.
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
| Heart rate is never sent to the squad | Privacy |

**Still open:** whether TrekTalk can be open source. Meshtastic's message definitions are GPL-3.0. Settle this before Step 11.

## Starting point

This folder has its own Git repository, with an empty app: three placeholder tabs (Trek, Squad, History).

- **Old project:** all branches are on GitHub at `piyushx502/TrekTalk-Prototype` (checked 2026-12-22). Treat it as read-only. Never push to it.
- **PC setup:** use Android Studio's Java at `C:\Program Files\Android\Android Studio\jbr`. The SDK is at `%LOCALAPPDATA%\Android\Sdk`, with `adb` in `platform-tools` and platforms up to Android 37. No emulator is set up, and Docker is not installed.

### Project setup

- Kotlin, Jetpack Compose with Material 3, coroutines, Room, and a Gradle version catalog.
- Modules: `:app` (phone) and `:shared` (pure Kotlin: messages, encryption, receiving rules). Add `:wear` in Step 10 and a radio module in Step 11, not before.
- Package `com.trektalk.app`, minSdk 29 (needed by the built-in Opus encoder), targetSdk as Google Play currently requires.
- Choose versions that work together, checking `supabase-kt` 3.x first because it limits the Kotlin and Ktor versions. Pin them all.
- **Pinned in Step 1:** AGP 9.3.3, Gradle 9.5.0, Kotlin 2.4.21 (matches `supabase-kt` 3.9.0) and Compose BOM 2026.09.00. Android Studio 2026.1.3 supports AGP only up to 9.3, and newer Compose needs API 37.1, which needs Android Studio 2026.1.4. Update Android Studio before raising these.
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

- An invite holds `roomId` (random UUID, lowercase with hyphens), `joinSecret` and `squadKey` (128 random bits each).
- Share it as a QR code or `trektalk://join#r=...&j=...&k=...`. Supabase receives `roomId` and `joinSecret`, but never `squadKey`.
- Protect stored keys with the Android Keystore.
- If an invite leaks, create a new squad and share it privately. Never send the new invite through the old squad.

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

**Owner first:** create a free Supabase project in Mumbai (`ap-south-1`). Turn on anonymous sign-in, turn off public Realtime access, and run the SQL below. Put `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY` in `local.properties`. Guide the owner through each screen.

- Use the stable `supabase-kt` 3.x line (`io.github.jan-tennert.supabase`). Version 4 was still alpha on 2026-12-22.
- Add a transport interface with a `SupabaseTransport` behind it. Later, radio plugs into the same interface.
- Use private channel `squad:<roomId>` with one event, `f`. The Kotlin client cannot send binary, so send Base64 inside a small JSON object.
- **Order when connecting:** sign in anonymously, join the squad, subscribe, fetch missed messages, then send `PRESENCE`. Teammates answer with their last position, keeping its original time.
- Reconnect with increasing delays up to 16 seconds. Never collect the channel twice.
- **Missed messages:** Supabase Broadcast reaches only connected phones, and its replay feature did not support Kotlin when checked. Store `VOICE_CLIP`, `SOS` and `SOS_CLEAR` in `squad_messages`. After reconnecting, fetch rows since the last sync with a 1-minute overlap.
- Build the squad screen: create, join by QR or link, member list, leave.

**Done when:** two phones on different networks join by QR and see each other. A non-member cannot read or send. A phone reconnects after airplane mode without duplicates.

```sql
create extension if not exists pgcrypto with schema extensions;

create table public.squads (
  id uuid primary key,
  owner_id uuid not null,
  join_secret_hash text not null,
  created_at timestamptz not null default now()
);

create table public.squad_members (
  squad_id uuid not null references public.squads(id) on delete cascade,
  user_id uuid not null,
  joined_at timestamptz not null default now(),
  primary key (squad_id, user_id)
);

alter table public.squads enable row level security;
alter table public.squad_members enable row level security;

grant select on public.squad_members to authenticated;
create policy "read own membership" on public.squad_members
  for select to authenticated
  using (user_id = (select auth.uid()));

-- Creator registers the squad with a hashed join_secret
create or replace function public.create_squad(p_squad_id uuid, p_join_secret text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  insert into public.squads (id, owner_id, join_secret_hash)
  values (p_squad_id, auth.uid(), encode(extensions.digest(p_join_secret, 'sha256'), 'hex'));
  insert into public.squad_members (squad_id, user_id)
  values (p_squad_id, auth.uid()) on conflict do nothing;
end $$;

-- Members join only with a valid join_secret; existing members can always reconnect even at the 12-member cap
create or replace function public.join_squad(p_squad_id uuid, p_join_secret text)
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_hash text;
  v_count int;
  v_already_member boolean;
begin
  -- "for update" makes simultaneous joins wait, so the 12-member cap holds
  select join_secret_hash into v_hash from public.squads where id = p_squad_id for update;
  if v_hash is null or v_hash <> encode(extensions.digest(p_join_secret, 'sha256'), 'hex') then
    raise exception 'invalid squad or secret';
  end if;
  select exists (
    select 1 from public.squad_members where squad_id = p_squad_id and user_id = auth.uid()
  ) into v_already_member;
  if not v_already_member then
    select count(*) into v_count from public.squad_members where squad_id = p_squad_id;
    if v_count >= 12 then
      raise exception 'squad full';
    end if;
    insert into public.squad_members (squad_id, user_id)
    values (p_squad_id, auth.uid()) on conflict do nothing;
  end if;
end $$;

revoke all on function public.create_squad(uuid, text) from public, anon;
revoke all on function public.join_squad(uuid, text) from public, anon;
grant execute on function public.create_squad(uuid, text) to authenticated;
grant execute on function public.join_squad(uuid, text) to authenticated;

-- Encrypted voice clips and SOS, kept for phones that were offline
create table public.squad_messages (
  id uuid primary key,
  squad_id uuid not null references public.squads(id) on delete cascade,
  payload text not null check (length(payload) <= 100000),
  created_at timestamptz not null default now()
);
create index on public.squad_messages (squad_id, created_at);
alter table public.squad_messages enable row level security;
revoke all on public.squad_messages from anon, authenticated;
grant select on public.squad_messages to authenticated;
grant insert (id, squad_id, payload) on public.squad_messages to authenticated;

create policy "members read messages" on public.squad_messages
  for select to authenticated
  using (exists (
    select 1 from public.squad_members m
    where m.squad_id = squad_messages.squad_id and m.user_id = (select auth.uid())
  ));
create policy "members add messages" on public.squad_messages
  for insert to authenticated
  with check (exists (
    select 1 from public.squad_members m
    where m.squad_id = squad_messages.squad_id and m.user_id = (select auth.uid())
  ));
-- Schedule hourly (for example with pg_cron):
--   delete from public.squad_messages where created_at < now() - interval '24 hours';

-- Realtime authorization: only members can receive or send on their squad's channel
create policy "squad members can receive" on realtime.messages
  for select to authenticated
  using (
    realtime.messages.extension in ('broadcast')
    and exists (
      select 1 from public.squad_members m
      where m.user_id = (select auth.uid())
        and 'squad:' || m.squad_id::text = (select realtime.topic())
    )
  );

create policy "squad members can send" on realtime.messages
  for insert to authenticated
  with check (
    realtime.messages.extension in ('broadcast')
    and exists (
      select 1 from public.squad_members m
      where m.user_id = (select auth.uid())
        and 'squad:' || m.squad_id::text = (select realtime.topic())
    )
  );
```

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
- **SOS without signal:** show "NOT SENT, still trying" and keep retrying, even after the app restarts. After 30 seconds, offer "Call 112" and a pre-filled SMS to an emergency contact. The user sends the SMS, so no SMS permission is needed.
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
- Prepare the privacy policy (including messages kept for 24 hours), Play Store declarations and signing. Check whether the free Supabase plan is enough.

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
