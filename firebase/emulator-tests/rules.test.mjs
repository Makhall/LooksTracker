import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} from '@firebase/rules-unit-testing';
import {
  collection,
  doc,
  getDoc,
  getDocs,
  serverTimestamp,
  setDoc,
  updateDoc,
} from 'firebase/firestore';
import { get, ref, remove, set } from 'firebase/database';

let testEnv;

const rules = (name) => readFileSync(new URL(`../${name}`, import.meta.url), 'utf8');

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: 'demo-looks',
    firestore: { rules: rules('firestore.rules'), host: '127.0.0.1', port: 8080 },
    database: { rules: rules('database.rules.json'), host: '127.0.0.1', port: 9000 },
  });
});

after(async () => {
  await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

const profile = () => ({
  displayName: 'Alice',
  photoUrl: null,
  preferredLanguage: 'id',
  createdAt: serverTimestamp(),
  updatedAt: serverTimestamp(),
});

const alice = () => testEnv.authenticatedContext('alice').firestore();
const bob = () => testEnv.authenticatedContext('bob').firestore();
const anon = () => testEnv.unauthenticatedContext().firestore();

describe('users profile rules', () => {
  it('lets a user create and read their own profile', async () => {
    const db = alice();
    await assertSucceeds(setDoc(doc(db, 'users/alice'), profile()));
    await assertSucceeds(getDoc(doc(db, 'users/alice')));
  });

  it('rejects unauthenticated profile access', async () => {
    await assertFails(setDoc(doc(anon(), 'users/alice'), profile()));
    await assertFails(getDoc(doc(anon(), 'users/alice')));
  });

  it('blocks reading or writing another user profile', async () => {
    await assertSucceeds(setDoc(doc(alice(), 'users/alice'), profile()));
    await assertFails(getDoc(doc(bob(), 'users/alice')));
    await assertFails(setDoc(doc(bob(), 'users/alice'), profile()));
  });

  it('blocks listing the users collection', async () => {
    await assertSucceeds(setDoc(doc(alice(), 'users/alice'), profile()));
    await assertFails(getDocs(collection(alice(), 'users')));
  });

  it('allows validated updates only', async () => {
    const db = alice();
    await assertSucceeds(setDoc(doc(db, 'users/alice'), profile()));
    await assertSucceeds(
      updateDoc(doc(db, 'users/alice'), {
        displayName: 'Alice Updated',
        updatedAt: serverTimestamp(),
      }),
    );
    await assertFails(
      updateDoc(doc(db, 'users/alice'), { role: 'admin', updatedAt: serverTimestamp() }),
    );
  });

  it('rejects unknown fields on create', async () => {
    await assertFails(
      setDoc(doc(alice(), 'users/alice'), { ...profile(), role: 'admin' }),
    );
  });

  it('keeps worker-owned circleIndex read-only for the client', async () => {
    await assertFails(
      setDoc(doc(alice(), 'users/alice/circleIndex/c1'), { name: 'Family' }),
    );
  });
});

describe('circle read rules', () => {
  beforeEach(async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'circles/c1'), { name: 'Family', ownerUid: 'alice', status: 'active' });
      await setDoc(doc(db, 'circles/c1/members/alice'), { role: 'owner' });
      await setDoc(doc(db, 'circles/c1/places/home'), { name: 'Home', radiusM: 200 });
    });
  });

  it('lets a member read the circle, members and places', async () => {
    const db = alice();
    await assertSucceeds(getDoc(doc(db, 'circles/c1')));
    await assertSucceeds(getDocs(collection(db, 'circles/c1/members')));
    await assertSucceeds(getDoc(doc(db, 'circles/c1/places/home')));
  });

  it('denies a signed-in non-member', async () => {
    const db = bob();
    await assertFails(getDoc(doc(db, 'circles/c1')));
    await assertFails(getDocs(collection(db, 'circles/c1/members')));
    await assertFails(getDoc(doc(db, 'circles/c1/places/home')));
  });

  it('denies anonymous readers', async () => {
    await assertFails(getDoc(doc(anon(), 'circles/c1')));
  });

  it('denies client writes to circle data', async () => {
    await assertFails(
      setDoc(doc(alice(), 'circles/c1/places/work'), { name: 'Work', radiusM: 200 }),
    );
    await assertFails(
      setDoc(doc(alice(), 'circles/c1/members/bob'), { role: 'member' }),
    );
  });
});

