# Spec: Notifications while the app is closed

**Status:** approved by the owner on 2026-12-24 with all five recommendations. The app part was built on 2026-12-24. Its automatic tests pass with a stand-in for Google. Not yet tried with Google's real service, on a virtual phone or on real phones.

**Changed on 2026-12-30** by [spec 0034](0034-one-trek-for-the-squad.md): a new notification when a trek starts, and the kind `trek` for Google.

**Changes when built:** the important limit in [spec 0006](0006-squad-map-and-sos.md) and [spec 0014](0014-several-squads-and-safe-sos.md) (a closed app gets no SOS), and rule 6 of [spec 0015](0015-squad-list.md) (nobody is told about mute).

## What this feature is for

Today a phone gets an SOS or a message only while TrekTalk is on the screen or records a trek. From now on Google's notification service (Firebase Cloud Messaging) wakes the phone. Google only says "look now". The phone then fetches the locked message from our own server, as before.

**This makes it more likely that an SOS is noticed. It can never make it certain,** and no text in the app may say so.

## What the user sees

**Once, in calm times.** After you create or join your first squad, the app explains: **Get an SOS and messages while TrekTalk is closed. Google delivers the signal, but cannot see who writes or what.** Then Android asks for the permission. Whoever is in a squad already sees this after the update. The question never comes during an SOS.

| What happened | Notification | A tap opens |
|---|---|---|
| SOS | **Ravi needs help**, below it **Family · tap to see where**. Loud alarm and vibration, also on silent | The SOS with the map |
| The SOS is over | **Ravi is safe. The SOS is over**, in place of the one above, without the alarm | The SOS |
| Somebody saw your SOS | **Ravi has seen your SOS** | Your SOS screen |
| Text | **Family**, below it **New message from Ravi** | That chat, at the first unread message |
| Voice message | **Family**, below it **Voice message from Ravi** | That chat |
| Several messages | One for each squad: **5 new messages from Ravi and Meera** | That chat |
| Somebody wants to join (creator and admins only) | **Family**, below it **Meera wants to join** | The squad's details, with **Accept** and **Decline** |

**Never in a notification:** the words of a message, a position, a phone number.

**On the lock screen** the same is shown. If you have told Android to hide private content, a message says only **New message**. An SOS always shows the name and the squad, because somebody else may pick up your phone.

**If the phone cannot fetch or open it in time,** it says what it knows:

- **SOS in one of your squads. Open TrekTalk now.** With the full alarm. It is replaced by the one with the name as soon as the phone has it.
- **New message in one of your squads**
- **Somebody wants to join one of your squads**
- **There is news about your SOS. Open TrekTalk.** Never "has seen it", because the phone does not know that yet.

**Trek check** gets the line **SOS while TrekTalk is closed**. It says **Ready**, or what is missing and how to fix it.

## The rules

**SOS**

1. The alarm starts at once with the general text. It never waits for the name.
2. On a closed phone it rings until you tap **I have seen this**, for up to about 3 minutes. While the SOS goes on, it rings again every 5 minutes in the first half hour, and then every half hour. It stops for everyone who has seen it.
3. Each SOS gives one alarm, also if you share several squads with the person, if the signal comes twice, or if the app is connected too.
4. An SOS that is more than 10 minutes old when it arrives is shown as **old SOS**, without the alarm. This is as today.
5. Mute never stops an SOS.
6. **Sent** and **Seen by** on the sender's screen keep their meaning. The app never shows that somebody "was alerted", because nobody can know that.

**Messages**

7. Notifications come for text, voice messages and requests to join. None come for reactions, read notes, deletions, live talks, or somebody joining or leaving.
8. A muted squad gives no notification for messages. Requests to join still do.
9. Messages within 10 seconds count as one notification. A squad makes a sound at most once a minute.
10. While a chat is open on the screen, its messages give no notification. Elsewhere in the app they are quiet. An SOS shows as today.
11. A notification goes away when its messages are read or deleted, the request is answered, or you leave the squad.
12. SOS, messages and requests are three kinds in Android's settings, so you can silence messages and keep SOS.

**Privacy**

13. Nothing locked is sent through Google, and neither are names, the squad, or how many messages there are.
14. The app contacts Firebase only when you are in a squad and allow notifications. Google Analytics is not used.
15. Each phone has one address for notifications. Our server stores it with the random user number and the date. No other phone can read it, and each phone can only set or delete its own.
16. The phone renews its address when the app starts and about once a week. The server deletes it when you leave your last squad, when you take the permission back and open the app, when Google says that it is dead, or after 270 days without renewal. If a phone has to sign in again as a new user, the address moves along. The app has no other way of signing out.
17. Who gets a signal is decided at that moment from the list of members. Somebody who left or was removed gets none.

