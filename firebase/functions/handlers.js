const crypto = require("crypto");

const COINS_PER_INR = 100; // 1000 Coins = ₹10
const MIN_WITHDRAWAL_INR = 50; // ₹50 = 5,000 Coins
const DEFAULT_AD_REWARD_COINS = 10;
const DAILY_BONUS_COINS = 5;
const DEFAULT_DAILY_AD_LIMIT = 10;
const DEFAULT_AD_COOLDOWN_SECONDS = 45;
const DEFAULT_DAILY_GAME_COIN_LIMIT = 200;

const UPI_REGEX = /^[a-zA-Z0-9._-]{2,256}@[a-zA-Z0-9]{2,64}$/;

// Game anti-cheat rules: min play duration (ms), max score, max coin reward
const GAME_RULES = {
  quiz_challenge: { title: "Quiz Challenge", minDurationMs: 5000, maxScore: 500, maxCoins: 25 },
  number_guessing: { title: "Number Guessing", minDurationMs: 3000, maxScore: 300, maxCoins: 20 },
  memory_match: { title: "Memory Match", minDurationMs: 6000, maxScore: 400, maxCoins: 25 },
  spin_wheel: { title: "Spin Wheel", minDurationMs: 2500, maxScore: 300, maxCoins: 30 },
  scratch_card: { title: "Scratch Card", minDurationMs: 2000, maxScore: 250, maxCoins: 20 },
  bubble_shooter: { title: "Bubble Shooter", minDurationMs: 5000, maxScore: 1000, maxCoins: 30 },
};

function todayDateKey(now = new Date()) {
  return now.toISOString().slice(0, 10);
}

function nextUtcMidnightIso(now = new Date()) {
  const next = new Date(
    Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate() + 1, 0, 0, 0, 0)
  );
  return next.toISOString();
}

function sendJson(res, status, payload) {
  res.status(status).set("Content-Type", "application/json").send(JSON.stringify(payload));
}

function extractRawQuery(req) {
  const rawUrl = req.originalUrl || req.url || "";
  const qIdx = rawUrl.indexOf("?");
  if (qIdx !== -1) {
    return rawUrl.slice(qIdx + 1);
  }
  return "";
}

/**
 * Verifies Google AdMob Rewarded Video Server-Side Verification (SSV) ECDSA SHA-256 signature.
 * AdMob signs the UTF-8 query substring preceding "&signature=".
 */
function verifyAdMobSsvSignature(rawQueryString, keysMap) {
  if (!rawQueryString || typeof rawQueryString !== "string") return false;
  const sigIndex = rawQueryString.indexOf("&signature=");
  const keyIndex = rawQueryString.indexOf("&key_id=");
  if (sigIndex === -1 || keyIndex === -1) return false;

  const dataToVerify = rawQueryString.substring(0, sigIndex);
  const params = new URLSearchParams(rawQueryString);
  const signatureB64Url = params.get("signature");
  const keyId = params.get("key_id");
  const pem = keysMap[String(keyId)];
  if (!pem || !signatureB64Url) return false;

  try {
    const normalizedB64 = signatureB64Url.replace(/-/g, "+").replace(/_/g, "/");
    const signature = Buffer.from(normalizedB64, "base64");
    const verifier = crypto.createVerify("SHA256");
    verifier.update(dataToVerify);
    verifier.end();
    return verifier.verify(pem, signature);
  } catch (_err) {
    return false;
  }
}

