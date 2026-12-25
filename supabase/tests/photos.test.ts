import { afterAll, beforeEach, describe, expect, test } from "bun:test";
import { randomUUID } from "node:crypto";
import {
  as, connect, type Database, FILES, forPc, joinSquad, message, newSquad, open, pass, read, rows, setAddress, store,
} from "./server";

const SOS = 5, SEEN = 6, SAFE = 7, TALK = 4, TEXT = 9, VOICE = 10, NOTE = 15, PLACE = 16, PHOTO = 17;
const [ravi, meera, anil, stranger] = ["1", "2", "3", "4"].map((n) => `${n.repeat(8)}-0000-4000-8000-000000000000`);
const BEFORE = FILES.slice(0, FILES.indexOf("photos.sql"));

/** The largest photo of the app with its lock, and what it counts. */
const LARGEST = 90_050;
const SIZE = Math.floor(120_068 * 21 / 20) + 400;

const { PGlite } = await import("@electric-sql/pglite");
const { pgcrypto } = await import("@electric-sql/pglite/contrib/pgcrypto");
const dump = async (files: string[]) => {
  const made = await open(files);
  const data = await made.dumpDataDir("none");
  await made.close();
  return data;
};
const all = await dump(FILES);
const old = await dump(BEFORE);

let db: Database & { close(): Promise<void> };
let squad: string;

async function start(data = all) {
  await db?.close();
  db = await PGlite.create({ loadDataDir: data, extensions: { pgcrypto } });
  squad = await newSquad(db, ravi, [meera, anil]);
}
beforeEach(() => start());
afterAll(() => db.close());

const refused = async (work: Promise<unknown>) => work.then(() => "allowed", (e) => String(e.message));
const run = (file: string, on: Database = db) => on.exec(forPc(read(file)));
const lanes = () => rows(db, `
  select get_byte(decode(left(payload, 4), 'base64'), 1) as type,
    case when is_urgent then 'sos' when is_written then 'written' when is_photo then 'photo' else 'voice' end as lane
  from public.squad_messages order by 1, 2`);
const lane = async (type: number, size?: number) => {
  await db.exec("delete from public.squad_messages");
  await store(db, ravi, squad, type, undefined, size);
  return (await lanes())[0].lane;
};
/** Makes room in the hour, but not in the 15 days. */
const nextHour = () => pass(db, "61 minutes");
/** As if so much had been stored today. */
const fill = (sender: string, room: string, kind: "voice" | "written" | "photo", bytes: number) => db.query(`
  insert into public.stored_sizes (squad_id, sender_id, is_written, is_photo, day, bytes)
  values ($1, $2, $3, $4, (now() at time zone 'utc')::date, $5)`, [room, sender, kind === "written", kind === "photo", bytes]);
const sizes = () => rows(db, "select is_written, is_photo, sum(bytes)::integer as bytes from public.stored_sizes group by 1, 2 order by 1, 2");

