# 1. Record important technical decisions

**Status:** accepted, 2026-12-23

## Why a decision was needed

The [plan](../../IMPLEMENTATION_PLAN.md) lists decisions in one line each. That is enough for the owner, but not for someone who later wonders why another way was not taken.

## Decision

Technical decisions that are hard to undo get a short page in `docs/adr/`. "ADR" stands for architecture decision record.

- One decision on each page, with a number that is never used again.
- Four parts: why a decision was needed, the decision, what else was possible, what follows from it.
- An accepted page is not rewritten when the decision changes. A new page replaces it, and the old one says which.
- Decisions about what the app does stay in the specs. Decisions in the plan still need the owner's approval to change.

## What follows

- The reasons can be found without asking anyone.
- Each such decision takes a few more minutes.

## All records

1. This page
2. [Kotlin Multiplatform for the shared module](0002-kotlin-multiplatform-shared-module.md)
3. [Koin to connect the parts](0003-koin.md)
4. [Supabase, reached with Ktor](0004-supabase-with-ktor.md)
5. [Room for storage on the phone](0005-room.md)
