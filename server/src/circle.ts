import { Caller, SpaceDO } from "./space";
import { body, bool, clean, dayBefore, HOUR, HttpError, int, isDate, json } from "./util";

interface Circle {
  name: string;
  colorIndex: number;
  dailyPages: number;
  hostHash: string;
  collectiveStreakDays: number;
  lastEvaluatedDate: string;
  updatedAt: number;
}

interface Member {
  owner: string;
  name: string;
  currentStreakDays: number;
  pagesReadToday: number;
  hasCompletedToday: boolean;
  lastCompletedDate: string;
  isHost: boolean;
  lastNudgedAt: number;
  lastNudgedBy: string;
  updatedAt: number;
}

export class CircleDO extends SpaceDO {
  protected readonly key = "c";

  protected migrate() {
    this.sql.exec(`
      CREATE TABLE IF NOT EXISTS circle (k INTEGER PRIMARY KEY CHECK (k = 1), data TEXT NOT NULL);
      CREATE TABLE IF NOT EXISTS members (owner TEXT PRIMARY KEY, data TEXT NOT NULL);
    `);
  }

  private circle(): Circle | null {
    const row = this.sql.exec("SELECT data FROM circle WHERE k = 1").toArray()[0];
    return row ? (JSON.parse(row.data as string) as Circle) : null;
  }

  private saveCircle(c: Circle) {
    this.sql.exec("INSERT OR REPLACE INTO circle (k, data) VALUES (1, ?)", JSON.stringify(c));
  }

  protected exists(): boolean {
    return this.circle() !== null;
  }

  private members(): Member[] {
    return this.sql.exec("SELECT data FROM members ORDER BY owner").toArray().map((r) => JSON.parse(r.data as string));
  }

  private member(owner: string): Member | null {
    const row = this.sql.exec("SELECT data FROM members WHERE owner = ?", owner).toArray()[0];
    return row ? JSON.parse(row.data as string) : null;
  }

  private saveMember(m: Member) {
    this.sql.exec("INSERT OR REPLACE INTO members (owner, data) VALUES (?, ?)", m.owner, JSON.stringify(m));
  }

  private need(): Circle {
    const c = this.circle();
    if (!c) throw new HttpError(404, "no such circle");
    return c;
  }

  protected snapshot(me: string | null) {
    const c = this.circle()!;
    return {
      name: c.name,
      colorIndex: c.colorIndex,
      dailyPages: c.dailyPages,
      collectiveStreakDays: c.collectiveStreakDays,
      lastEvaluatedDate: c.lastEvaluatedDate,
      callerIsHost: me !== null && c.hostHash === me,
      members: this.members().map(({ owner, updatedAt, ...m }) => ({ docId: owner, ...m, isMe: owner === me })),
    };
  }

  protected async handle(req: Request, path: string, who: Caller): Promise<Response> {
    const m = req.method;
    if (path === "/" && m === "GET") return json(this.snapshot((this.need(), who.me)));
    if (path === "/" && m === "POST") return this.create(await body(req), who);
    if (path === "/" && m === "PATCH") return this.setGoal(await body(req), who);
    if (path === "/" && m === "DELETE") return this.deleteOrLeave(who);
    if (path === "/me" && m === "PUT") return this.putMe(await body(req), who);
    if (path === "/bump" && m === "POST") return this.bump(await body(req), who);
    if (path === "/nudge" && m === "POST") return this.nudge(await body(req), who);
    throw new HttpError(404, "no such route");
  }

  // Rule 1: create if missing, caller as host.
  private create(b: any, who: Caller): Response {
    if (this.circle()) return json({ created: false, ...this.snapshot(who.me) });
    this.saveCircle({
      name: clean(b?.name, 60) || "Reading Circle",
      colorIndex: int(b?.colorIndex, 0, 9, 0),
      dailyPages: int(b?.dailyPages, 1, 604, 1),
      hostHash: who.me,
      collectiveStreakDays: 0,
      lastEvaluatedDate: "",
      updatedAt: Date.now(),
    });
    return json({ created: true, ...this.snapshot(who.me) });
  }

