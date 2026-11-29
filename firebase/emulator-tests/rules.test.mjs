import { after, before, describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import { doc, getDoc, setDoc } from 'firebase/firestore';
import { get, ref, set } from 'firebase/database';

const PROJECT_ID =
  process.env.RULES_TEST_PROJECT_ID ??
  process.env.GCLOUD_PROJECT ??
  'demo-looks';

function endpoint(name, fallback) {
  const value = process.env[name] ?? fallback;
  const [host, port] = value.split(':');
  return { host, port: Number(port) };
}

let testEnv;
let databaseUrl;

const databaseEndpoint = endpoint(
  'FIREBASE_DATABASE_EMULATOR_HOST',
  '127.0.0.1:9000',
);
databaseUrl = `http://${databaseEndpoint.host}:${databaseEndpoint.port}?ns=${PROJECT_ID}-default-rtdb`;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: endpoint('FIRESTORE_EMULATOR_HOST', '127.0.0.1:8080'),
    database: endpoint('FIREBASE_DATABASE_EMULATOR_HOST', '127.0.0.1:9000'),
  });

  await testEnv.clearFirestore();
  await testEnv.clearDatabase();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const firestore = context.firestore();
    await setDoc(doc(firestore, 'circles/c1'), {
      name: 'Family',
      ownerUid: 'alice',
      memberUids: ['alice', 'bob'],
      memberCount: 2,
      createdAt: new Date(),
    });
    await setDoc(doc(firestore, 'circles/c1/members/alice'), {
      uid: 'alice',
      displayName: 'Alice',
      role: 'owner',
      shareLocation: true,
      shareHistory: true,
      liveWatchAllowed: true,
    });
    await setDoc(doc(firestore, 'circles/c1/members/bob'), {
      uid: 'bob',
      displayName: 'Bob',
      role: 'member',
      shareLocation: true,
      shareHistory: true,
      liveWatchAllowed: true,
    });

    const database = context.database(databaseUrl);
    await set(ref(database, 'acl/c1/alice'), true);
    await set(ref(database, 'acl/c1/bob'), true);
  });
});

after(async () => {
  await testEnv.cleanup();
});

const alice = () => testEnv.authenticatedContext('alice');
const bob = () => testEnv.authenticatedContext('bob');
const mallory = () => testEnv.authenticatedContext('mallory');

describe('Firestore rules', () => {
  it('allows a user to create their own profile and rejects another user', async () => {
    await assertSucceeds(
      setDoc(doc(alice().firestore(), 'users/alice'), {
        uid: 'alice',
        displayName: 'Alice',
      }),
    );
    await assertFails(
      setDoc(doc(alice().firestore(), 'users/bob'), {
        uid: 'bob',
        displayName: 'Bob',
      }),
    );
  });

  it('allows members to read a circle and denies outsiders', async () => {
    await assertSucceeds(getDoc(doc(bob().firestore(), 'circles/c1')));
    await assertFails(getDoc(doc(mallory().firestore(), 'circles/c1')));
  });

  it('keeps circle creation Worker-only', async () => {
    await assertFails(
      setDoc(doc(alice().firestore(), 'circles/c2'), {
        name: 'Other',
        ownerUid: 'alice',
        memberUids: ['alice'],
        memberCount: 1,
        createdAt: new Date(),
      }),
    );
  });

  it('lets a member write only their own history point', async () => {
    await assertSucceeds(
      setDoc(doc(bob().firestore(), 'circles/c1/historyPoints/p1'), {
        uid: 'bob',
        lat: 1.23,
        lng: 4.56,
        ts: new Date(),
      }),
    );
    await assertFails(
      setDoc(doc(bob().firestore(), 'circles/c1/historyPoints/p2'), {
        uid: 'alice',
        lat: 1.23,
        lng: 4.56,
        ts: new Date(),
      }),
    );
    await assertSucceeds(
      setDoc(doc(bob().firestore(), 'circles/c1/historyPoints/p1'), {
        uid: 'bob',
        lat: 1.24,
        lng: 4.57,
        ts: new Date(),
      }),
    );
    await assertFails(
      setDoc(doc(alice().firestore(), 'circles/c1/historyPoints/p1'), {
        uid: 'alice',
        lat: 1.24,
        lng: 4.57,
        ts: new Date(),
      }),
    );
  });

  it('lets members manage valid places and rejects outsiders or bad radii', async () => {
    const place = {
      name: 'Home',
      lat: 53.3498,
      lng: -6.2603,
      radiusM: 150,
      notifyEnter: true,
      notifyExit: true,
      memberUids: ['alice'],
      createdBy: 'alice',
      createdAt: new Date(),
    };
    await assertSucceeds(
      setDoc(doc(alice().firestore(), 'circles/c1/places/home'), place),
    );
    await assertFails(
      setDoc(doc(mallory().firestore(), 'circles/c1/places/mallory'), place),
    );
    await assertFails(
      setDoc(doc(alice().firestore(), 'circles/c1/places/bad'), {
        ...place,
        radiusM: 50,
      }),
    );
    await assertSucceeds(
      setDoc(doc(bob().firestore(), 'circles/c1/places/home'), {
        ...place,
        name: 'Home base',
        memberUids: ['alice', 'bob'],
      }),
    );
    await assertFails(
      setDoc(doc(bob().firestore(), 'circles/c1/places/home'), {
        ...place,
        createdBy: 'bob',
      }),
    );
  });

  it('denies direct access to invites', async () => {
    await assertFails(getDoc(doc(alice().firestore(), 'invites/123456')));
    await assertFails(
      setDoc(doc(alice().firestore(), 'invites/123456'), {
        circleId: 'c1',
      }),
    );
  });
});

describe('Realtime Database rules', () => {
  it('allows members to read live state and denies outsiders', async () => {
    await assertSucceeds(get(ref(alice().database(databaseUrl), 'live/c1/alice')));
    await assertFails(get(ref(mallory().database(databaseUrl), 'live/c1/alice')));
  });

  it('allows a member to write only their own live state', async () => {
    await assertSucceeds(
      set(ref(alice().database(databaseUrl), 'live/c1/alice/state'), {
        lat: 1.23,
        lng: 4.56,
        ts: Date.now(),
      }),
    );
    await assertFails(
      set(ref(alice().database(databaseUrl), 'live/c1/bob/state'), {
        lat: 1.23,
        lng: 4.56,
        ts: Date.now(),
      }),
    );
  });

  it('denies client writes to the ACL mirror', async () => {
    await assertFails(set(ref(alice().database(databaseUrl), 'acl/c1/alice'), true));
  });

  it('accepts a valid geofence event and rejects an unknown event type', async () => {
    await assertSucceeds(
      set(ref(alice().database(databaseUrl), 'events/c1/e1'), {
        type: 'geofence_enter',
        actorUid: 'alice',
        ts: Date.now(),
      }),
    );
    await assertFails(
      set(ref(alice().database(databaseUrl), 'events/c1/e2'), {
        type: 'sos',
        actorUid: 'alice',
        ts: Date.now(),
      }),
    );
  });

  it('allows a circle member to ring another member and denies outsiders', async () => {
    await assertSucceeds(
      set(ref(alice().database(databaseUrl), 'commands/bob/cmd1'), {
        type: 'ring',
        fromUid: 'alice',
        cid: 'c1',
        ts: Date.now(),
      }),
    );
    await assertFails(
      set(ref(mallory().database(databaseUrl), 'commands/bob/cmd2'), {
        type: 'ring',
        fromUid: 'mallory',
        cid: 'c1',
        ts: Date.now(),
      }),
    );
  });
});
