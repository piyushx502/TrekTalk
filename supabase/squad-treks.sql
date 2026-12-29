-- One trek for the squad: what people say about a trek counts as written, and a closed phone is woken when somebody
-- starts one. Run it once, after photos.sql: SQL Editor, New query, paste, Run.
-- It deletes nothing, and older versions of the app keep working. A second run changes nothing: its first command fails.
-- The server cannot read who starts, who is asked or who comes. It only sees that a message is about a trek.
begin;

do $$
begin
  if exists (
    select 1 from pg_constraint
    where conrelid = to_regclass('public.push_queue') and conname = 'push_queue_kind_check'
      and pg_get_constraintdef(oid) like '%trek%'
  ) then
    raise exception 'This file was run before. Nothing was changed.';
  end if;
  if not exists (
    select 1 from pg_attribute
    where attrelid = to_regclass('public.squad_messages') and attname = 'is_photo' and not attisdropped
  ) then
    raise exception 'Run photos.sql first. Nothing was changed.';
  end if;
end $$;

-- If something else holds the queue, the file gives up instead of waiting, because an SOS would wait behind it.
set local lock_timeout = '3s';
do $$
begin
  lock table public.push_queue in access exclusive mode;
exception when lock_not_available then
  raise exception 'The database is busy. Nothing was changed. Wait a minute and run this file again.';
end $$;

alter table public.push_queue
  drop constraint push_queue_kind_check,
  add constraint push_queue_kind_check check (kind in ('sos', 'sos_news', 'message', 'request', 'test', 'trek'));

-- As in photos.sql. New: types 18 (somebody starts a trek with the squad) and 19 (joined, not coming, finished or still
-- there) count as written. Before this file they count as voice.
create or replace function public.limit_messages()
returns trigger language plpgsql security definer set search_path = '' as $$
declare
  v_type integer;
  v_most integer;
  v_size bigint := public.stored_size(new.payload);
  v_today date := (now() at time zone 'utc')::date;
begin
  new.sender_id := auth.uid();
  begin
    v_type := get_byte(decode(left(new.payload, 4), 'base64'), 1);
  exception when others then
    v_type := null;
  end;
  new.is_urgent := coalesce(v_type between 5 and 7 and length(new.payload) <= 400, false);
  new.is_written := coalesce(v_type in (9, 11, 12, 13, 14, 15, 16, 18, 19) and octet_length(new.payload) <= 6000, false);
  new.is_photo := coalesce(v_type = 17 and octet_length(new.payload) <= 125000, false);
  -- One at a time for each person and allowance, so that many at once cannot slip through. An SOS waits for nothing else.
  perform pg_advisory_xact_lock(hashtextextended(
    coalesce(auth.uid()::text, '') || case when new.is_urgent then ' sos' when new.is_written then ' written'
      when new.is_photo then ' photo' else ' voice' end, 0
  ));
  if exists (select 1 from public.squad_messages where id = new.id) then
    -- Sent again after a lost answer. Refused here, because the insert would first write the message and leave a gap.
    raise exception 'already stored' using errcode = 'unique_violation';
  end if;
  v_most := case when new.is_urgent then 300 when new.is_written then 200 when new.is_photo then 40 else 60 end;
  if (
    select count(*) from public.squad_messages
    where sender_id = new.sender_id and is_urgent = new.is_urgent and is_written = new.is_written
      and is_photo = new.is_photo and created_at > now() - interval '1 hour'
  ) >= v_most then
    raise exception 'too many messages';
  end if;
  if new.is_urgent or v_size is null then
    return new;
  end if;
  if (
    select coalesce(sum(bytes), 0) from public.stored_sizes
    where sender_id = new.sender_id and is_written = new.is_written and is_photo = new.is_photo
      and day >= v_today - 15
  ) + v_size > (case when new.is_written then 4000000 when new.is_photo then 12000000 else 16000000 end)
    or (
      select coalesce(sum(bytes), 0) from public.stored_sizes
      where squad_id = new.squad_id and is_written = new.is_written and is_photo = new.is_photo
        and day >= v_today - 15
    ) + v_size > (case when new.is_written then 15000000 when new.is_photo then 30000000 else 45000000 end)
    or (
      select coalesce(sum(bytes), 0) from public.stored_sizes where day >= v_today - 15
    ) + v_size > (case when new.is_written then 350000000 else 300000000 end)
  then
    raise exception 'too many messages';
  end if;
  insert into public.stored_sizes as s (squad_id, sender_id, is_written, is_photo, day, bytes)
  values (new.squad_id, new.sender_id, new.is_written, new.is_photo, v_today, v_size)
  on conflict (squad_id, sender_id, is_written, is_photo, day) do update set bytes = s.bytes + excluded.bytes;
  return new;
end $$;

-- As in notifications.sql. New: whoever has muted the squad is not woken for a trek either.
create or replace function public.push_has_reader(p_squad_id uuid, p_sender_id uuid, p_kind text)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.squad_members m join public.push_addresses a on a.user_id = m.user_id
    where m.squad_id = p_squad_id and m.user_id <> p_sender_id
      and (p_kind <> 'request' or m.role in ('creator', 'admin'))
      and (p_kind not in ('message', 'trek') or not p_squad_id = any (a.muted))
  )
