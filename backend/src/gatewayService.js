"use strict";

const crypto = require("node:crypto");

const ALLOWED_PROVIDERS = new Set(["RAZORPAY", "CASHFREE"]);
const ALLOWED_MODES = new Set(["DEMO", "REAL"]);

function timingSafeHexEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const normA = a.trim().toLowerCase();
  const normB = b.trim().toLowerCase();
  if (!normA || normA.length !== normB.length) return false;
  const bufA = Buffer.from(normA, "utf8");
  const bufB = Buffer.from(normB, "utf8");
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function verifyRazorpayPaymentSignature({ orderId, paymentId, signature, secret }) {
  if (!orderId || !paymentId || !signature || !secret) return false;
  const expected = crypto
    .createHmac("sha256", secret)
    .update(`${orderId}|${paymentId}`)
    .digest("hex");
  return timingSafeHexEqual(expected, signature);
}

function verifyRazorpayWebhookSignature({ rawBody, signature, webhookSecret }) {
  if (!rawBody || !signature || !webhookSecret) return false;
  const expected = crypto
    .createHmac("sha256", webhookSecret)
    .update(rawBody)
    .digest("hex");
  return timingSafeHexEqual(expected, signature);
}

function verifyCashfreeWebhookSignature({ rawBody, timestamp, signature, secret }) {
  if (!rawBody || !timestamp || !signature || !secret) return false;
  const expected = crypto
    .createHmac("sha256", secret)
    .update(`${timestamp}${rawBody}`)
    .digest("base64");
  const bufA = Buffer.from(expected, "utf8");
  const bufB = Buffer.from(String(signature).trim(), "utf8");
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function sanitizeUtr(value) {
  return String(value || "")
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9_-]/g, "")
    .slice(0, 40);
}

function buildGatewayReceiptToken({ gatewayOrderId, gatewayPaymentId, utrReference, amountInr, secret }) {
  const signingKey = secret || "ephemeral-dev-only-key";
  return crypto
    .createHmac("sha256", signingKey)
    .update(`${gatewayOrderId}:${gatewayPaymentId}:${utrReference}:${amountInr}`)
    .digest("hex");
}

function getCashfreeBaseUrl(envName) {
  return String(envName || "").toUpperCase() === "PRODUCTION"
    ? "https://api.cashfree.com/pg"
    : "https://sandbox.cashfree.com/pg";
}

function getGatewayReadiness(env = process.env) {
  const razorpayConfigured = Boolean(env.RAZORPAY_KEY_ID && env.RAZORPAY_KEY_SECRET);
  const cashfreeConfigured = Boolean(env.CASHFREE_CLIENT_ID && env.CASHFREE_CLIENT_SECRET);
  const postgresConfigured = Boolean(env.DATABASE_URL);
  return {
    razorpayConfigured,
    cashfreeConfigured,
    postgresConfigured,
    razorpayKeyId: env.RAZORPAY_KEY_ID || "",
    cashfreeEnv: String(env.CASHFREE_ENV || "SANDBOX").toUpperCase(),
  };
}

async function createRazorpayOrderAndLink({ amountInr, userId, customerEmail, customerPhone, receipt, env = process.env }) {
  if (!env.RAZORPAY_KEY_ID || !env.RAZORPAY_KEY_SECRET) {
    const err = new Error("Razorpay credentials (RAZORPAY_KEY_ID / RAZORPAY_KEY_SECRET) are not configured on the backend server.");
    err.statusCode = 503;
    throw err;
  }

  const basicAuth = Buffer.from(`${env.RAZORPAY_KEY_ID}:${env.RAZORPAY_KEY_SECRET}`).toString("base64");
  const amountPaise = amountInr * 100;

  const orderResp = await fetch("https://api.razorpay.com/v1/orders", {
    method: "POST",
    headers: {
      Authorization: `Basic ${basicAuth}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      amount: amountPaise,
      currency: "INR",
      receipt,
      notes: { userId, app: "WINPAY" },
    }),
  });
  const orderJson = await orderResp.json();
  if (!orderResp.ok) {
    const err = new Error(orderJson?.error?.description || "Razorpay order creation failed.");
    err.statusCode = 502;
    throw err;
  }

  // Create Razorpay Payment Link so user can complete UPI/Card/Netbanking seamlessly from Android
  let checkoutUrl = "";
  const linkResp = await fetch("https://api.razorpay.com/v1/payment_links", {
    method: "POST",
    headers: {
      Authorization: `Basic ${basicAuth}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      amount: amountPaise,
      currency: "INR",
      description: `WINPAY Wallet Deposit (${receipt})`,
      customer: {
        email: customerEmail || undefined,
        contact: customerPhone || undefined,
      },
      upi_link: false,
      notes: {
        userId,
        razorpayOrderId: orderJson.id,
        receipt,
      },
    }),
  });
  if (linkResp.ok) {
    const linkJson = await linkResp.json();
    checkoutUrl = linkJson.short_url || "";
  }

  return {
    provider: "RAZORPAY",
    gatewayOrderId: orderJson.id,
    amountInr,
    currency: "INR",
    checkoutUrl,
    keyId: env.RAZORPAY_KEY_ID,
  };
}

