export interface Env {
  ROOMS: DurableObjectNamespace;
  CIRCLES: DurableObjectNamespace;
  FIREBASE_PROJECT_ID: string;
  /** Firebase service account JSON for sending pushes. Set as a secret; pushes are skipped without it. */
  FCM_SERVICE_ACCOUNT?: string;
  /** Tests only: public signing keys to accept instead of Google's, and "1" to record pushes instead of sending. */
  TEST_JWKS?: string;
  PUSH_TEST_MODE?: string;
}

export class HttpError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}

export const HOUR = 3_600_000;

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
}

export function errorResponse(e: unknown): Response {
  if (e instanceof HttpError) return json({ error: e.message }, e.status);
  console.error(e);
  return json({ error: "server error" }, 500);
}

export async function sha256Hex(input: string): Promise<string> {
  const bytes = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input));
  return [...new Uint8Array(bytes)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** Same as the app's sanitizeInput: no quotes, angle brackets, backslashes or control characters. */
export function clean(raw: unknown, max: number): string {
  if (typeof raw !== "string") return "";
  return raw.replace(/[<>"'`\\\x00-\x1F\x7F]/g, "").trim().slice(0, max);
}

export function int(raw: unknown, min: number, max: number, fallback: number): number {
  const n = typeof raw === "number" && Number.isFinite(raw) ? Math.trunc(raw) : fallback;
  return Math.min(max, Math.max(min, n));
}

export function bool(raw: unknown): boolean {
  return raw === true;
}

export function ownerHash(spaceId: string, uid: string): Promise<string> {
  return sha256Hex(`qb_owner_v4:${spaceId}:${uid}`);
}

export async function body(req: Request): Promise<any> {
  try {
    return await req.json();
  } catch {
    throw new HttpError(422, "invalid json");
  }
}

export function isDate(s: unknown): s is string {
  return typeof s === "string" && /^\d{4}-\d{2}-\d{2}$/.test(s);
}

export function dayBefore(day: string): string {
  const d = new Date(day + "T00:00:00Z");
  d.setUTCDate(d.getUTCDate() - 1);
  return d.toISOString().slice(0, 10);
}

export interface ProfileCard {
  name: string;
  currentStreakDays: number;
  longestStreakDays: number;
  pagesThisYear: number;
  khatms: number;
  tiles: number;
  since: string;
}

export function profileCard(raw: any): ProfileCard {
  const name = clean(raw?.name, 60);
  if (!name) throw new HttpError(422, "name required");
  return {
    name,
    currentStreakDays: int(raw?.currentStreakDays, 0, 100000, 0),
    longestStreakDays: int(raw?.longestStreakDays, 0, 100000, 0),
    pagesThisYear: int(raw?.pagesThisYear, 0, 1000000, 0),
    khatms: int(raw?.khatms, 0, 100000, 0),
    tiles: int(raw?.tiles, 0, 10, 0),
    since: clean(raw?.since, 7),
  };
}
