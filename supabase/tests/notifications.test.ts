import { beforeEach, describe, expect, spyOn, test } from "bun:test";
import { randomUUID } from "node:crypto";
import {
  as, ask, connect, type Database, FILES, Google, joinSquad, makeCalls, message, newSquad, open, pass, PROGRAM, read, rows, seconds,
  setAddress, startProgram, store,
} from "./server";

const SOS = 5, SEEN = 6, SAFE = 7, TALK = 4, TEXT = 9, VOICE = 10;
const [ravi, meera, anil, stranger] = ["1", "2", "3", "4"].map((n) => `${n.repeat(8)}-0000-4000-8000-000000000000`);

const empty = await (await open()).dumpDataDir("none");
const { PGlite } = await import("@electric-sql/pglite");
const { pgcrypto } = await import("@electric-sql/pglite/contrib/pgcrypto");

let db: Database & { close(): Promise<void> };
let google: Google;
let program: Awaited<ReturnType<typeof startProgram>>;
let squad: string;

/** Ravi made the squad, and Meera and Anil are in it. All three can be woken. */
beforeEach(async () => {
  await db?.close();
  db = await PGlite.create({ loadDataDir: empty, extensions: { pgcrypto } });
  google = new Google();
  program = await startProgram(db, google);
  await connect(db);
  await makeCalls(db, program);
  squad = await newSquad(db, ravi, [meera, anil]);
  for (const [user, name] of [[ravi, "ravi"], [meera, "meera"], [anil, "anil"]]) await setAddress(db, user, name);
  await db.exec("delete from net.calls; delete from public.push_queue");
  google.asked = [];
  spyOn(console, "error").mockImplementation(() => {});
});

const deliver = () => makeCalls(db, program);
const runJob = async () => {
  await db.exec("select public.start_waiting_push()");
  return deliver();
};
/** The signals since the last question. */
const signals = async () => {
  await deliver();
  const all = google.signals;
  google.asked = [];
  return all;
};
const queue = () => rows(db, "select * from public.push_queue order by id");
const refused = async (work: Promise<unknown>) => (await work.then(() => "allowed", (e) => String(e.message)));

describe("who gets a signal", () => {
  test("an SOS reaches everybody but the sender, also with the squad muted", async () => {
    await setAddress(db, meera, "meera", [squad]);
    await store(db, ravi, squad, SOS);
    expect(await signals()).toEqual(["sos anil", "sos meera"]);
  });

  test("text and voice messages reach everybody who did not mute the squad", async () => {
    await setAddress(db, meera, "meera", [squad]);
    await store(db, ravi, squad, TEXT);
    expect(await signals()).toEqual(["message anil"]);
    await store(db, anil, squad, VOICE, undefined, 60_000);
    expect(await signals()).toEqual(["message ravi"]);
  });

  test("everything else is silent", async () => {
    for (const type of [1, 2, 3, TALK, 8, 11, 12, 13, 14, 17, 200]) await store(db, ravi, squad, type);
    await as(db, ravi, "insert into public.squad_messages (id, squad_id, payload) values (gen_random_uuid(), $1, 'x')", [squad]);
    expect(await queue()).toEqual([]);
    expect(await signals()).toEqual([]);
    expect((await rows(db, "select 1 from public.squad_messages")).length).toBe(12);
  });

  test("a request reaches only the creator and admins, also with the squad muted", async () => {
    await as(db, ravi, "select public.set_admin($1, $2, true)", [squad, anil]);
    await setAddress(db, ravi, "ravi", [squad]);
    await ask(db, squad, stranger);
    expect(await signals()).toEqual(["request anil", "request ravi"]);
  });

  test("a request that was answered in the meantime gives no signal", async () => {
    await ask(db, squad, stranger);
    await as(db, ravi, "select public.decline_request($1, $2)",
      [squad, (await rows(db, "select id from public.squad_requests"))[0].id]);
    expect(await signals()).toEqual([]);
    expect(await queue()).toEqual([]);
  });

  test("it is decided at the moment of sending", async () => {
    google.isDown = true;
    await store(db, ravi, squad, TEXT);
    await deliver();
    google.isDown = false;
    await as(db, meera, "select public.leave_squad($1)", [squad]);
    await setAddress(db, meera, "meera"); // Even with an address left over.
    await joinSquad(db, squad, ravi, stranger);
    await setAddress(db, stranger, "stranger");
    await setAddress(db, anil, "anil 2");
    await db.exec("delete from public.push_queue where kind = 'request'");
    await pass(db, "1 minute");
    // The new member cannot read what was stored before joining.
    await runJob();
    expect(await signals()).toEqual(["message anil 2"]);
  });

  test("somebody who was removed gets nothing and has no address any more", async () => {
    await as(db, ravi, "select public.remove_member($1, $2, 1, $3::jsonb)", [squad, meera, JSON.stringify({ [ravi]: "k", [anil]: "k" })]);
    await store(db, ravi, squad, SOS);
    expect(await signals()).toEqual(["sos anil"]);
    expect(await rows(db, "select address from public.push_addresses order by 1")).toEqual([{ address: "anil" }, { address: "ravi" }]);
  });

  test("many messages at once are one signal for each phone", async () => {
    for (let i = 0; i < 20; i++) await store(db, ravi, squad, TEXT);
    const [{ n }] = await rows(db, "select count(*)::integer as n from net.calls");
    expect(n).toBe(1);
    expect(await signals()).toEqual(["message anil", "message meera"]);
    expect(await queue()).toEqual([]);
  });
});