describe('realtime database denies everything in P2', () => {
  it('denies authenticated writes and reads', async () => {
    const db = testEnv.authenticatedContext('alice').database();
    await assertFails(set(ref(db, 'live/c1/alice'), { lat: 1, lng: 2 }));
    await assertFails(get(ref(db, 'live/c1/alice')));
  });

  it('denies anonymous writes', async () => {
    const db = testEnv.unauthenticatedContext().database();
    await assertFails(set(ref(db, 'live/c1/alice'), { lat: 1, lng: 2 }));
  });
});

describe('live location rules', () => {
  const payload = {
    lat: -6.2,
    lng: 106.8,
    accuracyM: 20,
    batteryPct: 80,
    motion: 'still',
    updatedAtMs: Date.now(),
    seq: 1,
  };

  const prefs = (overrides = {}) => ({
    liveEnabled: true,
    expiresAtMs: 0,
    updatedAtMs: Date.now(),
    ...overrides,
  });

  async function seedAccess(circleId, uids) {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      for (const uid of uids) {
        await set(ref(ctx.database(), `access/${circleId}/${uid}`), {
          role: 'member',
          joinedAt: Date.now(),
        });
      }
    });
  }

  it('lets a sharing member publish and other members read', async () => {
    const circle = 'p4a';
    await seedAccess(circle, ['alice', 'bob']);
    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();

    await assertSucceeds(set(ref(a, `sharePrefs/${circle}/alice`), prefs()));
    await assertSucceeds(set(ref(a, `live/${circle}/alice`), payload));
    await assertSucceeds(get(ref(b, `live/${circle}/alice`)));
  });

  it('hides live data when sharing is paused', async () => {
    const circle = 'p4b';
    await seedAccess(circle, ['alice', 'bob']);
    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();

    await assertSucceeds(set(ref(a, `sharePrefs/${circle}/alice`), prefs()));
    await assertSucceeds(set(ref(a, `live/${circle}/alice`), payload));
    await assertSucceeds(set(ref(a, `sharePrefs/${circle}/alice`), prefs({ liveEnabled: false })));
    await assertFails(get(ref(b, `live/${circle}/alice`)));
  });

  it('hides live data after the share expires', async () => {
    const circle = 'p4c';
    await seedAccess(circle, ['alice', 'bob']);
    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();

    await assertSucceeds(set(ref(a, `sharePrefs/${circle}/alice`), prefs({ expiresAtMs: 1 })));
    await assertSucceeds(set(ref(a, `live/${circle}/alice`), payload));
    await assertFails(get(ref(b, `live/${circle}/alice`)));
  });

  it('denies non-members and cross-user writes', async () => {
    const circle = 'p4d';
    await seedAccess(circle, ['alice', 'bob']);
    const a = testEnv.authenticatedContext('alice').database();
    const outsider = testEnv.authenticatedContext('mallory').database();

    await assertFails(get(ref(outsider, `live/${circle}/alice`)));
    await assertFails(set(ref(a, `live/${circle}/bob`), payload));
    await assertFails(set(ref(a, `access/${circle}/mallory`), { role: 'member' }));
  });

  it('allows deleting the live node after disabling sharing', async () => {
    const circle = 'p4e';
    await seedAccess(circle, ['alice']);
    const a = testEnv.authenticatedContext('alice').database();

    await assertSucceeds(set(ref(a, `sharePrefs/${circle}/alice`), prefs()));
    await assertSucceeds(set(ref(a, `live/${circle}/alice`), payload));
    await assertSucceeds(set(ref(a, `sharePrefs/${circle}/alice`), prefs({ liveEnabled: false })));
    await assertSucceeds(remove(ref(a, `live/${circle}/alice`)));
  });

  it('controls presence per member', async () => {
    const circle = 'p4f';
    await seedAccess(circle, ['alice', 'bob']);
    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();

    await assertSucceeds(
      set(ref(a, `presence/${circle}/alice`), { connected: true, lastSeenAtMs: Date.now() }),
    );
    await assertSucceeds(get(ref(b, `presence/${circle}/alice`)));
    await assertFails(
      set(ref(a, `presence/${circle}/bob`), { connected: true, lastSeenAtMs: Date.now() }),
    );
  });
});

