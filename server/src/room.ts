import { Caller, SpaceDO } from "./space";
import { body, bool, clean, HOUR, HttpError, int, json } from "./util";

const TYPES = ["KHATM", "ONE_TIME_KHATM", "AMAL"] as const;
type RoomType = (typeof TYPES)[number];

interface Room {
  name: string;
  type: RoomType;
  totalTarget: number;
  roundNumber: number;
  startYear: number;
  startMonth: number;
  isClosedForever: boolean;
  closedSummaryText: string;
  hostHash: string;
  adminHashes: string[];
  updatedAt: number;
  changedAt: number;
}

export interface Slot {
  docId: string;
  ownerTokenHash: string;
  name: string;
  allocatedCount: number;
  completedCount: number;
  displayOrder: number;
  specificParaNumber: number | null;
  isGuestEntry: boolean;
  isCompleted: boolean;
  completedMonthsCsv: string;
  isAdmin: boolean;
  updatedAt: number;
  lastNudgedAt: number;
  lastNudgedBy: string;
}

/** Fields only the slot's owner may change: only the reader marks their own para as read. */
const PROGRESS = ["isCompleted", "completedCount", "completedMonthsCsv"] as const;
/** Fields a host/admin may change on someone else's slot. */
const MANAGED = ["name", "allocatedCount", "displayOrder", "specificParaNumber", "isGuestEntry"] as const;

function validDocId(id: unknown): string {
  if (typeof id !== "string" || !/^[A-Za-z0-9_]{1,48}$/.test(id)) throw new HttpError(422, "bad slot id");
  return id;
}

/** A slot as sent by a phone, cleaned the same way the app cleans it. */
function slotInput(raw: any): Omit<Slot, "ownerTokenHash" | "updatedAt" | "lastNudgedAt" | "lastNudgedBy"> {
  const name = clean(raw?.name, 60);
  if (!name) throw new HttpError(422, "slot name required");
  const para = raw?.specificParaNumber;
  return {
    docId: validDocId(raw?.docId),
    name,
    allocatedCount: int(raw?.allocatedCount, 1, 100000, 1),
    completedCount: int(raw?.completedCount, 0, 100000, 0),
    displayOrder: int(raw?.displayOrder, 1, 200, 1),
    specificParaNumber: typeof para === "number" ? int(para, 1, 30, 1) : null,
    isGuestEntry: bool(raw?.isGuestEntry),
    isCompleted: bool(raw?.isCompleted),
    completedMonthsCsv: clean(raw?.completedMonthsCsv, 400),
    isAdmin: bool(raw?.isAdmin),
  };
}

export class RoomDO extends SpaceDO {
  protected readonly key = "r";

  protected migrate() {
    this.sql.exec(`
      CREATE TABLE IF NOT EXISTS room (k INTEGER PRIMARY KEY CHECK (k = 1), data TEXT NOT NULL);
      CREATE TABLE IF NOT EXISTS slots (
        docId TEXT PRIMARY KEY, ownerTokenHash TEXT NOT NULL, name TEXT NOT NULL,
        allocatedCount INTEGER NOT NULL, completedCount INTEGER NOT NULL, displayOrder INTEGER NOT NULL,
        specificParaNumber INTEGER, isGuestEntry INTEGER NOT NULL, isCompleted INTEGER NOT NULL,
        completedMonthsCsv TEXT NOT NULL, isAdmin INTEGER NOT NULL, updatedAt INTEGER NOT NULL,
        lastNudgedAt INTEGER NOT NULL DEFAULT 0, lastNudgedBy TEXT NOT NULL DEFAULT ''
      );
    `);
  }

  private room(): Room | null {
    const row = this.sql.exec("SELECT data FROM room WHERE k = 1").toArray()[0];
    return row ? (JSON.parse(row.data as string) as Room) : null;
  }

  private saveRoom(r: Room) {
    this.sql.exec("INSERT OR REPLACE INTO room (k, data) VALUES (1, ?)", JSON.stringify(r));
  }

  protected exists(): boolean {
    return this.room() !== null;
  }