**The server**

18. The message is stored first. Everything about notifications happens afterwards, on its own. If it is slow, wrong or switched off, SOS and messages are stored as fast as before.
19. If Google does not answer, the server tries again: an SOS for up to 1 hour, the rest for up to 1 day. A signal that is out of date is not sent.
20. The sender's phone gets no signal for its own message.

## What Google and our server can learn

Two ways were compared:

| | **"Look now"** (recommended) | The locked message inside |
|---|---|---|
| Google gets | The phone's address, the time, and one of the kinds: SOS, message, request | The same, and the locked message with its size |
| Can Google read it? | There is nothing to read | No, but it could keep it |
| Name without a further connection | No. The general text comes first | Yes, for SOS and text. A voice message is too large (limit 4,096 bytes) |
| Works with a weak signal | The alarm yes, the name a moment later | A little better |

- **Google** also sees the internet address and some facts about the phone and the app. From signals sent at the same moment it could guess which phones belong together. It may process this outside India.
- **Our server** already knows who is in which squad, and when an SOS or message is stored. New are the address and, with choice 2, which squads you muted.

## When things go wrong

| What happens | What the app does |
|---|---|
| The permission is refused | Works as today: SOS and messages only while the app is open or a trek is recorded. Trek check says **You will not notice an SOS while TrekTalk is closed**, with a button to Android's settings |
| Only the SOS kind is switched off in Android | Trek check says so |
| The phone has no Google services | **This phone cannot get an SOS while TrekTalk is closed. Keep it open or record a trek.** Everything else works |
| No signal, or switched off | The signal waits at Google for up to 1 day and comes later. Rule 4 decides whether it rings. Messages are in the chat as always |
| The phone lies still for long | An SOS and messages are sent with high priority and should wake it. Google may slow this down for apps that often show nothing, so every signal to a closed app shows something |
| Battery saver, or a phone maker that stops apps (Xiaomi, Samsung and others) | Signals can come late or never. Trek check asks for **No restrictions**, and on Xiaomi also for **Autostart** |
| You stopped the app with **Force stop** | Nothing arrives until you open TrekTalk again. The user guide says so |
| The phone was restarted and not yet unlocked | Nothing arrives until it is unlocked |
| Do Not Disturb | It can hold back even an SOS, depending on its settings |
| Google or our notification part is down | Phones that are connected still get everything. The others see it when they open the app |
| Our server is down or paused | As today, nothing is delivered. The sender sees **NOT SENT, still trying** |
| The other phone has an older version | It gets no notifications. Its squad is not told |

**For the user guide:** *An SOS can fail to arrive. Record a trek together, agree on times to check in, and call 112 when in danger.*

## How we will test it

**Claude, on the PC,** with a stand-in for Google:

- An SOS and 100 messages are stored as fast as before while Google is slow, refuses, or is missing.
- One alarm for each SOS: signal twice, app connected, two shared squads, app closed at any moment. The repeats follow rule 2 and stop after **I have seen this** and **I am safe**.
- With two SOS at the same time, neither hides or ends the other.
- The general alarm comes when the phone cannot fetch, has no key yet, or takes too long.
- What is sent to Google is compared with an exact list. Anything else fails the test.
- Muted squads, people who left, the sender and dead addresses get nothing. An SOS reaches muted squads.
- Nobody can read or change another person's address.
- The app still builds and works without the Firebase file.
- The database file on a local database first. Pictures of all texts, also at 200% and with private content hidden.

**Then on a virtual phone with Google services,** also in deep sleep. Ask the owner before.

**The owner, with both phones (about 30 minutes). Make a new squad with only your two phones, and never call 112:**

1. Close TrekTalk on phone B, lock it and set it to silent. Send an SOS from phone A in the test squad. B should ring. Tap **I have seen this**, and A should show it. Tap **I am safe** on A.
2. Repeat it after B has lain still for an hour, and in the morning after a night. Note how long it takes.
3. Swap the phones and repeat, because Xiaomi and Samsung differ.
4. Send a text and a voice message. The name and squad should appear, but not the words. A tap should open the chat, and the notification should be gone after reading.
5. Mute the squad. A text should be silent, an SOS should ring.
6. Put B in flight mode, send an SOS from A, and turn flight mode off after 2 minutes. B should ring once.
7. Ask to join the test squad again. The creator should be told.
8. Refuse the permission and look at Trek check.

## What the owner needs to do first

