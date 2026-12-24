-- Room for the squad chat: messages stay 15 days, voice messages of 1 minute fit, written messages have their own
-- allowance, chat and voice can never fill the database, and older squad keys are kept. Run it once, after squad-looks.sql and indexes-and-checks.sql:
-- SQL Editor, New query, paste, Run.
-- It deletes nothing, and older versions of the app keep working. A second run changes nothing: its first command fails.
begin;

do $$
begin
  if to_regclass('public.squad_old_keys') is not null then
    raise exception 'This file was run before. Nothing was changed.';
  end if;
  if to_regprocedure('public.set_look(uuid, text, text)') is null then
    raise exception 'Run setup.sql, join-approval.sql, storage-limits.sql, leaving-and-new-members.sql and squad-looks.sql first. Nothing was changed.';
  end if;
  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.squad_messages'::regclass and conname = 'squad_messages_payload_bytes'
  ) then
    raise exception 'Run indexes-and-checks.sql first. Nothing was changed.';
  end if;
end $$;

-- The same name as in setup.sql, so this replaces the clean-up after 24 hours.
select cron.schedule(
  'delete old squad messages', '7 * * * *',
  $$delete from public.squad_messages where created_at < now() - interval '15 days'$$
);

-- A voice message of 1 minute needs about 170,000 characters. The name of the rule stays the same: indexes-and-checks.sql
-- may be run again, and would otherwise bring the old limit back.
do $$
declare
  v_name name;
begin
  for v_name in
    select c.conname from pg_constraint c
    join pg_attribute a on a.attrelid = c.conrelid and c.conkey = array[a.attnum]
    where c.conrelid = 'public.squad_messages'::regclass and c.contype = 'c' and a.attname = 'payload'
  loop
    execute format('alter table public.squad_messages drop constraint %I', v_name);
  end loop;
end $$;
alter table public.squad_messages
  add constraint squad_messages_payload_bytes check (octet_length(payload) <= 200000);

-- Whether a message counts as written. The server fills it in, like sender_id and is_urgent.
alter table public.squad_messages add column is_written boolean not null default false;

-- Deleted messages leave gaps that new ones fill. This clears the gaps early, so that the table grows little beyond
-- what is in it. Long messages are kept in a side table, which has the same setting.
alter table public.squad_messages set (
  autovacuum_vacuum_scale_factor = 0.02,
  toast.autovacuum_vacuum_scale_factor = 0.02
);

-- How much each person has stored in each squad on each day, without SOS. limit_messages adds to it together with the
-- message, or not at all, and nothing is ever taken off, so it cannot drift. A day counts until its messages are gone.
-- It has no link to the squads on purpose: deleting a squad must not let somebody start again from zero.
create table public.stored_sizes (
  squad_id uuid not null,
  sender_id uuid not null,
  is_written boolean not null,
  day date not null,
  bytes bigint not null,
  primary key (squad_id, sender_id, is_written, day)
);
create index stored_sizes_sender_id_idx on public.stored_sizes (sender_id);
-- No policy: phones never reach it.
alter table public.stored_sizes enable row level security;
revoke all on public.stored_sizes from public, anon, authenticated;

-- The space a message takes: its text, 5% for cutting long ones into pieces, and 400 bytes for the row and its indexes.
create function public.stored_size(p_payload text)
returns bigint language sql immutable set search_path = '' as $$
  select octet_length(p_payload)::bigint * 21 / 20 + 400
$$;
revoke all on function public.stored_size(text) from public, anon, authenticated;

-- What is stored already counts too.
insert into public.stored_sizes (squad_id, sender_id, is_written, day, bytes)
select squad_id, sender_id, false, (created_at at time zone 'utc')::date, sum(public.stored_size(payload))
from public.squad_messages where not is_urgent and sender_id is not null
group by 1, 2, 4;

select cron.schedule(
  'delete old stored sizes', '37 * * * *',
  $$delete from public.stored_sizes where day < (now() at time zone 'utc')::date - 15$$
);

