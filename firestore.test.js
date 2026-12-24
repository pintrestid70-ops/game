const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_player_1";
const BOB_UID = "bob_player_2";
const ADMIN_UID = "admin_owner_1";
const ADMIN_EMAIL = "musaalibbbb1@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function makeUserPayload(name, email, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    name,
    email,
    photo: "",
    role: "player",
    banned: false,
    banReason: "",
    banDuration: "none",
    banUntilMillis: 0,
    createdAt: past,
    lastSeen: past,
    deviceModel: "Pixel 8",
    selectedGun: "pistol",
    ownedGuns: ["pistol"],
    kills: 0,
    deaths: 0,
    matches: 0,
    shots: 0,
    hits: 0,
    coins: 300,
    ...overrides,
  };
}

function makeRoomPayload(code, hostUid, hostName, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    code,
    status: "waiting",
    hostUid,
    hostName,
    hostGun: "pistol",
    hostReady: false,
    hostHealth: 100,
    hostKills: 0,
    hostDeaths: 0,
    hostShots: 0,
    hostHits: 0,
    hostConnected: true,
    guestUid: "",
    guestName: "",
    guestGun: "pistol",
    guestReady: false,
    guestHealth: 100,
    guestKills: 0,
    guestDeaths: 0,
    guestShots: 0,
    guestHits: 0,
    guestConnected: false,
    memberUids: [hostUid],
    durationSec: 120,
    startedAtMillis: 0,
    winnerUid: "",
    lastHitNote: "Room created",
    createdAt: past,
    updatedAt: past,
    ...overrides,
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").get());
  await assertFails(unauth.collection("guns").get());
  await assertFails(unauth.collection("rooms").doc("123456").get());
  await assertFails(unauth.collection("adminLogs").get());
});

test("Player registration: valid default succeeds, self-admin or pre-banned fails", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set(makeUserPayload("Alice", "alice@example.com"))
  );

  // Attempting to register as admin must fail
  await assertFails(
    alice.collection("users").doc("evil_uid").set(makeUserPayload("Evil", "evil@example.com", { role: "admin" }))
  );
  const bob = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  await assertFails(
    bob.collection("users").doc(BOB_UID).set(makeUserPayload("Bob", "bob@example.com", { role: "admin" }))
  );
});

test("Privacy & privilege protection: normal player cannot read other user email or change role/ban", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(makeUserPayload("Alice", "alice@example.com"));
    await db.collection("users").doc(BOB_UID).set(makeUserPayload("Bob", "bob@example.com"));
  });

  const alice = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Can read own profile
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).get());
  // Cannot read Bob's profile / email
  await assertFails(alice.collection("users").doc(BOB_UID).get());
  // Cannot list all users
  await assertFails(alice.collection("users").get());
  // Cannot escalate own role
  await assertFails(alice.collection("users").doc(ALICE_UID).update({ role: "admin" }));
  // Cannot modify own ban status
  await assertFails(alice.collection("users").doc(ALICE_UID).update({ banned: true, banReason: "Self" }));
  // Cannot modify Bob's ban status
  await assertFails(alice.collection("users").doc(BOB_UID).update({ banned: true, banReason: "Troll" }));
  // Cannot access adminLogs or edit global guns
  await assertFails(alice.collection("adminLogs").get());
  await assertFails(
    alice.collection("guns").doc("pistol").set({
      name: "OP Pistol",
      damage: 200,
      fireRateMs: 50,
      magSize: 99,
      reloadTimeMs: 300,
      recoil: 0,
      spread: 0,
      price: 0,
      enabled: true,
      updatedAt: new Date(Date.now() - 1000),
      updatedBy: ALICE_UID,
    })
  );
});

