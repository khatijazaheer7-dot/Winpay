-- WINPAY Production PostgreSQL Schema
-- Execute via: psql "$DATABASE_URL" -f backend/schema.sql

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE IF NOT EXISTS users (
  id VARCHAR(128) PRIMARY KEY,
  customer_code VARCHAR(24) UNIQUE NOT NULL,
  display_name VARCHAR(60) NOT NULL,
  email VARCHAR(120) UNIQUE NOT NULL,
  phone_number VARCHAR(20),
  phone_verified BOOLEAN NOT NULL DEFAULT FALSE,
  referral_code VARCHAR(20) UNIQUE NOT NULL,
  referred_by_code VARCHAR(20),
  joining_bonus_claimed BOOLEAN NOT NULL DEFAULT FALSE,
  account_status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' CHECK (account_status IN ('ACTIVE', 'SUSPENDED')),
  demo_available_balance BIGINT NOT NULL DEFAULT 0 CHECK (demo_available_balance >= 0),
  demo_pending_balance BIGINT NOT NULL DEFAULT 0 CHECK (demo_pending_balance >= 0),
  demo_bonus_balance BIGINT NOT NULL DEFAULT 0 CHECK (demo_bonus_balance >= 0),
  real_available_balance BIGINT NOT NULL DEFAULT 0 CHECK (real_available_balance >= 0),
  real_pending_balance BIGINT NOT NULL DEFAULT 0 CHECK (real_pending_balance >= 0),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS payment_orders (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id VARCHAR(128) NOT NULL,
  provider VARCHAR(20) NOT NULL CHECK (provider IN ('RAZORPAY', 'CASHFREE', 'MANUAL_UPI')),
  gateway_order_id VARCHAR(80) UNIQUE NOT NULL,
  gateway_payment_id VARCHAR(80) UNIQUE,
  utr_reference VARCHAR(40) UNIQUE,
  amount_inr BIGINT NOT NULL CHECK (amount_inr >= 10 AND amount_inr <= 500000),
  balance_mode VARCHAR(8) NOT NULL DEFAULT 'DEMO' CHECK (balance_mode IN ('DEMO', 'REAL')),
  checkout_url TEXT,
  upi_intent_uri TEXT,
  status VARCHAR(32) NOT NULL DEFAULT 'CREATED' CHECK (status IN ('CREATED', 'PAID_VERIFIED', 'FAILED', 'EXPIRED')),
  verified_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS deposits (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id VARCHAR(128) NOT NULL,
  amount_inr BIGINT NOT NULL CHECK (amount_inr >= 10),
  provider VARCHAR(20) NOT NULL CHECK (provider IN ('RAZORPAY', 'CASHFREE', 'MANUAL_UPI')),
  gateway_order_id VARCHAR(80),
  gateway_payment_id VARCHAR(80) UNIQUE,
  utr_reference VARCHAR(40) UNIQUE NOT NULL,
  balance_mode VARCHAR(8) NOT NULL DEFAULT 'DEMO' CHECK (balance_mode IN ('DEMO', 'REAL')),
  gateway_verification_status VARCHAR(32) NOT NULL DEFAULT 'AWAITING_SERVER_VERIFICATION',
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
  reviewed_by VARCHAR(128),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS orders (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id VARCHAR(128) NOT NULL,
  package_price BIGINT NOT NULL CHECK (package_price IN (100, 200, 500, 1000, 2000, 5000, 10000)),
  reward_amount BIGINT NOT NULL CHECK (reward_amount = (package_price * 3) / 2),
  balance_mode VARCHAR(8) NOT NULL DEFAULT 'DEMO' CHECK (balance_mode IN ('DEMO', 'REAL')),
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'COMPLETED', 'CANCELLED')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS withdrawals (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id VARCHAR(128) NOT NULL,
  amount_inr BIGINT NOT NULL CHECK (amount_inr >= 100),
  payout_method VARCHAR(20) NOT NULL CHECK (payout_method IN ('UPI', 'BANK_TRANSFER')),
  upi_id VARCHAR(100),
  bank_account_number VARCHAR(30),
  bank_ifsc VARCHAR(20),
  balance_mode VARCHAR(8) NOT NULL DEFAULT 'DEMO' CHECK (balance_mode IN ('DEMO', 'REAL')),
  gateway_provider VARCHAR(20),
  gateway_payout_id VARCHAR(80) UNIQUE,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
  payout_reference VARCHAR(60),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS wallet_transactions (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id VARCHAR(128) NOT NULL,
  tx_type VARCHAR(24) NOT NULL,
  direction VARCHAR(8) NOT NULL CHECK (direction IN ('CREDIT', 'DEBIT')),
  amount BIGINT NOT NULL CHECK (amount >= 0),
  balance_bucket VARCHAR(24) NOT NULL CHECK (balance_bucket IN ('DEMO_AVAILABLE', 'DEMO_PENDING', 'DEMO_BONUS', 'REAL_AVAILABLE', 'REAL_PENDING')),
  status VARCHAR(16) NOT NULL CHECK (status IN ('COMPLETED', 'PENDING', 'REJECTED')),
  reference_id VARCHAR(80) NOT NULL,
  description TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS audit_logs (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  actor_user_id VARCHAR(128) NOT NULL,
  actor_email VARCHAR(120),
  action VARCHAR(60) NOT NULL,
  target_type VARCHAR(40) NOT NULL,
  target_id VARCHAR(128) NOT NULL,
  details TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_payment_orders_user ON payment_orders(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_deposits_user ON deposits(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_withdrawals_user ON withdrawals(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_wallet_tx_user ON wallet_transactions(user_id, created_at DESC);
