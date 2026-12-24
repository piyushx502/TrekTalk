-- Notifications while the app is closed: who can be woken, who muted what, and a queue that starts the program
-- send-notifications. Run it once, after chat.sql: SQL Editor, New query, paste, Run.
-- It deletes nothing, and older versions of the app keep working. A second run changes nothing: its first command fails.
-- Nothing is sent until connect_notifications was called. The steps are in docs/phone-tests.md.
--
-- The most important rule: storing an SOS or a message never fails and never waits because of anything in this file.
-- Every trigger catches its own errors and gives up after 0.2 seconds if something else holds a row.
begin;

do $$
begin
  if to_regclass('public.push_addresses') is not null then
    raise exception 'This file was run before. Nothing was changed.';
  end if;
  if to_regclass('public.squad_old_keys') is null then
    raise exception 'Run chat.sql first. Nothing was changed.';
  end if;
end $$;

-- Lets the database start the program. If it cannot be switched on here, everything else still works, and
-- connect_notifications says what to do.
do $$
begin
  create extension if not exists pg_net with schema extensions;
exception when others then
  raise notice 'pg_net is missing: %', sqlerrm;
end $$;

-- One address for each phone. Google calls it the Firebase installation ID. The muted squads are here too, so that a
-- muted message does not wake the phone.
create table public.push_addresses (
  user_id uuid primary key,
  address text not null unique check (octet_length(address) between 1 and 1000),
  muted uuid[] not null default '{}',
  renewed_at timestamptz not null default now()
);
create index push_addresses_renewed_at_idx on public.push_addresses (renewed_at);

-- What still has to be sent. Who gets it is decided only when it is sent. "done" has those who need no further try.
create table public.push_queue (
  id bigint generated always as identity primary key,
  kind text not null check (kind in ('sos', 'sos_news', 'message', 'request', 'test')),
  squad_id uuid,
  sender_id uuid not null,
  -- Somebody saw an SOS. Only the person who needs help is told.
  is_answer boolean not null default false,
  stored_at timestamptz not null default now(),
  next_try_at timestamptz not null default now(),
  tries integer not null default 0,
  done uuid[] not null default '{}'
);
create index push_queue_next_try_at_idx on public.push_queue (next_try_at);
create index push_queue_squad_id_idx on public.push_queue (squad_id, sender_id);

-- A phone in need stores its SOS again and again. This remembers when the others were last woken for it.
create table public.push_sos (
  squad_id uuid not null,
  sender_id uuid not null,
  started_at timestamptz not null default now(),
  last_stored_at timestamptz not null default now(),
  last_signal_at timestamptz,
  ended_at timestamptz,
  -- The clock of the sender's phone at "I am safe".
  ended_clock bigint,
  is_repeated boolean not null default false,
  seen_by uuid[] not null default '{}',
  primary key (squad_id, sender_id)
);
create index push_sos_last_stored_at_idx on public.push_sos (last_stored_at);

create table public.push_tests (
  user_id uuid not null,
  tested_at timestamptz not null default now()
);
create index push_tests_user_id_idx on public.push_tests (user_id, tested_at);

-- One row. The secret is made here and read by the program itself, so nobody ever has to copy or see it.
create table public.push_settings (
  only_row boolean primary key default true check (only_row),
  url text,
  secret text not null,
  checked_at timestamptz,
  sent_at timestamptz,
  problem text,
  problem_at timestamptz
);
insert into public.push_settings (secret) values (encode(extensions.gen_random_bytes(32), 'hex'));

-- No policy: phones reach these tables only through the functions below.
alter table public.push_addresses enable row level security;
alter table public.push_queue enable row level security;
alter table public.push_sos enable row level security;
alter table public.push_tests enable row level security;
alter table public.push_settings enable row level security;
revoke all on public.push_addresses, public.push_queue, public.push_sos, public.push_tests, public.push_settings
  from public, anon, authenticated, service_role;

-- What phones may call

