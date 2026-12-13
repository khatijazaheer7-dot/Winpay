package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppConfig
import com.example.data.model.DepositRequest
import com.example.data.model.OrderPackageTier
import com.example.data.model.OrderRecord
import com.example.data.model.ReferralRecord
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.data.remote.CreateGatewayOrderResponse
import com.example.data.remote.PaymentGatewayClient
import com.example.data.remote.VerifyGatewayPaymentResponse
import com.example.data.remote.WinPayRepository
import com.example.util.SecurityUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CustomerFeedback(
  val isBusy: Boolean = false,
  val message: String? = null,
  val isError: Boolean = false,
  val generatedSandboxOtp: String? = null,
  val otpTargetPhone: String? = null,
  val activeGatewayOrder: CreateGatewayOrderResponse? = null,
  val lastVerifiedPayment: VerifyGatewayPaymentResponse? = null,
)

class CustomerViewModel(
  private val repository: WinPayRepository,
  private val currentUserId: String,
) : ViewModel() {

  private val _feedback = MutableStateFlow(CustomerFeedback())
  val feedback: StateFlow<CustomerFeedback> = _feedback.asStateFlow()

  val appConfig: StateFlow<UiState<AppConfig>> =
    repository.observeAppConfig().toUiStateFlow("appConfig")

  val userProfile: StateFlow<UiState<UserProfile?>> =
    repository.observeUserProfile(currentUserId).toUiStateFlow("userProfile")

  val orders: StateFlow<UiState<List<OrderRecord>>> =
    repository.observeOrders(currentUserId).toUiStateFlow("orders")

  val deposits: StateFlow<UiState<List<DepositRequest>>> =
    repository.observeDeposits(currentUserId).toUiStateFlow("deposits")

  val withdrawals: StateFlow<UiState<List<WithdrawalRequest>>> =
    repository.observeWithdrawals(currentUserId).toUiStateFlow("withdrawals")

  val transactions: StateFlow<UiState<List<WalletTransaction>>> =
    repository.observeTransactions(currentUserId).toUiStateFlow("transactions")

  val referrals: StateFlow<UiState<List<ReferralRecord>>> =
    repository.observeReferrals(currentUserId).toUiStateFlow("referrals")

  init {
    ensureProfileInitialized()
  }

  fun ensureProfileInitialized() {
    viewModelScope.launch {
      val res = repository.ensureUserProfile()
      res.onFailure { e ->
        _feedback.value =
          _feedback.value.copy(
            message = e.localizedMessage ?: "Failed to initialize profile",
            isError = true,
          )
      }
    }
  }

  fun requestSandboxOtp(phoneNumber: String) {
    val clean = phoneNumber.trim()
    if (clean.length < 10) {
      _feedback.value =
        _feedback.value.copy(message = "Enter a valid 10-digit mobile number.", isError = true)
      return
    }
    val otp = SecurityUtils.generateDemoOtp()
    _feedback.value =
      _feedback.value.copy(
        generatedSandboxOtp = otp,
        otpTargetPhone = clean,
        message = "Sandbox OTP generated ($otp). Enter it below to verify.",
        isError = false,
      )
  }

  fun verifyOtpAndCompleteRegistration(
    profile: UserProfile,
    displayName: String,
    phoneNumber: String,
    enteredOtp: String,
    referralCode: String,
    appConfig: AppConfig,
  ) {
    val expected = _feedback.value.generatedSandboxOtp
    if (expected.isNullOrBlank() || enteredOtp.trim() != expected) {
      _feedback.value =
        _feedback.value.copy(
          message = "Invalid Sandbox OTP. Tap 'Send Sandbox OTP' and enter the 6-digit code.",
          isError = true,
        )
      return
    }
    viewModelScope.launch {
      _feedback.value = _feedback.value.copy(isBusy = true, message = null, isError = false)
      val result =
        repository.completePhoneVerificationAndClaimBonus(
          profile = profile,
          displayName = displayName,
          phoneNumber = phoneNumber,
          referralCodeInput = referralCode,
          appConfig = appConfig,
        )
      result.fold(
        onSuccess = { msg ->
          _feedback.value =
            CustomerFeedback(isBusy = false, message = msg, isError = false)
        },
        onFailure = { e ->
          _feedback.value =
            _feedback.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Verification failed",
              isError = true,
            )
        },
      )
    }
  }

  fun updatePayoutDetails(
    profile: UserProfile,
    displayName: String,
    upiId: String,
    bankHolder: String,
    bankAccount: String,
    bankIfsc: String,
    bankName: String,
  ) {
    viewModelScope.launch {
      _feedback.value = _feedback.value.copy(isBusy = true, message = null, isError = false)
      val res =
        repository.updatePayoutDetails(
          profile = profile,
          displayName = displayName,
          upiId = upiId,
          bankHolder = bankHolder,
          bankAccount = bankAccount,
          bankIfsc = bankIfsc,
          bankName = bankName,
        )
      res.fold(
        onSuccess = {
          _feedback.value =
            _feedback.value.copy(isBusy = false, message = "Profile & payout details saved.", isError = false)
        },
        onFailure = { e ->
          _feedback.value =
            _feedback.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Failed to save details",
              isError = true,
            )
        },
      )
    }
  }

  fun applyReferralCode(profile: UserProfile, code: String, appConfig: AppConfig) {
    viewModelScope.launch {
      _feedback.value = _feedback.value.copy(isBusy = true, message = null, isError = false)
      val res = repository.applyReferralCodeLater(profile, code, appConfig)
      res.fold(
        onSuccess = {
          _feedback.value =
            _feedback.value.copy(
              isBusy = false,
              message = "Referral code linked! Reward pending Admin eligibility verification.",
              isError = false,
            )
        },
        onFailure = { e ->
          _feedback.value =
            _feedback.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Unable to apply referral code",
              isError = true,
            )
        },
      )
    }
  }

  fun placeOrder(profile: UserProfile, tier: OrderPackageTier, appConfig: AppConfig) {
    viewModelScope.launch {
      _feedback.value = _feedback.value.copy(isBusy = true, message = null, isError = false)
      val res = repository.placeOrderPackage(profile, tier, appConfig)
      res.fold(
        onSuccess = { msg ->
          _feedback.value = _feedback.value.copy(isBusy = false, message = msg, isError = false)
        },
        onFailure = { e ->
          _feedback.value =
            _feedback.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Failed to place order",
              isError = true,
            )
        },
      )
    }
  }

  fun createGatewayDepositOrder(
    profile: UserProfile,
    amount: Long,
    receiptRef: String,
    appConfig: AppConfig,
    onCheckoutReady: (CreateGatewayOrderResponse) -> Unit,
  ) {
    val provider = appConfig.gatewayProvider.ifBlank { "RAZORPAY" }
    val mode = if (appConfig.isRealMoneyActive()) "REAL" else "DEMO"
    viewModelScope.launch {
      _feedback.value = _feedback.value.copy(isBusy = true, message = null, isError = false)
      val res =
        PaymentGatewayClient.createOrder(
          appConfig = appConfig,
          amountInr = amount,
          provider = provider,
          balanceMode = mode,
          customerPhone = profile.phoneNumber,
          receiptRef = receiptRef,
        )
      res.fold(
        onSuccess = { order ->
          _feedback.value =
            _feedback.value.copy(
              isBusy = false,
              activeGatewayOrder = order,
              lastVerifiedPayment = null,
              message = "Gateway order ${order.gatewayOrderId} created. Complete payment and verify below.",
              isError = false,
            )
          onCheckoutReady(order)
        },
        onFailure = { e ->
          _feedback.value =
            _feedback.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Failed to create gateway order",
              isError = true,
            )
        },
      )
    }
  }

  fun verifyGatewayPaymentAndSubmitDeposit(
    profile: UserProfile,
    amount: Long,
    gatewayOrderId: String,
    gatewayPaymentId: String,
    gatewaySignature: String,
    utrReference: String,
    paymentOrderRef: String,
    appConfig: AppConfig,
  ) {
    val provider = appConfig.gatewayProvider.ifBlank { "RAZORPAY" }
    viewModelScope.launch {
      _feedback.value = _feedback.value.copy(isBusy = true, message = null, isError = false)
      val verifyRes =
        PaymentGatewayClient.verifyPayment(
          appConfig = appConfig,
          provider = provider,
          gatewayOrderId = gatewayOrderId,
          gatewayPaymentId = gatewayPaymentId,
          gatewaySignature = gatewaySignature,
          utrReference = utrReference,
          amountInr = amount,
        )
      verifyRes.fold(
        onSuccess = { verified ->
          val upiAppTag = if (provider == "CASHFREE") "CASHFREE_CHECKOUT" else "RAZORPAY_CHECKOUT"
          val submitRes =
            repository.submitDepositRequest(
              profile = profile,
              amount = amount,
              upiApp = upiAppTag,
              merchantUpiId = appConfig.merchantUpiId,
              utrInput = verified.utrReference.ifBlank { utrReference },
              paymentOrderRef = paymentOrderRef,
              appConfig = appConfig,
              gatewayProvider = provider,
              gatewayOrderId = verified.gatewayOrderId,
              gatewayPaymentId = verified.gatewayPaymentId,
              gatewaySignature = gatewaySignature,
              gatewayVerificationStatus = verified.gatewayVerificationStatus,
            )
          submitRes.fold(
            onSuccess = { msg ->
              _feedback.value =
                _feedback.value.copy(
                  isBusy = false,
                  activeGatewayOrder = null,
                  lastVerifiedPayment = verified,
                  message = msg,
                  isError = false,
                )
            },
            onFailure = { e ->
              _feedback.value =
                _feedback.value.copy(
                  isBusy = false,
                  message = e.localizedMessage ?: "Failed to record verified deposit",
                  isError = true,
                )
            },
          )
        },
        onFailure = { e ->
          _feedback.value =
            _feedback.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Gateway payment verification failed",
              isError = true,
            )
        },
      )
    }
  }

  fun clearGatewaySession() {
    _feedback.value = _feedback.value.copy(activeGatewayOrder = null, lastVerifiedPayment = null)
  }

  fun submitDeposit(
    profile: UserProfile,
    amount: Long,
    upiApp: String,
    merchantUpiId: String,
    utrReference: String,
    paymentOrderRef: String,
    appConfig: AppConfig,
  ) {
    viewModelScope.launch {
      _feedback.value = _feedback.value.copy(isBusy = true, message = null, isError = false)
      val res =
        repository.submitDepositRequest(
          profile = profile,
          amount = amount,
          upiApp = upiApp,
          merchantUpiId = merchantUpiId,
          utrInput = utrReference,
          paymentOrderRef = paymentOrderRef,
          appConfig = appConfig,
          gatewayProvider = "MANUAL_UPI",
        )
      res.fold(
        onSuccess = { msg ->
          _feedback.value = _feedback.value.copy(isBusy = false, message = msg, isError = false)
        },
        onFailure = { e ->
          _feedback.value =
            _feedback.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Deposit submission failed",
              isError = true,
            )
        },
      )
    }
  }

  fun submitWithdrawal(
    profile: UserProfile,
    amount: Long,
    payoutMethod: String,
    upiId: String,
    bankHolder: String,
    bankAccount: String,
    bankIfsc: String,
    bankName: String,
    appConfig: AppConfig,
  ) {
    viewModelScope.launch {
      _feedback.value = _feedback.value.copy(isBusy = true, message = null, isError = false)
      val res =
        repository.submitWithdrawalRequest(
          profile = profile,
          amount = amount,
          payoutMethod = payoutMethod,
          upiId = upiId,
          bankHolder = bankHolder,
          bankAccount = bankAccount,
          bankIfsc = bankIfsc,
          bankName = bankName,
          appConfig = appConfig,
        )
      res.fold(
        onSuccess = { msg ->
          _feedback.value = _feedback.value.copy(isBusy = false, message = msg, isError = false)
        },
        onFailure = { e ->
          _feedback.value =
            _feedback.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Withdrawal request failed",
              isError = true,
            )
        },
      )
    }
  }

  fun clearMessage() {
    _feedback.value = _feedback.value.copy(message = null, isError = false)
  }

  private fun <T> Flow<T>.toUiStateFlow(label: String): StateFlow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(0L),
        initialValue = UiState.Loading,
      )

  private companion object {
    const val TAG = "CustomerVM"
  }
}
