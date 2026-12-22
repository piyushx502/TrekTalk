-- Approval, admins and removing members. Run it once, after setup.sql: SQL Editor, New query, paste, Run.
-- It deletes all squads made before it. A second run changes nothing: its first command fails.
begin;

alter table public.squads add column key_version integer not null default 1;
delete from public.squads;
alter table public.squads drop column owner_id;

-- "card" is the member's name and public key, "key_grant" is the squad key for this member.
-- Both are locked, and the server cannot open them.
alter table public.squad_members
  add column role text not null check (role in ('creator', 'admin', 'member')),
  add column card text not null check (length(card) <= 400),
  add column key_grant text not null check (length(key_grant) <= 400);
create unique index one_creator on public.squad_members (squad_id) where role = 'creator';

create table public.squad_requests (
  id uuid primary key default gen_random_uuid(),
  squad_id uuid not null references public.squads(id) on delete cascade,
  user_id uuid not null,
  card text not null check (length(card) <= 400),
  created_at timestamptz not null default now(),
  unique (squad_id, user_id)
);
-- Nobody reads or changes requests directly, only through the functions below.
alter table public.squad_requests enable row level security;
revoke all on public.squad_requests from anon, authenticated;

drop function public.create_squad(uuid, text);
drop function public.join_squad(uuid, text);

-- For the other functions only. Locks the squad, so that changes happen one after another.
create function public.lock_squad_as(p_squad_id uuid, p_roles text[])
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_role text;
begin
  perform 1 from public.squads where id = p_squad_id for update;
  if not found then
    raise exception 'invalid squad or secret';
  end if;
  select role into v_role from public.squad_members where squad_id = p_squad_id and user_id = auth.uid();
  if v_role is null then
    raise exception 'not a member';
  end if;
  if not v_role = any (p_roles) then
    raise exception 'not allowed';
  end if;
end $$;

