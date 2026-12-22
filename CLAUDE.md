# TrekTalk

- The owner does not write code. Explain in plain language, and give exact steps for anything they must do.
- Ask before pushing to GitHub, merging, adding features or changing a decision.
- Never print or commit values from `local.properties`.
- This app is built from scratch. Never push to the old `TrekTalk-Prototype` repository.

Build with Android Studio's Java (after Step 1 has created the project):

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
./gradlew test
./gradlew :app:assembleDebug
```
