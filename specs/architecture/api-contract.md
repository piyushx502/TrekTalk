# How the app talks to the server

The server is a Supabase project. Its side is in twelve files, run once each by the owner in this order: `supabase/setup.sql`, `supabase/join-approval.sql`, `supabase/storage-limits.sql`, `supabase/leaving-and-new-members.sql`, `supabase/indexes-and-checks.sql`, `supabase/squad-looks.sql`, `supabase/chat.sql`, `supabase/notifications.sql`, `supabase/photos.sql`, `supabase/clean-up.sql`, `supabase/portraits.sql`, `supabase/squad-treks.sql`. `indexes-and-checks.sql` and `squad-looks.sql` can also be run the other way round. `notifications.sql` also needs a program in Supabase, `supabase/functions/send-notifications/index.ts`. The app's side is `SupabaseTransport` in `:shared`. This page describes the result of all twelve files. `squad-treks.sql` and the program that belongs to it are **not yet on the real project**. They passed on the PC on PGlite. Without them everything works, but the start of a trek wakes no closed phone, and the notes about a trek count as voice. `portraits.sql` is **not yet on the real project**. It passed on the PC on PGlite. Without it everything works, and a picture stays on its own phone.

> `storage-limits.sql` and `leaving-and-new-members.sql` were run on the real project by the owner and checked there with `SupabaseLiveTest` (2026-12-24). The app works with and without them. It stops without a change if the first three are missing.
>
> `squad-looks.sql` is active on the real project: a name and a photo of a squad were saved there from a virtual phone (2026-12-24). The owner reported running `indexes-and-checks.sql` too; that was not checked separately. Both passed on a local PostgreSQL before. Without `squad-looks.sql` everything works, except that names and pictures of squads cannot be saved. It stops without a change if the first four are missing or if it was run before.
>
> `chat.sql` was run on the real project by the owner and checked there with `SupabaseLiveTest` (2026-12-24): kinds of messages, sizes, allowances and older keys. The deletion after 15 days was not seen there yet; the query below shows whether it is set up. The file also passed on a local PostgreSQL 17 (PGlite) with small stand-ins for the sign-in, Realtime and pg_cron. The steps for the owner, and a query that shows whether it is active, are in [phone-tests.md](../../docs/phone-tests.md#the-database-file-for-the-chat). It stops without a change if an earlier file is missing or if it was run before. Without it, messages stay 24 hours, a message can have 100,000 characters, chat shares the 60 an hour with voice, and `squad_state` has no `keys`.
>
> `notifications.sql` and the program were **not run on the real project yet**. They passed on the PC (2026-12-24): on PGlite with a stand-in for Google, and with many phones at once on PostgreSQL 17. The steps for the owner, and a query that shows whether everything is active, are in [phone-tests.md](../../docs/phone-tests.md#the-database-file-for-the-notifications). Without them the app works as before, but a closed phone is not woken.
>
> `photos.sql` is on the real project, where its 4 checks say yes (2026-12-26). It passed on the PC (2026-12-25), on PGlite and, while 12 phones were storing messages, on PostgreSQL 17. It stops without a change if `notifications.sql` is missing, if it was run before, or if something else holds a table for 3 seconds. While it runs, nothing can be stored or read, which took 0.2 seconds in that test. Without it, photos and places work, but both count as voice, wake no phone, and `squad_state` has no `photos`. What was stored before it stays counted as voice.

> `clean-up.sql` was run on the real project on 2026-12-26. Its 5 checks say yes, and `squad_state` answered the same for all members before and after. It passed on the PC on PGlite. It stops without a change if `photos.sql` is missing or if it was run before. The app works the same with and without it: `squad_state` answers the same, and one hourly job, `clean_up`, does what four did.

## Signing in

- Each phone signs in anonymously. There is no name, email or password.
- The sign-in is renewed when it has less than 5 minutes left. If the server clearly refuses it, the phone signs in as a new anonymous user.
- The app holds the project's address and its **publishable** key. Both are meant to be public. The secret key (`sb_secret_…`) must never be in the app, in Git or in a chat.
- Supabase allows 30 new anonymous sign-ins an hour from one internet address.

## What travels

Everything marked **locked** is encrypted on the phone and unreadable for the server. In calls and tables it is Base64 text. How it is locked is in [security-privacy.md](../conventions/security-privacy.md).

- **Card:** a member's public key, sender number and name, locked with the invite's request key. The server never gets the request key.
- **Key:** the squad key, locked for one member's public key.
- **Message:** see [spec 0002](../features/0002-message-format.md) and the table in the [plan](../../IMPLEMENTATION_PLAN.md).

## Functions

Changes to a squad go only through these functions. Only signed-in users can call them.

| Function | Parameters | Who may | What it does |
|---|---|---|---|
| `create_squad` | `p_squad_id`, `p_join_secret`, `p_card`, `p_key` | Anyone | Makes a squad with the caller as creator |
| `request_join` | `p_squad_id`, `p_join_secret`, `p_card` | Anyone with the invite | Asks to join. Replaces an earlier request, and gives up a place the caller still has |
| `request_state` | `p_squad_id`, `p_join_secret` | Anyone with the invite | Answers `accepted`, `waiting` or `none` |
| `leave_squad` | `p_squad_id` | Anyone | Gives up the place and takes back a request. If the creator leaves, the longest-serving admin takes over, or else the longest-serving member. The last one to leave deletes the squad and its messages. If others stay, a new key is due |
| `squad_state` | `p_squad_id` | Members | See below |
| `accept_request` | `p_squad_id`, `p_request_id`, `p_key_version`, `p_key` | Creator, admins | Lets someone in and hands over their locked key |
| `decline_request` | `p_squad_id`, `p_request_id` | Creator, admins | Deletes the request |
| `remove_member` | `p_squad_id`, `p_user_id`, `p_key_version`, `p_keys` | Creator; admins only for ordinary members | Removes someone and saves a new key for everyone else. `p_keys` is `{"user id": "locked key", …}` |
| `renew_key` | `p_squad_id`, `p_key_version`, `p_keys` | Creator, admins | Saves a new key for everyone after somebody left. Answers `already answered` if none is due |
| `set_admin` | `p_squad_id`, `p_user_id`, `p_admin` | Creator | Makes someone an admin, or undoes it |
| `set_look` | `p_squad_id`, `p_look`, `p_picture` | Creator, admins | Saves the locked name and colour. A `p_picture` of null keeps the picture, and an empty text removes it |
| `set_push_address` | `p_address`, `p_muted` | Anyone | Stores or replaces the caller's one address for notifications and the list of muted squads. Squads the caller is not in are left out. If another user had the address, it is taken away there |
| `delete_push_address` | | Anyone | Deletes the caller's address |
| `send_test_alarm` | | Anyone with an address | Sends a signal of the kind `test` to the caller's own phone |
| `squad_look` | `p_squad_id` | Members | Answers `look`, `picture` and `picture_version`, or null if nothing was saved |
| `set_my_picture` | `p_squad_id`, `p_picture` | Members, for themselves | Saves the caller's locked picture and answers its number. An empty text removes it and answers 0 |
| `member_picture` | `p_squad_id`, `p_user_id` | Members | Answers `picture` and `version` of that member, or null |

`squad_state` answers:

```json
{
  "me": "own user id",
  "key_version": 1,
  "key": "squad key, locked for this phone",
  "keys": [{ "version": 1, "key": "older squad key, locked for this phone" }],
  "members": [{ "user_id": "…", "role": "creator | admin | member", "card": "…" }],
  "requests": [{ "id": "…", "card": "…" }],
  "key_due": false,
  "look": "locked name and colour, or null",
  "picture_version": 0,
  "photos": true,
  "portraits": { "user id": 7 }
}
```

`keys` holds the older squad keys of the caller, the newest first, in the same format as `key`. A phone that was offline while the key changed, even several times, needs them for the messages from before. The list has only keys that were current since this person joined, and each stays for 15 days after it was replaced. Leaving or being removed deletes them, and somebody who comes back starts with an empty list. The list is missing until `chat.sql` was run, and then starts with the key that the next change replaces.

`photos` is always true. It is missing until `photos.sql` was run, so a phone knows by it whether the column `is_photo` exists.

`portraits` has the number of each member's picture. It is missing until `portraits.sql` was run. A number is never used twice, so a phone calls `member_picture` only when it differs from the one it has.

`requests` is always empty for ordinary members. `key_due` is true after somebody left, until the squad has a new key. The first connected phone of the creator or an admin then calls `renew_key`. Versions up to 0.8.0 do not know it.

`picture_version` is 0 without a picture and changes with every new one, so a phone calls `squad_look` only when it differs from the picture it has. The key for the name and the picture comes from the invite, not from the squad key, so it stays the same when somebody leaves. Somebody who was removed cannot fetch them any more, because the server answers members only.

`p_key_version` is the version the phone knew when it made the keys. If the squad has a newer one, the server answers `squad changed`. The phone then asks for the new state and tries again, up to three times.

## Tables

| Table | Columns | Access for phones |
|---|---|---|
| `squads` | `id`, `join_secret_hash`, `created_at`, `key_version`, `key_due` | None |
| `squad_members` | `squad_id`, `user_id`, `joined_at`, `role`, `card`, `key_grant` | A phone can read its own rows |
| `squad_requests` | `id`, `squad_id`, `user_id`, `card`, `created_at` | None |
| `squad_looks` | `squad_id`, `look`, `picture`, `picture_version` | None |
| `member_pictures` | `squad_id`, `user_id`, `picture`, `version` | None. A row goes with its member |
| `squad_old_keys` | `squad_id`, `user_id`, `key_version`, `key_grant`, `replaced_at` | None. `squad_state` gives each member their own |
| `stored_sizes` | `squad_id`, `sender_id`, `is_written`, `is_photo`, `day`, `bytes` | None. Only the server uses it, for the limits below |
| `push_addresses` | `user_id`, `address`, `muted`, `renewed_at` | None |
| `push_queue` | `id`, `kind`, `squad_id`, `sender_id`, `is_answer`, `stored_at`, `next_try_at`, `tries`, `done` | None. Signals that still have to be sent |
| `push_sos` | `squad_id`, `sender_id`, `started_at`, `last_stored_at`, `last_signal_at`, `ended_at`, `ended_clock`, `is_repeated`, `seen_by` | None. When the others were last woken for an SOS |
| `push_tests` | `user_id`, `tested_at` | None |
| `push_settings` | `url`, `secret`, `checked_at`, `sent_at`, `problem`, `problem_at` | None. One row |
| `squad_messages` | `id`, `squad_id`, `payload`, `created_at`, `sender_id`, `is_urgent`, `is_written`, `is_photo` | Members can read what was stored since they joined, and add `id`, `squad_id` and `payload`. Nobody can change or delete |

The server stores only a hash of the join secret.

**Stored messages.** The app stores whole talks, SOS, answers to an SOS, the end of an SOS, and everything in a chat. A photo is two messages: first the picture (type 17), then the note with the words (15), which names the `id` of the picture.

**A trek of the squad.** Type 18 is a start, with the sender numbers of those who are asked. Type 19 is a note: joined, not coming, finished, or still there, with who started and when. Neither has a position. A phone on a trek stores "still there" about every 30 minutes. Older versions ignore both types, so type 14, a line for the chat, is still sent for them.

- `id` follows from the content, so sending again after a lost answer cannot store a message twice. The app treats "already there" (error code `23505`) as success.
- Up to version 0.8.0, reading goes in pages of 50 by position, oldest first, from one minute before the last known time.
- A message can have up to 200,000 characters. A longer one is refused for good (error code `23514`), and the app drops it.

**Reading up to 15 days.** This can be thousands of messages, and a voice message can have 200,000 characters. From the chat on, the app reads like this:

1. **Continue after the last message, not at a position.** Order by `created_at`, then `id`. The next page has `created_at >= T` and (`created_at > T`, or `created_at = T` and `id > I`), where T and I belong to the last message of the page before. With positions (`offset`), the hourly clean-up can remove messages at the front while a phone reads, and others are then skipped without a sign. T must keep all six decimals of the seconds.
2. **SOS first, then written, then voice.** Filter by `is_urgent = true`, then `is_written = true`, then all false, with `is_photo = false` if `squad_state` has `photos`. Otherwise a new SOS comes after 15 days of voice. Each of the three needs its own last known time. `is_written` exists only after `chat.sql`: if the server does not know the column (error code `42703`), read everything in one go. The same error comes for `is_photo` before `photos.sql`.
3. **Pages of 50 for SOS and written, at most 5 for voice.** Five long voice messages are up to 1 MB, so a weak signal loses little when a page breaks off. Save the last known time after each page.
4. Start one minute before the last known time, as before. Copies are ignored.
5. **Photos are not read in pages.** A phone fetches each one by the `id` in its note, when the setting for loading photos allows it or after a tap. A phone without `is_photo = false` in step 2, such as one with an older version, also loads all photos with the voice messages and then ignores them.

The index on squad and time serves these pages, and the primary key serves the photos. No other index is needed.

## Live channel

One private channel for each squad: `squad:<squad id>`. Only members can listen and send.

| Event | Content | Meaning |
|---|---|---|
| `f` | A locked message, as bytes | A position, a report, voice or SOS |
| `c` | One byte without meaning | Somebody changed who is in the squad, or stored a voice message in the chat. Ask `squad_state` again, and fetch new voice messages. Voice messages of the chat are never sent live, because they would hold up an SOS. Neither are photos (type 17). The note of a photo and a place are sent live, like a text |

- Opening the channel may take up to 15 seconds; after that it counts as no connection.
- Live messages reach only phones that are connected at that moment.
- Phones also call `squad_state` by themselves. For the squad of the trek, or the only one, it is every 30 seconds. For the others it is every 5 minutes, or every 30 seconds while the list is open. The creator and admins ask every 5 seconds while they look at the details, or at a list with one squad.

## Notifications

The rules are in [spec 0019](../features/0019-notifications.md), and why it is built this way is in [decision 6](../../docs/adr/0006-firebase-for-notifications.md).

**What a phone receives.** A data message with high priority and exactly two fields, both text:

| Field | Content |
|---|---|
| `kind` | `sos`, `sos_news`, `message`, `trek`, `request` or `test` |
| `at` | Unix seconds when it was stored on the server |

The phone then fetches what is new from the server as always. Google also gets the address, the priority, how long it should keep trying, and for `message` the fixed word `message`, so that it keeps only the newest while a phone is off. For `trek` it is the word `trek`. Signals of the other kinds never replace each other.

**Who gets what.** This is decided when the signal is sent. The sender never gets one.

| Stored | `kind` | Who |
|---|---|---|
| SOS (type 5) | `sos` | All members, also with the squad muted. See below for the repeats |
| Answer to an SOS (6) | `sos_news` | Only whoever has an SOS going on in this squad |
| End of an SOS (7) | `sos_news` | All members, also with the squad muted |
| Text (9), voice message (10), note of a photo (15), place (16) | `message` | Members who did not mute the squad. Messages that are sent together give one signal for each phone |
| Start of a trek (18) | `trek` | Members who did not mute the squad. The server cannot read who is asked, so each phone decides itself what it shows |
| Request to join | `request` | The creator and admins, also with the squad muted, if it is not answered yet |
| `send_test_alarm` | `test` | The caller |

Everything else gives no signal, also the picture of a photo (17) and the notes about a trek (19). Somebody who joined after something was stored gets none for it, because they cannot read it.

**The repeats of an SOS.** The app stores an SOS again every 30 seconds or more. The server turns this into one signal at once, one every 5 minutes in the first half hour, and then one every half hour. They come with the next stored SOS after that time, so up to 2 minutes later, or longer if the sender has no signal.

- The server cannot see which SOS it is. A person can have only one at a time, so it goes on until type 7 comes. After an hour without a sign, the next one counts as new.
- After an answer (type 6), the repeats stop for that member, but only if one SOS alone is going on in the squad and the answer is not older than it. With two, the repeats go on for everybody.
- Somebody who shares two squads with the sender gets a signal from each. The app makes one alarm of them.

**The way it goes**

1. A trigger puts a line into `push_queue` and asks `pg_net` to start the program. That happens after everything is stored. Any error is caught, and a trigger waits at most 0.2 seconds for a blocked row.
2. The program checks the secret, answers at once, takes up to 50 lines with `claim_push`, sends them, and reports with `finish_push`. Only the server's own key may call these.
3. What Google did not take is tried again: an SOS after 5 seconds and then up to every minute, the rest after 30 seconds and then up to every 15 minutes. A job each minute starts the program, only if lines are left. An SOS is out of date after 1 hour, a test after 10 minutes, the rest after 1 day. As long as an SOS goes on, its waiting signal counts as new.
4. An address that Google calls `UNREGISTERED` is deleted. Other refusals are noted in `push_settings.problem` and delete nothing.

**The secret.** The database makes it, and the program reads it with `push_secret`. Nobody copies it. `connect_notifications` saves the address of the program, makes a new secret and starts a check of Google's key. Only the owner can call it, in the SQL Editor.

**Tests.** `cd supabase/tests`, `bun install`, `bun test` takes about 2 minutes. `several-at-once.ts` needs an empty PostgreSQL 17 on the PC.

## Errors

| The server says | The app sees | What the user sees or what happens |
|---|---|---|
| `invalid squad or secret` | `NotFound` | The squad does not exist, or the invite is wrong |
| `not a member` | `Forbidden.NotAMember` | You were removed |
| `not allowed` | `Forbidden.NotAllowed` | Your role does not allow this |
| `squad full` | `Conflict.SquadFull` | The squad has 12 phones |
| `already answered` | `Conflict.AlreadyAnswered` | Somebody else was faster, or the person has left |
| `squad changed` | `Conflict.SquadChanged` | The app tries again by itself |
| `too many waiting` | `RateLimited.TooManyWaiting` | 10 people already wait |
| `too many squads` | `RateLimited.TooManyRequests` | The app shows the text for too many new phones, because it does not tell the two apart |
| `too many tests` | To be added with the app's part | 5 test alarms in 10 minutes |
| `no address` | To be added with the app's part | A test alarm was asked for before the phone stored its address |
| `notifications not connected` | To be added with the app's part | The owner has not finished the steps on the server |
| `too many messages` | `RateLimited.TooManyMessages` | An allowance for the hour or for storage is used up. The message stays in the outbox and is tried again after a minute, or after 10 seconds for an SOS |
| Code `23514` | `Validation` | The message can never be stored. Also the answer to an impossible address (`invalid address`) |
| Status 401 | `Unauthorized` | No connection |
| Status 429 | `RateLimited.TooManyRequests` | Too many new phones from this network |
| Status 500 and above | `Server` | No connection |
| No answer | `Offline` | No connection |
| Anything else | `Unknown` | No connection |

The texts in the first column are part of this contract. `SupabaseErrors.kt` is the only place in the app that knows them.

## Limits

| What | Limit | Where |
|---|---|---|
| Phones in a squad | 12 | `accept_request` |
| Waiting requests in a squad | 10, for 24 hours | `request_join` |
| Card, key, name with colour | 400 characters each | Table rules |
| Picture of a squad or a person | 24,000 characters, which is 15 KB before it is locked | Table rules |
| Length of a stored message | 200,000 characters | `chat.sql` |
| SOS from one person: types 5 to 7 | 300 an hour | `chat.sql` |
| Written messages from one person: types 9, 11 to 16, 18 and 19 | 200 an hour | `squad-treks.sql`, before it `photos.sql` without 18 and 19, before it `chat.sql` without 15 and 16 |
| Photos from one person: type 17 | 40 an hour | `photos.sql` |
| Voice from one person: types 4 and 10, and every other type | 60 an hour | `chat.sql` |
| Squads one person is creator of | 20 | `storage-limits.sql` |
| Test alarms from one person | 5 in 10 minutes | `notifications.sql` |
| Address for notifications | 1,000 bytes, one for each user | `notifications.sql` |

The four allowances are apart, so chat, photos and voice can never use up or hold up what an SOS needs. The server reads the type from the start of the message, and a changed app could lie about it. An SOS therefore has at most 400 characters and a written message at most 6,000, which is enough for 1,000 characters in any script with a reply and the note of a photo. A photo has at most 125,000. The largest that the app sends, 90,000 bytes, takes 120,068. Anything larger counts as voice.

**Storage.** What is stored at one time has a limit too, in million bytes. SOS is not counted and is never refused by these limits.

| | One person | One squad | Everybody |
|---|---|---|---|
| Voice | 16 | 45 | 300, together with photos and written |
| Photos | 12 | 30 | 300, together with voice and written |
| Written | 4 | 15 | 350, together with voice and photos |

- Voice, photos and written messages are apart for a person and a squad, so none can use up the space of another. For everybody together they share one total, so photos can fill the space of voice there. For one person it is enough for about 90 voice messages of 1 minute, or 360 talks of 15 seconds, about 120 photos of 70 KB, and about 6,500 short written messages in 15 days. The largest photos count about 126,000 bytes, so 94 of them fit.
- The answer is `too many messages`, as for the hourly allowance. Here it can take days until there is space again.
- The server adds up the sizes by day in `stored_sizes`, together with each message. A day counts until its messages are deleted, which is up to 16 days. Messages of a deleted squad count as long, so nobody can start again from zero by deleting a squad.
- Each message counts with its length, 5% and 400 bytes. In a local test the table was never more than 4% larger than that. Deleted messages leave gaps that new ones fill, and the file makes the database clear them early.
- **Why 350:** the free plan allows [500 MB for a project](https://supabase.com/docs/guides/platform/billing-on-supabase), and an empty project already has [40 to 60 MB](https://supabase.com/docs/guides/platform/database-size). The rest is for SOS, sign-ins and gaps. Above the limit, Supabase warns and gives a period of grace, and [then restricts the project](https://supabase.com/docs/guides/platform/billing-faq), for example by refusing requests or allowing only reading. Then an SOS could not be stored either.
- **Not covered:** somebody with a changed app could send false SOS, up to about 60 MB in 15 days for each anonymous user, because SOS is never refused for space.

## Deleting

- Stored messages: once an hour, those older than 15 days.
- Older squad keys: once an hour, those replaced more than 15 days ago.
- Stored sizes: once an hour, those of days whose messages are all deleted.
- Requests: once an hour, those older than 24 hours.
- Leaving deletes the member's row. The last one to leave deletes everything of the squad.
- Addresses for notifications: at once when the person leaves their last squad or is removed from it, when the phone asks, or when Google says that it is dead. Once a day, those not renewed for 270 days, and those of people in no squad.
- Signals: as soon as they are sent or out of date. What is remembered about an SOS: 48 hours after its last sign.
- Anonymous users stay, without a name.
