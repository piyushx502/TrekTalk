# How the app talks to the server

The server is a Supabase project. Its side is in seven files, run once each by the owner in this order: `supabase/setup.sql`, `supabase/join-approval.sql`, `supabase/storage-limits.sql`, `supabase/leaving-and-new-members.sql`, `supabase/indexes-and-checks.sql`, `supabase/squad-looks.sql`, `supabase/chat.sql`. The two before the last can also be run the other way round. The app's side is `SupabaseTransport` in `:shared`. This page describes the result of all seven files.

> `storage-limits.sql` and `leaving-and-new-members.sql` were run on the real project by the owner and checked there with `SupabaseLiveTest` (2026-12-24). The app works with and without them. It stops without a change if the first three are missing.
>
> `squad-looks.sql` is active on the real project: a name and a photo of a squad were saved there from a virtual phone (2026-12-24). The owner reported running `indexes-and-checks.sql` too; that was not checked separately. Both passed on a local PostgreSQL before. Without `squad-looks.sql` everything works, except that names and pictures of squads cannot be saved. It stops without a change if the first four are missing or if it was run before.
>
> `chat.sql` was run on the real project by the owner and checked there with `SupabaseLiveTest` (2026-12-24): kinds of messages, sizes, allowances and older keys. The deletion after 15 days was not seen there yet; the query below shows whether it is set up. The file also passed on a local PostgreSQL 17 (PGlite) with small stand-ins for the sign-in, Realtime and pg_cron. The steps for the owner, and a query that shows whether it is active, are in [phone-tests.md](../../docs/phone-tests.md#the-database-file-for-the-chat). It stops without a change if an earlier file is missing or if it was run before. Without it, messages stay 24 hours, a message can have 100,000 characters, chat shares the 60 an hour with voice, and `squad_state` has no `keys`.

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
| `squad_look` | `p_squad_id` | Members | Answers `look`, `picture` and `picture_version`, or null if nothing was saved |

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
  "picture_version": 0
}
```

`keys` holds the older squad keys of the caller, the newest first, in the same format as `key`. A phone that was offline while the key changed, even several times, needs them for the messages from before. The list has only keys that were current since this person joined, and each stays for 15 days after it was replaced. Leaving or being removed deletes them, and somebody who comes back starts with an empty list. The list is missing until `chat.sql` was run, and then starts with the key that the next change replaces.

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
| `squad_old_keys` | `squad_id`, `user_id`, `key_version`, `key_grant`, `replaced_at` | None. `squad_state` gives each member their own |
| `stored_sizes` | `squad_id`, `sender_id`, `is_written`, `day`, `bytes` | None. Only the server uses it, for the limits below |
| `squad_messages` | `id`, `squad_id`, `payload`, `created_at`, `sender_id`, `is_urgent`, `is_written` | Members can read what was stored since they joined, and add `id`, `squad_id` and `payload`. Nobody can change or delete |

The server stores only a hash of the join secret.

**Stored messages.** The app stores whole talks, SOS, answers to an SOS, the end of an SOS, and everything in a chat.

- `id` follows from the content, so sending again after a lost answer cannot store a message twice. The app treats "already there" (error code `23505`) as success.
- Up to version 0.8.0, reading goes in pages of 50 by position, oldest first, from one minute before the last known time.
- A message can have up to 200,000 characters. A longer one is refused for good (error code `23514`), and the app drops it.

**Reading up to 15 days.** This can be thousands of messages, and a voice message can have 200,000 characters. From the chat on, the app reads like this:

1. **Continue after the last message, not at a position.** Order by `created_at`, then `id`. The next page has `created_at >= T` and (`created_at > T`, or `created_at = T` and `id > I`), where T and I belong to the last message of the page before. With positions (`offset`), the hourly clean-up can remove messages at the front while a phone reads, and others are then skipped without a sign. T must keep all six decimals of the seconds.
2. **SOS first, then written, then voice.** Filter by `is_urgent = true`, then `is_written = true`, then both false. Otherwise a new SOS comes after 15 days of voice. Each of the three needs its own last known time. `is_written` exists only after `chat.sql`: if the server does not know the column (error code `42703`), read everything in one go.
3. **Pages of 50 for SOS and written, at most 5 for voice.** Five long voice messages are up to 1 MB, so a weak signal loses little when a page breaks off. Save the last known time after each page.
4. Start one minute before the last known time, as before. Copies are ignored.

The index on squad and time serves these pages. No other index is needed.

## Live channel

One private channel for each squad: `squad:<squad id>`. Only members can listen and send.

| Event | Content | Meaning |
|---|---|---|
| `f` | A locked message, as bytes | A position, a report, voice or SOS |
| `c` | One byte without meaning | Somebody changed who is in the squad, or stored a voice message in the chat. Ask `squad_state` again, and fetch new voice messages. Voice messages of the chat are never sent live, because they would hold up an SOS |

- Opening the channel may take up to 15 seconds; after that it counts as no connection.
- Live messages reach only phones that are connected at that moment.
- Phones also call `squad_state` by themselves. For the squad of the trek, or the only one, it is every 30 seconds. For the others it is every 5 minutes, or every 30 seconds while the list is open. The creator and admins ask every 5 seconds while they look at the details, or at a list with one squad.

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
| `too many messages` | `RateLimited.TooManyMessages` | An allowance for the hour or for storage is used up. The message stays in the outbox and is tried again after a minute, or after 10 seconds for an SOS |
| Code `23514` | `Validation` | The message can never be stored |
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
| Picture | 24,000 characters, which is 15 KB before it is locked | Table rules |
| Length of a stored message | 200,000 characters | `chat.sql` |
| SOS from one person: types 5 to 7 | 300 an hour | `chat.sql` |
| Written messages from one person: types 9, 11, 12, 13 and 14 | 200 an hour | `chat.sql` |
| Voice from one person: types 4 and 10, and every other type | 60 an hour | `chat.sql` |
| Squads one person is creator of | 20 | `storage-limits.sql` |

The three allowances are apart, so chat and voice can never use up or hold up what an SOS needs. The server reads the type from the start of the message, and a changed app could lie about it. An SOS therefore has at most 400 characters and a written message at most 6,000, which is enough for 1,000 characters in any script with a reply. Anything larger counts as voice.

**Storage.** What is stored at one time has a limit too, in million bytes. SOS is not counted and is never refused by these limits.

| | One person | One squad | Everybody |
|---|---|---|---|
| Voice | 16 | 45 | 300 |
| Written | 4 | 15 | 350, together with voice |

- Voice and written messages are apart for a person and a squad, so voice cannot use up the space for text. For one person it is enough for about 90 voice messages of 1 minute, or 360 talks of 15 seconds, and about 6,500 short written messages in 15 days.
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
- Anonymous users stay, without a name.
