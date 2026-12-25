// What happens when several phones and programs work at the same moment. PGlite has only one connection, so this needs
// a real, empty PostgreSQL 17 on this PC: DATABASE_URL=postgres://postgres@localhost:5499/postgres bun several-at-once.ts
import { SQL } from "bun";
import { randomUUID } from "node:crypto";
import { FILES, forPc, message, PROGRAM, read } from "./server";

const url = process.env.DATABASE_URL ?? "";
if (!/@(localhost|127\.0\.0\.1)[:/]/.test(url)) throw new Error("Only for a database on this PC.");
const owner = new SQL(url, { max: 1 });
await owner.unsafe(read("tests/stand-ins.sql"));
// photos.sql is run further below, while phones are storing.
for (const file of FILES.filter((file) => file !== "photos.sql")) await owner.unsafe(forPc(read(file)));
await owner.close();
const sql = new SQL(url, { max: 30 });
await sql`select public.connect_notifications(${PROGRAM})`;

const as = (user: string, work: (t: any) => Promise<unknown>) => sql.begin(async (t) => {
  await t`select set_config('test.user', ${user}, true)`;
  await t.unsafe("set local role authenticated");
  return await work(t);
});
const store = (user: string, squad: string, type: number, size?: number) =>
  as(user, (t) => t`insert into public.squad_messages (id, squad_id, payload) values (${randomUUID()}, ${squad}, ${message(type, undefined, size)})`);
const count = async (table: string) => (await sql.unsafe(`select count(*)::integer as n from public.${table}`))[0].n;
const expect = (what: string, is: boolean) => {
  console.log(`${is ? "ok" : "WRONG"}  ${what}`);
  if (!is) process.exitCode = 1;
};
const timed = async (work: Promise<unknown>) => {
  const start = performance.now();
  await work;
  return performance.now() - start;
};

const users = Array.from({ length: 12 }, () => randomUUID());
const squad = randomUUID();
await as(users[0], (t) => t`select public.create_squad(${squad}, 'secret', 'card', 'key')`);
for (const user of users.slice(1)) {
  await sql`insert into public.squad_members (squad_id, user_id, role, card, key_grant) values (${squad}, ${user}, 'member', 'card', 'key')`;
}
for (const user of users) await as(user, (t) => t`select public.set_push_address(${"address " + user}, null)`);

// Everything of the notifications is locked by somebody else, for as long as they like.
const hold = async (command: string) => {
  let release!: () => void;
  const held = new Promise<void>((done) => { release = done; });
  let isHeld!: () => void;
  const ready = new Promise<void>((done) => { isHeld = done; });
  const work = sql.begin(async (t) => {
    await t.unsafe(command);
    isHeld();
    await held;
  });
  await ready;
  return async () => { release(); await work; };
};
for (const table of ["push_settings", "push_queue", "push_sos", "push_addresses"]) {
  const release = await hold(`lock table public.${table} in access exclusive mode`);
  const before = await count("squad_messages");
  const sos = await timed(store(users[1], squad, 5));
  const text = await timed(store(users[1], squad, 9));
  await release();
  expect(`${table} is blocked: stored after ${sos.toFixed(0)} and ${text.toFixed(0)} ms`,
    sos < 600 && text < 600 && await count("squad_messages") === before + 2);
}

