# Play2Earn – Android Skill Gaming & Rewards Application

## Architecture Overview
- **Android Client (`app/`)**: Kotlin, Jetpack Compose, Material 3 dark gaming UI, MVVM (`Play2EarnViewModel`), Navigation Compose, Jetpack Credential Manager (`GetSignInWithGoogleOption`), Google Mobile Ads SDK (Rewarded Ads with SSV + Retry UI), and Firebase Cloud Messaging (`Play2EarnMessagingService`).
- **Firebase Backend (`firebase/functions/`, `firestore.rules`, `firestore.indexes.json`)**:
  - Cloud Firestore (Enterprise named database configured in `app/src/main/res/values/firebase_applet_config.xml`)
  - Zero-trust Firestore security rules blocking direct client balance modifications
  - Cloud Functions (`claimDailyBonus`, `verifyAdReward`, `submitWithdrawal`, `claimGameReward`, `adminProcessWithdrawal`, plus compatible aliases `admobSsvCallback`, `claimDailyReward`, `requestWithdrawal`) in `us-central1` using atomic transactions and AdMob SSV ECDSA verification.

## Collections
`users`, `wallets`, `transactions`, `games`, `game_history`, `ad_rewards`, `withdrawals`, `referrals`, `daily_rewards`, `app_config`, `admins`.

## Setup & Deployment Guide

### 1. Firebase Cloud Functions Deployment (`us-central1`)
1. Authenticate Firebase CLI and select project `gen-lang-client-0584526913`:
   ```bash
   firebase login
   firebase use gen-lang-client-0584526913
   ```
2. Install Node dependencies and deploy rules, indexes, and functions:
   ```bash
   cd firebase/functions && npm install && cd ../..
   firebase deploy --only functions,firestore
   ```
3. Verify `CLOUD_FUNCTIONS_BASE_URL` in `.env.example` / **AI Studio Secrets**:
   - Default configured URL: `https://us-central1-gen-lang-client-0584526913.cloudfunctions.net/`
   - If you deploy to another region or project, set `CLOUD_FUNCTIONS_BASE_URL` in the **AI Studio Secrets panel**.

### 2. Google AdMob & SSV Configuration
- Debug builds use Google's official **test** AdMob App ID (`ca-app-pub-3940256099942544~3347511713` via `manifestPlaceholders["admobAppId"]` in `app/build.gradle.kts`) and official test Rewarded Ad Unit (`ca-app-pub-3940256099942544/5224354917`).
- Before publishing a **release** build to Google Play:
  1. Create an App and Rewarded Ad Unit in the [Google AdMob Console](https://admob.google.com/).
  2. Set `ADMOB_APP_ID` (environment/build secret) and `ADMOB_REWARDED_AD_UNIT_ID` (AI Studio Secrets / `.env`).
  3. Enable **Server-Side Verification (SSV)** on the Rewarded Ad Unit and set the callback URL to:
     `https://us-central1-gen-lang-client-0584526913.cloudfunctions.net/verifyAdReward`
  4. Verify SSV signature checks in AdMob Console (credits **+10 Coins** atomically per verified video completion).

### 3. Daily Bonus System
- Awards **5 Coins** once per UTC calendar day (`claimDailyBonus`).
- Records `userId`, `rewardDate`, `coinsAwarded`, `claimedAt`, `transactionId` in `/daily_rewards/{uid}_{YYYY-MM-DD}` and syncs `users`, `wallets`, and `transactions` atomically.

### 4. UPI Withdrawals (Test Mode / Admin Approval)
- Conversion: `1,000 Coins = ₹10` (`coinsPerInr = 100`), minimum withdrawal `₹50` (`5,000 Coins`).
- `submitWithdrawal` prevents duplicate concurrent/idempotent requests and locks debited coins until an admin approves, pays with a non-test verified UTR, or rejects (which refunds coins atomically).

### 5. Automated Verification
- **Firestore Security Rules** (against emulator on port `8085`):
  ```bash
  FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
  ```
- **Cloud Functions Unit & Integration Suite**:
  ```bash
  node --test firebase/functions/functions.test.js
  ```
- **Android JVM Unit Tests**:
  ```bash
  ./gradlew :app:testDebugUnitTest
  ```
