import { exports } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import { ownerOf, person, roomId, roomSettings, slot, tokenFor } from "./helpers";

const host = person("host-uid");
const amina = person("amina-uid");
const bilal = person("bilal-uid");

async function newRoom(code: string, type = "KHATM", slots: unknown[] = []) {
  const id = await roomId(code);
  const res = await host.post(`/rooms/${id}/sync`, { room: roomSettings(type), slots });
  expect(res.status).toBe(200);
  return id;
}

describe("sign-in", () => {
  it("refuses calls without a token, a wrong project or an expired token", async () => {
    const id = await roomId("NOAUTH");
    const plain = await (exports as any).default.fetch(new Request(`https://api.test/rooms/${id}`));
    expect(plain.status).toBe(401);
    for (const token of [await tokenFor("x", { aud: "someone-else" }), await tokenFor("x", { exp: 1000 })]) {
      const r = await (exports as any).default.fetch(
        new Request(`https://api.test/rooms/${id}`, { headers: { authorization: `Bearer ${token}` } }),
      );
      expect(r.status).toBe(401);
    }
  });

  it("ignores identity headers sent by a phone", async () => {
    const id = await newRoom("SPOOF");
    const res = await (exports as any).default.fetch(
      new Request(`https://api.test/rooms/${id}`, {
        headers: { authorization: `Bearer ${await tokenFor("amina-uid")}`, "x-qb-uid": "host-uid" },
      }),
    );
    expect((await res.json() as any).callerIsHost).toBe(false);
  });
});

