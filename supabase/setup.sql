-- TrekTalk database setup. Run it once in a new Supabase project: SQL Editor, New query, paste, Run.

create extension if not exists pgcrypto with schema extensions;
create extension if not exists pg_cron with schema pg_catalog;

create table public.squads (
  id uuid primary key,
  owner_id uuid not null,
  join_secret_hash text not null,
  created_at timestamptz not null default now()
);

create table public.squad_members (
  squad_id uuid not null references public.squads(id) on delete cascade,
  user_id uuid not null,
  joined_at timestamptz not null default now(),
  primary key (squad_id, user_id)
);

alter table public.squads enable row level security;
alter table public.squad_members enable row level security;
revoke all on public.squads from anon, authenticated;
revoke all on public.squad_members from anon, authenticated;

grant select on public.squad_members to authenticated;
create policy "read own membership" on public.squad_members
  for select to authenticated
  using (user_id = (select auth.uid()));

-- The creator registers the squad. Only a hash of the join secret is stored.
create function public.create_squad(p_squad_id uuid, p_join_secret text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  insert into public.squads (id, owner_id, join_secret_hash)
  values (p_squad_id, auth.uid(), encode(extensions.digest(p_join_secret, 'sha256'), 'hex'));
  insert into public.squad_members (squad_id, user_id) values (p_squad_id, auth.uid());
end $$;

-- Members can always reconnect, also when the squad is full.
create function public.join_squad(p_squad_id uuid, p_join_secret text)
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_hash text;
begin
  -- "for update" makes simultaneous joins wait, so the 12-member cap holds
  select join_secret_hash into v_hash from public.squads where id = p_squad_id for update;
  if v_hash is null or v_hash <> encode(extensions.digest(p_join_secret, 'sha256'), 'hex') then
    raise exception 'invalid squad or secret';
  end if;
  if exists (select 1 from public.squad_members where squad_id = p_squad_id and user_id = auth.uid()) then
    return;
  end if;
  if (select count(*) from public.squad_members where squad_id = p_squad_id) >= 12 then
    raise exception 'squad full';
  end if;
  insert into public.squad_members (squad_id, user_id) values (p_squad_id, auth.uid());
end $$;

-- Frees the caller's place. The last member to leave deletes the squad and its messages.
create function public.leave_squad(p_squad_id uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform 1 from public.squads where id = p_squad_id for update;
  delete from public.squad_members where squad_id = p_squad_id and user_id = auth.uid();
  if found and not exists (select 1 from public.squad_members where squad_id = p_squad_id) then
    delete from public.squads where id = p_squad_id;
  end if;
end $$;

revoke all on function public.create_squad(uuid, text) from public, anon;
revoke all on function public.join_squad(uuid, text) from public, anon;
revoke all on function public.leave_squad(uuid) from public, anon;
grant execute on function public.create_squad(uuid, text) to authenticated;
grant execute on function public.join_squad(uuid, text) to authenticated;
grant execute on function public.leave_squad(uuid) to authenticated;

-- Encrypted voice clips and SOS, kept for phones that were offline
create table public.squad_messages (
  id uuid primary key,
  squad_id uuid not null references public.squads(id) on delete cascade,
  payload text not null check (length(payload) <= 100000),
  created_at timestamptz not null default now()
);
create index on public.squad_messages (squad_id, created_at);
create index on public.squad_messages (created_at);
alter table public.squad_messages enable row level security;
revoke all on public.squad_messages from anon, authenticated;
grant select on public.squad_messages to authenticated;
grant insert (id, squad_id, payload) on public.squad_messages to authenticated;

create policy "members read messages" on public.squad_messages
  for select to authenticated
  using (exists (
    select 1 from public.squad_members m
    where m.squad_id = squad_messages.squad_id and m.user_id = (select auth.uid())
  ));
create policy "members add messages" on public.squad_messages
  for insert to authenticated
  with check (exists (
    select 1 from public.squad_members m
    where m.squad_id = squad_messages.squad_id and m.user_id = (select auth.uid())
  ));

select cron.schedule(
  'delete old squad messages', '7 * * * *',
  $$delete from public.squad_messages where created_at < now() - interval '24 hours'$$
);

-- Only members can receive or send on their squad's live channel
create policy "squad members can receive" on realtime.messages
  for select to authenticated
  using (
    realtime.messages.extension in ('broadcast')
    and exists (
      select 1 from public.squad_members m
      where m.user_id = (select auth.uid())
        and 'squad:' || m.squad_id::text = (select realtime.topic())
    )
  );
create policy "squad members can send" on realtime.messages
  for insert to authenticated
  with check (
    realtime.messages.extension in ('broadcast')
    and exists (
      select 1 from public.squad_members m
      where m.user_id = (select auth.uid())
        and 'squad:' || m.squad_id::text = (select realtime.topic())
    )
  );
