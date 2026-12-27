# Constitution

What must stay true in TrekTalk, whatever changes. A change that breaks one of these needs the owner's decision first.

## For people on a trek

1. **It does not replace emergency services.** The app says so where it matters, and never calls 112 by itself.
2. **It never claims more than it knows.** "Sent" means stored on the server, not heard. Only a name means that a person has seen an SOS. A position always shows its age.
3. **An SOS comes first.** It is saved before anything is sent (only with full storage the text to the emergency contact goes first), keeps trying as long as it takes, and is never held up by voice.
4. **A recorded trek is never lost.** Each position is saved when it arrives. An update of the app never deletes treks to get past a problem.
5. **It works without signal.** Recording, history, downloaded maps and starting an SOS need no connection. What needs one says so.

## Privacy

1. **Only the squad can read what the squad sends.** The server never receives a readable key, name, position or voice.
2. **Positions are shared only while recording a trek or during your own SOS.** The app says so.
3. **The microphone is used only while the button is held** with the app on screen.
4. **No account, no advertising, no analytics.**
5. **Heart rate is never sent to the squad,** should the app ever measure it.
6. **Encryption uses published standards.** Nothing of our own invention.

## How we work

1. **The owner decides.** New features and changed decisions are asked for first.
2. **Spec before code.** The owner approves it before any code is written.
3. **Tests pass before a feature is finished.** What was tested only on the PC is not called tested on a phone.
4. **Plain language.** The owner does not write code.
5. **Secrets stay on the PC.** They are never printed, committed or asked for.
6. **Simple first.** No part, library or option that nothing needs yet.
7. **Always Bun.** Scripts and JavaScript tools run with `bun` and `bunx`, never with npm, npx, yarn, pnpm or node. Only the Android app itself builds with Gradle.
