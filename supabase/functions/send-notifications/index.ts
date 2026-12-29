// The program that wakes phones. The database starts it, it takes the waiting lines from there and tells Google.
// It is one file without anything to load, so that it can be pasted into Supabase: Edge Functions, Deploy a new
// function, Via Editor. Its name must be send-notifications, and "Verify JWT" must be off, because the database has no
// sign-in. Whoever calls needs the secret that supabase/notifications.sql makes. The steps are in docs/phone-tests.md.
//
// It needs one secret, FCM_SERVICE_ACCOUNT. The SUPABASE_ ones are there by themselves.
// Never write an address, a user, a key or a secret to the log.

type Kind = "sos" | "sos_news" | "message" | "request" | "test" | "trek";
type Person = { user: string; address: string };
type Line = { line: number; kind: Kind; at: number; age: number; to: Person[] };
/** One signal to one phone. It can stand for several lines. */
type Signal = { person: Person; kind: Kind; at: number; age: number; lines: number[] };
type Outcome = { result: "sent" | "dead" | "given up" | "failed"; problem?: string; wait?: number };

const GOOGLE_SIGN_IN = "https://oauth2.googleapis.com/token";
const GOOGLE_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
const GOOGLE_TIMEOUT_MILLIS = 8_000;
const DATABASE_TIMEOUT_MILLIS = 10_000;
const AT_ONCE = 50;

/** After this no more lines are taken. Supabase stops the program after 150 seconds. */
const MOST_MILLIS = 50_000;

/** How often, and after how long, an SOS is tried again at once. After that the database starts the program again. */
const QUICK_TRIES = 2;
const QUICK_PAUSE_MILLIS = 5_500;

const DAY_SECONDS = 24 * 60 * 60;
const TEST_SECONDS = 10 * 60;

const wait = (millis: number) => new Promise((done) => setTimeout(done, millis));
const text = (e: unknown) => (e instanceof Error ? e.message : String(e));

// The database

/** The new secret key if there is one, and else the old kind. They open the functions that phones may not call. */
function databaseHeaders(): Record<string, string> {
  let key: string | undefined;
  try {
    const keys = JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS") ?? "{}");
    key = keys.default ?? Object.values(keys)[0];
  } catch {
    // Not there. The old key is used.
  }
  if (key) return { apikey: key };
  const old = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  return { apikey: old, Authorization: `Bearer ${old}` };
}

async function database(name: string, parameters: Record<string, unknown> = {}): Promise<any> {
  const response = await fetch(`${Deno.env.get("SUPABASE_URL")}/rest/v1/rpc/${name}`, {
    method: "POST",
    headers: { "Content-Type": "application/json", ...databaseHeaders() },
    body: JSON.stringify(parameters),
    signal: AbortSignal.timeout(DATABASE_TIMEOUT_MILLIS),
  });
  const body = await response.text();
  if (!response.ok) throw new Error(`the database answered ${response.status} to ${name}`);
  return body ? JSON.parse(body) : null;
}

// Who may call

let secret = { value: "", readAt: 0 };

async function isSame(a: string, b: string): Promise<boolean> {
  const digest = async (value: string) =>
    new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value)));
  const [x, y] = [await digest(a), await digest(b)];
  // Looks at every byte, so that the time says nothing about how much was right.
  let difference = 0;
  for (let i = 0; i < x.length; i++) difference |= x[i] ^ y[i];
  return difference === 0;
}

async function mayCall(given: string | null): Promise<boolean> {
  if (!given || !/^[0-9a-f]{64}$/.test(given)) return false;
  if (secret.value && await isSame(given, secret.value)) return true;
  // It may have been renewed. Not asked more often, so that false calls cannot keep the database busy.
  if (Date.now() - secret.readAt < 5_000) return false;
  secret = { value: secret.value, readAt: Date.now() };
  secret = { value: (await database("push_secret")) ?? "", readAt: Date.now() };
  return secret.value !== "" && await isSame(given, secret.value);
}

// Google

type Account = { email: string; key: string; project: string };
let access = { token: "", until: 0 };

function account(): Account {
  const saved = Deno.env.get("FCM_SERVICE_ACCOUNT");
  if (!saved) throw new Error("FCM_SERVICE_ACCOUNT is missing in Supabase");
  let json: any;
  try {
    json = JSON.parse(saved);
  } catch {
    throw new Error("FCM_SERVICE_ACCOUNT is not the whole file");
  }
  if (!json?.client_email || !json.private_key || !/^[a-z0-9-]+$/.test(json.project_id ?? "")) {
    throw new Error("FCM_SERVICE_ACCOUNT is not the right file");
  }
  return { email: json.client_email, key: json.private_key, project: json.project_id };
}

