import { afterAll, beforeEach, describe, expect, test } from "bun:test";
import { randomUUID } from "node:crypto";
import { as, ask, type Database, FILES, forPc, newSquad, open, read, rows, store } from "./server";

const SOS = 5, TEXT = 9, VOICE = 10, PHOTO = 17;
const [ravi, meera, anil, stranger] = ["1", "2", "3", "4"].map((n) => `${n.repeat(8)}-0000-4000-8000-000000000000`);
const BEFORE = FILES.slice(0, FILES.indexOf("clean-up.sql"));
const OLD_JOBS = ["delete old join requests", "delete old squad keys", "delete old squad messages", "delete old stored sizes"];

const { PGlite } = await import("@electric-sql/pglite");
const { pgcrypto } = await import("@electric-sql/pglite/contrib/pgcrypto");
const first = await open(BEFORE);
const old = await first.dumpDataDir("none");
await first.close();

let db: Database & { close(): Promise<void> };
let squad: string;
beforeEach(async () => {
  await db?.close();
  db = await PGlite.create({ loadDataDir: old, extensions: { pgcrypto } });
  squad = await newSquad(db, ravi, [meera, anil]);
});
afterAll(() => db.close());

const refused = async (work: Promise<unknown>) => work.then(() => "allowed", (e) => String(e.message));
const run = (on: Database = db) => on.exec(forPc(read("clean-up.sql")));
const jobs = () => rows(db, "select jobname, schedule, command from cron.job order by jobname");
const cleanUp = () => db.exec("select public.clean_up()");
const count = async (table: string) => (await rows(db, `select count(*)::integer as n from ${table}`))[0].n;

describe("the file", () => {
  test("stops when run twice or before photos.sql, and changes nothing", async () => {
    await run();
    const before = await jobs();
    expect(await refused(run())).toContain("This file was run before");
    await db.exec("rollback");
    expect(await jobs()).toEqual(before);

    const early = await open(BEFORE.slice(0, -1));
    expect(await refused(run(early))).toContain("Run photos.sql first");
    await early.exec("rollback");
    expect((await rows(early, "select 1 from cron.job")).length).toBe(6);
    await early.close();
  });

  test("puts one job in the place of four, and leaves the others alone", async () => {
    const before = await jobs();
    expect(before.length).toBe(6);
    await run();
    const after = await jobs();
    expect(after.map(({ jobname }) => jobname)).toEqual(["clean up notifications", "clean up squads", "send waiting notifications"]);
    const kept = (list: any[]) => list.filter(({ jobname }) => jobname !== "clean up squads" && !OLD_JOBS.includes(jobname));
    expect(kept(after)).toEqual(kept(before));
    expect(after.find(({ jobname }) => jobname === "send waiting notifications").schedule).toBe("* * * * *");
  });

  test("changes no function but squad_state, and neither tables, triggers, rules nor rights", async () => {
    const functions = () => rows(db, `
      select proname, prosrc, proacl::text, prosecdef, provolatile, proconfig::text from pg_proc
      where pronamespace = 'public'::regnamespace and proname <> 'clean_up' order by proname, oid`);
    const rest = () => rows(db, `
      select tgname as name, pg_get_triggerdef(oid) || tgenabled::text as what from pg_trigger where not tgisinternal
      union all select policyname, concat(tablename, cmd, roles, qual, with_check) from pg_policies
      union all select indexname, indexdef from pg_indexes where schemaname = 'public'
      union all select relname, relacl::text || relrowsecurity from pg_class where relnamespace = 'public'::regnamespace
      order by 1, 2`);
    const [before, others] = [await functions(), await rest()];
    await run();
    const after = await functions();
    expect(await rest()).toEqual(others);
    expect(after.filter((f, i) => JSON.stringify(f) !== JSON.stringify(before[i])).map(({ proname }) => proname)).toEqual(["squad_state"]);
    const { prosrc: _, ...rights } = after.find(({ proname }) => proname === "squad_state");
    expect(before.find(({ proname }) => proname === "squad_state")).toMatchObject(rights);
  });

  test("the owner's checks say yes everywhere, before and after", async () => {
    const page = (await Bun.file(`${import.meta.dir}/../../docs/phone-tests.md`).text()).replaceAll("\r", "");
    const no = async (title: string, least: number) => {
      const query = page.split(`## The database file for ${title}\n`)[1].split("```sql\n")[1].split("```")[0];
      const lines = await rows(db, query);
      expect(lines.length).toBeGreaterThanOrEqual(least);
      return lines.filter(({ active }) => active !== "yes").map(({ checked }) => checked);
    };
    expect(await no("the chat", 6)).toEqual([]);
    expect((await no("the clean-up", 5)).length).toBe(4); // The minute job is there already.
    await run();
    expect(await no("the chat", 6)).toEqual([]);
    expect(await no("the clean-up", 5)).toEqual([]);
  });

  test("phones and the program cannot start the clean-up", async () => {
    await run();
    for (const role of ["anon", "authenticated", "service_role"]) {
      expect(await refused(as(db, ravi, "select public.clean_up()", [], role))).toContain("permission denied");
    }
  });
});