describe('viewer sessions', () => {
  async function seedAccess(circleId, uids) {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      for (const uid of uids) {
        await set(ref(ctx.database(), `access/${circleId}/${uid}`), {
          role: 'member',
          joinedAt: Date.now(),
        });
      }
    });
  }

  it('lets a member publish a session and peers read it', async () => {
    const circle = 'p5a';
    await seedAccess(circle, ['alice', 'bob']);
    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();
    const session = { startedAtMs: Date.now(), expiresAtMs: Date.now() + 120_000 };

    await assertSucceeds(set(ref(a, `viewerSessions/${circle}/alice`), session));
    await assertSucceeds(get(ref(b, `viewerSessions/${circle}/alice`)));
  });

  it('denies cross-user writes and non-member reads', async () => {
    const circle = 'p5b';
    await seedAccess(circle, ['alice', 'bob']);
    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();
    const outsider = testEnv.authenticatedContext('mallory').database();
    const session = { startedAtMs: Date.now(), expiresAtMs: Date.now() + 120_000 };

    await assertSucceeds(set(ref(a, `viewerSessions/${circle}/alice`), session));
    await assertFails(set(ref(b, `viewerSessions/${circle}/alice`), session));
    await assertFails(get(ref(outsider, `viewerSessions/${circle}/alice`)));
  });
});

describe('geofence events', () => {
  it('lets members read events and denies client writes', async () => {
    const circle = 'p6a';
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.database();
      await set(ref(db, `access/${circle}/alice`), { role: 'member' });
      await set(ref(db, `access/${circle}/bob`), { role: 'member' });
      await set(ref(db, `events/${circle}/e1`), {
        type: 'enter',
        placeName: 'Home',
        actorUid: 'alice',
        createdAtMs: Date.now(),
      });
    });

    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();
    const outsider = testEnv.authenticatedContext('mallory').database();

    await assertSucceeds(get(ref(a, `events/${circle}/e1`)));
    await assertSucceeds(get(ref(b, `events/${circle}/e1`)));
    await assertFails(get(ref(outsider, `events/${circle}/e1`)));
    await assertFails(
      set(ref(a, `events/${circle}/e2`), { type: 'enter', placeName: 'Home' }),
    );
  });
});

