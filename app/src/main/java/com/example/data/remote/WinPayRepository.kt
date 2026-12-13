package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.AppConfig
import com.example.data.model.DepositRequest
import com.example.data.model.OrderPackageTier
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
import com.google.firebase.firestore.snapshots
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class WinPayRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  fun observeAppConfig(): Flow<AppConfig> = flow {
    val uid = requireUserId()
    val path = "app_config/settings"
    emitAll(
      db.collection("app_config").document("settings")
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(
              AppConfig::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: AppConfig()
          } else {
            AppConfig()
          }
        }
        .catch { error ->
          logAndRethrowIfNeeded(error, OperationType.GET, path, uid)
          throw error
        }
    )
  }

  fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Refusing cross-user profile observation" }
    val path = "users/$userId"
    emitAll(
      db.collection("users").document(userId)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(
              UserProfile::class.java,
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

  fun observeOrders(userId: String): Flow<List<OrderRecord>> = flow {
    val uid = requireUserId()
    val path = "orders"
    emitAll(
      db.collection("orders")
        .whereEqualTo("userId", userId)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(OrderRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          logAndRethrowIfNeeded(error, OperationType.LIST, path, uid)
          throw error
        }
    )
  }

  fun observeDeposits(userId: String): Flow<List<DepositRequest>> = flow {
    val uid = requireUserId()
    val path = "deposits"
    emitAll(
      db.collection("deposits")
        .whereEqualTo("userId", userId)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(DepositRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          logAndRethrowIfNeeded(error, OperationType.LIST, path, uid)
          throw error
        }
    )
  }

  fun observeWithdrawals(userId: String): Flow<List<WithdrawalRequest>> = flow {
    val uid = requireUserId()
    val path = "withdrawals"
    emitAll(
      db.collection("withdrawals")
        .whereEqualTo("userId", userId)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(
              WithdrawalRequest::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          logAndRethrowIfNeeded(error, OperationType.LIST, path, uid)
          throw error
        }
    )
  }

  fun observeTransactions(userId: String): Flow<List<WalletTransaction>> = flow {
    val uid = requireUserId()
    val path = "transactions"
    emitAll(
      db.collection("transactions")
        .whereEqualTo("userId", userId)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(
              WalletTransaction::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          logAndRethrowIfNeeded(error, OperationType.LIST, path, uid)
          throw error
        }
    )
  }

  fun observeReferrals(userId: String): Flow<List<ReferralRecord>> = flow {
    val uid = requireUserId()
    val path = "referrals"
    emitAll(
      db.collection("referrals")
        .whereEqualTo("referrerUserId", userId)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(ReferralRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          logAndRethrowIfNeeded(error, OperationType.LIST, path, uid)
          throw error
        }
    )
  }

  suspend fun ensureUserProfile(): Result<UserProfile> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val user = auth.currentUser ?: error("Not authenticated")
      val uid = user.uid
      val userRef = db.collection("users").document(uid)
      docPath = userRef.path
      val existing = userRef.get().await()
      if (existing.exists()) {
        val profile =
          existing.toObject(
            UserProfile::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ) ?: error("Unable to read profile")
        return Result.success(profile)
      }

      val customerCode = SecurityUtils.generateCustomerCode(uid)
      val referralCode = SecurityUtils.generateReferralCode(uid)
      val displayName =
        (user.displayName?.takeIf { it.isNotBlank() } ?: "WINPAY Member").take(60)
      val email = (user.email ?: "").take(120)

      val payload =
        mapOf(
          "userId" to uid,
          "customerCode" to customerCode,
          "displayName" to displayName,
          "email" to email,
          "phoneNumber" to "",
          "phoneVerified" to false,
          "profileCompleted" to false,
          "referralCode" to referralCode,
          "referredByCode" to "",
          "joiningBonusClaimed" to false,
          "accountStatus" to "ACTIVE",
          "demoAvailableBalance" to 0L,
          "demoPendingBalance" to 0L,
          "demoBonusBalance" to 0L,
          "realAvailableBalance" to 0L,
          "realPendingBalance" to 0L,
          "upiId" to "",
          "bankAccountHolder" to "",
          "bankAccountNumber" to "",
          "bankIfsc" to "",
          "bankName" to "",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )

      val refCodePayload =
        mapOf(
          "code" to referralCode,
          "ownerUserId" to uid,
          "ownerDisplayName" to displayName,
          "createdAt" to FieldValue.serverTimestamp(),
        )

      db.runBatch { batch ->
          batch.set(userRef, payload)
          batch.set(db.collection("referral_codes").document(referralCode), refCodePayload)
        }
        .await()

      val created =
        userRef
          .get()
          .await()
          .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          ?: UserProfile(
            userId = uid,
            customerCode = customerCode,
            displayName = displayName,
            email = email,
            referralCode = referralCode,
          )
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun completePhoneVerificationAndClaimBonus(
    profile: UserProfile,
    displayName: String,
    phoneNumber: String,
    referralCodeInput: String,
    appConfig: AppConfig,
  ): Result<String> {
    var docPath = "users/${profile.userId}"
    return try {
      val uid = requireUserId()
      check(uid == profile.userId) { "Cross-user verification rejected" }
      val cleanName = displayName.trim().take(60)
      require(cleanName.length >= 2) { "Please enter your full name (at least 2 characters)." }
      val cleanPhone = phoneNumber.trim()
      require(cleanPhone.length in 10..20) { "Please enter a valid 10-digit mobile number." }
      val cleanRefCode = SecurityUtils.sanitizeIdSegment(referralCodeInput)

      // Optional referral lookup before batch
      var validReferrerUid: String? = null
      if (cleanRefCode.isNotEmpty()) {
        val refDoc = db.collection("referral_codes").document(cleanRefCode).get().await()
        if (!refDoc.exists()) {
          return Result.failure(IllegalArgumentException("Referral code '$cleanRefCode' not found."))
        }
        val ownerUid = refDoc.getString("ownerUserId") ?: ""
        if (ownerUid == uid) {
          return Result.failure(IllegalArgumentException("You cannot use your own referral code."))
        }
        if (ownerUid.isNotBlank()) {
          validReferrerUid = ownerUid
        }
      }

      val grantBonus = appConfig.joiningBonusEnabled && !profile.joiningBonusClaimed && appConfig.joiningBonusAmount > 0
      val bonusAmount = if (grantBonus) appConfig.joiningBonusAmount else 0L
      val newBonusBalance = profile.demoBonusBalance + bonusAmount

      val userRef = db.collection("users").document(uid)
      docPath = userRef.path

      db.runBatch { batch ->
          batch.update(
            userRef,
            mapOf(
              "displayName" to cleanName,
              "phoneNumber" to cleanPhone,
              "phoneVerified" to true,
              "profileCompleted" to true,
              "referredByCode" to if (validReferrerUid != null) cleanRefCode else profile.referredByCode,
              "joiningBonusClaimed" to (profile.joiningBonusClaimed || grantBonus),
              "demoBonusBalance" to newBonusBalance,
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )

          if (grantBonus) {
            val txRef = db.collection("transactions").document()
            batch.set(
              txRef,
              mapOf(
                "userId" to uid,
                "type" to "JOINING_BONUS",
                "direction" to "CREDIT",
                "amount" to bonusAmount,
                "balanceBucket" to "DEMO_BONUS",
                "status" to "COMPLETED",
                "referenceId" to "JB-${profile.customerCode}",
                "description" to "Verified registration joining bonus (Demo Sandbox)",
                "createdAt" to FieldValue.serverTimestamp(),
              ),
            )
          }

          if (validReferrerUid != null) {
            val referralRef = db.collection("referrals").document()
            batch.set(
              referralRef,
              mapOf(
                "referrerUserId" to validReferrerUid,
                "referrerCode" to cleanRefCode,
                "referredUserId" to uid,
                "referredUserName" to cleanName,
                "rewardAmount" to appConfig.referralRewardAmount,
                "status" to "PENDING_VERIFICATION",
                "eligibilityNote" to "Awaiting admin eligibility & activity verification",
                "balanceMode" to "DEMO",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
        }
        .await()

      val msg =
        if (grantBonus) {
          "Mobile verified! ${SecurityUtils.formatInr(bonusAmount)} Demo Joining Bonus credited."
        } else {
          "Mobile verified and profile updated."
        }
      Result.success(msg)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updatePayoutDetails(
    profile: UserProfile,
    displayName: String,
    upiId: String,
    bankHolder: String,
    bankAccount: String,
    bankIfsc: String,
    bankName: String,
  ): Result<Unit> {
    var docPath = "users/${profile.userId}"
    return try {
      val uid = requireUserId()
      check(uid == profile.userId)
      val cleanName = displayName.trim().take(60)
      require(cleanName.isNotEmpty()) { "Name cannot be empty." }
      val userRef = db.collection("users").document(uid)
      docPath = userRef.path
      userRef
        .update(
          mapOf(
            "displayName" to cleanName,
            "profileCompleted" to true,
            "upiId" to upiId.trim().take(100),
            "bankAccountHolder" to bankHolder.trim().take(80),
            "bankAccountNumber" to bankAccount.trim().take(30),
            "bankIfsc" to bankIfsc.trim().uppercase().take(20),
            "bankName" to bankName.trim().take(60),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun applyReferralCodeLater(
    profile: UserProfile,
    referralCodeInput: String,
    appConfig: AppConfig,
  ): Result<Unit> {
    var docPath = "referrals"
    return try {
      val uid = requireUserId()
      check(uid == profile.userId)
      if (!appConfig.referralEnabled) {
        return Result.failure(IllegalStateException("Referral program is currently paused by Admin."))
      }
      if (profile.referredByCode.isNotBlank()) {
        return Result.failure(IllegalStateException("A referral code is already linked to your account."))
      }
      val code = SecurityUtils.sanitizeIdSegment(referralCodeInput)
      require(code.length in 4..20) { "Enter a valid referral code." }
      val codeDoc = db.collection("referral_codes").document(code).get().await()
      if (!codeDoc.exists()) {
        return Result.failure(IllegalArgumentException("Referral code '$code' does not exist."))
      }
      val ownerUid = codeDoc.getString("ownerUserId") ?: ""
      if (ownerUid == uid || ownerUid.isBlank()) {
        return Result.failure(IllegalArgumentException("You cannot apply your own referral code."))
      }

      val userRef = db.collection("users").document(uid)
      val referralRef = db.collection("referrals").document()
      docPath = referralRef.path

      db.runBatch { batch ->
          batch.update(
            userRef,
            mapOf("referredByCode" to code, "updatedAt" to FieldValue.serverTimestamp()),
          )
          batch.set(
            referralRef,
            mapOf(
              "referrerUserId" to ownerUid,
              "referrerCode" to code,
              "referredUserId" to uid,
              "referredUserName" to profile.displayName.ifBlank { "WINPAY Member" },
              "rewardAmount" to appConfig.referralRewardAmount,
              "status" to "PENDING_VERIFICATION",
              "eligibilityNote" to "Awaiting admin eligibility & activity verification",
              "balanceMode" to "DEMO",
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun placeOrderPackage(
    profile: UserProfile,
    tier: OrderPackageTier,
    appConfig: AppConfig,
  ): Result<String> {
    var docPath = "orders"
    return try {
      val uid = requireUserId()
      check(uid == profile.userId)
      require(profile.phoneVerified) { "Please complete mobile verification first." }
      require(profile.accountStatus == "ACTIVE") { "Your account is currently suspended." }
      val netRewardCost = (tier.reward - tier.price).coerceAtLeast(0L)
      require(appConfig.rewardPoolBalance >= netRewardCost) {
        "Reward pool reserves are currently insufficient for this order package."
      }

      val isReal = appConfig.isRealMoneyActive()
      val userRef = db.collection("users").document(uid)
      val orderRef = db.collection("orders").document()
      val txRef = db.collection("transactions").document()
      docPath = orderRef.path

      if (isReal) {
        if (profile.realAvailableBalance < tier.price) {
          return Result.failure(
            IllegalStateException(
              "Insufficient Real-Money Available Balance (${SecurityUtils.formatInr(profile.realAvailableBalance)}). Complete a verified gateway deposit first."
            )
          )
        }
        val newRealAvail = profile.realAvailableBalance - tier.price
        val newRealPending = profile.realPendingBalance + tier.reward

        db.runBatch { batch ->
            batch.update(
              userRef,
              mapOf(
                "realAvailableBalance" to newRealAvail,
                "realPendingBalance" to newRealPending,
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
            batch.set(
              orderRef,
              mapOf(
                "userId" to uid,
                "userDisplayName" to profile.displayName.ifBlank { "WINPAY Member" },
                "packagePrice" to tier.price,
                "rewardAmount" to tier.reward,
                "paidFromAvailable" to tier.price,
                "paidFromBonus" to 0L,
                "status" to "ACTIVE",
                "balanceMode" to "REAL",
                "backingSource" to "VERIFIED_REWARD_POOL",
                "adminNote" to "Real-money order active; awaiting settlement",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
            batch.set(
              txRef,
              mapOf(
                "userId" to uid,
                "type" to "ORDER_PURCHASE",
                "direction" to "DEBIT",
                "amount" to tier.price,
                "balanceBucket" to "REAL_AVAILABLE",
                "status" to "COMPLETED",
                "referenceId" to orderRef.id,
                "description" to "${tier.title} (${SecurityUtils.formatInr(tier.price)} -> ${SecurityUtils.formatInr(tier.reward)} Real)",
                "createdAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
          .await()

        Result.success("${tier.title} placed! ${SecurityUtils.formatInr(tier.reward)} added to Real Pending.")
      } else {
        val totalSpendable = profile.demoAvailableBalance + profile.demoBonusBalance
        if (totalSpendable < tier.price) {
          return Result.failure(
            IllegalStateException(
              "Insufficient Demo balance (${SecurityUtils.formatInr(totalSpendable)}). Add a Demo Deposit first."
            )
          )
        }

        val paidFromAvailable = minOf(profile.demoAvailableBalance, tier.price)
        val paidFromBonus = tier.price - paidFromAvailable

        val newAvailable = profile.demoAvailableBalance - paidFromAvailable
        val newBonus = profile.demoBonusBalance - paidFromBonus
        val newPending = profile.demoPendingBalance + tier.reward

        db.runBatch { batch ->
            batch.update(
              userRef,
              mapOf(
                "demoAvailableBalance" to newAvailable,
                "demoBonusBalance" to newBonus,
                "demoPendingBalance" to newPending,
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
            batch.set(
              orderRef,
              mapOf(
                "userId" to uid,
                "userDisplayName" to profile.displayName.ifBlank { "WINPAY Member" },
                "packagePrice" to tier.price,
                "rewardAmount" to tier.reward,
                "paidFromAvailable" to paidFromAvailable,
                "paidFromBonus" to paidFromBonus,
                "status" to "ACTIVE",
                "balanceMode" to "DEMO",
                "backingSource" to "DEMO_PROMO_POOL",
                "adminNote" to "Demo Sandbox order active; awaiting admin settlement",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
            batch.set(
              txRef,
              mapOf(
                "userId" to uid,
                "type" to "ORDER_PURCHASE",
                "direction" to "DEBIT",
                "amount" to tier.price,
                "balanceBucket" to if (paidFromAvailable >= paidFromBonus) "DEMO_AVAILABLE" else "DEMO_BONUS",
                "status" to "COMPLETED",
                "referenceId" to orderRef.id,
                "description" to "${tier.title} (${SecurityUtils.formatInr(tier.price)} -> ${SecurityUtils.formatInr(tier.reward)} Demo)",
                "createdAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
          .await()

        Result.success("${tier.title} placed! ${SecurityUtils.formatInr(tier.reward)} added to Demo Pending.")
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun submitDepositRequest(
    profile: UserProfile,
    amount: Long,
    upiApp: String,
    merchantUpiId: String,
    utrInput: String,
    paymentOrderRef: String,
    appConfig: AppConfig,
    gatewayProvider: String = "MANUAL_UPI",
    gatewayOrderId: String = "",
    gatewayPaymentId: String = "",
    gatewaySignature: String = "",
    gatewayVerificationStatus: String = "AWAITING_SERVER_VERIFICATION",
  ): Result<String> {
    var docPath = "deposits"
    return try {
      val uid = requireUserId()
      check(uid == profile.userId)
      require(amount in 10L..500_000L) { "Deposit amount must be between ₹10 and ₹5,00,000." }
      val cleanUtr = SecurityUtils.sanitizeIdSegment(utrInput)
      require(cleanUtr.length in 6..40) {
        "Enter a valid Payment Reference / UTR ID (6–40 alphanumeric characters)."
      }

      // Duplicate transaction protection
      val utrRef = db.collection("utr_registry").document(cleanUtr)
      val existingUtr = utrRef.get().await()
      if (existingUtr.exists()) {
        return Result.failure(
          IllegalStateException("Duplicate UTR detected! Reference '$cleanUtr' has already been submitted.")
        )
      }

      val depositRef = db.collection("deposits").document()
      docPath = depositRef.path
      val mode = if (appConfig.isRealMoneyActive()) "REAL" else "DEMO"
      val safeVerificationStatus =
        if (gatewayVerificationStatus == "BACKEND_VERIFIED" && gatewayOrderId.isNotBlank()) "BACKEND_VERIFIED"
        else "AWAITING_SERVER_VERIFICATION"

      db.runBatch { batch ->
          batch.set(
            utrRef,
            mapOf(
              "utrReference" to cleanUtr,
              "userId" to uid,
              "depositId" to depositRef.id,
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
          batch.set(
            depositRef,
            mapOf(
              "userId" to uid,
              "userDisplayName" to profile.displayName.ifBlank { "WINPAY Member" },
              "amount" to amount,
              "upiApp" to upiApp,
              "merchantUpiId" to merchantUpiId.take(100),
              "utrReference" to cleanUtr,
              "paymentOrderRef" to paymentOrderRef.take(40),
              "gatewayProvider" to gatewayProvider.take(20),
              "gatewayOrderId" to gatewayOrderId.take(80),
              "gatewayPaymentId" to gatewayPaymentId.take(80),
              "gatewaySignature" to gatewaySignature.take(160),
              "gatewayVerificationStatus" to safeVerificationStatus,
              "status" to "PENDING",
              "balanceMode" to mode,
              "rejectionReason" to "",
              "reviewedBy" to "",
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
        .await()

      val msg =
        if (safeVerificationStatus == "BACKEND_VERIFIED") {
          "Gateway-verified deposit ($cleanUtr) submitted for $mode ledger settlement."
        } else {
          "Deposit submitted for server UTR verification & Admin approval ($cleanUtr)."
        }
      Result.success(msg)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun submitWithdrawalRequest(
    profile: UserProfile,
    amount: Long,
    payoutMethod: String,
    upiId: String,
    bankHolder: String,
    bankAccount: String,
    bankIfsc: String,
    bankName: String,
    appConfig: AppConfig,
  ): Result<String> {
    var docPath = "withdrawals"
    return try {
      val uid = requireUserId()
      check(uid == profile.userId)
      require(profile.phoneVerified) { "Complete mobile verification before withdrawing." }
      val minAmount = appConfig.minWithdrawalAmount.coerceAtLeast(100L)
      require(amount >= minAmount && amount <= 500_000L) {
        "Withdrawal amount must be at least ${SecurityUtils.formatInr(minAmount)}."
      }
      val isReal = appConfig.isRealMoneyActive()
      val availableBal = if (isReal) profile.realAvailableBalance else profile.demoAvailableBalance
      if (availableBal < amount) {
        val label = if (isReal) "Real-Money Available" else "Demo Available"
        return Result.failure(
          IllegalStateException(
            "Insufficient $label Balance (${SecurityUtils.formatInr(availableBal)})."
          )
        )
      }
      if (payoutMethod == "UPI") {
        require(upiId.contains("@") && upiId.length >= 5) { "Enter a valid UPI ID (e.g. name@upi)." }
      } else {
        require(bankHolder.isNotBlank() && bankAccount.length >= 6 && bankIfsc.length >= 8) {
          "Enter complete Bank Holder Name, Account Number, and IFSC Code."
        }
      }

      val userRef = db.collection("users").document(uid)
      val withdrawalRef = db.collection("withdrawals").document()
      val txRef = db.collection("transactions").document()
      docPath = withdrawalRef.path
      val mode = if (isReal) "REAL" else "DEMO"
      val balanceField = if (isReal) "realAvailableBalance" else "demoAvailableBalance"
      val balanceBucket = if (isReal) "REAL_AVAILABLE" else "DEMO_AVAILABLE"

      db.runBatch { batch ->
          batch.update(
            userRef,
            mapOf(
              balanceField to (availableBal - amount),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          batch.set(
            withdrawalRef,
            mapOf(
              "userId" to uid,
              "userDisplayName" to profile.displayName.ifBlank { "WINPAY Member" },
              "amount" to amount,
              "payoutMethod" to payoutMethod,
              "upiId" to upiId.trim().take(100),
              "bankAccountHolder" to bankHolder.trim().take(80),
              "bankAccountNumber" to bankAccount.trim().take(30),
              "bankIfsc" to bankIfsc.trim().uppercase().take(20),
              "bankName" to bankName.trim().take(60),
              "status" to "PENDING",
              "payoutReference" to "",
              "gatewayProvider" to appConfig.gatewayProvider.ifBlank { "MANUAL_UPI" },
              "gatewayPayoutId" to "",
              "rejectionReason" to "",
              "balanceMode" to mode,
              "reviewedBy" to "",
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          batch.set(
            txRef,
            mapOf(
              "userId" to uid,
              "type" to "WITHDRAWAL",
              "direction" to "DEBIT",
              "amount" to amount,
              "balanceBucket" to balanceBucket,
              "status" to "PENDING",
              "referenceId" to withdrawalRef.id,
              "description" to "Withdrawal request ($payoutMethod • $mode)",
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
        .await()

      Result.success("Withdrawal request submitted (${SecurityUtils.formatInr(amount)}). Awaiting Admin review.")
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  private fun logAndRethrowIfNeeded(
    error: Throwable,
    operationType: OperationType,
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
      handleFirestoreError(exceptionToLog, operationType, path)
    }
  }
}
