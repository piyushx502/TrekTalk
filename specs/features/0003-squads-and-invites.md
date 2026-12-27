# Spec: Squads and invites

**Status:** approved by the owner on 2026-12-22, including all six choices at the end.

**Changed since:** [Spec 0015](0015-squad-list.md) allows any number of squads and gives them names and pictures. [Spec 0014](0014-several-squads-and-safe-sos.md) prepares several squads at once, gives the squad a new key when somebody leaves, and shows new members only what was stored after they joined. [Spec 0004](0004-join-approval.md) replaces rules 2 and 3. People with an invite must be accepted, and the invite no longer contains the squad key. All members are listed, however long ago they were last seen, so that people who are gone can be removed.

## What this feature is for

Two or more phones form a squad and stay connected over the internet. This is the base for voice (next) and for the squad map and SOS (after that). Neither is part of this feature.

## What the user sees

**Not in a squad.** The Squad tab asks for your name, then offers **Create squad** and **Join squad**.

**Creating.** The app shows a QR code for others to scan, and a **Share invite** button for people who are not nearby.

**Joining.** Scan the QR code, open an invite link, or paste an invite. The app asks for the camera only when you choose to scan.

**In a squad.** The tab shows:

- The connection: **Connected**, **Connecting** or **No connection**.
- Each member's name, battery and either **Online** or **Last seen 5 min ago**.
- **Invite** and **Leave squad**. Leaving asks for confirmation first.

## The rules

1. You can be in one squad at a time, with up to 12 phones.
2. Anyone in the squad can invite others. Nobody can remove another member.
3. An invite contains the squad's secret key. **Whoever has the invite can join and read the squad's messages.** The app says so before you share it.
4. Supabase never receives the squad key or anyone's name in readable form. It can see random ID numbers, internet addresses, and the time, type and size of messages.
5. The squad key is stored in locked form on the phone, using Android's own key storage.
6. There is no account, email or phone number. Each phone gets an anonymous ID.
7. The phone stays connected while TrekTalk is on screen or a trek is being recorded. While "I am safe" or an answer to an SOS still waits to be sent, it stays connected for up to 15 minutes more. Otherwise it disconnects to save battery.
8. While connected, a phone reports its name and battery every 30 seconds. A member who has not been heard from for 90 seconds is no longer shown as online. Since spec 0015 it is 5.5 minutes, because the phone of somebody with several squads reports only every 5 minutes to those that are not on the trek.
9. Positions are not shared yet. That comes with the squad map.
10. Leaving deletes the squad and its key from your phone and frees your place. When the last member leaves, the squad is deleted from Supabase too.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal | Shows **No connection** and keeps retrying, waiting a little longer each time, up to 16 seconds. Recording a trek is not affected |
| Signal returns | Reconnects by itself and collects missed messages. None is handled twice |
| The QR code or link is not a TrekTalk invite | Says so. Nothing changes |
| The squad is full, or no longer exists | Says which |
| You open an invite while already in a squad | Asks whether to leave the current squad first |
| The camera is refused | You can still paste an invite |
| You leave without signal | The phone forgets the squad at once, and frees its place on Supabase when signal returns |
| The app is uninstalled | The squad is lost on that phone. It can join again with an invite, but uses another of the 12 places |
| An invite reaches the wrong person | Create a new squad and invite people again, but not through the old squad |
| Too many new phones sign in from one network | Supabase allows 30 new sign-ins an hour from one internet address, and mobile networks can share addresses. The app asks you to try again later |
| Supabase is paused or down | Shows **No connection**. Free projects pause after a week without use, so open the app the day before a trek |

## How we will test it

**Claude, on the PC:**

- Invites survive being made and read back; damaged or foreign ones are refused.
- Reconnecting, missed messages and duplicates, using a pretend connection that drops at bad moments.
- Against the real Supabase project, with throwaway squads: a non-member cannot read, send or list anything; a wrong secret is refused; the 13th phone is refused; a member who leaves can no longer connect.
- The squad key and names never appear in what is sent, or in the phone's log.
- Saved treks survive the update.

**The owner, with both phones (about 15 minutes):**

1. Put one phone on Wi-Fi and the other on mobile data.
2. Create a squad on one and join by QR code on the other. Each should show the other as online.
3. Leave the squad on the second phone, then join again with a shared invite.
4. Turn on airplane mode on one phone for 2 minutes. The other should stop showing it as online. Turn it off, and both should be online again without doing anything.
5. Close and reopen the app on both. The squad should still be there.

## What the owner needs to do first

After approval, Claude will give exact steps for each screen:

1. Create a free Supabase account and a project in the Mumbai region.
2. Change two settings: allow anonymous sign-ins, and turn off public access to Realtime.
3. Paste in one prepared block of database commands and run it.
4. Copy two values into the file `local.properties` on this PC. Do not paste them into the chat.

## Not in this feature

Voice, positions on the map, SOS, removing members, being in several squads at once, and getting notifications while the app is closed.

## Choices approved with this spec

These were not in the plan:

1. **One squad at a time.** It keeps the screens simple and saves battery and Supabase messages.
2. **Pasting an invite.** `trektalk://` links often cannot be tapped in chat apps, so a shared invite also needs to work by copy and paste. Links that always open the app would need a website.
3. **When the phone is connected** (rule 7).
4. **The 30-second reports start now** (rule 8). The plan had them in the squad map step, but "Online" cannot work without them.
5. **A database command for leaving,** which the plan's database setup lacks. It also deletes empty squads.
6. **ZXing for scanning QR codes.** It is a free, open-source library that works inside the app, without Google services.

## Checked on 2026-12-22

- Supabase's free plan allows 100 messages a second, 200 connections and 2 million messages a month, as the plan says.
- The current stable Supabase library for Android is 3.9.0, matching the versions chosen for this project.
- Supabase can now replay missed messages by itself, for up to 72 hours. The Android library we use, 3.9.0, does not support that, so we keep the plan's own table of missed messages.
