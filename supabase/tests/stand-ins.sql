-- What Supabase has and a plain database does not. Only for the tests on the PC.
create role anon nologin;
create role authenticated nologin;
create role service_role nologin bypassrls;
create schema extensions;
create schema auth;
create schema realtime;
create schema cron;
create schema net;
grant usage on schema public, auth, realtime, extensions to anon, authenticated, service_role;
-- As in Supabase: everybody gets everything that is not taken away.
alter default privileges in schema public grant all on tables to anon, authenticated, service_role;
alter default privileges in schema public grant all on functions to anon, authenticated, service_role;

create function auth.uid() returns uuid language sql stable as $$
  select nullif(current_setting('test.user', true), '')::uuid
$$;

create table realtime.messages (extension text);
create function realtime.topic() returns text language sql stable as $$ select ''::text $$;

create table cron.job (
  jobid bigint generated always as identity, jobname text unique, schedule text, command text, active boolean default true
);
create table cron.job_run_details (jobid bigint, start_time timestamptz);
create function cron.schedule(p_name text, p_schedule text, p_command text) returns bigint language sql as $$
  insert into cron.job (jobname, schedule, command) values (p_name, p_schedule, p_command)
  on conflict (jobname) do update set schedule = excluded.schedule, command = excluded.command returning jobid
$$;

create function cron.unschedule(p_name text) returns boolean language plpgsql as $$
begin
  delete from cron.job where jobname = p_name;
  if not found then
    raise exception 'could not find valid entry for job %', p_name;
  end if;
  return true;
end $$;

-- Notes the calls instead of making them. They are gone if the storing is undone, as with the real one.
create table net.calls (id bigint generated always as identity, url text, body jsonb, headers jsonb);
create function net.http_post(
  url text, body jsonb default '{}', params jsonb default '{}', headers jsonb default '{}',
  timeout_milliseconds integer default 2000
) returns bigint language sql as $$
  insert into net.calls (url, body, headers) values (url, body, headers) returning id
$$;
