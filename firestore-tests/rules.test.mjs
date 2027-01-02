// Firestore security rules tests for Quran Baanto.
// Run: cd firestore-tests && npm install && npm test   (needs Java for the emulator)
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync } from 'node:fs';
import { createHash } from 'node:crypto';
import {
  initializeTestEnvironment, assertSucceeds, assertFails,
} from '@firebase/rules-unit-testing';
import {
  doc, getDoc, setDoc, updateDoc, deleteDoc, collection, getDocs, query, where,
} from 'firebase/firestore';

const sha256 = (s) => createHash('sha256').update(s, 'utf8').digest('hex');
// Must match FirebaseCoreManager.roomCapabilityDocId / ownerHashForRoom exactly.
const roomIdFor = (code) => sha256(`qb_room_v3_capability:${code.trim().toUpperCase()}`);
const ownerHash = (roomId, uid) => sha256(`qb_owner_v4:${roomId}:${uid}`);

const ROOM = roomIdFor('QBM-TEST2345');
const HOST = 'host-uid', ADMIN = 'admin-uid', MEMBER = 'member-uid', OTHER = 'other-uid';

let env;
const db = (uid) => env.authenticatedContext(uid).firestore();
const now = () => Date.now();

const room = (over = {}) => ({
  name: 'Family Khatm', type: 'KHATM', roomMode: 'ONLINE', totalTarget: 30, roundNumber: 1,
  startYear: 2026, startMonth: 11, isClosedForever: false, closedSummaryText: '',
  hostUidHash: ownerHash(ROOM, HOST), adminHashes: [], updatedAt: now(), ...over,
});
const slot = (uid, over = {}) => ({
  docId: 'x', ownerTokenHash: ownerHash(ROOM, uid), name: 'Ali', allocatedCount: 2, completedCount: 0,
  displayOrder: 1, specificParaNumber: null, isGuestEntry: false, isCompleted: false,
  completedMonthsCsv: '', isAdmin: false, updatedAt: now(), ...over,
});
const roomRef = (uid) => doc(db(uid), 'rooms', ROOM);
const slotRef = (uid, id) => doc(db(uid), 'rooms', ROOM, 'participants', id);

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-quran-baanto',
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') },
  });
});
after(async () => { await env?.cleanup(); });

// Seed: room hosted by HOST with ADMIN as admin; ADMIN and MEMBER each own a slot.
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await setDoc(doc(f, 'rooms', ROOM), room({ adminHashes: [ownerHash(ROOM, ADMIN)] }));
    await setDoc(doc(f, 'rooms', ROOM, 'participants', 'slot_1_admin'), slot(ADMIN, { name: 'Admin', displayOrder: 1 }));
    await setDoc(doc(f, 'rooms', ROOM, 'participants', 'slot_2_member'), slot(MEMBER, { name: 'Member', displayOrder: 2 }));
  });
});

// ---------- rooms ----------
test('anyone can create a room only as its own host (hash computed by the server matches the app)', async () => {
  const id = roomIdFor('QBO-NEWROOM1');
  await assertSucceeds(setDoc(doc(db(OTHER), 'rooms', id), room({ type: 'ONE_TIME_KHATM', hostUidHash: ownerHash(id, OTHER) })));
  const id2 = roomIdFor('QBO-NEWROOM2');
  await assertFails(setDoc(doc(db(OTHER), 'rooms', id2), room({ hostUidHash: ownerHash(id2, HOST) })));
  const id3 = roomIdFor('QBO-NEWROOM3');
  await assertFails(setDoc(doc(db(OTHER), 'rooms', id3), room({ hostUidHash: ownerHash(id3, OTHER), adminHashes: [ownerHash(id3, MEMBER)] })));
});

test('rooms cannot be listed', async () => {
  await assertFails(getDocs(collection(db(MEMBER), 'rooms')));
  await assertSucceeds(getDoc(roomRef(MEMBER)));
});