describe("what Google gets", () => {
  test("is exactly this and nothing else", async () => {
    await store(db, ravi, squad, SOS);
    await store(db, ravi, squad, TEXT);
    await store(db, ravi, squad, SAFE);
    await ask(db, squad, stranger);
    await as(db, ravi, "select public.send_test_alarm()");
    await deliver();
    const stored = await rows(db, "select floor(extract(epoch from created_at))::integer as at from public.squad_messages");
    const times = new Set(stored.map(({ at }) => String(at)));
    expect(new Set(google.asked.map(({ body }) => body.message.data.kind))).toEqual(new Set(["message", "sos_news", "request", "test"]));
    await store(db, ravi, squad, SOS);
    await deliver();
    for (const { url, headers, body } of google.asked) {
      const { kind, at } = body.message.data;
      expect(url).toBe("https://fcm.googleapis.com/v1/projects/trektalk-test/messages:send");
      expect(Object.keys(headers).sort()).toEqual(["authorization", "content-type"]);
      expect(at).toMatch(/^\d{10}$/);
      expect(Math.abs(Number(at) - seconds())).toBeLessThan(10);
      if (kind === "sos_news") expect(times).toContain(at);
      const ttl = body.message.android.ttl;
      expect(ttl).toMatch(kind === "test" ? /^(600|59\d)s$/ : /^(86400|8639\d)s$/);
      expect(body).toEqual({
        message: {
          fid: body.message.fid, data: { kind, at },
          android: { priority: "HIGH", ttl, ...(kind === "message" ? { collapse_key: "message" } : {}) },
        },
      });
      expect(["ravi", "meera", "anil"]).toContain(body.message.fid);
    }
    expect(google.asked.some(({ body }) => body.message.data.kind === "sos")).toBeTrue();
  });
});