1. **Now:** part A of [firebase-setup.md](../../docs/firebase-setup.md), about 10 minutes.
2. **When Claude says that the server part is ready:** run a database file, paste the notification program into Supabase, and do part B. Claude gives the exact steps and then checks that it is active.
3. **Before the next version on GitHub:** store the Firebase file there as a secret. Claude gives the steps.

**Costs:** Firebase charges nothing for notifications. Supabase includes 500,000 starts of such a program each month, about 16,000 a day, and one start serves a whole squad.

## What changes in the texts

- **Privacy policy:** Google as a second service provider; what it gets (see above); that it may process it anywhere in the world; when the address is deleted, with up to 180 more days at Google; mute, with choice 2. The line about notifications in the table of permissions.
- **Privacy page in the app:** a new part **Google's notification service**, and the address and mute under **What it can see**. "No advertising" and "No tracking" stay true.
- **Google Play, data safety:** add **Device or other IDs**, collected, for app functionality. Optional, because notifications can be refused. Google acts as our service provider, so this should not count as sharing. The owner checks this against Google's page.
- **Also:** user guide, phone tests, the notes on security and on the server, and a decision record about Firebase.

## Not in this feature

- A full-screen alarm like an alarm clock (choice 3), and answering from the notification.
- A notification when you were accepted into a squad, and mute for a set time.
- Phones without Google services through another service.
- The notification before photos are deleted. It comes with 0018 and needs no server.

## Notes for the builder

- **The way to send is changing.** Android's pages call the released way (high priority data messages in the HTTP v1 API) outdated and recommend `RemoteNotification`. On 2026-12-24 that was still a preview, with an early-access library. It fits well: Google shows the general text itself if the app does not answer within 20 seconds. Build on the released way, keep sending and receiving each in one place, and check again before starting.
- Addresses are now Firebase installation IDs. `getToken` and `onNewToken` are outdated since version 25.1.0.
- **Server:** a trigger on `squad_messages` and `squad_requests` writes a line into a queue and starts the Edge Function through `pg_net`, which works after the storing is finished. Every error in it is caught. The standard webhook of Supabase is not used: it has no documented repeats and would pass on the whole message. A job each minute starts the function only if lines are left.
- The function accepts only calls with its own random secret, not the project's secret key, because `pg_net` keeps headers readable in its queue.
- The server sees types 5 to 7 but not which SOS is meant. If two SOS run in one squad, an answer must not stop any repeats. Do not let signals for SOS replace each other at Google. Those for messages may.
- The existing notification channel `sos` is silent and cannot be changed. The closed app needs a new one with its own alarm sound, so that it rings even if the app is stopped. The siren runs in a `shortService`, only if the message still has high priority. The location service must not be started this way.
- Without `google-services.json` the build must work, because GitHub's checks and other copies of the project do not have it.

## Added while building

- **There is news about an SOS. Open TrekTalk.** The server sends the same signal when somebody answers your SOS and when somebody else is safe. A phone without an SOS of its own shows this text if it cannot fetch what happened.
- Android's settings show SOS twice: **SOS from your squad**, which is silent because the app plays the siren, and **SOS when the phone itself plays the alarm**. The first cannot be changed any more. Trek check warns if either is off.
- If the phone knows an SOS that you have seen or that is over, a further signal could be about that one. Then it asks the server first, for up to 4 seconds. If it gets no answer, it rings with the general text, because it can be a new SOS.
- The general text for messages, requests and news appears after 4 seconds.
- A squad has one notification that changes with each new message, so nothing waits for 10 seconds (rule 9). The sound still comes at most once a minute.
- **Not now** puts the question off. Trek check offers it again.
- More states in Trek check: built without the Firebase file, the server part is missing, and not signed up yet.
- The test alarm rings for 15 seconds.

## Choices approved with this spec

The recommendation counts in each of them.

1. **What goes through Google?** Recommended: only "look now" with the kind. The kind is needed so that an SOS rings even if the phone cannot fetch it.
2. **May our server know which squads you muted?** Until now only your phone knows. Recommended: yes. Otherwise muted messages still wake the phone and show nothing, and Google may then slow down all signals, also an SOS. Your squad is still not told.
3. **How does an SOS appear on a closed phone?** Recommended: as a loud notification at the top of the screen. Filling the whole screen needs a permission that Google Play gives by itself only to alarm clocks and calling apps; everybody else must allow it in the settings. It can be added later.
4. **No notification for missed live talks?** Recommended: none. A trek can have hundreds of them, and they wait in the chat as **New**.
5. **A button "Send a test alarm to this phone" in Trek check?** It goes the whole way through Google, only to your own phone, and says **TEST**. Recommended: yes. It is the only way to see before a trek whether this phone really rings.
