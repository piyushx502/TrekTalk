# Spec: Message format and encryption

**Status:** approved by the owner on 2026-12-22, including both choices at the end.

## What this step is for

Phones in a squad will send each other positions, voice and SOS. This step builds the sealed envelope those messages travel in, and the checks a phone makes before trusting one. Nothing is sent yet; that starts in Step 4.

## What the user sees

Nothing new. The app looks and works the same, and saved treks are still there after the update.

## The rules

**Sending**

1. Every message is locked with the squad's key. Supabase, or anyone else in between, cannot read what is inside.
2. The outside shows only a message type, a random sender number, a counter and a time. It never shows a name or a position. Changing any of it makes the message invalid.
3. We use the standard encryption built into Android (AES-GCM) and do not invent our own.
4. Voice and SOS messages waiting to be sent are saved on the phone in locked form, so closing the app does not lose them. Positions are not queued, because only the newest one matters.

**Receiving**

1. A message is checked before anything in it is used. If the check fails, it is dropped.
2. Each message counts once, even if it arrives several times or by two routes. The phone remembers this after a restart.
3. An older position never replaces a newer one. Within one run of the sender's app, the counter decides which is newer. Otherwise the time decides.
4. A time in the future means the sender's clock is wrong. The message is accepted, but treated as if it was made when it arrived.
5. Messages made more than 48 hours ago are refused. The phone can then forget old message numbers, so its storage does not keep growing.
6. An SOS more than 10 minutes old is marked as old, so that it will not sound the alarm by itself in Step 6.
7. An SOS also says how old its position is, because it may be the last known one.

## When things go wrong

| What happens | What the app does |
|---|---|
| A message is damaged or was changed on the way | Drops it and carries on with the next one |
| It was locked with another squad's key | Drops it |
| Someone records a message and sends it again | Ignores the copy, even after a restart |
| It comes from a newer app version we do not understand | Ignores it without crashing |
| The app closes with messages waiting | They are still waiting when it reopens |
| The update to the phone's database fails | Saved treks are never deleted to get past the problem |

**Known limits**

- Everyone in a squad shares one key, so a member could pretend to be another member.
- Someone watching the connection can see when messages are sent, their type and their size, but not their content.
- If a phone's clock is more than 48 hours fast, it refuses genuine messages. Automatic date and time prevents this.

## How we will test it

**Claude, on the PC (automatic tests):**

- The encryption gives exactly the results published in the official standards.
- Changing any single byte of a message makes it fail, and so does the wrong key.
- Copies are ignored, including after a restart.
- Positions arriving out of order, wrong clocks, and the 10-minute and 48-hour limits.
- Random junk never crashes or stops the receiver.
- Position, SOS and short text messages fit the 200-byte radio limit.
- A database from version 0.2.0 is updated with every trek and point intact.

**The owner, on both phones (about 5 minutes):**

1. Before updating, note how many treks are in History and the distance of one.
2. Install the new version over the old one. Do not uninstall first.
3. Check that the same treks and distance are there.
4. Record a short trek and check that it is saved.

## Not in this step

Connecting to Supabase, invites and safe storage of the squad key (Step 4), voice (Step 5), the SOS button (Step 6), and radio (Step 11).

## Choices approved with this spec

These two were not in the plan:

1. **The 48-hour limit** (receiving rule 5). Supabase will keep missed messages for only 24 hours, so this leaves a day to spare.
2. **How wrong clocks are handled** (receiving rules 3 and 4). Without this, one phone with a wrong clock could appear stuck at an old position.
