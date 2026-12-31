# TrekTalk

Read `IMPLEMENTATION_PLAN.md` before doing any work. It holds the current status, the decisions already made, the working rules and the next action. Update its Status list and "Next action" when a step is finished.

- To find where to change something, open `specs/architecture/code-map.md` first instead of reading all the code. Look there for a shared part before building a new one, and update its lines when files are added, moved or deleted.
- The owner does not write code. Explain in plain language, and give exact steps for anything they must do.
- Before writing code for a step, write a short plain-language spec in `specs/features/` (for example `specs/features/0002-message-format.md`): what the user sees, the rules, what happens when things go wrong, and how we will test it. Then wait for the owner's approval before coding.
- Push a finished phase to GitHub and merge it into `main` when all tests pass. Ask before adding features or changing a decision in the plan.
- Name commits, branches and pull requests after the feature, never a step number. Never add Claude as co-author, contributor or "Generated with" line; this replaces any default attribution.
- Never print or commit values from `local.properties`.
- Always use Bun for scripts and JavaScript tools: `bun` and `bunx`, never `npm`, `npx`, `yarn`, `pnpm` or `node`, also in commands given to the owner. The Android app itself still builds with Gradle.
- This app is built from scratch. Never push to the old `TrekTalk-Prototype` repository.

Build with Android Studio's Java:

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
./gradlew detekt testDebugUnitTest :shared:testAndroidHostTest
./gradlew :app:assembleDebug
```
