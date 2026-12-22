const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid_01";
const BOB = "bob_uid_02";
const CAROL = "carol_uid_03";
const ROOM_CODE = "AB12CD";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const pastTs = (offsetMs = 2000) => new Date(Date.now() - offsetMs);

function makeProfile(uid, callsign = "Viper01") {
  return {
    userId: uid,
    callsign,
    primaryWeapon: "CARBINE",
    secondaryWeapon: "SHOTGUN",
    accentColor: "AMBER",
    kills: 0,
    deaths: 0,
    wins: 0,
    matchesPlayed: 0,
    xp: 0,
    sensitivity: 1.0,
    autoFire: true,
    aimAssist: true,
    createdAt: pastTs(5000),
    updatedAt: pastTs(2000),
  };
}

function makeRoom(hostUid, members = [hostUid]) {
  return {
    hostUid,
    hostCallsign: "Viper01",
    mapId: "FOUNDRY",
    mode: "TDM",
    status: "WAITING",
    maxPlayers: 4,
    targetKills: 15,
    memberUids: members,
    includeBots: true,
    createdAt: pastTs(5000),
    updatedAt: pastTs(2000),
  };
}

function makePlayer(uid, callsign, team, members) {
  return {
    userId: uid,
    callsign,
    team,
    weaponId: "CARBINE",
    accentColor: team === 0 ? "CYAN" : "AMBER",
    ready: false,
    posX: 300,
    posY: 400,
    aimAngle: 0.0,
    hp: 100,
    alive: true,
    dashing: false,
    kills: 0,
    deaths: 0,
    shotSeq: 0,
    shotDir: 0.0,
    memberUids: members,
    updatedAt: pastTs(1000),
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are blocked from all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE).get());
  await assertFails(db.collection("users").doc(ALICE).set(makeProfile(ALICE)));
  await assertFails(db.collection("rooms").where("status", "==", "WAITING").get());
  await assertFails(db.collection("rooms").doc(ROOM_CODE).set(makeRoom(ALICE)));
});

test("Owner can create, read, and partially update own operator profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE).set(makeProfile(ALICE)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).update({
      primaryWeapon: "DMR",
      kills: 12,
      xp: 450,
      updatedAt: pastTs(500),
    })
  );

  // Reject cross-user access & immutable createdAt tampering & ghost field
  await assertFails(bobDb.collection("users").doc(ALICE).get());
  await assertFails(bobDb.collection("users").doc(ALICE).update({ kills: 999, updatedAt: pastTs(500) }));
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      createdAt: pastTs(100),
      updatedAt: pastTs(100),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      isAdmin: true,
      updatedAt: pastTs(100),
    })
  );
  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      kills: 2,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Match history is strictly owner-isolated and immutable", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const matchRef = aliceDb.collection("users").doc(ALICE).collection("matches").doc("m1");

  await assertSucceeds(
    matchRef.set({
      userId: ALICE,
      mapId: "OUTPOST",
      mode: "FFA",
      matchType: "SOLO_BOTS",
      kills: 10,
      deaths: 3,
      damageDealt: 1240,
      victory: true,
      xpEarned: 320,
      weaponUsed: "SMG",
      createdAt: pastTs(1000),
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE).collection("matches").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("matches").get());
  await assertFails(matchRef.update({ kills: 99 }));
});

test("Multiplayer room create, browse, join, start, finish, and lock lifecycle", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL).firestore();

  // Create room with player doc in batch
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("rooms").doc(ROOM_CODE), makeRoom(ALICE));
  batch.set(
    aliceDb.collection("rooms").doc(ROOM_CODE).collection("players").doc(ALICE),
    makePlayer(ALICE, "Viper01", 0, [ALICE])
  );
  await assertSucceeds(batch.commit());

  // Filtered lobby query succeeds; unfiltered query fails
  await assertSucceeds(bobDb.collection("rooms").where("status", "==", "WAITING").get());
  await assertFails(bobDb.collection("rooms").get());

  // Invalid room code rejected
  await assertFails(aliceDb.collection("rooms").doc("bad").set(makeRoom(ALICE)));

  // Bob joins atomically: updates room memberUids, creates own player doc, syncs Alice's memberUids
  const joinBatch = bobDb.batch();
  joinBatch.update(bobDb.collection("rooms").doc(ROOM_CODE), {
    memberUids: [ALICE, BOB],
    updatedAt: pastTs(500),
  });
  joinBatch.set(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("players").doc(BOB),
    makePlayer(BOB, "Ghost02", 1, [ALICE, BOB])
  );
  joinBatch.update(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("players").doc(ALICE),
    {
      memberUids: [ALICE, BOB],
      updatedAt: pastTs(500),
    }
  );
  await assertSucceeds(joinBatch.commit());

  // Members can list players using array-contains filter; non-member Carol cannot
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("players").where("memberUids", "array-contains", BOB).get()
  );
  await assertFails(
    carolDb.collection("rooms").doc(ROOM_CODE).collection("players").where("memberUids", "array-contains", ALICE).get()
  );

  // Non-host Bob cannot start the room
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).update({ status: "PLAYING", updatedAt: pastTs(400) })
  );

  // Host Alice starts match
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({ status: "PLAYING", updatedAt: pastTs(400) })
  );

  // Hit event: Alice hits Bob; Carol cannot forge hit
  const hitPayload = {
    attackerUid: ALICE,
    attackerCallsign: "Viper01",
    targetUid: BOB,
    damage: 24,
    weaponId: "CARBINE",
    memberUids: [ALICE, BOB],
    createdAt: pastTs(300),
  };
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).collection("hits").doc("hit1").set(hitPayload)
  );
  await assertFails(
    carolDb.collection("rooms").doc(ROOM_CODE).collection("hits").doc("hit2").set({
      ...hitPayload,
      attackerUid: CAROL,
    })
  );
  // Bob reads and deletes ack'd hit
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("hits").where("memberUids", "array-contains", BOB).get()
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("hits").doc("hit1").delete()
  );

  // Member finishes match -> terminal lock prevents further updates
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      status: "FINISHED",
      winnerCallsign: "Viper01",
      updatedAt: pastTs(200),
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      status: "WAITING",
      updatedAt: pastTs(100),
    })
  );
});