async function fetchRazorpayPayment({ paymentId, env = process.env }) {
  if (!env.RAZORPAY_KEY_ID || !env.RAZORPAY_KEY_SECRET) {
    const err = new Error("Razorpay credentials are not configured on the backend server.");
    err.statusCode = 503;
    throw err;
  }
  const basicAuth = Buffer.from(`${env.RAZORPAY_KEY_ID}:${env.RAZORPAY_KEY_SECRET}`).toString("base64");
  const resp = await fetch(`https://api.razorpay.com/v1/payments/${encodeURIComponent(paymentId)}`, {
    method: "GET",
    headers: { Authorization: `Basic ${basicAuth}` },
  });
  const data = await resp.json();
  if (!resp.ok) {
    const err = new Error(data?.error?.description || "Unable to fetch payment from Razorpay.");
    err.statusCode = 502;
    throw err;
  }
  return data;
}

async function createCashfreeOrder({ amountInr, userId, customerEmail, customerPhone, receipt, env = process.env }) {
  if (!env.CASHFREE_CLIENT_ID || !env.CASHFREE_CLIENT_SECRET) {
    const err = new Error("Cashfree credentials (CASHFREE_CLIENT_ID / CASHFREE_CLIENT_SECRET) are not configured on the backend server.");
    err.statusCode = 503;
    throw err;
  }
  const baseUrl = getCashfreeBaseUrl(env.CASHFREE_ENV);
  const resp = await fetch(`${baseUrl}/orders`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "x-api-version": "2023-08-01",
      "x-client-id": env.CASHFREE_CLIENT_ID,
      "x-client-secret": env.CASHFREE_CLIENT_SECRET,
    },
    body: JSON.stringify({
      order_id: receipt,
      order_amount: amountInr,
      order_currency: "INR",
      customer_details: {
        customer_id: userId,
        customer_email: customerEmail || "member@winpay.app",
        customer_phone: (customerPhone || "9999999999").replace(/\D/g, "").slice(-10) || "9999999999",
      },
      order_note: "WINPAY Authorized Deposit",
    }),
  });
  const data = await resp.json();
  if (!resp.ok) {
    const err = new Error(data?.message || "Cashfree order creation failed.");
    err.statusCode = 502;
    throw err;
  }

  return {
    provider: "CASHFREE",
    gatewayOrderId: data.order_id,
    paymentSessionId: data.payment_session_id || "",
    amountInr,
    currency: "INR",
    checkoutUrl: data.payments?.url || "",
    keyId: "",
  };
}

async function fetchCashfreeOrderStatus({ orderId, env = process.env }) {
  if (!env.CASHFREE_CLIENT_ID || !env.CASHFREE_CLIENT_SECRET) {
    const err = new Error("Cashfree credentials are not configured on the backend server.");
    err.statusCode = 503;
    throw err;
  }
  const baseUrl = getCashfreeBaseUrl(env.CASHFREE_ENV);
  const resp = await fetch(`${baseUrl}/orders/${encodeURIComponent(orderId)}`, {
    method: "GET",
    headers: {
      "x-api-version": "2023-08-01",
      "x-client-id": env.CASHFREE_CLIENT_ID,
      "x-client-secret": env.CASHFREE_CLIENT_SECRET,
    },
  });
  const data = await resp.json();
  if (!resp.ok) {
    const err = new Error(data?.message || "Unable to fetch Cashfree order status.");
    err.statusCode = 502;
    throw err;
  }
  return data;
}

