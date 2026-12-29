# Spec: One trek for the squad

**Status:** approved by the owner on 2026-12-29, with drawings 1A and 6A. Built on 2026-12-30, and the automatic tests pass. Not yet tried on a phone. The database file `supabase/squad-treks.sql` and the new version of the notification program are not on the real server yet.

**Drawings:** private artifact "TrekTalk one trek for the squad", https://claude.ai/artifact/45PaNMYtmsUcfyyvzDQByq. The numbers in brackets below are its screens. 1B and 6B were not chosen.

**Changes when built:** the start of a trek and the map without a trek in [spec 0015](0015-squad-list.md), the lines about treks in [spec 0016](0016-squad-chat.md), the list of notifications in [spec 0019](0019-notifications.md), and the name of the squad on the Trek screen in [spec 0021](0021-trek-screen.md). It is wish 27 of [spec 0024](0024-the-28-wishes.md).

## What this feature is for

Today everybody starts a trek alone, and the app does not know which treks belong together. From now on one person starts, the others are asked, and the whole squad sees that a trek is running and who is on it.

## What the user sees

1. **Starting (1A).** After **Start trek**, the names of the squad stand below the chosen squad. Everybody has a tick, and a tap takes it away. The trek starts at once and waits for nobody.
2. **Being asked (2).** Whoever has a tick gets **Ravi starts a trek with Family. Are you coming?** with **Join** and **Not now**. The others get a silent line, **Ravi started a trek**.
3. **Joining (3).** **Join** opens TrekTalk and asks once more, because your position is shared from then on. **Join the trek** starts the recording on your own phone.
4. **On the trek (4, 5, 7).** The map shows **3 on the trek** below the name of the squad. A tap shows everybody with one of these: **On the trek**, **Finished**, **Not coming**, **No answer yet** or **Not asked**. **Change squad** is there too.
5. **In the chat (6A).** While a trek runs, a bar stays at the top with **Trek is running**, the names and **Join**. The lines between the messages stay, and **joined the trek** is new.
6. **In the list of squads (8).** The squad has the sign **Trek is running**.
7. **At home (10).** The Trek tab shows the people on the trek on the map, and a card with **Join**.
8. **Starting when a trek is running already (9).** The app says so, and the button is **Join the trek**. Nobody is asked again.
9. **No signal for long (11).** **No news since 14:20**, in amber.

## The rules

**Starting and joining**

1. Nobody can start a recording, or switch on the position, on the phone of somebody else.
2. Who has no tick, has not answered or tapped **Not now** can still join, as long as the trek runs.
3. While a trek of the squad runs, the app offers only to join it. **Only me** and other squads still work.
4. **Join** uses your Tracking mode. With **Ask every time**, the two modes stand in the same sheet.
5. If you record already, with **Only me** or another squad, the same recording goes on with this squad. The sheet says who gets your position from then on, and who no longer does.
6. If an interrupted trek is still open, the app first asks whether to continue or finish it.
7. Changing the squad during a trek shows the names with ticks too. For the old squad, you have then left the trek.

**When it runs and when it is over**

8. The trek runs as long as at least one person is on it. Each person finishes alone, also the one who started.
9. It is over only when everybody on it has finished. Without signal, the app never says that it is over.
10. After an hour without a sign from somebody, their row says **No news since**, with the time. If that is so for everybody, the bar and the sign say it too.
11. After 12 hours without a sign from anybody, a new trek can be started with this squad. The chat then keeps a line such as **No news from Ravi since 14:20**. If Ravi's phone comes back and still records, he is on the new trek too.
12. So that this time is right on every phone, a phone on a trek stores a small locked note on the server about every 30 minutes: **still on the trek**. **It has no position in it.** Positions are still not stored.

**Notifications**

13. The question has the sound of a message, never the alarm of an SOS. The line for the others is silent.
14. A muted squad gives neither. The bar in the chat is there all the same.
15. A question that arrives after more than an hour is silent. If the trek is over by then, none is shown.
16. The question goes away when you have answered it anywhere, or when the trek is over. Joining, answering and finishing give no notification.
17. If the phone cannot fetch who it is, it shows a silent **A trek starts in one of your squads**.
18. In one squad, at most one question in 10 minutes makes a sound.

**SOS**

19. Nothing about an SOS changes. During a trek with a squad, it goes to the whole squad, also to those at home and those who said **Not now**.
20. Everything about a trek waits behind an SOS, on the phone and on the server. No question, bar or sheet covers or moves the SOS button.
21. During your own SOS, you cannot join or change the squad, as today.

**Privacy**

