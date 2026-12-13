# WINPAY Architecture, PostgreSQL Schema, Payment Gateway API & Security Model

## 1. Live Android + Gateway Architecture & Compliance Gate
- **Live Cloud Persistence & Auth**: Firebase Firestore Enterprise (`ai-studio-android-winpay-970c2fe1-08a3-40b2-9285-66dda3fbbafe`) + Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption`).
- **Authorized Payment Gateway Integration (`/backend`)**:
  - Dedicated Node.js + PostgreSQL API server (`backend/src/server.js`, `backend/src/gatewayService.js`) supporting **Razorpay** (Orders, Payment Links, RazorpayX Payouts) and **Cashfree** (PG Orders & Webhooks).
  - Private API secrets (`RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, `CASHFREE_CLIENT_SECRET`, `CASHFREE_WEBHOOK_SECRET`, `DATABASE_URL`) remain strictly on the server via `process.env` (`backend/.env.example`), never packaged into the Android APK.
  - Android client (`PaymentGatewayClient.kt`) enforces HTTPS for remote URLs, verifies caller identity with Firebase RS256 Bearer ID tokens, and records deposits starting in `PENDING` state with server-returned verification status (`BACKEND_VERIFIED` or `AWAITING_SERVER_VERIFICATION`).
- **Demo vs Real-Money Separation**:
  - Demo balances (`demoAvailableBalance`, `demoPendingBalance`, `demoBonusBalance`) are isolated from Real-Money balances (`realAvailableBalance`, `realPendingBalance`).
  - Real-money orders, deposits, and withdrawals remain locked in the UI and Firestore Security Rules (`firestore.rules`) until all compliance checks (`realMoneyEnabled && businessModelVerified && paymentGatewayVerified && legalComplianceVerified`) are enabled in the Admin Console.
- **Anti-Fraud & Duplicate Protection**:
  - Deposits are never credited from screenshots alone; every deposit requires a unique UTR / Payment Reference registered atomically in `/utr_registry/{utrId}` and PostgreSQL `deposits.utr_reference` (`409 Conflict` on duplicate).
  - Order package rewards (`₹100->₹150` through `₹10,000->₹15,000`) are mathematically validated in `firestore.rules` and backed by `rewardPoolBalance`.
  - Admin Console uses PBKDF2-HMAC-SHA256 salted password verification plus Firebase RBAC (`/admins/{uid}` + verified Super Admin email).

## 2. PostgreSQL Schema (`backend/schema.sql`)
See `backend/schema.sql` for the complete DDL with `CHECK (>= 0)` constraints on all balance columns (`users`, `payment_orders`, `deposits`, `orders`, `withdrawals`, `wallet_transactions`, `audit_logs`).

## 3. Implemented Payment Gateway & Payout REST API (`backend/src/server.js`)
- `GET /api/v1/health` — Returns backend readiness, Razorpay/Cashfree secret configuration status, and PostgreSQL connectivity.
- `POST /api/v1/payments/orders` — Requires Firebase Auth Bearer token. Creates a Razorpay Payment Link / Order or Cashfree PG order and logs `payment_orders` in PostgreSQL.
- `POST /api/v1/payments/verify` — Requires Firebase Auth Bearer token. Verifies Razorpay HMAC-SHA256 payment signatures (or fetches Razorpay/Cashfree API capture status), enforces duplicate UTR rejection (`409 Conflict`), and returns signed verification proof.
- `POST /api/v1/payments/webhook/razorpay` — Verifies `X-Razorpay-Signature` via timing-safe HMAC-SHA256 and records verified captures.
- `POST /api/v1/payments/webhook/cashfree` — Verifies `x-webhook-signature` + `x-webhook-timestamp` via timing-safe HMAC-SHA256.
- `POST /api/v1/payouts/initiate` — Admin-only endpoint (checks Firebase token `email == ADMIN_EMAIL`). Initiates RazorpayX UPI/IMPS payouts (`RAZORPAYX_ACCOUNT_NUMBER`) and updates PostgreSQL payout records.
