// The server on the PC: a local database with all files of supabase/, the program send-notifications, and a stand-in for Google.
import { PGlite } from "@electric-sql/pglite";
import { pgcrypto } from "@electric-sql/pglite/contrib/pgcrypto";
import { createVerify, generateKeyPairSync, randomBytes, randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { join } from "node:path";

const folder = join(import.meta.dir, "..");
export const FILES = [
  "setup.sql", "join-approval.sql", "storage-limits.sql", "leaving-and-new-members.sql", "indexes-and-checks.sql",
  "squad-looks.sql", "chat.sql", "notifications.sql", "photos.sql",
  "clean-up.sql", "portraits.sql", "squad-treks.sql",
];
export const PROGRAM = "https://testproject.supabase.co/functions/v1/send-notifications";

export const read = (file: string) => readFileSync(join(folder, file), "utf8").replaceAll("\r", "");
/** The local database has no pg_cron. The stand-in takes its place. */
export const forPc = (sql: string) => sql.replace(/create extension if not exists pg_cron.*\n/, "");

export type Database = {
  exec(sql: string): Promise<unknown>;
  query<T>(sql: string, parameters?: unknown[]): Promise<{ rows: T[] }>;
};

export async function open(files = FILES): Promise<PGlite> {
  const db = await PGlite.create({ extensions: { pgcrypto } });
  await db.exec(read("tests/stand-ins.sql"));
  for (const file of files) await db.exec(forPc(read(file)));
  return db;
}

export async function rows<T = any>(db: Database, sql: string, parameters: unknown[] = []): Promise<T[]> {
  return (await db.query<T>(sql, parameters)).rows;
}

/** Runs one command the way Supabase does for a signed-in phone. */
export async function as<T = any>(db: Database, user: string | null, sql: string, parameters: unknown[] = [], role = "authenticated"): Promise<T[]> {
  await db.exec("begin");
  try {
    await db.query("select set_config('test.user', $1, true)", [user ?? ""]);
    await db.exec(`set local role ${role}`);
    const result = await rows<T>(db, sql, parameters);
    await db.exec("commit");
    return result;
  } catch (e) {
    await db.exec("rollback");
    throw e;
  }
}

export const seconds = () => Math.floor(Date.now() / 1000);

/** A message as the phones make it: a readable start, then something locked. */
export function message(type: number, clock = seconds(), size = 60): string {
  const bytes = randomBytes(size);
  bytes[0] = 1;
  bytes[1] = type;
  bytes.writeUInt32BE(clock, 18);
  return bytes.toString("base64");
}

export const store = (db: Database, user: string, squad: string, type: number, clock?: number, size?: number) =>
  as(db, user, "insert into public.squad_messages (id, squad_id, payload) values ($1, $2, $3)",
    [randomUUID(), squad, message(type, clock, size)]);

export async function newSquad(db: Database, creator: string, others: string[] = []): Promise<string> {
  const squad = randomUUID();
  await as(db, creator, "select public.create_squad($1, 'secret', 'card', 'key')", [squad]);
  for (const user of others) await join_(db, squad, creator, user);
  return squad;
}

export const ask = (db: Database, squad: string, user: string) =>
  as(db, user, "select public.request_join($1, 'secret', 'card')", [squad]);

async function join_(db: Database, squad: string, creator: string, user: string) {
  await ask(db, squad, user);
  const [{ id }] = await rows(db, "select id from public.squad_requests where squad_id = $1 and user_id = $2", [squad, user]);
  const [{ v }] = await rows(db, "select key_version as v from public.squads where id = $1", [squad]);
  await as(db, creator, "select public.accept_request($1, $2, $3, 'key')", [squad, id, v]);
}
export { join_ as joinSquad };

export const setAddress = (db: Database, user: string, address: string, muted: string[] = []) =>
  as(db, user, "select public.set_push_address($1, $2::uuid[])", [address, `{${muted.join(",")}}`]);

export const connect = async (db: Database, url = PROGRAM) =>
  (await rows(db, "select public.connect_notifications($1) as answer", [url]))[0].answer as string;

/** Lets time pass for everything about notifications, by making all of it older. */
export async function pass(db: Database, time: string) {
  await db.exec(`
    update public.push_queue set stored_at = stored_at - interval '${time}', next_try_at = next_try_at - interval '${time}';
    update public.push_sos set started_at = started_at - interval '${time}', last_stored_at = last_stored_at - interval '${time}',
      last_signal_at = last_signal_at - interval '${time}', ended_at = ended_at - interval '${time}',
      ended_clock = ended_clock - extract(epoch from interval '${time}')::bigint;
    update public.push_tests set tested_at = tested_at - interval '${time}';
    update public.push_addresses set renewed_at = renewed_at - interval '${time}';
    update public.squad_members set joined_at = joined_at - interval '${time}';
    alter table public.squad_messages disable trigger user;
    update public.squad_messages set created_at = created_at - interval '${time}';
    alter table public.squad_messages enable trigger user;
  `);
}

// The stand-in for Google

const keys = generateKeyPairSync("rsa", { modulusLength: 2048 });
export const ACCOUNT = JSON.stringify({
  type: "service_account", project_id: "trektalk-test", client_email: "sender@trektalk-test.iam.gserviceaccount.com",
  private_key: keys.privateKey.export({ type: "pkcs8", format: "pem" }),
});

export type Asked = { url: string; headers: Record<string, string>; body: any };
type Answer = { status: number; code?: string; headers?: Record<string, string> } | "nothing";

export class Google {
  asked: Asked[] = [];
  signIns = 0;
  answer: (address: string, times: number) => Answer = () => ({ status: 200 });
  isDown = false;

  /** Kind and address of every signal. */
  get signals() {
    return this.asked.filter(({ body }) => !body.validate_only)
      .map(({ body }) => `${body.message.data.kind} ${body.message.fid}`).sort();
  }

  async reply(url: string, request: RequestInit): Promise<Response> {
    if (this.isDown) throw new TypeError("no connection");
    if (url === "https://oauth2.googleapis.com/token") {
      this.signIns++;
      const jwt = new URLSearchParams(String(request.body)).get("assertion")!;
      const [head, claims, signature] = jwt.split(".");
      const isRight = createVerify("RSA-SHA256").update(`${head}.${claims}`)
        .verify(keys.publicKey, Buffer.from(signature, "base64url"));
      const said = JSON.parse(Buffer.from(claims, "base64url").toString());
      const isFine = isRight && said.aud === url && said.exp - said.iat <= 3600 &&
        said.scope === "https://www.googleapis.com/auth/firebase.messaging";
      return isFine ? Response.json({ access_token: "google-access", expires_in: 3600 }) : new Response("{}", { status: 400 });
    }
    const headers = Object.fromEntries(new Headers(request.headers));
    if (headers.authorization !== "Bearer google-access") return new Response("{}", { status: 401 });
    const body = JSON.parse(String(request.body));
    this.asked.push({ url, headers, body });
    const address = body.message.fid;
    const times = this.asked.filter((asked) => asked.body.message.fid === address).length;
    const answer = this.answer(address, times);
    if (answer === "nothing") {
      return new Promise((_, refuse) => {
        request.signal!.addEventListener("abort", () => refuse(request.signal!.reason));
      });
    }
    return Response.json(
      answer.status === 200 ? { name: "x" } : { error: { status: "X", details: answer.code ? [{ errorCode: answer.code }] : [] } },
      { status: answer.status, headers: answer.headers },
    );
  }
}

// The program

const TYPES: Record<string, string> = {
  p_lines: "bigint[]", p_failed: "jsonb", p_done: "jsonb", p_dead: "jsonb", p_sent: "integer", p_problem: "text",
};

/** A freshly started program: nothing remembered from before. */
export async function startProgram(db: Database, google: Google, environment: Record<string, string> = {}) {
  const env: Record<string, string> = {
    SUPABASE_URL: "https://testproject.supabase.co", SUPABASE_SECRET_KEYS: '{"default":"sb_secret_test"}',
    FCM_SERVICE_ACCOUNT: ACCOUNT, ...environment,
  };
  let handler!: (request: Request) => Promise<Response>;
  const calls: string[] = [];
  const program = { env, calls, call: (request: Request) => handler(request) };
  (globalThis as any).Deno = {
    env: { get: (name: string) => env[name] },
    serve: (given: typeof handler) => { handler = given; },
  };
  globalThis.fetch = (async (input: any, request: RequestInit = {}) => {
    const url = String(input);
    if (!url.startsWith(env.SUPABASE_URL)) return google.reply(url, request);
    const name = url.split("/rpc/")[1];
    calls.push(name);
    if (new Headers(request.headers).get("apikey") !== "sb_secret_test") return new Response("{}", { status: 401 });
    const given = JSON.parse(String(request.body));
    const names = Object.keys(given);
    const values = names.map((key) =>
      given[key] === null || TYPES[key] === "text" ? given[key]
        : TYPES[key] === "bigint[]" ? `{${given[key].join(",")}}` : JSON.stringify(given[key]));
    try {
      const [answer] = await as(db, null,
        `select public.${name}(${names.map((key, i) => `${key} => $${i + 1}::${TYPES[key]}`).join(", ")})::text as answer`,
        values, "service_role");
      // As PostgREST: a text comes in quotes.
      return new Response(name === "push_secret" ? JSON.stringify(answer.answer) : answer.answer || null);
    } catch (e) {
      console.error(name, e);
      return new Response("{}", { status: 400 });
    }
  }) as typeof fetch;
  // The program waits 5.5 and 11 seconds before it tries an SOS again. Here that time passes at once.
  const real = setTimeout;
  if (!(real as any).isFast) {
    globalThis.setTimeout = Object.assign(
      (run: () => void, millis = 0) => millis !== 5_500 && millis !== 11_000 ? real(run, millis)
        : real(async () => { await clock.pass(`${millis / 1000} seconds`); run(); }, 0),
      { isFast: true },
    ) as any;
  }
  clock.pass = (time) => pass(db, time);
  await import(`../functions/send-notifications/index.ts?start=${randomUUID()}`);
  return program;
}
const clock = { pass: async (_: string) => {} };

/** Does what pg_net does after the storing: makes the noted calls. Answers how many there were. */
export async function makeCalls(db: Database, program: { call(request: Request): Promise<Response> }): Promise<number[]> {
  const calls = await rows(db, "delete from net.calls returning url, body, headers");
  const answers: number[] = [];
  for (const { url, body, headers } of calls) {
    answers.push((await program.call(new Request(url, { method: "POST", headers, body: JSON.stringify(body) }))).status);
  }
  return answers;
}
