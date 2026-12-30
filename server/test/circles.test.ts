import { env } from "cloudflare:workers";
import { runDurableObjectAlarm } from "cloudflare:test";
import { describe, expect, it } from "vitest";
import { circleId, ownerOf, person, roomId, roomSettings, slot } from "./helpers";

const host = person("c-host");
const amina = person("c-amina");
const bilal = person("c-bilal");

const done = (name: string, day: string) => ({
  name, currentStreakDays: 1, pagesReadToday: 2, hasCompletedToday: true, lastCompletedDate: day, isHost: true,
});
const notYet = (name: string) => ({
  name, currentStreakDays: 0, pagesReadToday: 0, hasCompletedToday: false, lastCompletedDate: "", isHost: true,
});

async function newCircle(code: string) {
  const id = await circleId(code);
  expect((await host.post(`/circles/${id}`, { name: "Sisters", colorIndex: 3, dailyPages: 2 })).body.created).toBe(true);
  return id;
}

describe("circles", () => {
  it("rules 1-2: created once with the caller as host; only the host is marked host", async () => {
    const id = await newCircle("QBC-AAAAAAAA");
    expect((await amina.post(`/circles/${id}`, { name: "Other" })).body.created).toBe(false);
    await host.put(`/circles/${id}/me`, notYet("Host"));
    await amina.put(`/circles/${id}/me`, notYet("Amina"));
    const snap = (await amina.get(`/circles/${id}`)).body;
    expect(snap.name).toBe("Sisters");
    expect(snap.callerIsHost).toBe(false);
    const byName = Object.fromEntries(snap.members.map((m: any) => [m.name, m]));
    expect(byName.Host.isHost).toBe(true);
    expect(byName.Amina.isHost).toBe(false);
    expect(byName.Amina.isMe).toBe(true);
  });

  it("rule 3: only the host sets the daily goal", async () => {
    const id = await newCircle("QBC-BBBBBBBB");
    expect((await amina.patch(`/circles/${id}`, { dailyPages: 10 })).status).toBe(403);
    expect((await host.patch(`/circles/${id}`, { dailyPages: 10 })).body.dailyPages).toBe(10);
  });

  it("rule 4: the shared streak moves only when everyone has read, and breaks after a missed day", async () => {
    const id = await newCircle("QBC-CCCCCCCC");
    await host.put(`/circles/${id}/me`, done("Host", "2027-01-01"));
    await amina.put(`/circles/${id}/me`, notYet("Amina"));
    expect((await host.post(`/circles/${id}/bump`, { today: "2027-01-01" })).body.bumped).toBe(false);

    // Amina finishes: the server notices everyone is done and adds the day itself.
    await amina.put(`/circles/${id}/me`, done("Amina", "2027-01-01"));
    let snap = (await host.get(`/circles/${id}`)).body;
    expect(snap.collectiveStreakDays).toBe(1);
    expect((await host.post(`/circles/${id}/bump`, { today: "2027-01-01" })).body.bumped).toBe(false); // once a day

    await host.put(`/circles/${id}/me`, done("Host", "2027-01-02"));
    await amina.put(`/circles/${id}/me`, done("Amina", "2027-01-02"));
    expect((await host.get(`/circles/${id}`)).body.collectiveStreakDays).toBe(2);

    // A gap (nobody finished on the 3rd): the next full day starts again at 1.
    await host.put(`/circles/${id}/me`, done("Host", "2027-01-04"));
    await amina.put(`/circles/${id}/me`, done("Amina", "2027-01-04"));
    snap = (await host.get(`/circles/${id}`)).body;
    expect(snap.collectiveStreakDays).toBe(1);
    expect(snap.lastEvaluatedDate).toBe("2027-01-04");

    // Outsiders can't bump.
    expect((await bilal.post(`/circles/${id}/bump`, { today: "2027-01-05" })).status).toBe(403);
  });

  it("rule 5: nudges are once an hour, not yourself, and reach only that person's phone", async () => {
    const id = await newCircle("QBC-DDDDDDDD");
    await host.put(`/circles/${id}/me`, notYet("Host"));
    await amina.put(`/circles/${id}/me`, notYet("Amina"));
    await host.put(`/circles/${id}/device`, { token: "host-phone-token-000000000" });
    await amina.put(`/circles/${id}/device`, { token: "amina-phone-token-00000000" });
    const aminaId = await ownerOf(id, "c-amina");

    expect((await amina.post(`/circles/${id}/nudge`, { memberId: aminaId, fromName: "Me" })).status).toBe(422);
    expect((await host.post(`/circles/${id}/nudge`, { memberId: aminaId, fromName: "Host" })).body.ok).toBe(true);
    expect((await host.post(`/circles/${id}/nudge`, { memberId: aminaId, fromName: "Host" })).body.ok).toBe(false);

    const stub = (env as any).CIRCLES.get((env as any).CIRCLES.idFromName(id));
    await runDurableObjectAlarm(stub);
    const sent = (await host.get(`/circles/${id}/debug/pushes`)).body;
    expect(sent).toEqual([{ token: "amina-phone-token-00000000", kind: "circle_nudge" }]);
  });

  it("rule 6: the host deletes for everyone; a member only leaves", async () => {
    const id = await newCircle("QBC-EEEEEEEE");
    await host.put(`/circles/${id}/me`, notYet("Host"));
    await amina.put(`/circles/${id}/me`, notYet("Amina"));
    expect((await amina.del(`/circles/${id}`)).body.deleted).toBe(false);
    expect((await host.get(`/circles/${id}`)).body.members.length).toBe(1);
    expect((await host.del(`/circles/${id}`)).body.deleted).toBe(true);
    expect((await host.get(`/circles/${id}`)).status).toBe(404);
  });
});

