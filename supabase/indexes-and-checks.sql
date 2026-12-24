-- Indexes and stricter checks for existing TrekTalk projects.
-- Run once after setup.sql, join-approval.sql, storage-limits.sql and leaving-and-new-members.sql:
-- Supabase dashboard -> SQL Editor -> New query -> paste -> Run.
-- Safe to run more than once. Deletes nothing, and existing app versions keep working.
begin;

-- Speeds up membership RLS, Realtime broadcast checks, and the per-user squad limit trigger.
create index if not exists squad_members_user_id_squad_id_idx
  on public.squad_members (user_id, squad_id);

-- Speeds up the hourly cleanup job for expired join requests.
create index if not exists squad_requests_created_at_idx
  on public.squad_requests (created_at);

-- Byte-length limits (length() counts characters, so multi-byte UTF-8 can store up to 4x as much).
-- Added as separate checks without assuming auto-generated constraint names; valid existing rows pass.
do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'squad_messages_payload_bytes') then
    alter table public.squad_messages
      add constraint squad_messages_payload_bytes check (octet_length(payload) <= 100000);
  end if;
  if not exists (select 1 from pg_constraint where conname = 'squad_members_card_bytes') then
    alter table public.squad_members
      add constraint squad_members_card_bytes check (octet_length(card) <= 400);
  end if;
  if not exists (select 1 from pg_constraint where conname = 'squad_members_key_grant_bytes') then
    alter table public.squad_members
      add constraint squad_members_key_grant_bytes check (octet_length(key_grant) <= 400);
  end if;
  if not exists (select 1 from pg_constraint where conname = 'squad_requests_card_bytes') then
    alter table public.squad_requests
      add constraint squad_requests_card_bytes check (octet_length(card) <= 400);
  end if;
end $$;

-- Reject null/non-object p_keys with 'squad changed' instead of a raw jsonb error.
create or replace function public.remove_member(p_squad_id uuid, p_user_id uuid, p_key_version integer, p_keys jsonb)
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
  if p_keys is null or jsonb_typeof(p_keys) <> 'object'
    or p_key_version is distinct from (select key_version from public.squads where id = p_squad_id)
    or (select count(*) from jsonb_object_keys(p_keys)) <>
      (select count(*) from public.squad_members where squad_id = p_squad_id)
    or exists (select 1 from public.squad_members where squad_id = p_squad_id and p_keys ->> user_id::text is null)
  then
    raise exception 'squad changed';
  end if;
  update public.squads set key_version = key_version + 1 where id = p_squad_id;
  update public.squad_members set key_grant = p_keys ->> user_id::text where squad_id = p_squad_id;
end $$;

create or replace function public.renew_key(p_squad_id uuid, p_key_version integer, p_keys jsonb)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform public.lock_squad_as(p_squad_id, array['creator', 'admin']);
  if not (select key_due from public.squads where id = p_squad_id) then
    raise exception 'already answered';
  end if;
  if p_keys is null or jsonb_typeof(p_keys) <> 'object'
    or p_key_version is distinct from (select key_version from public.squads where id = p_squad_id)
    or (select count(*) from jsonb_object_keys(p_keys)) <>
      (select count(*) from public.squad_members where squad_id = p_squad_id)
    or exists (select 1 from public.squad_members where squad_id = p_squad_id and p_keys ->> user_id::text is null)
  then
    raise exception 'squad changed';
  end if;
  update public.squads set key_version = key_version + 1 where id = p_squad_id;
  update public.squad_members set key_grant = p_keys ->> user_id::text where squad_id = p_squad_id;
end $$;

-- Reject null p_admin instead of silently demoting an admin to member.
create or replace function public.set_admin(p_squad_id uuid, p_user_id uuid, p_admin boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform public.lock_squad_as(p_squad_id, array['creator']);
  if p_admin is null then
    raise exception 'invalid argument';
  end if;
  update public.squad_members set role = case when p_admin then 'admin' else 'member' end
  where squad_id = p_squad_id and user_id = p_user_id and role <> 'creator';
  if not found then
    raise exception 'already answered';
  end if;
end $$;

revoke all on function public.remove_member(uuid, uuid, integer, jsonb) from public, anon;
revoke all on function public.renew_key(uuid, integer, jsonb) from public, anon;
revoke all on function public.set_admin(uuid, uuid, boolean) from public, anon;
grant execute on function public.remove_member(uuid, uuid, integer, jsonb) to authenticated;
grant execute on function public.renew_key(uuid, integer, jsonb) to authenticated;
grant execute on function public.set_admin(uuid, uuid, boolean) to authenticated;

commit;
