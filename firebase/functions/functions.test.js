const { test } = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const {
  createHandlers,
  verifyAdMobSsvSignature,
  todayDateKey,
  DAILY_BONUS_COINS,
} = require("./handlers");

/**
 * Minimal transactional in-memory Firestore mock matching Admin SDK semantics
 * (snapshots, queries, FieldValue.serverTimestamp(), atomic runTransaction).
 */
function createInMemoryFirestore() {
  const collections = new Map();

  function getCol(name) {
    if (!collections.has(name)) collections.set(name, new Map());
    return collections.get(name);
  }

  function resolveValue(val) {
    if (val && val.__serverTimestamp) return new Date();
    return val;
  }

  function resolveDoc(obj) {
    const out = {};
    for (const [k, v] of Object.entries(obj)) {
      out[k] = resolveValue(v);
    }
    return out;
  }

  function docSnap(id, data) {
    return {
      id,
      exists: data !== undefined,
      data: () => (data ? { ...data } : undefined),
    };
  }

  function makeDocRef(colName, docId) {
    const id = docId || `auto_${Math.random().toString(36).slice(2, 10)}`;
    return {
      collectionName: colName,
      id,
      async get() {
        const d = getCol(colName).get(id);
        return docSnap(id, d);
      },
      async set(data, opts = {}) {
        const col = getCol(colName);
        const resolved = resolveDoc(data);
        if (opts.merge && col.has(id)) {
          col.set(id, { ...col.get(id), ...resolved });
        } else {
          col.set(id, resolved);
        }
      },
      async update(data) {
        const col = getCol(colName);
        if (!col.has(id)) throw new Error(`Document missing: ${colName}/${id}`);
        col.set(id, { ...col.get(id), ...resolveDoc(data) });
      },
    };
  }

  function makeQuery(colName, filters = [], limitN = Infinity) {
    return {
      where(field, op, value) {
        return makeQuery(colName, [...filters, { field, op, value }], limitN);
      },
      limit(n) {
        return makeQuery(colName, filters, n);
      },
      async get() {
        const col = getCol(colName);
        const docs = [];
        for (const [id, data] of col.entries()) {
          const matches = filters.every(({ field, op, value }) => {
            if (op === "==") return data[field] === value;
            if (op === "in") return Array.isArray(value) && value.includes(data[field]);
            return false;
          });
          if (matches) docs.push(docSnap(id, data));
          if (docs.length >= limitN) break;
        }
        return {
          empty: docs.length === 0,
          size: docs.length,
          docs,
        };
      },
    };
  }

  return {
    collections,
    collection(name) {
      return {
        doc: (id) => makeDocRef(name, id),
        where: (field, op, value) => makeQuery(name, [{ field, op, value }]),
      };
    },
    async runTransaction(fn) {
      const tx = {
        get: (target) => target.get(),
        set: (ref, data, opts) => ref.set(data, opts),
        update: (ref, data) => ref.update(data),
      };
      return fn(tx);
    },
  };
}

function makeRes() {
  const out = { status: 200, headers: {}, body: null, json: null };
  return {
    out,
    status(code) {
      out.status = code;
      return this;
    },
    set(k, v) {
      out.headers[k] = v;
      return this;
    },
    send(payload) {
      out.body = payload;
      out.json = JSON.parse(payload);
      return this;
    },
  };
}

function signAdMobQuery(baseParams, keyId, privateKeyPem) {
  const verifierPrefix = Object.entries(baseParams)
    .map(([k, v]) => `${k}=${encodeURIComponent(v)}`)
    .join("&");
  const signer = crypto.createSign("SHA256");
  signer.update(verifierPrefix);
  signer.end();
  const sig = signer
    .sign(privateKeyPem)
    .toString("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");
  return `${verifierPrefix}&signature=${encodeURIComponent(sig)}&key_id=${keyId}`;
}