function createHandlers({
  db,
  auth,
  messaging,
  FieldValue,
  Timestamp,
  fetchFn = globalThis.fetch,
  verifierKeysOverride = null,
}) {
  let cachedAdMobKeys = { keys: null, fetchedAt: 0 };

  async function getAdMobVerifierKeys() {
    if (verifierKeysOverride) return verifierKeysOverride;
    const now = Date.now();
    if (cachedAdMobKeys.keys && now - cachedAdMobKeys.fetchedAt < 6 * 3600 * 1000) {
      return cachedAdMobKeys.keys;
    }
    const resp = await fetchFn("https://www.gstatic.com/admob/reward/verifier-keys.json");
    if (!resp.ok) {
      throw new Error(`Failed to fetch AdMob verifier keys: ${resp.status}`);
    }
    const data = await resp.json();
    const keyMap = {};
    for (const item of data.keys || []) {
      keyMap[String(item.keyId)] = item.pem;
    }
    cachedAdMobKeys = { keys: keyMap, fetchedAt: now };
    return keyMap;
  }

  async function verifyFirebaseAuth(req) {
    const authHeader = req.headers.authorization || "";
    if (!authHeader.startsWith("Bearer ")) {
      throw new Error("UNAUTHENTICATED");
    }
    const idToken = authHeader.slice(7).trim();
    if (!idToken) throw new Error("UNAUTHENTICATED");
    return auth.verifyIdToken(idToken);
  }

  async function assertAdmin(decodedToken) {
    if (decodedToken.admin === true) return true;
    const adminSnap = await db.collection("admins").doc(decodedToken.uid).get();
    if (adminSnap.exists) return true;
    if (decodedToken.email_verified === true && decodedToken.email === "snapuser947@gmail.com") {
      return true;
    }
    throw new Error("PERMISSION_DENIED");
  }

  async function sendFcmNotification(uid, title, body, data = {}) {
    if (!messaging) return;
    try {
      const userSnap = await db.collection("users").doc(uid).get();
      const token = userSnap.data()?.fcmToken;
      if (!token) return;
      await messaging.send({
        token,
        notification: { title, body },
        data,
      });
    } catch (err) {
      console.warn("FCM send skipped:", err.message);
    }
  }

  async function getGlobalConfig() {
    const snap = await db.collection("app_config").doc("global").get();
    const data = snap.exists ? snap.data() : {};
    return {
      minWithdrawalInr: data.minWithdrawalInr || MIN_WITHDRAWAL_INR,
      coinsPerInr: data.coinsPerInr || COINS_PER_INR,
      adRewardCoins: data.adRewardCoins || DEFAULT_AD_REWARD_COINS,
      dailyAdLimit: data.dailyAdLimit || DEFAULT_DAILY_AD_LIMIT,
      adCooldownSeconds: data.adCooldownSeconds || DEFAULT_AD_COOLDOWN_SECONDS,
      dailyGameCoinLimit: data.dailyGameCoinLimit || DEFAULT_DAILY_GAME_COIN_LIMIT,
      maintenanceMode: Boolean(data.maintenanceMode),
    };
  }

  function formatTimestamp(ms = Date.now()) {
    return Timestamp?.fromMillis ? Timestamp.fromMillis(ms) : new Date(ms);
  }

  // 1. AdMob Server-Side Verification (SSV) Callback
  async function admobSsvCallback(req, res) {
    try {
      const rawQuery = extractRawQuery(req);
      if (!rawQuery) {
        return sendJson(res, 400, { error: "Missing SSV query parameters" });
      }

      const verifierKeys = await getAdMobVerifierKeys();
      const isValid = verifyAdMobSsvSignature(rawQuery, verifierKeys);
      if (!isValid) {
        return sendJson(res, 403, { error: "Invalid AdMob SSV signature" });
      }

      const params = new URLSearchParams(rawQuery);
      const uid = (params.get("user_id") || "").trim();
      const transactionId = (params.get("transaction_id") || "").trim();
      const adUnitId = (params.get("ad_unit") || "unknown").trim();
      const rewardItem = (params.get("reward_item") || "Coins").trim();
      const customData = (params.get("custom_data") || "").trim();

      if (!uid || !transactionId) {
        return sendJson(res, 400, { error: "Missing user_id or transaction_id" });
      }

      const config = await getGlobalConfig();
      if (config.maintenanceMode) {
        return sendJson(res, 503, { error: "Maintenance mode active" });
      }

      // Server enforces reward amount (10 Coins by default); never trusts client-supplied amounts.
      const rewardCoins = config.adRewardCoins;

      await db.runTransaction(async (tx) => {
        const adRewardRef = db.collection("ad_rewards").doc(transactionId);
        const existingAd = await tx.get(adRewardRef);
        if (existingAd.exists) {
          throw new Error("DUPLICATE_TRANSACTION");
        }

        const userRef = db.collection("users").doc(uid);
        const walletRef = db.collection("wallets").doc(uid);
        const userSnap = await tx.get(userRef);
        const walletSnap = await tx.get(walletRef);

        if (!userSnap.exists) {
          throw new Error("USER_NOT_FOUND");
        }
        const userData = userSnap.data();
        if (userData.accountStatus === "SUSPENDED") {
          throw new Error("ACCOUNT_SUSPENDED");
        }

        const lastAdAt = userData.lastAdWatchedAt?.toMillis?.() || 0;
        const nowMs = Date.now();
        if (lastAdAt > 0 && nowMs - lastAdAt < config.adCooldownSeconds * 1000) {
          throw new Error("COOLDOWN_ACTIVE");
        }

        const today = todayDateKey();
        const currentDailyAds =
          userData.lastAdDate === today ? userData.dailyAdsWatched || 0 : 0;
        if (currentDailyAds >= config.dailyAdLimit) {
          throw new Error("DAILY_AD_LIMIT_REACHED");
        }

        const currentCoins = walletSnap.exists
          ? walletSnap.data().availableCoins || 0
          : userData.coins || 0;
        const newCoins = currentCoins + rewardCoins;
        const newTotal =
          (walletSnap.exists
            ? walletSnap.data().totalCoins || 0
            : userData.totalEarnedCoins || 0) + rewardCoins;
        const redeemableInr = Number((newCoins / config.coinsPerInr).toFixed(2));

        tx.set(adRewardRef, {
          userId: uid,
          transactionId,
          adUnitId,
          rewardAmount: rewardCoins,
          rewardItem,
          customData,
          ssvVerified: true,
          createdAt: FieldValue.serverTimestamp(),
        });

        tx.update(userRef, {
          coins: newCoins,
          totalEarnedCoins: newTotal,
          dailyAdsWatched: currentDailyAds + 1,
          lastAdDate: today,
          lastAdWatchedAt: formatTimestamp(nowMs),
          updatedAt: FieldValue.serverTimestamp(),
        });

        tx.set(
          walletRef,
          {
            userId: uid,
            totalCoins: newTotal,
            availableCoins: newCoins,
            lockedCoins: walletSnap.exists ? walletSnap.data().lockedCoins || 0 : 0,
            redeemedCoins: walletSnap.exists ? walletSnap.data().redeemedCoins || 0 : 0,
            redeemableInr,
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );

        const txRef = db.collection("transactions").doc(`ad_${transactionId}`);
        tx.set(txRef, {
          userId: uid,
          type: "AD_REWARD",
          amountCoins: rewardCoins,
          direction: "CREDIT",
          status: "COMPLETED",
          referenceId: transactionId,
          description: `Rewarded Ad Verified (+${rewardCoins} Coins)`,
          createdAt: FieldValue.serverTimestamp(),
        });
      });

      await sendFcmNotification(
        uid,
        "Ad Reward Credited!",
        `+${rewardCoins} Coins added to your Play2Earn wallet via SSV.`,
        { type: "AD_REWARD" }
      );

      return sendJson(res, 200, { success: true, coinsAwarded: rewardCoins, transactionId });
    } catch (err) {
      console.error("admobSsvCallback error:", err);
      if (err.message === "DUPLICATE_TRANSACTION") {
        return sendJson(res, 200, { success: true, duplicateIgnored: true });
      }
      const code =
        err.message === "COOLDOWN_ACTIVE" || err.message === "DAILY_AD_LIMIT_REACHED" ? 429 : 400;
      return sendJson(res, code, { error: err.message });
    }
  }

  // 1b. Verify Ad Reward (routes SSV GET callbacks to ECDSA verification; authenticated POST checks SSV status only)
  async function verifyAdReward(req, res) {
    if (req.method === "GET") {
      return admobSsvCallback(req, res);
    }
    if (req.method !== "POST") {
      return sendJson(res, 405, { error: "Method not allowed" });
    }
    try {
      const decoded = await verifyFirebaseAuth(req);
      const uid = decoded.uid;
      const { nonce, transactionId } = req.body || {};

      if (transactionId && typeof transactionId === "string") {
        const snap = await db.collection("ad_rewards").doc(transactionId.trim()).get();
        if (snap.exists && snap.data().userId === uid && snap.data().ssvVerified === true) {
          return sendJson(res, 200, {
            verified: true,
            pendingSsv: false,
            coinsAwarded: snap.data().rewardAmount || DEFAULT_AD_REWARD_COINS,
            transactionId: snap.id,
          });
        }
      }

      if (nonce && typeof nonce === "string") {
        const cleanNonce = nonce.startsWith("nonce=") ? nonce : `nonce=${nonce}`;
        const matches = await db
          .collection("ad_rewards")
          .where("userId", "==", uid)
          .where("customData", "==", cleanNonce)
          .limit(1)
          .get();
        if (!matches.empty) {
          const doc = matches.docs[0];
          const data = doc.data();
          if (data.ssvVerified === true) {
            return sendJson(res, 200, {
              verified: true,
              pendingSsv: false,
              coinsAwarded: data.rewardAmount || DEFAULT_AD_REWARD_COINS,
              transactionId: doc.id,
            });
          }
        }
      }

      return sendJson(res, 202, {
        verified: false,
        pendingSsv: true,
        coinsAwarded: 0,
        message: "Waiting for AdMob SSV server callback verification before crediting +10 Coins.",
      });
    } catch (err) {
      console.error("verifyAdReward error:", err);
      const code = err.message === "UNAUTHENTICATED" ? 401 : 400;
      return sendJson(res, code, { verified: false, error: err.message });
    }
  }

  // 2. Anti-Cheat Game Reward Settlement
  async function claimGameReward(req, res) {
    try {
      if (req.method !== "POST") return sendJson(res, 405, { error: "Method not allowed" });
      const decoded = await verifyFirebaseAuth(req);
      const uid = decoded.uid;

      const { historyId, gameId, score, durationMs, sessionToken } = req.body || {};
      const rule = GAME_RULES[gameId];
      if (!rule || !historyId || !sessionToken || String(sessionToken).length < 8) {
        return sendJson(res, 400, { error: "Invalid game payload" });
      }
      if (typeof durationMs !== "number" || durationMs < rule.minDurationMs) {
        return sendJson(res, 400, { error: "Anti-cheat: play duration below minimum threshold" });
      }
      if (typeof score !== "number" || score < 0 || score > rule.maxScore) {
        return sendJson(res, 400, { error: "Anti-cheat: score out of valid bounds" });
      }

      const config = await getGlobalConfig();
      if (config.maintenanceMode) {
        return sendJson(res, 503, { error: "Maintenance mode active" });
      }

      const ratio = Math.min(1, Math.max(0, score / rule.maxScore));
      const computedCoins = Math.max(2, Math.round(ratio * rule.maxCoins));

      let awarded = 0;
      await db.runTransaction(async (tx) => {
        const historyRef = db.collection("game_history").doc(historyId);
        const historySnap = await tx.get(historyRef);
        if (historySnap.exists && historySnap.data().status === "VERIFIED") {
          throw new Error("DUPLICATE_GAME_CLAIM");
        }

        const userRef = db.collection("users").doc(uid);
        const walletRef = db.collection("wallets").doc(uid);
        const userSnap = await tx.get(userRef);
        const walletSnap = await tx.get(walletRef);

        if (!userSnap.exists) throw new Error("USER_NOT_FOUND");
        const userData = userSnap.data();
        if (userData.accountStatus === "SUSPENDED") throw new Error("ACCOUNT_SUSPENDED");

        const today = todayDateKey();
        const dailyEarned = userData.lastGameDate === today ? userData.dailyCoinsEarned || 0 : 0;
        const remainingDaily = Math.max(0, config.dailyGameCoinLimit - dailyEarned);
        awarded = Math.min(computedCoins, remainingDaily);

        const currentCoins = walletSnap.exists
          ? walletSnap.data().availableCoins || 0
          : userData.coins || 0;
        const newCoins = currentCoins + awarded;
        const newTotal =
          (walletSnap.exists
            ? walletSnap.data().totalCoins || 0
            : userData.totalEarnedCoins || 0) + awarded;
        const redeemableInr = Number((newCoins / config.coinsPerInr).toFixed(2));

        tx.set(
          historyRef,
          {
            userId: uid,
            gameId,
            gameTitle: rule.title,
            score,
            durationMs,
            sessionToken,
            coinsAwarded: awarded,
            status: "VERIFIED",
            createdAt: historySnap.exists
              ? historySnap.data().createdAt
              : FieldValue.serverTimestamp(),
          },
          { merge: true }
        );

        tx.update(userRef, {
          coins: newCoins,
          totalEarnedCoins: newTotal,
          dailyCoinsEarned: dailyEarned + awarded,
          lastGameDate: today,
          updatedAt: FieldValue.serverTimestamp(),
        });

        tx.set(
          walletRef,
          {
            userId: uid,
            totalCoins: newTotal,
            availableCoins: newCoins,
            lockedCoins: walletSnap.exists ? walletSnap.data().lockedCoins || 0 : 0,
            redeemedCoins: walletSnap.exists ? walletSnap.data().redeemedCoins || 0 : 0,
            redeemableInr,
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );

        if (awarded > 0) {
          tx.set(db.collection("transactions").doc(`game_${historyId}`), {
            userId: uid,
            type: "GAME_REWARD",
            amountCoins: awarded,
            direction: "CREDIT",
            status: "COMPLETED",
            referenceId: historyId,
            description: `${rule.title} Skill Reward (+${awarded} Coins)`,
            createdAt: FieldValue.serverTimestamp(),
          });
        }
      });

      return sendJson(res, 200, { success: true, coinsAwarded: awarded });
    } catch (err) {
      console.error("claimGameReward error:", err);
      const code = err.message === "UNAUTHENTICATED" ? 401 : 400;
      return sendJson(res, code, { error: err.message });
    }
  }

  // 3. Daily Bonus Claim (5 Coins, once per server UTC calendar day)
  async function claimDailyReward(req, res) {
    const now = new Date();
    const today = todayDateKey(now);
    const nextEligibleAt = nextUtcMidnightIso(now);

    try {
      if (req.method !== "POST") return sendJson(res, 405, { error: "Method not allowed" });
      const decoded = await verifyFirebaseAuth(req);
      const uid = decoded.uid;
      const claimDocId = `${uid}_${today}`;
      const transactionId = `daily_${claimDocId}`;

      const config = await getGlobalConfig();
      if (config.maintenanceMode) {
        return sendJson(res, 503, { error: "Maintenance mode active" });
      }

      const coinsAwarded = DAILY_BONUS_COINS; // 5 Coins per server calendar day
      let streakDay = 1;

      await db.runTransaction(async (tx) => {
        const claimRef = db.collection("daily_rewards").doc(claimDocId);
        const claimSnap = await tx.get(claimRef);
        if (claimSnap.exists) {
          throw new Error("ALREADY_CLAIMED_TODAY");
        }

        const userRef = db.collection("users").doc(uid);
        const walletRef = db.collection("wallets").doc(uid);
        const userSnap = await tx.get(userRef);
        const walletSnap = await tx.get(walletRef);
        if (!userSnap.exists) throw new Error("USER_NOT_FOUND");

        const userData = userSnap.data();
        if (userData.accountStatus === "SUSPENDED") throw new Error("ACCOUNT_SUSPENDED");
        if (userData.lastDailyClaimDate === today) {
          throw new Error("ALREADY_CLAIMED_TODAY");
        }

        const yesterday = todayDateKey(new Date(now.getTime() - 24 * 3600 * 1000));
        streakDay = userData.lastDailyClaimDate === yesterday ? (userData.streakDays || 0) + 1 : 1;

        const currentCoins = walletSnap.exists
          ? walletSnap.data().availableCoins || 0
          : userData.coins || 0;
        const newCoins = currentCoins + coinsAwarded;
        const newTotal =
          (walletSnap.exists
            ? walletSnap.data().totalCoins || 0
            : userData.totalEarnedCoins || 0) + coinsAwarded;
        const redeemableInr = Number((newCoins / config.coinsPerInr).toFixed(2));

        tx.set(claimRef, {
          userId: uid,
          rewardDate: today,
          claimDate: today,
          streakDay,
          coinsAwarded,
          transactionId,
          claimedAt: FieldValue.serverTimestamp(),
          createdAt: FieldValue.serverTimestamp(),
        });

        tx.update(userRef, {
          coins: newCoins,
          totalEarnedCoins: newTotal,
          streakDays: streakDay,
          lastDailyClaimDate: today,
          updatedAt: FieldValue.serverTimestamp(),
        });

        tx.set(
          walletRef,
          {
            userId: uid,
            totalCoins: newTotal,
            availableCoins: newCoins,
            lockedCoins: walletSnap.exists ? walletSnap.data().lockedCoins || 0 : 0,
            redeemedCoins: walletSnap.exists ? walletSnap.data().redeemedCoins || 0 : 0,
            redeemableInr,
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );

        tx.set(db.collection("transactions").doc(transactionId), {
          userId: uid,
          type: "DAILY_REWARD",
          amountCoins: coinsAwarded,
          direction: "CREDIT",
          status: "COMPLETED",
          referenceId: claimDocId,
          description: `Daily Bonus (${today}) (+${coinsAwarded} Coins)`,
          createdAt: FieldValue.serverTimestamp(),
        });
      });

      await sendFcmNotification(
        uid,
        "Daily Bonus Claimed!",
        `+${coinsAwarded} Coins credited to your Play2Earn wallet.`,
        { type: "DAILY_REWARD", rewardDate: today }
      );

      return sendJson(res, 200, {
        success: true,
        rewardDate: today,
        streakDay,
        coinsAwarded,
        transactionId,
        nextEligibleAt,
      });
    } catch (err) {
      console.error("claimDailyReward error:", err);
      if (err.message === "ALREADY_CLAIMED_TODAY") {
        return sendJson(res, 409, {
          success: false,
          error: `Daily bonus already claimed for ${today}. Next claim unlocks at 00:00 UTC.`,
          rewardDate: today,
          nextEligibleAt,
        });
      }
      const code = err.message === "UNAUTHENTICATED" ? 401 : 400;
      return sendJson(res, code, { success: false, error: err.message });
    }
  }

  // 4. Atomic UPI Withdrawal Request (Minimum ₹50 = 5,000 Coins, duplicate-safe)
  async function requestWithdrawal(req, res) {
    try {
      if (req.method !== "POST") return sendJson(res, 405, { error: "Method not allowed" });
      const decoded = await verifyFirebaseAuth(req);
      const uid = decoded.uid;

      const { upiId, amountInr, clientRequestId } = req.body || {};
      const cleanUpi = String(upiId || "").trim();
      if (!cleanUpi || !UPI_REGEX.test(cleanUpi)) {
        return sendJson(res, 400, { error: "Invalid UPI ID format (e.g., player@upi)" });
      }

      const config = await getGlobalConfig();
      if (config.maintenanceMode) {
        return sendJson(res, 503, { error: "Maintenance mode active" });
      }

      const numericInr = Number(amountInr);
      if (!Number.isFinite(numericInr) || numericInr < config.minWithdrawalInr) {
        return sendJson(res, 400, {
          error: `Minimum withdrawal is ₹${config.minWithdrawalInr}`,
        });
      }
      if (numericInr > 50000) {
        return sendJson(res, 400, { error: "Maximum single withdrawal is ₹50,000" });
      }

      const coinsToDebit = Math.round(numericInr * config.coinsPerInr);
      const safeReqId =
        typeof clientRequestId === "string" && /^[a-zA-Z0-9_-]{8,64}$/.test(clientRequestId)
          ? `wd_${uid.slice(0, 12)}_${clientRequestId}`
          : null;
      const withdrawalRef = safeReqId
        ? db.collection("withdrawals").doc(safeReqId)
        : db.collection("withdrawals").doc();

      await db.runTransaction(async (tx) => {
        // Idempotency guard for retries / double-taps
        const existingIdemSnap = await tx.get(withdrawalRef);
        if (existingIdemSnap.exists) {
          throw new Error("DUPLICATE_WITHDRAWAL_REQUEST");
        }

        // Prevent concurrent active pending/processing withdrawal requests for the same user
        const activeQuery = db
          .collection("withdrawals")
          .where("userId", "==", uid)
          .where("status", "in", ["PENDING", "APPROVED", "PROCESSING"])
          .limit(1);
        const activeSnap = await tx.get(activeQuery);
        if (!activeSnap.empty) {
          throw new Error("ACTIVE_WITHDRAWAL_EXISTS");
        }

        const userRef = db.collection("users").doc(uid);
        const walletRef = db.collection("wallets").doc(uid);
        const userSnap = await tx.get(userRef);
        const walletSnap = await tx.get(walletRef);

        if (!userSnap.exists || !walletSnap.exists) {
          throw new Error("WALLET_NOT_FOUND");
        }
        const userData = userSnap.data();
        if (userData.accountStatus === "SUSPENDED") {
          throw new Error("ACCOUNT_SUSPENDED");
        }

        const walletData = walletSnap.data();
        const availableCoins = walletData.availableCoins || 0;
        if (availableCoins < coinsToDebit) {
          throw new Error(`INSUFFICIENT_COINS: Need ${coinsToDebit} Coins, available ${availableCoins}`);
        }

        const newAvailable = availableCoins - coinsToDebit;
        const newLocked = (walletData.lockedCoins || 0) + coinsToDebit;
        const redeemableInr = Number((newAvailable / config.coinsPerInr).toFixed(2));

        tx.set(withdrawalRef, {
          userId: uid,
          upiId: cleanUpi,
          amountInr: numericInr,
          coinsDebited: coinsToDebit,
          status: "PENDING",
          isTestMode: true,
          createdAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        });

        tx.update(userRef, {
          coins: newAvailable,
          updatedAt: FieldValue.serverTimestamp(),
        });

        tx.update(walletRef, {
          availableCoins: newAvailable,
          lockedCoins: newLocked,
          redeemableInr,
          updatedAt: FieldValue.serverTimestamp(),
        });

        tx.set(db.collection("transactions").doc(`wd_${withdrawalRef.id}`), {
          userId: uid,
          type: "WITHDRAWAL_DEBIT",
          amountCoins: coinsToDebit,
          direction: "DEBIT",
          status: "PENDING",
          referenceId: withdrawalRef.id,
          description: `UPI Withdrawal Request ₹${numericInr} (${cleanUpi})`,
          createdAt: FieldValue.serverTimestamp(),
        });
      });

      return sendJson(res, 200, {
        success: true,
        withdrawalId: withdrawalRef.id,
        status: "PENDING",
      });
    } catch (err) {
      console.error("requestWithdrawal error:", err);
      if (err.message === "DUPLICATE_WITHDRAWAL_REQUEST") {
        return sendJson(res, 409, {
          success: false,
          error: "Duplicate withdrawal request ignored.",
        });
      }
      if (err.message === "ACTIVE_WITHDRAWAL_EXISTS") {
        return sendJson(res, 409, {
          success: false,
          error: "You already have a withdrawal request under review. Wait until it completes.",
        });
      }
      const code = err.message === "UNAUTHENTICATED" ? 401 : 400;
      return sendJson(res, code, { success: false, error: err.message });
    }
  }

  // 5. Admin Withdrawal Approval / Rejection / Payout Confirmation
  async function adminProcessWithdrawal(req, res) {
    try {
      if (req.method !== "POST") return sendJson(res, 405, { error: "Method not allowed" });
      const decoded = await verifyFirebaseAuth(req);
      await assertAdmin(decoded);

      const { withdrawalId, newStatus, payoutReference, adminNote } = req.body || {};
      if (!withdrawalId || !["APPROVED", "PROCESSING", "PAID", "REJECTED"].includes(newStatus)) {
        return sendJson(res, 400, { error: "Invalid status transition" });
      }
      if (newStatus === "PAID") {
        const cleanRef = String(payoutReference || "").trim();
        if (cleanRef.length < 4 || /^test/i.test(cleanRef)) {
          return sendJson(res, 400, {
            error: "Authorized payment confirmation UTR required before marking PAID (test references blocked)",
          });
        }
      }

      const config = await getGlobalConfig();
      let targetUid = "";
      let amountInr = 0;

      await db.runTransaction(async (tx) => {
        const wdRef = db.collection("withdrawals").doc(withdrawalId);
        const wdSnap = await tx.get(wdRef);
        if (!wdSnap.exists) throw new Error("WITHDRAWAL_NOT_FOUND");

        const wdData = wdSnap.data();
        if (wdData.status === "PAID" || wdData.status === "REJECTED") {
          throw new Error("TERMINAL_WITHDRAWAL_STATE");
        }

        targetUid = wdData.userId;
        amountInr = wdData.amountInr;

        const userRef = db.collection("users").doc(targetUid);
        const walletRef = db.collection("wallets").doc(targetUid);
        const walletSnap = await tx.get(walletRef);
        const walletData = walletSnap.data() || {};

        const updatePayload = {
          status: newStatus,
          updatedAt: FieldValue.serverTimestamp(),
        };
        if (payoutReference) updatePayload.payoutReference = String(payoutReference).trim();
        if (adminNote) updatePayload.adminNote = String(adminNote).trim();
        tx.update(wdRef, updatePayload);

        const locked = walletData.lockedCoins || 0;
        const available = walletData.availableCoins || 0;
        const redeemed = walletData.redeemedCoins || 0;
        const coinsDebited = wdData.coinsDebited || 0;

        if (newStatus === "REJECTED") {
          const refundedAvailable = available + coinsDebited;
          tx.update(walletRef, {
            availableCoins: refundedAvailable,
            lockedCoins: Math.max(0, locked - coinsDebited),
            redeemableInr: Number((refundedAvailable / config.coinsPerInr).toFixed(2)),
            updatedAt: FieldValue.serverTimestamp(),
          });
          tx.update(userRef, {
            coins: refundedAvailable,
            updatedAt: FieldValue.serverTimestamp(),
          });
          tx.set(db.collection("transactions").doc(`refund_${withdrawalId}`), {
            userId: targetUid,
            type: "WITHDRAWAL_REFUND",
            amountCoins: coinsDebited,
            direction: "CREDIT",
            status: "COMPLETED",
            referenceId: withdrawalId,
            description: `Refund for Rejected Withdrawal ₹${amountInr}`,
            createdAt: FieldValue.serverTimestamp(),
          });
        } else if (newStatus === "PAID") {
          tx.update(walletRef, {
            lockedCoins: Math.max(0, locked - coinsDebited),
            redeemedCoins: redeemed + coinsDebited,
            updatedAt: FieldValue.serverTimestamp(),
          });
          tx.update(db.collection("transactions").doc(`wd_${withdrawalId}`), {
            status: "COMPLETED",
          });
        }
      });

      await sendFcmNotification(
        targetUid,
        `Withdrawal ${newStatus}`,
        `Your ₹${amountInr} UPI withdrawal is now ${newStatus}.`,
        { type: "WITHDRAWAL_STATUS", status: newStatus }
      );

      return sendJson(res, 200, { success: true, status: newStatus });
    } catch (err) {
      console.error("adminProcessWithdrawal error:", err);
      const code =
        err.message === "UNAUTHENTICATED" ? 401 : err.message === "PERMISSION_DENIED" ? 403 : 400;
      return sendJson(res, code, { success: false, error: err.message });
    }
  }

  return {
    admobSsvCallback,
    verifyAdReward,
    claimGameReward,
    claimDailyReward,
    requestWithdrawal,
    adminProcessWithdrawal,
  };
}

module.exports = {
  COINS_PER_INR,
  MIN_WITHDRAWAL_INR,
  DEFAULT_AD_REWARD_COINS,
  DAILY_BONUS_COINS,
  UPI_REGEX,
  GAME_RULES,
  todayDateKey,
  nextUtcMidnightIso,
  verifyAdMobSsvSignature,
  createHandlers,
};
