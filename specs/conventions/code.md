# Code conventions

Read [the layout rules](../architecture/target.md) first. They decide where code belongs.

## Style

- Official Kotlin style, at most 120 characters in a line. `detekt` checks it with the rules in `config/detekt/detekt.yml`. There is no list of accepted exceptions; fix what it finds.
- Names say what something is in plain words: `finishInterrupted`, `isLongEnough`, `KEEP_TALKS_SECONDS`. Use the words of the [glossary](../glossary.md).
- Numbers with a meaning get a name, with the unit in it: `SOS_SECONDS`, `MIN_MOVE_METERS`.
- A file that uses three or more names of one package imports the whole package with a star. A name that two of the packages have keeps its full line.
- `private` unless somebody else needs it, `internal` unless another module needs it.

## Comments

- Say **why**, not what. A comment that repeats the code is deleted.
- Write down what a reader cannot see: a limit of Android, a reason for an odd order, a name that must never change.
- Plain, short sentences.

## Kotlin

- No `!!` in the app. Use `?: return`, `checkNotNull` with a reason, or a type that cannot be null.
- `val` and data that never changes in place. State goes out as `StateFlow`, never as a `MutableStateFlow`.
- No `GlobalScope`, and `runBlocking` only in tests.
- A function that blocks says so in its comment, and is called on the background thread for storage and network.
- Threads are handed in (`io`, `background`), so that tests can control them. So is the time (`now`).
- `catch (e: CancellationException) { throw e }` comes before a wider `catch` in suspending code.

## Errors

- Whatever goes wrong with the server is an `AppError`. Texts from the server are read only in `SupabaseErrors.kt`.
- An error is handled where something sensible can be done: try again, tell the user, or drop the message.
- An ignored error has a comment that says why that is fine.
- One bad message or area never stops the rest.

## View models and screens

- One immutable `…State` for each view model, and `…Effect` for things that happen once.
- Named functions for what the user does. No general "on event" function.
- `…Route` collects the state and asks for permissions, `…Screen` shows it. A screen gets no view model.
- Every text is in `strings.xml` of its module. Texts that several modules need are in `:core:design`.

## Connecting the parts

- Koin creates the long-lived parts. `sharedModule` has those of `:shared`; the app adds what needs Android.
- A class gets what it needs through its constructor and never asks Koin itself. View models are fetched in a `…Route` or the app's own screens.

## Libraries

- Ask before adding one. Check its version and its use in the official documentation first.
- Versions are pinned in `gradle/libs.versions.toml`, with a comment if there is a reason not to raise one.

## Git

- One branch for each feature. Names of branches, commits and pull requests say what the feature is, never a step number.
- Commit working states only. The rules on attribution are in [CLAUDE.md](../../CLAUDE.md).