describe("the file", () => {
  test("stops when run twice, and changes nothing", async () => {
    const state = () => rows(db, "select oid::integer, xmin::text from pg_proc where pronamespace = 'public'::regnamespace order by 1");
    const before = await state();
    expect(await refused(run("photos.sql"))).toContain("This file was run before");
    await db.exec("rollback");
    expect(await state()).toEqual(before);
    await store(db, ravi, squad, PHOTO, undefined, LARGEST);
  });

  test("stops when any earlier file is missing, and changes nothing", async () => {
    for (let n = 0; n < BEFORE.length; n++) {
      const early = await open(BEFORE.slice(0, n));
      expect(await refused(run("photos.sql", early))).toContain("Run notifications.sql first");
      await early.exec("rollback");
      expect(await rows(early, "select 1 from pg_attribute where attname = 'is_photo'")).toEqual([]);
      await early.close();
    }
  }, 60_000);

  test("replaces three functions and leaves their rights, and everything else, as they were", async () => {
    await start(old);
    const functions = () => rows(db, `
      select proname, prosrc, proacl::text, prosecdef, provolatile, proconfig::text from pg_proc
      where pronamespace = 'public'::regnamespace order by proname, oid`);
    const rest = () => rows(db, `
      select jobname as name, schedule || command as what from cron.job
      union all select tgname, pg_get_triggerdef(oid) || tgenabled::text from pg_trigger where not tgisinternal
      union all select policyname, concat(cmd, roles, qual, with_check) from pg_policies
      union all select indexname, indexdef from pg_indexes where schemaname = 'public' and indexname <> 'stored_sizes_pkey'
      order by 1, 2`);
    const [before, others] = [await functions(), await rest()];
    await run("photos.sql");
    const after = await functions();
    expect(await rest()).toEqual(others);
    const text = ({ prosrc, ...kept }: any) => kept;
    expect(after.map(text)).toEqual(before.map(text));
    const changed = after.filter((f, i) => f.prosrc !== before[i].prosrc).map(({ proname }) => proname);
    expect(changed).toEqual(["limit_messages", "push_after_message", "squad_state"]);

    const lines = (list: any[], name: string) => list.find(({ proname }) => proname === name).prosrc.split("\n");
    const isComment = (line: string) => line.trim().startsWith("--");
    const added = (name: string) => {
      const known = new Set(lines(before, name));
      return lines(after, name).filter((line: string) => !known.has(line) && !isComment(line)).map((line: string) => line.trim());
    };
    expect(added("squad_state")).toEqual(["'photos', true,"]);
    expect(added("push_after_message")).toEqual([
      "elsif v_type in (9, 10, 15, 16) and public.push_has_reader(new.squad_id, new.sender_id, 'message') then",
    ]);
  });

  test("keeps what was stored and counted before", async () => {
    await start(old);
    for (const type of [SOS, TEXT, TALK, VOICE, NOTE, PLACE, PHOTO]) await store(db, ravi, squad, type);
    const stored = () => rows(db, "select id, payload, created_at, sender_id, is_urgent, is_written from public.squad_messages order by id");
    const counted = () => rows(db, "select squad_id, sender_id, is_written, day, bytes from public.stored_sizes order by is_written");
    const before = [await stored(), await counted()];
    await run("photos.sql");
    expect([await stored(), await counted()]).toEqual(before);
    // Notes, places and photos from before stay where they were counted.
    expect((await lanes()).filter(({ lane }) => lane === "voice").map(({ type }) => type)).toEqual([TALK, VOICE, NOTE, PLACE, PHOTO]);
    // New ones add to the same line of the day.
    await store(db, ravi, squad, VOICE);
    await store(db, ravi, squad, PHOTO);
    expect((await counted()).length).toBe(3);
    expect((await sizes()).map(({ bytes }) => bytes)).toEqual([6 * 484, 484, 484]);
  });

  test("the owner's check of chat.sql still says yes everywhere", async () => {
    const page = (await Bun.file(`${import.meta.dir}/../../docs/phone-tests.md`).text()).replaceAll("\r", "");
    const query = page.split("## The database file for the chat")[1].split("```sql\n")[1].split("```")[0];
    const lines = await rows(db, query);
    expect(lines.length).toBeGreaterThan(5);
    expect(lines.filter(({ active }) => active !== "yes")).toEqual([]);
  });

  test("the voice from before still counts for its person", async () => {
    await start(old);
    await db.query(`insert into public.stored_sizes (squad_id, sender_id, is_written, day, bytes)
      values ($1, $2, false, (now() at time zone 'utc')::date, 16000000)`, [squad, ravi]);
    await run("photos.sql");
    expect(await refused(store(db, ravi, squad, VOICE))).toBe("too many messages");
    await store(db, ravi, squad, PHOTO, undefined, LARGEST);
  });
});

describe("what counts as what", () => {
  test("each type has its lane", async () => {
    for (const type of [SOS, SEEN, SAFE, 1, TALK, 8, TEXT, VOICE, 11, 12, 13, 14, NOTE, PLACE, PHOTO, 18, 200]) await store(db, ravi, squad, type);
    const of = async (name: string) => (await lanes()).filter(({ lane }) => lane === name).map(({ type }) => type);
    expect(await of("sos")).toEqual([5, 6, 7]);
    expect(await of("written")).toEqual([9, 11, 12, 13, 14, 15, 16]);
    expect(await of("photo")).toEqual([17]);
    expect(await of("voice")).toEqual([1, 4, 8, 10, 18, 200]);
  });

  test("what is too large for its type counts as voice", async () => {
    // 1,000 characters of 4 bytes, with the reply, the longest name, the note of the photo, and the lock.
    const longest = 4_000 + 17 + 49 + 28 + 50;
    for (const type of [TEXT, NOTE, PLACE]) {
      expect(await lane(type, longest)).toBe("written");
      expect(await lane(type, 4_500)).toBe("written");
      expect(await lane(type, 4_501)).toBe("voice");
    }
    expect(await lane(PHOTO, LARGEST)).toBe("photo");
    expect(await lane(PHOTO, 93_750)).toBe("photo");
    expect(await lane(PHOTO, 93_751)).toBe("voice");
    expect(await lane(SOS, 301)).toBe("voice");
  });

  test("a payload that is no message counts as voice, and one above 200,000 characters is refused", async () => {
    await as(db, ravi, "insert into public.squad_messages (id, squad_id, payload) values (gen_random_uuid(), $1, 'x')", [squad]);
    expect(await rows(db, "select is_urgent or is_written or is_photo as is_known from public.squad_messages")).toEqual([{ is_known: false }]);
    expect(await refused(store(db, ravi, squad, PHOTO, undefined, 150_003))).toContain("squad_messages_payload_bytes");
  });

  test("a phone cannot say itself what a message counts as", async () => {
    for (const column of ["is_photo", "is_written", "is_urgent"]) {
      expect(await refused(as(db, ravi, `insert into public.squad_messages (id, squad_id, payload, ${column}) values ($1, $2, $3, true)`,
        [randomUUID(), squad, message(VOICE)]))).toContain("permission denied");
    }
    await store(db, ravi, squad, VOICE);
    expect(await refused(as(db, ravi, "update public.squad_messages set is_photo = true"))).toContain("permission denied");
    expect(await refused(as(db, ravi, "select * from public.stored_sizes"))).toContain("permission denied");
  });
});

