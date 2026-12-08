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
const ADMIN_UID = "admin_uid_999";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function validUserPayload(uid, email = "alice@example.com") {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "Player One",
    email,
    coins: 0,
    totalEarnedCoins: 0,
    dailyCoinsEarned: 0,
    dailyAdsWatched: 0,
    streakDays: 0,
    referralCode: "P2EALICE",
    accountStatus: "ACTIVE",
    createdAt: now,
    updatedAt: now,
  };
}

function validWalletPayload(uid) {
  return {
    userId: uid,
    totalCoins: 0,
    availableCoins: 0,
    lockedCoins: 0,
    redeemedCoins: 0,
    redeemableInr: 0,
    updatedAt: new Date(Date.now() - 2000),
  };
}

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("wallets").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("transactions").get());
  await assertFails(unauthDb.collection("games").get());
  await assertFails(unauthDb.collection("game_history").get());
  await assertFails(unauthDb.collection("ad_rewards").get());
  await assertFails(unauthDb.collection("daily_rewards").get());
  await assertFails(unauthDb.collection("withdrawals").get());
  await assertFails(unauthDb.collection("referrals").get());
  await assertFails(unauthDb.collection("app_config").doc("global").get());
});

test("User profile & wallet creation enforces zero initial coins and prevents balance tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("wallets").doc(ALICE_UID).set(validWalletPayload(ALICE_UID))
  );

  // Reject non-zero initial coin injection
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      ...validUserPayload(BOB_UID),
      coins: 5000,
    })
  );

  // Reject self-modifying coins via update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 99999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field injection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isVerifiedAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Allow safe profile name + FCM token update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      name: "Pro Gamer",
      fcmToken: "fcm_device_token_abc",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject direct wallet balance update
  await assertFails(
    aliceDb.collection("wallets").doc(ALICE_UID).update({
      availableCoins: 10000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user isolation blocks reading or modifying another user's private records", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validUserPayload(BOB_UID, "bob@example.com"));
    await db.collection("wallets").doc(BOB_UID).set(validWalletPayload(BOB_UID));
    await db.collection("transactions").doc("tx_bob_1").set({
      userId: BOB_UID,
      type: "AD_REWARD",
      amountCoins: 10,
      direction: "CREDIT",
      status: "COMPLETED",
      referenceId: "ssv_1",
      description: "Ad Reward",
      createdAt: new Date(Date.now() - 2000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("wallets").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("transactions").doc("tx_bob_1").get());
  await assertFails(aliceDb.collection("users").get());
});

test("Game history allows PENDING_VERIFICATION with 0 coins, blocks self-awarded coins", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("game_history").doc("run_001").set({
      userId: ALICE_UID,
      gameId: "quiz_challenge",
      gameTitle: "Quiz Challenge",
      score: 420,
      durationMs: 18500,
      sessionToken: "sess_token_abc123",
      coinsAwarded: 0,
      status: "PENDING_VERIFICATION",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Reject self-awarding coins or marking VERIFIED directly
  await assertFails(
    aliceDb.collection("game_history").doc("run_002").set({
      userId: ALICE_UID,
      gameId: "quiz_challenge",
      gameTitle: "Quiz Challenge",
      score: 500,
      durationMs: 18500,
      sessionToken: "sess_token_abc999",
      coinsAwarded: 25,
      status: "VERIFIED",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Filtered query succeeds, unfiltered fails
  await assertSucceeds(
    aliceDb.collection("game_history").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("game_history").get());
});

test("Server-only collections block direct client writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    aliceDb.collection("transactions").doc("fake_tx").set({
      userId: ALICE_UID,
      type: "GAME_REWARD",
      amountCoins: 1000,
      direction: "CREDIT",
      status: "COMPLETED",
      referenceId: "hack",
      description: "Fake",
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("ad_rewards").doc("fake_ad").set({
      userId: ALICE_UID,
      transactionId: "fake_ssv",
      adUnitId: "test",
      rewardAmount: 10,
      rewardItem: "Coins",
      ssvVerified: true,
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("withdrawals").doc("fake_wd").set({
      userId: ALICE_UID,
      upiId: "alice@upi",
      amountInr: 100,
      coinsDebited: 10000,
      status: "PAID",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Admin access blocks unverified email spoofing and permits verified admin doc", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("admins").doc(ADMIN_UID).set({ active: true });
    await db.collection("withdrawals").doc("wd_1").set({
      userId: ALICE_UID,
      upiId: "alice@upi",
      amountInr: 50,
      coinsDebited: 5000,
      status: "PENDING",
      createdAt: new Date(Date.now() - 5000),
      updatedAt: new Date(Date.now() - 5000),
    });
  });

  // Spoofed email without email_verified == true must fail
  const spoofDb = testEnv.authenticatedContext("attacker_uid", {
    email: "snapuser947@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(spoofDb.collection("withdrawals").get());

  // Verified admin doc succeeds for reading withdrawals & updating status
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertSucceeds(adminDb.collection("withdrawals").get());
  await assertSucceeds(
    adminDb.collection("withdrawals").doc("wd_1").update({
      status: "APPROVED",
      adminNote: "Verified user activity",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Server-controlled admin custom claim (admin: true) grants admin access
  const customClaimAdminDb = testEnv.authenticatedContext("custom_admin", {
    admin: true,
  }).firestore();
  await assertSucceeds(customClaimAdminDb.collection("withdrawals").get());
  await assertSucceeds(customClaimAdminDb.collection("users").get());
});