function base64Url(bytes: Uint8Array): string {
  return btoa(String.fromCharCode(...bytes)).replaceAll("+", "-").replaceAll("/", "_").replaceAll("=", "");
}

/** Signs in at Google with the key. The answer is valid for an hour and is kept for that long. */
async function googleAccess(from: Account): Promise<string> {
  if (access.token && Date.now() < access.until) return access.token;
  const encode = (value: unknown) => base64Url(new TextEncoder().encode(JSON.stringify(value)));
  const seconds = Math.floor(Date.now() / 1000);
  const unsigned = `${encode({ alg: "RS256", typ: "JWT" })}.${
    encode({ iss: from.email, scope: GOOGLE_SCOPE, aud: GOOGLE_SIGN_IN, iat: seconds, exp: seconds + 3600 })
  }`;
  let signature: Uint8Array;
  try {
    const der = Uint8Array.from(atob(from.key.replace(/-----[A-Z ]+-----|\s/g, "")), (c) => c.charCodeAt(0));
    const algorithm = { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" };
    const key = await crypto.subtle.importKey("pkcs8", der, algorithm, false, ["sign"]);
    signature = new Uint8Array(await crypto.subtle.sign(algorithm.name, key, new TextEncoder().encode(unsigned)));
  } catch {
    throw new Error("FCM_SERVICE_ACCOUNT holds a damaged key"); // The real error could contain parts of the key.
  }
  const response = await fetch(GOOGLE_SIGN_IN, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${unsigned}.${base64Url(signature)}`,
    }),
    signal: AbortSignal.timeout(GOOGLE_TIMEOUT_MILLIS),
  });
  const body = await response.text();
  if (!response.ok) throw new Error(`Google refused the key with ${response.status}`);
  const answer = JSON.parse(body);
  access = { token: answer.access_token, until: Date.now() + (answer.expires_in - 300) * 1000 };
  return access.token;
}

/**
 * Everything that Google gets about a signal. Nothing may be added here: no name, no squad, no number.
 * This is the released way: data messages with high priority, to a Firebase installation ID.
 */
function forGoogle(signal: Signal) {
  const seconds = (signal.kind === "test" ? TEST_SECONDS : DAY_SECONDS) - signal.age;
  return {
    message: {
      fid: signal.person.address,
      data: { kind: signal.kind, at: String(signal.at) },
      android: {
        priority: "HIGH",
        ttl: `${Math.max(seconds, 0)}s`,
        // While a phone is off, Google keeps only the newest signal for messages, and the newest for treks. Those for an
        // SOS are all kept.
        ...(signal.kind === "message" || signal.kind === "trek" ? { collapse_key: signal.kind } : {}),
      },
    },
  };
}

function askGoogle(project: string, token: string, body: unknown): Promise<Response> {
  return fetch(`https://fcm.googleapis.com/v1/projects/${project}/messages:send`, {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(GOOGLE_TIMEOUT_MILLIS),
  });
}

function secondsToWait(header: string | null): number {
  if (!header) return 0;
  const seconds = /^\d+$/.test(header) ? Number(header) : (Date.parse(header) - Date.now()) / 1000;
  return Number.isFinite(seconds) ? Math.max(0, Math.ceil(seconds)) : 0;
}

async function send(signal: Signal, project: string, token: string): Promise<Outcome> {
  try {
    const response = await askGoogle(project, token, forGoogle(signal));
    const body = await response.text();
    if (response.ok) return { result: "sent" };
    let code = "";
    try {
      code = JSON.parse(body).error?.details?.find((detail: any) => detail.errorCode)?.errorCode ?? "";
    } catch {
      // An answer without details, for example from a server in between.
    }
    if (code === "UNREGISTERED") return { result: "dead" };
    const problem = `Google answered ${response.status}${code ? ` ${code}` : ""}`;
    // It would be refused again. The address stays, because the mistake can also be ours.
    if (response.status === 400 || code === "SENDER_ID_MISMATCH") return { result: "given up", problem };
    if (response.status === 401) access = { token: "", until: 0 };
    const pause = secondsToWait(response.headers.get("Retry-After"));
    return { result: "failed", problem, wait: response.status === 429 ? Math.max(pause, 60) : pause };
  } catch {
    return { result: "failed", problem: "Google did not answer" };
  }
}

// The work