-- Stores or replaces the caller's one address. If another user had it, the phone has signed in again as a new user.
create function public.set_push_address(p_address text, p_muted uuid[])
returns void language plpgsql security definer set search_path = '' as $$
begin
  if p_address is null or octet_length(p_address) not between 1 and 1000 then
    raise exception 'invalid address' using errcode = 'check_violation';
  end if;
  -- One at a time for each address, so that two users cannot both take it.
  perform pg_advisory_xact_lock(hashtextextended(p_address, 2));
  delete from public.push_addresses where address = p_address and user_id <> auth.uid();
  insert into public.push_addresses as a (user_id, address, muted)
  values (auth.uid(), p_address, array(
    -- Only squads the caller is in, so the list cannot grow without end.
    select squad_id from public.squad_members where user_id = auth.uid() and squad_id = any (p_muted)
  ))
  on conflict (user_id) do update set address = excluded.address, muted = excluded.muted, renewed_at = now();
end $$;

create function public.delete_push_address()
returns void language sql security definer set search_path = '' as $$
  delete from public.push_addresses where user_id = auth.uid()
$$;

-- For the triggers and jobs. Starts the program. pg_net does that only after everything is stored.
create function public.start_push(p_check boolean default false)
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_settings public.push_settings;
begin
  select * into v_settings from public.push_settings;
  if v_settings.url is not null then
    perform net.http_post(
      url := v_settings.url,
      body := jsonb_build_object('check', p_check),
      headers := jsonb_build_object('Content-Type', 'application/json', 'x-push-secret', v_settings.secret),
      timeout_milliseconds := 10000
    );
  end if;
end $$;

-- "Send a test alarm to this phone". At most 5 in 10 minutes.
create function public.send_test_alarm()
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform pg_advisory_xact_lock(hashtextextended(auth.uid()::text, 3));
  if not exists (select 1 from public.push_addresses where user_id = auth.uid()) then
    raise exception 'no address';
  end if;
  if (select url from public.push_settings) is null then
    raise exception 'notifications not connected';
  end if;
  if (
    select count(*) from public.push_tests where user_id = auth.uid() and tested_at > now() - interval '10 minutes'
  ) >= 5 then
    raise exception 'too many tests';
  end if;
  insert into public.push_tests (user_id) values (auth.uid());
  insert into public.push_queue (kind, sender_id) values ('test', auth.uid());
  begin
    perform public.start_push();
  exception when others then
    raise log 'notifications: %', sqlerrm; -- The job tries again within a minute.
  end;
end $$;

-- What happens after something was stored

-- True if anybody could be woken. Saves starts of the program while nobody in a squad has an address.
create function public.push_has_reader(p_squad_id uuid, p_sender_id uuid, p_kind text)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.squad_members m join public.push_addresses a on a.user_id = m.user_id
    where m.squad_id = p_squad_id and m.user_id <> p_sender_id
      and (p_kind <> 'request' or m.role in ('creator', 'admin'))
      and (p_kind <> 'message' or not p_squad_id = any (a.muted))
  )
$$;