  private slots(): Slot[] {
    return this.sql.exec("SELECT * FROM slots ORDER BY displayOrder, docId").toArray().map((r: any) => ({
      ...r,
      isGuestEntry: r.isGuestEntry === 1,
      isCompleted: r.isCompleted === 1,
      isAdmin: r.isAdmin === 1,
    }));
  }

  private slot(docId: string): Slot | null {
    return this.slots().find((s) => s.docId === docId) ?? null;
  }

  private writeSlot(s: Slot) {
    this.sql.exec(
      `INSERT OR REPLACE INTO slots (docId, ownerTokenHash, name, allocatedCount, completedCount, displayOrder,
        specificParaNumber, isGuestEntry, isCompleted, completedMonthsCsv, isAdmin, updatedAt, lastNudgedAt, lastNudgedBy)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
      s.docId, s.ownerTokenHash, s.name, s.allocatedCount, s.completedCount, s.displayOrder,
      s.specificParaNumber, s.isGuestEntry ? 1 : 0, s.isCompleted ? 1 : 0, s.completedMonthsCsv,
      s.isAdmin ? 1 : 0, s.updatedAt, s.lastNudgedAt, s.lastNudgedBy,
    );
  }

  private isManager(r: Room, me: string) {
    return r.hostHash === me || r.adminHashes.includes(me);
  }

  protected snapshot(me: string | null) {
    const r = this.room()!;
    return {
      name: r.name,
      type: r.type,
      totalTarget: r.totalTarget,
      roundNumber: r.roundNumber,
      startYear: r.startYear,
      startMonth: r.startMonth,
      isClosedForever: r.isClosedForever,
      closedSummaryText: r.closedSummaryText || null,
      participants: this.slots(),
      myOwnerHash: me,
      callerIsHost: me !== null && r.hostHash === me,
      callerIsAdmin: me !== null && r.adminHashes.includes(me),
      changedAt: r.changedAt,
    };
  }

  /** Something changed: bump the change time, refresh open screens, and tell everyone else's phones. */
  private changed(actor: string, push = true) {
    const r = this.room();
    if (!r) return;
    r.changedAt = Date.now();
    this.saveRoom(r);
    this.broadcast();
    if (push) this.queueAllExcept(actor, "room");
  }

  private need(): Room {
    const r = this.room();
    if (!r) throw new HttpError(404, "no such room");
    return r;
  }

  protected async handle(req: Request, path: string, c: Caller): Promise<Response> {
    const m = req.method;
    if (path === "/" && m === "GET") return json(this.snapshot((this.need(), c.me)));
    if (path === "/peek" && m === "GET") {
      const r = this.room();
      return json({ exists: r !== null, changedAt: r?.changedAt ?? 0 });
    }
    if (path === "/sync" && m === "POST") return this.sync(await body(req), c);
    if (path === "/claim" && m === "POST") return this.claim(await body(req), c);
    if (path === "/admins" && m === "POST") return this.setAdmin(await body(req), c);
    if (path === "/nudge" && m === "POST") return this.nudge(await body(req), c);
    if (path === "/" && m === "DELETE") return this.deleteRoom(c);
    if (path === "/slots" && m === "DELETE") {
      return new URL(req.url).searchParams.get("mine") === "1" ? this.deleteMine(c) : this.clearAll(c);
    }
    const slotPath = path.match(/^\/slots\/([^/]+)$/);
    if (slotPath && m === "PUT") return this.putSlot(validDocId(slotPath[1]), await body(req), c);
    if (slotPath && m === "DELETE") return this.deleteSlot(validDocId(slotPath[1]), c);
    throw new HttpError(404, "no such route");
  }

  // Rules 1–5: room settings plus any number of slots, each applied by who owns it.
  private sync(b: any, c: Caller): Response {
    const now = Date.now();
    let r = this.room();
    const s = b?.room ?? {};
    const settings = {
      name: clean(s.name, 80) || "Online Room",
      totalTarget: int(s.totalTarget, 1, 100000, 30),
      roundNumber: int(s.roundNumber, 1, 1_000_000, 1),
      startYear: int(s.startYear, 2000, 3000, new Date().getUTCFullYear()),
      startMonth: int(s.startMonth, 1, 12, 1),
      isClosedForever: bool(s.isClosedForever),
      closedSummaryText: clean(s.closedSummaryText, 120),
    };
    let settingsChanged = false;

    if (!r) {
      // Rule 1: the first person to sync an unknown room is its host, with no admins.
      if (!TYPES.includes(s.type)) throw new HttpError(422, "room type required");
      r = { ...settings, type: s.type, hostHash: c.me, adminHashes: [], updatedAt: now, changedAt: now };
      this.saveRoom(r);
      settingsChanged = true;
    } else if (this.isManager(r, c.me)) {
      // Rule 2: managers change settings; type, host and admins never change here.
      const before = JSON.stringify({ ...r, updatedAt: 0, changedAt: 0 });
      const next = { ...r, ...settings };
      if (JSON.stringify({ ...next, updatedAt: 0, changedAt: 0 }) !== before) {
        r = { ...next, updatedAt: now };
        this.saveRoom(r);
        settingsChanged = true;
      }
    } else if (r.type === "ONE_TIME_KHATM" && !r.isClosedForever && settings.isClosedForever) {
      // Any member may close a finished one-time khatm, once.
      r = { ...r, isClosedForever: true, closedSummaryText: settings.closedSummaryText, updatedAt: now };
      this.saveRoom(r);
      settingsChanged = true;
    }

    const manager = this.isManager(r, c.me);
    const incoming: any[] = Array.isArray(b?.slots) ? b.slots.slice(0, 100) : [];
    let slotsChanged = 0;
    for (const raw of incoming) {
      // Members send only what changed on their phone (as before), so a stale copy can't undo a host's edit.
      if (!manager && raw?.pending !== true) continue;
      if (this.applySlot(slotInput(raw), c.me, manager, now)) slotsChanged++;
    }
    if (settingsChanged || slotsChanged > 0) this.changed(c.me);
    return json(this.snapshot(c.me));
  }

  /** Rules 3–5 for one slot. Returns true if anything was written. */
  private applySlot(input: ReturnType<typeof slotInput>, me: string, manager: boolean, now: number): boolean {
    const existing = this.slot(input.docId);
    let next: Slot;
    if (!existing) {
      // Rule 3: a new slot belongs to whoever adds it; only managers hand out the admin badge.
      next = { ...input, ownerTokenHash: me, isAdmin: manager && input.isAdmin, updatedAt: now, lastNudgedAt: 0, lastNudgedBy: "" };
    } else if (existing.ownerTokenHash === me) {
      // Rule 4: your own slot, progress included.
      next = { ...existing, ...input, isAdmin: manager ? input.isAdmin : existing.isAdmin, updatedAt: now };
    } else if (manager) {
      // Rule 5: someone else's slot: everything but progress.
      next = { ...existing, isAdmin: input.isAdmin, updatedAt: now };
      for (const k of MANAGED) (next as any)[k] = input[k];
    } else {
      return false;
    }
    if (existing && sameSlot(existing, next)) return false;
    this.writeSlot(next);
    return true;
  }

  private putSlot(docId: string, b: any, c: Caller): Response {
    const r = this.need();
    const input = slotInput({ ...b, docId });
    const existing = this.slot(docId);
    if (existing && existing.ownerTokenHash !== c.me) throw new HttpError(403, "not your slot");
    // A single-slot write never grants the admin badge.
    const wrote = this.applySlot({ ...input, isAdmin: existing?.isAdmin ?? false }, c.me, false, Date.now());
    if (wrote) this.changed(c.me);
    void r;
    return json(this.snapshot(c.me));
  }

  // Rule 6: an atomic one-time claim. Durable Objects run one request at a time, so no race.
  private claim(b: any, c: Caller): Response {
    const r = this.need();
    const para = b?.para;
    const name = clean(b?.name, 60);
    if (typeof para !== "number" || para < 1 || para > 30 || !Number.isInteger(para) || !name) {
      throw new HttpError(422, "para 1-30 and a name required");
    }
    if (r.isClosedForever) throw new HttpError(403, "room is closed");
    const docId = `para_${para}`;
    if (this.slot(docId)?.name) throw new HttpError(409, "already claimed");
    this.writeSlot({
      docId, ownerTokenHash: c.me, name, allocatedCount: 1, completedCount: 0, displayOrder: para,
      specificParaNumber: para, isGuestEntry: bool(b?.isGuest), isCompleted: false, completedMonthsCsv: "",
      isAdmin: false, updatedAt: Date.now(), lastNudgedAt: 0, lastNudgedBy: "",
    });
    this.changed(c.me);
    return json(this.snapshot(c.me));
  }

  // Rule 7.
  private deleteSlot(docId: string, c: Caller): Response {
    const r = this.need();
    const s = this.slot(docId);
    if (!s) return json({ ok: true });
    if (s.ownerTokenHash !== c.me && !this.isManager(r, c.me) && !r.isClosedForever) {
      throw new HttpError(403, "not allowed");
    }
    this.sql.exec("DELETE FROM slots WHERE docId = ?", docId);
    this.changed(c.me);
    return json({ ok: true });
  }

  // Rule 8.
  private clearAll(c: Caller): Response {
    const r = this.need();
    if (!this.isManager(r, c.me) && !r.isClosedForever) throw new HttpError(403, "not allowed");
    this.sql.exec("DELETE FROM slots");
    this.changed(c.me);
    return json({ ok: true });
  }

  // Rule 9: leaving, or erasing your own data. Takes your card and phone with you.
  private deleteMine(c: Caller): Response {
    if (!this.room()) return json({ ok: true });
    const n = this.sql.exec("SELECT COUNT(*) AS n FROM slots WHERE ownerTokenHash = ?", c.me).one().n as number;
    this.sql.exec("DELETE FROM slots WHERE ownerTokenHash = ?", c.me);
    this.forget(c.me);
    if (n > 0) this.changed(c.me);
    return json({ ok: true });
  }

  // Rule 10.
  private setAdmin(b: any, c: Caller): Response {
    const r = this.need();
    if (r.hostHash !== c.me) throw new HttpError(403, "host only");
    const name = clean(b?.memberName, 60).toLowerCase();
    const grant = bool(b?.isAdmin);
    if (!name) throw new HttpError(422, "member name required");
    const hashes = [
      ...new Set(
        this.slots()
          .filter((s) => !s.isGuestEntry && s.name.trim().toLowerCase() === name && s.ownerTokenHash !== r.hostHash)
          .map((s) => s.ownerTokenHash),
      ),
    ];
    if (hashes.length === 0) return json({ ok: !grant });
    const set = new Set(r.adminHashes);
    for (const h of hashes) grant ? set.add(h) : set.delete(h);
    r.adminHashes = [...set].slice(0, 20);
    r.updatedAt = Date.now();
    this.saveRoom(r);
    this.changed(c.me, false);
    return json({ ok: true });
  }

  // Rule 11.
  private nudge(b: any, c: Caller): Response {
    const r = this.need();
    if (!this.isManager(r, c.me)) throw new HttpError(403, "host or admin only");
    const by = clean(b?.fromName, 60) || "Your room admin";
    const ids: string[] = Array.isArray(b?.slotIds) ? [...new Set<string>(b.slotIds)].slice(0, 200) : [];
    const now = Date.now();
    let nudged = 0;
    const owners = new Set<string>();
    for (const id of ids) {
      const s = typeof id === "string" ? this.slot(id) : null;
      if (!s || now <= s.lastNudgedAt + HOUR) continue;
      this.sql.exec("UPDATE slots SET lastNudgedAt = ?, lastNudgedBy = ? WHERE docId = ?", now, by, s.docId);
      owners.add(s.ownerTokenHash);
      nudged++;
    }
    for (const o of owners) if (o !== c.me) this.queueTo(o, "room_nudge");
    if (nudged > 0) this.changed(c.me, false);
    return json({ nudged });
  }

  // Rule 12.
  private async deleteRoom(c: Caller): Promise<Response> {
    const r = this.room();
    if (!r) return json({ ok: true });
    if (r.hostHash !== c.me) throw new HttpError(403, "host only");
    await this.pushNow(c.me, "room");
    await this.wipe();
    return json({ ok: true });
  }
}

function sameSlot(a: Slot, b: Slot): boolean {
  const strip = (s: Slot) => JSON.stringify({ ...s, updatedAt: 0 });
  return strip(a) === strip(b);
}

export { PROGRESS };