describe("the alarm of an SOS", () => {
  /** Ravi's phone stores the SOS every half minute. Answers the minutes in which others were woken. */
  async function minutes(until: number, who = ravi) {
    const woken: Record<string, number[]> = {};
    for (let time = 0; time <= until * 60; time += 30) {
      await db.exec("delete from public.squad_messages");
      await store(db, who, squad, SOS);
      for (const signal of await signals()) (woken[signal] ??= []).push(time / 60);
      await pass(db, "30 seconds");
    }
    return woken;
  }

  test("comes at once, every 5 minutes for half an hour, then every half hour", async () => {
    const times = [0, 5, 10, 15, 20, 25, 30, 60, 90];
    expect(await minutes(95)).toEqual({ "sos meera": times, "sos anil": times });
  }, 60_000);

  test("stops for whoever has seen it, and Ravi alone is told", async () => {
    await store(db, ravi, squad, SOS);
    await signals();
    await store(db, meera, squad, SEEN);
    expect(await signals()).toEqual(["sos_news ravi"]);
    await pass(db, "30 seconds");
    expect(await minutes(11)).toEqual({ "sos anil": [4.5, 9.5] });
  });

  test("stops after I am safe, and a new SOS rings for everybody again", async () => {
    await store(db, ravi, squad, SOS);
    await store(db, meera, squad, SEEN);
    await signals();
    await store(db, ravi, squad, SAFE);
    expect(await signals()).toEqual(["sos_news anil", "sos_news meera"]);
    await store(db, ravi, squad, SOS, seconds() - 20); // Overtaken by the end.
    expect(await signals()).toEqual([]);
    await store(db, ravi, squad, SOS, seconds() + 1);
    expect(await signals()).toEqual(["sos anil", "sos meera"]);
    // An answer to the first one comes late.
    await store(db, anil, squad, SEEN, seconds() - 60);
    await signals();
    await pass(db, "6 minutes");
    await store(db, ravi, squad, SOS);
    expect(await signals()).toEqual(["sos anil", "sos meera"]);
  });

  test("a wrong clock on the phone silences a new SOS for 1 minute at most", async () => {
    await store(db, ravi, squad, SOS);
    await store(db, ravi, squad, SAFE, seconds() + 9_000);
    await signals();
    await pass(db, "61 seconds");
    await store(db, ravi, squad, SOS);
    expect(await signals()).toEqual(["sos anil", "sos meera"]);
  });

  test("goes on after a short time without signal, and counts as new after an hour", async () => {
    await store(db, ravi, squad, SOS);
    await store(db, meera, squad, SEEN);
    await signals();
    await pass(db, "40 minutes");
    await store(db, ravi, squad, SOS);
    expect(await signals()).toEqual(["sos anil"]);
    await pass(db, "61 minutes");
    await store(db, ravi, squad, SOS);
    expect(await signals()).toEqual(["sos anil", "sos meera"]);
  });

  test("with two SOS in one squad an answer stops nothing, and the end of one does not end the other", async () => {
    await store(db, ravi, squad, SOS);
    await store(db, anil, squad, SOS);
    expect(await signals()).toEqual(["sos anil", "sos meera", "sos meera", "sos ravi"]);
    await store(db, meera, squad, SEEN);
    expect(await signals()).toEqual(["sos_news anil", "sos_news ravi"]);
    await pass(db, "5 minutes");
    await store(db, ravi, squad, SOS);
    await store(db, anil, squad, SOS);
    expect(await signals()).toEqual(["sos anil", "sos meera", "sos meera", "sos ravi"]);
    await store(db, ravi, squad, SAFE);
    await signals();
    await pass(db, "5 minutes");
    await store(db, anil, squad, SOS);
    expect(await signals()).toEqual(["sos meera", "sos ravi"]);
  });

  test("an SOS in one squad has nothing to do with another squad", async () => {
    const other = await newSquad(db, ravi, [stranger]);
    await setAddress(db, stranger, "stranger");
    await db.exec("delete from net.calls; delete from public.push_queue");
    await store(db, ravi, squad, SOS);
    await store(db, ravi, other, SOS);
    expect(await signals()).toEqual(["sos anil", "sos meera", "sos stranger"]);
    await store(db, stranger, other, SEEN);
    await signals();
    await pass(db, "5 minutes");
    await store(db, ravi, squad, SOS);
    await store(db, ravi, other, SOS);
    expect(await signals()).toEqual(["sos anil", "sos meera"]);
  });

  test("somebody who can be woken only later still gets it", async () => {
    await as(db, meera, "select public.delete_push_address()");
    await as(db, anil, "select public.delete_push_address()");
    await store(db, ravi, squad, SOS);
    expect(await signals()).toEqual([]);
    await setAddress(db, meera, "meera");
    await store(db, ravi, squad, SOS);
    expect(await signals()).toEqual(["sos meera"]);
  });
});