describe("rooms", () => {
  it("rule 1: the first sync creates the room with the caller as host", async () => {
    const id = await newRoom("R1");
    const snap = (await host.get(`/rooms/${id}`)).body;
    expect(snap.callerIsHost).toBe(true);
    expect(snap.myOwnerHash).toBe(await ownerOf(id, "host-uid"));
    expect((await amina.get(`/rooms/${id}`)).body.callerIsHost).toBe(false);
    expect((await amina.get(`/rooms/${await roomId("NOPE")}`)).status).toBe(404);
  });

  it("rule 2: members can't change settings; admins can; nobody changes the type", async () => {
    const id = await newRoom("R2");
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings("AMAL", { name: "Hacked" }) });
    expect((await host.get(`/rooms/${id}`)).body.name).toBe("Family khatm");

    await amina.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("slot_1_amina", "Amina")] });
    expect((await host.post(`/rooms/${id}/admins`, { memberName: "amina", isAdmin: true })).body.ok).toBe(true);
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings("AMAL", { name: "Renamed" }) });
    const snap = (await host.get(`/rooms/${id}`)).body;
    expect(snap.name).toBe("Renamed");
    expect(snap.type).toBe("KHATM");
  });

  it("rule 2: any member may close a one-time khatm once", async () => {
    const id = await newRoom("R2B", "ONE_TIME_KHATM");
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings("ONE_TIME_KHATM", { isClosedForever: true, closedSummaryText: "Done" }) });
    const snap = (await host.get(`/rooms/${id}`)).body;
    expect(snap.isClosedForever).toBe(true);
    expect(snap.closedSummaryText).toBe("Done");
  });

  it("rules 3-5: new slots are yours; managers can't tick someone else's para", async () => {
    const id = await newRoom("R3");
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("slot_1_amina", "Amina", { isAdmin: true })] });
    let s = (await host.get(`/rooms/${id}`)).body.participants[0];
    expect(s.ownerTokenHash).toBe(await ownerOf(id, "amina-uid"));
    expect(s.isAdmin).toBe(false); // a member can't hand themselves the badge

    // Host renames Amina's slot and tries to tick it: the rename sticks, the tick doesn't.
    await host.post(`/rooms/${id}/sync`, {
      room: roomSettings(),
      slots: [slot("slot_1_amina", "Amina B", { isCompleted: true, completedCount: 1, completedMonthsCsv: "2027-01" })],
    });
    s = (await host.get(`/rooms/${id}`)).body.participants[0];
    expect(s.name).toBe("Amina B");
    expect(s.isCompleted).toBe(false);
    expect(s.completedMonthsCsv).toBe("");

    // Bilal (a plain member) can't touch it at all.
    await bilal.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("slot_1_amina", "Bilal")] });
    expect((await host.get(`/rooms/${id}`)).body.participants[0].name).toBe("Amina B");

    // Amina's phone re-sends an unchanged (not pending) copy: the host's rename survives.
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("slot_1_amina", "Amina", { pending: false })] });
    expect((await host.get(`/rooms/${id}`)).body.participants[0].name).toBe("Amina B");

    // Amina ticks her own.
    expect((await amina.put(`/rooms/${id}/slots/slot_1_amina`, slot("slot_1_amina", "Amina B", { isCompleted: true }))).status).toBe(200);
    expect((await host.get(`/rooms/${id}`)).body.participants[0].isCompleted).toBe(true);
    expect((await bilal.put(`/rooms/${id}/slots/slot_1_amina`, slot("slot_1_amina", "X"))).status).toBe(403);
  });

  it("rule 6: a one-time para can only be claimed once", async () => {
    const id = await newRoom("R6", "ONE_TIME_KHATM");
    expect((await amina.post(`/rooms/${id}/claim`, { para: 12, name: "Amina", isGuest: false })).status).toBe(200);
    expect((await bilal.post(`/rooms/${id}/claim`, { para: 12, name: "Bilal", isGuest: false })).status).toBe(409);
    expect((await bilal.post(`/rooms/${id}/claim`, { para: 31, name: "Bilal" })).status).toBe(422);
    const [s] = (await host.get(`/rooms/${id}`)).body.participants;
    expect(s.docId).toBe("para_12");
    expect(s.specificParaNumber).toBe(12);
  });

  it("rules 7-9: who may delete slots", async () => {
    const id = await newRoom("R7");
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("a1", "Amina"), slot("a2", "Grandma", { isGuestEntry: true })] });
    await bilal.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("b1", "Bilal")] });
    expect((await bilal.del(`/rooms/${id}/slots/a1`)).status).toBe(403);
    expect((await bilal.del(`/rooms/${id}/slots`)).status).toBe(403);
    expect((await host.del(`/rooms/${id}/slots/b1`)).status).toBe(200);
    expect((await amina.del(`/rooms/${id}/slots?mine=1`)).status).toBe(200);
    expect((await host.get(`/rooms/${id}`)).body.participants).toEqual([]);
  });

  it("rule 10: admins are set by the host, by member name, never on guest slots", async () => {
    const id = await newRoom("R10");
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("a1", "Amina")] });
    await bilal.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("g1", "Grandma", { isGuestEntry: true })] });
    expect((await amina.post(`/rooms/${id}/admins`, { memberName: "Amina", isAdmin: true })).status).toBe(403);
    expect((await host.post(`/rooms/${id}/admins`, { memberName: "Grandma", isAdmin: true })).body.ok).toBe(false);
    expect((await host.post(`/rooms/${id}/admins`, { memberName: "AMINA", isAdmin: true })).body.ok).toBe(true);
    expect((await amina.get(`/rooms/${id}`)).body.callerIsAdmin).toBe(true);
    await host.post(`/rooms/${id}/admins`, { memberName: "Amina", isAdmin: false });
    expect((await amina.get(`/rooms/${id}`)).body.callerIsAdmin).toBe(false);
  });

  it("rule 11: nudges are for managers, once an hour per slot", async () => {
    const id = await newRoom("R11");
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("a1", "Amina")] });
    expect((await bilal.post(`/rooms/${id}/nudge`, { slotIds: ["a1"], fromName: "Bilal" })).status).toBe(403);
    expect((await host.post(`/rooms/${id}/nudge`, { slotIds: ["a1", "missing"], fromName: "Host" })).body.nudged).toBe(1);
    expect((await host.post(`/rooms/${id}/nudge`, { slotIds: ["a1"], fromName: "Host" })).body.nudged).toBe(0);
    const s = (await amina.get(`/rooms/${id}`)).body.participants[0];
    expect(s.lastNudgedBy).toBe("Host");
    expect(s.lastNudgedAt).toBeGreaterThan(0);
  });

  it("rule 12: only the host deletes the room", async () => {
    const id = await newRoom("R12", "KHATM", [slot("h1", "Host")]);
    expect((await amina.del(`/rooms/${id}`)).status).toBe(403);
    expect((await host.del(`/rooms/${id}`)).status).toBe(200);
    expect((await host.get(`/rooms/${id}`)).status).toBe(404);
    // The code can be used again afterwards, by whoever syncs first.
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings() });
    expect((await amina.get(`/rooms/${id}`)).body.callerIsHost).toBe(true);
  });

  it("rule 13: profile cards are readable by the room, written only by their owner", async () => {
    const id = await newRoom("R13");
    const card = { name: "Amina", currentStreakDays: 4, longestStreakDays: 9, pagesThisYear: 120, khatms: 1, tiles: 2, since: "2026-11" };
    expect((await amina.put(`/rooms/${id}/profile`, card)).status).toBe(200);
    const read = await host.get(`/rooms/${id}/profiles/${await ownerOf(id, "amina-uid")}`);
    expect(read.body).toEqual(card);
    expect((await host.get(`/rooms/${id}/profiles/${await ownerOf(id, "bilal-uid")}`)).status).toBe(404);
    expect((await amina.put(`/rooms/${id}/profile`, { ...card, name: "" })).status).toBe(422);
  });

  it("cleans text the same way the app does", async () => {
    const id = await newRoom("CLEAN");
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("a1", "<b>Amina</b>\"")] });
    expect((await host.get(`/rooms/${id}`)).body.participants[0].name).toBe("bAmina/b");
  });

  it("peek reports when something last changed", async () => {
    const id = await newRoom("PEEK");
    const first = (await host.get(`/rooms/${id}/peek`)).body;
    expect(first.exists).toBe(true);
    await new Promise((r) => setTimeout(r, 5));
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("a1", "Amina")] });
    expect((await host.get(`/rooms/${id}/peek`)).body.changedAt).toBeGreaterThan(first.changedAt);
    expect((await host.get(`/rooms/${await roomId("NONE")}/peek`)).body.exists).toBe(false);
  });
});
