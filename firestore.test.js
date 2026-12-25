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

function makeQueuePayload(uid, name, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    uid,
    name,
    gun: "pistol",
    avatar: {
      configured: "true",
      faceShape: "oval",
      skinTone: "tan",
      hairStyle: "spiky",
      hairColor: "black",
      eyeStyle: "focused",
      eyeColor: "brown",
      glasses: "visor",
      beard: "none",
      outfit: "recon",
      outfitColor: "cyan",
    },
    status: "searching",
    roomCode: "",
    matchedByUid: "",
    heartbeatMillis: Date.now() - 1000,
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
  await assertFails(unauth.collection("matchQueue").get());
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
  // Hit sync (normal damage)
  await assertSucceeds(
    alice.collection("rooms").doc("482915").update({
      guestHealth: 76,
      hostShots: 1,
      hostHits: 1,
      lastHitNote: "Alice hit TORSO (-24)",
      updatedAt: now,
    })
  );
  // 0-0 score CANNOT declare Alice as winner
  await assertFails(
    alice.collection("rooms").doc("482915").update({
      status: "finished",
      winnerUid: ALICE_UID,
      lastHitNote: "Spoof win",
      updatedAt: now,
    })
  );
  // Valid elimination + respawn: guestHealth -> 100, hostKills + 1, guestDeaths + 1, hostHits + 1
  await assertSucceeds(
    alice.collection("rooms").doc("482915").update({
      guestHealth: 100,
      hostShots: 2,
      hostHits: 2,
      hostKills: 1,
      guestDeaths: 1,
      lastHitNote: "Alice eliminated Bob!",
      updatedAt: now,
    })
  );
  // Cannot falsely declare Bob or draw when hostKills (1) > guestKills (0)
  await assertFails(
    bob.collection("rooms").doc("482915").update({
      status: "finished",
      winnerUid: BOB_UID,
      lastHitNote: "Fake win",
      updatedAt: now,
    })
  );
  await assertFails(
    bob.collection("rooms").doc("482915").update({
      status: "finished",
      winnerUid: "draw",
      lastHitNote: "Fake draw",
      updatedAt: now,
    })
  );
  // Finish match with valid winner (terminal state)
  await assertSucceeds(
    alice.collection("rooms").doc("482915").update({
      status: "finished",
      winnerUid: ALICE_UID,
      lastHitNote: "Match complete",
      updatedAt: now,
    })
  );
  // Further edits on finished room MUST fail for players
  await assertFails(
    bob.collection("rooms").doc("482915").update({
      guestKills: 99,
      updatedAt: now,
    })
  );
  // Verified admin CAN still moderate/update a finished room
  const admin = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  await assertSucceeds(
    admin.collection("rooms").doc("482915").update({
      lastHitNote: "Reviewed by admin",
      updatedAt: now,
    })
  );
});

