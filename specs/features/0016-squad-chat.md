# Spec: Squad chat

**Status:** draft, waiting for the owner's approval. The owner approved the drawings of the chat before, on 2026-12-24. No code may be written before this text is approved.

**Drawings:** boards S2 to S7, S13 and S15 of the [Squad drawings](https://claude.ai/artifact/69viz5vpZpnjX184sx71Lp). Notes for the builder are in the [handover](../../docs/handover-squad-chat.md).

## What this feature is for

After spec 0015 you can see your squads, but a tap on one opens only its details. There is no place to write or read a message. This part adds it: a chat for each squad, as people know it from WhatsApp, in the look of the new History. It is the third of six parts.

## What the user sees

**The list.** Each card shows the last message in place of **4 of 6 online**, for example **Meera: Shall we wait for you?**, with its time and the number of unread messages. A search button stands at the top.

**Opening a chat (S2).** A tap on a card opens the chat. The card grows into the page, as in History. At the top are an arrow back, the squad's name with **4 of 6 online**, and the SOS button. A tap on the name opens the details sheet from spec 0015. The tabs at the bottom are hidden inside a chat. During a trek with this squad, **Hold to talk live** stands at the bottom instead.

**The messages.** Your own are mint and on the right. Others are white and on the left, with the sender's letter and name. Several messages in a row from one person show the name once. Days are separated by **Today**, **Yesterday** or the date. Faint hills lie behind the messages.

**Writing (S4).** The field **Message** grows up to five lines. The send button appears once there is text. If you leave the chat, the unsent text is still there when you come back.

**Holding a message (S6).** The page darkens and offers six reactions: thumb, heart, smile, sun, flag and warning sign. Below them are **Reply**, **Copy**, **Read by 4 of 5** (only for your own), **Delete for me** and **Delete for everyone** (only for your own).

- **Reply** shows the quoted message above the field, with a cross to cancel. A tap on a quote in the chat jumps to the original.
- A tap on a reaction under a message shows who gave it. Your own is removed by choosing it again.

**Ticks.** A line with a warning sign says **Waiting for signal** until the message has left the phone. One tick means that it is stored on the server. Two ticks mean that at least one person has read it. **Read by** opens a sheet with who has and who has not (S7).

**Unread.** The chat opens at the first unread message, under a line **3 new messages**. While you read older ones, a round button with a number leads back down.

**Search (S13).** Finds words in all your chats on this phone, without a signal. A tap on a result opens the chat at that message.

**An empty chat** says **Say hello to your squad** and, if you are alone in it, offers the invite.

## The rules

**Messages**

1. A message has 1 to 1,000 characters. Spaces and empty lines at both ends are removed. A counter appears for the last 100.
2. Everyone in the squad can write, react and read. Chat needs no trek, unlike live talk.
3. Everything in a chat is locked on the phone: text, reply, reaction, who has read, and deleting. The server sees who sends, when, and how large it is.
4. Each message appears once, also if it arrives twice. The order follows the time of writing, and for the same second the order of sending.
5. New members see only messages from after they joined.
6. Chats stay on the phone until you delete them. Export and backup are not part of this.

**Reactions, reading and deleting**

7. Each person has at most one reaction on a message. A new one replaces it.
8. A message counts as read when it was visible on the screen with the chat open, not when it arrived.
9. To save the free limit, the phone tells the others what you have read at most every 10 seconds, as "everything up to here".
10. **Delete for everyone** works for 24 hours, only for your own messages. **Message deleted** stays in its place on every phone. A phone without signal shows the message until it is connected again.
11. **Delete for me** removes it only from this phone, and it never comes back.
12. A phone accepts a deletion only if it comes from the sender of the message.

**Safety and limits**

13. SOS always goes first. No chat message may delay an SOS or use up its allowance.
14. Chat does not use up the allowance for talk, and talk not the one for chat. Each person can store 200 chat messages an hour, counting reactions, deletions and read notes.
15. The SOS button is reachable in the chat, with the keyboard open, in search, and in every sheet.
16. Mute (spec 0015) also hides the number of unread messages. The last message still shows.
17. Position, talk and SOS keep working as they do now.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal while sending | The message stands in the chat with **Waiting for signal** and leaves by itself later, also after the app was closed |
| You delete a message that is still waiting | It is taken back and never sent |
| The server refuses a message for good | **Not sent**, with **Try again** and **Delete** |
| You send more than the allowance | The message waits, and the app says that it goes out later |
| You were offline longer than the server keeps messages | A line in the chat says that older messages may be missing. The app must never hide this |
| A reply to a message that this phone does not have | The quote says **Message not available** |
| A reaction, a read note or a deletion arrives before its message | It is kept and applied when the message comes |
| Somebody left the squad | Their messages stay, with their name |
| You leave the squad, or are removed | See choice 3 |
| Someone has version 0.8.0 or older | They see no chat. Talk, position and SOS work as before. The chat does not say who that is |
| Two people have the same name | The letter tile and colour differ by person, not by name |
| The phone's clock is wrong | A time in the future counts as the time of arrival |
| The database file has not been run | Chat still works within the old limits: 24 hours, and the allowance shared with talk |

## How we will test it

**Claude, on the PC:**

- Two and three simulated phones: text, reply, reaction, read notes and deletion arrive, also in the wrong order, twice, and after hours without signal.
- An SOS leaves at once while 100 chat messages wait.
- Closing the app at any moment loses no message and doubles none.
- Somebody leaves twice while a phone is offline: that phone can still read everything sent before and between (see the handover, trap 1).
- A deletion sent by someone else is ignored.
- 10,000 messages in a chat scroll smoothly, and search answers within half a second.
- The text never appears in readable form in what is sent, or in the log.
- The database file, first on a local database only.
- The update keeps squads, treks and the names from 0015.
- Pictures of all screens in light, dark, sideways and with text at 200%, compared with the drawings. Screen reader labels for ticks, reactions and quotes.

**Then on a virtual phone, and between two virtual phones.** Ask the owner before.

**The owner, with both phones (about 15 minutes):**

1. Write in both directions. Each message should arrive within about 2 seconds.
2. Reply, react, and look at **Read by**.
3. Turn on airplane mode, write two messages, close the app. Open it, turn airplane mode off. Both should arrive once.
4. Delete a message for everyone. Both phones should show **Message deleted**.
5. Start a trek, and use **Hold to talk live** in the chat.
6. Search for a word.

## What the owner needs to do first

Nothing before the building starts. When the code is ready, run one new database file in Supabase. Claude gives the exact steps and then checks on the real server that it is active.

## Not in this feature

- Live talks and voice messages as bubbles in the chat: 0017. The microphone beside the field appears only then. **Missed talks** stay in the details until then.
- Photos and places, and the plus button beside the field: 0018.
- Notifications: 0019. **Until then messages arrive only while the app is open or a trek is recorded.** This is the largest difference from WhatsApp, and the owner should know it before approving.
- Editing a sent message, forwarding, "is typing", and chats between two people.

## Choices that need approval

1. **How long does the server keep a message for a phone that is offline?** Today it is 24 hours. Somebody who does not open the app for a weekend would lose messages for good. Recommended: 7 days for chat, still locked, and 24 hours for talks as now. The privacy policy changes with it.
2. **How long can a message be?** Recommended: 1,000 characters.
3. **What happens to a chat when you leave a squad or are removed?** Recommended: it is deleted from your phone. When you leave by yourself, the question before says so. The other way is to keep it for reading.
4. **Can people hide that they have read a message?** Recommended: no, as you chose ticks with names.
5. **Order of the parts.** Recommended: build text (0016) first and voice in the chat (0017) directly after it. The other way is to build both at once: later to try, but the chat then has voice from its first day.
6. **Push notifications earlier.** Recommended: directly after 0016 and before photos, because a chat without notifications feels broken. It needs a free Google Firebase project, which you create with exact steps.