-- Puts one line into the queue and starts the program.
create function public.queue_push(p_kind text, p_squad_id uuid, p_sender_id uuid, p_is_answer boolean default false)
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_is_started boolean;
begin
  -- Many messages at once need one start: the program for the first one takes them all. An SOS always starts its own.
  v_is_started := p_kind in ('message', 'request') and exists (
    select 1 from public.push_queue
    where kind in ('message', 'request') and tries = 0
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

-- The number of the alarm that is due so many seconds after the start of an SOS: 0 at once, then one every 5 minutes
-- in the first half hour, then one every half hour.
create function public.sos_alarm_number(p_seconds double precision)
returns integer language sql immutable set search_path = '' as $$
  select (least(floor(p_seconds / 300), 6) + floor(greatest(p_seconds - 1800, 0) / 1800))::integer
$$;

-- An SOS was stored, for the first time or again. The server cannot open it and does not know which SOS it is. A person
-- can have only one at a time, and "I am safe" ends it. After an hour without a sign it counts as a new one.
create function public.push_sos_stored(p_squad_id uuid, p_sender_id uuid, p_clock bigint)
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_sos public.push_sos;
begin
  insert into public.push_sos (squad_id, sender_id) values (p_squad_id, p_sender_id) on conflict do nothing;
  select * into v_sos from public.push_sos where squad_id = p_squad_id and sender_id = p_sender_id for update;
  if v_sos.ended_at > now() - interval '1 minute' and p_clock < v_sos.ended_clock then
    return; -- Sent before "I am safe" and overtaken by it.
  end if;
  if v_sos.ended_at is not null or v_sos.last_stored_at < now() - interval '1 hour' then
    v_sos.started_at := now();
    v_sos.last_signal_at := null;
    v_sos.is_repeated := true;
    v_sos.seen_by := '{}';
  end if;
  update public.push_sos set started_at = v_sos.started_at, last_stored_at = now(), ended_at = null, ended_clock = null,
    last_signal_at = v_sos.last_signal_at, is_repeated = v_sos.is_repeated, seen_by = v_sos.seen_by
  where squad_id = p_squad_id and sender_id = p_sender_id;

  if (
    v_sos.last_signal_at is null
    or public.sos_alarm_number(extract(epoch from now() - v_sos.started_at))
      > public.sos_alarm_number(extract(epoch from v_sos.last_signal_at - v_sos.started_at))
  ) and exists (
    select 1 from public.squad_members m join public.push_addresses a on a.user_id = m.user_id
    where m.squad_id = p_squad_id and m.user_id <> p_sender_id and not m.user_id = any (v_sos.seen_by)
  ) then
    update public.push_sos set last_signal_at = now() where squad_id = p_squad_id and sender_id = p_sender_id;
    -- The new signal takes the place of one that Google did not take for everybody yet.
    delete from public.push_queue where kind = 'sos' and squad_id = p_squad_id and sender_id = p_sender_id;
    perform public.queue_push('sos', p_squad_id, p_sender_id);
    return;
  end if;

  -- A signal that Google did not take yet is as new as this message, because the SOS still goes on.
  update public.push_queue set stored_at = now() where kind = 'sos' and squad_id = p_squad_id and sender_id = p_sender_id;
  if exists (
    select 1 from public.push_queue
    where kind = 'sos' and squad_id = p_squad_id and sender_id = p_sender_id and next_try_at <= now()
  ) then
    perform public.start_push();
  end if;
end $$;

-- "I have seen this". The server does not know whose SOS was seen. Only if one alone goes on in the squad, its alarm
-- stops for this person. When in doubt it keeps ringing.
create function public.push_sos_answered(p_squad_id uuid, p_sender_id uuid, p_clock bigint)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if (
    select count(*) from public.push_sos
    where squad_id = p_squad_id and sender_id <> p_sender_id
      and ended_at is null and last_stored_at > now() - interval '48 hours'
  ) = 1 then
    -- An answer from before this SOS belongs to an earlier one. A phone's clock may be slow by up to 2 minutes, but
    -- only if there was no earlier one.
    update public.push_sos set seen_by = array_append(seen_by, p_sender_id)
    where squad_id = p_squad_id and sender_id <> p_sender_id
      and ended_at is null and last_stored_at > now() - interval '48 hours'
      and p_clock >= extract(epoch from started_at) - (case when is_repeated then 0 else 120 end)
      and not p_sender_id = any (seen_by);
  end if;
  if exists (
    select 1 from public.push_sos s join public.push_addresses a on a.user_id = s.sender_id
    where s.squad_id = p_squad_id and s.sender_id <> p_sender_id and s.ended_at is null
  ) then
    perform public.queue_push('sos_news', p_squad_id, p_sender_id, true);
  end if;
end $$;

-- "I am safe". An alarm that was not sent yet is out of date.
create function public.push_sos_ended(p_squad_id uuid, p_sender_id uuid, p_clock bigint)
returns void language plpgsql security definer set search_path = '' as $$
begin
  update public.push_sos set ended_at = now(), ended_clock = p_clock
  where squad_id = p_squad_id and sender_id = p_sender_id;
  delete from public.push_queue where kind = 'sos' and squad_id = p_squad_id and sender_id = p_sender_id;
  if public.push_has_reader(p_squad_id, p_sender_id, 'sos_news') then
    perform public.queue_push('sos_news', p_squad_id, p_sender_id);
  end if;
end $$;

-- The start of a message is readable: byte 1 is its type, bytes 18 to 21 are the clock of the phone when it was made.
create function public.push_after_message()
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
  elsif v_type in (9, 10) and public.push_has_reader(new.squad_id, new.sender_id, 'message') then
    -- 9 is a text and 10 a voice message in the chat. Everything else is silent.
    perform public.queue_push('message', new.squad_id, new.sender_id);
  end if;
  return null;
exception when others then
  raise log 'notifications: %', sqlerrm; -- The message is stored all the same.
  return null;
end $$;
create trigger push_after_message after insert on public.squad_messages
  for each row execute function public.push_after_message();

create function public.push_after_request()
returns trigger language plpgsql security definer set search_path = '' set lock_timeout = '200ms' as $$
begin
  if (select url from public.push_settings) is not null
    and public.push_has_reader(new.squad_id, new.user_id, 'request')
  then
    perform public.queue_push('request', new.squad_id, new.user_id);
  end if;
  return null;
exception when others then
  raise log 'notifications: %', sqlerrm;
  return null;
end $$;
create trigger push_after_request after insert on public.squad_requests
  for each row execute function public.push_after_request();

-- Whoever leaves their last squad, or is removed from it, cannot be woken any more.
create function public.push_after_leaving()
returns trigger language plpgsql security definer set search_path = '' set lock_timeout = '200ms' as $$
begin
  if exists (select 1 from public.squad_members where user_id = old.user_id) then
    update public.push_addresses set muted = array_remove(muted, old.squad_id)
    where user_id = old.user_id and old.squad_id = any (muted);
  else
    delete from public.push_addresses where user_id = old.user_id;
  end if;
  return null;
exception when others then
  raise log 'notifications: %', sqlerrm; -- The daily job deletes the address later.
  return null;
end $$;
create trigger push_after_leaving after delete on public.squad_members
  for each row execute function public.push_after_leaving();

-- What only the program may call

create function public.push_secret()
returns text language sql stable security definer set search_path = '' as $$
  select secret from public.push_settings
$$;

-- An SOS is out of date after 1 hour and a test after 10 minutes, the rest after 1 day.
create function public.push_is_old(p_kind text, p_stored_at timestamptz)
returns boolean language sql stable set search_path = '' as $$
  select p_stored_at < now() - case p_kind
    when 'sos' then interval '1 hour' when 'test' then interval '10 minutes' else interval '1 day' end
$$;

-- Hands out up to 50 lines, SOS first, with everybody who gets a signal at this moment. If the program breaks off, the
-- lines are free again after 2 minutes.
create function public.claim_push()
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
  v_lines jsonb;
begin
  with picked as (
    select id from public.push_queue where next_try_at <= now() and not public.push_is_old(kind, stored_at)
    order by kind in ('message', 'request'), id limit 50 for update skip locked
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
            when c.kind = 'message' then not c.squad_id = any (a.muted)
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
  ) order by c.kind in ('message', 'request'), c.id) into v_lines from claimed c;
  return coalesce(v_lines, '[]'::jsonb);