test("AdMob SSV awards 10 Coins on valid ECDSA signature, rejects duplicates & forged signatures", async () => {
  const { publicKey, privateKey } = crypto.generateKeyPairSync("ec", {
    namedCurve: "prime256v1",
  });
  const pubPem = publicKey.export({ type: "spki", format: "pem" });
  const privPem = privateKey.export({ type: "pkcs8", format: "pem" });

  const db = createInMemoryFirestore();
  await db.collection("users").doc("u_1").set({
    userId: "u_1",
    name: "Player",
    email: "p@example.com",
    coins: 0,
    totalEarnedCoins: 0,
    dailyAdsWatched: 0,
    accountStatus: "ACTIVE",
  });
  await db.collection("wallets").doc("u_1").set({
    userId: "u_1",
    totalCoins: 0,
    availableCoins: 0,
    lockedCoins: 0,
    redeemedCoins: 0,
    redeemableInr: 0,
  });

  const handlers = createHandlers({
    db,
    auth: { verifyIdToken: async () => ({ uid: "u_1" }) },
    messaging: null,
    FieldValue: { serverTimestamp: () => ({ __serverTimestamp: true }) },
    Timestamp: { fromMillis: (ms) => new Date(ms) },
    verifierKeysOverride: { "123456": pubPem },
  });

  const rawQuery = signAdMobQuery(
    {
      ad_network: "5450213213286189855",
      ad_unit: "ca-app-pub-3940256099942544/5224354917",
      custom_data: "nonce=abc123ssvnonce",
      reward_amount: "10",
      reward_item: "Coins",
      timestamp: String(Date.now()),
      transaction_id: "tx_ssv_001",
      user_id: "u_1",
    },
    "123456",
    privPem
  );

  // Unverified client POST before SSV arrives returns pendingSsv=true, verified=false (never credits coins)
  const pendingRes = makeRes();
  await handlers.verifyAdReward(
    {
      method: "POST",
      headers: { authorization: "Bearer valid" },
      body: { nonce: "abc123ssvnonce" },
    },
    pendingRes
  );
  assert.equal(pendingRes.out.status, 202);
  assert.equal(pendingRes.out.json.verified, false);
  assert.equal((await db.collection("wallets").doc("u_1").get()).data().availableCoins, 0);

  // 1. Complete Rewarded Ad via SSV callback (verifyAdReward GET) -> +10 Coins
  const res1 = makeRes();
  await handlers.verifyAdReward({ method: "GET", originalUrl: `/verifyAdReward?${rawQuery}` }, res1);
  assert.equal(res1.out.status, 200);
  assert.equal(res1.out.json.success, true);
  assert.equal(res1.out.json.coinsAwarded, 10);

  const walletSnap = await db.collection("wallets").doc("u_1").get();
  assert.equal(walletSnap.data().availableCoins, 10);
  assert.equal(walletSnap.data().totalCoins, 10);

  // Authenticated client check after SSV confirms verified=true
  const verifiedRes = makeRes();
  await handlers.verifyAdReward(
    {
      method: "POST",
      headers: { authorization: "Bearer valid" },
      body: { nonce: "abc123ssvnonce" },
    },
    verifiedRes
  );
  assert.equal(verifiedRes.out.status, 200);
  assert.equal(verifiedRes.out.json.verified, true);
  assert.equal(verifiedRes.out.json.coinsAwarded, 10);

  // 2. Replay same transaction_id -> ignored idempotently without double credit
  const res2 = makeRes();
  await handlers.admobSsvCallback({ originalUrl: `/admobSsvCallback?${rawQuery}` }, res2);
  assert.equal(res2.out.status, 200);
  assert.equal(res2.out.json.duplicateIgnored, true);
  assert.equal((await db.collection("wallets").doc("u_1").get()).data().availableCoins, 10);

  // 3. Tampered user_id fails signature verification with 403
  const tamperedQuery = rawQuery.replace("user_id=u_1", "user_id=attacker");
  assert.equal(verifyAdMobSsvSignature(tamperedQuery, { "123456": pubPem }), false);
  const res3 = makeRes();
  await handlers.admobSsvCallback({ originalUrl: `/admobSsvCallback?${tamperedQuery}` }, res3);
  assert.equal(res3.out.status, 403);
});

