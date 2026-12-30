import { DurableObject } from "cloudflare:workers";
import { sendPush } from "./push";
import { body, clean, Env, HttpError, json, ownerHash, profileCard } from "./util";

/** How long room activity is gathered before one push goes out. Nudges skip the wait. */
export const BATCH_MS = 30_000;
const PUSHES_PER_RUN = 40;

export interface Caller {
  uid: string;
  me: string; // owner hash in this space
  spaceId: string;
}

/**
 * What rooms and circles share: profile cards, phones to push to, the push queue and live screens.
 * Each space is one Durable Object with its own SQLite database.
 */
export abstract class SpaceDO extends DurableObject<Env> {
  protected sql: SqlStorage;

  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    this.sql = ctx.storage.sql;
    this.setup();
  }

  private setup() {
    this.sql.exec(`
      CREATE TABLE IF NOT EXISTS meta (k TEXT PRIMARY KEY, v TEXT NOT NULL);
      CREATE TABLE IF NOT EXISTS profiles (owner TEXT PRIMARY KEY, card TEXT NOT NULL, updatedAt INTEGER NOT NULL);
      CREATE TABLE IF NOT EXISTS devices (token TEXT PRIMARY KEY, owner TEXT NOT NULL, updatedAt INTEGER NOT NULL);
      CREATE TABLE IF NOT EXISTS push_queue (token TEXT NOT NULL, kind TEXT NOT NULL, PRIMARY KEY (token, kind));
      CREATE TABLE IF NOT EXISTS push_sent (token TEXT, kind TEXT, at INTEGER);
    `);
    this.migrate();
  }

  protected abstract migrate(): void;

  /** This space's id (the hash of its code), remembered for pushes sent from alarms. */
  protected spaceId(): string {
    return (this.sql.exec("SELECT v FROM meta WHERE k = 'id'").toArray()[0]?.v as string) ?? "";
  }
  protected abstract exists(): boolean;
  protected abstract snapshot(me: string | null): unknown;
  protected abstract handle(req: Request, path: string, c: Caller): Promise<Response>;
  /** The push data key naming this space: "r" for rooms, "c" for circles. */
  protected abstract readonly key: string;

  async fetch(req: Request): Promise<Response> {
    try {
      const uid = req.headers.get("x-qb-uid");
      const spaceId = req.headers.get("x-qb-space");
      if (!uid || !spaceId) throw new HttpError(401, "signed-in caller required");
      const c: Caller = { uid, spaceId, me: await ownerHash(spaceId, uid) };
      if (this.spaceId() !== spaceId) this.sql.exec("INSERT OR REPLACE INTO meta (k, v) VALUES ('id', ?)", spaceId);
      const path = new URL(req.url).pathname.replace(/^\/(rooms|circles)\/[0-9a-f]{64}/, "") || "/";

      if (path === "/live") return this.live(req, c);
      if (path === "/profile" || path.startsWith("/profiles/") || path === "/device" || path === "/sync-me") {
        return await this.shared(req, path, c);
      }
      if (path === "/debug/pushes" && this.env.PUSH_TEST_MODE === "1") {
        return json(this.sql.exec("SELECT token, kind FROM push_sent ORDER BY rowid").toArray());
      }
      return await this.handle(req, path, c);
    } catch (e) {
      if (e instanceof HttpError) return json({ error: e.message }, e.status);
      console.error(e);
      return json({ error: "server error" }, 500);
    }
  }

  private async shared(req: Request, path: string, c: Caller): Promise<Response> {
    const now = Date.now();
    if (!this.exists()) throw new HttpError(404, "not found");
    if (path.startsWith("/profiles/") && req.method === "GET") {
      const row = this.sql.exec("SELECT card FROM profiles WHERE owner = ?", path.slice(10)).toArray()[0];
      if (!row) throw new HttpError(404, "no card");
      return json(JSON.parse(row.card as string));
    }
    if (path === "/profile" && req.method === "PUT") {
      this.putProfile(c.me, await body(req), now);
      return json({ ok: true });
    }
    if (path === "/profile" && req.method === "DELETE") {
      this.sql.exec("DELETE FROM profiles WHERE owner = ?", c.me);
      return json({ ok: true });
    }
    if (path === "/device" && req.method === "PUT") {
      this.putDevice(c.me, (await body(req))?.token, now);
      return json({ ok: true });
    }
    if (path === "/device" && req.method === "DELETE") {
      const token = clean((await body(req))?.token, 4096);
      this.sql.exec("DELETE FROM devices WHERE token = ? AND owner = ?", token, c.me);
      return json({ ok: true });
    }
    if (path === "/sync-me" && req.method === "POST") {
      // One call per space from /me/sync: phone token and profile card together.
      const b = await body(req);
      if (b?.token) this.putDevice(c.me, b.token, now);
      if (b?.card) this.putProfile(c.me, b.card, now);
      return json({ ok: true });
    }
    throw new HttpError(404, "no such route");
  }

  private putProfile(me: string, raw: unknown, now: number) {
    const card = profileCard(raw);
    const prev = this.sql.exec("SELECT card FROM profiles WHERE owner = ?", me).toArray()[0];
    const text = JSON.stringify(card);
    if (prev?.card === text) return; // unchanged: no write
    this.sql.exec("INSERT OR REPLACE INTO profiles (owner, card, updatedAt) VALUES (?, ?, ?)", me, text, now);
  }

  private putDevice(me: string, raw: unknown, now: number) {
    const token = clean(raw, 4096);
    if (token.length < 20) throw new HttpError(422, "token required");
    const prev = this.sql.exec("SELECT owner, updatedAt FROM devices WHERE token = ?", token).toArray()[0];
    // Refresh at most once a day so re-registering on every app start costs nothing.
    if (prev && prev.owner === me && now - (prev.updatedAt as number) < 86_400_000) return;
    this.sql.exec("INSERT OR REPLACE INTO devices (token, owner, updatedAt) VALUES (?, ?, ?)", token, me, now);
  }

  /** Forget everything a person left in this space: cards and phones. */
  protected forget(owner: string) {
    this.sql.exec("DELETE FROM profiles WHERE owner = ?", owner);
    this.sql.exec("DELETE FROM devices WHERE owner = ?", owner);
  }

  // ---------------------------------------------------------------- push

  /** Queues a push to everyone's phones except [except]'s; sent in one batch a little later. */
  protected queueAllExcept(except: string, kind: string) {
    this.sql.exec(
      "INSERT OR IGNORE INTO push_queue (token, kind) SELECT token, ? FROM devices WHERE owner != ?",
      kind,
      except,
    );
    void this.schedule(BATCH_MS);
  }

  /** Queues a push to [owner]'s phones, sent right away. */
  protected queueTo(owner: string, kind: string) {
    this.sql.exec("INSERT OR IGNORE INTO push_queue (token, kind) SELECT token, ? FROM devices WHERE owner = ?", kind, owner);
    void this.schedule(0);
  }

  private async schedule(delay: number) {
    const at = await this.ctx.storage.getAlarm();
    const want = Date.now() + delay;
    if (at === null || at > want) await this.ctx.storage.setAlarm(want);
  }

  async alarm() {
    const rows = this.sql.exec("SELECT token, kind FROM push_queue LIMIT ?", PUSHES_PER_RUN).toArray();
    for (const r of rows) {
      const token = r.token as string;
      const kind = r.kind as string;
      this.sql.exec("DELETE FROM push_queue WHERE token = ? AND kind = ?", token, kind);
      if (this.env.PUSH_TEST_MODE === "1") {
        this.sql.exec("INSERT INTO push_sent (token, kind, at) VALUES (?, ?, ?)", token, kind, Date.now());
        continue;
      }
      const result = await sendPush(this.env, token, { t: kind, [this.key]: this.spaceId() });
      if (result === "gone") this.sql.exec("DELETE FROM devices WHERE token = ?", token);
    }
    const left = this.sql.exec("SELECT COUNT(*) AS n FROM push_queue").one().n as number;
    if (left > 0) await this.ctx.storage.setAlarm(Date.now() + 1000);
  }

  /** Sends straight away (used when the whole space is about to be deleted). */
  protected async pushNow(except: string, kind: string) {
    const rows = this.sql.exec("SELECT token FROM devices WHERE owner != ? LIMIT ?", except, PUSHES_PER_RUN).toArray();
    for (const r of rows) {
      if (this.env.PUSH_TEST_MODE === "1") continue;
      await sendPush(this.env, r.token as string, { t: kind, [this.key]: this.spaceId() }).catch(() => "error");
    }
  }

  // ---------------------------------------------------------------- live screens

  private live(req: Request, c: Caller): Response {
    if (req.headers.get("upgrade") !== "websocket") throw new HttpError(426, "websocket expected");
    if (!this.exists()) throw new HttpError(404, "not found");
    const pair = new WebSocketPair();
    this.ctx.acceptWebSocket(pair[1], [c.me]);
    pair[1].send(JSON.stringify(this.snapshot(c.me)));
    return new Response(null, { status: 101, webSocket: pair[0] });
  }

  async webSocketMessage(ws: WebSocket, msg: string | ArrayBuffer) {
    if (msg === "ping") ws.send("pong");
  }

  async webSocketClose(ws: WebSocket, code: number) {
    try {
      ws.close(code, "bye");
    } catch {}
  }

  /** Sends each open screen its own fresh snapshot ("is this mine?" differs per person). */
  protected broadcast() {
    for (const ws of this.ctx.getWebSockets()) {
      const me = this.ctx.getTags(ws)[0] ?? null;
      try {
        ws.send(this.exists() ? JSON.stringify(this.snapshot(me)) : JSON.stringify({ deleted: true }));
      } catch {}
    }
  }

  protected async wipe() {
    for (const ws of this.ctx.getWebSockets()) {
      try {
        ws.send(JSON.stringify({ deleted: true }));
        ws.close(1000, "deleted");
      } catch {}
    }
    await this.ctx.storage.deleteAlarm();
    const id = this.spaceId();
    await this.ctx.storage.deleteAll();
    this.setup();
    this.sql.exec("INSERT OR REPLACE INTO meta (k, v) VALUES ('id', ?)", id);
  }
}
