-- One clean-up an hour instead of four, a short list of job runs, and less reading for what phones ask most often.
-- Run it once, after photos.sql: SQL Editor, New query, paste, Run.
-- It deletes nothing by itself, and older versions of the app keep working. A second run changes nothing: its first
-- command fails. The job that tries notifications again every minute stays as it is, because an SOS may need it.
begin;

do $$
begin
  if to_regprocedure('public.clean_up()') is not null then
    raise exception 'This file was run before. Nothing was changed.';
  end if;
  if not exists (
    select 1 from pg_attribute
    where attrelid = to_regclass('public.squad_messages') and attname = 'is_photo' and not attisdropped
  ) then
    raise exception 'Run photos.sql first. Nothing was changed.';
  end if;
end $$;

-- Every hour: deletes what is too old. If one part fails, the others still run, and the next hour tries again.
create function public.clean_up()
returns void language plpgsql set search_path = '' as $$
begin
  begin
    delete from public.squad_messages where created_at < now() - interval '15 days';
  exception when others then
    raise warning 'clean-up of messages: %', sqlerrm;
  end;
  begin
    delete from public.squad_requests where created_at < now() - interval '24 hours';
  exception when others then
    raise warning 'clean-up of requests: %', sqlerrm;
  end;
  begin
    -- Counted from the day the key was replaced, because messages locked with it can be that new.
    delete from public.squad_old_keys where replaced_at < now() - interval '15 days';
  exception when others then
    raise warning 'clean-up of old keys: %', sqlerrm;
  end;
  begin
    delete from public.stored_sizes where day < (now() at time zone 'utc')::date - 15;
  exception when others then
    raise warning 'clean-up of sizes: %', sqlerrm;
  end;
  begin
    -- The server notes each run of a job and never deletes the notes itself.
    delete from cron.job_run_details where start_time < now() - interval '2 days';
  exception when others then
    raise warning 'clean-up of job runs: %', sqlerrm;
  end;
end $$;
revoke all on function public.clean_up() from public, anon, authenticated, service_role;

select cron.unschedule(jobname) from cron.job where jobname in (
  'delete old squad messages', 'delete old join requests', 'delete old squad keys', 'delete old stored sizes'
);
select cron.schedule('clean up squads', '7 * * * *', 'select public.clean_up()');

-- As in photos.sql, with the same answer. New: the squad and its look are read once and not several times.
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