test("Unauthenticated requests are rejected with HTTP 401 across all protected endpoints", async () => {
  const db = createInMemoryFirestore();
  const handlers = createHandlers({
    db,
    auth: {
      verifyIdToken: async () => {
        throw new Error("UNAUTHENTICATED");
      },
    },
    messaging: null,
    FieldValue: { serverTimestamp: () => ({ __serverTimestamp: true }) },
    Timestamp: { fromMillis: (ms) => new Date(ms) },
  });

  const unauthReq = { method: "POST", headers: {}, body: {} };
  for (const fn of [
    handlers.claimDailyReward,
    handlers.verifyAdReward,
    handlers.requestWithdrawal,
    handlers.claimGameReward,
    handlers.adminProcessWithdrawal,
  ]) {
    const res = makeRes();
    await fn(unauthReq, res);
    assert.equal(res.out.status, 401);
  }
});

test("Daily Bonus credits 5 Coins with required fields and rejects duplicate same-day claim", async () => {
  const db = createInMemoryFirestore();
  await db.collection("users").doc("u_daily").set({
    userId: "u_daily",
    name: "Player",
    email: "p@example.com",
    coins: 10,
    totalEarnedCoins: 10,
    streakDays: 0,
    accountStatus: "ACTIVE",
  });
  await db.collection("wallets").doc("u_daily").set({
    userId: "u_daily",
    totalCoins: 10,
    availableCoins: 10,
    lockedCoins: 0,
    redeemedCoins: 0,
    redeemableInr: 0.1,
  });

  const handlers = createHandlers({
    db,
    auth: { verifyIdToken: async () => ({ uid: "u_daily" }) },
    messaging: null,
    FieldValue: { serverTimestamp: () => ({ __serverTimestamp: true }) },
    Timestamp: { fromMillis: (ms) => new Date(ms) },
  });

  const req = { method: "POST", headers: { authorization: "Bearer valid_token" } };

  // First claim succeeds with 5 Coins
  const res1 = makeRes();
  await handlers.claimDailyReward(req, res1);
  assert.equal(res1.out.status, 200);
  assert.equal(res1.out.json.success, true);
  assert.equal(res1.out.json.coinsAwarded, DAILY_BONUS_COINS);
  assert.equal(DAILY_BONUS_COINS, 5);

  const today = todayDateKey();
  const claimDoc = await db.collection("daily_rewards").doc(`u_daily_${today}`).get();
  assert.equal(claimDoc.exists, true);
  assert.equal(claimDoc.data().userId, "u_daily");
  assert.equal(claimDoc.data().rewardDate, today);
  assert.equal(claimDoc.data().coinsAwarded, 5);
  assert.ok(claimDoc.data().claimedAt);
  assert.equal(claimDoc.data().transactionId, `daily_u_daily_${today}`);

  const walletSnap = await db.collection("wallets").doc("u_daily").get();
  assert.equal(walletSnap.data().availableCoins, 15);
  assert.equal(walletSnap.data().totalCoins, 15);

  // Second claim on same UTC calendar day rejected with 409
  const res2 = makeRes();
  await handlers.claimDailyReward(req, res2);
  assert.equal(res2.out.status, 409);
  assert.equal(res2.out.json.success, false);
  assert.equal((await db.collection("wallets").doc("u_daily").get()).data().availableCoins, 15);
});