-- Three allowances for each person and hour, so that none can use up another. The second byte of a message is its type:
--   SOS, 300: types 5 to 7, at most 400 characters.
--   Written, 200: types 9 (text), 11 (reaction), 12 (read), 13 (deleted) and 14 (trek), at most 6,000 characters.
--   Voice, 60: everything else, also types that do not exist yet.
-- A phone could lie about the type. A message that is too large for its type therefore counts as voice.
-- 1,000 characters need at most 4,000 bytes. With the reply and the lock they stay below 6,000 characters of Base64.
--
-- On top of that, what is stored at one time has a limit, in million bytes:
--              one person   one squad   everybody
--   Voice          16          45          300
--   Written         4          15       350 with voice
-- Together that is 20 for a person and 60 for a squad. SOS is not counted and never refused by these limits. People who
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
  new.is_written := coalesce(v_type in (9, 11, 12, 13, 14) and octet_length(new.payload) <= 6000, false);
  -- One at a time for each person and allowance, so that many at once cannot slip through. An SOS waits for nothing else.
  perform pg_advisory_xact_lock(hashtextextended(
    coalesce(auth.uid()::text, '') || case when new.is_urgent then ' sos' when new.is_written then ' written' else ' voice' end, 0
  ));
  if exists (select 1 from public.squad_messages where id = new.id) then
    -- Sent again after a lost answer. Refused here, because the insert would first write the message and leave a gap.
    raise exception 'already stored' using errcode = 'unique_violation';
  end if;
  v_most := case when new.is_urgent then 300 when new.is_written then 200 else 60 end;
  if (
    select count(*) from public.squad_messages
    where sender_id = new.sender_id and is_urgent = new.is_urgent and is_written = new.is_written
      and created_at > now() - interval '1 hour'
  ) >= v_most then
    raise exception 'too many messages';
  end if;
  if new.is_urgent or v_size is null then
    return new;
  end if;
  if (
    select coalesce(sum(bytes), 0) from public.stored_sizes
    where sender_id = new.sender_id and is_written = new.is_written and day >= v_today - 15
  ) + v_size > (case when new.is_written then 4000000 else 16000000 end)
    or (
      select coalesce(sum(bytes), 0) from public.stored_sizes
      where squad_id = new.squad_id and is_written = new.is_written and day >= v_today - 15
    ) + v_size > (case when new.is_written then 15000000 else 45000000 end)
    or (
      select coalesce(sum(bytes), 0) from public.stored_sizes where day >= v_today - 15
    ) + v_size > (case when new.is_written then 350000000 else 300000000 end)
  then
    raise exception 'too many messages';
  end if;
  insert into public.stored_sizes as s (squad_id, sender_id, is_written, day, bytes)
  values (new.squad_id, new.sender_id, new.is_written, v_today, v_size)
  on conflict (squad_id, sender_id, is_written, day) do update set bytes = s.bytes + excluded.bytes;
  return new;
end $$;

-- The squad keys that each member had before the current one, still locked for that member. A phone that was offline
-- during a change needs them for the messages from before it. They go away with the member's place in the squad.
create table public.squad_old_keys (
  squad_id uuid not null,
  user_id uuid not null,
  key_version integer not null,
  key_grant text not null check (octet_length(key_grant) <= 400),
  replaced_at timestamptz not null default now(),
  primary key (squad_id, user_id, key_version),
  foreign key (squad_id, user_id) references public.squad_members (squad_id, user_id) on delete cascade
);
-- No policy: phones reach it only through squad_state.
alter table public.squad_old_keys enable row level security;
revoke all on public.squad_old_keys from public, anon, authenticated;

-- Every change of the key first raises the version of the squad and then replaces the key of each member. At this
-- moment the members therefore still have their old key. Somebody who is being removed has no place any more.
create function public.keep_old_keys()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  insert into public.squad_old_keys (squad_id, user_id, key_version, key_grant)
  select squad_id, user_id, old.key_version, key_grant from public.squad_members where squad_id = new.id;
  return null;
end $$;
revoke all on function public.keep_old_keys() from public, anon, authenticated;
create trigger keep_old_keys after update on public.squads
  for each row when (new.key_version <> old.key_version) execute function public.keep_old_keys();

-- Counted from the day the key was replaced, because messages locked with it can be that new.
select cron.schedule(
  'delete old squad keys', '27 * * * *',
  $$delete from public.squad_old_keys where replaced_at < now() - interval '15 days'$$
);

-- Everything a member's phone needs. Only the creator and admins see requests. New: keys, the older keys of the caller,
-- the newest first.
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