test('host can rename, change admins and delete; member cannot', async () => {
  await assertFails(updateDoc(roomRef(MEMBER), { name: 'Hijacked', updatedAt: now() }));
  await assertFails(updateDoc(roomRef(MEMBER), { isClosedForever: true, updatedAt: now() }));
  await assertSucceeds(updateDoc(roomRef(HOST), { name: 'Renamed', updatedAt: now() }));
  await assertSucceeds(updateDoc(roomRef(HOST), { adminHashes: [], updatedAt: now() }));
  await assertFails(deleteDoc(roomRef(MEMBER)));
  await assertSucceeds(deleteDoc(roomRef(HOST)));
});

test('admin can change settings but not the admin list or the host', async () => {
  await assertSucceeds(updateDoc(roomRef(ADMIN), { name: 'By admin', updatedAt: now() }));
  await assertFails(updateDoc(roomRef(ADMIN), { adminHashes: [ownerHash(ROOM, ADMIN), ownerHash(ROOM, MEMBER)], updatedAt: now() }));
  await assertFails(updateDoc(roomRef(ADMIN), { hostUidHash: ownerHash(ROOM, ADMIN), updatedAt: now() }));
  await assertFails(deleteDoc(roomRef(ADMIN)));
});

test('a member may close a One-Time Khatm once, and nothing else', async () => {
  const id = roomIdFor('QBO-ONETIME1');
  await env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), 'rooms', id), room({ type: 'ONE_TIME_KHATM', hostUidHash: ownerHash(id, HOST) })));
  const r = doc(db(MEMBER), 'rooms', id);
  await assertFails(updateDoc(r, { isClosedForever: true, name: 'x', updatedAt: now() }));
  await assertSucceeds(updateDoc(r, { isClosedForever: true, closedSummaryText: '30/30', updatedAt: now() }));
  await assertFails(updateDoc(r, { isClosedForever: false, updatedAt: now() }));
});

// ---------- participant slots ----------
test('a new slot must belong to its creator; members cannot self-grant admin', async () => {
  await assertSucceeds(setDoc(slotRef(OTHER, 'slot_3_other'), slot(OTHER, { name: 'Other', displayOrder: 3 })));
  await assertFails(setDoc(slotRef(OTHER, 'slot_4_fake'), slot(MEMBER, { name: 'Fake', displayOrder: 4 })));
  await assertFails(setDoc(slotRef(OTHER, 'slot_5_admin'), slot(OTHER, { name: 'Me', displayOrder: 5, isAdmin: true })));
});

test('owner edits and ticks own slot; nobody else can tick it', async () => {
  await assertSucceeds(updateDoc(slotRef(MEMBER, 'slot_2_member'), { allocatedCount: 3, updatedAt: now() }));
  await assertSucceeds(updateDoc(slotRef(MEMBER, 'slot_2_member'), { isCompleted: true, completedCount: 2, updatedAt: now() }));
  await assertFails(updateDoc(slotRef(MEMBER, 'slot_2_member'), { isAdmin: true, updatedAt: now() }));
  await assertFails(updateDoc(slotRef(OTHER, 'slot_2_member'), { name: 'Renamed', updatedAt: now() }));
  await assertFails(updateDoc(slotRef(OTHER, 'slot_2_member'), { ownerTokenHash: ownerHash(ROOM, OTHER), updatedAt: now() }));
  await assertFails(updateDoc(slotRef(OTHER, 'slot_2_member'), { isCompleted: true, completedCount: 2, updatedAt: now() }));
  await assertFails(updateDoc(slotRef(OTHER, 'slot_2_member'), { completedMonthsCsv: '2026-11', updatedAt: now() }));
});

test('whoever claimed a guest slot can tick it', async () => {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'rooms', ROOM, 'participants', 'slot_9_grandma'),
      slot(MEMBER, { name: 'Grandma', displayOrder: 9, isGuestEntry: true }));
  });
  await assertSucceeds(updateDoc(slotRef(MEMBER, 'slot_9_grandma'), { isCompleted: true, updatedAt: now() }));
  await assertFails(updateDoc(slotRef(OTHER, 'slot_9_grandma'), { isCompleted: true, updatedAt: now() }));
});