end $$;

-- What became of the lines. p_failed: [{"line": 1, "wait": 0}], lines to try again, and the seconds Google asked to wait.
-- p_done: [{"line": 1, "user": "..."}], those of the failed lines who need no further try.
-- p_dead: [{"user": "...", "address": "..."}], addresses that Google does not know any more.
create function public.finish_push(
  p_lines bigint[], p_failed jsonb, p_done jsonb, p_dead jsonb, p_sent integer, p_problem text
)
returns void language plpgsql security definer set search_path = '' as $$
begin
  delete from public.push_addresses a using jsonb_to_recordset(p_dead) as d ("user" uuid, address text)
  where a.user_id = d."user" and a.address = d.address;
  delete from public.push_queue where id = any (p_lines)
    and not exists (select 1 from jsonb_to_recordset(p_failed) as f (line bigint) where f.line = id);
  update public.push_queue q set
    done = q.done || array(select d."user" from jsonb_to_recordset(p_done) as d (line bigint, "user" uuid) where d.line = q.id),
    next_try_at = now() + greatest(
      make_interval(secs => least(greatest(f.wait, 0), 3600)),
      case when q.kind = 'sos' then least(interval '5 seconds' * 2 ^ least(q.tries - 1, 10), interval '1 minute')
        else least(interval '30 seconds' * 2 ^ least(q.tries - 1, 10), interval '15 minutes') end
    )
  from jsonb_to_recordset(p_failed) as f (line bigint, wait integer) where q.id = f.line;
  update public.push_settings set
    sent_at = case when p_sent > 0 then now() else sent_at end,
    problem = left(p_problem, 200),
    problem_at = case when p_problem is null then null else now() end;
