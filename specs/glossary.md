# Glossary

The words used in the app, the specs and the code. The last column is the name in the code.

## Treks

| Word | Meaning | In the code |
|---|---|---|
| Trek | One recording, from **Start trek** to **Finish trek** | `Trek` |
| Position, point | One place saved by GPS, with time and accuracy | `TrackPoint` |
| Endurance, Performance | Save a position every 12 or every 3 seconds | `TrackingMode` |
| Trek of the squad | Everybody of one squad who records at the same time. It has no number: each phone works it out from what the people said | `SquadTrek`, `TrekHistory` |
| Unfinished trek | Being recorded, or interrupted | `TrekRepository.unfinished` |
| GPX | A common file format for routes, which other map apps can open | `gpx()` |

## Squad

| Word | Meaning | In the code |
|---|---|---|
| Squad | Up to 12 phones that share positions, voice and SOS | `Squad` |
| Squad ID | A random number that stands for the squad. The code calls it room ID | `roomId`, and `p_squad_id` on the server |
| Member, admin, creator | The three roles in a squad | `Role` |
| Invite | A QR code or link that lets someone **ask** to join | `Invite` |
| Join secret | The part of an invite that proves to the server that somebody has it | `joinSecret` |
| Request key | The part of an invite that the server never sees. It locks names | `requestKey` |
| Request | Somebody waits to be accepted | `JoinRequest`, `JoinAttempt` on the asking phone |
| Card | A person's name, public key and sender number, locked with the request key | `MemberCard` |
| Check number | Four digits that both phones show, to be sure who is asking | `checkNumber` |
| Squad key | Locks all messages of the squad. It gets a new version when somebody is removed | `squadKeys`, `keyVersion` |
| Online | Heard from within the last 90 seconds | `ONLINE_SECONDS` |

## Messages

| Word | Meaning | In the code |
|---|---|---|
| Message | Something locked that one phone sends to the squad | `Content`, `ReceivedMessage` |
| Sender number | A random number for one phone in one squad | `senderId` |
| Report | Every 30 seconds: name and battery | `Content.Presence` |
| Tick | Whoever has one is asked to come when a trek starts | `asked` |
| Note about a trek | Started, joined, not coming, finished, or still there | `Content.TrekStart`, `Content.TrekNote` |
| Sign | "Still on the trek", about every 30 minutes, without a position | `TrekStep.StillHere` |
| Outbox | Locked messages on this phone that wait to be stored on the server | `OutboxMessage` |
| Live | Sent to phones that are connected now | `Connection.send` |
| Stored | Kept on the server for 15 days for phones that were offline | `Connection.store` |

## Voice

| Word | Meaning | In the code |
|---|---|---|
| Talk | What someone says while holding the button, up to 15 seconds | `TalkId` |
| Piece | Half a second of a talk, sent while the person still speaks | `Content.VoiceChunk` |
| Recording | The whole talk, stored for those who missed it | `Content.VoiceClip` |
| Missed message | A talk this phone did not hear completely | `MissedTalk` |
| Opus | The format of the sound | `OpusPacket` |

## SOS

| Word | Meaning | In the code |
|---|---|---|
| Own SOS | The one this phone sends | `OwnSos` |
| Alert | An SOS from somebody else | `SosAlert` |
| Answer | Somebody tapped **I have seen this** | `SosAnswer`, `Content.SosAck` |
| Old SOS | More than 10 minutes old. It makes no sound | `SosState.isOld` |

## Map

| Word | Meaning | In the code |
|---|---|---|
| Area | A part of the map downloaded for use without signal | `Area` |
| Tile | One square of the map | `Tile` |
| Marker | Another member on the map | `Marker` |

## Technical words

| Word | Meaning |
|---|---|
| Supabase | The service that passes messages on and stores them for 15 days |
| Module | A part of the project that is built on its own, such as `:shared` |
| View model | Holds what a screen shows and carries out what the user taps |
| Foreground service | An Android service that keeps running with a visible notification |
| Virtual phone | A phone simulated on the PC |
