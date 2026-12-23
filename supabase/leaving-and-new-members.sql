-- A new key after somebody leaves, and no old messages for new members. Run it once, after storage-limits.sql: SQL Editor, New query, paste, Run.
-- It deletes nothing, and older versions of the app keep working. A second run changes nothing: its first command fails.
begin;

do $$
begin
  if to_regprocedure('public.renew_key(uuid, integer, jsonb)') is not null then
    raise exception 'This file was run before. Nothing was changed.';
  end if;
  if to_regprocedure('public.remove_member(uuid, uuid, integer, jsonb)') is null
    or to_regprocedure('public.limit_messages()') is null
  then
    raise exception 'Run setup.sql, join-approval.sql and storage-limits.sql first. Nothing was changed.';
  end if;
end $$;

-- True when somebody has left who still knows the squad key. The creator or an admin then makes a new key.
alter table public.squads add column key_due boolean not null default false;

-- Any new key also ends that, for example when somebody else is removed.
create function public.key_is_new()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  new.key_due := false;
  return new;
end $$;
revoke all on function public.key_is_new() from public, anon, authenticated;
create trigger key_is_new before update on public.squads
  for each row when (new.key_version <> old.key_version) execute function public.key_is_new();

-- Frees the caller's place and withdraws their request. The last member to leave deletes the squad.
-- If the creator leaves, the longest-serving admin takes over, or else the longest-serving member.
-- New: the members who stay need a new key.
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
    return;
  end if;
  update public.squads set key_due = true where id = p_squad_id;
  if v_role = 'creator' then
    update public.squad_members set role = 'creator'
    where squad_id = p_squad_id and user_id = (
      select user_id from public.squad_members where squad_id = p_squad_id
      order by (role = 'admin') desc, joined_at, user_id limit 1
    );
  end if;
end $$;

-- Everything a member's phone needs. Only the creator and admins see requests. New: key_due.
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

-- The new key after somebody left. p_keys holds it for each member: {"user id": "locked key", ...}
create function public.renew_key(p_squad_id uuid, p_key_version integer, p_keys jsonb)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform public.lock_squad_as(p_squad_id, array['creator', 'admin']);
  -- Another phone was faster, or this one sends again after a lost answer.
  if not (select key_due from public.squads where id = p_squad_id) then
    raise exception 'already answered';
  end if;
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
revoke all on function public.renew_key(uuid, integer, jsonb) from public, anon;
grant execute on function public.renew_key(uuid, integer, jsonb) to authenticated;

-- Members get only what was stored since they joined. Today's members keep everything since their own joining.
alter policy "members read messages" on public.squad_messages
  using (exists (
    select 1 from public.squad_members m
    where m.squad_id = squad_messages.squad_id and m.user_id = (select auth.uid())
      and m.joined_at <= squad_messages.created_at
  ));

commit;