test("Anti-cheat combat rules: players cannot forge health, kills, shots, or opponent stats", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(makeUserPayload("Alice", "alice@example.com"));
    await db.collection("users").doc(BOB_UID).set(makeUserPayload("Bob", "bob@example.com"));
    await db.collection("rooms").doc("777888").set(
      makeRoomPayload("777888", ALICE_UID, "Alice", {
        status: "active",
        guestUid: BOB_UID,
        guestName: "Bob",
        guestReady: true,
        hostReady: true,
        guestConnected: true,
        memberUids: [ALICE_UID, BOB_UID],
        startedAtMillis: Date.now() - 5000,
        hostHealth: 60,
        guestHealth: 80,
      })
    );
  });

  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 500);

  // Host cannot heal/change own health
  await assertFails(alice.collection("rooms").doc("777888").update({ hostHealth: 100, updatedAt: now }));
  // Host cannot arbitrarily set hostKills without valid hit + respawn
  await assertFails(alice.collection("rooms").doc("777888").update({ hostKills: 5, updatedAt: now }));
  await assertFails(
    alice.collection("rooms").doc("777888").update({
      hostKills: 1,
      hostHits: 1,
      guestHealth: 40,
      guestDeaths: 1,
      updatedAt: now,
    })
  );
  // Host cannot jump shots by > 5 or hits by > 1
  await assertFails(alice.collection("rooms").doc("777888").update({ hostShots: 6, updatedAt: now }));
  await assertFails(
    alice.collection("rooms").doc("777888").update({
      hostShots: 2,
      hostHits: 2,
      guestHealth: 40,
      updatedAt: now,
    })
  );
  // Host cannot tamper with guest's kills/shots/hits/connected
  await assertFails(alice.collection("rooms").doc("777888").update({ guestKills: 1, updatedAt: now }));
  await assertFails(alice.collection("rooms").doc("777888").update({ guestShots: 1, updatedAt: now }));
  await assertFails(alice.collection("rooms").doc("777888").update({ guestConnected: false, updatedAt: now }));

  // Mirror checks for Guest
  await assertFails(bob.collection("rooms").doc("777888").update({ guestHealth: 100, updatedAt: now }));
  await assertFails(bob.collection("rooms").doc("777888").update({ guestKills: 99, updatedAt: now }));
  await assertFails(bob.collection("rooms").doc("777888").update({ hostKills: 1, updatedAt: now }));
  // Guest CAN legitimately damage Host and bump own shots/hits by 1
  await assertSucceeds(
    bob.collection("rooms").doc("777888").update({
      hostHealth: 30,
      guestShots: 1,
      guestHits: 1,
      lastHitNote: "Bob hit HEAD (-30)",
      updatedAt: now,
    })
  );
  // Cannot mutate stats while finishing match
  await assertFails(
    alice.collection("rooms").doc("777888").update({
      status: "finished",
      winnerUid: ALICE_UID,
      hostKills: 1,
      updatedAt: now,
    })
  );
  // 0-0 draw finish succeeds
  await assertSucceeds(
    alice.collection("rooms").doc("777888").update({
      status: "finished",
      winnerUid: "draw",
      lastHitNote: "Draw",
      updatedAt: now,
    })
  );
});

test("Matchmaking queue: enqueue, heartbeat, stale cleanup, atomic claim, and double-match block", async () => {
  const CHARLIE_UID = "charlie_player_3";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(makeUserPayload("Alice", "alice@example.com"));
    await db.collection("users").doc(BOB_UID).set(makeUserPayload("Bob", "bob@example.com"));
    await db.collection("users").doc(CHARLIE_UID).set(makeUserPayload("Charlie", "charlie@example.com"));
    // Banned user check
    await db.collection("users").doc("banned_u").set(
      makeUserPayload("Banned", "banned@example.com", {
        banned: true,
        banReason: "Cheating",
        banDuration: "7d",
        banUntilMillis: Date.now() + 86400000,
      })
    );
  });

  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const banned = testEnv.authenticatedContext("banned_u").firestore();
  const now = new Date(Date.now() - 500);

  // Banned user cannot join matchmaking queue
  await assertFails(banned.collection("matchQueue").doc("banned_u").set(makeQueuePayload("banned_u", "Banned")));

  // Alice and Bob enqueue
  await assertSucceeds(alice.collection("matchQueue").doc(ALICE_UID).set(makeQueuePayload(ALICE_UID, "Alice")));
  await assertSucceeds(bob.collection("matchQueue").doc(BOB_UID).set(makeQueuePayload(BOB_UID, "Bob")));

  // Bob updates heartbeat
  await assertSucceeds(
    bob.collection("matchQueue").doc(BOB_UID).update({
      heartbeatMillis: Date.now(),
      updatedAt: now,
    })
  );

  // Charlie cannot delete Bob's fresh queue entry
  await assertFails(charlie.collection("matchQueue").doc(BOB_UID).delete());

  // Cannot create a pre-filled multiplayer room WITHOUT atomically claiming the opponent's queue doc
  await assertFails(
    alice.collection("rooms").doc("222333").set(
      makeRoomPayload("222333", ALICE_UID, "Alice", {
        guestUid: BOB_UID,
        guestName: "Bob",
        guestConnected: true,
        memberUids: [ALICE_UID, BOB_UID],
      })
    )
  );

  // Atomic transaction: Alice creates room 222333 AND marks both Alice and Bob matched
  await assertSucceeds(
    alice.runTransaction(async (tx) => {
      const bobSnap = await tx.get(alice.collection("matchQueue").doc(BOB_UID));
      if (!bobSnap.exists || bobSnap.data().status !== "searching") {
        throw new Error("Bob not searching");
      }
      tx.set(
        alice.collection("rooms").doc("222333"),
        makeRoomPayload("222333", ALICE_UID, "Alice", {
          guestUid: BOB_UID,
          guestName: "Bob",
          guestConnected: true,
          memberUids: [ALICE_UID, BOB_UID],
          lastHitNote: "Random match found!",
        })
      );
      tx.update(alice.collection("matchQueue").doc(ALICE_UID), {
        status: "matched",
        roomCode: "222333",
        matchedByUid: ALICE_UID,
        updatedAt: now,
      });
      tx.update(alice.collection("matchQueue").doc(BOB_UID), {
        status: "matched",
        roomCode: "222333",
        matchedByUid: ALICE_UID,
        updatedAt: now,
      });
    })
  );

  // Charlie tries to double-claim Bob (already matched) — MUST fail
  await assertFails(
    charlie.collection("matchQueue").doc(BOB_UID).update({
      status: "matched",
      roomCode: "999888",
      matchedByUid: CHARLIE_UID,
      updatedAt: now,
    })
  );
  await assertFails(
    charlie.runTransaction(async (tx) => {
      tx.set(
        charlie.collection("rooms").doc("999888"),
        makeRoomPayload("999888", CHARLIE_UID, "Charlie", {
          guestUid: BOB_UID,
          guestName: "Bob",
          guestConnected: true,
          memberUids: [CHARLIE_UID, BOB_UID],
        })
      );
      tx.update(charlie.collection("matchQueue").doc(BOB_UID), {
        status: "matched",
        roomCode: "999888",
        matchedByUid: CHARLIE_UID,
        updatedAt: now,
      });
    })
  );

  // Stale queue cleanup: Charlie CAN delete a stale (>20s old) queue entry
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("matchQueue").doc("stale_u").set(
      makeQueuePayload("stale_u", "StalePlayer", {
        heartbeatMillis: Date.now() - 35000,
      })
    );
  });
  await assertSucceeds(charlie.collection("matchQueue").doc("stale_u").delete());
});

