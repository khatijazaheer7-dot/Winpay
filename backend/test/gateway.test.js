"use strict";

const { test } = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const {
  getGatewayReadiness,
  sanitizeUtr,
  verifyCashfreeWebhookSignature,
  verifyRazorpayPaymentSignature,
  verifyRazorpayWebhookSignature,
} = require("../src/gatewayService");

test("Razorpay HMAC-SHA256 payment signature verification accepts valid signature and rejects tampered order/payment", () => {
  const secret = "test_rzp_secret_12345";
  const orderId = "order_WinPay001";
  const paymentId = "pay_WinPay999";
  const validSig = crypto
    .createHmac("sha256", secret)
    .update(`${orderId}|${paymentId}`)
    .digest("hex");

  assert.equal(
    verifyRazorpayPaymentSignature({ orderId, paymentId, signature: validSig, secret }),
    true
  );
  assert.equal(
    verifyRazorpayPaymentSignature({ orderId, paymentId: "pay_Tampered", signature: validSig, secret }),
    false
  );
  assert.equal(
    verifyRazorpayPaymentSignature({ orderId, paymentId, signature: "bad_sig", secret }),
    false
  );
});

test("Razorpay and Cashfree webhook HMAC signatures verify timing-safely", () => {
  const rzpWebhookSecret = "whsec_test_999";
  const rawBody = JSON.stringify({ event: "payment.captured", payload: { payment: { entity: { id: "pay_1" } } } });
  const rzpSig = crypto.createHmac("sha256", rzpWebhookSecret).update(rawBody).digest("hex");

  assert.equal(
    verifyRazorpayWebhookSignature({ rawBody, signature: rzpSig, webhookSecret: rzpWebhookSecret }),
    true
  );
  assert.equal(
    verifyRazorpayWebhookSignature({ rawBody, signature: rzpSig.replace(/^./, "0"), webhookSecret: rzpWebhookSecret }),
    false
  );

  const cfSecret = "cf_secret_abc";
  const ts = "1734100000";
  const cfSig = crypto.createHmac("sha256", cfSecret).update(`${ts}${rawBody}`).digest("base64");
  assert.equal(
    verifyCashfreeWebhookSignature({ rawBody, timestamp: ts, signature: cfSig, secret: cfSecret }),
    true
  );
  assert.equal(
    verifyCashfreeWebhookSignature({ rawBody, timestamp: "1734100001", signature: cfSig, secret: cfSecret }),
    false
  );
});

test("Gateway readiness & UTR sanitization protect against invalid inputs and missing secrets", () => {
  assert.equal(sanitizeUtr(" utr-12345$#@ "), "UTR-12345");
  const readiness = getGatewayReadiness({});
  assert.equal(readiness.razorpayConfigured, false);
  assert.equal(readiness.cashfreeConfigured, false);
  assert.equal(readiness.postgresConfigured, false);
});
