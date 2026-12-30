# Quran Baanto server (Cloudflare) — spec

This replaces Firestore. It keeps every rule `firestore.rules` enforces today, moves the
"who may do what" checks from rules into server code, and replaces background polling
with push.

## Pieces

| Piece | What it is |
|---|---|
| Worker (`server/src/index.ts`) | Front door. Checks the Firebase ID token, routes to an object. |
| `RoomDO` | One per online room. SQLite: `room`, `slots`, `profiles`, `devices`. |
| `CircleDO` | One per circle. SQLite: `circle`, `members`, `profiles`, `devices`. |
| FCM | Delivers silent "something changed" pushes; the phone fetches and shows the notification itself. |

Firebase stays for anonymous sign-in and for FCM delivery only.

## Identity (unchanged)

- Every request carries `Authorization: Bearer <Firebase ID token>`.
- The Worker verifies it: RS256, Google's securetoken keys, `aud` = project id,
  `iss` = `https://securetoken.google.com/<project id>`, not expired. `uid` = `sub`.
- Room id = `sha256("qb_room_v3_capability:" + CODE)`. Circle id = `sha256("qb_circle_v1:" + CODE)`.
  The server never sees the code, so the code stays the capability.
- Owner hash in a space = `sha256("qb_owner_v4:" + spaceId + ":" + uid)`, computed by the server.
  The same formula as today, so the app's `myOwnerHash` logic is untouched.

## Roles in a room

- **host**: `room.hostHash == me`.
- **admin**: `me` in `room.adminHashes` (max 20, set by host).
- **manager** = host or admin.
- **member**: anyone signed in who knows the room id.

## Room data

Room: `name` (1–80), `type` ∈ KHATM | ONE_TIME_KHATM | AMAL (fixed at creation), `totalTarget` 1–100000,
`roundNumber` ≥ 1, `startYear`, `startMonth`, `isClosedForever`, `closedSummaryText` (≤120),
`hostHash`, `adminHashes`, `updatedAt`.

Slot: `docId` (≤48), `ownerTokenHash`, `name` (1–60), `allocatedCount` 1–100000,
`completedCount` 0–100000, `displayOrder` 1–200, `specificParaNumber?`, `isGuestEntry`,
`isCompleted`, `completedMonthsCsv` (≤400), `isAdmin`, `updatedAt`, `lastNudgedAt`, `lastNudgedBy` (≤60).

Profile card: `name` 1–60, `currentStreakDays`, `longestStreakDays` 0–100000, `pagesThisYear` 0–1000000,
`khatms` 0–100000, `tiles` 0–10, `since` (≤7), `updatedAt`. Id = writer's owner hash.

All text is sanitised the same way as the app: strip `<>"'\`\\` and control characters, trim, cut to length.

## Room rules

1. **Create** (first sync of an unknown room): caller becomes host, no admins.
2. **Settings**: host may change all; admin may change everything except host and admins;
   any member may close a ONE_TIME_KHATM once (`isClosedForever` false → true, plus summary).
   `type` and host never change.
3. **New slot**: always owned by the caller (guest slots like "Grandma" included). Only a manager may set `isAdmin`.
4. **Own slot**: owner may edit all fields, including progress. `isAdmin` changes only by a manager.
5. **Someone else's slot**: a manager may edit name, allocation, order, para, guest flag and admin badge,
   **never progress** (`isCompleted`, `completedCount`, `completedMonthsCsv`). Others: ignored.
6. **One-time claim**: atomic. Para 1–30; fails with "taken" if `para_N` exists with a name.
7. **Delete a slot**: owner, a manager, or anyone once the room is closed.
8. **Clear all slots**: a manager, or anyone once the room is closed.
9. **Delete my slots**: anyone (own slots only).
10. **Admins**: host only; looks up the owner hashes of the member's own (non-guest) slots by name,
    adds or removes them; never the host. No own slot yet → false when granting, true when removing.
11. **Nudge**: manager only; each slot at most once an hour. Returns how many were nudged.
12. **Delete room**: host only. Everything goes.
13. **Profiles**: read by anyone with the room id; write and delete only your own card.

## Circles

Circle: `name` 1–60, `colorIndex` 0–9, `dailyPages` 1–604, `hostHash`, `collectiveStreakDays`,
`lastEvaluatedDate` (yyyy-mm-dd), `updatedAt`.
Member (id = owner hash): `name`, `currentStreakDays`, `pagesReadToday`, `hasCompletedToday`,
`lastCompletedDate`, `isHost`, `lastNudgedAt`, `lastNudgedBy`, `updatedAt`.