describe("when Google does not work", () => {
  test("an SOS is tried again within seconds, and nobody who has it gets it twice", async () => {
    google.answer = (address, times) => address === "meera" && times < 3 ? { status: 503 } : { status: 200 };
    await store(db, ravi, squad, SOS);
    expect(await signals()).toEqual(["sos anil", "sos meera", "sos meera", "sos meera"]);
    expect(await queue()).toEqual([]);
  });

  test("an SOS is given up after 1 hour and a message after 1 day", async () => {
    google.answer = () => ({ status: 503 });
    await store(db, ravi, squad, TEXT);
    await store(db, ravi, squad, SOS);
    await deliver();
    expect((await queue()).map(({ kind }) => kind)).toEqual(["message", "sos"]);
    await pass(db, "59 minutes");
    google.asked = [];
    expect(await runJob()).toEqual([202]);
    expect(new Set(google.signals)).toEqual(new Set(["message anil", "message meera", "sos anil", "sos meera"]));
    await pass(db, "2 minutes");
    await runJob();
    expect((await queue()).map(({ kind }) => kind)).toEqual(["message"]);
    await pass(db, "22 hours");
    google.answer = () => ({ status: 200 });
    google.asked = [];
    await runJob();
    expect(google.signals).toEqual(["message anil", "message meera"]);
    google.answer = () => ({ status: 503 });
    await store(db, ravi, squad, TEXT);
    await deliver();
    await pass(db, "25 hours");
    google.asked = [];
    expect(await runJob()).toEqual([]);
    expect(await queue()).toEqual([]);
  });

  test("an SOS that goes on is not out of date after a long failure", async () => {
    google.isDown = true;
    await store(db, ravi, squad, SOS);
    await deliver();
    await pass(db, "4 minutes");
    google.isDown = false;
    await store(db, ravi, squad, SOS);
    await deliver();
    expect(google.signals).toEqual(["sos anil", "sos meera"]);
    expect(seconds() - Number(google.asked[0].body.message.data.at)).toBeLessThan(5);
  });

  test("one phone that never gets through does not stop the alarm of the others", async () => {
    google.answer = (address) => address === "meera" ? { status: 500 } : { status: 200 };
    await store(db, ravi, squad, SOS);
    await deliver();
    await pass(db, "5 minutes");
    google.asked = [];
    await store(db, ravi, squad, SOS);
    expect(await signals()).toContain("sos anil");
    expect((await queue()).length).toBe(1);
  });

  test("an alarm that was not sent is dropped after I am safe", async () => {
    google.isDown = true;
    await store(db, ravi, squad, SOS);
    await deliver();
    google.isDown = false;
    await store(db, ravi, squad, SAFE);
    await pass(db, "2 minutes");
    await runJob();
    expect(await signals()).toEqual(["sos_news anil", "sos_news meera"]);
  });

  test("it waits as long as Google asks", async () => {
    google.answer = () => ({ status: 429, code: "QUOTA_EXCEEDED", headers: { "Retry-After": "300" } });
    await store(db, ravi, squad, SOS);
    await deliver();
    expect(google.asked.length).toBe(2);
    await pass(db, "4 minutes");
    expect(await runJob()).toEqual([]);
    await pass(db, "2 minutes");
    expect(await runJob()).toEqual([202]);
  });

  test("one that never answers holds up nobody else", async () => {
    google.answer = (address) => address === "meera" ? "nothing" : { status: 200 };
    const start = Date.now();
    await store(db, ravi, squad, TEXT);
    expect(Date.now() - start).toBeLessThan(1_000);
    const work = deliver();
    await Bun.sleep(900);
    expect(google.signals).toContain("message anil");
    await work;
    expect((await queue())[0].done).toEqual([anil]);
  }, 20_000);

  test("a dead address is deleted, but not one that was renewed", async () => {
    google.answer = (address) => address === "meera" ? { status: 404, code: "UNREGISTERED" } : { status: 200 };
    await store(db, ravi, squad, TEXT);
    await deliver();
    expect(await rows(db, "select address from public.push_addresses order by 1")).toEqual([{ address: "anil" }, { address: "ravi" }]);
    expect(await queue()).toEqual([]);
    await as(db, null, "select public.finish_push('{}', '[]', '[]', $1::jsonb, 0, null)",
      [JSON.stringify([{ user: anil, address: "older one" }])], "service_role");
    expect((await rows(db, "select 1 from public.push_addresses")).length).toBe(2);
  });

  test("a mistake of ours never deletes addresses", async () => {
    google.answer = () => ({ status: 400, code: "INVALID_ARGUMENT" });
    await store(db, ravi, squad, TEXT);
    google.answer = (address) => address === "anil" ? { status: 403, code: "SENDER_ID_MISMATCH" } : { status: 404 };
    await deliver();
    expect((await rows(db, "select 1 from public.push_addresses")).length).toBe(3);
    expect((await queue())[0].done).toEqual([anil]);
  });

  test("if the program breaks off, the lines are free again after 2 minutes", async () => {
    await store(db, ravi, squad, TEXT);
    await as(db, null, "select public.claim_push()", [], "service_role");
    expect(await signals()).toEqual([]);
    await pass(db, "121 seconds");
    await runJob();
    expect(await signals()).toEqual(["message anil", "message meera"]);
  });
});