end $$;

-- The answer to the check that connect_notifications starts. Null means that everything works.
create function public.push_checked(p_problem text)
returns void language sql security definer set search_path = '' as $$
  update public.push_settings set checked_at = now(), problem = left(p_problem, 200),
    problem_at = case when p_problem is null then null else now() end
$$;

-- What only the owner calls, in the SQL Editor

-- Connects the program by its address and makes a new secret. Can be repeated at any time.
create function public.connect_notifications(p_url text)
returns text language plpgsql security definer set search_path = '' as $$
declare
  v_url text := rtrim(btrim(p_url, E' \t\r\n"'''), '/');
begin
  -- The secret goes to this address, so nothing but a Supabase program is accepted.
  if v_url is null or v_url !~ '^https://[a-z0-9]+\.supabase\.co/functions/v1/[a-zA-Z0-9_-]+$' then
    raise exception 'This is not the address of the program. It looks like https://….supabase.co/functions/v1/send-notifications. Nothing was changed.';
  end if;
  if to_regnamespace('net') is null then
    raise exception 'pg_net is missing. Choose Database, Extensions, look for pg_net and switch it on. Nothing was changed.';
  end if;
  update public.push_settings set url = v_url, secret = encode(extensions.gen_random_bytes(32), 'hex'),
    checked_at = null, problem = null, problem_at = null;
  perform public.start_push(true);
  return 'Connected. Wait 20 seconds, then run the check.';
end $$;

-- Jobs

-- Every minute: starts the program, but only if lines are left. New ones have 10 seconds, because they started it.
create function public.start_waiting_push()
returns void language plpgsql security definer set search_path = '' as $$
begin
  delete from public.push_queue where public.push_is_old(kind, stored_at);
  if exists (
    select 1 from public.push_queue
    where next_try_at <= now() and (tries > 0 or stored_at < now() - interval '10 seconds')
  ) then
    perform public.start_push();
  end if;
end $$;
select cron.schedule('send waiting notifications', '* * * * *', 'select public.start_waiting_push()');

-- Every day: addresses that were not renewed for 270 days or belong to nobody in a squad, and what is not needed any more.
-- The server notes each run of a job. Those of the job above would add up to half a million a year.
create function public.clean_push()
returns void language plpgsql security definer set search_path = '' as $$
begin
  delete from public.push_addresses a where a.renewed_at < now() - interval '270 days' or (
    a.renewed_at < now() - interval '1 day'
    and not exists (select 1 from public.squad_members m where m.user_id = a.user_id)
  );
  delete from public.push_tests where tested_at < now() - interval '1 hour';
  delete from public.push_sos where last_stored_at < now() - interval '48 hours';
  begin
    delete from cron.job_run_details where start_time < now() - interval '2 days'
      and jobid in (select jobid from cron.job where jobname = 'send waiting notifications');
  exception when others then
    raise log 'notifications: %', sqlerrm;
  end;
end $$;
select cron.schedule('clean up notifications', '47 3 * * *', 'select public.clean_push()');

-- Who may call what. Supabase would otherwise let everybody call every function.
do $$
declare
  v_function regprocedure;
begin
  for v_function in
    select oid::regprocedure from pg_proc where pronamespace = 'public'::regnamespace and proname in (
      'set_push_address', 'delete_push_address', 'send_test_alarm', 'start_push', 'push_has_reader', 'queue_push',
      'sos_alarm_number', 'push_sos_stored', 'push_sos_answered', 'push_sos_ended', 'push_after_message',
      'push_after_request', 'push_after_leaving', 'push_secret', 'push_is_old', 'claim_push', 'finish_push',
      'push_checked', 'connect_notifications', 'start_waiting_push', 'clean_push'
    )
  loop
    execute format('revoke all on function %s from public, anon, authenticated, service_role', v_function);
  end loop;
end $$;
grant execute on function public.set_push_address(text, uuid[]) to authenticated;
grant execute on function public.delete_push_address() to authenticated;
grant execute on function public.send_test_alarm() to authenticated;
grant execute on function public.push_secret() to service_role;
grant execute on function public.claim_push() to service_role;
grant execute on function public.finish_push(bigint[], jsonb, jsonb, jsonb, integer, text) to service_role;
grant execute on function public.push_checked(text) to service_role;

commit;
