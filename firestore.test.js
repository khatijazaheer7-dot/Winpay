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
const ADMIN_UID = "admin_uid_789";
const ADMIN_EMAIL = "khatijazaheer7@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function baseUserPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    customerCode: "WPALICE1",
    displayName: "Alice Member",
    email: "alice@example.com",
    phoneNumber: "",
    phoneVerified: false,
    profileCompleted: false,
    referralCode: "WINALICE1",
    referredByCode: "",
    joiningBonusClaimed: false,
    accountStatus: "ACTIVE",
    demoAvailableBalance: 0,
    demoPendingBalance: 0,
    demoBonusBalance: 0,
    realAvailableBalance: 0,
    realPendingBalance: 0,
    upiId: "",
    bankAccountHolder: "",
    bankAccountNumber: "",
    bankIfsc: "",
    bankName: "",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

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

test("Unauthenticated users are denied across all WINPAY collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("deposits").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("withdrawals").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("transactions").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("app_config").doc("settings").get());
  await assertFails(unauthDb.collection("audit_logs").get());
});

test("User profile creation enforces zero initial balances and rejects inflated balances", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(baseUserPayload(ALICE_UID))
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(
      baseUserPayload(ALICE_UID, { demoAvailableBalance: 10000 })
    )
  );

  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set(baseUserPayload(BOB_UID))
  );
});