1. **Create if missing**: caller becomes host, streak 0.
2. **My entry**: write freely; `isHost` true only for the host.
3. **Daily goal**: host only.
4. **Collective streak bump** (`today`): only by a member; only if **every** member has
   `hasCompletedToday` with `lastCompletedDate == today`; only once per `today`.
   Yesterday evaluated → +1, otherwise → 1. (Now checked on the server, not trusted from the phone.)
5. **Nudge**: by a member, not yourself, each member at most once an hour.
6. **Delete**: host deletes the circle for everyone; a member removes only their own entry.
7. **Profiles**: as rooms.

## Push (replaces the hourly background checks)

Phones register their FCM token in each room and circle they're in (`devices`: owner hash → token).
All pushes are **data-only, high priority**, so the app decides what to show:

| Event | Push | Who gets it |
|---|---|---|
| Slots change (progress, claims, joins) | `{t:"room", r:<roomId>}` | every device in the room except the one who changed it; batched, at most one per room every 30 s |
| Room nudge | `{t:"room_nudge", r:<roomId>}` | the nudged slots' owners, immediately |
| Room finished / settings changed | `{t:"room", r:<roomId>}` | everyone except the actor |
| Circle nudge | `{t:"circle_nudge", c:<circleId>}` | the nudged member, immediately |

On a push the phone runs the same code as today's workers (fetch, compare, notify). The FCM token
is removed when FCM says it's no longer valid (`UNREGISTERED` / 404).

## Live screens

`GET /rooms/:id/live` and `GET /circles/:id/live` upgrade to a WebSocket (hibernating, so idle
connections aren't billed). After every change the object sends the fresh snapshot to everyone connected.

## HTTP API

All bodies are JSON. Errors: `401` bad token, `403` not allowed, `404` no such room/circle,
`409` para taken, `422` invalid input, `429` too fast.

| Method & path | Does |
|---|---|
| `GET /rooms/:id` | Snapshot: room, slots, `myOwnerHash`, `callerIsHost`, `callerIsAdmin`, `changedAt` |
| `GET /rooms/:id/peek?since=` | `{exists, changedAt}` |
| `POST /rooms/:id/sync` | Room settings + slots, applied by rules 1–5. Members' slots apply only when marked `pending` (changed on that phone). Returns snapshot. |
| `PUT /rooms/:id/slots/:slot` | One slot (rules 3–4). |
| `POST /rooms/:id/claim` | `{para, name, isGuest}` (rule 6). |
| `DELETE /rooms/:id/slots/:slot` | Rule 7. |
| `DELETE /rooms/:id/slots?mine=1` | Rule 9. Without `mine`: rule 8. |
| `POST /rooms/:id/admins` | `{memberName, isAdmin}` (rule 10). |
| `POST /rooms/:id/nudge` | `{slotIds, fromName}` (rule 11). Returns `{nudged}`. |
| `DELETE /rooms/:id` | Rule 12. |
| `PUT /rooms/:id/profile`, `GET /rooms/:id/profiles/:hash`, `DELETE /rooms/:id/profile` | Rule 13. |
| `PUT /rooms/:id/device`, `DELETE /rooms/:id/device` | `{token}` |
| `GET /circles/:id`, `POST /circles/:id` (create if missing), `PUT /circles/:id/me`, `PATCH /circles/:id` (goal), `POST /circles/:id/bump`, `POST /circles/:id/nudge`, `DELETE /circles/:id` | Circle rules 1–6 |
| `PUT /circles/:id/profile`, `GET /circles/:id/profiles/:hash`, `PUT /circles/:id/device` | Circle rule 7, push |
| `POST /me/sync` | `{token?, card?, rooms:[ids], circles:[ids]}`: registers the device and profile card everywhere in one call |

## Limits (free plan)

100,000 requests/day, 100,000 rows written/day, 5 million rows read/day, 50 outgoing calls per request.
So: a sync writes only slots that actually changed, and pushes go out in batches of 40 per alarm run.

## Not carried over

- `users/{uid}` (display name copy): nothing reads it. The name stays on the Firebase account only.
- Room peek-based polling and the 15-minute / hourly workers: replaced by push.