/** One signal of each kind is enough for messages, requests and treks: the phone fetches everything that is new. */
function signalsFor(lines: Line[]): Signal[] {
  const signals: Signal[] = [];
  const together = new Map<string, Signal>();
  for (const { line, kind, at, age, to } of lines) {
    for (const person of to) {
      const isOnce = kind === "message" || kind === "request" || kind === "trek";
      const known = isOnce ? together.get(`${kind} ${person.user}`) : undefined;
      if (known) {
        known.lines.push(line);
        if (at > known.at) Object.assign(known, { at, age });
      } else {
        const signal = { person, kind, at, age, lines: [line] };
        signals.push(signal);
        together.set(`${kind} ${person.user}`, signal);
      }
    }
  }
  return signals;
}

/** Sends one round of lines. True if an SOS should be tried again at once. */
async function sendLines(lines: Line[]): Promise<boolean> {
  const signals = signalsFor(lines);
  const outcomes: Outcome[] = new Array(signals.length);
  try {
    if (signals.length > 0) {
      const from = account();
      const token = await googleAccess(from);
      let next = 0;
      // SOS is first in the list. One phone that is slow holds up nobody else.
      await Promise.all(Array.from({ length: Math.min(AT_ONCE, signals.length) }, async () => {
        while (next < signals.length) {
          const i = next++;
          outcomes[i] = await send(signals[i], from.project, token);
        }
      }));
    }
  } catch (e) {
    const problem = e instanceof DOMException ? "Google did not answer" : text(e);
    signals.forEach((_, i) => outcomes[i] ??= { result: "failed", problem });
  }

  /** The lines to try again, with the seconds that Google asked to wait. */
  const failed = new Map<number, number>();
  const done: { line: number; user: string }[] = [];
  signals.forEach((signal, i) => {
    for (const line of signal.lines) {
      if (outcomes[i].result === "failed") failed.set(line, Math.max(failed.get(line) ?? 0, outcomes[i].wait ?? 0));
      else done.push({ line, user: signal.person.user });
    }
  });
  const report = {
    p_lines: lines.map(({ line }) => line),
    p_failed: [...failed].map(([line, wait]) => ({ line, wait })),
    p_done: done.filter(({ line }) => failed.has(line)),
    p_dead: signals.filter((_, i) => outcomes[i].result === "dead").map(({ person }) => person),
    p_sent: outcomes.filter(({ result }) => result === "sent").length,
    p_problem: outcomes.find(({ problem }) => problem)?.problem ?? null,
  };
  // Without this report everybody would get the signal again after 2 minutes.
  await database("finish_push", report).catch(async () => {
    await wait(1_000);
    await database("finish_push", report);
  });
  if (report.p_problem) console.error(`${failed.size} of ${lines.length} lines are left: ${report.p_problem}`);
  return lines.some(({ line, kind }) => kind === "sos" && failed.get(line) === 0);
}

async function sendAll() {
  const start = Date.now();
  let quickTries = 0;
  while (Date.now() - start < MOST_MILLIS) {
    const lines: Line[] = await database("claim_push");
    const isUrgent = lines.length > 0 && await sendLines(lines);
    if (isUrgent && quickTries < QUICK_TRIES) {
      quickTries++;
      await wait(QUICK_PAUSE_MILLIS * quickTries);
    } else if (lines.length === 0) {
      return;
    }
  }
}

/** Asks Google whether this key may send. With validate_only, Google checks everything and sends nothing. */
async function check() {
  let problem: string | null = null;
  try {
    const from = account();
    const response = await askGoogle(from.project, await googleAccess(from), {
      validate_only: true,
      message: { topic: "check", data: { kind: "test", at: "0" } },
    });
    await response.text();
    if (!response.ok) problem = `Google does not let this key send, answer ${response.status}`;
  } catch (e) {
    problem = e instanceof DOMException ? "Google did not answer" : text(e);
  }
  await database("push_checked", { p_problem: problem });
}

Deno.serve(async (request: Request) => {
  if (request.method !== "POST") return new Response(null, { status: 405 });
  try {
    if (!await mayCall(request.headers.get("x-push-secret"))) return new Response(null, { status: 401 });
  } catch (e) {
    console.error(text(e));
    return new Response(null, { status: 503 });
  }
  const isCheck = (await request.json().catch(() => null))?.check === true;
  const work = (isCheck ? check() : sendAll()).catch((e) => console.error(text(e)));
  // Answers at once, so that the database is not kept waiting by Google. Supabase lets the work go on.
  const runtime = (globalThis as any).EdgeRuntime;
  if (runtime) runtime.waitUntil(work);
  else await work;
  return new Response(null, { status: 202 });
});