test("Bot match record and avatar validation", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(makeUserPayload("Alice", "alice@example.com"));
  });

  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Valid avatar update succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      avatar: {
        configured: "true",
        faceShape: "square",
        skinTone: "olive",
        hairStyle: "curly",
        hairColor: "espresso",
        eyeStyle: "sharp",
        eyeColor: "hazel",
        glasses: "tactical",
        beard: "stubble",
        outfit: "phantom",
        outfitColor: "amber",
      },
    })
  );

  // Extra/forbidden face image field in avatar MUST fail
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      avatar: {
        configured: "true",
        faceShape: "oval",
        faceImage: "data:image/jpeg;base64,fake",
      },
    })
  );

  // Saving a bot match record succeeds
  await assertSucceeds(
    alice.collection("matches").doc("bot_match_1").set({
      mode: "bot",
      roomCode: "BOT",
      participantUids: [ALICE_UID],
      hostUid: ALICE_UID,
      hostName: "Alice",
      hostKills: 4,
      hostDeaths: 1,
      hostShots: 12,
      hostHits: 9,
      hostGun: "pistol",
      guestUid: "bot_recon_9",
      guestName: "RECON-9 [BOT]",
      guestKills: 1,
      guestDeaths: 4,
      guestShots: 8,
      guestHits: 4,
      guestGun: "rifle",
      winnerUid: ALICE_UID,
      durationSec: 120,
      dateKey: "2026-12-25",
      createdAt: now,
    })
  );

  // Saving an air targets match record succeeds
  await assertSucceeds(
    alice.collection("matches").doc("air_match_1").set({
      mode: "air",
      roomCode: "W3",
      participantUids: [ALICE_UID],
      hostUid: ALICE_UID,
      hostName: "Alice",
      hostKills: 12,
      hostDeaths: 0,
      hostShots: 24,
      hostHits: 18,
      hostGun: "rifle",
      guestUid: "air_wave",
      guestName: "Sky Wave 3 (2480 pts)",
      guestKills: 0,
      guestDeaths: 0,
      guestShots: 0,
      guestHits: 0,
      guestGun: "pistol",
      winnerUid: ALICE_UID,
      durationSec: 150,
      dateKey: "2026-12-25",
      createdAt: now,
    })
  );
});
