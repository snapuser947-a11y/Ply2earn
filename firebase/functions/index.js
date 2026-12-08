const { onRequest } = require("firebase-functions/v2/https");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue, Timestamp } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { createHandlers } = require("./handlers");

initializeApp();

// Target the named Firestore database provisioned for Play2Earn
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-play2ear-9c000c8f-e993-4c78-be42-4d5c36d4e994";
const db = getFirestore(DATABASE_ID);

const handlers = createHandlers({
  db,
  auth: getAuth(),
  messaging: getMessaging(),
  FieldValue,
  Timestamp,
});

const fnOpts = { region: "us-central1", cors: true };

// Requested primary endpoints
exports.claimDailyBonus = onRequest(fnOpts, handlers.claimDailyReward);
exports.verifyAdReward = onRequest(fnOpts, handlers.verifyAdReward);
exports.submitWithdrawal = onRequest(fnOpts, handlers.requestWithdrawal);
exports.adminProcessWithdrawal = onRequest(fnOpts, handlers.adminProcessWithdrawal);
exports.claimGameReward = onRequest(fnOpts, handlers.claimGameReward);

// Backward-compatible aliases
exports.admobSsvCallback = onRequest(fnOpts, handlers.admobSsvCallback);
exports.claimDailyReward = onRequest(fnOpts, handlers.claimDailyReward);
exports.requestWithdrawal = onRequest(fnOpts, handlers.requestWithdrawal);
