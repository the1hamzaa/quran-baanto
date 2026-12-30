import { env, exports } from "cloudflare:workers";
import { importJWK, SignJWT } from "jose";

export async function sha(s: string) {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

export const roomId = (code: string) => sha(`qb_room_v3_capability:${code}`);
export const circleId = (code: string) => sha(`qb_circle_v1:${code}`);
export const ownerOf = (space: string, uid: string) => sha(`qb_owner_v4:${space}:${uid}`);

export async function tokenFor(uid: string, opts: { aud?: string; exp?: number } = {}) {
  const key = await importJWK(JSON.parse((env as any).TEST_PRIVATE_JWK), "RS256");
  const project = (env as any).FIREBASE_PROJECT_ID;
  return new SignJWT({ provider_id: "anonymous" })
    .setProtectedHeader({ alg: "RS256", kid: "test" })
    .setSubject(uid)
    .setAudience(opts.aud ?? project)
    .setIssuer(`https://securetoken.google.com/${project}`)
    .setIssuedAt()
    .setExpirationTime(opts.exp ?? Math.floor(Date.now() / 1000) + 3600)
    .sign(key);
}

/** A made-up person who calls the server with their own sign-in token. */
export function person(uid: string) {
  const call = async (method: string, path: string, body?: unknown) => {
    const res = await (exports as any).default.fetch(
      new Request(`https://api.test${path}`, {
        method,
        headers: { authorization: `Bearer ${await tokenFor(uid)}`, "content-type": "application/json" },
        body: body === undefined ? undefined : JSON.stringify(body),
      }),
    );
    const text = await res.text();
    return { status: res.status, body: text ? JSON.parse(text) : null };
  };
  return {
    uid,
    get: (p: string) => call("GET", p),
    post: (p: string, b?: unknown) => call("POST", p, b ?? {}),
    put: (p: string, b?: unknown) => call("PUT", p, b ?? {}),
    patch: (p: string, b?: unknown) => call("PATCH", p, b ?? {}),
    del: (p: string, b?: unknown) => call("DELETE", p, b),
  };
}

export function slot(docId: string, name: string, extra: Record<string, unknown> = {}) {
  return { docId, name, allocatedCount: 1, completedCount: 0, displayOrder: 1, isGuestEntry: false, isCompleted: false, completedMonthsCsv: "", isAdmin: false, pending: true, ...extra };
}

export const roomSettings = (type = "KHATM", extra: Record<string, unknown> = {}) => ({
  name: "Family khatm", type, totalTarget: 30, roundNumber: 1, startYear: 2027, startMonth: 1, isClosedForever: false, ...extra,
});