test('host and admins manage any slot but cannot tick it', async () => {
  await assertSucceeds(updateDoc(slotRef(HOST, 'slot_2_member'), { name: 'Fixed', isAdmin: true, updatedAt: now() }));
  await assertSucceeds(updateDoc(slotRef(ADMIN, 'slot_2_member'), { allocatedCount: 5, updatedAt: now() }));
  await assertFails(updateDoc(slotRef(HOST, 'slot_2_member'), { isCompleted: true, updatedAt: now() }));
  await assertFails(updateDoc(slotRef(ADMIN, 'slot_2_member'), { completedCount: 1, updatedAt: now() }));
  // An admin still ticks their own slot.
  await assertSucceeds(updateDoc(slotRef(ADMIN, 'slot_1_admin'), { isCompleted: true, updatedAt: now() }));
});

test('host and admins can nudge a member once an hour; members cannot', async () => {
  await assertFails(updateDoc(slotRef(OTHER, 'slot_2_member'), { lastNudgedAt: now(), lastNudgedBy: 'Other' }));
  await assertSucceeds(updateDoc(slotRef(ADMIN, 'slot_2_member'), { lastNudgedAt: now(), lastNudgedBy: 'Admin' }));
  // Again within the hour: refused, even by the host.
  await assertFails(updateDoc(slotRef(HOST, 'slot_2_member'), { lastNudgedAt: now(), lastNudgedBy: 'Host' }));
  // Not in the future.
  await assertFails(updateDoc(slotRef(HOST, 'slot_1_admin'), { lastNudgedAt: now() + 3 * 3600000, lastNudgedBy: 'Host' }));
});

test('only owner, host or admin can delete a slot (anyone once the room is closed)', async () => {
  await assertFails(deleteDoc(slotRef(OTHER, 'slot_2_member')));
  await assertSucceeds(deleteDoc(slotRef(MEMBER, 'slot_2_member')));
  await assertSucceeds(deleteDoc(slotRef(HOST, 'slot_1_admin')));
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'rooms', ROOM, 'participants', 'para_7'), slot(MEMBER, { name: 'M', displayOrder: 7 }));
    await updateDoc(doc(ctx.firestore(), 'rooms', ROOM), { isClosedForever: true });
  });
  await assertSucceeds(deleteDoc(slotRef(OTHER, 'para_7')));
});

test('a user can find and delete their own slots (profile erase / leave room)', async () => {
  const mine = query(collection(db(MEMBER), 'rooms', ROOM, 'participants'), where('ownerTokenHash', '==', ownerHash(ROOM, MEMBER)));
  const snap = await assertSucceeds(getDocs(mine));
  for (const d of snap.docs) await assertSucceeds(deleteDoc(d.ref));
});

// ---------- users ----------
test('profiles are private to their owner', async () => {
  await assertSucceeds(setDoc(doc(db(MEMBER), 'users', MEMBER), { uid: MEMBER, displayName: 'M', isAnonymous: true, updatedAt: now() }));
  await assertFails(getDoc(doc(db(OTHER), 'users', MEMBER)));
  await assertSucceeds(deleteDoc(doc(db(MEMBER), 'users', MEMBER)));
});

// ---------- streak circles ----------
const CIRCLE = sha256('qb_circle_v1:QBC-ABCD2345');
const circle = (over = {}) => ({
  name: 'Fajr Circle', colorIndex: 0, hostUidHash: ownerHash(CIRCLE, HOST),
  collectiveStreakDays: 0, lastEvaluatedDate: '', updatedAt: now(), ...over,
});
const cmember = (over = {}) => ({
  name: 'Ali', currentStreakDays: 3, pagesReadToday: 2, hasCompletedToday: true,
  lastCompletedDate: '2026-11-29', isHost: false, updatedAt: now(), ...over,
});
const circleRef = (uid) => doc(db(uid), 'circles', CIRCLE);
const memberRef = (uid, id) => doc(db(uid), 'circles', CIRCLE, 'members', id);

