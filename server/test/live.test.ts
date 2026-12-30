import { exports } from "cloudflare:workers";
import { expect, it } from "vitest";
import { person, roomId, roomSettings, slot, tokenFor } from "./helpers";

it("an open room screen gets the fresh room straight after someone ticks", async () => {
  const host = person("live-host");
  const amina = person("live-amina");
  const id = await roomId("LIVE");
  await host.post(`/rooms/${id}/sync`, { room: roomSettings() });

  const res = await (exports as any).default.fetch(
    new Request(`https://api.test/rooms/${id}/live`, {
      headers: { upgrade: "websocket", authorization: `Bearer ${await tokenFor("live-host")}` },
    }),
  );
  expect(res.status).toBe(101);
  const ws = res.webSocket!;
  const messages: any[] = [];
  ws.addEventListener("message", (e: MessageEvent) => messages.push(JSON.parse(e.data as string)));
  ws.accept();

  await amina.post(`/rooms/${id}/sync`, { room: roomSettings(), slots: [slot("a1", "Amina")] });
  for (let i = 0; i < 50 && messages.length < 2; i++) await new Promise((r) => setTimeout(r, 10));
  expect(messages[0].participants).toEqual([]);
  expect(messages.at(-1).participants.map((p: any) => p.name)).toEqual(["Amina"]);
  expect(messages.at(-1).callerIsHost).toBe(true); // each screen sees itself
  ws.close();
});