describe("the limits", () => {
  test("40 photos an hour, and they use up nothing of the others", async () => {
    for (let i = 0; i < 40; i++) await store(db, ravi, squad, PHOTO);
    expect(await refused(store(db, ravi, squad, PHOTO))).toBe("too many messages");
    await store(db, meera, squad, PHOTO);
    for (let i = 0; i < 60; i++) await store(db, ravi, squad, VOICE);
    expect(await refused(store(db, ravi, squad, VOICE))).toBe("too many messages");
    for (let i = 0; i < 200; i++) await store(db, ravi, squad, [TEXT, NOTE, PLACE][i % 3]);
    for (const type of [TEXT, NOTE, PLACE]) expect(await refused(store(db, ravi, squad, type))).toBe("too many messages");
    for (let i = 0; i < 300; i++) await store(db, ravi, squad, SOS);
    expect(await refused(store(db, ravi, squad, SOS))).toBe("too many messages");
    await nextHour();
    for (const type of [PHOTO, VOICE, NOTE, SOS]) await store(db, ravi, squad, type);
  }, 30_000);

  test("voice and written messages use up nothing of the photos", async () => {
    for (let i = 0; i < 60; i++) await store(db, ravi, squad, VOICE);
    for (let i = 0; i < 200; i++) await store(db, ravi, squad, TEXT);
    for (let i = 0; i < 40; i++) await store(db, ravi, squad, PHOTO);
    expect(await refused(store(db, ravi, squad, PHOTO))).toBe("too many messages");
  }, 30_000);

  test("one person can store 12 million bytes of photos, in all squads together", async () => {
    const other = await newSquad(db, ravi);
    const fit = Math.floor(12_000_000 / SIZE);
    for (let i = 0; i < fit; i++) {
      if (i % 40 === 39) await nextHour();
      await store(db, ravi, i % 2 ? other : squad, PHOTO, undefined, LARGEST);
    }
    await nextHour();
    expect(await sizes()).toEqual([{ is_written: false, is_photo: true, bytes: fit * SIZE }]);
    for (const room of [squad, other]) expect(await refused(store(db, ravi, room, PHOTO, undefined, LARGEST))).toBe("too many messages");
    await store(db, meera, squad, PHOTO, undefined, LARGEST);
    await store(db, ravi, squad, VOICE, undefined, 120_000);
    for (const type of [TEXT, NOTE, PLACE, SOS]) await store(db, ravi, squad, type);
  }, 60_000);

  test("each limit is met exactly: the last byte fits, and one more does not", async () => {
    const small = 484; // What a message of 60 bytes counts.
    const cases = [
      ["photo", PHOTO, 12_000_000, 30_000_000, 300_000_000],
      ["voice", VOICE, 16_000_000, 45_000_000, 300_000_000],
      ["written", NOTE, 4_000_000, 15_000_000, 350_000_000],
    ] as const;
    for (const [kind, type, person, room, everybody] of cases) {
      for (const [sender, where, limit] of [[ravi, randomUUID(), person], [randomUUID(), squad, room], [randomUUID(), randomUUID(), everybody]] as const) {
        for (const [bytes, answer] of [[limit - small, "allowed"], [limit - small + 1, "too many messages"]] as const) {
          await db.exec("delete from public.stored_sizes; delete from public.squad_messages");
          await fill(sender, where, kind, bytes);
          expect([kind, limit, await refused(store(db, ravi, squad, type))]).toEqual([kind, limit, answer]);
        }
      }
    }
  });

  test("full photos stop no voice, and full voice stops no photo", async () => {
    await fill(ravi, squad, "photo", 30_000_000);
    expect(await refused(store(db, ravi, squad, PHOTO))).toBe("too many messages");
    expect(await refused(store(db, meera, squad, PHOTO))).toBe("too many messages");
    for (const type of [VOICE, TALK, TEXT, NOTE, PLACE]) await store(db, ravi, squad, type);
    await db.exec("delete from public.stored_sizes");
    await fill(ravi, squad, "voice", 45_000_000);
    await fill(ravi, squad, "written", 15_000_000);
    for (const type of [VOICE, TEXT, NOTE, PLACE]) expect(await refused(store(db, ravi, squad, type))).toBe("too many messages");
    await store(db, ravi, squad, PHOTO, undefined, LARGEST);
  });

  test("photos count for everybody together, and written messages go on longer", async () => {
    await fill(randomUUID(), randomUUID(), "photo", 300_000_000);
    for (const type of [PHOTO, VOICE]) expect(await refused(store(db, ravi, squad, type))).toBe("too many messages");
    for (const type of [TEXT, NOTE, PLACE]) await store(db, ravi, squad, type);
    await fill(randomUUID(), randomUUID(), "voice", 50_000_000);
    for (const type of [TEXT, NOTE, PLACE]) expect(await refused(store(db, ravi, squad, type))).toBe("too many messages");
  });

  test("an SOS is stored when everything else is full, and is not counted", async () => {
    for (const kind of ["voice", "written", "photo"] as const) await fill(ravi, squad, kind, 400_000_000);
    const before = await sizes();
    for (const type of [PHOTO, VOICE, TEXT, NOTE, PLACE]) expect(await refused(store(db, ravi, squad, type))).toBe("too many messages");
    for (const type of [SOS, SEEN, SAFE]) await store(db, ravi, squad, type);
    expect((await lanes()).map(({ lane }) => lane)).toEqual(["sos", "sos", "sos"]);
    expect(await sizes()).toEqual(before);
  });

  test("a photo that is already stored is refused as a copy and not counted again", async () => {
    const same = [randomUUID(), squad, message(PHOTO, undefined, LARGEST)];
    const sql = "insert into public.squad_messages (id, squad_id, payload) values ($1, $2, $3)";
    await as(db, ravi, sql, same);
    const again = await as(db, ravi, sql, same).then(() => null, (e) => e);
    expect([again.code, again.message]).toEqual(["23505", "already stored"]);
    // Also when the allowance is used up, so that the phone takes it out of its outbox.
    await fill(meera, squad, "photo", 30_000_000);
    expect(await refused(as(db, ravi, sql, same))).toBe("already stored");
    expect((await rows(db, "select bytes::integer from public.stored_sizes where sender_id = $1", [ravi]))).toEqual([{ bytes: SIZE }]);
  });

  test("what is counted is exactly what is stored", async () => {
    for (const [i, type] of [TEXT, NOTE, PLACE, PHOTO, VOICE, TALK, SOS, PHOTO, NOTE].entries()) {
      await store(db, [ravi, meera][i % 2], squad, type, undefined, type === SOS ? 60 : 100 + i * 37);
    }
    await refused(store(db, ravi, squad, PHOTO, undefined, 200_000));
    expect(await sizes()).toEqual(await rows(db, `
      select is_written, is_photo, sum(public.stored_size(payload))::integer as bytes
      from public.squad_messages where not is_urgent group by 1, 2 order by 1, 2`));
  });
});