$$;

-- As in notifications.sql. New: the kind trek, which waits behind an SOS like a message.
create or replace function public.queue_push(p_kind text, p_squad_id uuid, p_sender_id uuid, p_is_answer boolean default false)
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_is_started boolean;
begin
  -- Many messages at once need one start: the program for the first one takes them all. An SOS always starts its own.
  v_is_started := p_kind in ('message', 'request', 'trek') and exists (
    select 1 from public.push_queue
    where kind in ('message', 'request', 'trek') and tries = 0
      and stored_at > now() - interval '5 seconds' and next_try_at <= now()
  );
  insert into public.push_queue (kind, squad_id, sender_id, is_answer)
  values (p_kind, p_squad_id, p_sender_id, p_is_answer);
  if not v_is_started then
    begin
      perform public.start_push();
    exception when others then
      raise log 'notifications: %', sqlerrm; -- pg_net is missing or broken. The line stays, and the job tries again.
    end;
  end if;
end $$;

-- As in photos.sql. New: the start of a trek wakes phones. The server cannot know who is asked, so each phone decides
-- itself what it shows. Type 19 is silent.
create or replace function public.push_after_message()
returns trigger language plpgsql security definer set search_path = '' set lock_timeout = '200ms' as $$
declare
  v_start bytea;
  v_type integer;
  v_clock bigint;
begin
  if (select url from public.push_settings) is null then
    return null; -- Not connected yet.
  end if;
  v_start := decode(left(new.payload, 32), 'base64');
  v_type := get_byte(v_start, 1);
  if new.is_urgent then
    v_clock := get_byte(v_start, 18)::bigint * 16777216 + get_byte(v_start, 19) * 65536
      + get_byte(v_start, 20) * 256 + get_byte(v_start, 21);
    if v_type = 5 then
      perform public.push_sos_stored(new.squad_id, new.sender_id, v_clock);
    elsif v_type = 6 then
      perform public.push_sos_answered(new.squad_id, new.sender_id, v_clock);
    elsif v_type = 7 then
      perform public.push_sos_ended(new.squad_id, new.sender_id, v_clock);
    end if;
  elsif v_type in (9, 10, 15, 16) and public.push_has_reader(new.squad_id, new.sender_id, 'message') then
    -- A text, a voice message, the note of a photo and a place. Everything else is silent, also the photo itself (17).
    perform public.queue_push('message', new.squad_id, new.sender_id);
  elsif v_type = 18 and public.push_has_reader(new.squad_id, new.sender_id, 'trek') then
    perform public.queue_push('trek', new.squad_id, new.sender_id);
  end if;
  return null;
exception when others then
  raise log 'notifications: %', sqlerrm; -- The message is stored all the same.
  return null;
end $$;

-- As in notifications.sql. New: the kind trek.
create or replace function public.claim_push()
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
  v_lines jsonb;
begin
  with picked as (
    select id from public.push_queue where next_try_at <= now() and not public.push_is_old(kind, stored_at)
    order by kind in ('message', 'request', 'trek'), id limit 50 for update skip locked
  ), claimed as (
    update public.push_queue q set tries = q.tries + 1, next_try_at = now() + interval '2 minutes'
    from picked where q.id = picked.id returning q.*
  )
  select jsonb_agg(jsonb_build_object(
    'line', c.id, 'kind', c.kind, 'at', floor(extract(epoch from c.stored_at))::bigint,
    'age', floor(extract(epoch from now() - c.stored_at))::integer,
    'to', coalesce((
      select jsonb_agg(jsonb_build_object('user', a.user_id, 'address', a.address))
      from public.push_addresses a
      where not a.user_id = any (c.done) and case
        when c.kind = 'test' then a.user_id = c.sender_id
        when a.user_id = c.sender_id then false
        else exists (
          select 1 from public.squad_members m
          where m.squad_id = c.squad_id and m.user_id = a.user_id and case
            when c.kind = 'request' then m.role in ('creator', 'admin') and exists (
              select 1 from public.squad_requests r where r.squad_id = c.squad_id and r.user_id = c.sender_id
            )
            -- Members cannot read what was stored before they joined.
            when m.joined_at > c.stored_at then false
            when c.kind in ('message', 'trek') then not c.squad_id = any (a.muted)
            when c.kind = 'sos' then not exists (
              select 1 from public.push_sos s
              where s.squad_id = c.squad_id and s.sender_id = c.sender_id and a.user_id = any (s.seen_by)
            )
            when c.is_answer then exists (
              select 1 from public.push_sos s
              where s.squad_id = c.squad_id and s.sender_id = a.user_id
                and s.ended_at is null and s.last_stored_at > now() - interval '48 hours'
            )
            else true
          end
        )
      end
    ), '[]'::jsonb)
  ) order by c.kind in ('message', 'request', 'trek'), c.id) into v_lines from claimed c;
  return coalesce(v_lines, '[]'::jsonb);
end $$;

commit;