test("UPI Withdrawal validates UPI, ₹50 min, balance, duplicate prevention, and admin approval/refund", async () => {
  const db = createInMemoryFirestore();
  await db.collection("users").doc("u_wd").set({
    userId: "u_wd",
    name: "Player",
    email: "p@example.com",
    coins: 6000,
    totalEarnedCoins: 6000,
    accountStatus: "ACTIVE",
  });
  await db.collection("wallets").doc("u_wd").set({
    userId: "u_wd",
    totalCoins: 6000,
    availableCoins: 6000,
    lockedCoins: 0,
    redeemedCoins: 0,
    redeemableInr: 60.0,
  });

  let tokenRole = "user";
  const handlers = createHandlers({
    db,
    auth: {
      verifyIdToken: async () =>
        tokenRole === "admin"
          ? { uid: "admin_1", admin: true }
          : { uid: "u_wd" },
    },
    messaging: null,
    FieldValue: { serverTimestamp: () => ({ __serverTimestamp: true }) },
    Timestamp: { fromMillis: (ms) => new Date(ms) },
  });

  // Invalid UPI rejected
  const badUpi = makeRes();
  await handlers.requestWithdrawal(
    {
      method: "POST",
      headers: { authorization: "Bearer t" },
      body: { upiId: "not-valid", amountInr: 50, clientRequestId: "req_000001" },
    },
    badUpi
  );
  assert.equal(badUpi.out.status, 400);

  // Below ₹50 rejected
  const lowAmt = makeRes();
  await handlers.requestWithdrawal(
    {
      method: "POST",
      headers: { authorization: "Bearer t" },
      body: { upiId: "player@okicici", amountInr: 20, clientRequestId: "req_000002" },
    },
    lowAmt
  );
  assert.equal(lowAmt.out.status, 400);

  // Above balance rejected (₹100 = 10,000 coins > 6,000 available)
  const overBal = makeRes();
  await handlers.requestWithdrawal(
    {
      method: "POST",
      headers: { authorization: "Bearer t" },
      body: { upiId: "player@okicici", amountInr: 100, clientRequestId: "req_000003" },
    },
    overBal
  );
  assert.equal(overBal.out.status, 400);

  // Valid ₹50 withdrawal succeeds and enters PENDING
  const okRes = makeRes();
  await handlers.requestWithdrawal(
    {
      method: "POST",
      headers: { authorization: "Bearer t" },
      body: { upiId: "player@okicici", amountInr: 50, clientRequestId: "req_000004" },
    },
    okRes
  );
  assert.equal(okRes.out.status, 200);
  assert.equal(okRes.out.json.success, true);
  assert.equal(okRes.out.json.status, "PENDING");
  const wdId = okRes.out.json.withdrawalId;

  const wAfter = (await db.collection("wallets").doc("u_wd").get()).data();
  assert.equal(wAfter.availableCoins, 1000);
  assert.equal(wAfter.lockedCoins, 5000);

  // Duplicate active withdrawal rejected with 409
  const dupRes = makeRes();
  await handlers.requestWithdrawal(
    {
      method: "POST",
      headers: { authorization: "Bearer t" },
      body: { upiId: "player@okicici", amountInr: 50, clientRequestId: "req_000005" },
    },
    dupRes
  );
  assert.equal(dupRes.out.status, 409);

  // Admin cannot mark test payout reference as PAID
  tokenRole = "admin";
  const fakePaidRes = makeRes();
  await handlers.adminProcessWithdrawal(
    {
      method: "POST",
      headers: { authorization: "Bearer admin" },
      body: { withdrawalId: wdId, newStatus: "PAID", payoutReference: "TEST_UTR_123" },
    },
    fakePaidRes
  );
  assert.equal(fakePaidRes.out.status, 400);

  // Admin rejects withdrawal -> coins atomically refunded
  const rejectRes = makeRes();
  await handlers.adminProcessWithdrawal(
    {
      method: "POST",
      headers: { authorization: "Bearer admin" },
      body: { withdrawalId: wdId, newStatus: "REJECTED", adminNote: "Test payout cancelled" },
    },
    rejectRes
  );
  assert.equal(rejectRes.out.status, 200);

  const wRefunded = (await db.collection("wallets").doc("u_wd").get()).data();
  assert.equal(wRefunded.availableCoins, 6000);
  assert.equal(wRefunded.lockedCoins, 0);
});