22. The whole squad sees who was asked, the answers, who is on the trek and since when. It sees the positions on the map, as today.
23. All of this is locked on the phone. The server cannot read names, ticks, answers or positions.
24. New for the server: it can tell that a message is about a trek. New for Google: the kind **trek**.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal at the start | The recording starts at once. The others are asked when your phone is connected again |
| Two people start at the same moment, or without signal | Both recordings go on. As soon as the phones hear of each other it is one trek, started by the earlier one. Nobody has to do anything |
| The other phone is off or has no signal | The question comes when it is back. Rule 15 decides whether it makes a sound |
| Notifications do not arrive on a closed phone | The bar is in the chat and on the Trek tab as soon as TrekTalk is opened |
| You tapped **Not now** without signal | It is sent later. Until then, the others see **No answer yet** |
| You tapped **Join**, but the location is not allowed | The app asks for it first. No recording starts without it |
| A phone goes off during the trek | The others go on. The person stays on the list with **No news since** |
| Somebody forgets to finish | They stay on the trek. After 12 hours without a sign from anybody, a new trek can be started |
| Somebody leaves the squad or is removed | They disappear from the trek. Their own recording goes on, as today |
| Somebody is accepted while the trek runs | They see the trek within about 30 minutes and can join |
| The clock of a phone is wrong | Who started can be wrong. No recording is lost |
| Somebody has an older version | They start and finish as today, and the new phones count them in. They get no question and see no bar |
| The database file was not run yet | Everything works, except the notification |

**Known limits:** a notification to a closed phone can come late or never. The SOS test with a closed phone on 2026-12-28 failed, and the cause is still open. People at home see positions only while TrekTalk is open on their phone, as today.

## How we will test it

**Claude, on the PC:**

- Three simulated phones, with and without signal, in every order: start, join, **Not now**, finish. In the end all show the same.
- Two starts at once, a phone that comes back after 13 hours, a wrong clock, and restarts at every point.
- No recording ever starts without a tap on this phone.
- An SOS leaves as fast as before, also while many notes about a trek are waiting. It reaches those without a tick and those who said **Not now**.
- Older versions: they read the messages without an error, and new phones understand theirs.
- Nothing readable about the trek is in what is sent. What goes to Google is compared with an exact list.
- Notifications: with and without a tick, muted, late, answered, and the trek already over.
- The database file on a local database first.
- Pictures of all screens: light, dark, sideways, text at 200%, and the names read by a screen reader. SOS is at the same place in all of them.

**The owner, with both phones (about 20 minutes). Never call 112 as a test:**

1. Install the new version on both phones.
2. On phone A, start a trek with the squad and leave the tick. B should ask you. Tap **Join**, then **Join the trek**. Both should say **2 on the trek**.
3. Finish on A. B should go on, and its chat should still say **Trek is running**. Finish on B.
4. Start again on A and take away the tick for B. B should make no sound. Join from the chat.
5. Finish both. Start again on A and tap **Not now** on B. A should show **Not coming**.
6. Finish. Set both phones to flight mode and start a trek with the squad on each. Switch flight mode off. After a minute both should show one trek with 2 people.
7. Finish, then look at History on both phones. All treks should be there.

## What the owner needs to do first

Nothing before the building. When the code is ready, there is one new database file and a new version of the notification program in Supabase. Claude asks before either of them runs. Both phones should then be updated.

## What changes in the texts

The privacy policy, the privacy page in the app, the user guide, the phone tests and the glossary: rules 12 and 22 to 24. The answers and notes are deleted with the chat after 15 days.

## Not in this feature

- Asking somebody again, or asking more people after the start. They can join from the chat.
- One common route or common totals of the squad in History. Each person keeps their own trek.
- A trek that is planned for a later day.
- Showing the route of other people on the map.
- Storing the last position for people who open the app later.

## Different from the drawings

- (5) says **400 m away**, not "ahead", because the app does not know which way you are going.

## Notes for the builder

- **No number for a trek.** Each phone works out the state from what the people said: on the trek since, finished at, last sign. The trek is all people whose times overlap, and the starter is the first of them. Two starts then become one by themselves, and older versions fit in.
- Two new message types, both locked and in the lane of written messages: 18 for a start, with the sender numbers of those who have a tick, and 19 for joined, not coming, finished and still here. A note of type 19 carries who started and when, for people who were accepted later. Phones with an older version ignore unknown types. `ChatTrek` (14) is still sent for them, and a new phone shows only one line for both.
- A phone that was told of the trek without its start, for example somebody accepted later, does not know who was asked. It then shows **Not on the trek** and **Can still join** for the others.
- The server must count 18 and 19 as written and send a signal of the new kind `trek` only for 18. `push_queue.kind` has a check that must allow it. Older versions ignore an unknown kind. Without the file, the two types are stored as voice and wake nobody.
- The server cannot know who has a tick, so every phone of the squad that is not muted is woken, and each decides by itself what it shows.
- **Join** in the notification opens the sheet and never starts the recording by itself. **Not now** works without opening the app.
- All movement comes from `theme/Flow.kt` and `components/Flowing.kt` ([spec 0033](0033-one-kind-of-movement.md)). The bar in the chat may move the messages, but never the head with SOS.