describe("storing never depends on notifications", () => {
  const storeAll = async () => {
    await store(db, ravi, squad, SOS);
    await store(db, meera, squad, SEEN);
    await store(db, ravi, squad, SAFE);
    await store(db, ravi, squad, TEXT);
    await ask(db, squad, stranger);
    expect((await rows(db, "select 1 from public.squad_messages")).length).toBe(4);
    expect((await rows(db, "select 1 from public.squad_requests")).length).toBe(1);
  };

  test("without pg_net everything waits in the queue, and the job sends it later", async () => {
    await db.exec("alter schema net rename to net_away");
    await storeAll();
    expect((await queue()).length).toBe(4);
    await db.exec("alter schema net_away rename to net");
    await pass(db, "11 seconds");
    await runJob();
    expect(await signals()).toEqual(["message anil", "message meera", "request ravi", "sos_news anil", "sos_news meera"]);
  });

  test("with a broken queue, no settings, or no tables at all", async () => {
    await db.exec("alter table public.push_queue rename to away");
    await storeAll();
    await db.exec("delete from public.squad_messages; delete from public.squad_requests; delete from public.push_settings");
    await storeAll();
    await db.exec("delete from public.squad_messages; delete from public.squad_requests; drop table public.push_settings, public.push_sos, public.push_addresses");
    await storeAll();
    await as(db, meera, "select public.leave_squad($1)", [squad]);
    expect((await rows(db, "select 1 from public.squad_members")).length).toBe(2);
  });

  test("before it is connected, nothing is noted", async () => {
    await db.exec("update public.push_settings set url = null");
    await storeAll();
    expect(await queue()).toEqual([]);
    expect(await rows(db, "select 1 from net.calls")).toEqual([]);
    expect(await refused(as(db, ravi, "select public.send_test_alarm()"))).toBe("notifications not connected");
  });

  test("if the storing is undone, so is the signal", async () => {
    await db.exec("begin");
    await db.query("select set_config('test.user', $1, true)", [ravi]);
    await db.query("insert into public.squad_messages (id, squad_id, payload) values ($1, $2, $3)", [randomUUID(), squad, message(SOS)]);
    await db.exec("rollback");
    expect(await signals()).toEqual([]);
  });

  test("a lost answer and the same message again give one signal", async () => {
    const same = [randomUUID(), squad, message(TEXT)];
    const sql = "insert into public.squad_messages (id, squad_id, payload) values ($1, $2, $3)";
    await as(db, ravi, sql, same);
    expect(await refused(as(db, ravi, sql, same))).toBe("already stored");
    expect(await signals()).toEqual(["message anil", "message meera"]);
  });

  test("an SOS and 100 messages take about as long as before", async () => {
    const time = async () => {
      const start = performance.now();
      await store(db, ravi, squad, SOS);
      for (let i = 0; i < 100; i++) await store(db, ravi, squad, TEXT);
      return performance.now() - start;
    };
    await time();
    await db.exec("delete from public.squad_messages; alter table public.squad_messages disable trigger push_after_message");
    const before = await time();
    await db.exec("delete from public.squad_messages; alter table public.squad_messages enable trigger push_after_message; delete from public.push_queue");
    const after = await time();
    console.log(`101 stored: ${before.toFixed(0)} ms without, ${after.toFixed(0)} ms with notifications`);
    expect((after - before) / 101).toBeLessThan(5);
  });
});

