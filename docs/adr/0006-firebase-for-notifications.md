# 6. Firebase, only to wake phones

**Status:** accepted by the owner on 2026-12-24, with [spec 0019](../../specs/features/0019-notifications.md)

## Why a decision was needed

A closed app gets no SOS and no messages. On Android, only Google's service (Firebase Cloud Messaging) can wake it reliably enough.

## Decision

Firebase sends one thing: "look now", with the kind and the time. Everything else stays with Supabase, which also holds the addresses of the phones and decides who is woken.

**The way of sending** was compared with Google's pages on 2026-12-24:

| | Status | Used |
|---|---|---|
| Data messages with high priority (`message.android`, HTTP v1) | Released, and works with every version of the library. Google recommends moving to the next one | **Yes** |
| `RemoteNotification` (`message.android_v2`) | A preview that Google may still change. The app would need the early-access library `26.1.0-eap01`, which is not in the public store | Not yet |
| Firebase installation ID as address (`message.fid`) | Released since version 25.1.0 of the library, June 2026 | **Yes** |
| The older registration token (`message.token`) | Outdated, to be removed one day | No |

Google's pages: [message format](https://firebase.google.com/docs/reference/fcm/rest/v1/projects.messages), [addresses](https://firebase.google.com/docs/cloud-messaging/migrate/tokens-to-fids), [the preview](https://firebase.google.com/docs/cloud-messaging/send/v2-api).

**The secret between database and program** is made by the database. The program reads it with the server key that Supabase gives every program. The owner therefore never sees or copies it.

## What else was possible

- **The locked message inside the signal.** Google could keep it, and voice messages do not fit.
- **The webhooks of Supabase.** They have no documented repeats and would pass on the whole message.
- **Other services without Google.** They need another app on the phone.

## What follows

- **The app must store its Firebase installation ID.** `message.fid` refuses the older tokens.
- What goes to Google is built in one place, `forGoogle` in `supabase/functions/send-notifications/index.ts`. Moving to `RemoteNotification` later means changing that and the receiving part of the app.
- A test compares what is sent with an exact list.
- The key for sending is only in Supabase. How to replace it is in [firebase-setup.md](../firebase-setup.md).