describe("who can read what", () => {
  const seen = (user: string, where = "true") => as(db, user, `select id, payload, created_at from public.squad_messages where ${where}`);

  test("members read each lane and a photo by its ID, and strangers nothing", async () => {
    const id = randomUUID();
    await as(db, ravi, "insert into public.squad_messages (id, squad_id, payload) values ($1, $2, $3)", [id, squad, message(PHOTO)]);
    for (const type of [SOS, TEXT, VOICE]) await store(db, ravi, squad, type);
    for (const filter of ["is_urgent", "is_written", "is_photo", "not is_urgent and not is_written and not is_photo", `id = '${id}'`]) {
      expect((await seen(meera, filter)).length).toBe(1);
      expect(await seen(stranger, filter)).toEqual([]);
    }
    expect(await refused(as(db, null, "select id from public.squad_messages", [], "anon"))).toContain("permission denied");
  });

  test("a stranger and somebody who left cannot store photos, and nothing is counted", async () => {
    await as(db, meera, "select public.leave_squad($1)", [squad]);
    for (const user of [stranger, meera]) {
      for (const type of [PHOTO, NOTE, PLACE]) expect(await refused(store(db, user, squad, type))).toContain("row-level security");
      expect(await seen(user)).toEqual([]);
    }
    expect(await sizes()).toEqual([]);
  });

  test("somebody who joins later does not get the photos from before", async () => {
    await store(db, ravi, squad, PHOTO);
    await pass(db, "1 hour");
    await db.exec("update public.squad_members set joined_at = joined_at - interval '1 hour'");
    await joinSquad(db, squad, ravi, stranger);
    expect(await seen(stranger)).toEqual([]);
    expect((await seen(meera)).length).toBe(1);
  });

  test("squad_state says that this file was run, and is otherwise the same", async () => {
    await start(old);
    const state = async (user: string) => (await as(db, user, "select public.squad_state($1) as s", [squad]))[0].s;
    const before = [await state(ravi), await state(meera)];
    expect(before[0].photos).toBeUndefined();
    await run("photos.sql");
    expect([await state(ravi), await state(meera)]).toEqual(before.map((s) => ({ ...s, photos: true })));
    expect(await refused(state(stranger))).toBe("not a member");
  });
});

