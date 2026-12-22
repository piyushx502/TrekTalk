# TrekTalk

- The owner does not write code. Explain in plain language, and give exact steps for anything they must do.
- Before writing code for a step, write a short plain-language spec in `specs/` (for example `specs/step-3-message-format.md`): what the user sees, the rules, what happens when things go wrong, and how we will test it. Then wait for the owner's approval before coding.
- Ask before pushing to GitHub, merging, adding features or changing a decision.
- Never print or commit values from `local.properties`.
- This app is built from scratch. Never push to the old `TrekTalk-Prototype` repository.

Build with Android Studio's Java (after Step 1 has created the project):

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
./gradlew test
./gradlew :app:assembleDebug
```
