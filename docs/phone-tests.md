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
with jobs as (
  -- Since clean-up.sql, one job does what four did before, and its function says what it deletes.
  select active, command || coalesce(' ' || (
    select prosrc from pg_proc where oid = to_regprocedure('public.clean_up()') and command like '%public.clean_up()%'
  ), '') as what from cron.job
)
select checked, case when ok then 'yes' else 'NO' end as active
from (values
  ('Messages stay 15 days', (
    select count(*) = 1 and bool_and(active and what like '%public.squad_messages where created_at < now() - interval ''15 days''%')
    from jobs where what like '%public.squad_messages%'
  )),
  ('Older keys are deleted after 15 days', (
    select count(*) = 1 and bool_and(active and what like '%public.squad_old_keys where replaced_at < now() - interval ''15 days''%')
    from jobs where what like '%public.squad_old_keys%'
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
    select count(*) = 1 and bool_and(active) from jobs where what like '%public.stored_sizes%'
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

## The database file for the notifications

Do this when Claude says that the server part of the notifications is ready. It takes about 30 minutes. It deletes nothing, phones with an older version keep working, and no phone gets a notification before the new version of the app is on it. If you have to stop in between, nothing breaks. Go on later where you stopped.

Nothing you do here needs a secret in a chat. The database and the program agree on their own password by themselves, so there is none for you to copy.

**1. The database file**

1. Open [supabase.com/dashboard](https://supabase.com/dashboard) and choose the TrekTalk project.
2. On the left, choose **SQL Editor**, then **New query**.
3. Open the file `supabase/notifications.sql` in the project folder with Notepad. Press Ctrl+A, then Ctrl+C.
4. Click into the empty query in Supabase and press Ctrl+V. Nothing in it may be marked. Choose **Run**. If Supabase asks whether to run it, confirm.
5. It should say **Success**. If there is a red text instead, nothing was changed:
   - **Run chat.sql first:** do [the database file for the chat](#the-database-file-for-the-chat), then start again here.
   - **This file was run before:** that is fine. Go on.
   - Anything else: copy the text and send it to Claude.

**2. The program**

6. On the left, choose **Edge Functions**, then **Deploy a new function** and **Via Editor**.
7. Click into the code that is already there and press Ctrl+A, then Delete.
8. Open the file `supabase/functions/send-notifications/index.ts` in the project folder with Notepad. Press Ctrl+A, then Ctrl+C. Click into the empty editor in Supabase and press Ctrl+V.
9. Enter this as the name of the function, exactly like this:

   ```
   send-notifications
   ```

   If Supabase gives it another name, such as `dynamic-endpoint`, that works too. Then use that name and its address in the steps below.

10. Choose **Deploy function** and wait until it is finished, about half a minute.
11. Open the function `send-notifications` and look in its details for the switch about **JWT verification**. **Switch it off** and save. Otherwise Supabase turns the database away. The program checks its own password instead, so strangers still cannot use it.

**3. The key from Google**

12. Do [part B of the page about Firebase](firebase-setup.md#part-b-the-servers-key-about-15-minutes), then come back here.

**4. Connect them**

13. In **Edge Functions**, copy the address (URL) of `send-notifications`. It starts with `https://` and ends with `/functions/v1/send-notifications`. This address is not secret.
14. In **SQL Editor**, choose **New query**, paste this, and put the address in the place of PASTE-HERE. The two marks ' stay.

    ```
    select public.connect_notifications('PASTE-HERE');
    ```

15. Choose **Run**. It should answer **Connected**. If it says that **pg_net is missing**, choose **Database** and **Extensions** on the left, look for `pg_net`, switch it on, and run it again.

**5. Check it**

16. Wait 20 seconds. Choose **New query** again, paste the text below, and choose **Run**. It only reads, and it shows no address and no key.

```sql
select checked, case when ok then 'yes' else 'NO' end as active
from (values
  ('Nobody can read the addresses directly', (
    select count(*) = 5 and bool_and(relrowsecurity
      and not has_table_privilege('anon', oid, 'select, insert, update, delete')
      and not has_table_privilege('authenticated', oid, 'select, insert, update, delete'))
    from pg_class where relnamespace = 'public'::regnamespace
      and relname in ('push_addresses', 'push_queue', 'push_sos', 'push_tests', 'push_settings')
  )),
  ('An SOS and messages wake phones', (
    select count(*) = 1 from pg_trigger
    where tgrelid = 'public.squad_messages'::regclass and tgname = 'push_after_message' and tgenabled = 'O'
  )),
  ('Requests to join wake phones', (
    select count(*) = 1 from pg_trigger
    where tgrelid = 'public.squad_requests'::regclass and tgname = 'push_after_request' and tgenabled = 'O'
  )),
  ('Leaving the last squad deletes the address', (
    select count(*) = 1 from pg_trigger
    where tgrelid = 'public.squad_members'::regclass and tgname = 'push_after_leaving' and tgenabled = 'O'
  )),
  ('Phones can store and delete their address', (
    select count(*) = 3 and bool_and(has_function_privilege('authenticated', oid, 'execute'))
    from pg_proc where pronamespace = 'public'::regnamespace
      and proname in ('set_push_address', 'delete_push_address', 'send_test_alarm')
  )),
  ('Phones cannot use what is only for the program', (
    select count(*) = 5 and not bool_or(has_function_privilege('authenticated', oid, 'execute'))
      and not bool_or(has_function_privilege('anon', oid, 'execute'))
    from pg_proc where pronamespace = 'public'::regnamespace
      and proname in ('push_secret', 'claim_push', 'finish_push', 'push_checked', 'connect_notifications')
  )),
  ('What could not be sent is tried again each minute', (
    select count(*) = 1 and bool_and(active) from cron.job where command like '%public.start_waiting_push%'
  )),
  ('Old addresses are deleted', (
    select count(*) = 1 and bool_and(active) from cron.job where command like '%public.clean_push%'
  )),
  ('The database can start programs', exists (select 1 from pg_extension where extname = 'pg_net')),
  ('The address of the program is saved', (select url is not null from public.push_settings)),
  ('The program answers', (select checked_at is not null from public.push_settings)),
  ((select 'Google accepts the key' || coalesce(': ' || problem, '') from public.push_settings), (
    select checked_at is not null and problem is null from public.push_settings
  ))
) as checks (checked, ok);
```

There should be 12 lines, and each should say **yes**. For this check, Google only looks at the key. No phone gets anything.

| What you see | What to do |
|---|---|
| A red text that `push_settings` does not exist | Part 1 was not run. Start with step 1 |
| **NO** at **The program answers** | Wait a minute and run the check again. If it stays, look at step 11: the switch must be off. Then repeat steps 13 to 16 |
| **NO** at **Google accepts the key** | The line says why. If the key is missing or damaged, repeat steps 4 to 11 of part B. If Google does not let it send, the role in step 3 of part B is wrong. Then repeat steps 13 to 16 |
| Any other **NO** | Send Claude a picture of it |

Steps 13 to 16 can be repeated at any time. Each time, the database and the program get a new password.

## The database file for photos and places

Do this once, when Claude says that photos are ready. It takes about 5 minutes. It deletes nothing, and phones with an older version keep working. Without it, photos and places work too, but they share the space of voice messages.

**Run it only when nobody is on a trek and nobody has started an SOS.** For a moment nothing can be stored on the server, an SOS included. In the tests this took less than a second. At worst it is about 6 seconds.

1. Open [supabase.com/dashboard](https://supabase.com/dashboard) and choose the TrekTalk project.
2. On the left, choose **SQL Editor**, then **New query**.
3. Open the file `supabase/photos.sql` in the project folder with Notepad. Press Ctrl+A, then Ctrl+C.
4. Click into the empty query in Supabase and press Ctrl+V. Nothing in it may be marked, because then only the marked part runs. Choose **Run**. If Supabase asks whether to run it, confirm.
5. It should say **Success**. If there is a red text instead, nothing was changed:
   - **The database is busy:** wait a minute, then choose **Run** again.
   - **This file was run before:** that is fine, it is active already. Go on with step 6. A second run changes nothing.
   - **Run notifications.sql first:** do [the database file for the notifications](#the-database-file-for-the-notifications), then start again here.
   - Anything else: copy the text and send it to Claude.
6. Now check it. Choose **New query** again, paste the text below, and choose **Run**. It only reads.

```sql
select checked, case when ok then 'yes' else 'NO' end as active
from (values
  ('Photos are counted apart', (
    select count(*) = 1 from pg_trigger t join pg_proc p on p.oid = t.tgfoid
    where t.tgrelid = 'public.squad_messages'::regclass and t.tgname = 'limit_messages' and t.tgenabled = 'O'
      and p.prosrc like '%is_photo%'
  )),
  ('The space of photos is counted apart', (
    select count(*) = 1 from pg_constraint
    where conrelid = to_regclass('public.stored_sizes') and contype = 'p' and pg_get_constraintdef(oid) like '%is_photo%'
  )),
  ('Photos and places wake phones', (
    select count(*) = 1 from pg_trigger t join pg_proc p on p.oid = t.tgfoid
    where t.tgrelid = 'public.squad_messages'::regclass and t.tgname = 'push_after_message' and t.tgenabled = 'O'
      and p.prosrc like '%(9, 10, 15, 16)%'
  )),
  ('Phones can see that this file was run', (
    select count(*) = 1 from pg_proc where oid = to_regprocedure('public.squad_state(uuid)') and prosrc like '%''photos''%'
  ))
) as checks (checked, ok);
```

There should be 4 lines, and each should say **yes**. If one says **NO**, or if there is an error, send Claude a picture of it.

## The database file for the clean-up

Do this once, after [the file for photos and places](#the-database-file-for-photos-and-places). It takes about 3 minutes. It makes the server do less, and nothing in the app changes. It deletes nothing by itself.

1. In Supabase, choose **SQL Editor**, then **New query**.
2. Open the file `supabase/clean-up.sql` in the project folder with Notepad. Press Ctrl+A, then Ctrl+C.
3. Click into the empty query in Supabase, press Ctrl+V and choose **Run**. If Supabase asks whether to run it, confirm.
4. It should say **Success**. If there is a red text instead, nothing was changed:
   - **This file was run before:** that is fine. Go on with step 5.
   - **Run photos.sql first:** do [the file for photos and places](#the-database-file-for-photos-and-places), then start again here.
   - Anything else: copy the text and send it to Claude.
5. Choose **New query** again, paste the text below, and choose **Run**. It only reads.

```sql
select checked, case when ok then 'yes' else 'NO' end as active
from (values
  ('One clean-up runs every hour', (
    select count(*) = 1 and bool_and(active and schedule = '7 * * * *') from cron.job where command like '%public.clean_up()%'
  )),
  ('The four old ones are gone', not exists (
    select 1 from cron.job where jobname in (
      'delete old squad messages', 'delete old join requests', 'delete old squad keys', 'delete old stored sizes'
    )
  )),
  ('Notifications are still tried again each minute', (
    select count(*) = 1 and bool_and(active and schedule = '* * * * *') from cron.job where command like '%public.start_waiting_push%'
  )),
  ('Phones cannot start the clean-up', (
    select count(*) = 1 and not bool_or(has_function_privilege('anon', oid, 'execute') or has_function_privilege('authenticated', oid, 'execute'))
    from pg_proc where oid = to_regprocedure('public.clean_up()')
  )),
  ('Phones ask with less reading', (
    select count(*) = 1 from pg_proc where oid = to_regprocedure('public.squad_state(uuid)') and prosrc like '%v_squad.key_version%'
  ))
) as checks (checked, ok);
```

There should be 5 lines, and each should say **yes**. If one says **NO**, send Claude a picture of it.

## The database file for pictures of people

Do this once, after [the file for the clean-up](#the-database-file-for-the-clean-up). It takes about 3 minutes. It deletes nothing, and older versions of the app keep working. Do it when nobody is on a trek.

1. In Supabase, choose **SQL Editor**, then **New query**.
2. Open the file `supabase/portraits.sql` in the project folder with Notepad. Press Ctrl+A, then Ctrl+C.
3. Click into the empty query in Supabase, press Ctrl+V and choose **Run**. If Supabase asks whether to run it, confirm.
4. It should say **Success**. If there is a red text instead, nothing was changed:
   - **This file was run before:** that is fine. Go on with step 5.
   - **The database is busy:** wait a minute and run it again.
   - Anything else: copy the text and send it to Claude.
5. Choose **New query** again, paste the text below, and choose **Run**. It only reads.

```sql
select checked, case when ok then 'yes' else 'NO' end as active
from (values
  ('Pictures have their place', to_regclass('public.member_pictures') is not null),
  ('Phones cannot read it directly', (
    select relrowsecurity and not has_table_privilege('anon', oid, 'select') and not has_table_privilege('authenticated', oid, 'select')
    from pg_class where oid = to_regclass('public.member_pictures')
  )),
  ('Only signed-in phones can set or fetch a picture', (
    select count(*) = 2 and not bool_or(has_function_privilege('anon', oid, 'execute'))
      and bool_and(has_function_privilege('authenticated', oid, 'execute'))
    from pg_proc where oid in (to_regprocedure('public.set_my_picture(uuid,text)'), to_regprocedure('public.member_picture(uuid,uuid)'))
  )),
  ('Phones are told who has one', (
    select count(*) = 1 from pg_proc where oid = to_regprocedure('public.squad_state(uuid)') and prosrc like '%portraits%'
  ))
) as checks (checked, ok);
```

There should be 4 lines, and each should say **yes**. If one says **NO**, send Claude a picture of it.

## The database file for one trek for the squad

Do this when Claude says that it is ready. It takes about 10 minutes. It deletes nothing, and older versions of the app keep working. Do it when nobody is on a trek. Without it everything works, except the notification that a trek starts.

**1. The database file**

1. In Supabase, choose **SQL Editor**, then **New query**.
2. Open the file `supabase/squad-treks.sql` in the project folder with Notepad. Press Ctrl+A, then Ctrl+C.
3. Click into the empty query in Supabase, press Ctrl+V and choose **Run**. If Supabase asks whether to run it, confirm.
4. It should say **Success**. If there is a red text instead, nothing was changed:
   - **This file was run before:** that is fine. Go on with step 5.
   - **The database is busy:** wait a minute and run it again.
   - Anything else: copy the text and send it to Claude.

**2. The program**

5. On the left, choose **Edge Functions**, then the function that is there, `dynamic-endpoint`, then **Code**.
6. Click into the code and press Ctrl+A, then Delete.
7. Open the file `supabase/functions/send-notifications/index.ts` in the project folder with Notepad. Press Ctrl+A, then Ctrl+C. Click into the empty editor in Supabase and press Ctrl+V.
8. Choose **Deploy** and wait until it is finished. Do not change the name. Then look in its details: **JWT verification** must still be **off**.

**3. Check it**

9. In **SQL Editor**, choose **New query**, paste the text below, and choose **Run**. It only reads.

```sql
select checked, case when ok then 'yes' else 'NO' end as active
from (values
  ('The start of a trek may wait for sending', (
    select count(*) = 1 from pg_constraint
    where conrelid = to_regclass('public.push_queue') and conname = 'push_queue_kind_check'
      and pg_get_constraintdef(oid) like '%trek%'
  )),
  ('Notes about a trek count as written', (
    select count(*) = 1 from pg_proc where oid = to_regprocedure('public.limit_messages()') and prosrc like '%18, 19%'
  )),
  ('The start of a trek wakes phones', (
    select count(*) = 1 from pg_proc where oid = to_regprocedure('public.push_after_message()') and prosrc like '%''trek''%'
  )),
  ('It waits behind an SOS', (
    select count(*) = 1 from pg_proc where oid = to_regprocedure('public.claim_push()')
      and prosrc like '%order by kind in (''message'', ''request'', ''trek'')%'
  ))
) as checks (checked, ok);
```

There should be 4 lines, and each should say **yes**. If one says **NO**, send Claude a picture of it. Then tap **Send a test alarm to this phone** in **Trek check** once, to see that the program still works.

## One trek for the squad (about 20 minutes, two phones). Tell everybody in the squad before. Never call 112 as a test

Both phones need the new version.

- [ ] On A, start a trek with the squad and leave the tick. B is asked **Are you coming?** Tap **Join**, then **Join the trek**. Both say **2 on the trek**.
- [ ] Finish on A. B goes on, and its chat still says **Trek is running**. Finish on B. The bar goes away.
- [ ] Start again on A and take away the tick for B. B makes no sound. Join from the bar in the chat.
- [ ] Finish both. Start again on A and tap **Not now** on B. TrekTalk does not open on B, and A shows **Not coming**.
- [ ] On B, open the **Trek** tab without joining. The card says that the squad is on a trek, and the map shows A.
- [ ] Finish. Set both phones to flight mode and start a trek with the squad on each. Switch flight mode off. After a minute both show one trek with 2 people.
- [ ] Watch **SOS** at the top right all the time. It never moves, and nothing covers it.
- [ ] Finish, then look at **History** on both phones. All treks are there.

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
- [ ] In **Profile**, open **Settings**, **Offline maps** and download a map of your area, switch on airplane mode, and look at the map.
- [ ] Open a trek in **History**, tap **⋯** at the top, then **Export GPX**, and open the file in another map app.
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
- [ ] Turn the phone on its side while recording. The recording goes on.
- [ ] Play a long message and switch the screen off. Note whether it goes on to its end.
- [ ] In a test squad, lock a recording and send an SOS. It is sent as fast as without a recording, and the recording waits. Tap **I am safe**.
- [ ] Send an SOS from the other phone while this one plays a message, and while it records. The alarm is loud at once.
- [ ] Try it with Bluetooth headphones: record, play, and a live talk.
- [ ] Open a chat with many new voice messages. Every bubble gets its wave, and scrolling stays smooth.

## Photos and places in the chat (about 15 minutes)

Both phones need the new version.

- [ ] Send one photo with words from the camera. It arrives within a few seconds.
- [ ] Send 5 photos from the gallery.
- [ ] Turn on airplane mode, send a photo and close the app. Open it and turn airplane mode off. The photo arrives once.
- [ ] Open a photo in full and save it. Look for the album **TrekTalk** with the squad's name in the gallery. The photo stands there with the day it was sent.
- [ ] In **Profile**, open **Settings**, **Loading photos** and choose **Only after a tap**. Send a photo from the other phone, and tap it.
- [ ] Send your place, and open it on the other phone. Then try **Open in another map app**.
- [ ] Leave a test squad that has photos, and save them.
- [ ] Two weeks later: about a day before the first photos are deleted, a notification says how many, between 9:00 and 21:00. Tap it and save them.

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

## Several emergency contacts (about 25 minutes). Never call 112 as a test

**Use only numbers of people who know about this test.** These are real texts and may cost money.

- [ ] Update the app over the old one. **Profile** still shows your old contact.
- [ ] Add a second contact with **Choose from contacts**. Android asks for no new permission, and name and number are filled in. Cancel the list once: nothing changes.
- [ ] Add, change, move up and down, and remove a contact. Removing asks first. The same number is not added twice.
- [ ] Hold SOS. Both phones get the text, and each contact on the page says **Sent**. Tap **I am safe**: both get the second text.
- [ ] Make the first contact a number that does not exist and hold SOS. The second still gets the text at once. Tap **I am safe**.
- [ ] Switch flight mode on, hold SOS, wait 5 minutes, switch it off. Each contact gets **one** text within about 2 minutes. Android never asks whether TrekTalk may send so many texts.

## Sliding between tabs (about 5 minutes)

- [ ] On **Squad**, **History** and **Profile**, slide to the side. The mark in the bar follows the finger. A short, quick swipe is enough; letting go early goes back.
- [ ] On **Profile**, slide to the left, also over a button. Nothing opens, because it is the last tab.
- [ ] Nothing slides on the map, in a chat, on the months in Statistics, or while you hold SOS or the microphone. Lists scroll up and down as before.

## The new tabs (about 15 minutes)

- [ ] Open every tab with one thumb while walking. Is each icon clear without its name? Does the movement past Talk look smooth?
- [ ] During a trek with the squad, talk from the **Trek** tab and from the **Profile** tab. The other phone hears it.
- [ ] Hold Talk for longer than 15 seconds. It ends by itself.
- [ ] Look at the bar in bright sun, then in the dark.
- [ ] Try Talk with gloves. It is smaller than the old key.
- [ ] Leave the squad and tap the middle button. Is it clear what the person with a plus means?

## The new Trek screen (about 10 minutes). Never call 112 as a test

- [ ] Look at the **Trek** tab outside in bright sun, then in dark mode.
- [ ] Start a trek with a squad. Does the sheet move calmly?
- [ ] Reach **SOS** at the top right with the hand that holds the phone, before and during the trek. Hold it only for a moment and let go. Nothing is sent.
- [ ] Switch on airplane mode during the trek. After some seconds, **No connection. Your trek is still being recorded.** appears, and **SOS** does not move. Switch airplane mode off, and the line goes away.
- [ ] Tap a person on the map. Then change the squad with its name at the top left.
- [ ] Drag the map away, then tap **Show my location**. The map comes back to you, and you are in the middle of the part of the map that can be seen.
- [ ] Turn the map with two fingers. A small compass appears at the bottom left, not near **SOS**.
- [ ] Turn the phone on its side. **SOS** is at the top right of the map.
- [ ] Is the clock at the top of the phone easy to read over the map, also in dark mode?
- [ ] Finish the trek and look at it in **History**.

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
- [ ] Look at the mountains in light and in dark mode. Can you read your name and the three numbers in bright sun?
- [ ] Compare the totals in **Profile** with **History**.
- [ ] Open **Statistics** and **Settings** and go back, with the arrow and with the swipe of the phone.
- [ ] Change your name while both phones are in a squad. The other phone shows it within a minute.
- [ ] In **Settings**, choose **Performance** as the **Tracking mode**, close the app and open it again. The **Trek** tab starts with Performance.
- [ ] Try **Always light** and **Always dark** under **Light or dark**. The whole app changes at once, but the map stays light.
- [ ] Download an area in **Offline maps**, go back to **Settings**, and watch the progress.
- [ ] Open **Offline maps**, then tap the **Profile** tab. It shows Profile again.
- [ ] In **Statistics**, tap a month. It opens into its days. Slide them, tap one, and go back with the small arrow.
- [ ] In **Profile**, tap **Treks**. History opens. Going back leads to Profile.
- [ ] Tap each of your records. The right trek opens, and the arrow back leads to Statistics.
- [ ] Open **Trek check**, fix a point in Android's settings and come back. The point moves to **Ready** and the bar grows.

## SOS without a trek (about 10 minutes, two phones). Tell everybody in the squad before. Never call 112 as a test

- [ ] With no trek running, send an SOS. A notification says **SOS is on**, and the Trek tab still says that no trek is running.
- [ ] Lock the phone and walk for 3 minutes. The other phone's map follows you.
- [ ] Tap the notification. The page of your SOS opens.
- [ ] End the SOS. The notification goes, and **History** has no new trek.
- [ ] Send an SOS again and start a trek during it. The trek records as usual, and the SOS goes on.

## The picture of a person (about 10 minutes, two phones)

First run [the database file for pictures of people](#the-database-file-for-pictures-of-people). Both phones need the new version.

- [ ] In **Profile**, tap the square with your letter. Choose a photo, move it with one finger, enlarge it with two, and tap **Use this photo**. Sliding the photo must not change the tab.
- [ ] The other phone shows the picture within a minute: in the list of people, beside your messages in the chat, and on the map while you record a trek.
- [ ] On your own map, your picture stands where your dot was. Turn around: the point moves, the face stays upright.
- [ ] Choose **Take a photo** and use it.
- [ ] Choose **Remove photo**. Both phones show the letter again.
- [ ] In airplane mode, choose a picture. It is on your phone at once, and reaches the other phone after the signal is back.

## Notifications while the app is closed (about 30 minutes). Never call 112 as a test

**First** the server part must be active, and both phones need the new version. Make a new squad with only your two phones. Close TrekTalk by swiping it away, not with **Force stop**.

- [ ] After joining the squad, the app explains notifications once, then Android asks. Allow it on both phones.
- [ ] Open **Trek check** on each phone. **SOS while TrekTalk is closed** is under **Ready**. On the Xiaomi, also follow the line about **Autostart**.
- [ ] Tap **Send a test alarm to this phone**, close TrekTalk and lock the phone. It rings and says **TEST**. Do this on both.
- [ ] Close TrekTalk on phone B, lock it and set it to silent. Send an SOS from phone A in the test squad. B rings. Tap **I have seen this**, and A shows it. Tap **I am safe** on A. B says that the SOS is over.
- [ ] Repeat it after B has lain still for an hour, and in the morning after a night. Note how long it takes.
- [ ] Swap the phones and repeat, because Xiaomi and Samsung differ.
- [ ] Do not answer an SOS. B stops after about 3 minutes and rings again about 5 minutes after the first time.
- [ ] Send a text and a voice message. The name and the squad appear, but not the words. A tap opens the chat, and the notification is gone after reading.
- [ ] Mute the squad. A text is silent, an SOS rings.
- [ ] Put B in flight mode, send an SOS from A, and switch flight mode off after 2 minutes. B rings once.
- [ ] Ask to join the test squad again. The creator is told, and a tap opens the squad's details with **Accept** and **Decline**.
- [ ] Start an SOS on A, close TrekTalk there, and tap **I have seen this** on B. A says that B has seen it.
- [ ] Take the permission away in Android's settings and look at **Trek check**. It says that you will not notice an SOS, and its button leads back to the settings.

## After the bug fixes (about 10 minutes). Never call 112 as a test

- [ ] Open a finished trek, wait 10 seconds and go back. Do this three times. The app stays open.
- [ ] Open a finished trek and turn the phone on its side and back. The app stays open.
- [ ] Tap through the four tabs, also quickly. The mark moves evenly and does not jump. Note where it still gets stuck.
- [ ] In a test squad, hold **SOS** and turn the phone while you hold it. The screen does not turn, and the SOS is sent. Tap **I am safe**.
- [ ] In a test squad, send an SOS, switch on airplane mode, tap **I am safe** and leave the app. Switch airplane mode off within ten minutes. The other phone hears that you are safe, without you opening the app.
- [ ] Record a short trek in a squad. The other phone sees you moving, and the trek has the right length and time.
- [ ] Switch on airplane mode and open History ten times. Switch it off and open History again. The app stays open, and the small maps come back.

## Outdoors

- [ ] Walk for 30 minutes with both phones recording and locked. The routes look right and have no gaps.
- [ ] Walk apart. Each phone shows the other one moving.
- [ ] Stand about 100 metres apart and send an SOS. The other phone shows the right distance, and its arrow is right when you hold the phone with its top to the north. Tap **I am safe** afterwards.
- [ ] In bright sun, can you read the figures while recording, and find **SOS** at once?

## Before a long trek

- [ ] Record with both phones locked for 2 hours. Note the battery level before and after.
- [ ] Trek for 3 hours or more, partly without signal. No part of the track is missing, and every talk either arrived or was shown as **Not sent**.

Write down what went wrong, with the time and which phone. That is all Claude needs to find it.

## Ring test, tracking mode, GPS line, splash and widget (about 20 minutes). Never call 112 as a test

- [ ] **Profile**, **Settings**, **Does this phone ring?** opens **Trek check** with the test alarm.
- [ ] Choose **Endurance** as **Tracking mode**: the Trek tab asks nothing before the start. With **Ask every time** it asks again.
- [ ] During a trek, lock the phone for a few minutes, unlock, **Change tracking mode**, walk on. The route in History has no gap and shows the new mode.
- [ ] Before a trek, go from indoors to open sky. **Looking for GPS** or **GPS inexact** turns into **GPS ready**, without flickering.
- [ ] Close TrekTalk and open it from its icon, in light and in dark. The logo shows for a moment only. Tap a notification: the app opens as fast as before.
- [ ] Add the TrekTalk widget. **Start trek** opens the Trek tab and starts nothing. **SOS** opens the page with the button and sends nothing.
- [ ] Record a trek for 3 minutes: the widget shows the time running and the distance. Finish: it shows **Start trek** again. Also after restarting the phone during a trek.
- [ ] Look at the widget in dark mode and with very large text.
- [ ] During a trek, put the phone down for 5 minutes outside, then indoors. After about 5 seconds the dot stays, the route does not scribble and the distance does not grow. Walk on: it follows at once.
- [ ] During a trek, push the panel down with a finger: the map is free, with distance and time below it. Pull it up again. The SOS button never moves, and works in both.
- [ ] Walk slowly uphill for 5 minutes with the phone in the backpack and the screen locked. The whole way is in the route.

## The tab bar in the fast version (5 minutes)

- [ ] Claude installs the fast version over the one of today. All treks are still there.
- [ ] Tap through all tabs, there and back, three times. Watch the mark at the microphone. Is it smooth, better or the same?

## Short ways to the SOS button (5 minutes). Never call 112 as a test

- [ ] Hold the TrekTalk icon and choose **SOS**. The Trek tab opens with the button, and nothing is sent.
- [ ] Start a trek, lock the phone, and tap **SOS** in the notification of the recording. The phone asks to be unlocked, then the button is there. Nothing is sent, and the recording goes on.

## The SOS line in the chat (10 minutes, two phones). Tell everybody in the squad before

- [ ] Phone A: hold **SOS**. The chat of the squad has a red line on both phones, also in the list of squads.
- [ ] Phone B: tap the line. The SOS opens with the map.
- [ ] Phone A: **I am safe**. The line on both phones is no longer red, and a tap does nothing.
- [ ] Switch B off, send an SOS from A and end it, then switch B on. The chat has the line, and B does not ring.

## One kind of movement (10 minutes)

- [ ] Tap Squad, History and Profile, there and back, also quickly. The pages glide sideways like the mark. On Squad, the SOS button stands in its place at once.
- [ ] Open a chat, a trek, Statistics and Settings, and go back halfway. Each page grows out of the place you tapped and goes back into it, without a jump.
- [ ] Open any sheet and close it halfway. Open the menu of a trek. Choose another tracking mode: the mark flows to it.
- [ ] In a chat, reply to a message and send one. The strip opens above the field, and the message gets its room at the end.
- [ ] On Trek, start and finish a short trek. The SOS button never moves.
- [ ] Hold a squad in the list: a menu grows out of its row. Pin it: the row glides to the top.
- [ ] In a trek, tap kilometres quickly one after the other. In Settings, move an emergency contact up. In History, open the dates.
- [ ] Swipe a sheet up and down hard. It never goes past its end.

## Your own mountain (about 15 minutes)

- [ ] Record a walk with a slope or stairs and finish it. A card comes with **Trek saved**. A light line draws itself once along the climb. A short, flat walk shows low land: that is right, because the drawing is true.
- [ ] The SOS button stays at the same place the whole time.
- [ ] Tap **Look at this trek**. The page of the trek opens. Go back to the Trek tab: the start is there. Start and finish another short trek, and tap **Close**.
- [ ] In History, choose dates without a trek. In Squad, search the chats for a word that nobody wrote.
- [ ] Open Trek check, Privacy and About, in light and in dark. All words are easy to read.

## After more bug fixes (about 20 minutes, two phones). Tell everybody in the squad before. Never call 112 as a test

- [ ] On both phones, open **Trek check**. It says that notifications are ready. Send the test alarm, once with the app open and once with it closed.
- [ ] In **Emergency contacts**, look at each number. If it has an extension or `(0)` in it, choose it again.
- [ ] Hold SOS, start a trek, and say that you are safe. Lock the phone and walk for 10 minutes. The whole way is in the trek.
- [ ] Download an offline map, and switch the signal off and on meanwhile. If it says **Paused**, tap **Resume**: the percentage goes on.
- [ ] In a chat with more than 200 messages, search for an old word and tap the result. The chat opens there.
