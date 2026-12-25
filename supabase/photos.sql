-- Room for photos and places in the squad chat: photos have their own allowance, so they never use up the space of
-- voice messages, and places count as written. Run it once, after notifications.sql: SQL Editor, New query, paste, Run.
-- It deletes nothing, and older versions of the app keep working. A second run changes nothing: its first command fails.
begin;

do $$
begin
  if exists (
    select 1 from pg_attribute
    where attrelid = to_regclass('public.squad_messages') and attname = 'is_photo' and not attisdropped
  ) then
    raise exception 'This file was run before. Nothing was changed.';
  end if;
  if to_regclass('public.push_addresses') is null then
    raise exception 'Run notifications.sql first. Nothing was changed.';
  end if;
end $$;

-- Nothing can be stored until this file is finished, which takes a moment. If something else holds a table, the file
-- gives up instead of waiting, because an SOS would wait behind it. The order is that of a phone that stores a message,
-- so that the two cannot block each other.
set local lock_timeout = '3s';
do $$
begin
  lock table public.squad_messages, public.stored_sizes in access exclusive mode;
exception when lock_not_available then
  raise exception 'The database is busy. Nothing was changed. Wait a minute and run this file again.';
end $$;

-- Whether a message is a photo. The server fills it in, like is_written. What was stored before this file
-- stays as it is: photos and places from before count as voice until they are deleted.
alter table public.squad_messages add column is_photo boolean not null default false;

-- Photos are counted apart. What is counted already stays as it is. The table has only a few lines for each person, so
-- the new key is made at once.
alter table public.stored_sizes add column is_photo boolean not null default false;
alter table public.stored_sizes
  drop constraint stored_sizes_pkey,
  add constraint stored_sizes_pkey primary key (squad_id, sender_id, is_written, is_photo, day);

-- Four allowances for each person and hour, so that none can use up another. The second byte of a message is its type:
--   SOS, 300: types 5 to 7, at most 400 characters.
--   Written, 200: types 9 (text), 11 (reaction), 12 (read), 13 (deleted), 14 (trek), 15 (the note that there is a photo,
--     with its words) and 16 (place), at most 6,000 characters.
--   Photos, 40: type 17, at most 125,000 characters.
--   Voice, 60: everything else, also types that do not exist yet.
-- A phone could lie about the type. A message that is too large for its type therefore counts as voice.
-- 1,000 characters need at most 4,000 bytes. With the note of a photo, the reply, the name and the lock that is at most
-- 5,528 characters of Base64. A photo has at most 90,000 bytes, which are 120,068 characters with the lock.
--
-- On top of that, what is stored at one time has a limit, in million bytes:
--              one person   one squad   everybody
--   Voice          16          45       300 with photos and written
--   Photos         12          30       300 with voice and written
--   Written         4          15       350 with voice and photos
-- Together that is 32 for a person and 90 for a squad. SOS is not counted and never refused by these limits. People who
-- store at the same moment do not wait for each other, so a limit can be passed by the few messages of that moment.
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
  new.is_written := coalesce(v_type in (9, 11, 12, 13, 14, 15, 16) and octet_length(new.payload) <= 6000, false);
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

-- As in notifications.sql. New: the note of a photo and a place wake phones, like a text.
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
  end if;
  return null;
exception when others then
  raise log 'notifications: %', sqlerrm; -- The message is stored all the same.
  return null;
end $$;

-- As in chat.sql. New: photos, so that a phone knows that this file was run.
create or replace function public.squad_state(p_squad_id uuid)
returns jsonb language plpgsql stable security definer set search_path = '' as $$
declare
  v_me public.squad_members;
begin
  if not exists (select 1 from public.squads where id = p_squad_id) then
    raise exception 'invalid squad or secret';
  end if;
  select * into v_me from public.squad_members where squad_id = p_squad_id and user_id = auth.uid();
  if v_me.user_id is null then
    raise exception 'not a member';
  end if;
  return jsonb_build_object(
    'photos', true,
    'me', v_me.user_id,
    'key_version', (select key_version from public.squads where id = p_squad_id),
    'key_due', (select key_due from public.squads where id = p_squad_id),
    'key', v_me.key_grant,
    'keys', (
      select coalesce(jsonb_agg(jsonb_build_object('version', key_version, 'key', key_grant) order by key_version desc), '[]'::jsonb)
      from public.squad_old_keys
      where squad_id = p_squad_id and user_id = v_me.user_id and replaced_at > now() - interval '15 days'
    ),
    'look', (select look from public.squad_looks where squad_id = p_squad_id),
    'picture_version', coalesce(
      (select picture_version from public.squad_looks where squad_id = p_squad_id and picture is not null), 0
    ),
    'members', (
      select jsonb_agg(jsonb_build_object('user_id', user_id, 'role', role, 'card', card) order by joined_at, user_id)
      from public.squad_members where squad_id = p_squad_id
    ),
    'requests', case when v_me.role = 'member' then '[]'::jsonb else (
      select coalesce(jsonb_agg(jsonb_build_object('id', id, 'card', card) order by created_at, id), '[]'::jsonb)
      from public.squad_requests
      where squad_id = p_squad_id and created_at > now() - interval '24 hours'
    ) end
  );
end $$;

commit;