async function seedCircle() {
  await env.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await setDoc(doc(f, 'circles', CIRCLE), circle());
    await setDoc(doc(f, 'circles', CIRCLE, 'members', ownerHash(CIRCLE, HOST)), cmember({ name: 'Host', isHost: true }));
    await setDoc(doc(f, 'circles', CIRCLE, 'members', ownerHash(CIRCLE, MEMBER)), cmember({ name: 'Member' }));
  });
}

test('circle: only creatable with yourself as host; cannot be listed', async () => {
  const id = sha256('qb_circle_v1:QBC-NEWCIRC2');
  await assertSucceeds(setDoc(doc(db(OTHER), 'circles', id), circle({ hostUidHash: ownerHash(id, OTHER) })));
  const id2 = sha256('qb_circle_v1:QBC-NEWCIRC3');
  await assertFails(setDoc(doc(db(OTHER), 'circles', id2), circle({ hostUidHash: ownerHash(id2, HOST) })));
  await assertFails(getDocs(collection(db(OTHER), 'circles')));
});

test('circle: members can write only their own entry, and cannot self-promote to host', async () => {
  await seedCircle();
  await assertSucceeds(setDoc(memberRef(OTHER, ownerHash(CIRCLE, OTHER)), cmember({ name: 'Other' })));
  await assertFails(setDoc(memberRef(OTHER, ownerHash(CIRCLE, MEMBER)), cmember({ name: 'Hijack' })));
  await assertFails(updateDoc(memberRef(MEMBER, ownerHash(CIRCLE, MEMBER)), { isHost: true, updatedAt: now() }));
  await assertSucceeds(updateDoc(memberRef(MEMBER, ownerHash(CIRCLE, MEMBER)), { pagesReadToday: 9, updatedAt: now() }));
  await assertFails(updateDoc(memberRef(OTHER, ownerHash(CIRCLE, MEMBER)), { pagesReadToday: 0, updatedAt: now() }));
});

test('circle: nudges are limited to once an hour and only touch nudge fields', async () => {
  await seedCircle();
  const target = memberRef(MEMBER, ownerHash(CIRCLE, HOST));
  await assertSucceeds(updateDoc(target, { lastNudgedAt: now(), lastNudgedBy: 'Member' }));
  await assertFails(updateDoc(target, { lastNudgedAt: now(), lastNudgedBy: 'Again' }));
  await assertFails(updateDoc(memberRef(OTHER, ownerHash(CIRCLE, MEMBER)), { lastNudgedAt: now(), name: 'x' }));
});

test('circle: daily page goal is 1-604 and only the host can change it', async () => {
  const id = sha256('qb_circle_v1:QBC-GOALCIR2');
  await assertSucceeds(setDoc(doc(db(OTHER), 'circles', id), circle({ hostUidHash: ownerHash(id, OTHER), dailyPages: 5 })));
  const id2 = sha256('qb_circle_v1:QBC-GOALCIR3');
  await assertFails(setDoc(doc(db(OTHER), 'circles', id2), circle({ hostUidHash: ownerHash(id2, OTHER), dailyPages: 0 })));
  await assertFails(setDoc(doc(db(OTHER), 'circles', id2), circle({ hostUidHash: ownerHash(id2, OTHER), dailyPages: 605 })));
  await assertFails(setDoc(doc(db(OTHER), 'circles', id2), circle({ hostUidHash: ownerHash(id2, OTHER), dailyPages: '2' })));
  await seedCircle();
  await assertFails(updateDoc(circleRef(MEMBER), { dailyPages: 2, updatedAt: now() }));
  await assertSucceeds(updateDoc(circleRef(HOST), { dailyPages: 10, updatedAt: now() }));
});

