# Phone tests for the owner

These tests need real phones. **Never call 112 as a test**, and never uninstall TrekTalk: that deletes the treks.

## Preparation

1. In Supabase, open **SQL Editor** and **New query**, paste all of `supabase/storage-limits.sql`, and choose **Run**. It should say **Success**. It deletes nothing.
2. Connect both phones by USB and tell Claude. Claude installs the new version over the old one, so the treks stay.
3. On both phones, open **Trek check** and fix everything it lists at the top.

## The database file for the chat

Before anybody uses the chat, install the new version on **every** phone of your squads. The file below can be run before or after that. A phone with 0.8.0 or older loads all voice messages before it counts as connected, and with a weak signal it may then not connect at all.

Do this once, when Claude says that the chat is ready. It takes about 5 minutes. It deletes nothing, and phones with an older version keep working with a good signal.

1. Open [supabase.com/dashboard](https://supabase.com/dashboard) and choose the TrekTalk project.
2. On the left, choose **SQL Editor**, then **New query**.
3. Open the file `supabase/chat.sql` in the project folder with Notepad. Press Ctrl+A, then Ctrl+C.
4. Click into the empty query in Supabase and press Ctrl+V. Nothing in it may be marked, because then only the marked part runs. Choose **Run**.
5. If Supabase warns about the query and asks whether to run it, confirm. The file replaces an old limit, and that looks like deleting.
6. It should say **Success**. If there is a red text instead, nothing was changed:
   - **Run indexes-and-checks.sql first:** do steps 2 to 5 with `supabase/indexes-and-checks.sql`, then again with `supabase/chat.sql`.
   - **This file was run before:** that is fine. Go on with step 7.
   - Anything else: copy the text and send it to Claude.
7. Now check it. Choose **New query** again, paste the text below, and choose **Run**. It only reads.

```sql
select checked, case when ok then 'yes' else 'NO' end as active
from (values
  ('Messages stay 15 days', (
    select count(*) = 1 and bool_and(active and command like '%15 days%')
    from cron.job where command like '%public.squad_messages%'
  )),
  ('Older keys are deleted after 15 days', (
    select count(*) = 1 and bool_and(active and command like '%15 days%')
    from cron.job where command like '%public.squad_old_keys%'
  )),
  ('Voice messages of 1 minute fit', (
    select count(*) = 1 and bool_and(pg_get_constraintdef(oid) like '%200000%')
    from pg_constraint
    where conrelid = 'public.squad_messages'::regclass and contype = 'c' and pg_get_constraintdef(oid) like '%payload%'
  )),
  ('Chat, voice and SOS are counted apart', (
    select count(*) = 1 from pg_trigger t join pg_proc p on p.oid = t.tgfoid
    where t.tgrelid = 'public.squad_messages'::regclass and t.tgname = 'limit_messages' and t.tgenabled = 'O'
      and p.prosrc like '%is_written%'
  )),
  ('Chat and voice cannot fill the database', (
    select count(*) = 1 from pg_proc
    where oid = to_regprocedure('public.limit_messages()') and prosrc like '%300000000%' and prosrc like '%350000000%'
      and to_regclass('public.stored_sizes') is not null
  )),
  ('Old sizes are deleted', (
    select count(*) = 1 and bool_and(active) from cron.job where command like '%public.stored_sizes%'
  )),
  ('Nobody can reach the sizes directly', (
    select count(*) = 1 and bool_and(relrowsecurity
      and not has_table_privilege('anon', oid, 'select, insert, update, delete')
      and not has_table_privilege('authenticated', oid, 'select, insert, update, delete'))
    from pg_class where oid = to_regclass('public.stored_sizes')
  )),
  ('Older keys are kept', (
    select count(*) = 1 from pg_trigger
    where tgrelid = 'public.squads'::regclass and tgname = 'keep_old_keys' and tgenabled = 'O'
  )),
  ('Phones receive their older keys', (
    select count(*) = 1 from pg_proc
    where oid = to_regprocedure('public.squad_state(uuid)') and prosrc like '%squad_old_keys%'
  )),
  ('Nobody can read the older keys directly', (
    select count(*) = 1 and bool_and(relrowsecurity
      and not has_table_privilege('anon', oid, 'select, insert, update, delete')
      and not has_table_privilege('authenticated', oid, 'select, insert, update, delete'))
    from pg_class where oid = to_regclass('public.squad_old_keys')
  )),
  ('New members see only newer messages', (
    select count(*) = 1 and bool_and(qual like '%joined_at%')
    from pg_policies where schemaname = 'public' and tablename = 'squad_messages' and cmd = 'SELECT'
  ))
) as checks (checked, ok);
```

There should be 11 lines, and each should say **yes**. If one says **NO**, or if there is an error, send Claude a picture of it.

## At home (about 30 minutes)

- [ ] Your old treks are still in **History**.
- [ ] Create a squad on one phone. Scan its code with the other. Both show the same number. **Decline**, ask again, then **Accept**.
- [ ] Without a trek, tap the microphone in the tabs. It says that talking needs a trek. Then start a trek with the squad on both phones.
- [ ] Talk from each phone on mobile data. Is it understandable, and how long is the delay?
- [ ] Lock one phone during the trek, and talk from the other. You should hear it.
- [ ] Put one phone in airplane mode for 5 minutes and send it three talks. Each appears once under **Missed messages**.
- [ ] Play music on one phone and talk from the other. The music gets quieter.
- [ ] Record on one phone, lock it and set it to silent. Send an SOS from the other. The alarm is loud. Tap **I have seen this**. The sender sees your name. Tap **I am safe**.
- [ ] End the trek on both phones. Hold **SOS** and let go after 3 seconds. A card says that you are not on a trek, and nothing is sent. Then hold it for 5 seconds. The other phone rings. Tap **I am safe**.
- [ ] Start an SOS in airplane mode. It says **NOT SENT**. Switch airplane mode off. It is sent by itself.
- [ ] In **Profile**, open **Offline maps** and download a map of your area, switch on airplane mode, and look at the map.
- [ ] Open a trek in **History**, tap **Export GPX**, and open the file in another map app.
- [ ] In a trek in **History**, slide a finger along the climb. The height changes and a mark moves along the route on the map.
- [ ] Look at every tab in dark mode, and once with the phone's largest text. Nothing is cut off and **SOS** is always in sight.
- [ ] Remove the second phone from the squad. It says that it was removed.

## Voice messages in the chat (about 25 minutes)

- [ ] Hold the microphone in a chat, speak for 5 seconds and let go. The other phone gets it, and it sounds clear.
- [ ] While recording, the level moves with your voice. The wave in the bubble looks like what you said, on both phones.
- [ ] Lock a recording and speak until it stops by itself after 1 minute. Send it. All of it arrives, also over weak mobile data.
- [ ] Record 1 minute in strong wind or beside a stream. Does it stop before the minute is over? Note at which second.
- [ ] Tap the microphone only shortly. Nothing is sent.
- [ ] Play a message and stop it in the middle. The sound ends at once. Play it again: it starts from the beginning.
- [ ] Play music, then a voice message. The music gets quieter and comes back afterwards.
- [ ] On a trek, play a long message and talk live from the other phone. The message stops, and the talk is heard from its first word.
- [ ] On a trek, lock a recording and talk live from the other phone. The recording stops, the talk plays, and the recording can still be sent.
- [ ] While a message plays, hold to talk live. The message stops at once. The other phone hears your first word and nothing of the message.
- [ ] Call one phone from the other while it records, and answer. The recording is kept. During the call, neither recording nor playing works. Afterwards both work.
- [ ] While recording, press the home button, and once more lock the screen. The recording is kept and was not sent.
- [ ] Turn the phone on its side while recording. Note what happens.
- [ ] Play a long message and switch the screen off. Note whether it goes on to its end.
- [ ] In a test squad, lock a recording and send an SOS. It is sent as fast as without a recording, and the recording waits. Tap **I am safe**.
- [ ] Send an SOS from the other phone while this one plays a message, and while it records. The alarm is loud at once.
- [ ] Try it with Bluetooth headphones: record, play, and a live talk.
- [ ] Open a chat with many new voice messages. Every bubble gets its wave, and scrolling stays smooth.

## Several squads (about 20 minutes). Never call 112 as a test

- [ ] After the update, the squad and all treks are still there on both phones.
- [ ] Give the squad a name and a photo. The other phone shows them within a minute.
- [ ] Create a second squad and let the other phone join it. Both phones list both squads.
- [ ] Start a trek with one of the two. Talk, and check the position on the other phone.
- [ ] Mute that squad on the other phone and hold SOS for 3 seconds. The other phone rings. Tap **I am safe**.
- [ ] Tap the name of the squad on the map and change to the other one. The position now arrives there.
- [ ] Start a trek with **Only me**. The other phone gets no position.
- [ ] Hold SOS for 3 seconds. The other phone gets no alarm. If it is your emergency contact, it gets a text. Tap **I am safe**.

## The automatic text (about 20 minutes). Never call 112 as a test

**First set your other phone as the emergency contact.** These are real texts and may cost money.

- [ ] Save the number in **Profile**. The sheet explains the text, then Android asks about SMS. Allow it. **Text during an SOS** says **Sends itself**.
- [ ] Start a trek with **Only me** and hold SOS. The text arrives without another tap, and its link opens the right place on a map. The page says **Text sent to your emergency contact at** and the time.
- [ ] Tap **I am safe**. The second text arrives.
- [ ] Switch flight mode on and hold SOS. The page says **Text not sent, still trying**. Lock the phone and wait 5 minutes. Switch flight mode off. **One** text arrives within about 2 minutes, not two.
- [ ] Repeat that, but swipe the app away before you switch flight mode off, then open it again. Still only one text arrives. Tap **I am safe**.
- [ ] End the trek. Hold SOS for 5 seconds with a squad. The squad's alarm comes as fast as before, and the text arrives too. Tap **I am safe**.
- [ ] In Android's settings, take the SMS permission away from TrekTalk. Profile says **You must press send yourself**. Hold SOS and tap **Text my emergency contact**. The message app opens with the finished text. Do not send it.
- [ ] Tap **Text during an SOS** in Profile and allow it again.
- [ ] Does any of the phones ask once more before it sends a text? Note which one, and what it says.

## The new tabs (about 15 minutes)

- [ ] Open every tab with one thumb while walking. Is each icon clear without its name? Does the movement past Talk look smooth?
- [ ] During a trek with the squad, talk from the **Trek** tab and from the **Profile** tab. The other phone hears it.
- [ ] Hold Talk for longer than 15 seconds. It ends by itself.
- [ ] Look at the bar in bright sun, then in the dark.
- [ ] Try Talk with gloves. It is smaller than the old key.
- [ ] Leave the squad and tap the middle button. Is it clear what the person with a plus means?

## The new History (about 10 minutes)

- [ ] Scroll slowly and fast. Do the cards fold smoothly under your thumb, and does the month stay until its last card is gone?
- [ ] Look at the small maps on the cards. Do you recognise your treks?
- [ ] Open a trek and watch the route draw itself. Go back with the arrow, and once by swiping from the edge.
- [ ] Look at the list in bright sun, then in dark mode.

## The new trek page (about 10 minutes)

- [ ] Open a trek in **History** and watch the opening. Open it again and skip it with a short tap. Open it once more and slide along the climb at once: the opening goes on, and nothing jumps.
- [ ] Drag the sheet up and down, slowly and fast.
- [ ] Scroll the details. Is the folding smooth under your thumb?
- [ ] Slide along the climb slowly and fast. Does the mark on the climb and on the map glide with your finger, without jumps? Then tap some kilometres.
- [ ] Look at the map in bright sun. Can you tell the three greens apart?

## The new Profile (about 10 minutes)

- [ ] Go through all tabs. Is **Profile** where your thumb expects it?
- [ ] Compare the totals in **Profile** with **History**.
- [ ] Change your name while both phones are in a squad. The other phone shows it within a minute.
- [ ] Choose **Performance** as the **Usual recording mode**, close the app and open it again. The **Trek** tab starts with Performance.
- [ ] Try **Always light** and **Always dark** under **Light or dark**. The whole app changes at once, but the map stays light.
- [ ] Download an area in **Offline maps**, go back to **Profile**, and watch the progress.
- [ ] Open **Offline maps**, then tap the **Profile** tab. It shows Profile again.
- [ ] In **Profile**, tap a month. It opens into its days. Slide them, tap one, and go back with the small arrow.
- [ ] In **Profile**, tap **Treks**. History opens. Going back leads to Profile.
- [ ] Tap each of your records. The right trek opens, and the arrow back leads to Profile.
- [ ] Open **Trek check**, fix a point in Android's settings and come back. The point moves to **Ready** and the bar grows.

## Outdoors

- [ ] Walk for 30 minutes with both phones recording and locked. The routes look right and have no gaps.
- [ ] Walk apart. Each phone shows the other one moving.
- [ ] Stand about 100 metres apart and send an SOS. The other phone shows the right distance, and its arrow is right when you hold the phone with its top to the north. Tap **I am safe** afterwards.
- [ ] In bright sun, can you read the figures while recording, and find **SOS** at once?

## Before a long trek

- [ ] Record with both phones locked for 2 hours. Note the battery level before and after.
- [ ] Trek for 3 hours or more, partly without signal. No part of the track is missing, and every talk either arrived or was shown as **Not sent**.

Write down what went wrong, with the time and which phone. That is all Claude needs to find it.
