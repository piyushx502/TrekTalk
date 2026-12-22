-- Limits how much each person can store. Run it once, after join-approval.sql: SQL Editor, New query, paste, Run.
-- It deletes nothing. A second run changes nothing: its first command fails.
begin;

-- Who stored a message, and whether it is an SOS. The server fills both in; a phone cannot set or change them. Empty for older messages.
alter table public.squad_messages
  add column sender_id uuid,
  add column is_urgent boolean not null default false;
create index on public.squad_messages (sender_id, is_urgent, created_at);

-- An SOS has its own allowance, so voice can never block it. The second byte of a message is its type:
-- 5 is an SOS, 6 an answer and 7 the end of one. A phone could lie about the type, so SOS messages must be small.
create function public.limit_messages()
returns trigger language plpgsql security definer set search_path = '' as $$
declare
  v_start bytea;
  v_most integer;
begin
  new.sender_id := auth.uid();
  -- One at a time for each person, so that many at once cannot slip through.
  perform pg_advisory_xact_lock(hashtextextended(coalesce(auth.uid()::text, ''), 0));
  if exists (select 1 from public.squad_messages where id = new.id) then
    return new; -- Sent again after a lost answer. The insert then reports that it is already stored.
  end if;
  begin
    v_start := decode(left(new.payload, 4), 'base64');
    new.is_urgent := length(new.payload) <= 400 and length(v_start) >= 2 and get_byte(v_start, 1) between 5 and 7;
  exception when others then
    new.is_urgent := false;
  end;
  v_most := case when new.is_urgent then 300 else 60 end;
  if (
    select count(*) from public.squad_messages
    where sender_id = new.sender_id and is_urgent = new.is_urgent and created_at > now() - interval '1 hour'
  ) >= v_most then
    raise exception 'too many messages';
  end if;
  return new;
end $$;
revoke all on function public.limit_messages() from public, anon, authenticated;
create trigger limit_messages before insert on public.squad_messages
  for each row execute function public.limit_messages();

-- Nobody needs more than a few squads. This keeps one person from filling the database with empty ones.
create function public.limit_squads()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  perform pg_advisory_xact_lock(hashtextextended(new.user_id::text, 1));
  if (select count(*) from public.squad_members where user_id = new.user_id and role = 'creator') >= 20 then
    raise exception 'too many squads';
  end if;
  return new;
end $$;
revoke all on function public.limit_squads() from public, anon, authenticated;
create trigger limit_squads before insert on public.squad_members
  for each row when (new.role = 'creator') execute function public.limit_squads();

commit;