test('circle: members bump the shared streak by exactly one per day; only host renames or deletes', async () => {
  await seedCircle();
  await assertFails(updateDoc(circleRef(OTHER), { collectiveStreakDays: 1, lastEvaluatedDate: '2026-11-29', updatedAt: now() }));
  await assertFails(updateDoc(circleRef(MEMBER), { collectiveStreakDays: 5, lastEvaluatedDate: '2026-11-29', updatedAt: now() }));
  await assertSucceeds(updateDoc(circleRef(MEMBER), { collectiveStreakDays: 1, lastEvaluatedDate: '2026-11-29', updatedAt: now() }));
  await assertFails(updateDoc(circleRef(MEMBER), { collectiveStreakDays: 2, lastEvaluatedDate: '2026-11-29', updatedAt: now() }));
  // A missed day: the next full day starts it again at 1 (never any other jump).
  await assertSucceeds(updateDoc(circleRef(MEMBER), { collectiveStreakDays: 2, lastEvaluatedDate: '2026-11-30', updatedAt: now() }));
  await assertSucceeds(updateDoc(circleRef(MEMBER), { collectiveStreakDays: 1, lastEvaluatedDate: '2026-12-05', updatedAt: now() }));
  await assertFails(updateDoc(circleRef(MEMBER), { collectiveStreakDays: 9, lastEvaluatedDate: '2026-12-06', updatedAt: now() }));
  await assertFails(updateDoc(circleRef(MEMBER), { name: 'Renamed', updatedAt: now() }));
  await assertSucceeds(updateDoc(circleRef(HOST), { name: 'Renamed', updatedAt: now() }));
  await assertFails(deleteDoc(circleRef(MEMBER)));
  await assertSucceeds(deleteDoc(memberRef(MEMBER, ownerHash(CIRCLE, MEMBER))));
  await assertSucceeds(deleteDoc(circleRef(HOST)));
});

// ---------- profile cards (4.2) ----------
const card = (over = {}) => ({
  name: 'Hamza', currentStreakDays: 30, longestStreakDays: 42, pagesThisYear: 1248, khatms: 3, tiles: 4,
  since: '2026-11', updatedAt: now(), ...over,
});

test('room profile cards: anyone signed in can read; you can write only your own', async () => {
  const mine = ownerHash(ROOM, MEMBER);
  await assertSucceeds(setDoc(doc(db(MEMBER), 'rooms', ROOM, 'profiles', mine), card()));
  await assertSucceeds(getDoc(doc(db(OTHER), 'rooms', ROOM, 'profiles', mine)));
  await assertFails(setDoc(doc(db(OTHER), 'rooms', ROOM, 'profiles', mine), card({ name: 'Fake' })));
  await assertFails(setDoc(doc(db(MEMBER), 'rooms', ROOM, 'profiles', mine), card({ tiles: 11 })));
  await assertFails(setDoc(doc(db(MEMBER), 'rooms', ROOM, 'profiles', mine), card({ email: 'x@y.z' })));
  await assertFails(setDoc(doc(db(MEMBER), 'rooms', roomIdFor('QBM-NOROOM12'), 'profiles', ownerHash(roomIdFor('QBM-NOROOM12'), MEMBER)), card()));
});

test('circle profile cards: own only', async () => {
  const circleId = sha256('qb_circle_v1:QBC-ABCD2345');
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'circles', circleId), {
      name: 'Cousins', colorIndex: 1, dailyPages: 5, hostUidHash: ownerHash(circleId, HOST),
      collectiveStreakDays: 0, lastEvaluatedDate: '', updatedAt: now(),
    });
  });
  const mine = ownerHash(circleId, MEMBER);
  await assertSucceeds(setDoc(doc(db(MEMBER), 'circles', circleId, 'profiles', mine), card()));
  await assertSucceeds(getDoc(doc(db(HOST), 'circles', circleId, 'profiles', mine)));
  await assertFails(setDoc(doc(db(HOST), 'circles', circleId, 'profiles', mine), card()));
});
