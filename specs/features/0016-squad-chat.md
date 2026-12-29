# Spec: Squad chat with text and voice

**Status:** approved by the owner on 2026-12-24, with boards S27 and S30 to S32. The owner chose S33, the mountain view, for the invite code. Built on 2026-12-24 on the branch `squad-messages`; automatic tests pass, and it was tried on one virtual phone. Not yet tested on real phones or between two phones. `supabase/chat.sql` is active on the real project.

**Changed on 2026-12-30** by [spec 0034](0034-one-trek-for-the-squad.md): a bar at the top while a trek runs, and more lines about a trek between the messages.

**Drawings:** the [Squad drawings](https://claude.ai/artifact/69viz5vpZpnjX184sx71Lp). S2 to S7, S13 and S15 are approved. **New:** S27 the list (replaces S1 and S14), S28 and S29 the invite code (choose one), S30 to S32 saving photos. Notes for the builder are in the [handover](../../docs/handover-squad-chat.md).

## What this feature is for

After spec 0015 you can see your squads, but a tap on one opens only its details. There is no place to write or read a message. This part adds it: a chat for each squad, as people know it from WhatsApp, in the look of the new History. Text and voice are built together, so this part also holds what was planned as 0017.

The owner said that the Squad screen does not feel like a chat with a list of groups. This part changes that too.

## What the user sees

**The list (S27).** The large cards become flat rows, as in WhatsApp: picture, name, last message, time, and the number of unread messages. At least six fit on a screen. The squad of the running trek is at the top, tinted and marked **On trek**. Below the title is **Search in chats**.

- **The plus button** moves to the bottom right, above the tabs.
- **The emergency contact** leaves the Squad tab. It stays in **Profile**, under Safety. If none is set, a trek with **Only me** still asks for it.
- **Holding a row** offers **Keep at the top** and **Mute**. Both stay in the details too.
- The line about who sees your position moves into the squad's details.

**The invite code (S33).** Its squares form a view: sky, sun, far and near hills. It is dark on light, also in dark mode, and larger than before. It must scan as well as the plain one.

**Opening a chat (S2).** A tap on a row opens the chat. The row grows into the page, as in History. At the top are an arrow back, the squad's name with **4 of 6 online**, and the SOS button. A tap on the name opens the details sheet from spec 0015. The tabs at the bottom are hidden inside a chat. During a trek with this squad, **Hold to talk live** stands at the bottom instead.

**The messages.** Your own are mint and on the right. Others are white and on the left, with the sender's letter and name. Several messages in a row from one person show the name once. Days are separated by **Today**, **Yesterday** or the date. Faint hills lie behind the messages.

**Writing (S4).** The field **Message** grows up to five lines. The send button appears once there is text. If you leave the chat, the unsent text is still there when you come back.

**Voice messages (S5).** The microphone stands beside the field and turns into the send button once there is text. Hold it to record and let go to send. Slide left to cancel, or up to keep recording without holding. Then there are buttons to stop, delete and send. The limit is 1 minute.

**Voice in the chat (S2).** Voice messages and live talks are both bubbles with a play button, their real sound wave and their length. A live talk says **Live talk**. One that you have not heard has a dot and the word **New**. **Missed talks** disappears from the details, because the talks are now in the chat.

**Lines in the middle** tell what happened: somebody joined or left, a trek started or ended. The first line of each chat says **Messages are deleted after 15 days**.

**Holding a message (S6).** The page darkens and offers six reactions: thumb, heart, smile, sun, flag and warning sign. Below them are **Reply**, **Copy**, **Read by 4 of 5** (only for your own), **Delete for me** and **Delete for everyone** (only for your own).

- A voice message has no **Copy**.
- **Reply** shows the quoted message above the field, with a cross to cancel. A tap on a quote in the chat jumps to the original.
- A tap on a reaction under a message shows who gave it. Your own is removed by choosing it again.

**Ticks.** A line with a warning sign says **Waiting for signal** until the message has left the phone. One tick means that it is stored on the server. Two ticks mean that at least one person has read it. **Read by** opens a sheet with who has and who has not (S7).

**Unread.** The chat opens at the first unread message, under a line **3 new messages**. While you read older ones, a round button with a number leads back down.

**Search (S13).** Finds words in all your chats on this phone, without a signal. A tap on a result opens the chat at that message.

**An empty chat** says **Say hello to your squad** and, if you are alone in it, offers the invite.

## The rules

**Messages**

1. A message has 1 to 1,000 characters. Spaces and empty lines at both ends are removed. A counter appears for the last 100.
2. Everyone in the squad can write, react and read. Chat and voice messages need no trek. Live talk does, for everyone: the exception for people with one squad (spec 0015, rule 16) ends.
3. Everything in a chat is locked on the phone: text, voice, reply, reaction, who has read, and deleting. The server sees who sends, when, and how large it is.
4. Each message appears once, also if it arrives twice. The order follows the time of writing, and for the same second the order of sending.
5. New members see only messages from after they joined.
6. **Every message is deleted 15 days after it was sent, for the whole squad:** on the server and on every phone. This also counts for voice, and for photos once they exist. It replaces the earlier decision that chats stay until you delete them. Export and backup are not part of this.

**Reactions, reading and deleting**

7. Each person has at most one reaction on a message. A new one replaces it.
8. A message counts as read when it was visible on the screen with the chat open, not when it arrived.
9. To save the free limit, the phone tells the others what you have read at most every 10 seconds, as "everything up to here". In a very lively chat it does so every minute or every 5 minutes, so that these notes never use up the allowance for what you write.
10. **Delete for everyone** works for 24 hours, only for your own messages. **Message deleted** stays in its place on every phone. A phone without signal shows the message until it is connected again.
11. **Delete for me** removes it only from this phone, and it never comes back.
12. A phone accepts a deletion only if it comes from the sender of the message.

**Safety and limits**

13. SOS always goes first. No chat message may delay an SOS or use up its allowance.
14. Chat does not use up the allowance for talk, and talk not the one for chat. Each person can store 200 written messages an hour, counting reactions, deletions and read notes.
15. The SOS button is reachable in the chat, with the keyboard open, in search, and in every sheet.
16. A voice message never plays by itself. A live talk plays aloud as now. Recording works only while the app is on the screen, and stops when an SOS starts. What was recorded is kept, not sent.
17. Text never waits behind a voice message. Each person can store 60 voice messages and talks an hour.
18. Mute (spec 0015) also hides the number of unread messages. The last message still shows.
19. Position, live talk and SOS keep working as they do now.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal while sending | The message stands in the chat with **Waiting for signal** and leaves by itself later, also after the app was closed |
| You delete a message that is still waiting | It is taken back and never sent |
| The server refuses a message for good | **Not sent**, with **Try again** and **Delete** |
| You send more than the allowance | The message waits, and the app says that it goes out later |
| You were offline for more than 15 days | A line in the chat says that older messages are gone. The app must never hide this |
| A reply to a message that this phone does not have | The quote says **Message not available** |
| A reaction, a read note or a deletion arrives before its message | It is kept and applied when the message comes |
| Somebody left the squad | Their messages stay, with their name |
| You leave the squad | The question before says that the chat is deleted from your phone. Once there are photos, it offers to save them first |
| You are removed | The chat is deleted from your phone and a message says so. Once there are photos, a sheet offers to save them first (S32). The chat can be read until you choose |
| The microphone is not allowed | The app explains why it needs it. Writing works |
| A call comes in while recording | The recording stops and is kept, so you can send or delete it |
| Recording is shorter than half a second | Nothing is sent. The app says **Hold to record** |
| The sound of a voice message is missing or damaged | The app says so. There is no **Try again**, because the sound arrives together with its message |
| Someone has version 0.8.0 or older | They see no chat and get no voice messages. Live talk, position and SOS work as before with a good signal. **With a weak signal such a phone can fail to connect,** because it loads all voice messages first. So everyone should update before the chat is used. The chat does not say who that is |
| Two people have the same name | The letter tile and colour differ by person, not by name |
| The phone's clock is wrong | A time in the future counts as the time of arrival |
| The database file has not been run | Chat still works within the old limits: 24 hours, and the allowance shared with talk. The app says so |

## How we will test it

**Claude, on the PC:**

- Two and three simulated phones: text, reply, reaction, read notes and deletion arrive, also in the wrong order, twice, and after hours without signal.
- An SOS leaves at once while 100 chat messages wait.
- Messages disappear after 15 days on the server and on both phones, also if a phone's clock is wrong, and none comes back.
- A voice message of 1 minute arrives whole, also after hours without signal, and holds up no text and no SOS.
- Somebody is removed while offline: their chat goes away when they connect.
- The styled invite code is read at several sizes, dimmed, slanted, and in light and dark. Codes of older versions still work.
- Closing the app at any moment loses no message and doubles none.
- Somebody leaves twice while a phone is offline: that phone can still read everything sent before and between (see the handover, trap 1).
- A deletion sent by someone else is ignored.
- 10,000 messages in a chat scroll smoothly, and search answers within half a second.
- The text never appears in readable form in what is sent, or in the log.
- The database file, first on a local database only.
- The update keeps squads, treks and the names from 0015.
- Pictures of all screens in light, dark, sideways and with text at 200%, compared with the drawings. Screen reader labels for ticks, reactions and quotes.

**Then on a virtual phone, and between two virtual phones.** Ask the owner before.

**The owner, with both phones (about 20 minutes):**

1. Write in both directions. Each message should arrive within about 2 seconds.
2. Reply, react, and look at **Read by**.
3. Turn on airplane mode, write two messages, close the app. Open it, turn airplane mode off. Both should arrive once.
4. Delete a message for everyone. Both phones should show **Message deleted**.
5. Send a voice message of a few seconds. Cancel one by sliding left.
6. Start a trek, and use **Hold to talk live** in the chat.
7. Search for a word.
8. Scan the new invite code with the other phone, also in the sun.

## What the owner needs to do first

Nothing before the building starts. When the code is ready, run one new database file in Supabase. Claude gives the exact steps and then checks on the real server that it is active.

## Not in this feature

- Photos and places, and the plus button beside the field: 0018. **The notification a day before photos are deleted (S30, S31) and saving them when you leave (S32) come with it,** because there are no photos in the chat before. The phone makes this notification itself, so it needs no server.
- Notifications: 0019. **Until then messages arrive only while the app is open or a trek is recorded.** This is the largest difference from WhatsApp, and the owner should know it before approving.
- Ideas from WhatsApp for later: a pinned message for the meeting point, playing at 1.5 and 2 times the speed, and mute for a set time.
- Editing a sent message, forwarding, "is typing", and chats between two people.

## Answered by the owner on 2026-12-24

1. Messages are kept 15 days, for the whole squad. This also counts on the phones.
2. 1,000 characters.
3. The chat goes away when you leave or are removed, with an offer to save the photos.
4. Nobody can hide that they have read a message.
5. Text and voice are built together, by several agents.
6. The order after this: notifications (0019), then photos and places (0018).

## How the work is split

One agent each, on its own branch: the database file and the keys for phones that were offline (trap 1); storage and sending; the list and the invite code; the chat screen; voice. Storage and sending come first, because the screens need them. A last agent only checks the work of the others.
