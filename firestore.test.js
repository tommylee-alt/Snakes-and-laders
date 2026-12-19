const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";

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

test("Unauthenticated user cannot read or write any protected collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("leaderboards").where("seasonId", "==", "season_1").get());
  await assertFails(unauthDb.collection("matches").where("publicRoom", "==", true).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      publicPlayerId: "SNL-AB12CD34",
      username: "Hacker",
      experiencePoints: 0,
      playerLevel: 1,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile: owner create/update works; cross-user read, publicPlayerId change, and XP inflation fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      publicPlayerId: "SNL-ALICE123",
      username: "Alice",
      email: "alice@example.com",
      avatarId: "avatar_dragon",
      titleId: "title_rookie",
      experiencePoints: 100,
      playerLevel: 2,
      totalGames: 1,
      wins: 1,
      losses: 0,
      draws: 0,
      longestWinningStreak: 1,
      selectedTheme: "CLASSIC_WOOD",
      selectedPiece: "CROWN",
      selectedDiceSkin: "ROYAL_GOLD",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & write rejected (PII isolation)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ username: "Pwned", updatedAt: new Date(Date.now() - 1000) }));

  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      experiencePoints: 250,
      playerLevel: 3,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Changing immutable publicPlayerId fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      publicPlayerId: "SNL-FAKE9999",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Massive XP inflation in single update fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      experiencePoints: 999999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Unique publicPlayerId index allows direct get, blocks list scraping, and prevents hijacking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("playerIds").doc("SNL-A1B2C3D4").set({
      userId: ALICE_UID,
      publicPlayerId: "SNL-A1B2C3D4",
      createdAt: now,
    })
  );

  // Bob can look up a single exact ID via get
  await assertSucceeds(bobDb.collection("playerIds").doc("SNL-A1B2C3D4").get());
  // Bob cannot list/scrape all playerIds
  await assertFails(bobDb.collection("playerIds").get());
  // Bob cannot overwrite Alice's ID
  await assertFails(
    bobDb.collection("playerIds").doc("SNL-A1B2C3D4").set({
      userId: BOB_UID,
      publicPlayerId: "SNL-A1B2C3D4",
      createdAt: now,
    })
  );
});

