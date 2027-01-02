import { expect, it } from "vitest";
import { ownerHash } from "../src/util";
import { roomId } from "./helpers";

// The same examples as the app's OwnershipHashTest: if these ever differ, nobody could manage their rooms.
it("owner hashes match the app byte for byte", async () => {
  const id = await roomId("QBM-TEST2345");
  expect(id).toBe("002b8118bb071cf8a1881d96a43680bb609cd603c7def2e4acb58f30e73855ee");
  expect(await ownerHash(id, "host-uid")).toBe("f80d2baf577e5c09e4a56df5db1484f0abb8503c270abcf3971a989d63c04da6");
});

it("/health/push says when no notification key is set", async () => {
  const { exports } = await import("cloudflare:workers");
  const res = await (exports as any).default.fetch(new Request("https://api.test/health/push"));
  expect(await res.json()).toEqual({ push: "missing" });
});