describe("addresses", () => {
  test("an address moves along to a new user, and each user has one", async () => {
    await setAddress(db, stranger, "meera");
    await setAddress(db, anil, "anil 2");
    expect(await rows(db, "select user_id, address from public.push_addresses order by address")).toEqual([
      { user_id: anil, address: "anil 2" }, { user_id: stranger, address: "meera" }, { user_id: ravi, address: "ravi" },
    ]);
  });

  test("only squads the caller is in are kept as muted, and none after leaving one", async () => {
    const other = await newSquad(db, meera);
    await setAddress(db, meera, "meera", [squad, other, randomUUID()]);
    const muted = async () => (await rows(db, "select muted from public.push_addresses where user_id = $1", [meera]))[0].muted;
    expect((await muted()).sort()).toEqual([squad, other].sort());
    await as(db, meera, "select public.leave_squad($1)", [squad]);
    expect(await muted()).toEqual([other]);
    await as(db, meera, "select public.set_push_address('meera', null)");
    expect(await muted()).toEqual([]);
  });

  test("leaving the last squad deletes the address, and so does the caller", async () => {
    await as(db, meera, "select public.leave_squad($1)", [squad]);
    await as(db, anil, "select public.delete_push_address()");
    expect(await rows(db, "select user_id from public.push_addresses")).toEqual([{ user_id: ravi }]);
  });

  test("an address without renewal is deleted after 270 days, and one without a squad after a day", async () => {
    await setAddress(db, stranger, "stranger");
    await pass(db, "269 days");
    await setAddress(db, meera, "meera");
    await db.exec("select public.clean_push()");
    expect((await rows(db, "select address from public.push_addresses order by 1")).map((a) => a.address)).toEqual(["anil", "meera", "ravi"]);
    await pass(db, "2 days");
    await db.exec("select public.clean_push()");
    expect((await rows(db, "select address from public.push_addresses")).map((a) => a.address)).toEqual(["meera"]);
  });

  test("an impossible address is refused", async () => {
    for (const wrong of ["", "x".repeat(1001)]) expect(await refused(setAddress(db, ravi, wrong))).toBe("invalid address");
  });

  test("nobody can read or change anything directly", async () => {
    const tables = ["push_addresses", "push_queue", "push_sos", "push_tests", "push_settings"];
    for (const role of ["anon", "authenticated", "service_role"]) {
      for (const table of tables) {
        expect(await refused(as(db, meera, `select * from public.${table}`, [], role))).toContain("permission denied");
        expect(await refused(as(db, meera, `delete from public.${table}`, [], role))).toContain("permission denied");
      }
    }
  });

  test("each function can be called only by those who need it", async () => {
    const created = [...read("notifications.sql").matchAll(/create function public\.(\w+)/g)].map(([, name]) => name);
    const allowed = await rows(db, `
      select proname, array(select r from unnest(array['anon', 'authenticated', 'service_role']) r
        where has_function_privilege(r, oid, 'execute')) as roles
      from pg_proc where pronamespace = 'public'::regnamespace and proname = any ($1) order by 1`, [`{${created.join(",")}}`]);
    expect(allowed.length).toBe(created.length);
    expect(allowed.filter(({ roles }) => roles.length > 0)).toEqual([
      { proname: "claim_push", roles: ["service_role"] },
      { proname: "delete_push_address", roles: ["authenticated"] },
      { proname: "finish_push", roles: ["service_role"] },
      { proname: "push_checked", roles: ["service_role"] },
      { proname: "push_secret", roles: ["service_role"] },
      { proname: "send_test_alarm", roles: ["authenticated"] },
      { proname: "set_push_address", roles: ["authenticated"] },
    ]);
  });
});

describe("the test alarm", () => {
  test("goes only to the caller, 5 times in 10 minutes", async () => {
    for (let i = 0; i < 5; i++) await as(db, meera, "select public.send_test_alarm()");
    expect(await signals()).toEqual(Array(5).fill("test meera"));
    expect(await refused(as(db, meera, "select public.send_test_alarm()"))).toBe("too many tests");
    await as(db, anil, "select public.send_test_alarm()");
    expect(await signals()).toEqual(["test anil"]);
    await pass(db, "11 minutes");
    await as(db, meera, "select public.send_test_alarm()");
    expect(await signals()).toEqual(["test meera"]);
  });

  test("says so without an address, and is not sent when it is old", async () => {
    expect(await refused(as(db, stranger, "select public.send_test_alarm()"))).toBe("no address");
    await as(db, meera, "select public.send_test_alarm()");
    await pass(db, "11 minutes");
    expect(await signals()).toEqual([]);
  });
});