describe('SOS and ring rules', () => {
  it('commands are recipient-only and client-write denied', async () => {
    const circle = 'p7a';
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.database();
      await set(ref(db, `access/${circle}/alice`), { role: 'member' });
      await set(ref(db, `access/${circle}/bob`), { role: 'member' });
      await set(ref(db, 'commands/bob/cmd1'), {
        type: 'ring',
        fromUid: 'alice',
        circleId: circle,
        createdAtMs: Date.now(),
        expiresAtMs: Date.now() + 30_000,
        state: 'pending',
      });
    });

    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();
    const outsider = testEnv.authenticatedContext('mallory').database();

    await assertSucceeds(get(ref(b, 'commands/bob/cmd1')));
    await assertFails(get(ref(a, 'commands/bob/cmd1')));
    await assertFails(get(ref(outsider, 'commands/bob/cmd1')));
    await assertFails(
      set(ref(a, 'commands/bob/cmd2'), {
        type: 'ring',
        fromUid: 'alice',
        circleId: circle,
        createdAtMs: Date.now(),
        expiresAtMs: Date.now() + 30_000,
        state: 'pending',
      }),
    );
  });

  it('command acks are writable by the target and readable by the caller', async () => {
    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();
    const outsider = testEnv.authenticatedContext('mallory').database();
    const ack = { fromUid: 'alice', state: 'ringing', atMs: Date.now() };

    await assertSucceeds(set(ref(b, 'commandAcks/bob/cmd1'), ack));
    await assertSucceeds(get(ref(a, 'commandAcks/bob/cmd1')));
    await assertFails(get(ref(outsider, 'commandAcks/bob/cmd1')));
    await assertFails(set(ref(a, 'commandAcks/bob/cmd2'), ack));
  });

  it('sos acks are member-readable and client-write denied', async () => {
    const circle = 'p7c';
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.database();
      await set(ref(db, `access/${circle}/alice`), { role: 'member' });
      await set(ref(db, `access/${circle}/bob`), { role: 'member' });
      await set(ref(db, `sosAcks/${circle}/e1/alice`), { atMs: Date.now(), name: 'Alice' });
    });

    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();
    const outsider = testEnv.authenticatedContext('mallory').database();

    await assertSucceeds(get(ref(a, `sosAcks/${circle}/e1`)));
    await assertSucceeds(get(ref(b, `sosAcks/${circle}/e1`)));
    await assertFails(get(ref(outsider, `sosAcks/${circle}/e1`)));
    await assertFails(
      set(ref(a, `sosAcks/${circle}/e1/bob`), { atMs: Date.now(), name: 'Bob' }),
    );
  });
});

describe('history rules', () => {
  const circle = 'p8a';
  const day = '20261126';
  const sample = { lat: -6.2, lng: 106.8, accuracyM: 10, updatedAtMs: Date.now() };
  const prefs = (overrides = {}) => ({
    liveEnabled: false,
    expiresAtMs: 0,
    updatedAtMs: Date.now(),
    historyRecordEnabled: true,
    historyVisible: true,
    ...overrides,
  });

  async function seed() {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.database();
      await set(ref(db, `access/${circle}/alice`), { role: 'member' });
      await set(ref(db, `access/${circle}/bob`), { role: 'member' });
      await set(ref(db, `access/${circle}/mallory`), { role: 'member' });
      await set(ref(db, `sharePrefs/${circle}/alice`), prefs());
    });
  }

  it('records history and lets members read only when visible', async () => {
    await seed();
    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();

    await assertSucceeds(set(ref(a, `history/${circle}/alice/${day}/s1`), sample));
    await assertSucceeds(get(ref(b, `history/${circle}/alice/${day}`)));
    await assertSucceeds(get(ref(a, `history/${circle}/alice/${day}`)));

    await assertSucceeds(
      set(ref(a, `sharePrefs/${circle}/alice`), prefs({ historyVisible: false })),
    );
    await assertFails(get(ref(b, `history/${circle}/alice/${day}`)));
    await assertSucceeds(get(ref(a, `history/${circle}/alice/${day}`)));
  });

  it('requires recording enabled for writes and allows deletes', async () => {
    await seed();
    const a = testEnv.authenticatedContext('alice').database();
    const b = testEnv.authenticatedContext('bob').database();

    await assertSucceeds(set(ref(a, `history/${circle}/alice/${day}/s1`), sample));
    await assertFails(set(ref(b, `history/${circle}/alice/${day}/s2`), sample));

    await assertSucceeds(
      set(ref(a, `sharePrefs/${circle}/alice`), prefs({ historyRecordEnabled: false })),
    );
    await assertFails(set(ref(a, `history/${circle}/alice/${day}/s3`), sample));
    await assertSucceeds(remove(ref(a, `history/${circle}/alice/${day}`)));
  });
});
