import { afterAll, beforeEach, describe, expect, test } from "bun:test";
import {
  as, connect, type Database, FILES, forPc, Google, makeCalls, newSquad, open, pass, read, rows, setAddress,
  startProgram, store,
} from "./server";

const SOS = 5, TEXT = 9, OLD_TREK = 14, START = 18, NOTE = 19, UNKNOWN = 20;
const [ravi, meera, anil] = ["1", "2", "3"].map((n) => `${n.repeat(8)}-0000-4000-8000-000000000000`);
const BEFORE = FILES.slice(0, FILES.indexOf("squad-treks.sql"));

const { PGlite } = await import("@electric-sql/pglite");
const { pgcrypto } = await import("@electric-sql/pglite/contrib/pgcrypto");
const dump = async (files: string[]) => {
  const made = await open(files);
  const data = await made.dumpDataDir("none");
  await made.close();
  return data;
};
const [all, old] = [await dump(FILES), await dump(BEFORE)];

let db: Database & { close(): Promise<void> };
let squad: string;
let google: Google;
let program: Awaited<ReturnType<typeof startProgram>>;

async function start(data = all) {
  await db?.close();
  db = await PGlite.create({ loadDataDir: data, extensions: { pgcrypto } });
  squad = await newSquad(db, ravi, [meera, anil]);
  google = new Google();
  program = await startProgram(db, google);
  await connect(db);
  for (const [user, name] of [[ravi, "ravi"], [meera, "meera"], [anil, "anil"]]) await setAddress(db, user, name);
  await db.exec("delete from net.calls");
}
beforeEach(() => start());
afterAll(() => db.close());

const run = (file: string, on: Database = db) => on.exec(forPc(read(file)));
const refused = async (work: Promise<unknown>) => work.then(() => "allowed", (e) => String(e.message));
/** Lets the program work until nothing is left, and answers what Google got. */
async function signals() {
  google.asked = [];
  for (let i = 0; i < 5 && (await makeCalls(db, program)).length > 0; i++) await Bun.sleep(50);
  return google.signals;
}
const lane = async (type: number) => {
  await db.exec("delete from public.squad_messages");
  await store(db, ravi, squad, type);
  const [row] = await rows(db, "select is_urgent, is_written, is_photo from public.squad_messages");
  return row.is_urgent ? "sos" : row.is_written ? "written" : row.is_photo ? "photo" : "voice";
};

describe("the file", () => {
  test("stops when run twice or too early, and changes nothing", async () => {
    expect(await refused(run("squad-treks.sql"))).toContain("This file was run before");
    await db.exec("rollback");
    const early = await open(BEFORE.slice(0, BEFORE.indexOf("photos.sql")));
    expect(await refused(run("squad-treks.sql", early))).toContain("Run photos.sql first");
    await early.exec("rollback");
    await early.close();
  }, 30_000);

  test("replaces five functions and one rule, and leaves everything else as it was", async () => {
    await start(old);
    const functions = () => rows(db, `
      select proname, prosrc, proacl::text, prosecdef, provolatile, proconfig::text from pg_proc
      where pronamespace = 'public'::regnamespace order by proname, oid`);
    const rest = () => rows(db, `
      select jobname as name, schedule || command as what from cron.job
      union all select tgname, pg_get_triggerdef(oid) || tgenabled::text from pg_trigger where not tgisinternal
      union all select policyname, concat(cmd, roles, qual, with_check) from pg_policies
      union all select conname, pg_get_constraintdef(oid) from pg_constraint
        where connamespace = 'public'::regnamespace and conname <> 'push_queue_kind_check'
      union all select indexname, indexdef from pg_indexes where schemaname = 'public'
      order by 1, 2`);
    const [before, others] = [await functions(), await rest()];
    await run("squad-treks.sql");
    const after = await functions();
    expect(await rest()).toEqual(others);
    const kept = ({ prosrc, ...rest }: any) => rest;
    expect(after.map(kept)).toEqual(before.map(kept));
    expect(after.filter((f, i) => f.prosrc !== before[i].prosrc).map(({ proname }) => proname))
      .toEqual(["claim_push", "limit_messages", "push_after_message", "push_has_reader", "queue_push"]);
  });

  test("waiting signals survive it", async () => {
    await start(old);
    await store(db, ravi, squad, SOS);
    await store(db, ravi, squad, TEXT);
    await run("squad-treks.sql");
    expect(await signals()).toEqual(["message anil", "message meera", "sos anil", "sos meera"]);
  });
});

describe("treks", () => {
  test("count as written, and without the file as voice", async () => {
    for (const type of [OLD_TREK, START, NOTE]) expect(await lane(type)).toBe("written");
    expect(await lane(UNKNOWN)).toBe("voice");
    await start(old);
    for (const type of [START, NOTE]) expect(await lane(type)).toBe("voice");
    expect(await signals()).toEqual([]);
  });

  test("only a start wakes the others, and not those who muted the squad", async () => {
    await store(db, ravi, squad, START);
    expect(await signals()).toEqual(["trek anil", "trek meera"]);
    for (const type of [NOTE, OLD_TREK]) await store(db, ravi, squad, type);
    expect(await signals()).toEqual([]);
    await setAddress(db, anil, "anil", [squad]);
    await store(db, ravi, squad, START);
    expect(await signals()).toEqual(["trek meera"]);
    await setAddress(db, meera, "meera", [squad]);
    await store(db, ravi, squad, START);
    expect(await rows(db, "select * from net.calls")).toEqual([]);
  });

  test("Google gets the kind and the time and nothing else", async () => {
    await store(db, ravi, squad, START);
    await signals();
    expect(google.asked.length).toBe(2);
    for (const { body } of google.asked) {
      const { at } = body.message.data;
      expect(at).toMatch(/^\d{10}$/);
      expect(body).toEqual({
        message: {
          fid: expect.stringMatching(/^(anil|meera)$/), data: { kind: "trek", at },
          android: { priority: "HIGH", ttl: expect.stringMatching(/^(86400|8639\d)s$/), collapse_key: "trek" },
        },
      });
    }
  });

  test("an SOS goes first, also behind many starts, and reaches those who muted the squad", async () => {
    await setAddress(db, meera, "meera", [squad]);
    for (let i = 0; i < 40; i++) await store(db, ravi, squad, START);
    await store(db, ravi, squad, SOS);
    const [{ lines }] = await as(db, null, "select public.claim_push() as lines", [], "service_role");
    expect(lines[0].kind).toBe("sos");
    expect(lines[0].to.length).toBe(2);
    await pass(db, "3 minutes");
    expect(await signals()).toEqual(["sos anil", "sos meera", "trek anil"]);
  });
});

describe("the check that the owner runs", () => {
  test("says yes after the file and no before it", async () => {
    const guide = read("../docs/phone-tests.md").replaceAll("\r", "");
    const part = guide.slice(guide.indexOf("## The database file for one trek for the squad"));
    const query = part.slice(part.indexOf("```sql\n") + 7, part.indexOf("\n```\n"));
    const answers = async () => (await rows(db, query)).map((row) => row.active);
    expect(await answers()).toEqual(["yes", "yes", "yes", "yes"]);
    await start(old);
    expect(await answers()).toEqual(["NO", "NO", "NO", "NO"]);
  });
});