describe("the program", () => {
  const call = (secret?: string, method = "POST") => program.call(new Request(PROGRAM, {
    method, headers: secret ? { "x-push-secret": secret } : {}, body: method === "POST" ? "{}" : undefined,
  }));
  const secret = async () => (await rows(db, "select secret from public.push_settings"))[0].secret as string;

  test("does nothing without its secret", async () => {
    await store(db, ravi, squad, SOS);
    program.calls.length = 0;
    for (const wrong of [undefined, "x", "sb_secret_test"]) expect((await call(wrong)).status).toBe(401);
    expect((await call(await secret(), "GET")).status).toBe(405);
    expect(program.calls).toEqual([]);
    // A right-looking one does not reach the database again and again either.
    program = await startProgram(db, google);
    for (let i = 0; i < 20; i++) expect((await call("0".repeat(64))).status).toBe(401);
    expect(program.calls).toEqual(["push_secret"]);
    expect(google.asked).toEqual([]);
  });

  test("learns a renewed secret by itself", async () => {
    program = await startProgram(db, google);
    const old = await secret();
    expect((await call(old)).status).toBe(202);
    await connect(db);
    expect(await secret()).not.toBe(old);
    const now = spyOn(Date, "now").mockReturnValue(Date.now() + 6_000);
    expect(await makeCalls(db, program)).toEqual([202]);
    now.mockRestore();
    expect((await call(old)).status).toBe(401);
  });

  test("signs in at Google once an hour, not for every signal", async () => {
    google.signIns = 0;
    program = await startProgram(db, google);
    for (let i = 0; i < 3; i++) {
      await store(db, ravi, squad, SAFE);
      await signals();
    }
    expect(google.signIns).toBe(1);
  });

  test("answers at once and works on afterwards", async () => {
    const works: Promise<unknown>[] = [];
    (globalThis as any).EdgeRuntime = { waitUntil: (work: Promise<unknown>) => works.push(work) };
    google.answer = (address) => address === "meera" ? "nothing" : { status: 200 };
    await store(db, ravi, squad, SOS);
    const start = Date.now();
    expect(await deliver()).toEqual([202]);
    expect(Date.now() - start).toBeLessThan(1_000);
    delete (globalThis as any).EdgeRuntime;
    google.answer = () => ({ status: 200 });
    await Promise.all(works);
    expect(google.signals.filter((signal) => signal === "sos anil").length).toBe(1);
    expect(await queue()).toEqual([]);
  }, 20_000);

  test("works with the old kind of server key too", async () => {
    const seen: any[] = [];
    program = await startProgram(db, google, { SUPABASE_SECRET_KEYS: "", SUPABASE_SERVICE_ROLE_KEY: "sb_secret_test" });
    const real = globalThis.fetch;
    globalThis.fetch = ((url: any, request: any) => { seen.push(request.headers); return real(url, request); }) as any;
    await store(db, ravi, squad, TEXT);
    expect(await signals()).toEqual(["message anil", "message meera"]);
    expect(seen[0].Authorization).toBe("Bearer sb_secret_test");
  });

  test("the log never holds an address, a user or a secret", async () => {
    google.answer = () => ({ status: 500 });
    await store(db, ravi, squad, SOS);
    await deliver();
    const log = (console.error as any).mock.calls.flat().join("\n");
    expect(log).toContain("Google answered 500");
    for (const word of ["meera", ravi, meera, squad, await secret(), "google-access"]) expect(log).not.toContain(word);
  });

  test("the queue is empty after 120 lines, with SOS first", async () => {
    for (let i = 0; i < 119; i++) await store(db, ravi, squad, TEXT);
    await store(db, anil, squad, SOS);
    await deliver();
    expect(google.asked.slice(0, 2).map(({ body }) => body.message.data.kind)).toEqual(["sos", "sos"]);
    expect(await queue()).toEqual([]);
  });
});

/** The query that the owner runs, from docs/phone-tests.md. */
const checkQuery = async () => {
  const page = (await Bun.file(`${import.meta.dir}/../../docs/phone-tests.md`).text()).replaceAll("\r", "");
  return page.split("## The database file for the notifications")[1].split("```sql\n")[1].split("```")[0];
};

