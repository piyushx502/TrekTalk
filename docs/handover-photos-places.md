# Handover: Photos and places in the chat

Written on 2026-12-24 for the next session. Read `CLAUDE.md` and `IMPLEMENTATION_PLAN.md` first, then this, then [spec 0016](../specs/features/0016-squad-chat.md). The [older handover](handover-squad-chat.md) explains traps in the messages that still count.

## Where things stand

- The chat with text and voice (0016) is in `main` and on the owner's two phones, a Xiaomi and a Samsung. The owner tried it: "rest good".
- Notifications (0019) are in pull request 17, branch `closed-app-notifications`. All checks are green. **Do not merge it:** nobody has seen a real notification yet. The owner put the test alarm off ("Skip this for now"). The Xiaomi has this version, the Samsung the one before.
- The server part of the notifications is active, as far as can be seen from outside. The owner's program is called `dynamic-endpoint` instead of `send-notifications`. That works and stays.
- This part, 0018, has **no spec and no approval**. Its branch `chat-photos-places` starts from `closed-app-notifications`, because both change the chat. It is merged after pull request 17.

## What to do, in this order

1. Ask the owner about what is open below, in plain language, with a recommendation for each.
2. Draw the screens on the [Squad drawings](https://claude.ai/artifact/69viz5vpZpnjX184sx71Lp) and write `specs/features/0018-chat-photos-and-places.md`.
3. Wait for a clear approval of both. **No app or database change before that.**
4. Build with several agents, let a last one only check, try it on a virtual phone (ask first), then the pull request.

## Decided by the owner, do not ask again

- Photos in the chat, made small, about 70 KB. **Send my place.** A plus button beside the field.
- Everything is deleted 15 days after it was sent, on the server and on every phone. Photos too.
- **A day before photos are deleted, a notification offers to save them** (boards S30, S31). The phone makes it itself, without a server.
- Whoever leaves a squad or is removed is first asked whether to save the photos (S32). The chat can be read until they choose.
- No notification ever shows a photo or a place.
- The look and feel of WhatsApp, in the colours of the app. Slow movement, no flash on a tap.

S30 to S32 are approved. How a photo looks in a bubble, the menu of the plus button, looking at a photo in full and the bubble of a place are not: look at the drawings first.

## Open questions

- One photo at a time or several, and with words below it?
- Take a photo with the camera from the chat, or only choose one?
- Where saved photos go in the phone's gallery.
- What a tap on a place does: the map of the app, or another map app. Is it only the place of that moment (recommended), or does it move along?
- Should photos load by themselves on a weak signal, or only after a tap?

## Facts from the code

Checked on 2026-12-24. Check them again before relying on them.

1. **New kinds of messages** are needed. Numbers in `MessageType` never change. Look up the next free ones; 9 to 14 belong to the chat.
2. **The server treats every kind it does not know as voice.** `chat.sql` counts only 9 and 11 to 14 as written. Without a new database file, photos and places would share the 60 an hour and the space of voice (16 MB for a person, 45 MB for a squad, in 15 days). A photo of 70 KB takes about 100 KB there, so about 160 photos for a person if they send no voice. Decide whether photos get their own allowance. The space for everybody together (350 MB) must not grow, because SOS needs the rest.
3. **A place is small** and belongs to the written messages. Until then the server would count it as voice.
4. **The largest message is about 150 KB.** It was tested on the real server.
5. **Older versions ignore kinds they do not know.** They must show nothing wrong, and an unread count must not be off.
6. **Nothing large may be sent live,** because it would hold up an SOS on a weak signal. Do it like `ChatVoice`: store it and announce the change (`SquadSession`, `CatchUp`).
7. `Lane` in `Messages.kt` decides what waits for what. Photos must hold up neither text nor SOS.
8. **Notifications:** `notifications.sql` wakes phones only for 9 and 10. Photos and places need to be added there, and in `Notices`, with words such as "Photo from Ravi".
9. The database of the app has version 8. The next is 9, with a migration and a test in `UpgradeTest`.
10. `DetailsSheet` already lets the user choose a photo for a squad, without a permission. Remove the place and all other hidden facts from a photo before sending it.
11. The privacy policy, the privacy page in the app, the user guide and `docs/google-play.md` (photos in data safety) must change too.

## Working rules that are easy to miss

- **One commit for a whole feature,** not many small ones. Tell agents the same.
- Plain and short language with the owner, who does not write code. Bun for scripts.
- Never add Claude as author or a "Generated with" line. Name things after the feature, never a step number.
- Never print or commit `local.properties`, `google-services.json` or any key.
- Ask before using a phone, real or virtual. Never use `connectedAndroidTest`: it deletes treks. Never call 112 or send a text as a test, and send SOS only in empty test squads. An SOS can now text the emergency contact by itself.
- Before installing on a real phone, check that no trek and no SOS is running, and compare the number of treks before and after.
- Only the owner runs files on the real Supabase project. Afterwards check that they are active.
- GitHub's checks can fail while downloading. Look at the reason, then run the failed part again.

## Still open from before

- The test alarm on both phones, then the list "Notifications while the app is closed" in [phone-tests.md](phone-tests.md), then merging pull request 17.
- Whether the deletion after 15 days is switched on: the owner was asked for the result of `select command, active from cron.job;`.
- `google-services.json` as a secret on GitHub, and `release.yml` using it, before the next release.
