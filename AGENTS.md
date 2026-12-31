# Working on TrekTalk

TrekTalk is an Android app for small trekking groups: recording a trek, near-live voice, positions of the others and SOS. This page shows where to find what. The rules are in [CLAUDE.md](CLAUDE.md), and the status and next action are in [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md). If this page and one of those two disagree, they win.

## Read in this order

1. [CLAUDE.md](CLAUDE.md): the rules. They always apply.
2. [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md): status, decisions, next action.
3. [specs/constitution.md](specs/constitution.md): what must stay true, whatever changes.
4. [specs/architecture/current.md](specs/architecture/current.md): how the app is built.
5. The spec of the feature you work on, in [specs/features/](specs/features/).
6. The conventions that apply: [code](specs/conventions/code.md), [design](specs/conventions/design-system.md), [testing](specs/conventions/testing.md), [security and privacy](specs/conventions/security-privacy.md).

Unknown word? See [specs/glossary.md](specs/glossary.md).

## Commands

Use Android Studio's Java, in Git Bash:

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"

./gradlew :app:assembleDebug                                  # build the app
./gradlew testDebugUnitTest :shared:testAndroidHostTest       # all automatic tests
./gradlew detekt :app:lintDebug                               # style and Android checks
```

The app builds without `local.properties`. Squads are then switched off and everything else works.

The tests against the real server run only on request, see [testing](specs/conventions/testing.md). Read the warnings about real phones there before you connect one.

## What is where

To find the file for a change, open the [code map](specs/architecture/code-map.md) instead of reading the code. It has every file and what it is for.

| Place | What it holds |
|---|---|
| `app/` | Starts everything. Recording service, microphone and loudspeaker, SOS alarm, offline map downloads, the four tabs with Talk in the middle |
| `core/design/` | Colours, text styles, the map view and parts that several features use |
| `shared/` | Everything without a screen: rules, encryption, storage, network, and the state of each screen |
| `trek/`, `squad/`, `sos/`, `history/`, `maps/`, `profile/` | The screens of one feature each |
| `build-logic/` | Build settings that all modules share |
| `gradle/libs.versions.toml` | The only place for library versions |
| `supabase/` | The database commands, run by the owner in this order: `setup.sql`, `join-approval.sql`, `storage-limits.sql`, `leaving-and-new-members.sql`, `indexes-and-checks.sql`, `squad-looks.sql`, `chat.sql`, `notifications.sql`, `photos.sql`, `clean-up.sql`, `portraits.sql` |
| `specs/features/` | One spec for each feature, and `_TEMPLATE.md` for new ones |
| `specs/architecture/` | [How the app is built](specs/architecture/current.md), [what the layout must keep](specs/architecture/target.md), [how it talks to the server](specs/architecture/api-contract.md) |
| `specs/product/` | [What the app is for](specs/product/overview.md) and [what it must do](specs/product/requirements.md) |
| `docs/adr/` | Why the important technical decisions were made |
| `docs/` | For the owner and users: [phone tests](docs/phone-tests.md), [release](docs/google-play.md), [Firebase](docs/firebase-setup.md), [user guide](docs/user-guide.md), [privacy policy](docs/privacy-policy.md) |

## A new feature, step by step

1. Copy `specs/features/_TEMPLATE.md` to the next free number and fill it in.
2. Wait for the owner's approval.
3. Write the code and its tests on a branch named after the feature.
4. Run all the commands above.
5. Update the plan, and every spec or page that is no longer true.
