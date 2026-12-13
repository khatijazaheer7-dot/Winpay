package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.AdminRole
import com.example.data.model.AdminSecurity
import com.example.data.model.AppConfig
import com.example.data.model.AuditLog
import com.example.data.model.DepositRequest
import com.example.data.model.OrderRecord
import com.example.data.model.ReferralRecord
import com.example.data.model.UserProfile
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.util.SecurityUtils
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.snapshots
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AdminRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireAdminActor(): Pair<String, String> {
    val user = auth.currentUser ?: error("User must be signed in.")
    return user.uid to (user.email ?: "admin@winpay.app")
  }

  suspend fun checkHasAdminPrivilege(): Boolean {
    val user = auth.currentUser ?: return false
    if (user.isEmailVerified && user.email == BOOTSTRAPPED_ADMIN_EMAIL) {
      return true
    }
    return try {
      val doc = db.collection("admins").document(user.uid).get().await()
      doc.exists() && (doc.getBoolean("active") == true)
    } catch (_: Exception) {
      false
    }
  }

  fun observeAdminSecurity(): Flow<AdminSecurity?> = flow {
    val (uid, _) = requireAdminActor()
    val path = "app_config/admin_security"
    emitAll(
      db.collection("app_config").document("admin_security")
        .snapshots()
        .map { snap ->
          if (snap.exists()) {
            snap.toObject(
              AdminSecurity::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          } else {
            null
          }
        }
        .catch { error ->
          logAndRethrowIfNeeded(error, OperationType.GET, path, uid)
          throw error
        }
    )
  }

  suspend fun setupAdminPassword(newPassword: String): Result<Unit> {
    var docPath = "app_config/admin_security"
    return try {
      val (uid, email) = requireAdminActor()
      require(newPassword.length >= 6) { "Admin password must be at least 6 characters." }
      val salt = SecurityUtils.generateSalt()
      val hash = SecurityUtils.hashPassword(newPassword, salt)
      val ref = db.collection("app_config").document("admin_security")
      docPath = ref.path
      db.runBatch { batch ->
          batch.set(
            ref,
            mapOf(
              "passwordHash" to hash,
              "passwordSalt" to salt,
              "configuredByUid" to uid,
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          appendAudit(batch, uid, email, "ADMIN_PASSWORD_SET", "ADMIN_SECURITY", "admin_security", "Admin dashboard password configured")
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  fun verifyAdminPassword(password: String, security: AdminSecurity): Boolean {
    return SecurityUtils.verifyPassword(password, security.passwordSalt, security.passwordHash)
  }

  fun observeAllUsers(): Flow<List<UserProfile>> = observeAdminList("users", UserProfile::class.java) {
    it.createdAt ?: Timestamp(0, 0)
  }

  fun observeAllOrders(): Flow<List<OrderRecord>> = observeAdminList("orders", OrderRecord::class.java) {
    it.createdAt ?: Timestamp(0, 0)
  }

  fun observeAllDeposits(): Flow<List<DepositRequest>> = observeAdminList("deposits", DepositRequest::class.java) {
    it.createdAt ?: Timestamp(0, 0)
  }

  fun observeAllWithdrawals(): Flow<List<WithdrawalRequest>> = observeAdminList("withdrawals", WithdrawalRequest::class.java) {
    it.createdAt ?: Timestamp(0, 0)
  }

  fun observeAllReferrals(): Flow<List<ReferralRecord>> = observeAdminList("referrals", ReferralRecord::class.java) {
    it.createdAt ?: Timestamp(0, 0)
  }

  fun observeAllTransactions(): Flow<List<WalletTransaction>> = observeAdminList("transactions", WalletTransaction::class.java) {
    it.createdAt ?: Timestamp(0, 0)
  }

  fun observeAuditLogs(): Flow<List<AuditLog>> = observeAdminList("audit_logs", AuditLog::class.java) {
    it.createdAt ?: Timestamp(0, 0)
  }

  fun observeAdmins(): Flow<List<AdminRole>> = observeAdminList("admins", AdminRole::class.java) {
    it.createdAt ?: Timestamp(0, 0)
  }

  private fun <T> observeAdminList(
    collection: String,
    clazz: Class<T>,
    sortKey: (T) -> Timestamp,
  ): Flow<List<T>> = flow {
    val (uid, _) = requireAdminActor()
    emitAll(
      db.collection(collection)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending(sortKey)
        }
        .catch { error ->
          logAndRethrowIfNeeded(error, OperationType.LIST, collection, uid)
          throw error
        }
    )
  }

  suspend fun saveAppConfig(config: AppConfig): Result<Unit> {
    var docPath = "app_config/settings"
    return try {
      val (uid, email) = requireAdminActor()
      val settingsRef = db.collection("app_config").document("settings")
      docPath = settingsRef.path
      val allComplianceVerified =
        config.businessModelVerified && config.paymentGatewayVerified && config.legalComplianceVerified
      val effectiveRealMoney = config.realMoneyEnabled && allComplianceVerified

      val rawPayload =
        mapOf(
          "joiningBonusAmount" to config.joiningBonusAmount.coerceIn(0L, 100_000L),
          "referralRewardAmount" to config.referralRewardAmount.coerceIn(0L, 100_000L),
          "joiningBonusEnabled" to config.joiningBonusEnabled,
          "referralEnabled" to config.referralEnabled,
          "merchantUpiId" to config.merchantUpiId.trim().take(100),
          "merchantName" to config.merchantName.trim().ifBlank { "WINPAY Demo" }.take(60),
          "upiQrImageBase64" to config.upiQrImageBase64?.take(350_000),
          "rewardPoolBalance" to config.rewardPoolBalance.coerceIn(0L, 100_000_000L),
          "realMoneyEnabled" to effectiveRealMoney,
          "businessModelVerified" to config.businessModelVerified,
          "paymentGatewayVerified" to config.paymentGatewayVerified,
          "legalComplianceVerified" to config.legalComplianceVerified,
          "minWithdrawalAmount" to config.minWithdrawalAmount.coerceIn(10L, 50_000L),
          "gatewayProvider" to config.gatewayProvider.ifBlank { "RAZORPAY" }.take(20),
          "gatewayBackendUrl" to config.gatewayBackendUrl.trim().take(200),
          "razorpayKeyId" to config.razorpayKeyId.trim().take(80),
          "updatedBy" to uid,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      val payload = buildMap<String, Any> {
        rawPayload.forEach { (k, v) -> if (v != null) put(k, v) }
      }

      db.runBatch { batch ->
          batch.set(settingsRef, payload)
          appendAudit(
            batch,
            uid,
            email,
            "CONFIG_UPDATED",
            "APP_CONFIG",
            "settings",
            "Provider=${config.gatewayProvider}, UPI=${config.merchantUpiId}, RealMoney=$effectiveRealMoney",
          )
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun approveDeposit(deposit: DepositRequest): Result<Unit> {
    var docPath = "deposits/${deposit.id}"
    return try {
      val (uid, email) = requireAdminActor()
      require(deposit.status == "PENDING") { "Deposit already reviewed." }
      val depRef = db.collection("deposits").document(deposit.id)
      val userRef = db.collection("users").document(deposit.userId)
      val txRef = db.collection("transactions").document()
      docPath = depRef.path

      val isReal = deposit.balanceMode == "REAL"
      val balanceField = if (isReal) "realAvailableBalance" else "demoAvailableBalance"
      val balanceBucket = if (isReal) "REAL_AVAILABLE" else "DEMO_AVAILABLE"

      db.runTransaction { tx ->
          val userSnap = tx.get(userRef)
          val currentAvail = userSnap.getLong(balanceField) ?: 0L
          tx.update(
            depRef,
            mapOf(
              "status" to "APPROVED",
              "gatewayVerificationStatus" to "VERIFIED",
              "reviewedBy" to email,
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          tx.update(
            userRef,
            mapOf(
              balanceField to (currentAvail + deposit.amount),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          tx.set(
            txRef,
            mapOf(
              "userId" to deposit.userId,
              "type" to "DEPOSIT",
              "direction" to "CREDIT",
              "amount" to deposit.amount,
              "balanceBucket" to balanceBucket,
              "status" to "COMPLETED",
              "referenceId" to deposit.utrReference,
              "description" to "Verified ${deposit.gatewayProvider} deposit (${deposit.upiApp} • UTR ${deposit.utrReference})",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
          val auditRef = db.collection("audit_logs").document()
          tx.set(
            auditRef,
            mapOf(
              "actorUserId" to uid,
              "actorEmail" to email,
              "action" to "DEPOSIT_APPROVED",
              "targetType" to "DEPOSIT",
              "targetId" to deposit.id,
              "details" to "Approved ₹${deposit.amount} ($balanceBucket) UTR=${deposit.utrReference} for ${deposit.userDisplayName}",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun rejectDeposit(deposit: DepositRequest, reason: String): Result<Unit> {
    var docPath = "deposits/${deposit.id}"
    return try {
      val (uid, email) = requireAdminActor()
      require(deposit.status == "PENDING") { "Deposit already reviewed." }
      val cleanReason = reason.trim().ifBlank { "UTR verification failed" }.take(200)
      val depRef = db.collection("deposits").document(deposit.id)
      val txRef = db.collection("transactions").document()
      docPath = depRef.path
      val balanceBucket = if (deposit.balanceMode == "REAL") "REAL_AVAILABLE" else "DEMO_AVAILABLE"

      db.runBatch { batch ->
          batch.update(
            depRef,
            mapOf(
              "status" to "REJECTED",
              "gatewayVerificationStatus" to "FAILED",
              "rejectionReason" to cleanReason,
              "reviewedBy" to email,
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          batch.set(
            txRef,
            mapOf(
              "userId" to deposit.userId,
              "type" to "DEPOSIT",
              "direction" to "CREDIT",
              "amount" to deposit.amount,
              "balanceBucket" to balanceBucket,
              "status" to "REJECTED",
              "referenceId" to deposit.utrReference,
              "description" to "Deposit rejected: $cleanReason",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
          appendAudit(batch, uid, email, "DEPOSIT_REJECTED", "DEPOSIT", deposit.id, "Rejected ₹${deposit.amount}: $cleanReason")
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun approveWithdrawal(
    withdrawal: WithdrawalRequest,
    payoutRefInput: String,
    gatewayProvider: String = withdrawal.gatewayProvider.ifBlank { "MANUAL_UPI" },
    gatewayPayoutId: String = "",
  ): Result<Unit> {
    var docPath = "withdrawals/${withdrawal.id}"
    return try {
      val (uid, email) = requireAdminActor()
      require(withdrawal.status == "PENDING") { "Withdrawal already reviewed." }
      val payoutRef = payoutRefInput.trim().ifBlank { "WPPAY${System.currentTimeMillis() % 100000}" }.take(60)
      val wRef = db.collection("withdrawals").document(withdrawal.id)
      val txRef = db.collection("transactions").document()
      docPath = wRef.path
      val balanceBucket = if (withdrawal.balanceMode == "REAL") "REAL_AVAILABLE" else "DEMO_AVAILABLE"

      db.runBatch { batch ->
          batch.update(
            wRef,
            mapOf(
              "status" to "APPROVED",
              "payoutReference" to payoutRef,
              "gatewayProvider" to gatewayProvider.take(20),
              "gatewayPayoutId" to gatewayPayoutId.take(80),
              "reviewedBy" to email,
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          batch.set(
            txRef,
            mapOf(
              "userId" to withdrawal.userId,
              "type" to "WITHDRAWAL",
              "direction" to "DEBIT",
              "amount" to withdrawal.amount,
              "balanceBucket" to balanceBucket,
              "status" to "COMPLETED",
              "referenceId" to payoutRef,
              "description" to "Withdrawal settled (${withdrawal.payoutMethod} • $gatewayProvider • Ref $payoutRef)",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
          appendAudit(batch, uid, email, "WITHDRAWAL_APPROVED", "WITHDRAWAL", withdrawal.id, "Settled ₹${withdrawal.amount} ($balanceBucket) Ref=$payoutRef")
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun rejectWithdrawal(withdrawal: WithdrawalRequest, reason: String): Result<Unit> {
    var docPath = "withdrawals/${withdrawal.id}"
    return try {
      val (uid, email) = requireAdminActor()
      require(withdrawal.status == "PENDING") { "Withdrawal already reviewed." }
      val cleanReason = reason.trim().ifBlank { "Payout verification failed" }.take(200)
      val wRef = db.collection("withdrawals").document(withdrawal.id)
      val userRef = db.collection("users").document(withdrawal.userId)
      val txRef = db.collection("transactions").document()
      docPath = wRef.path
      val isReal = withdrawal.balanceMode == "REAL"
      val balanceField = if (isReal) "realAvailableBalance" else "demoAvailableBalance"
      val balanceBucket = if (isReal) "REAL_AVAILABLE" else "DEMO_AVAILABLE"

      db.runTransaction { tx ->
          val userSnap = tx.get(userRef)
          val currentAvail = userSnap.getLong(balanceField) ?: 0L
          tx.update(
            wRef,
            mapOf(
              "status" to "REJECTED",
              "rejectionReason" to cleanReason,
              "reviewedBy" to email,
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          tx.update(
            userRef,
            mapOf(
              balanceField to (currentAvail + withdrawal.amount),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          tx.set(
            txRef,
            mapOf(
              "userId" to withdrawal.userId,
              "type" to "REFUND",
              "direction" to "CREDIT",
              "amount" to withdrawal.amount,
              "balanceBucket" to balanceBucket,
              "status" to "COMPLETED",
              "referenceId" to withdrawal.id,
              "description" to "Withdrawal rejected & refunded ($balanceBucket): $cleanReason",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
          val auditRef = db.collection("audit_logs").document()
          tx.set(
            auditRef,
            mapOf(
              "actorUserId" to uid,
              "actorEmail" to email,
              "action" to "WITHDRAWAL_REJECTED",
              "targetType" to "WITHDRAWAL",
              "targetId" to withdrawal.id,
              "details" to "Rejected & refunded ₹${withdrawal.amount} ($balanceBucket): $cleanReason",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun completeOrderAndCreditReward(order: OrderRecord): Result<Unit> {
    var docPath = "orders/${order.id}"
    return try {
      val (uid, email) = requireAdminActor()
      require(order.status == "ACTIVE") { "Order is not active." }
      val orderRef = db.collection("orders").document(order.id)
      val userRef = db.collection("users").document(order.userId)
      val settingsRef = db.collection("app_config").document("settings")
      val txRef = db.collection("transactions").document()
      docPath = orderRef.path

      val isReal = order.balanceMode == "REAL"
      val availField = if (isReal) "realAvailableBalance" else "demoAvailableBalance"
      val pendingField = if (isReal) "realPendingBalance" else "demoPendingBalance"
      val balanceBucket = if (isReal) "REAL_AVAILABLE" else "DEMO_AVAILABLE"
      val netRewardCost = (order.rewardAmount - order.packagePrice).coerceAtLeast(0L)

      db.runTransaction { tx ->
          val userSnap = tx.get(userRef)
          val settingsSnap = tx.get(settingsRef)
          val currentAvail = userSnap.getLong(availField) ?: 0L
          val currentPending = userSnap.getLong(pendingField) ?: 0L
          val newPending = (currentPending - order.rewardAmount).coerceAtLeast(0L)
          val currentPool = settingsSnap.getLong("rewardPoolBalance") ?: 0L

          tx.update(
            orderRef,
            mapOf(
              "status" to "COMPLETED",
              "adminNote" to "Settled from ${if (isReal) "Verified" else "Demo"} Reward Pool by $email",
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          tx.update(
            userRef,
            mapOf(
              availField to (currentAvail + order.rewardAmount),
              pendingField to newPending,
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          if (settingsSnap.exists()) {
            tx.update(
              settingsRef,
              mapOf(
                "rewardPoolBalance" to (currentPool - netRewardCost).coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
          tx.set(
            txRef,
            mapOf(
              "userId" to order.userId,
              "type" to "ORDER_REWARD",
              "direction" to "CREDIT",
              "amount" to order.rewardAmount,
              "balanceBucket" to balanceBucket,
              "status" to "COMPLETED",
              "referenceId" to order.id,
              "description" to "Order reward settled (₹${order.packagePrice} -> ₹${order.rewardAmount} ${order.balanceMode})",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
          val auditRef = db.collection("audit_logs").document()
          tx.set(
            auditRef,
            mapOf(
              "actorUserId" to uid,
              "actorEmail" to email,
              "action" to "ORDER_COMPLETED",
              "targetType" to "ORDER",
              "targetId" to order.id,
              "details" to "Settled ${order.balanceMode} order ₹${order.packagePrice} -> ₹${order.rewardAmount} for ${order.userDisplayName}",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun cancelOrderAndRefund(order: OrderRecord): Result<Unit> {
    var docPath = "orders/${order.id}"
    return try {
      val (uid, email) = requireAdminActor()
      require(order.status == "ACTIVE") { "Order is not active." }
      val orderRef = db.collection("orders").document(order.id)
      val userRef = db.collection("users").document(order.userId)
      val txRef = db.collection("transactions").document()
      docPath = orderRef.path
      val isReal = order.balanceMode == "REAL"

      db.runTransaction { tx ->
          val userSnap = tx.get(userRef)
          tx.update(
            orderRef,
            mapOf(
              "status" to "CANCELLED",
              "adminNote" to "Cancelled & refunded by $email",
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          if (isReal) {
            val currentAvail = userSnap.getLong("realAvailableBalance") ?: 0L
            val currentPending = userSnap.getLong("realPendingBalance") ?: 0L
            tx.update(
              userRef,
              mapOf(
                "realAvailableBalance" to (currentAvail + order.packagePrice),
                "realPendingBalance" to (currentPending - order.rewardAmount).coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
          } else {
            val currentAvail = userSnap.getLong("demoAvailableBalance") ?: 0L
            val currentBonus = userSnap.getLong("demoBonusBalance") ?: 0L
            val currentPending = userSnap.getLong("demoPendingBalance") ?: 0L
            tx.update(
              userRef,
              mapOf(
                "demoAvailableBalance" to (currentAvail + order.paidFromAvailable),
                "demoBonusBalance" to (currentBonus + order.paidFromBonus),
                "demoPendingBalance" to (currentPending - order.rewardAmount).coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
          tx.set(
            txRef,
            mapOf(
              "userId" to order.userId,
              "type" to "REFUND",
              "direction" to "CREDIT",
              "amount" to order.packagePrice,
              "balanceBucket" to if (isReal) "REAL_AVAILABLE" else "DEMO_AVAILABLE",
              "status" to "COMPLETED",
              "referenceId" to order.id,
              "description" to "Order cancelled & principal refunded (₹${order.packagePrice} ${order.balanceMode})",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
          val auditRef = db.collection("audit_logs").document()
          tx.set(
            auditRef,
            mapOf(
              "actorUserId" to uid,
              "actorEmail" to email,
              "action" to "ORDER_CANCELLED",
              "targetType" to "ORDER",
              "targetId" to order.id,
              "details" to "Cancelled & refunded ₹${order.packagePrice} (${order.balanceMode}) for ${order.userDisplayName}",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun approveReferral(referral: ReferralRecord): Result<Unit> {
    var docPath = "referrals/${referral.id}"
    return try {
      val (uid, email) = requireAdminActor()
      require(referral.status == "PENDING_VERIFICATION") { "Referral already reviewed." }
      val refDoc = db.collection("referrals").document(referral.id)
      val referrerRef = db.collection("users").document(referral.referrerUserId)
      val txRef = db.collection("transactions").document()
      docPath = refDoc.path

      db.runTransaction { tx ->
          val referrerSnap = tx.get(referrerRef)
          val currentBonus = referrerSnap.getLong("demoBonusBalance") ?: 0L
          tx.update(
            refDoc,
            mapOf(
              "status" to "APPROVED",
              "eligibilityNote" to "Eligibility verified & credited by $email",
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          tx.update(
            referrerRef,
            mapOf(
              "demoBonusBalance" to (currentBonus + referral.rewardAmount),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          tx.set(
            txRef,
            mapOf(
              "userId" to referral.referrerUserId,
              "type" to "REFERRAL_REWARD",
              "direction" to "CREDIT",
              "amount" to referral.rewardAmount,
              "balanceBucket" to "DEMO_BONUS",
              "status" to "COMPLETED",
              "referenceId" to referral.id,
              "description" to "Verified referral reward for ${referral.referredUserName} (Demo)",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
          val auditRef = db.collection("audit_logs").document()
          tx.set(
            auditRef,
            mapOf(
              "actorUserId" to uid,
              "actorEmail" to email,
              "action" to "REFERRAL_APPROVED",
              "targetType" to "REFERRAL",
              "targetId" to referral.id,
              "details" to "Credited ₹${referral.rewardAmount} referral reward for ${referral.referredUserName}",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun rejectReferral(referral: ReferralRecord, reason: String): Result<Unit> {
    var docPath = "referrals/${referral.id}"
    return try {
      val (uid, email) = requireAdminActor()
      require(referral.status == "PENDING_VERIFICATION") { "Referral already reviewed." }
      val note = reason.trim().ifBlank { "Eligibility check failed" }.take(200)
      val refDoc = db.collection("referrals").document(referral.id)
      docPath = refDoc.path
      db.runBatch { batch ->
          batch.update(
            refDoc,
            mapOf(
              "status" to "REJECTED",
              "eligibilityNote" to note,
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          appendAudit(batch, uid, email, "REFERRAL_REJECTED", "REFERRAL", referral.id, "Rejected referral: $note")
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun toggleUserAccountStatus(targetUser: UserProfile): Result<Unit> {
    var docPath = "users/${targetUser.userId}"
    return try {
      val (uid, email) = requireAdminActor()
      val newStatus = if (targetUser.accountStatus == "ACTIVE") "SUSPENDED" else "ACTIVE"
      val userRef = db.collection("users").document(targetUser.userId)
      docPath = userRef.path
      db.runBatch { batch ->
          batch.update(
            userRef,
            mapOf("accountStatus" to newStatus, "updatedAt" to FieldValue.serverTimestamp()),
          )
          appendAudit(batch, uid, email, "USER_STATUS_$newStatus", "USER", targetUser.userId, "Set ${targetUser.customerCode} status to $newStatus")
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun grantAdminRole(targetUser: UserProfile): Result<Unit> {
    var docPath = "admins/${targetUser.userId}"
    return try {
      val (uid, email) = requireAdminActor()
      val adminRef = db.collection("admins").document(targetUser.userId)
      docPath = adminRef.path
      db.runBatch { batch ->
          batch.set(
            adminRef,
            mapOf(
              "uid" to targetUser.userId,
              "email" to targetUser.email.ifBlank { "${targetUser.customerCode}@winpay.app" },
              "displayName" to targetUser.displayName.ifBlank { "Admin" },
              "role" to "ADMIN",
              "active" to true,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          appendAudit(batch, uid, email, "ADMIN_ROLE_GRANTED", "ADMIN", targetUser.userId, "Granted ADMIN role to ${targetUser.displayName}")
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  private fun appendAudit(
    batch: WriteBatch,
    actorUid: String,
    actorEmail: String,
    action: String,
    targetType: String,
    targetId: String,
    details: String,
  ) {
    val auditRef = db.collection("audit_logs").document()
    batch.set(
      auditRef,
      mapOf(
        "actorUserId" to actorUid,
        "actorEmail" to actorEmail.take(120),
        "action" to action.take(60),
        "targetType" to targetType.take(40),
        "targetId" to targetId.take(128),
        "details" to details.take(300),
        "createdAt" to FieldValue.serverTimestamp(),
      ),
    )
  }

  private fun logAndRethrowIfNeeded(
    error: Throwable,
    op: OperationType,
    path: String,
    expectedUid: String? = null,
  ) {
    val firestoreError =
      generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    val exceptionToLog = firestoreError ?: (error as? Exception)
    val currentUid = auth.currentUser?.uid
    if (exceptionToLog != null && currentUid != null && (expectedUid == null || currentUid == expectedUid)) {
      handleFirestoreError(exceptionToLog, op, path)
    }
  }

  companion object {
    const val BOOTSTRAPPED_ADMIN_EMAIL = "khatijazaheer7@gmail.com"
  }
}