describe("what the owner does", () => {
  test("every line of the check says yes, and NO where something is missing", async () => {
    // The stand-in cannot be a real extension, so this one line is looked at on its own.
    const run = async () => {
      const lines = await rows(db, await checkQuery());
      const pgNet = lines.find(({ checked }) => checked.startsWith("The database can start"));
      expect(pgNet.active).toBe("NO");
      return lines.filter((line) => line !== pgNet);
    };
    const no = async () => (await run()).filter(({ active }) => active !== "yes").map(({ checked }) => checked);
    expect((await run()).length).toBe(11);
    expect(await no()).toEqual([]);

    program = await startProgram(db, google, { FCM_SERVICE_ACCOUNT: "" });
    await connect(db);
    expect(await no()).toEqual(["The program answers", "Google accepts the key"]);
    await deliver();
    expect(await no()).toEqual(["Google accepts the key: FCM_SERVICE_ACCOUNT is missing in Supabase"]);

    program = await startProgram(db, google);
    google.answer = () => ({ status: 403 });
    await connect(db);
    await deliver();
    expect(await no()).toEqual(["Google accepts the key: Google does not let this key send, answer 403"]);
    await db.exec("alter table public.squad_messages disable trigger push_after_message; grant select on public.push_settings to anon");
    expect((await no()).length).toBe(3);
  });

  test("the check sends nothing to any phone", async () => {
    program = await startProgram(db, google);
    await connect(db);
    await deliver();
    expect(google.asked.map(({ body }) => body)).toEqual([
      { validate_only: true, message: { topic: "check", data: { kind: "test", at: "0" } } },
    ]);
  });

  test("a wrong key is named, but nothing of it is shown", async () => {
    for (const [key, problem] of [
      ["{", "FCM_SERVICE_ACCOUNT is not the whole file"], ['{"a":1}', "FCM_SERVICE_ACCOUNT is not the right file"],
      [JSON.stringify({ client_email: "a", private_key: "-----BEGIN PRIVATE KEY-----\nTOPSECRET\n", project_id: "a" }), "FCM_SERVICE_ACCOUNT holds a damaged key"],
    ]) {
      program = await startProgram(db, google, { FCM_SERVICE_ACCOUNT: key });
      await connect(db);
      await deliver();
      expect((await rows(db, "select problem from public.push_settings"))[0].problem).toBe(problem);
    }
  });

  test("only the address of a Supabase program can be connected", async () => {
    for (const wrong of ["", "https://evil.example/functions/v1/x", "http://a.supabase.co/functions/v1/x",
      "https://a.supabase.co.evil.example/functions/v1/x", "https://a.supabase.co/rest/v1/x", "https://evil.example/https://a.supabase.co/functions/v1/x"]) {
      expect(await refused(connect(db, wrong))).toContain("This is not the address");
    }
    expect(await connect(db, `  ${PROGRAM}/\n`)).toContain("Connected");
    expect((await rows(db, "select url from public.push_settings"))[0].url).toBe(PROGRAM);
  });

  test("the file stops when run twice or too early, and changes nothing", async () => {
    const before = await rows(db, "select secret from public.push_settings");
    expect(await refused(db.exec(read("notifications.sql")) as Promise<unknown>)).toContain("This file was run before");
    await db.exec("rollback");
    expect(await rows(db, "select secret from public.push_settings")).toEqual(before);
    const early = await open(FILES.slice(0, FILES.indexOf("chat.sql")));
    expect(await refused(early.exec(read("notifications.sql")))).toContain("Run chat.sql first");
    await early.exec("rollback");
    expect(await rows(early, "select to_regclass('public.push_queue') as t")).toEqual([{ t: null }]);
    await early.close();
  });

  test("the notes about the minute job are cleaned up, and only those", async () => {
    await db.exec(`insert into cron.job_run_details
      select jobid, now() - interval '3 days' from cron.job union all select jobid, now() from cron.job`);
    const [{ n }] = await rows(db, "select count(*)::integer as n from cron.job");
    await db.exec("select public.clean_push()");
    expect((await rows(db, "select 1 from cron.job_run_details")).length).toBe(2 * n - 1);
  });
});
