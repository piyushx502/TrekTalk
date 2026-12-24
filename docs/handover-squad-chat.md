# Handover: Squad chat

Written on 2026-12-24 for the next session. Read `CLAUDE.md` and `IMPLEMENTATION_PLAN.md` first, then this, then [spec 0016](../specs/features/0016-squad-chat.md).

## Where things stand

- 0014 (several squads, safe SOS) and 0015 (squad list, choosing the trek squad) are merged into `main` (pull requests 9 and 15).
- The owner has the 0015 build on one Xiaomi phone and looked for the chat there. It does not exist yet. **They said they are not satisfied with the Squad screen.** The missing chat is one reason; whether there are others was not asked.
- 0015 was tried on a virtual phone with the real server. It was **not** tested by the owner on real phones or between two phones.
- `squad-looks.sql` is active on the real server. `indexes-and-checks.sql` was reported as run, but not verified separately.

## What to do, in this order

1. Ask the owner what they do not like about the Squad screen, apart from the missing chat. Do not guess.
2. Go through the six choices at the end of spec 0016 with them, and change the spec to fit.
3. Wait for a clear approval of the spec. **No app or database change before that.**
4. Build it on the branch `squad-messages`, in small commits with tests.
5. Try it on a virtual phone (ask first), then pull request, then merge when all checks are green.

## Decided by the owner, do not ask again

- Chat with text, reply, reactions, photos (about 70 KB), send my place, live talk and voice messages (up to 1 minute) as bubbles, ticks with who has read, delete for me and for everyone (24 hours), kept until deleted, search.
- No navbar inside an open chat; **Hold to talk live** there during a trek.
- Own bubbles mint, faint hills, letter tile and name, the card grows into the chat. Slow movement and no flash on a tap.
- SOS on a trek goes only to its squad, without a trek to all after 5 seconds, with **Only me** only to the emergency contact.
- Push shows squad and sender, never the words.
- Parts: 0016 chat, 0017 voice in the chat, 0018 photos and places, 0019 push. Choices 5 and 6 of the spec ask whether to change this order. **Answered on 2026-12-24:** 0016 has text and voice, then 0019, then 0018. Messages are deleted after 15 days. Where this note differs from the spec, the spec counts.

## Traps found in the code

These come from reading the code on 2026-12-24. The names are real; check them again before relying on them.

1. **Messages can be lost silently when keys change.** The server hands a phone only the newest squad key (`squad_state`). If two people leave while a phone is offline, it never gets the key in between. `SquadSession.fetchMissed` cannot open those messages, skips them, and moves `syncedUntil` on. With 7 days of storage this becomes likely. The server needs to keep the older locked keys for each member as long as the messages, and only from the time that member joined.
2. **Three time limits belong together:** the hourly clean-up in `setup.sql` (24 hours), `MAX_AGE_SECONDS` in `MessageReceiver.kt` (48 hours), and `StoredAcceptedMessages.forgetOld`. If only the server keeps messages longer, phones refuse them as too old. If copies are forgotten earlier than messages are refused, messages can appear twice.
3. **Talk and chat share one allowance.** `limit_messages` counts everything that is not SOS (types 5 to 7) as one group of 60 an hour. Chat needs its own count by type, and SOS must keep its own.
4. **One queue for everything that is not urgent.** `sendWaiting` sends one after the other and waits 60 seconds when the allowance is used up. A voice clip can hold up text, and the other way round. The query for urgent messages is `type BETWEEN 5 AND 7`.
5. **`Content.Text` (type 8) is not enough.** It holds 140 bytes, made for radio, and has no reply. Numbers in `MessageType` must never change. Add new types from 9 on. Old versions answer `UnknownType` and ignore them, which is what we want.
6. **A message's identity already exists:** `MessageId` (sender, session, counter). `relock` keeps the header when the key changes, so it stays the same. Use it for replies, reactions, read notes and deletions. `SquadSession.queue` returns only the outbox number today, not this identity.
7. **A phone drops its own messages** (`ReceiveResult.OwnMessage`), so a sent message must be saved in the chat at the moment of queueing, in the same transaction as the outbox.
8. **Times are in whole seconds.** Sort by time, then by session and counter.
9. **The sender number belongs to one install and squad.** After leaving and joining again it is new, so old own messages would look like somebody else's. Save "mine" and the sender's name with each message.
10. **A shared key means a member could pretend to be another.** This is known and accepted. It also applies to deletions. Do not claim otherwise in the texts.
11. **Read notes multiply.** Every live message reaches each connected phone and counts against the free 2 million a month. In a squad of 12, one read note from everyone for each message would cost more than ten times the message itself. That is why rule 9 exists.
12. **Connected only while** the app is on screen, a trek is recorded or an own SOS runs (`ConnectionRule.kt`).
13. `SquadSession.handle` moves a squad up in the list (`happened`) only for voice clips. Chat needs it too.

## Where the code goes

- Rules, storage and sending: `shared`, in packages beside `voice` and `sos`. The `SquadListener` interface is the way in for received and sent messages.
- Database: version 7 now. The next is 8, with a migration and a test in `UpgradeTest`.
- Screens: `squad` module. The tap on a card in `SquadList` opens the details now. `SquadNavigation.kt` has one screen; the chat is the second.
- Opening from a card: History already does it (`OpenCard`, `PageTransitions`). Use the same way.
- Sheets: `PageSheet` in `core/design`, with `SosTouch`, `keptDuringSos` and `LocalSheetMessage` so that SOS works inside them.
- `Hold to talk live`: `TalkKey.kt` has the rules for when talking is allowed.
- Server: a new file in `supabase`, after `squad-looks.sql`. Test it on a local database first. Update `api-contract.md`.
- Also to update: user guide, privacy policy and its texts in the app, `docs/phone-tests.md`, `design-system.md`, the plan.

## Working rules that are easy to miss

- Plain language with the owner, who does not write code. Draw first, ask about style, then build.
- Never add Claude as author or a "Generated with" line. Name things after the feature, never a step number.
- Never print or commit `local.properties`. Never push to `TrekTalk-Prototype`.
- Ask before using the virtual phone or a real phone. Never use `connectedAndroidTest`: it deletes treks. Never call 112 or send a text as a test, and send SOS only in empty test squads.
- Only the owner runs files on the real Supabase project. Afterwards check that they are active; "Done" was once not enough.
- Check `main` for new merges right before opening a pull request.
- In the Android photo picker of the virtual phone, a photo needs **Done** after the tap.
- GitHub's checks can fail with "Too Many Requests" while downloading. Run the failed part again.