async function initiateRazorpayXPayout({ amountInr, payoutMethod, upiId, bankAccountNumber, bankIfsc, accountHolderName, referenceId, env = process.env }) {
  if (!env.RAZORPAY_KEY_ID || !env.RAZORPAY_KEY_SECRET || !env.RAZORPAYX_ACCOUNT_NUMBER) {
    const err = new Error("RazorpayX Payout credentials (RAZORPAYX_ACCOUNT_NUMBER) are not configured on the backend server.");
    err.statusCode = 503;
    throw err;
  }
  const basicAuth = Buffer.from(`${env.RAZORPAY_KEY_ID}:${env.RAZORPAY_KEY_SECRET}`).toString("base64");
  const fundAccount =
    payoutMethod === "UPI"
      ? { account_type: "vpa", vpa: { address: upiId } }
      : {
          account_type: "bank_account",
          bank_account: {
            name: accountHolderName,
            ifsc: bankIfsc,
            account_number: bankAccountNumber,
          },
        };

  const resp = await fetch("https://api.razorpay.com/v1/payouts", {
    method: "POST",
    headers: {
      Authorization: `Basic ${basicAuth}`,
      "Content-Type": "application/json",
      "X-Payout-Idempotency": referenceId,
    },
    body: JSON.stringify({
      account_number: env.RAZORPAYX_ACCOUNT_NUMBER,
      amount: amountInr * 100,
      currency: "INR",
      mode: payoutMethod === "UPI" ? "UPI" : "IMPS",
      purpose: "payout",
      fund_account: {
        ...fundAccount,
        contact: {
          name: accountHolderName || "WINPAY Member",
          type: "customer",
        },
      },
      queue_if_low_balance: false,
      reference_id: referenceId,
    }),
  });
  const data = await resp.json();
  if (!resp.ok) {
    const err = new Error(data?.error?.description || "RazorpayX payout initiation failed.");
    err.statusCode = 502;
    throw err;
  }
  return {
    gatewayPayoutId: data.id,
    status: data.status,
    utr: data.utr || referenceId,
  };
}

/**
 * Verifies a Firebase ID Token against Google's public JWKS (RS256) without requiring extra npm dependencies.
 */
let cachedJwks = { keys: null, expiresAt: 0 };

async function fetchGooglePublicKeys() {
  if (cachedJwks.keys && Date.now() < cachedJwks.expiresAt) {
    return cachedJwks.keys;
  }
  const resp = await fetch(
    "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com"
  );
  if (!resp.ok) {
    throw new Error("Failed to fetch Firebase Auth public certificates.");
  }
  const keys = await resp.json();
  cachedJwks = { keys, expiresAt: Date.now() + 3600_000 };
  return keys;
}

async function verifyFirebaseIdToken(idToken, projectId) {
  if (!idToken || typeof idToken !== "string") {
    const err = new Error("Missing Bearer authentication token.");
    err.statusCode = 401;
    throw err;
  }
  const parts = idToken.split(".");
  if (parts.length !== 3) {
    const err = new Error("Malformed JWT token.");
    err.statusCode = 401;
    throw err;
  }
  const [headerB64, payloadB64, sigB64] = parts;
  const header = JSON.parse(Buffer.from(headerB64, "base64url").toString("utf8"));
  const payload = JSON.parse(Buffer.from(payloadB64, "base64url").toString("utf8"));

  if (header.alg !== "RS256" || !header.kid) {
    const err = new Error("Unsupported token signing algorithm.");
    err.statusCode = 401;
    throw err;
  }
  const certs = await fetchGooglePublicKeys();
  const certPem = certs[header.kid];
  if (!certPem) {
    const err = new Error("Unknown Firebase token key ID.");
    err.statusCode = 401;
    throw err;
  }

  const verifier = crypto.createVerify("RSA-SHA256");
  verifier.update(`${headerB64}.${payloadB64}`);
  const isValidSig = verifier.verify(certPem, Buffer.from(sigB64, "base64url"));
  if (!isValidSig) {
    const err = new Error("Invalid Firebase token signature.");
    err.statusCode = 401;
    throw err;
  }

  const nowSec = Math.floor(Date.now() / 1000);
  if (payload.exp <= nowSec || payload.iat > nowSec + 300) {
    const err = new Error("Firebase token expired or invalid issue time.");
    err.statusCode = 401;
    throw err;
  }
  if (projectId && (payload.aud !== projectId || payload.iss !== `https://securetoken.google.com/${projectId}`)) {
    const err = new Error("Firebase token project mismatch.");
    err.statusCode = 401;
    throw err;
  }
  if (!payload.sub) {
    const err = new Error("Firebase token missing user subject.");
    err.statusCode = 401;
    throw err;
  }

  return {
    uid: payload.sub,
    email: payload.email || "",
    emailVerified: Boolean(payload.email_verified),
  };
}

module.exports = {
  ALLOWED_MODES,
  ALLOWED_PROVIDERS,
  buildGatewayReceiptToken,
  createCashfreeOrder,
  createRazorpayOrderAndLink,
  fetchCashfreeOrderStatus,
  fetchRazorpayPayment,
  getGatewayReadiness,
  initiateRazorpayXPayout,
  sanitizeUtr,
  timingSafeHexEqual,
  verifyCashfreeWebhookSignature,
  verifyFirebaseIdToken,
  verifyRazorpayPaymentSignature,
  verifyRazorpayWebhookSignature,
};