test("squad_state gives everybody the same answer as before", async () => {
  const state = (user: string, room = squad) =>
    as(db, user, "select public.squad_state($1)::text as s", [room]).then(([{ s }]) => s, (e) => String(e.message));
  const steps: [string, () => Promise<unknown>][] = [
    ["new", async () => {}],
    ["an admin", () => as(db, ravi, "select public.set_admin($1, $2, true)", [squad, meera])],
    ["a request", () => ask(db, squad, stranger)],
    ["a look", () => as(db, ravi, "select public.set_look($1, 'look', null)", [squad])],
    ["a picture", () => as(db, ravi, "select public.set_look($1, 'look 2', 'picture')", [squad])],
    ["no picture again", () => as(db, ravi, "select public.set_look($1, 'look 3', '')", [squad])],
    ["somebody left", () => as(db, anil, "select public.leave_squad($1)", [squad])],
    ["a new key", async () => as(db, ravi, "select public.renew_key($1, (select ($2::jsonb ->> 'key_version')::integer), $3)",
      [squad, await state(ravi), JSON.stringify({ [ravi]: "new 1", [meera]: "new 2" })])],
  ];
  const source = async () => (await rows(db, "select pg_get_functiondef('public.squad_state(uuid)'::regprocedure) as f"))[0].f;
  const before = await source();
  await run();
  const after = await source();
  expect(after).not.toBe(before);
  const seen = new Set<string>();
  for (const [name, step] of steps) {
    await step();
    const answers: string[][] = [];
    for (const version of [before, after]) {
      await db.exec(version);
      answers.push([await state(ravi), await state(meera), await state(anil), await state(stranger), await state(ravi, randomUUID())]);
    }
    expect(answers[1], name).toEqual(answers[0]);
    expect(answers[1].slice(3)).toEqual(["not a member", "invalid squad or secret"]);
    seen.add(answers[1][0]);
  }
  expect(seen.size).toBe(steps.length); // Each step really changed the answer.
  expect(JSON.parse([...seen].at(-1)!).keys.length).toBe(1);
});

describe("the clean-up", () => {
  /** One thing of each kind that is just too old, and one that is not yet. */
  async function fill() {
    for (const type of [SOS, TEXT, VOICE, PHOTO]) for (let i = 0; i < 2; i++) await store(db, ravi, squad, type);
    await db.exec(`
      delete from public.stored_sizes;
      alter table public.squad_messages disable trigger user;
      with aged as (select id, row_number() over (partition by get_byte(decode(left(payload, 4), 'base64'), 1) order by id) as n from public.squad_messages)
      update public.squad_messages m set created_at = now() - interval '15 days' + (case when n = 1 then -1 else 1 end) * interval '1 minute'
        from aged where aged.id = m.id;
      alter table public.squad_messages enable trigger user;
      insert into public.squad_requests (squad_id, user_id, card, created_at) values
        ('${squad}', '${stranger}', 'old', now() - interval '24 hours 1 minute'),
        ('${squad}', '${randomUUID()}', 'new', now() - interval '23 hours 59 minutes');
      insert into public.squad_old_keys (squad_id, user_id, key_version, key_grant, replaced_at) values
        ('${squad}', '${ravi}', 101, 'old', now() - interval '15 days 1 minute'),
        ('${squad}', '${ravi}', 102, 'new', now() - interval '14 days 23 hours');
      insert into public.stored_sizes (squad_id, sender_id, is_written, day, bytes) values
        ('${squad}', '${ravi}', true, (now() at time zone 'utc')::date - 16, 1),
        ('${squad}', '${ravi}', true, (now() at time zone 'utc')::date - 15, 2);
      insert into cron.job_run_details select jobid, now() - interval '49 hours' from cron.job
        union all select jobid, now() - interval '47 hours' from cron.job;
    `);
  }
  const left = async () => ({
    messages: await count("public.squad_messages"), requests: await count("public.squad_requests"),
    keys: (await rows(db, "select key_version as v from public.squad_old_keys where key_version > 100")).map(({ v }) => v),
    sizes: (await rows(db, "select bytes::integer as b from public.stored_sizes")).map(({ b }) => b),
    runs: await count("cron.job_run_details"),
  });

  test("deletes what is too old and nothing else", async () => {
    await run();
    await fill();
    expect(await left()).toMatchObject({ messages: 8, requests: 2, runs: 6 });
    await cleanUp();
    const after = { messages: 4, requests: 1, keys: [102], sizes: [2], runs: 3 };
    expect(await left()).toEqual(after);
    await cleanUp();
    expect(await left()).toEqual(after);
  });

  test("does the same as the four jobs before it", async () => {
    await fill();
    for (const { command } of (await jobs()).filter(({ jobname }) => OLD_JOBS.includes(jobname))) await db.exec(command);
    const { runs, ...before } = await left();
    expect(before).toEqual({ messages: 4, requests: 1, keys: [102], sizes: [2] });
  });

  test("goes on if one part fails", async () => {
    await run();
    const parts = ["public.squad_messages", "public.squad_requests", "public.squad_old_keys", "public.stored_sizes", "cron.job_run_details"];
    await fill();
    await db.exec(`create function public.fail() returns trigger language plpgsql as $$ begin raise exception 'broken'; end $$`);
    const start = await Promise.all(parts.map(count));
    for (const broken of parts) {
      await db.exec("begin");
      await db.exec(`create trigger fail before delete on ${broken} for each row execute function public.fail()`);
      await cleanUp();
      for (let i = 0; i < parts.length; i++) {
        const now = await count(parts[i]);
        if (parts[i] === broken) expect(now).toBe(start[i]);
        else expect(now).toBeLessThan(start[i]);
      }
      await db.exec("rollback");
    }
  });
});
