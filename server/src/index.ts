import { createLocalJWKSet, createRemoteJWKSet, jwtVerify, type JWTVerifyGetKey } from "jose";
import { pushStatus } from "./push";
import { Env, errorResponse, HttpError, json } from "./util";

export { RoomDO } from "./room";
export { CircleDO } from "./circle";

const GOOGLE_KEYS = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
let googleKeys: JWTVerifyGetKey | null = null;

/** Checks a Firebase ID token (anonymous sign-in) and returns the user's uid. */
async function verify(req: Request, env: Env): Promise<string> {
  const header = req.headers.get("authorization") ?? "";
  const token = header.startsWith("Bearer ") ? header.slice(7) : "";
  if (!token) throw new HttpError(401, "sign-in token required");
  const keys = env.TEST_JWKS
    ? createLocalJWKSet(JSON.parse(env.TEST_JWKS))
    : (googleKeys ??= createRemoteJWKSet(new URL(GOOGLE_KEYS)));
  try {
    const { payload } = await jwtVerify(token, keys, {
      algorithms: ["RS256"],
      audience: env.FIREBASE_PROJECT_ID,
      issuer: `https://securetoken.google.com/${env.FIREBASE_PROJECT_ID}`,
    });
    if (typeof payload.sub !== "string" || payload.sub.length === 0 || payload.sub.length > 128) throw new Error("sub");
    return payload.sub;
  } catch {
    throw new HttpError(401, "invalid sign-in token");
  }
}

const SPACE = /^\/(rooms|circles)\/([0-9a-f]{64})(\/.*)?$/;
/** /me/sync reaches every room and circle in one call; this keeps it inside the free plan's 50 calls. */
const MAX_SPACES_PER_SYNC = 45;

/** Forwards to the room's or circle's own object, with the verified caller attached. */
function forward(req: Request, env: Env, kind: string, id: string, uid: string, init?: RequestInit): Promise<Response> {
  const ns = kind === "rooms" ? env.ROOMS : env.CIRCLES;
  const headers = new Headers(init?.headers ?? req.headers);
  headers.delete("authorization");
  headers.set("x-qb-uid", uid); // set here, never taken from the phone
  headers.set("x-qb-space", id);
  return ns.get(ns.idFromName(id)).fetch(new Request(req, { ...init, headers }));
}

export default {
  async fetch(req: Request, env: Env): Promise<Response> {
    try {
      const url = new URL(req.url);
      if (url.pathname === "/health") return json({ ok: true });
      if (url.pathname === "/health/push") return json({ push: await pushStatus(env) });
      const uid = await verify(req, env);

      const m = url.pathname.match(SPACE);
      if (m) return await forward(req, env, m[1], m[2], uid);

      if (url.pathname === "/me/sync" && req.method === "POST") {
        const b: any = await req.json().catch(() => ({}));
        const valid = (ids: unknown) =>
          (Array.isArray(ids) ? ids : []).filter((x): x is string => typeof x === "string" && /^[0-9a-f]{64}$/.test(x));
        const spaces = [
          ...valid(b?.rooms).map((id) => ["rooms", id] as const),
          ...valid(b?.circles).map((id) => ["circles", id] as const),
        ].slice(0, MAX_SPACES_PER_SYNC);
        const payload = JSON.stringify({ token: b?.token, card: b?.card });
        const results = await Promise.all(
          spaces.map(([kind, id]) =>
            forward(new Request(`https://do/${kind}/${id}/sync-me`), env, kind, id, uid, {
              method: "POST",
              headers: { "content-type": "application/json" },
              body: payload,
            })
              .then((r) => r.ok)
              .catch(() => false),
          ),
        );
        return json({ ok: results.every(Boolean), synced: results.filter(Boolean).length });
      }
      throw new HttpError(404, "no such route");
    } catch (e) {
      return errorResponse(e);
    }
  },
} satisfies ExportedHandler<Env>;
