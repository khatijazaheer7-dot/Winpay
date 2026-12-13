package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>

  data class Success<T>(val data: T) : UiState<T>

  data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class AppConfig(
  @DocumentId val id: String = "",
  val joiningBonusAmount: Long = 200L,
  val referralRewardAmount: Long = 500L,
  val joiningBonusEnabled: Boolean = true,
  val referralEnabled: Boolean = true,
  val merchantUpiId: String = "winpay.merchant@upi",
  val merchantName: String = "WINPAY Demo",
  val upiQrImageBase64: String? = null,
  val rewardPoolBalance: Long = 500000L,
  val realMoneyEnabled: Boolean = false,
  val businessModelVerified: Boolean = false,
  val paymentGatewayVerified: Boolean = false,
  val legalComplianceVerified: Boolean = false,
  val minWithdrawalAmount: Long = 100L,
  val gatewayProvider: String = "RAZORPAY",
  val gatewayBackendUrl: String = "",
  val razorpayKeyId: String = "",
  val updatedBy: String = "",
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun isRealMoneyActive(): Boolean =
    realMoneyEnabled && businessModelVerified && paymentGatewayVerified && legalComplianceVerified
}

@Keep
@IgnoreExtraProperties
data class AdminSecurity(
  @DocumentId val id: String = "",
  val passwordHash: String = "",
  val passwordSalt: String = "",
  val configuredByUid: String = "",
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminRole(
  @DocumentId val id: String = "",
  val uid: String = "",
  val email: String = "",
  val displayName: String = "",
  val role: String = "ADMIN",
  val active: Boolean = true,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val customerCode: String = "",
  val displayName: String = "",
  val email: String = "",
  val phoneNumber: String = "",
  val phoneVerified: Boolean = false,
  val profileCompleted: Boolean = false,
  val referralCode: String = "",
  val referredByCode: String = "",
  val joiningBonusClaimed: Boolean = false,
  val accountStatus: String = "ACTIVE",
  val demoAvailableBalance: Long = 0L,
  val demoPendingBalance: Long = 0L,
  val demoBonusBalance: Long = 0L,
  val realAvailableBalance: Long = 0L,
  val realPendingBalance: Long = 0L,
  val upiId: String = "",
  val bankAccountHolder: String = "",
  val bankAccountNumber: String = "",
  val bankIfsc: String = "",
  val bankName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ReferralCodeEntry(
  @DocumentId val id: String = "",
  val code: String = "",
  val ownerUserId: String = "",
  val ownerDisplayName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ReferralRecord(
  @DocumentId val id: String = "",
  val referrerUserId: String = "",
  val referrerCode: String = "",
  val referredUserId: String = "",
  val referredUserName: String = "",
  val rewardAmount: Long = 500L,
  val status: String = "PENDING_VERIFICATION",
  val eligibilityNote: String = "",
  val balanceMode: String = "DEMO",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class OrderRecord(
  @DocumentId val id: String = "",
  val userId: String = "",
  val userDisplayName: String = "",
  val packagePrice: Long = 0L,
  val rewardAmount: Long = 0L,
  val paidFromAvailable: Long = 0L,
  val paidFromBonus: Long = 0L,
  val status: String = "ACTIVE",
  val balanceMode: String = "DEMO",
  val backingSource: String = "DEMO_PROMO_POOL",
  val adminNote: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DepositRequest(
  @DocumentId val id: String = "",
  val userId: String = "",
  val userDisplayName: String = "",
  val amount: Long = 0L,
  val upiApp: String = "UPI_QR",
  val merchantUpiId: String = "",
  val utrReference: String = "",
  val paymentOrderRef: String = "",
  val gatewayProvider: String = "MANUAL_UPI",
  val gatewayOrderId: String = "",
  val gatewayPaymentId: String = "",
  val gatewaySignature: String = "",
  val gatewayVerificationStatus: String = "AWAITING_SERVER_VERIFICATION",
  val status: String = "PENDING",
  val balanceMode: String = "DEMO",
  val rejectionReason: String = "",
  val reviewedBy: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WithdrawalRequest(
  @DocumentId val id: String = "",
  val userId: String = "",
  val userDisplayName: String = "",
  val amount: Long = 0L,
  val payoutMethod: String = "UPI",
  val upiId: String = "",
  val bankAccountHolder: String = "",
  val bankAccountNumber: String = "",
  val bankIfsc: String = "",
  val bankName: String = "",
  val status: String = "PENDING",
  val payoutReference: String = "",
  val gatewayProvider: String = "MANUAL_UPI",
  val gatewayPayoutId: String = "",
  val rejectionReason: String = "",
  val balanceMode: String = "DEMO",
  val reviewedBy: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WalletTransaction(
  @DocumentId val id: String = "",
  val userId: String = "",
  val type: String = "",
  val direction: String = "CREDIT",
  val amount: Long = 0L,
  val balanceBucket: String = "DEMO_AVAILABLE",
  val status: String = "COMPLETED",
  val referenceId: String = "",
  val description: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
  @DocumentId val id: String = "",
  val actorUserId: String = "",
  val actorEmail: String = "",
  val action: String = "",
  val targetType: String = "",
  val targetId: String = "",
  val details: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

data class OrderPackageTier(
  val id: String,
  val title: String,
  val price: Long,
  val reward: Long,
  val tag: String,
)

object OrderPackageCatalog {
  val tiers: List<OrderPackageTier> =
    listOf(
      OrderPackageTier("pkg_100", "Starter Pack", 100L, 150L, "Entry"),
      OrderPackageTier("pkg_200", "Boost Pack", 200L, 300L, "Popular"),
      OrderPackageTier("pkg_500", "Silver Pack", 500L, 750L, "Value"),
      OrderPackageTier("pkg_1000", "Gold Pack", 1000L, 1500L, "Featured"),
      OrderPackageTier("pkg_2000", "Platinum Pack", 2000L, 3000L, "Pro"),
      OrderPackageTier("pkg_5000", "Diamond Pack", 5000L, 7500L, "Elite"),
      OrderPackageTier("pkg_10000", "Crown Pack", 10000L, 15000L, "Max"),
    )
}