describe("notifications", () => {
  const queue = async () => (await rows(db, "delete from public.push_queue returning kind, sender_id"));
  beforeEach(async () => {
    await connect(db);
    for (const [user, name] of [[ravi, "ravi"], [meera, "meera"], [anil, "anil"]]) await setAddress(db, user, name);
  });

  test("the note of a photo and a place wake phones like a text, and the photo itself does not", async () => {
    for (const type of [TEXT, VOICE, NOTE, PLACE]) {
      await store(db, ravi, squad, type);
      expect(await queue()).toEqual([{ kind: "message", sender_id: ravi }]);
    }
    await store(db, ravi, squad, PHOTO, undefined, LARGEST);
    await store(db, ravi, squad, PHOTO, undefined, 100_000); // Too large, so it counts as voice.
    for (const type of [TALK, 11, 12, 13, 14, 18]) await store(db, ravi, squad, type);
    expect(await queue()).toEqual([]);
    await store(db, ravi, squad, SOS);
    expect(await queue()).toEqual([{ kind: "sos", sender_id: ravi }]);
  });

  test("a squad that everybody muted wakes nobody for a photo or a place", async () => {
    for (const [user, name] of [[meera, "meera"], [anil, "anil"]]) await setAddress(db, user, name, [squad]);
    for (const type of [NOTE, PLACE]) await store(db, ravi, squad, type);
    expect(await queue()).toEqual([]);
  });

  test("photos and places are stored even if the notifications are broken", async () => {
    await db.exec("drop table public.push_queue");
    for (const type of [NOTE, PLACE, PHOTO, SOS]) await store(db, ravi, squad, type);
    await db.exec("drop table public.push_settings");
    for (const type of [NOTE, PLACE, PHOTO, SOS]) await store(db, ravi, squad, type);
    expect((await lanes()).length).toBe(8);
  });
});

describe("after 15 days", () => {
  const job = async (part: string) => {
    const jobs = await rows(db, "select command from cron.job where command like $1", [`%${part}%`]);
    expect(jobs.length).toBe(1);
    await db.exec(jobs[0].command);
  };

  test("photos, notes and places are deleted, and not before", async () => {
    for (const type of [PHOTO, NOTE, PLACE]) await store(db, ravi, squad, type);
    await pass(db, "14 days 23 hours");
    await job("public.squad_messages");
    expect((await lanes()).length).toBe(3);
    await pass(db, "2 hours");
    await job("public.squad_messages");
    expect(await lanes()).toEqual([]);
  });

  test("their space is free again once the day no longer counts", async () => {
    await fill(ravi, squad, "photo", 12_000_000);
    const age = (days: number) => db.exec(`update public.stored_sizes set day = (now() at time zone 'utc')::date - ${days}`);
    await age(15);
    await job("public.stored_sizes");
    expect(await refused(store(db, ravi, squad, PHOTO))).toBe("too many messages");
    await age(16);
    await store(db, ravi, squad, PHOTO);
    await job("public.stored_sizes");
    expect(await sizes()).toEqual([{ is_written: false, is_photo: true, bytes: 484 }]);
  });
});
