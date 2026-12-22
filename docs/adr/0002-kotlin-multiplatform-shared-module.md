# 2. Kotlin Multiplatform for the shared module

**Status:** accepted, 2026-12-23

## Why a decision was needed

The rules of TrekTalk matter more than its screens: which message is believed, when an SOS sounds, what counts as distance. They must be tested quickly on a PC and must not depend on a screen or an Android service. A watch app is planned, and it needs the same rules.

## Decision

`:shared` is a Kotlin Multiplatform module with one target, Android. The rules, storage, network and view models are in `commonMain`, where Android and Java types are not allowed. What only Android can do is in `androidMain` or behind an interface that `:app` fills in.

## What else was possible

- **An ordinary Android library.** Simpler to build, but nothing would stop Android types from slipping into the rules.
- **A plain Kotlin module.** Fine for the rules alone, but the database and view models would need a place of their own.

## What follows

- A code check (`detektCommon`, part of `detekt`) keeps Android out of the rules. The compiler alone would not notice, because Android is the only target.
- The most important tests run quickly on the PC, without a phone.
- Encryption has a small set of functions that each platform provides. On Android they use the built-in libraries.
- The build is a little harder to understand, and tests of this module have their own command: `:shared:testAndroidHostTest`.
- An iPhone app is **not** planned. This decision does not promise one.
