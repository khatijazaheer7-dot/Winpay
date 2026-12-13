package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdminRole
import com.example.data.model.AdminSecurity
import com.example.data.model.AppConfig
import com.example.data.model.AuditLog
import com.example.data.model.DepositRequest
import com.example.data.model.OrderRecord
import com.example.data.model.ReferralRecord
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.data.remote.AdminRepository
import com.example.data.remote.PaymentGatewayClient
import com.example.data.remote.WinPayRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AdminSessionState(
  val isCheckingPrivilege: Boolean = true,
  val hasAdminPrivilege: Boolean = false,
  val isUnlocked: Boolean = false,
  val isBusy: Boolean = false,
  val message: String? = null,
  val isError: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModel(
  private val adminRepo: AdminRepository,
  private val winPayRepo: WinPayRepository,
  private val currentUserId: String,
) : ViewModel() {

  private val _session = MutableStateFlow(AdminSessionState())
  val session: StateFlow<AdminSessionState> = _session.asStateFlow()

  private val hasPrivilegeFlow: Flow<Boolean> =
    _session.map { it.hasAdminPrivilege }.distinctUntilChanged()

  private val isUnlockedAdminFlow: Flow<Boolean> =
    _session.map { it.hasAdminPrivilege && it.isUnlocked }.distinctUntilChanged()

  val adminSecurity: StateFlow<UiState<AdminSecurity?>> =
    hasPrivilegeFlow
      .flatMapLatest { allowed ->
        if (allowed) adminRepo.observeAdminSecurity().asUiStateFlow("adminSecurity")
        else flowOf(UiState.Loading)
      }
      .toStateFlow(UiState.Loading)

  val appConfig: StateFlow<UiState<AppConfig>> =
    hasPrivilegeFlow
      .flatMapLatest { allowed ->
        if (allowed) winPayRepo.observeAppConfig().asUiStateFlow("appConfig")
        else flowOf(UiState.Loading)
      }
      .toStateFlow(UiState.Loading)

  val allUsers: StateFlow<UiState<List<UserProfile>>> =
    observeWhenUnlocked("allUsers") { adminRepo.observeAllUsers() }

  val allOrders: StateFlow<UiState<List<OrderRecord>>> =
    observeWhenUnlocked("allOrders") { adminRepo.observeAllOrders() }

  val allDeposits: StateFlow<UiState<List<DepositRequest>>> =
    observeWhenUnlocked("allDeposits") { adminRepo.observeAllDeposits() }

  val allWithdrawals: StateFlow<UiState<List<WithdrawalRequest>>> =
    observeWhenUnlocked("allWithdrawals") { adminRepo.observeAllWithdrawals() }

  val allReferrals: StateFlow<UiState<List<ReferralRecord>>> =
    observeWhenUnlocked("allReferrals") { adminRepo.observeAllReferrals() }

  val allTransactions: StateFlow<UiState<List<WalletTransaction>>> =
    observeWhenUnlocked("allTransactions") { adminRepo.observeAllTransactions() }

  val auditLogs: StateFlow<UiState<List<AuditLog>>> =
    observeWhenUnlocked("auditLogs") { adminRepo.observeAuditLogs() }

  val admins: StateFlow<UiState<List<AdminRole>>> =
    observeWhenUnlocked("admins") { adminRepo.observeAdmins() }

  init {
    refreshPrivilege()
  }

  fun refreshPrivilege() {
    viewModelScope.launch {
      _session.value = _session.value.copy(isCheckingPrivilege = true)
      val allowed = adminRepo.checkHasAdminPrivilege()
      _session.value =
        _session.value.copy(
          isCheckingPrivilege = false,
          hasAdminPrivilege = allowed,
        )
    }
  }

  fun setupFirstAdminPassword(password: String, confirmPassword: String) {
    if (password.length < 6) {
      _session.value =
        _session.value.copy(message = "Password must be at least 6 characters.", isError = true)
      return
    }
    if (password != confirmPassword) {
      _session.value =
        _session.value.copy(message = "Passwords do not match.", isError = true)
      return
    }
    viewModelScope.launch {
      _session.value = _session.value.copy(isBusy = true, message = null, isError = false)
      val res = adminRepo.setupAdminPassword(password)
      res.fold(
        onSuccess = {
          _session.value =
            _session.value.copy(
              isBusy = false,
              isUnlocked = true,
              message = "Admin password configured & dashboard unlocked.",
              isError = false,
            )
        },
        onFailure = { e ->
          _session.value =
            _session.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Failed to set admin password",
              isError = true,
            )
        },
      )
    }
  }

  fun unlockWithPassword(password: String, security: AdminSecurity) {
    if (password.isBlank()) {
      _session.value = _session.value.copy(message = "Enter your admin password.", isError = true)
      return
    }
    if (adminRepo.verifyAdminPassword(password, security)) {
      _session.value =
        _session.value.copy(
          isUnlocked = true,
          message = null,
          isError = false,
        )
    } else {
      _session.value =
        _session.value.copy(
          isUnlocked = false,
          message = "Incorrect admin password.",
          isError = true,
        )
    }
  }

  fun lockAdminPanel() {
    _session.value = _session.value.copy(isUnlocked = false, message = null, isError = false)
  }

  fun saveAppConfig(config: AppConfig, successText: String = "Platform settings saved.") {
    runAdminAction(successText) { adminRepo.saveAppConfig(config) }
  }

  fun testGatewayHealth(backendUrl: String) {
    viewModelScope.launch {
      _session.value = _session.value.copy(isBusy = true, message = null, isError = false)
      val res = PaymentGatewayClient.checkHealth(backendUrl)
      res.fold(
        onSuccess = { health ->
          val msg =
            "Gateway Connected • Razorpay=${if (health.razorpayConfigured) "Ready" else "Missing Keys"}, " +
              "Cashfree=${if (health.cashfreeConfigured) "Ready" else "Missing Keys"}, " +
              "PostgreSQL=${if (health.postgresConfigured) "Ready" else "Not Linked"}"
          _session.value = _session.value.copy(isBusy = false, message = msg, isError = false)
        },
        onFailure = { e ->
          _session.value =
            _session.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Unable to reach gateway backend",
              isError = true,
            )
        },
      )
    }
  }

  fun approveDeposit(deposit: DepositRequest) {
    runAdminAction("Deposit approved & ${deposit.balanceMode} balance credited.") {
      adminRepo.approveDeposit(deposit)
    }
  }

  fun rejectDeposit(deposit: DepositRequest, reason: String) {
    runAdminAction("Deposit rejected.") { adminRepo.rejectDeposit(deposit, reason) }
  }

  fun approveWithdrawal(withdrawal: WithdrawalRequest, payoutRef: String) {
    runAdminAction("Withdrawal settled.") { adminRepo.approveWithdrawal(withdrawal, payoutRef) }
  }

  fun settleWithdrawalViaGateway(withdrawal: WithdrawalRequest, appConfig: AppConfig) {
    viewModelScope.launch {
      _session.value = _session.value.copy(isBusy = true, message = null, isError = false)
      val refId = "WP${withdrawal.id.take(12).uppercase()}"
      val payoutRes =
        PaymentGatewayClient.initiatePayout(
          appConfig = appConfig,
          amountInr = withdrawal.amount,
          payoutMethod = withdrawal.payoutMethod,
          upiId = withdrawal.upiId,
          bankAccountNumber = withdrawal.bankAccountNumber,
          bankIfsc = withdrawal.bankIfsc,
          accountHolderName = withdrawal.bankAccountHolder.ifBlank { withdrawal.userDisplayName },
          referenceId = refId,
        )
      payoutRes.fold(
        onSuccess = { payout ->
          val approveRes =
            adminRepo.approveWithdrawal(
              withdrawal = withdrawal,
              payoutRefInput = payout.utr.ifBlank { refId },
              gatewayProvider = appConfig.gatewayProvider.ifBlank { "RAZORPAY" },
              gatewayPayoutId = payout.gatewayPayoutId,
            )
          approveRes.fold(
            onSuccess = {
              _session.value =
                _session.value.copy(
                  isBusy = false,
                  message = "Gateway payout initiated (${payout.gatewayPayoutId}) & withdrawal settled.",
                  isError = false,
                )
            },
            onFailure = { e ->
              _session.value =
                _session.value.copy(
                  isBusy = false,
                  message = e.localizedMessage ?: "Payout sent but Firestore update failed",
                  isError = true,
                )
            },
          )
        },
        onFailure = { e ->
          _session.value =
            _session.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Gateway payout initiation failed",
              isError = true,
            )
        },
      )
    }
  }

  fun rejectWithdrawal(withdrawal: WithdrawalRequest, reason: String) {
    runAdminAction("Withdrawal rejected & balance refunded.") {
      adminRepo.rejectWithdrawal(withdrawal, reason)
    }
  }

  fun completeOrder(order: OrderRecord) {
    runAdminAction("Order settled & reward credited.") {
      adminRepo.completeOrderAndCreditReward(order)
    }
  }

  fun cancelOrder(order: OrderRecord) {
    runAdminAction("Order cancelled & principal refunded.") {
      adminRepo.cancelOrderAndRefund(order)
    }
  }

  fun approveReferral(referral: ReferralRecord) {
    runAdminAction("Referral verified & reward credited.") {
      adminRepo.approveReferral(referral)
    }
  }

  fun rejectReferral(referral: ReferralRecord, reason: String) {
    runAdminAction("Referral rejected.") { adminRepo.rejectReferral(referral, reason) }
  }

  fun toggleUserStatus(user: UserProfile) {
    runAdminAction("User status updated.") { adminRepo.toggleUserAccountStatus(user) }
  }

  fun grantAdmin(user: UserProfile) {
    runAdminAction("Admin role granted to ${user.displayName}.") { adminRepo.grantAdminRole(user) }
  }

  fun clearMessage() {
    _session.value = _session.value.copy(message = null, isError = false)
  }

  private fun runAdminAction(successMessage: String, block: suspend () -> Result<Unit>) {
    viewModelScope.launch {
      _session.value = _session.value.copy(isBusy = true, message = null, isError = false)
      val res = block()
      res.fold(
        onSuccess = {
          _session.value =
            _session.value.copy(isBusy = false, message = successMessage, isError = false)
        },
        onFailure = { e ->
          _session.value =
            _session.value.copy(
              isBusy = false,
              message = e.localizedMessage ?: "Admin operation failed",
              isError = true,
            )
        },
      )
    }
  }

  private fun <T> observeWhenUnlocked(
    label: String,
    source: () -> Flow<T>,
  ): StateFlow<UiState<T>> =
    isUnlockedAdminFlow
      .flatMapLatest { unlocked ->
        if (unlocked) source().asUiStateFlow(label)
        else flowOf(UiState.Loading)
      }
      .toStateFlow(UiState.Loading)

  private fun <T> Flow<T>.asUiStateFlow(label: String): Flow<UiState<T>> =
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

  private fun <T> Flow<UiState<T>>.toStateFlow(initial: UiState<T>): StateFlow<UiState<T>> =
    stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(0L),
      initialValue = initial,
    )

  private companion object {
    const val TAG = "AdminVM"
  }
}
