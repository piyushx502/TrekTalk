-- A name, a colour and a picture for each squad. Run it once, after leaving-and-new-members.sql: SQL Editor, New query, paste, Run.
-- They are locked by the phones, so nobody can read them here. It deletes nothing, and older versions of the app keep
-- working. A second run changes nothing: its first command fails.
begin;

do $$
begin
  if to_regprocedure('public.set_look(uuid, text, text)') is not null then
    raise exception 'This file was run before. Nothing was changed.';
  end if;
  if to_regprocedure('public.renew_key(uuid, integer, jsonb)') is null then
    raise exception 'Run setup.sql, join-approval.sql, storage-limits.sql and leaving-and-new-members.sql first. Nothing was changed.';
  end if;
end $$;

-- In a table of its own, so that reading a squad never drags its picture along.
create table public.squad_looks (
  squad_id uuid primary key references public.squads (id) on delete cascade,
  look text not null check (octet_length(look) <= 400),
  picture text check (octet_length(picture) <= 24000),
  picture_version integer not null default 0
);
-- No policy: phones reach it only through the functions below.
alter table public.squad_looks enable row level security;
revoke all on public.squad_looks from public, anon, authenticated;

-- p_picture: null keeps the picture, an empty text removes it.
create function public.set_look(p_squad_id uuid, p_look text, p_picture text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform public.lock_squad_as(p_squad_id, array['creator', 'admin']);
  insert into public.squad_looks as l (squad_id, look, picture, picture_version)
  values (p_squad_id, p_look, nullif(p_picture, ''), case when p_picture is null then 0 else 1 end)
  on conflict (squad_id) do update set
    look = excluded.look,
    picture = case when p_picture is null then l.picture else excluded.picture end,
    picture_version = l.picture_version + case when p_picture is null then 0 else 1 end;
end $$;
revoke all on function public.set_look(uuid, text, text) from public, anon;
grant execute on function public.set_look(uuid, text, text) to authenticated;

-- What the members see of their squad. picture_version is 0 without a picture.
create function public.squad_look(p_squad_id uuid)
returns jsonb language plpgsql stable security definer set search_path = '' as $$
begin
  if not exists (select 1 from public.squad_members where squad_id = p_squad_id and user_id = auth.uid()) then
    raise exception 'not a member';
  end if;
  return (
    select jsonb_build_object('look', look, 'picture', picture,
      'picture_version', case when picture is null then 0 else picture_version end)
    from public.squad_looks where squad_id = p_squad_id
  );
end $$;
revoke all on function public.squad_look(uuid) from public, anon;
grant execute on function public.squad_look(uuid) to authenticated;

-- Everything a member's phone needs. Only the creator and admins see requests. New: look and
-- picture_version, without the picture itself.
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