test("User subcollections (matchHistory, achievements, inventory) enforce owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").doc("m_1").set({
      userId: ALICE_UID,
      gameMode: "OFFLINE_AI",
      boardSize: 100,
      playersSummary: "Alice vs Normal Bot",
      result: "WIN",
      winnerName: "Alice",
      durationSeconds: 180,
      turns: 24,
      rewardsEarned: 80,
      verifiedRanked: false,
      playedAtClientMs: Date.now() - 1000,
      createdAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("matchHistory").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("achievements").doc("first_victory").set({
      userId: ALICE_UID,
      achievementId: "first_victory",
      progress: 1,
      target: 1,
      unlocked: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("achievements").get());
});

test("Online match room lifecycle & ranked leaderboard verification prevent offline falsification", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Initialize Alice leaderboard entry at 0
  await assertSucceeds(
    aliceDb.collection("leaderboards").doc(ALICE_UID).set({
      userId: ALICE_UID,
      publicPlayerId: "SNL-A1B2C3D4",
      username: "Alice",
      avatarId: "avatar_dragon",
      seasonId: "season_1",
      wins: 0,
      points: 0,
      playerLevel: 1,
      lastVerifiedMatchId: "init",
      updatedAt: now,
    })
  );

  // Offline/fake ranked inflation MUST fail when match doesn't exist
  await assertFails(
    aliceDb.collection("leaderboards").doc(ALICE_UID).update({
      wins: 1,
      points: 100,
      lastVerifiedMatchId: "fake_offline_match",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice creates a public online match
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_online_1").set({
      hostId: ALICE_UID,
      roomCode: "ABC123",
      publicRoom: true,
      boardSize: 50,
      gameMode: "CLASSIC",
      themeId: "CLASSIC_WOOD",
      gameStatus: "waiting",
      playerIds: [ALICE_UID],
      readyPlayerIds: [ALICE_UID],
      playersState: [{ uid: ALICE_UID, name: "Alice", position: 1 }],
      boardSnakes: [{ from: 25, to: 10, type: "SNAKE" }],
      boardLadders: [{ from: 4, to: 18, type: "MAGIC_LADDER" }],
      boardSpecials: [{ tile: 12, type: "SHIELD_TILE" }],
      currentTurnIndex: 0,
      lastDiceRoll: 0,
      lastEventText: "Room created",
      winnerId: "",
      turnNumber: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob joins waiting match
  await assertSucceeds(
    bobDb.collection("matches").doc("match_online_1").update({
      playerIds: [ALICE_UID, BOB_UID],
      playersState: [
        { uid: ALICE_UID, name: "Alice", position: 1 },
        { uid: BOB_UID, name: "Bob", position: 1 },
      ],
      lastEventText: "Bob joined",
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Host Alice starts match
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_online_1").update({
      gameStatus: "playing",
      turnNumber: 1,
      lastEventText: "Match started!",
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  // Non-participant Charlie cannot move or read chat messages
  await assertFails(
    charlieDb.collection("matches").doc("match_online_1").update({
      turnNumber: 2,
      lastDiceRoll: 6,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Alice finishes match as winner
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_online_1").update({
      gameStatus: "finished",
      winnerId: ALICE_UID,
      turnNumber: 2,
      lastDiceRoll: 5,
      lastEventText: "Alice reached 50!",
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Now verified ranked leaderboard update referencing finished online match succeeds!
  await assertSucceeds(
    aliceDb.collection("leaderboards").doc(ALICE_UID).update({
      wins: 1,
      points: 100,
      lastVerifiedMatchId: "match_online_1",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Re-claiming the same matchId fails!
  await assertFails(
    aliceDb.collection("leaderboards").doc(ALICE_UID).update({
      wins: 2,
      points: 200,
      lastVerifiedMatchId: "match_online_1",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Filtered leaderboard query succeeds; unfiltered fails
  await assertSucceeds(
    bobDb.collection("leaderboards").where("seasonId", "==", "season_1").get()
  );
  await assertFails(bobDb.collection("leaderboards").get());

  // Chat messages scoped to memberUids
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_online_1").collection("messages").doc("msg_1").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      text: "GG!",
      emojiReaction: false,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    bobDb.collection("matches").doc("match_online_1").collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  // Non-member Charlie cannot read existing message or run unfiltered query
  await assertFails(
    charlieDb.collection("matches").doc("match_online_1").collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("matches").doc("match_online_1").collection("messages").get()
  );
});

test("Public profiles, roomCodes, friends, friendRequests, and reports enforce isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Public profile: owner write, signed-in get, unfiltered list blocked
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      publicPlayerId: "SNL-A1B2C3D4",
      username: "Alice",
      avatarId: "avatar_dragon",
      titleId: "title_rookie",
      playerLevel: 2,
      experiencePoints: 250,
      wins: 1,
      totalGames: 1,
      onlineStatus: true,
      updatedAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("publicProfiles").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("publicProfiles").get());

  // RoomCode index: direct get allowed, list blocked
  await assertSucceeds(
    aliceDb.collection("roomCodes").doc("XYZ789").set({
      hostId: ALICE_UID,
      matchId: "match_online_1",
      roomCode: "XYZ789",
      createdAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("roomCodes").doc("XYZ789").get());
  await assertFails(bobDb.collection("roomCodes").get());

  // Friend request: Alice -> Bob, only Bob can accept
  await assertSucceeds(
    aliceDb.collection("friendRequests").doc("req_1").set({
      fromUserId: ALICE_UID,
      fromPublicId: "SNL-A1B2C3D4",
      fromUsername: "Alice",
      toUserId: BOB_UID,
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("friendRequests").doc("req_1").update({
      status: "accepted",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("friendRequests").doc("req_1").update({
      status: "accepted",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Friends doc owner isolation
  await assertSucceeds(
    aliceDb.collection("friends").doc(ALICE_UID).set({
      userId: ALICE_UID,
      friendIds: [BOB_UID],
      blockedIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("friends").doc(ALICE_UID).get());

  // Moderation report: reporter only
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      reportedUserId: BOB_UID,
      reason: "Unsportsmanlike chat behavior",
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("reports").doc("rep_1").get());
});

test("Anti-cheat turn validation, match presence heartbeat, and private APK release rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 4000);

  // Setup active 2-player match (Alice turn = 0)
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_guard_1").set({
      hostId: ALICE_UID,
      roomCode: "GRD123",
      publicRoom: false,
      boardSize: 50,
      gameMode: "CLASSIC",
      themeId: "CLASSIC_WOOD",
      gameStatus: "waiting",
      playerIds: [ALICE_UID],
      readyPlayerIds: [ALICE_UID],
      playersState: [{ uid: ALICE_UID, name: "Alice", position: 1 }],
      boardSnakes: [{ head: 25, tail: 10, type: "SNAKE" }],
      boardLadders: [{ bottom: 4, top: 18, type: "MAGIC_LADDER" }],
      boardSpecials: [{ tile: 12, trap: "", reward: "", special: "" }],
      currentTurnIndex: 0,
      lastDiceRoll: 0,
      lastEventText: "Room created",
      winnerId: "",
      turnNumber: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("matches").doc("match_guard_1").update({
      playerIds: [ALICE_UID, BOB_UID],
      playersState: [
        { uid: ALICE_UID, name: "Alice", position: 1 },
        { uid: BOB_UID, name: "Bob", position: 1 },
      ],
      lastEventText: "Bob joined",
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_guard_1").update({
      gameStatus: "playing",
      turnNumber: 1,
      lastEventText: "Match started",
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  // Out-of-turn move by Bob MUST fail when currentTurnIndex is 0 (Alice)
  await assertFails(
    bobDb.collection("matches").doc("match_guard_1").update({
      turnNumber: 2,
      currentTurnIndex: 0,
      lastDiceRoll: 6,
      playersState: [
        { uid: ALICE_UID, name: "Alice", position: 1 },
        { uid: BOB_UID, name: "Bob", position: 50 },
      ],
      gameStatus: "finished",
      winnerId: BOB_UID,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Tampered dice roll (>12) or board snake tampering by Alice MUST fail
  await assertFails(
    aliceDb.collection("matches").doc("match_guard_1").update({
      turnNumber: 2,
      currentTurnIndex: 1,
      lastDiceRoll: 99,
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertFails(
    aliceDb.collection("matches").doc("match_guard_1").update({
      turnNumber: 2,
      currentTurnIndex: 1,
      lastDiceRoll: 4,
      boardSnakes: [],
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Valid turn by Alice succeeds
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_guard_1").update({
      turnNumber: 2,
      currentTurnIndex: 1,
      lastDiceRoll: 4,
      playersState: [
        { uid: ALICE_UID, name: "Alice", position: 18 },
        { uid: BOB_UID, name: "Bob", position: 1 },
      ],
      lastEventText: "Alice climbed to 18",
      updatedAt: new Date(Date.now() - 1800),
    })
  );

  // Presence heartbeat: Bob writes own presence, Charlie cannot
  await assertSucceeds(
    bobDb.collection("matches").doc("match_guard_1").collection("presence").doc(BOB_UID).set({
      userId: BOB_UID,
      matchId: "match_guard_1",
      memberUids: [ALICE_UID, BOB_UID],
      online: true,
      lastSeenAt: new Date(Date.now() - 1500),
    })
  );
  await assertFails(
    charlieDb.collection("matches").doc("match_guard_1").collection("presence").doc(CHARLIE_UID).set({
      userId: CHARLIE_UID,
      matchId: "match_guard_1",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      online: true,
      lastSeenAt: new Date(Date.now() - 1500),
    })
  );

  // Host Alice skips disconnected Bob's turn safely without mutating positions
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_guard_1").update({
      turnNumber: 3,
      currentTurnIndex: 0,
      lastEventText: "Skipped disconnected player",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Private APK release config: Alice creates & updates; Bob reads; Bob cannot hijack; HTTP rejected
  await assertFails(
    aliceDb.collection("appReleases").doc("latest").set({
      ownerUid: ALICE_UID,
      versionCode: 3,
      versionName: "2.1",
      apkUrl: "http://insecure.example.com/app.apk",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("appReleases").doc("latest").set({
      ownerUid: ALICE_UID,
      versionCode: 3,
      versionName: "2.1",
      apkUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/snakes-v2.1.apk?alt=media",
      releaseNotes: "Private friends update",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("appReleases").doc("latest").get());
  await assertFails(
    bobDb.collection("appReleases").doc("latest").update({
      apkUrl: "https://evil.example.com/bad.apk",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Extended levels beyond 100 (150, 200, 250, 300) are permitted while invalid sizes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").doc("m_200").set({
      userId: ALICE_UID,
      gameMode: "OFFLINE_AI",
      boardSize: 200,
      playersSummary: "Alice vs Titan Bot",
      result: "WIN",
      winnerName: "Alice",
      durationSeconds: 420,
      turns: 62,
      rewardsEarned: 150,
      verifiedRanked: false,
      playedAtClientMs: Date.now() - 1000,
      createdAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").doc("m_bad").set({
      userId: ALICE_UID,
      gameMode: "OFFLINE_AI",
      boardSize: 999,
      playersSummary: "Invalid",
      result: "WIN",
      winnerName: "Alice",
      turns: 10,
      verifiedRanked: false,
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_300").set({
      hostId: ALICE_UID,
      roomCode: "LEG300",
      publicRoom: true,
      boardSize: 300,
      gameMode: "ADVENTURE",
      themeId: "MYSTIC_TEMPLE",
      gameStatus: "waiting",
      playerIds: [ALICE_UID],
      readyPlayerIds: [ALICE_UID],
      playersState: [{ uid: ALICE_UID, name: "Alice", position: 1 }],
      boardSnakes: [],
      boardLadders: [],
      boardSpecials: [],
      currentTurnIndex: 0,
      lastDiceRoll: 0,
      lastEventText: "Legend room created",
      winnerId: "",
      turnNumber: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("matches").doc("match_invalid").set({
      hostId: ALICE_UID,
      roomCode: "BAD999",
      publicRoom: false,
      boardSize: 999,
      gameMode: "CLASSIC",
      themeId: "CLASSIC_WOOD",
      gameStatus: "waiting",
      playerIds: [ALICE_UID],
      readyPlayerIds: [ALICE_UID],
      playersState: [{ uid: ALICE_UID, name: "Alice", position: 1 }],
      currentTurnIndex: 0,
      turnNumber: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});