describe("push", () => {
  it("room changes reach everyone else's phones in one batch; nudges go only to the nudged", async () => {
    const id = await roomId("PUSHROOM");
    await host.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("h1", "Host")] });
    await amina.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("a1", "Amina")] });
    await bilal.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("b1", "Bilal")] });
    await host.put(`/rooms/${id}/device`, { token: "host-token-00000000000000" });
    await amina.put(`/rooms/${id}/device`, { token: "amina-token-0000000000000" });
    await bilal.put(`/rooms/${id}/device`, { token: "bilal-token-0000000000000" });

    // Amina ticks twice: Host and Bilal get one push each, Amina none.
    await amina.put(`/rooms/${id}/slots/a1`, slot("a1", "Amina", { isCompleted: true }));
    await amina.put(`/rooms/${id}/slots/a1`, slot("a1", "Amina", { isCompleted: true, completedMonthsCsv: "2027-01" }));
    const stub = (env as any).ROOMS.get((env as any).ROOMS.idFromName(id));
    await runDurableObjectAlarm(stub);
    let sent = (await host.get(`/rooms/${id}/debug/pushes`)).body;
    expect(sent.map((p: any) => p.token).sort()).toEqual(["bilal-token-0000000000000", "host-token-00000000000000"]);
    expect(sent.every((p: any) => p.kind === "room")).toBe(true);

    await host.post(`/rooms/${id}/nudge`, { slotIds: ["b1"], fromName: "Host" });
    await runDurableObjectAlarm(stub);
    sent = (await host.get(`/rooms/${id}/debug/pushes`)).body;
    expect(sent.at(-1)).toEqual({ token: "bilal-token-0000000000000", kind: "room_nudge" });
    expect(sent.length).toBe(3);
  });

  it("/me/sync registers the phone and card in every room and circle at once", async () => {
    const r = await roomId("SYNCROOM");
    const c = await circleId("QBC-FFFFFFFF");
    await host.post(`/rooms/${r}/sync`, { room: roomSettings() });
    await host.post(`/circles/${c}`, { name: "C" });
    const card = { name: "Host", currentStreakDays: 1, longestStreakDays: 1, pagesThisYear: 3, khatms: 0, tiles: 0, since: "2026-12" };
    const res = await host.post(`/me/sync`, { token: "host-sync-token-000000000", card, rooms: [r], circles: [c] });
    expect(res.body).toEqual({ ok: true, synced: 2 });
    const mine = await ownerOf(c, "c-host");
    expect((await amina.get(`/circles/${c}/profiles/${mine}`)).body.name).toBe("Host");
  });
});
