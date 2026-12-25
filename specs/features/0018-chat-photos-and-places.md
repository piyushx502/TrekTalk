# Spec: Photos and places in the squad chat

**Status:** approved by the owner on 2026-12-25, with boards S36 to S43 and all five recommendations. Built, tested on the PC, and tried on one virtual phone with the real server on 2026-12-25. Not tried on a real phone or between two phones yet, and `supabase/photos.sql` is not on the real server yet.

**Drawings:** the [Squad drawings](https://claude.ai/artifact/69viz5vpZpnjX184sx71Lp). **New:** S36 to S43. S30 to S32 (saving photos) were approved on 2026-12-24.

## What this feature is for

Show the squad what you see, and where to meet: "camp is here", "take the left path". So far the chat has only text and voice. It also makes sure that nobody loses photos without warning when they are deleted after 15 days.

## What the user sees

**The plus button (S36)** stands beside the field **Message**. It opens a sheet with three rows: **Camera**, **Photos** and **My place**.

**Sending photos (S37).** **Camera** opens the camera app of the phone. **Photos** opens Android's own photo chooser, with up to 5 photos. Both lead to a page that shows what will be sent. There you can add another photo from the gallery, take one out, and write words. Nothing is sent before you tap the send button. The arrow back and the cross send nothing.

**Photos in the chat (S38).** Each photo is a bubble of its own, with ticks, reactions and reply as for text. The words stand below the first photo. A photo that is not loaded yet shows a plain area with **Loading photo**, or **Load photo, 68 KB** if you have to tap.

**A photo in full (S39).** A tap opens it on a dark page. You can enlarge it with two fingers. Below are the words, how long it is still kept, **Save** and **Reply**. **Save** puts it into your gallery.

**Sending my place (S40).** A small map shows where you are now and how exact that is. You can add words, such as **Camp for tonight**. Then tap **Send my place**.

**A place in the chat (S36, S43)** is a bubble with a small map, a mark, and the words.

**A tap on a place (S41)** opens TrekTalk's own map, with the name of the sender, the time, and the distance and direction from you. **Open in another map app** hands the place to an app such as Google Maps.

**Loading photos (S42)** is a new row in **Profile**, under **The app**:

| Choice | What it does |
|---|---|
| **Wi-Fi and mobile data** (the setting at the start) | Photos load by themselves |
| **Only on Wi-Fi** | On mobile data you tap each photo |
| **Only after a tap** | Nothing loads by itself |

**Holding a photo or a place** offers the same as for text. **Copy** copies the words, and is missing if there are none. A photo also has **Save**.

**In the list of squads** the last message reads **Photo** or **Place**, or the words if there are any. **Search** finds the words of photos and places.

**Notifications** say **Photo from Ravi** or **Place from Ravi**. They never show the photo, the words or the place.

**A day before photos are deleted (S30, S31)** a notification says **4 photos are deleted tomorrow. Tap to save them.** It opens a sheet to save them all. It says **today** if they all go today, and **by tomorrow** if some go today and some tomorrow.

**Leaving or being removed (S32).** The app first offers to save the photos. The chat can be read until you choose, but its messages are still deleted after 15 days. After being removed you can save only photos that are on your phone already.

## The rules

**Photos**

1. A photo is made small before it is sent: about 70 KB, and never more than 90 KB. The longer side has at most 1,280 dots. The original on your phone is not changed.
2. The place, time, camera and all other hidden facts are removed from the photo before it is sent.
3. Up to 5 photos at once. Each is sent on its own, so the first can arrive while the last still waits.
4. The words have up to 1,000 characters, as for a text.
5. A photo taken with **Camera** from the chat is not put into your gallery by itself. **Save** does that.
6. Photos are locked on the phone like all messages. The server sees who sends, when, and how large it is, but not the photo.

**Loading**

7. SOS goes first, then text and places, then voice and photos. A photo never holds up an SOS, a text or a voice message.
8. Photos load one after another, the newest first.
9. The setting is only for photos. Text, voice, places and SOS always load.
10. The setting counts for this phone only. Nobody else sees it.
11. A photo that you have not loaded can be loaded until it is deleted. After that it is gone.

**Places**

12. A place is where you were when you sent it. It does not move along. The time always stands beside it.
13. The app takes a place that is at most 1 minute old. While it looks for one, it says **Looking for your place**.
14. A place is sent only if you tap **Send my place**. This works without a trek and does not start one.
15. Only when you tap **Open in another map app** does another app learn the place. The app says nothing to it about the sender or the squad.

**Saving**

16. Saved photos go into an album for each squad, named **TrekTalk** and the squad's name, for example **TrekTalk Sahyadri group**. If the squad gets a new name, later photos go into an album with the new name. Two squads with the same name share an album.
17. Saved photos belong to you. They stay when the chat is deleted, when you leave, and when you remove the app.
18. Saving a photo twice does not make a second copy, as long as the first is still in the gallery.
19. The notification comes about a day before, at most once a day for each squad, between 9:00 and 21:00. It counts only photos that you have not saved, and not your own photos that you chose from the gallery. It also counts photos that are not loaded yet. **Save** loads them first. One exception, approved on 2026-12-25: if the phone was off and the photos would be gone by about the next morning, it comes at night, without a sound.
20. It also comes for a muted squad, but without a sound.

**Deleting and space**

21. Photos and places are deleted after 15 days, on the server and on every phone, like all messages.
22. **Delete for everyone** removes a photo from the chats of all phones, within 24 hours after sending. It cannot take back what somebody has already saved.
23. Photos have their own space on the server, so they never use up the room for voice messages:

| At most | Photos |
|---|---|
| One person in an hour | 40 |
| One person in 15 days | 12 MB, about 120 photos |
| One squad in 15 days | 30 MB, about 300 photos |

24. The space for everybody together stays as it is, so SOS keeps its room. With photos it is full sooner if many squads use them a lot.
25. A place counts as a written message.

**SOS** stays reachable on every new page and in every new sheet.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal while sending | The photo or place stands in the chat with **Waiting for signal** and leaves by itself later, also after the app was closed |
| The app is closed while the photo is being chosen | Nothing is sent. What was sent already is kept |
| No signal while loading | The bubble says **Load photo**. The app tries again by itself if the setting allows it |
| The photo is no longer on the server | **This photo is no longer available** |
| The photo is damaged or in a form that the phone cannot read | It is not sent, and the app says which one. The others can still be sent |
| The hourly or 15-day limit is reached | The photo waits, and the app says that it goes out later. It tries again after 1, 5 and 15 minutes, then every hour, when the app is opened, and after **Try again**. Text, voice and SOS still work |
| The camera is not allowed, or there is no camera app | The app says so. **Photos** still works |
| The location is not allowed or is switched off | The app explains why it needs it and offers the way to the settings |
| No place is found within 30 seconds | The app says so and offers **Try again**. It never sends an old place as if it were new |
| The place is inexact | The app shows how inexact. You decide whether to send it |
| The map of that area is not on the phone and there is no signal | The mark, the distance and the direction are still shown |
| No other map app is on the phone | The button is not shown |
| The gallery has no room | The app says how many photos were saved. The rest can be saved later |
| Notifications are not allowed | The app says it in the chat instead: **4 photos are deleted tomorrow** |
| The phone is off for that day | The notification comes when it is on again, if there is still time. Otherwise the photos are gone |
| Someone has an older version | They see nothing of the photo or place, and nothing wrong. Their number of unread messages stays right |
| The new database file has not been run | Photos still work, but share the space of voice. Places work, and count as voice until then |

## How we will test it

**Claude, on the PC:**

- Two and three simulated phones: photos and places arrive once, also in the wrong order, twice, and after hours without signal.
- An SOS and a text leave at once while 5 photos wait, and while photos are loading.
- No hidden facts are left in a sent photo, and none is larger than 90 KB, also for very large, very long, turned and transparent pictures.
- The three choices for loading, also when the phone changes from Wi-Fi to mobile data.
- The limits, on a local database first: photos never use up the space of voice, and voice never that of photos.
- Photos disappear after 15 days on the server and on the phones. The notification comes at the right time, once, and with the right number.
- Leaving and being removed: nothing is deleted before the choice.
- A phone with the version before ignores photos and places.
- The update keeps chats, squads and treks.
- Pictures of all pages in light, dark, sideways and with text at 200%, compared with the drawings. Screen reader labels.

**Then on virtual phones.** Claude asks the owner before.

**The owner, with both phones (about 15 minutes):**

1. Send one photo with words from the camera. It should arrive within a few seconds.
2. Send 5 photos from the gallery.
3. Turn on airplane mode, send a photo, close the app. Open it and turn airplane mode off. The photo should arrive once.
4. Open a photo in full and save it. Look for the album in the gallery.
5. In **Profile**, choose **Only after a tap**. Send a photo from the other phone, and tap it.
6. Send your place, and open it on the other phone. Then try **Open in another map app**.
7. Leave a test squad that has photos, and save them.

## What the owner needs to do first

Nothing before the building starts. When the code is ready, run one new database file in Supabase. Claude gives the exact steps and then checks that it is active.

Pull request 17 (notifications) must be merged before this one, because this one builds on it.

## Not in this feature

- A place that moves along, as in WhatsApp. During a trek the squad map shows everybody.
- Sending a place other than your own by tapping on the map.
- Videos, files, drawing on photos, cutting them, and sending the original in full size.
- A page with all photos of a squad.

## Answered by the owner on 2026-12-25

1. Up to 5 photos at once, with words.
2. Camera and gallery.
3. A tap on a place opens our own map, with a button for another map app.
4. A place is only that moment.
5. Loading photos is a setting: by themselves, only on Wi-Fi, or only after a tap.
6. One album for each squad.
7. Photos have their own space on the server.

## Details approved by the owner on 2026-12-25

All five as written above.

1. **Wi-Fi and mobile data** is the setting at the start. Photos are small, and a photo that is loaded can still be seen without signal.
2. The words stand below the first of several photos, because that one arrives first.
3. A photo taken from the chat goes into the gallery only with **Save** (rule 5).
4. The notification before deleting comes only between 9:00 and 21:00, and without a sound for muted squads (rules 19 and 20).
5. The numbers for the space of photos (rule 23).
