# What the layout must keep

Rules for every change to the code, and what is still open. How the app looks inside today is in [current.md](current.md).

## Rules

**Between modules**

1. A feature module uses `:core:design` and `:shared`, and never another feature module. `:app` connects them.
2. `:shared` knows no screen, no feature and not `:core:design`.
3. `:core:design` knows no feature and not `:shared`. It gets plain values to show.
4. Library versions are only in `gradle/libs.versions.toml`, and common build settings only in `build-logic/`.

**Inside `:shared`**

1. No Android or Java types in `commonMain`. What needs them goes to `androidMain` or behind an interface that `:app` fills in.
2. `domain` uses neither storage nor network.
3. Only `network` knows how the server words its errors. Everything else sees an `AppError`.
4. The server sits behind `SquadServer` and `Transport`. Radio can then become a second way to carry the same messages.

**On screen**

1. Rules and calculations are in `:shared`, not in a screen, a service or a view model's caller.
2. A `…Screen` gets values and functions only, so it can be shown and tested without the rest of the app.

**What must stay readable**

1. Messages, invites and keys made by an earlier version of the app still open. `SamplesTest` checks this with real samples.
2. Every earlier version of the database can be updated without losing a trek. `MessageStorageTest` checks this.
3. The numbers of the message types never change.

## Still open

| What | Why it matters | Who |
|---|---|---|
| Independent review of the encryption, database rules and SOS | The project's own review does not replace one. Strangers should not rely on the app before it | The owner arranges it |
| The tests on real phones in [docs/phone-tests.md](../../docs/phone-tests.md) | GPS, battery, sound and mobile networks cannot be checked on a PC | The owner |
| `supabase/storage-limits.sql` on the real project | Until then nothing limits how much one member can store | The owner runs it |
| A member can pretend to be another member | A squad shares one key. Known and accepted | Nobody for now |
| Someone with many anonymous users could fill the database | The limits count for each user. Known and accepted for tests; Supabase's CAPTCHA protection would help before a large release | The owner decides before a release |
| Whether TrekTalk can be open source | Meshtastic's message definitions are GPL-3.0 | To settle before radio is added |

**Not planned:** an iPhone app. `:shared` has only an Android target.
