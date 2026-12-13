"use strict";

const http = require("node:http");
const {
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
  verifyCashfreeWebhookSignature,
  verifyFirebaseIdToken,
  verifyRazorpayPaymentSignature,
  verifyRazorpayWebhookSignature,
} = require("./gatewayService");

let pgPool = null;
function getPgPool() {
  if (pgPool || !process.env.DATABASE_URL) return pgPool;
  const { Pool } = require("pg");
  pgPool = new Pool({ connectionString: process.env.DATABASE_URL });
  return pgPool;
}

function sendJson(res, statusCode, payload, extraHeaders = {}) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    ...extraHeaders,
  });
  res.end(body);
}

function readRawBody(req, maxBytes = 1_048_576) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > maxBytes) {
        const err = new Error("Payload too large.");
        err.statusCode = 413;
        reject(err);
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => resolve(Buffer.concat(chunks).toString("utf8")));
    req.on("error", reject);
  });
}

function extractBearerToken(req) {
  const auth = req.headers.authorization || "";
  if (!auth.startsWith("Bearer ")) return "";
  return auth.slice(7).trim();
}

async function handleRequest(req, res) {
  const url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
  const path = url.pathname;
  const method = (req.method || "GET").toUpperCase();

  try {
    if (method === "GET" && path === "/api/v1/health") {
      return sendJson(res, 200, {
        ok: true,
        service: "winpay-payment-gateway",
        ...getGatewayReadiness(process.env),
      });
    }

    // Webhook endpoints use raw body HMAC verification (no Firebase Bearer header)
    if (method === "POST" && path === "/api/v1/payments/webhook/razorpay") {
      const rawBody = await readRawBody(req);
      const signature = req.headers["x-razorpay-signature"];
      if (
        !verifyRazorpayWebhookSignature({
          rawBody,
          signature,
          webhookSecret: process.env.RAZORPAY_WEBHOOK_SECRET,
        })
      ) {
        return sendJson(res, 401, { error: "Invalid Razorpay webhook signature." });
      }
      const event = JSON.parse(rawBody);
      const payment = event?.payload?.payment?.entity;
      const pool = getPgPool();
      if (pool && payment?.order_id && event.event === "payment.captured") {
        await pool.query(
          `UPDATE payment_orders
           SET status = 'PAID_VERIFIED', gateway_payment_id = $1, utr_reference = $2, verified_at = NOW(), updated_at = NOW()
           WHERE gateway_order_id = $3 AND status <> 'PAID_VERIFIED'`,
          [payment.id, sanitizeUtr(payment.acquirer_data?.rrn || payment.id), payment.order_id]
        );
      }
      return sendJson(res, 200, { received: true });
    }

    if (method === "POST" && path === "/api/v1/payments/webhook/cashfree") {
      const rawBody = await readRawBody(req);
      const signature = req.headers["x-webhook-signature"];
      const timestamp = req.headers["x-webhook-timestamp"];
      if (
        !verifyCashfreeWebhookSignature({
          rawBody,
          timestamp,
          signature,
          secret: process.env.CASHFREE_WEBHOOK_SECRET || process.env.CASHFREE_CLIENT_SECRET,
        })
      ) {
        return sendJson(res, 401, { error: "Invalid Cashfree webhook signature." });
      }
      const event = JSON.parse(rawBody);
      const orderId = event?.data?.order?.order_id;
      const paymentId = event?.data?.payment?.cf_payment_id;
      const pool = getPgPool();
      if (pool && orderId && event.type === "PAYMENT_SUCCESS_WEBHOOK") {
        await pool.query(
          `UPDATE payment_orders
           SET status = 'PAID_VERIFIED', gateway_payment_id = $1, utr_reference = $2, verified_at = NOW(), updated_at = NOW()
           WHERE gateway_order_id = $3 AND status <> 'PAID_VERIFIED'`,
          [String(paymentId || ""), sanitizeUtr(event?.data?.payment?.bank_reference || paymentId), orderId]
        );
      }
      return sendJson(res, 200, { received: true });
    }

    // All customer & admin routes require verified Firebase ID token
    const token = extractBearerToken(req);
    const actor = await verifyFirebaseIdToken(token, process.env.FIREBASE_PROJECT_ID);

    if (method === "POST" && path === "/api/v1/payments/orders") {
      const body = JSON.parse(await readRawBody(req));
      const amountInr = Number(body.amountInr);
      const provider = String(body.provider || "RAZORPAY").toUpperCase();
      const balanceMode = String(body.balanceMode || "DEMO").toUpperCase();

      if (!Number.isInteger(amountInr) || amountInr < 10 || amountInr > 500000) {
        return sendJson(res, 400, { error: "amountInr must be an integer between 10 and 500000." });
      }
      if (!ALLOWED_PROVIDERS.has(provider)) {
        return sendJson(res, 400, { error: "provider must be RAZORPAY or CASHFREE." });
      }
      if (!ALLOWED_MODES.has(balanceMode)) {
        return sendJson(res, 400, { error: "balanceMode must be DEMO or REAL." });
      }

      const receipt = sanitizeUtr(body.receiptRef || `WP${Date.now()}`);
      const orderResult =
        provider === "RAZORPAY"
          ? await createRazorpayOrderAndLink({
              amountInr,
              userId: actor.uid,
              customerEmail: actor.email,
              customerPhone: body.customerPhone,
              receipt,
            })
          : await createCashfreeOrder({
              amountInr,
              userId: actor.uid,
              customerEmail: actor.email,
              customerPhone: body.customerPhone,
              receipt,
            });

      const pool = getPgPool();
      if (pool) {
        await pool.query(
          `INSERT INTO payment_orders (user_id, provider, gateway_order_id, amount_inr, balance_mode, checkout_url, status)
           VALUES ($1, $2, $3, $4, $5, $6, 'CREATED')`,
          [actor.uid, provider, orderResult.gatewayOrderId, amountInr, balanceMode, orderResult.checkoutUrl || null]
        );
      }

      return sendJson(res, 201, orderResult);
    }

    if (method === "POST" && path === "/api/v1/payments/verify") {
      const body = JSON.parse(await readRawBody(req));
      const provider = String(body.provider || "RAZORPAY").toUpperCase();
      const gatewayOrderId = String(body.gatewayOrderId || "").trim();
      const gatewayPaymentId = String(body.gatewayPaymentId || "").trim();
      const gatewaySignature = String(body.gatewaySignature || "").trim();
      const amountInr = Number(body.amountInr);
      let utrReference = sanitizeUtr(body.utrReference || "");

      if (!ALLOWED_PROVIDERS.has(provider) || !gatewayOrderId) {
        return sendJson(res, 400, { error: "Valid provider and gatewayOrderId are required." });
      }

      const pool = getPgPool();
      if (pool && utrReference) {
        const dup = await pool.query(
          `SELECT id FROM deposits WHERE utr_reference = $1 LIMIT 1`,
          [utrReference]
        );
        if (dup.rowCount > 0) {
          return sendJson(res, 409, { error: "Duplicate UTR reference already verified." });
        }
      }

      let verified = false;
      let resolvedPaymentId = gatewayPaymentId;
      let verificationSource = "";

      if (provider === "RAZORPAY") {
        if (gatewaySignature && gatewayPaymentId) {
          const sigOk = verifyRazorpayPaymentSignature({
            orderId: gatewayOrderId,
            paymentId: gatewayPaymentId,
            signature: gatewaySignature,
            secret: process.env.RAZORPAY_KEY_SECRET,
          });
          if (!sigOk) {
            return sendJson(res, 400, { error: "Invalid Razorpay payment signature." });
          }
          verified = true;
          verificationSource = "RAZORPAY_HMAC_SIGNATURE";
        } else if (gatewayPaymentId) {
          const payment = await fetchRazorpayPayment({ paymentId: gatewayPaymentId });
          if (payment.order_id !== gatewayOrderId || payment.status !== "captured") {
            return sendJson(res, 400, { error: `Razorpay payment status is '${payment.status}', expected 'captured'.` });
          }
          if (Number.isInteger(amountInr) && payment.amount !== amountInr * 100) {
            return sendJson(res, 400, { error: "Razorpay payment amount mismatch." });
          }
          verified = true;
          resolvedPaymentId = payment.id;
          utrReference = utrReference || sanitizeUtr(payment.acquirer_data?.rrn || payment.id);
          verificationSource = "RAZORPAY_SERVER_API";
        }
      } else if (provider === "CASHFREE") {
        const cfOrder = await fetchCashfreeOrderStatus({ orderId: gatewayOrderId });
        if (cfOrder.order_status !== "PAID") {
          return sendJson(res, 400, { error: `Cashfree order status is '${cfOrder.order_status}', expected 'PAID'.` });
        }
        verified = true;
        resolvedPaymentId = resolvedPaymentId || String(cfOrder.cf_order_id || gatewayOrderId);
        utrReference = utrReference || sanitizeUtr(resolvedPaymentId);
        verificationSource = "CASHFREE_SERVER_API";
      }

      if (!verified) {
        return sendJson(res, 400, { error: "Unable to verify payment with gateway. Provide a valid Payment ID or Signature." });
      }

      const finalUtr = utrReference || sanitizeUtr(resolvedPaymentId || gatewayOrderId);
      const serverProof = buildGatewayReceiptToken({
        gatewayOrderId,
        gatewayPaymentId: resolvedPaymentId || gatewayOrderId,
        utrReference: finalUtr,
        amountInr: Number.isInteger(amountInr) ? amountInr : 0,
        secret: process.env.RAZORPAY_KEY_SECRET || process.env.CASHFREE_CLIENT_SECRET,
      });

      if (pool) {
        await pool.query(
          `UPDATE payment_orders
           SET status = 'PAID_VERIFIED', gateway_payment_id = $1, utr_reference = $2, verified_at = NOW(), updated_at = NOW()
           WHERE gateway_order_id = $3`,
          [resolvedPaymentId || gatewayOrderId, finalUtr, gatewayOrderId]
        );
      }

      return sendJson(res, 200, {
        verified: true,
        provider,
        gatewayOrderId,
        gatewayPaymentId: resolvedPaymentId || gatewayOrderId,
        utrReference: finalUtr,
        gatewayVerificationStatus: "BACKEND_VERIFIED",
        verificationSource,
        serverProof,
      });
    }

    if (method === "POST" && path === "/api/v1/payouts/initiate") {
      const adminEmail = (process.env.ADMIN_EMAIL || "").toLowerCase();
      if (!actor.emailVerified || !adminEmail || actor.email.toLowerCase() !== adminEmail) {
        return sendJson(res, 403, { error: "Admin role required to initiate payouts." });
      }
      const body = JSON.parse(await readRawBody(req));
      const amountInr = Number(body.amountInr);
      const payoutMethod = String(body.payoutMethod || "UPI").toUpperCase();
      const referenceId = sanitizeUtr(body.referenceId || `WPPAY${Date.now()}`);

      if (!Number.isInteger(amountInr) || amountInr < 100) {
        return sendJson(res, 400, { error: "Minimum payout amount is ₹100." });
      }
      const payout = await initiateRazorpayXPayout({
        amountInr,
        payoutMethod,
        upiId: body.upiId,
        bankAccountNumber: body.bankAccountNumber,
        bankIfsc: body.bankIfsc,
        accountHolderName: body.accountHolderName,
        referenceId,
      });
      return sendJson(res, 200, payout);
    }

    return sendJson(res, 404, { error: "Route not found." });
  } catch (err) {
    const status = err.statusCode || 500;
    return sendJson(res, status, { error: err.message || "Internal server error." });
  }
}

if (require.main === module) {
  const port = Number(process.env.PORT || 8080);
  const server = http.createServer(handleRequest);
  server.listen(port, () => {
    console.log(`WINPAY Payment Gateway server listening on port ${port}`);
  });
}

module.exports = { handleRequest };
