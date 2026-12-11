const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_driver_1";
const BOB_UID = "bob_driver_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: denied access across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("lobbies").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("custom_missions").where("published", "==", true).get());
});

test("UserProfile: owner create/update succeeds; cross-user & shadow fields denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Rousan",
      cash: 25000,
      xp: 100,
      missionsCompleted: 0,
      outfitColor: "sunset_gold",
      favoriteVehicle: "supercar",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update of mutable fields succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      cash: 32500,
      missionsCompleted: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ cash: 0 }));

  // Ghost field & future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      cash: 40000,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("MultiplayerLobby, Players, VoicePackets, and Messages: lifecycle & query parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  // Alice creates a public lobby
  await assertSucceeds(
    aliceDb.collection("lobbies").doc("lobby_main").set({
      hostId: ALICE_UID,
      name: "Los Santosh Free Roam",
      visibility: "public",
      weather: "sunset",
      maxPlayers: 12,
      memberUids: [ALICE_UID],
      activePlayersCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered query succeeds; unfiltered query fails
  await assertSucceeds(bobDb.collection("lobbies").where("visibility", "==", "public").get());
  await assertFails(bobDb.collection("lobbies").get());

  // Bob joins public lobby
  await assertSucceeds(
    bobDb.collection("lobbies").doc("lobby_main").update({
      memberUids: [ALICE_UID, BOB_UID],
      activePlayersCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot rename Alice's lobby
  await assertFails(
    bobDb.collection("lobbies").doc("lobby_main").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob syncs his live 3D player state
  await assertSucceeds(
    bobDb.collection("lobbies").doc("lobby_main").collection("players").doc(BOB_UID).set({
      userId: BOB_UID,
      lobbyId: "lobby_main",
      lobbyVisibility: "public",
      displayName: "Bob",
      x: 12.5,
      y: 0.0,
      z: -44.0,
      yaw: 90.0,
      speed: 78.5,
      inVehicle: true,
      vehicleType: "supercar",
      vehicleColor: "gold",
      wantedStars: 2,
      talking: true,
      voiceLevel: 0.65,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice cannot spoof Bob's player state
  await assertFails(
    aliceDb.collection("lobbies").doc("lobby_main").collection("players").doc(BOB_UID).update({
      x: 0.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice queries players in lobby with aligned filters
  await assertSucceeds(
    aliceDb.collection("lobbies").doc("lobby_main").collection("players")
      .where("lobbyId", "==", "lobby_main")
      .where("lobbyVisibility", "==", "public")
      .get()
  );

  // Bob sends a voice packet and radio chat message
  await assertSucceeds(
    bobDb.collection("lobbies").doc("lobby_main").collection("voice_packets").doc("vp_1").set({
      senderId: BOB_UID,
      senderName: "Bob",
      lobbyId: "lobby_main",
      lobbyVisibility: "public",
      audioBase64: "f39/f39/f39/",
      sampleRate: 8000,
      durationMs: 400,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    bobDb.collection("lobbies").doc("lobby_main").collection("messages").doc("msg_1").set({
      senderId: BOB_UID,
      senderName: "Bob",
      lobbyId: "lobby_main",
      lobbyVisibility: "public",
      text: "Meet at Maze Tower!",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Alice reads voice packets & chat messages using aligned query
  await assertSucceeds(
    aliceDb.collection("lobbies").doc("lobby_main").collection("voice_packets")
      .where("lobbyId", "==", "lobby_main")
      .where("lobbyVisibility", "==", "public")
      .get()
  );
  await assertSucceeds(
    aliceDb.collection("lobbies").doc("lobby_main").collection("messages")
      .where("lobbyId", "==", "lobby_main")
      .where("lobbyVisibility", "==", "public")
      .get()
  );
});

test("CustomMission: creation, community discovery, play increment, and creator protection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("custom_missions").doc("mission_1").set({
      creatorId: ALICE_UID,
      creatorName: "Rousan Habib",
      title: "Vinewood Sunset Sprint",
      description: "Blast up to the Santosh Hills sign before time runs out!",
      missionType: "race",
      district: "Vinewood Hills",
      rewardCash: 15000,
      timeLimitSec: 90,
      targetX: 0.0,
      targetZ: -260.0,
      published: true,
      playsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob lists published missions
  await assertSucceeds(
    bobDb.collection("custom_missions").where("published", "==", true).get()
  );
  await assertFails(bobDb.collection("custom_missions").get());

  // Bob can increment playsCount by +1
  await assertSucceeds(
    bobDb.collection("custom_missions").doc("mission_1").update({
      playsCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot edit Alice's mission title or delete it
  await assertFails(
    bobDb.collection("custom_missions").doc("mission_1").update({
      title: "Stolen Mission",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("custom_missions").doc("mission_1").delete());

  // Alice can delete her own mission
  await assertSucceeds(aliceDb.collection("custom_missions").doc("mission_1").delete());
});
