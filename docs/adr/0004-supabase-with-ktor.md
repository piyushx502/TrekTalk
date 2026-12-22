# 4. Supabase, reached with Ktor

**Status:** accepted. Supabase was chosen on 2026-12-22

## Why a decision was needed

Phones in a squad must reach each other over mobile networks. That needs something on the internet that passes messages on, keeps some of them for a day and decides who is in a squad. The owner has no server.

## Decision

Supabase does this. Its database holds the squads and stored messages, its rules decide who may do what, and its live channels pass messages on. The app uses the library `supabase-kt`, which sends everything through Ktor; on Android, Ktor uses OkHttp.

Everything sent is locked on the phone first, so Supabase does not have to be trusted with the content.

## What else was possible

- **Our own server.** Full control, but somebody must rent, secure and watch it.
- **Firebase.** Similar, but it relies on Google services and has no ordinary database with rules in SQL.
- **Phones talk directly to each other.** Mobile networks usually prevent it.

## What follows

- No server to look after. The database commands in `supabase/` are all there is.
- The free plan has limits: 100 messages a second and 2 million a month. That is why voice is sent in half-second pieces and not as one stream. A free project also pauses after a week without use.
- The versions of `supabase-kt`, Ktor and Kotlin depend on each other and are raised together.
- The app knows Supabase only in `network`. The rest uses `SquadServer` and `Transport`, so radio can carry the same messages later.
- The way both sides talk is written down in [api-contract.md](../../specs/architecture/api-contract.md).