test("Phone verification + ₹200 joining bonus claim succeeds once and rejects over-claiming", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(baseUserPayload(ALICE_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Over-claiming 5000 when default limit is 200 must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Member",
      phoneNumber: "+919876543210",
      phoneVerified: true,
      profileCompleted: true,
      referredByCode: "",
      joiningBonusClaimed: true,
      demoBonusBalance: 5000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Claiming valid ₹200 bonus succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Member",
      phoneNumber: "+919876543210",
      phoneVerified: true,
      profileCompleted: true,
      referredByCode: "",
      joiningBonusClaimed: true,
      demoBonusBalance: 200,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Order placement enforces exact package price and 1.5x pending reward math", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(
      baseUserPayload(ALICE_UID, {
        phoneVerified: true,
        profileCompleted: true,
        joiningBonusClaimed: true,
        demoBonusBalance: 200,
      })
    );
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Valid ₹100 -> ₹150 order update + order doc
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      demoAvailableBalance: 0,
      demoBonusBalance: 100,
      demoPendingBalance: 150,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("orders").doc("order_1").set({
      userId: ALICE_UID,
      userDisplayName: "Alice Member",
      packagePrice: 100,
      rewardAmount: 150,
      paidFromAvailable: 0,
      paidFromBonus: 100,
      status: "ACTIVE",
      balanceMode: "DEMO",
      backingSource: "DEMO_PROMO_POOL",
      adminNote: "",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Tampered reward amount (₹100 -> ₹999) must fail
  await assertFails(
    aliceDb.collection("orders").doc("order_bad").set({
      userId: ALICE_UID,
      userDisplayName: "Alice Member",
      packagePrice: 100,
      rewardAmount: 999,
      paidFromAvailable: 0,
      paidFromBonus: 100,
      status: "ACTIVE",
      balanceMode: "DEMO",
      backingSource: "DEMO_PROMO_POOL",
      adminNote: "",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Deposit requests block pre-approved status and duplicate UTRs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // User cannot create pre-approved deposit
  await assertFails(
    aliceDb.collection("deposits").doc("dep_bad").set({
      userId: ALICE_UID,
      userDisplayName: "Alice",
      amount: 500,
      upiApp: "GPAY",
      merchantUpiId: "winpay@upi",
      utrReference: "UTR123456789",
      paymentOrderRef: "WPDEP111",
      gatewayVerificationStatus: "VERIFIED",
      status: "APPROVED",
      balanceMode: "DEMO",
      rejectionReason: "",
      reviewedBy: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid pending deposit + UTR registry
  await assertSucceeds(
    aliceDb.collection("utr_registry").doc("UTR123456789").set({
      utrReference: "UTR123456789",
      userId: ALICE_UID,
      depositId: "dep_1",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("deposits").doc("dep_1").set({
      userId: ALICE_UID,
      userDisplayName: "Alice",
      amount: 500,
      upiApp: "GPAY",
      merchantUpiId: "winpay@upi",
      utrReference: "UTR123456789",
      paymentOrderRef: "WPDEP111",
      gatewayVerificationStatus: "AWAITING_SERVER_VERIFICATION",
      status: "PENDING",
      balanceMode: "DEMO",
      rejectionReason: "",
      reviewedBy: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Duplicate UTR by Bob must fail
  await assertFails(
    bobDb.collection("utr_registry").doc("UTR123456789").set({
      utrReference: "UTR123456789",
      userId: BOB_UID,
      depositId: "dep_2",
      createdAt: now,
    })
  );
});

test("Cross-user isolation and admin privilege enforcement", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set(baseUserPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  // Cross-user read/list denied
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("orders").where("userId", "==", BOB_UID).get());

  // Non-admin and unverified email spoof denied from admin config & audit logs
  await assertFails(aliceDb.collection("app_config").doc("admin_security").get());
  await assertFails(spoofedAdminDb.collection("app_config").doc("admin_security").get());
  await assertFails(spoofedAdminDb.collection("audit_logs").get());

  // Verified bootstrapped admin succeeds
  await assertSucceeds(
    realAdminDb.collection("app_config").doc("settings").set({
      joiningBonusAmount: 200,
      referralRewardAmount: 500,
      joiningBonusEnabled: true,
      referralEnabled: true,
      merchantUpiId: "winpay.merchant@upi",
      merchantName: "WINPAY Demo",
      rewardPoolBalance: 500000,
      realMoneyEnabled: false,
      businessModelVerified: false,
      paymentGatewayVerified: false,
      legalComplianceVerified: false,
      minWithdrawalAmount: 100,
      updatedBy: ADMIN_UID,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    realAdminDb.collection("audit_logs").doc("log_1").set({
      actorUserId: ADMIN_UID,
      actorEmail: ADMIN_EMAIL,
      action: "CONFIG_UPDATED",
      targetType: "APP_CONFIG",
      targetId: "settings",
      details: "Initial settings saved",
      createdAt: now,
    })
  );
});

test("Real-money orders are blocked when disabled and allowed atomically when enabled with gateway deposit metadata", async () => {
  const now = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(
      baseUserPayload(ALICE_UID, {
        phoneVerified: true,
        profileCompleted: true,
        joiningBonusClaimed: true,
        realAvailableBalance: 1000,
      })
    );
    await ctx.firestore().collection("app_config").doc("settings").set({
      joiningBonusAmount: 200,
      referralRewardAmount: 500,
      joiningBonusEnabled: true,
      referralEnabled: true,
      merchantUpiId: "winpay.merchant@upi",
      merchantName: "WINPAY",
      rewardPoolBalance: 500000,
      realMoneyEnabled: false,
      businessModelVerified: false,
      paymentGatewayVerified: false,
      legalComplianceVerified: false,
      minWithdrawalAmount: 100,
      gatewayProvider: "RAZORPAY",
      gatewayBackendUrl: "https://api.winpay.example.com",
      razorpayKeyId: "rzp_test_12345",
      updatedBy: ADMIN_UID,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Blocked while realMoneyEnabled is false
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      realAvailableBalance: 500,
      realPendingBalance: 750,
      updatedAt: now,
    })
  );

  // Client can never directly inflate realAvailableBalance
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      realAvailableBalance: 50000,
      realPendingBalance: 0,
      updatedAt: now,
    })
  );

  // Enable realMoneyEnabled as Admin
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("app_config").doc("settings").update({
      realMoneyEnabled: true,
      businessModelVerified: true,
      paymentGatewayVerified: true,
      legalComplianceVerified: true,
    });
  });

  // Now atomic ₹500 -> ₹750 REAL order succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      realAvailableBalance: 500,
      realPendingBalance: 750,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("orders").doc("real_order_1").set({
      userId: ALICE_UID,
      userDisplayName: "Alice Member",
      packagePrice: 500,
      rewardAmount: 750,
      paidFromAvailable: 500,
      paidFromBonus: 0,
      status: "ACTIVE",
      balanceMode: "REAL",
      backingSource: "VERIFIED_REWARD_POOL",
      adminNote: "Razorpay gateway funded",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Gateway-verified deposit request enters as PENDING for settlement
  await assertSucceeds(
    aliceDb.collection("deposits").doc("dep_rzp_1").set({
      userId: ALICE_UID,
      userDisplayName: "Alice Member",
      amount: 1000,
      upiApp: "RAZORPAY_CHECKOUT",
      merchantUpiId: "winpay.merchant@upi",
      utrReference: "UTR987654321",
      paymentOrderRef: "WPDEP9999",
      gatewayProvider: "RAZORPAY",
      gatewayOrderId: "order_RzpTest123",
      gatewayPaymentId: "pay_RzpTest456",
      gatewaySignature: "sig_abcdef123456",
      gatewayVerificationStatus: "BACKEND_VERIFIED",
      status: "PENDING",
      balanceMode: "REAL",
      rejectionReason: "",
      reviewedBy: "",
      createdAt: now,
      updatedAt: now,
    })
  );
});

