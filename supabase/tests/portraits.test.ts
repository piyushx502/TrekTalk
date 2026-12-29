import { afterEach, beforeEach, describe, expect, test } from "bun:test";
import { as, type Database, FILES, forPc, newSquad, open, read, rows } from "./server";

const [ravi, meera, anil, stranger] = ["1", "2", "3", "4"].map((n) => `${n.repeat(8)}-0000-4000-8000-000000000000`);
const BEFORE = FILES.slice(0, FILES.indexOf("portraits.sql"));

let db: Database & { close(): Promise<void> };
let squad: string;

beforeEach(async () => {
  db = await open();
  squad = await newSquad(db, ravi, [meera, anil]);
});
afterEach(() => db.close());

const refused = async (work: Promise<unknown>) => work.then(() => "allowed", (e) => String(e.message));
const set = async (user: string, picture: string | null) =>
  Number((await as(db, user, "select public.set_my_picture($1, $2) as v", [squad, picture]))[0].v);
const get = async (user: string, of: string) =>
  (await as(db, user, "select public.member_picture($1, $2) as p", [squad, of]))[0].p;
const portraits = async (user: string) =>
  (await as(db, user, "select public.squad_state($1) as s", [squad]))[0].s.portraits;
const count = async () => (await rows(db, "select count(*)::integer as n from public.member_pictures"))[0].n;

describe("pictures of people", () => {
  test("members see them, and each change has a new number", async () => {
    expect(await portraits(meera)).toEqual({});
    const first = await set(ravi, "one");
    expect(await portraits(meera)).toEqual({ [ravi]: first });
    expect(await get(meera, ravi)).toEqual({ picture: "one", version: first });
    const second = await set(ravi, "two");
    expect(second).toBeGreaterThan(first);
    expect(await set(ravi, "")).toBe(0);
    expect(await portraits(meera)).toEqual({});
    expect(await get(meera, ravi)).toBeNull();
    expect(await set(ravi, "three")).toBeGreaterThan(second);
  });

  test("only the owner changes it, and a stranger gets nothing", async () => {
    await set(ravi, "one");
    expect(await refused(get(stranger, ravi))).toContain("not a member");
    expect(await refused(set(stranger, "x"))).toContain("not a member");
    expect(await refused(as(db, meera, "select * from public.member_pictures"))).toContain("permission denied");
    expect(await refused(as(db, null, "select public.member_picture($1, $2)", [squad, ravi], "anon")))
      .toContain("permission denied");
    await set(meera, "mine");
    expect((await get(anil, ravi)).picture).toBe("one");
  });

  test("a large one is refused", async () => {
    expect(await refused(set(ravi, "a".repeat(24_001)))).toContain("check constraint");
    await set(ravi, "a".repeat(24_000));
  });

  test("goes with whoever leaves or is removed, and with the squad", async () => {
    await set(ravi, "r");
    await set(meera, "m");
    await set(anil, "a");
    await as(db, meera, "select public.leave_squad($1)", [squad]);
    expect(await count()).toBe(2);
    await db.query("delete from public.squad_members where squad_id = $1 and user_id = $2", [squad, anil]);
    expect(await count()).toBe(1);
    await db.query("delete from public.squads where id = $1", [squad]);
    expect(await count()).toBe(0);
  });

  test("the file stops when run twice or too early", async () => {
    expect(await refused(db.exec(forPc(read("portraits.sql"))))).toContain("This file was run before");
    await db.exec("rollback");
    const early = await open(BEFORE.slice(0, -1));
    expect(await refused(early.exec(forPc(read("portraits.sql"))))).toContain("Run clean-up.sql first");
    await early.close();
  });

  test("the checks for the owner say yes", async () => {
    const guide = read("../docs/phone-tests.md");
    const part = guide.slice(guide.indexOf("## The database file for pictures of people"));
    const query = part.slice(part.indexOf("```sql") + 6, part.indexOf("\n```\n", part.indexOf("```sql")));
    const found = await rows<{ active: string }>(db, query);
    expect(found.map((line) => line.active)).toEqual(["yes", "yes", "yes", "yes"]);
  });

  test("the answer about a squad keeps everything it had", async () => {
    const old = await open(BEFORE);
    const oldSquad = await newSquad(old, ravi);
    const keys = async (on: Database, id: string) =>
      Object.keys((await as(on, ravi, "select public.squad_state($1) as s", [id]))[0].s).sort();
    expect(await keys(db, squad)).toEqual([...await keys(old, oldSquad), "portraits"].sort());
    await old.close();
  });
});
