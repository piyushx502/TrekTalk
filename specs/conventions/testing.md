# Testing

A feature is finished when all automatic tests pass **and** its spec's test on real phones passes. Until then, say clearly what has been tested only on the PC.

## Commands

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
./gradlew testDebugUnitTest :shared:testAndroidHostTest    # all automatic tests
./gradlew detekt :app:lintDebug                            # style and Android checks
```

GitHub runs the same checks for every pull request and every change on `main`. Each has its own job in `.github/workflows/checks.yml`, and **All checks passed** sums them up.

- It also builds the release version, because shrinking can break the app.
- A pull request that changes only texts is not built.
- One job on `main` saves the downloaded libraries for all jobs. `downloadCheckLibraries` in `build.gradle.kts` adds those of the tests, lint and detekt. If a check fails with "Too Many Requests", a library is missing there, or the build files have just changed and nothing is saved yet; then run the failed jobs again.
- The pictures of the screens are kept for 5 days under **screen-pictures**. Only modules that changed since the last run on `main` draw new ones.
- Every action is pinned to a full commit number. `.github/scripts/repository-rules.sh` checks that.
- Pinned library versions are left out of the automatic updates in `.github/dependabot.yml`. Change that list together with the plan.
- A release runs all checks again without saved results, and then makes a draft. See [release](../../docs/google-play.md).

## Where tests belong

| Place | For | Needs |
|---|---|---|
| `shared/src/commonTest` | Rules, encryption, messages | Nothing |
| `shared/src/androidHostTest` | Database, squads, voice and SOS with simulated phones | Robolectric, which imitates Android on the PC |
| `core/design/src/test`, and `src/test` of a feature | Formats and helpers of the screens | Nothing |
| `app/src/test` | Start of the app, navigation, offline map addresses | Robolectric |
| `app/src/androidTest` | Real sound, real network rules | A **virtual** phone |

## What a test looks like

- Its name is a sentence that says what is true: `an interrupted trek ends at its last point`.
- It checks what the user or another part would notice, not how the code does it.
- It covers the row in the spec's table "When things go wrong", not only the good case.
- It controls the time itself. No waiting for real seconds.
- Whole phones are simulated with a pretend server (`FakeServer`) instead of pretending single classes.
- A fixed bug gets a test that fails without the fix.

These must always stay covered: known results from the official encryption standards, samples made by earlier versions (`SamplesTest`), and the update from every earlier database version (`MessageStorageTest`).

## Tests against the real server

```bash
./gradlew :shared:testAndroidHostTest --tests '*SupabaseLiveTest' -PliveSupabase
```

- They need `local.properties` and use throwaway squads. Without `-PliveSupabase` they are skipped.
- Supabase allows 30 new sign-ins an hour from one address, and one run uses most of them. Run them only when something about the server changed.
- They never run on GitHub, because the values are not there.

## Virtual phones

`app/src/androidTest` runs only there. Build with `assembleDebugAndroidTest`, install with `adb -s emulator-5580 install`, start with `am instrument`. The [plan](../../IMPLEMENTATION_PLAN.md) says how to start the virtual phone.

GitHub runs them on a virtual phone with Android 14 when the voice code, these tests, the manifest or the network rules change, before a release, and by hand (`.github/workflows/virtual-phone.yml`). `am instrument` reports success even when a test fails, so use `.github/scripts/phone-tests.sh`, which reads its text.

## Real phones

They hold the owner's treks.

- **Never uninstall TrekTalk.** That deletes all treks. Update with `adb install -r`.
- **Never run `connectedAndroidTest`** or any test from `androidTest` there. It uninstalls the app.
- **Never install while a trek is being recorded.** Check first.
- **Never call 112 as a test.**
- The owner's list is [docs/phone-tests.md](../../docs/phone-tests.md). Only the owner's result counts as tested on a phone.

GPS, mobile networks, the microphone, battery use and Bluetooth cannot be judged on the PC.
