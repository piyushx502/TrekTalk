# Security and privacy

What protects the squad, and the rules for changing it. **No independent expert has reviewed this yet.** Until that has happened, strangers should not rely on it.

## Who can see what

| | The squad | The server | Others with an invite |
|---|---|---|---|
| Names, positions, messages, voice, SOS | Yes | No | No |
| That a phone is in a squad, and its role | Yes | Yes | No |
| Type, time and size of each message | Yes | Yes | No |
| A person's internet address | No | Yes | No |
| Your treks with their totals and records, emergency contact, downloaded areas, settings of the app | No | No | No |

Google (Firebase) gets the phone's address for notifications, the kind of signal (SOS, news about an SOS, message, request, test) and the time, but only while the phone is in a squad and notifications are allowed. It also sees the internet address and could guess from the times which phones belong together. The server knows the address and which squads are muted.

The emergency contact gets a position by SMS, only during the own SOS. An SMS is not encrypted: the phone companies can read it. The number and the text never reach the server.

The map server, OpenFreeMap, sees the internet address and which parts of the map are loaded.

## How it is locked

| What | How |
|---|---|
| Messages | AES-GCM with a 128-bit key, made from the squad key with HKDF-SHA-256. Every message has its own random start value. The readable part at the front is protected against changes |
| Names and public keys (cards) | AES-GCM with a key made from the invite's request key |
| The squad key for each member | A fresh P-256 key for each handover, agreed with the member's public key, mixed with the request key |
| The squad's keys and invite on the phone | A key in the Android Keystore that cannot leave the phone |
| The connection | Encrypted. Unencrypted traffic is blocked in the app |

`MessageCrypto` and `InviteLock` are the only places that lock or open anything for the squad. The calculations come from Android's own libraries.

## Rules for the squad

- The server enforces who may join, read, send, accept and remove. Hiding a button in the app is not protection.
- When someone is removed, the squad gets a new key. Live messages with an older key are accepted for 6 more minutes, because quiet squads look for a new key only every 5 minutes.
- A message counts once, and a position, live talk or SOS older than 48 hours is refused. Recorded talks and everything in a chat count for 15 days, as long as the server keeps them.
- The check number of four digits lets two people compare that a request is genuine.

## Rules for every change

1. Never send the server a readable squad key, request key, name, position or voice.
2. Never write keys, invites, names, positions, phone numbers or the text to the emergency contact to the log. `Invite.toString()` hides its content for this reason.
3. Never print, commit or ask for the values in `local.properties`. The app holds only the publishable key; the secret key of Supabase is not needed anywhere.
4. Never invent encryption. Use what is there, and test it against published results.
5. Never change a format without a test that messages, invites and keys from earlier versions still open.
6. Database rules are tested against the real server, including what must be **refused**.
7. A new permission needs a spec that says why. The app asks for it only when the user wants what needs it.
8. Only the held SOS button, or its replacement for screen readers, may lead to an SMS, and only to the saved contact. `EmergencyTexts` is the only place that sends one. It notes each try before Android gets it, so that no text goes out twice.
9. Nothing goes through Google except the kind and the time. No name, squad, number of messages or locked message. Firebase starts only in `GooglePushPhone`, never with the app, and Google Analytics is never added.
10. A notification never shows the words of a message, a position or a phone number. No text says that an SOS surely arrives.
11. If a change alters who sees what, also update the privacy page in the app, [the privacy policy](../../docs/privacy-policy.md) and this page.

## On the phone

- Android's backup and transfer to a new phone are off, so treks and keys stay where they are.
- Treks, chats, received talks, names of members and the emergency contact are in the app's private storage. Other apps cannot read it, but it has no extra lock. Only the squad's keys and invite have one.
- Totals and records are worked out on the phone. They, the usual recording mode and the choice of light or dark go neither to the squad nor to the server. Of everything in Profile, the squad gets only the name.
- An exported GPX file has the route, times and heights. It has no names and nothing about the squad or phone.
- An invite link that opens the app is only an offer. The user must confirm it.

## Permissions

| Permission | Why |
|---|---|
| Precise location | Recording, SOS, own place on the map. Only while in use; background location is not asked for |
| Microphone | Only while the talk button is held or a voice message is recorded |
| Camera | Only to scan an invite |
| Notifications | The recording notice, SOS, messages, and requests to join |

## Known limits

- An SOS can fail to wake a closed phone: without signal, after Force stop, with Do Not Disturb, or if the phone maker stops apps.
- A member can pretend to be another member, because all share one key.
- What a removed person already received stays with them.
- Someone who watches the connection sees when messages are sent, their type and their size.
- Someone with many anonymous users could fill the server's storage.