create function public.create_squad(p_squad_id uuid, p_join_secret text, p_card text, p_key text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  insert into public.squads (id, join_secret_hash)
  values (p_squad_id, encode(extensions.digest(p_join_secret, 'sha256'), 'hex'));
  insert into public.squad_members (squad_id, user_id, role, card, key_grant)
  values (p_squad_id, auth.uid(), 'creator', p_card, p_key);
end $$;

-- Frees the caller's place and withdraws their request. The last member to leave deletes the squad.
-- If the creator leaves, the longest-serving admin takes over, or else the longest-serving member.
create or replace function public.leave_squad(p_squad_id uuid)
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_role text;
begin
  perform 1 from public.squads where id = p_squad_id for update;
  delete from public.squad_requests where squad_id = p_squad_id and user_id = auth.uid();
  delete from public.squad_members where squad_id = p_squad_id and user_id = auth.uid() returning role into v_role;
  if v_role is null then
    return;
  end if;
  if not exists (select 1 from public.squad_members where squad_id = p_squad_id) then
    delete from public.squads where id = p_squad_id;
  elsif v_role = 'creator' then
    update public.squad_members set role = 'creator'
    where squad_id = p_squad_id and user_id = (
      select user_id from public.squad_members where squad_id = p_squad_id
      order by (role = 'admin') desc, joined_at, user_id limit 1
    );
  end if;
end $$;

-- Asks to join. A new request replaces the caller's earlier one.
create function public.request_join(p_squad_id uuid, p_join_secret text, p_card text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform 1 from public.squads
  where id = p_squad_id and join_secret_hash = encode(extensions.digest(p_join_secret, 'sha256'), 'hex')
  for update;
  if not found then
    raise exception 'invalid squad or secret';
  end if;
  -- A phone that asks has forgotten the squad, so a place it still holds is given up first.
  perform public.leave_squad(p_squad_id);
  if not exists (select 1 from public.squads where id = p_squad_id) then
    return; -- It was the last member. request_state then says that the squad is gone.
  end if;
  delete from public.squad_requests
  where squad_id = p_squad_id and created_at <= now() - interval '24 hours';
  if (select count(*) from public.squad_requests where squad_id = p_squad_id) >= 10 then
    raise exception 'too many waiting';
  end if;
  insert into public.squad_requests (squad_id, user_id, card) values (p_squad_id, auth.uid(), p_card);
end $$;

-- What became of the caller's request: accepted, waiting or none.
create function public.request_state(p_squad_id uuid, p_join_secret text)
returns text language plpgsql stable security definer set search_path = '' as $$
begin
  if not exists (
    select 1 from public.squads
    where id = p_squad_id and join_secret_hash = encode(extensions.digest(p_join_secret, 'sha256'), 'hex')
  ) then
    raise exception 'invalid squad or secret';
  end if;
  if exists (select 1 from public.squad_members where squad_id = p_squad_id and user_id = auth.uid()) then
    return 'accepted';
  end if;
  if exists (
    select 1 from public.squad_requests
    where squad_id = p_squad_id and user_id = auth.uid() and created_at > now() - interval '24 hours'
  ) then
    return 'waiting';
  end if;
  return 'none';
end $$;

-- Everything a member's phone needs. Only the creator and admins see requests.
create function public.squad_state(p_squad_id uuid)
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
    'key', v_me.key_grant,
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

create function public.accept_request(p_squad_id uuid, p_request_id uuid, p_key_version integer, p_key text)
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_request public.squad_requests;
begin
  perform public.lock_squad_as(p_squad_id, array['creator', 'admin']);
  select * into v_request from public.squad_requests
  where id = p_request_id and squad_id = p_squad_id and created_at > now() - interval '24 hours';
  if v_request.id is null then
    raise exception 'already answered';
  end if;
  if p_key_version is distinct from (select key_version from public.squads where id = p_squad_id) then
    raise exception 'squad changed';
  end if;
  if (select count(*) from public.squad_members where squad_id = p_squad_id) >= 12 then
    raise exception 'squad full';
  end if;
  insert into public.squad_members (squad_id, user_id, role, card, key_grant)
  values (p_squad_id, v_request.user_id, 'member', v_request.card, p_key);
  delete from public.squad_requests where id = p_request_id;
end $$;

create function public.decline_request(p_squad_id uuid, p_request_id uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform public.lock_squad_as(p_squad_id, array['creator', 'admin']);
  delete from public.squad_requests where id = p_request_id and squad_id = p_squad_id;
  if not found then
    raise exception 'already answered';
  end if;
end $$;

-- p_keys holds the new squad key for each remaining member: {"user id": "locked key", ...}
create function public.remove_member(p_squad_id uuid, p_user_id uuid, p_key_version integer, p_keys jsonb)
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_target text;
begin
  perform public.lock_squad_as(p_squad_id, array['creator', 'admin']);
  select role into v_target from public.squad_members where squad_id = p_squad_id and user_id = p_user_id;
  if v_target is null then
    raise exception 'already answered';
  end if;
  if v_target = 'creator' then
    raise exception 'not allowed';
  end if;
  if v_target = 'admin' then
    perform public.lock_squad_as(p_squad_id, array['creator']);
  end if;
  delete from public.squad_members where squad_id = p_squad_id and user_id = p_user_id;
  -- Somebody joined, left or was removed since the keys were made. The phone tries again.
  if p_key_version is distinct from (select key_version from public.squads where id = p_squad_id)
    or (select count(*) from jsonb_object_keys(p_keys)) <>
      (select count(*) from public.squad_members where squad_id = p_squad_id)
    or exists (select 1 from public.squad_members where squad_id = p_squad_id and p_keys ->> user_id::text is null)
  then
    raise exception 'squad changed';
  end if;
  update public.squads set key_version = key_version + 1 where id = p_squad_id;
  update public.squad_members set key_grant = p_keys ->> user_id::text where squad_id = p_squad_id;
end $$;

create function public.set_admin(p_squad_id uuid, p_user_id uuid, p_admin boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform public.lock_squad_as(p_squad_id, array['creator']);
  update public.squad_members set role = case when p_admin then 'admin' else 'member' end
  where squad_id = p_squad_id and user_id = p_user_id and role <> 'creator';
  if not found then
    raise exception 'already answered';
  end if;
end $$;

revoke all on function public.lock_squad_as(uuid, text[]) from public, anon, authenticated;
revoke all on function public.create_squad(uuid, text, text, text) from public, anon;
revoke all on function public.leave_squad(uuid) from public, anon;
revoke all on function public.request_join(uuid, text, text) from public, anon;
revoke all on function public.request_state(uuid, text) from public, anon;
revoke all on function public.squad_state(uuid) from public, anon;
revoke all on function public.accept_request(uuid, uuid, integer, text) from public, anon;
revoke all on function public.decline_request(uuid, uuid) from public, anon;
revoke all on function public.remove_member(uuid, uuid, integer, jsonb) from public, anon;
revoke all on function public.set_admin(uuid, uuid, boolean) from public, anon;
grant execute on function public.create_squad(uuid, text, text, text) to authenticated;
grant execute on function public.leave_squad(uuid) to authenticated;
grant execute on function public.request_join(uuid, text, text) to authenticated;
grant execute on function public.request_state(uuid, text) to authenticated;
grant execute on function public.squad_state(uuid) to authenticated;
grant execute on function public.accept_request(uuid, uuid, integer, text) to authenticated;
grant execute on function public.decline_request(uuid, uuid) to authenticated;
grant execute on function public.remove_member(uuid, uuid, integer, jsonb) to authenticated;
grant execute on function public.set_admin(uuid, uuid, boolean) to authenticated;

select cron.schedule(
  'delete old join requests', '17 * * * *',
  $$delete from public.squad_requests where created_at < now() - interval '24 hours'$$
);

commit;