  // Rule 2: your own entry. Only the host is ever marked host.
  private putMe(b: any, who: Caller): Response {
    const c = this.need();
    const prev = this.member(who.me);
    const next: Member = {
      owner: who.me,
      name: clean(b?.name, 60) || "Member",
      currentStreakDays: int(b?.currentStreakDays, 0, 100000, 0),
      pagesReadToday: int(b?.pagesReadToday, 0, 100000, 0),
      hasCompletedToday: bool(b?.hasCompletedToday),
      lastCompletedDate: isDate(b?.lastCompletedDate) ? b.lastCompletedDate : "",
      isHost: c.hostHash === who.me,
      lastNudgedAt: prev?.lastNudgedAt ?? 0,
      lastNudgedBy: prev?.lastNudgedBy ?? "",
      updatedAt: Date.now(),
    };
    const same = prev && JSON.stringify({ ...prev, updatedAt: 0 }) === JSON.stringify({ ...next, updatedAt: 0 });
    if (!same) {
      this.saveMember(next);
      // The person who just finished may have been the last one today.
      if (next.hasCompletedToday && next.lastCompletedDate) this.evaluate(next.lastCompletedDate);
      this.broadcast();
    }
    return json(this.snapshot(who.me));
  }

  // Rule 3.
  private setGoal(b: any, who: Caller): Response {
    const c = this.need();
    if (c.hostHash !== who.me) throw new HttpError(403, "host only");
    c.dailyPages = int(b?.dailyPages, 1, 604, c.dailyPages);
    c.updatedAt = Date.now();
    this.saveCircle(c);
    this.broadcast();
    return json(this.snapshot(who.me));
  }

  // Rule 4: the shared streak moves only when every member has read on [today].
  private bump(b: any, who: Caller): Response {
    this.need();
    if (!this.member(who.me)) throw new HttpError(403, "members only");
    if (!isDate(b?.today)) throw new HttpError(422, "today required");
    const bumped = this.evaluate(b.today);
    return json({ bumped, ...this.snapshot(who.me) });
  }

  private evaluate(today: string): boolean {
    const c = this.circle();
    const all = this.members();
    if (!c || all.length === 0 || c.lastEvaluatedDate === today) return false;
    // Never move backwards in time (a phone with a wrong clock).
    if (c.lastEvaluatedDate && today < c.lastEvaluatedDate) return false;
    if (!all.every((m) => m.hasCompletedToday && m.lastCompletedDate === today)) return false;
    const kept = c.lastEvaluatedDate === dayBefore(today);
    c.collectiveStreakDays = kept ? Math.min(100000, c.collectiveStreakDays + 1) : 1;
    c.lastEvaluatedDate = today;
    c.updatedAt = Date.now();
    this.saveCircle(c);
    this.broadcast();
    return true;
  }

  // Rule 5.
  private nudge(b: any, who: Caller): Response {
    this.need();
    if (!this.member(who.me)) throw new HttpError(403, "members only");
    const target = typeof b?.memberId === "string" ? this.member(b.memberId) : null;
    if (!target) throw new HttpError(404, "no such member");
    if (target.owner === who.me) throw new HttpError(422, "can't nudge yourself");
    const now = Date.now();
    if (now <= target.lastNudgedAt + HOUR) return json({ ok: false });
    target.lastNudgedAt = now;
    target.lastNudgedBy = clean(b?.fromName, 60) || "A friend";
    this.saveMember(target);
    this.queueTo(target.owner, "circle_nudge");
    this.broadcast();
    return json({ ok: true });
  }

  // Rule 6.
  private async deleteOrLeave(who: Caller): Promise<Response> {
    const c = this.circle();
    if (!c) return json({ ok: true });
    if (c.hostHash === who.me) {
      await this.pushNow(who.me, "circle");
      await this.wipe();
      return json({ ok: true, deleted: true });
    }
    this.sql.exec("DELETE FROM members WHERE owner = ?", who.me);
    this.forget(who.me);
    this.broadcast();
    return json({ ok: true, deleted: false });
  }
}
