# TrekTalk privacy policy

> **Before publishing:** the owner fills in the two places in [brackets] and puts this text on a public web page.

**Last changed:** 30 December 2026
**Responsible:** [your name], [a contact email address for users]

TrekTalk records treks and lets a small group share positions, messages, voice and SOS alerts. It has no accounts, advertising or analytics. Data is not sold.

## What stays on your phone

Your treks with their totals and records, downloaded maps, emergency contacts, the app's settings and squad keys. Totals and records are worked out on your phone and sent to nobody. The chats of your squads are also on your phone, for 15 days after each message was sent. All of this is left out of Android's backup. Exported GPX files leave the phone only if you share them.

Photos that you save from a chat go into your phone's gallery. They stay there after the chat is deleted and after you uninstall the app. Other apps that may see your gallery can see them, and your phone may back them up.

## What your squad receives

- Your name, battery level and when you were last online. Every squad you are in gets these. If you change your name while you are in a squad, the others get the new one.
- Your position, while you record a trek or during your own SOS.
- What you say while you hold the talk button.
- Your picture, if you choose one. Every squad you are in gets it. The app first makes it small and removes hidden details.
- The photos you send in the chat of that squad. The app first makes them smaller and removes hidden details, such as the place and time where they were taken.
- Your place, if you tap **Send my place** in the chat, with how exact it is and the time. It is where you were at that moment and does not move along.
- What you write and record in the chat of that squad, your reactions, which messages you have read, and which of your messages you deleted for everyone.
- About a trek with this squad: that you started, joined or finished it, since when you are on it, whom you asked to come, and whether you answered **Not now**. Everybody in the squad sees this, also those who stay at home. While you are on the trek, your phone also tells them about every 30 minutes that it is still there. That note has no position in it. All this is deleted with the chat, after 15 days.

These are encrypted on your phone. Only members of your squad have the key. We and our service provider cannot read them.

## What your emergency contacts receive

You can save up to five. Each gets the same texts. If you choose one from your phone's contact list, the app sees only that person and asks for no access to your contacts.

Only during your own SOS, and only if you have saved a phone number. To each of them: a text that you need help, with your position if the phone knows it. If the first text had no position, a second one follows when it is found. When you tap "I am safe" and an earlier text was sent, one more says that the SOS is over.

If you allow it, the app sends these texts by itself. Otherwise it only prepares the first one, and you press send. They are ordinary SMS: your phone company and that of the other person carry them, can read them and may charge for them. Your phone also keeps them in its message app. The number and the texts never reach us or our service provider.

## What our service provider handles

Messages pass through Supabase. It can see:

- a random number that stands for your phone, and which squad that number is in,
- your internet address,
- when messages are sent, how large they are, and what kind of message it is, such as an SOS, a talk, a text, a voice message, a photo, a place, a reaction, a note that you have read something, or a note about a trek. For a trek, it can tell the start from the other notes. It cannot read who is asked, who comes or what somebody answered.

Everything in a chat, notes about a trek, talks and SOS alerts are stored encrypted for 15 days, so that phones without signal can fetch them later. They are deleted within an hour after that. If you delete a message for everyone, the app removes it from the chat on every phone, but its encrypted copy stays on the server until the 15 days are over. Ordinary positions are passed on and not stored. The name, colour and picture of a squad are stored encrypted until they are changed or the squad is deleted. The app also removes hidden details from the picture of a squad. Your own picture is stored encrypted for each of your squads until you change or remove it, leave the squad or are removed, or the squad is deleted. Your encrypted name, as it was when you created the squad or asked to join it, is kept while you are in the squad. Unanswered requests to join are deleted after about a day.

## Notifications while the app is closed

Our second service provider is Google, with Firebase Cloud Messaging. It is used only while you are in a squad and allow notifications. Google Analytics is not used.

**Google gets** the address it gave your phone, the time, and one of these kinds: SOS, news about an SOS, message, trek, request to join, or test. It never gets names, squads, positions, how many messages there are, or anything from a message, not even in encrypted form. Your phone then fetches the message from Supabase.

**Google can also see** your internet address and some facts about the phone and the app. From signals sent at the same moment it could guess which phones belong together. Google may process this anywhere in the world.

**Supabase stores** the address with your random number, the date, and which of your squads you muted, so that muted messages and treks do not wake your phone. Your squad is not told that you muted it.

**Deletion.** The address is deleted from Supabase when you leave your last squad, when you take the permission back and open the app, when Google says that it is no longer valid, or after 270 days without renewal. The app then also asks Google to delete it. Google may need up to 180 more days for that.

## Map

The map, previews on Profile and download size checks come from OpenFreeMap (openfreemap.org). Its server sees your internet address and which parts of the map your phone loads. Areas you have downloaded need no server. This is also so for the small map of a place in the chat.

If you tap **Open in another map app** on a place, that app learns the place, and its own privacy rules apply. TrekTalk tells it nothing about the sender or the squad.

## Permissions

| Permission | Used for |
|---|---|
| Location | Recording a trek, SOS, showing where you are on the map, sending your place in the chat when you ask for it, and showing how far away a place is that you open in the chat. That distance stays on your phone |
| Microphone | Only while you hold the talk button or record a voice message |
| Camera | Scanning an invite, and opening your phone's camera app when you take a photo for the chat |
| Start when the phone starts | Only to look on your phone whether photos are deleted soon. Android does not ask you about it |
| Notifications | The recording notice, SOS, messages, a trek that somebody starts, requests to join, and photos that are deleted soon. You can refuse them, and switch each kind off in Android's settings |
| Sending SMS | Only the texts to your emergency contacts during your own SOS, and the ones after it. The app cannot read your messages. You can refuse this and press send yourself |

## Deleting your data

- Leaving a squad deletes your name from it on the server, and the squad gets a new key that you do not have. Messages you already sent are deleted after 15 days, as described above. The app first offers to save the photos of the chat. After your choice, the chat is deleted from your phone. When the last person leaves, the squad and all its messages are deleted.
- To keep one person from filling the server, it notes how much each random number has stored in each squad on each day. This has no content. It is deleted after up to 16 days, also if the squad was deleted before.
- Nobody can take back a photo that somebody else has already saved, also not with "Delete for everyone".
- Uninstalling the app deletes everything on your phone, except photos you saved in your gallery. Leave your squads first. Then the address for notifications is deleted as well.
- The random number stays with our service provider, without a name. To have it deleted, or for other questions, write to the address above.

## Children

TrekTalk is not meant for children.

## Changes

If this policy changes, the new version appears on this page with a new date.