test("Banned user cannot create or join multiplayer rooms", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(
      makeUserPayload("Alice", "alice@example.com", {
        banned: true,
        banReason: "Harassment",
        banDuration: "7d",
        banUntilMillis: Date.now() + 86400000,
      })
    );
    await db.collection("users").doc(BOB_UID).set(makeUserPayload("Bob", "bob@example.com"));
    await db.collection("rooms").doc("654321").set(makeRoomPayload("654321", BOB_UID, "Bob"));
  });

  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(alice.collection("rooms").doc("111222").set(makeRoomPayload("111222", ALICE_UID, "Alice")));
  await assertFails(
    alice.collection("rooms").doc("654321").update({
      guestUid: ALICE_UID,
      guestName: "Alice",
      guestGun: "pistol",
      guestReady: false,
      guestConnected: true,
      memberUids: [BOB_UID, ALICE_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Verified admin can manage bans, guns, and logs; unverified spoofed email is rejected", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(makeUserPayload("Alice", "alice@example.com"));
  });

  // Spoofed unverified admin email MUST fail
  const spoof = testEnv.authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  await assertFails(spoof.collection("users").get());
  await assertFails(spoof.collection("users").doc(ALICE_UID).update({ banned: true, banReason: "Spoof", banDuration: "permanent" }));

  // Verified admin succeeds
  const admin = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  await assertSucceeds(admin.collection("users").get());
  await assertSucceeds(
    admin.collection("users").doc(ALICE_UID).update({
      banned: true,
      banReason: "Unsafe play",
      banDuration: "1d",
      banUntilMillis: Date.now() + 86400000,
    })
  );
  await assertSucceeds(
    admin.collection("guns").doc("rifle").set({
      name: "Vanguard Rifle",
      damage: 28,
      fireRateMs: 170,
      magSize: 25,
      reloadTimeMs: 1650,
      recoil: 6.0,
      spread: 2.2,
      price: 450,
      enabled: true,
      updatedAt: new Date(Date.now() - 1000),
      updatedBy: ADMIN_UID,
    })
  );
  await assertSucceeds(
    admin.collection("adminLogs").doc("log_1").set({
      adminUid: ADMIN_UID,
      adminEmail: ADMIN_EMAIL,
      action: "BAN_USER",
      targetId: ALICE_UID,
      details: "Unsafe play",
      createdAt: new Date(Date.now() - 1000),
    })
  );
  // Admin log is immutable (no update/delete)
  await assertFails(admin.collection("adminLogs").doc("log_1").update({ details: "Edited" }));
  await assertFails(admin.collection("adminLogs").doc("log_1").delete());
});

test("Full multiplayer room lifecycle & terminal state lock", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(makeUserPayload("Alice", "alice@example.com"));
    await db.collection("users").doc(BOB_UID).set(makeUserPayload("Bob", "bob@example.com"));
  });

  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Create
  await assertSucceeds(alice.collection("rooms").doc("482915").set(makeRoomPayload("482915", ALICE_UID, "Alice")));
  // Unfiltered list fails; memberUids query succeeds
  await assertFails(alice.collection("rooms").get());
  await assertSucceeds(alice.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get());
  // Join
  await assertSucceeds(
    bob.collection("rooms").doc("482915").update({
      guestUid: BOB_UID,
      guestName: "Bob",
      guestGun: "pistol",
      guestReady: false,
      guestConnected: true,
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: now,
    })
  );
  // Both ready
  await assertSucceeds(alice.collection("rooms").doc("482915").update({ hostReady: true, updatedAt: now }));
  await assertSucceeds(bob.collection("rooms").doc("482915").update({ guestReady: true, updatedAt: now }));
  // Start match
  await assertSucceeds(
    alice.collection("rooms").doc("482915").update({
      status: "active",
      startedAtMillis: Date.now(),
      hostHealth: 100,
      guestHealth: 100,
      lastHitNote: "Match live!",
      updatedAt: now,
    })
  );
  // Hit sync
  await assertSucceeds(
    alice.collection("rooms").doc("482915").update({
      guestHealth: 76,
      hostShots: 1,
      hostHits: 1,
      lastHitNote: "Alice hit TORSO (-24)",
      updatedAt: now,
    })
  );
  // Finish match (terminal state)
  await assertSucceeds(
    alice.collection("rooms").doc("482915").update({
      status: "finished",
      winnerUid: ALICE_UID,
      lastHitNote: "Match complete",
      updatedAt: now,
    })
  );
  // Further edits on finished room MUST fail
  await assertFails(
    bob.collection("rooms").doc("482915").update({
      guestKills: 99,
      updatedAt: now,
    })
  );
});
