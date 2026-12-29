-- A picture for each person. Run it once, after clean-up.sql: SQL Editor, New query, paste, Run.
-- The phones lock it, so nobody can read it here. It deletes nothing, and older versions of the app keep working.
-- A second run changes nothing: its first command fails.
begin;

do $$
begin
  if to_regclass('public.member_pictures') is not null then
    raise exception 'This file was run before. Nothing was changed.';
  end if;
  if to_regprocedure('public.clean_up()') is null then
    raise exception 'Run clean-up.sql first. Nothing was changed.';
  end if;
end $$;

-- If something else holds the list of members, the file gives up instead of waiting, because an SOS would wait
-- behind it.
set local lock_timeout = '3s';
do $$
begin
  lock table public.squad_members in share row exclusive mode;
exception when lock_not_available then
  raise exception 'The database is busy. Nothing was changed. Wait a minute and run this file again.';
end $$;

-- Each new picture gets a number that was never used, so a phone cannot take a new one for one it has.
create sequence public.picture_versions;
revoke all on sequence public.picture_versions from public, anon, authenticated;

-- One picture for each person in each squad. Whoever leaves or is removed takes it along, and so does a squad that is
-- deleted.
create table public.member_pictures (
  squad_id uuid not null,
  user_id uuid not null,
  picture text not null check (octet_length(picture) between 1 and 24000),
  version bigint not null,
  primary key (squad_id, user_id),
  foreign key (squad_id, user_id) references public.squad_members (squad_id, user_id) on delete cascade
);
-- No policy: phones reach it only through the functions below.
alter table public.member_pictures enable row level security;
revoke all on public.member_pictures from public, anon, authenticated;

-- A phone sets only its own picture. An empty text removes it. Returns its number, or 0 without one.
create function public.set_my_picture(p_squad_id uuid, p_picture text)
returns bigint language plpgsql security definer set search_path = '' as $$
declare
  v_version bigint;
begin
  if not exists (select 1 from public.squad_members where squad_id = p_squad_id and user_id = auth.uid()) then
    raise exception 'not a member';
  end if;
  if coalesce(p_picture, '') = '' then
    delete from public.member_pictures where squad_id = p_squad_id and user_id = auth.uid();
    return 0;
  end if;
  v_version := nextval('public.picture_versions');
  insert into public.member_pictures (squad_id, user_id, picture, version)
  values (p_squad_id, auth.uid(), p_picture, v_version)
  on conflict (squad_id, user_id) do update set picture = excluded.picture, version = excluded.version;
  return v_version;
end $$;
revoke all on function public.set_my_picture(uuid, text) from public, anon;
grant execute on function public.set_my_picture(uuid, text) to authenticated;

-- The picture of one member, for the members of the same squad. Null if there is none.
create function public.member_picture(p_squad_id uuid, p_user_id uuid)
returns jsonb language plpgsql stable security definer set search_path = '' as $$
begin
  if not exists (select 1 from public.squad_members where squad_id = p_squad_id and user_id = auth.uid()) then
    raise exception 'not a member';
  end if;
  return (
    select jsonb_build_object('picture', picture, 'version', version)
    from public.member_pictures where squad_id = p_squad_id and user_id = p_user_id
  );
end $$;
revoke all on function public.member_picture(uuid, uuid) from public, anon;
grant execute on function public.member_picture(uuid, uuid) to authenticated;

-- As in clean-up.sql. New: portraits.
create or replace function public.squad_state(p_squad_id uuid)
returns jsonb language plpgsql stable security definer set search_path = '' as $$
declare
  v_squad public.squads;
  v_me public.squad_members;
  v_look text;
  v_picture_version integer;
begin
  select * into v_squad from public.squads where id = p_squad_id;
  if v_squad.id is null then
    raise exception 'invalid squad or secret';
  end if;
  select * into v_me from public.squad_members where squad_id = p_squad_id and user_id = auth.uid();
  if v_me.user_id is null then
    raise exception 'not a member';
  end if;
  -- Never the picture itself, because it is large.
  select look, case when picture is not null then picture_version end into v_look, v_picture_version
  from public.squad_looks where squad_id = p_squad_id;
  return jsonb_build_object(
    'photos', true,
    'me', v_me.user_id,
    'key_version', v_squad.key_version,
    'key_due', v_squad.key_due,
    'key', v_me.key_grant,
    'keys', (
      select coalesce(jsonb_agg(jsonb_build_object('version', key_version, 'key', key_grant) order by key_version desc), '[]'::jsonb)
      from public.squad_old_keys
      where squad_id = p_squad_id and user_id = v_me.user_id and replaced_at > now() - interval '15 days'
    ),
    'look', v_look,
    'picture_version', coalesce(v_picture_version, 0),
    -- Which members have a picture, and its number. Never the picture itself. An older phone does not look at it.
    'portraits', (
      select coalesce(jsonb_object_agg(user_id, version), '{}'::jsonb)
      from public.member_pictures where squad_id = p_squad_id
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
