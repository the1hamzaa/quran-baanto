import { importPKCS8, SignJWT } from "jose";
import type { Env } from "./util";

export type PushResult = "ok" | "gone" | "error" | "skipped";

let cached: { token: string; expires: number; project: string } | null = null;

async function accessToken(env: Env): Promise<{ token: string; project: string } | null> {
  if (!env.FCM_SERVICE_ACCOUNT) return null;
  if (cached && cached.expires > Date.now() + 60_000) return cached;
  const sa = JSON.parse(env.FCM_SERVICE_ACCOUNT) as { client_email: string; private_key: string; project_id: string };
  const key = await importPKCS8(sa.private_key, "RS256");
  const now = Math.floor(Date.now() / 1000);
  const assertion = await new SignJWT({ scope: "https://www.googleapis.com/auth/firebase.messaging" })
    .setProtectedHeader({ alg: "RS256", typ: "JWT" })
    .setIssuer(sa.client_email)
    .setSubject(sa.client_email)
    .setAudience("https://oauth2.googleapis.com/token")
    .setIssuedAt(now)
    .setExpirationTime(now + 3600)
    .sign(key);
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }),
  });
  if (!res.ok) return null;
  const j = (await res.json()) as { access_token: string; expires_in: number };
  cached = { token: j.access_token, expires: Date.now() + j.expires_in * 1000, project: sa.project_id };
  return cached;
}

/**
 * Sends one silent, high-priority data push. The app decides what (if anything) to show,
 * so the notification look stays in the app.
 */
export async function sendPush(env: Env, token: string, data: Record<string, string>): Promise<PushResult> {
  const auth = await accessToken(env).catch(() => null);
  if (!auth) return "skipped";
  const res = await fetch(`https://fcm.googleapis.com/v1/projects/${auth.project}/messages:send`, {
    method: "POST",
    headers: { authorization: `Bearer ${auth.token}`, "content-type": "application/json" },
    body: JSON.stringify({ message: { token, data, android: { priority: "high", ttl: "86400s" } } }),
  });
  if (res.ok) return "ok";
  if (res.status === 404) return "gone";
  const text = await res.text().catch(() => "");
  return text.includes("UNREGISTERED") ? "gone" : "error";
}

/** For /health/push: is a key set, and does Google accept it? Reveals nothing about the key itself. */
export async function pushStatus(env: Env): Promise<"missing" | "ok" | "rejected"> {
  if (!env.FCM_SERVICE_ACCOUNT) return "missing";
  const auth = await accessToken(env).catch(() => null);
  return auth ? "ok" : "rejected";
}