// photos.sql while phones store and read. First something else holds a table: the file gives up, and an SOS waits only so long.
const photos = async () => {
  const one = new SQL(url, { max: 1 });
  try {
    return await one.unsafe(read("photos.sql")).then(() => "done", (e: Error) => e.message);
  } finally {
    await one.close();
  }
};
for (const table of ["squad_messages", "stored_sizes"]) {
  const release = await hold(`lock table public.${table} in row exclusive mode`);
  const answer = photos();
  await Bun.sleep(300);
  const sos = await timed(store(users[2], squad, 5));
  expect(`${table} is held: the file says "${await answer}", an SOS waited ${sos.toFixed(0)} ms`,
    (await answer).startsWith("The database is busy") && sos < 4_000);
  await release();
}
{
  const before = await count("squad_messages");
  let isOver = false;
  let stored = 0;
  let slowest = 0;
  const problems: string[] = [];
  const phones = users.map(async (user, i) => {
    for (let n = 0; !isOver && n < 50; n++) {
      const type = [5, 9, 10, 17][(n + i) % 4];
      await timed(store(user, squad, type, type === 5 ? 60 : 3_000)).then(
        (time) => { stored++; slowest = Math.max(slowest, time); }, (e) => { problems.push(e.message); });
      await as(user, (t) => t`select id from public.squad_messages where squad_id = ${squad} order by created_at limit 5`);
    }
  });
  await Bun.sleep(150);
  let answer = "";
  const time = await timed(photos().then((said) => { answer = said; }));
  await Bun.sleep(150);
  isOver = true;
  await Promise.all(phones);
  expect(`photos.sql under load: ${answer} in ${time.toFixed(0)} ms, ${stored} stored meanwhile, the slowest in ${slowest.toFixed(0)} ms, ${problems.length} problems ${problems[0] ?? ""}`,
    answer === "done" && problems.length === 0 && await count("squad_messages") === before + stored);
  const [{ wrong }] = await sql`
    select count(*)::integer as wrong from (
      select squad_id, sender_id, is_written, is_photo, sum(public.stored_size(payload)) as bytes
      from public.squad_messages where not is_urgent group by 1, 2, 3, 4
    ) m full join (
      select squad_id, sender_id, is_written, is_photo, sum(bytes) as bytes from public.stored_sizes group by 1, 2, 3, 4
    ) s using (squad_id, sender_id, is_written, is_photo) where m.bytes is distinct from s.bytes`;
  expect("nothing was counted wrongly while the file ran", wrong === 0);
}

// Many photos of one person at once: 40 are stored, and the SOS and text of the same moment as well.
await sql.unsafe("delete from public.squad_messages");
const many = Array.from({ length: 60 }, () => store(users[3], squad, 17, 90_050));
const [sosTime, textTime] = await Promise.all([timed(store(users[3], squad, 5)), timed(store(users[3], squad, 9))]);
const refusals = (await Promise.allSettled(many)).filter((r) => r.status === "rejected").length;
const [{ kept }] = await sql`select count(*)::integer as kept from public.squad_messages where is_photo`;
expect(`60 photos at once: ${kept} stored, ${refusals} refused, SOS after ${sosTime.toFixed(0)} and text after ${textTime.toFixed(0)} ms`,
  kept === 40 && refusals === 20);
// A photo that is just being stored holds up neither an SOS nor a text nor a voice message of the same person.
{
  let release!: () => void;
  const held = new Promise<void>((done) => { release = done; });
  let isHeld!: () => void;
  const ready = new Promise<void>((done) => { isHeld = done; });
  const work = as(users[4], async (t) => {
    await t`insert into public.squad_messages (id, squad_id, payload) values (${randomUUID()}, ${squad}, ${message(17)})`;
    isHeld();
    await held;
  });
  await ready;
  const times = [];
  for (const type of [5, 9, 15, 10]) times.push(Math.round(await timed(store(users[4], squad, type))));
  release();
  await work;
  expect(`while a photo is being stored: SOS, text, note and voice after ${times.join(", ")} ms`, times.every((time) => time < 600));
}

// Twelve phones at the same moment.
await sql.unsafe("delete from public.squad_messages; delete from public.push_queue; delete from public.push_sos; delete from net.calls");
const all = users.flatMap((user) => [5, 9, 6, 9, 7].map((type) => store(user, squad, type)));
const time = await timed(Promise.all(all));
expect(`60 at once are stored in ${time.toFixed(0)} ms`, await count("squad_messages") === 60);

// Several programs share the lines without sending one twice.
await sql.unsafe("delete from public.push_queue");
await sql`insert into public.push_queue (kind, squad_id, sender_id) select 'message', ${squad}, ${users[0]} from generate_series(1, 200)`;
const taken = (await Promise.all(Array.from({ length: 8 }, () => sql`select public.claim_push() as lines`)))
  .flatMap(([row]: any) => row.lines.map((line: any) => line.line));
expect(`8 programs took ${taken.length} lines, none twice`, taken.length === new Set(taken).size && taken.length === 200);

// Two users with the same address.
const results = await Promise.allSettled(users.map((user) => as(user, (t) => t`select public.set_push_address('the same', null)`)));
const owners = (await sql`select count(*)::integer as n from public.push_addresses where address = 'the same'`)[0].n;
expect(`12 users take one address: ${results.filter((r) => r.status === "fulfilled").length} answered, ${owners} has it`,
  owners === 1 && results.every((r) => r.status === "fulfilled"));

await sql.close();
