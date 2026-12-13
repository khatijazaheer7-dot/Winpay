package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.example.data.model.AppConfig
import com.example.data.model.UiState
import com.example.data.remote.AdminRepository
import com.example.data.remote.PaymentGatewayClient
import com.example.ui.components.BalanceMetricTile
import com.example.ui.components.DemoSandboxBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.SkyInfo
import com.example.ui.viewmodel.AdminViewModel
import com.example.util.SecurityUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPortalScreen(
  adminViewModel: AdminViewModel,
  onBackToCustomer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler {
    adminViewModel.lockAdminPanel()
    onBackToCustomer()
  }

  val session by adminViewModel.session.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  LaunchedEffect(session.message) {
    val msg = session.message
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      adminViewModel.clearMessage()
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = { Text("WINPAY Admin Console") },
        navigationIcon = {
          IconButton(onClick = {
            adminViewModel.lockAdminPanel()
            onBackToCustomer()
          }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to WINPAY")
          }
        },
        actions = {
          if (session.isUnlocked) {
            IconButton(onClick = { adminViewModel.lockAdminPanel() }) {
              Icon(Icons.Filled.Lock, contentDescription = "Lock Admin Panel")
            }
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding).background(MaterialTheme.colorScheme.background),
      contentAlignment = Alignment.TopCenter,
    ) {
      when {
        session.isCheckingPrivilege -> {
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }

        !session.hasAdminPrivilege -> {
          val signedInEmail = remember { Firebase.auth.currentUser?.email ?: "Unknown account" }
          Column(
            modifier = Modifier.widthIn(max = 480.dp).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(48.dp),
            )
            Text("Admin Access Restricted", style = MaterialTheme.typography.headlineSmall)
            Text(
              text = "Signed in as: $signedInEmail.\nOnly the verified Super Admin (${AdminRepository.BOOTSTRAPPED_ADMIN_EMAIL}) or accounts granted Admin role in the Users tab can unlock the Admin Dashboard.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onBackToCustomer, modifier = Modifier.height(48.dp)) {
              Text("Return to Customer App")
            }
          }
        }

        !session.isUnlocked -> {
          val securityState by adminViewModel.adminSecurity.collectAsStateWithLifecycle()
          AdminLockGate(
            securityState = securityState,
            isBusy = session.isBusy,
            onSetupPassword = { p1, p2 -> adminViewModel.setupFirstAdminPassword(p1, p2) },
            onUnlock = { pwd, sec -> adminViewModel.unlockWithPassword(pwd, sec) },
          )
        }

        else -> {
          AdminDashboardContent(
            adminViewModel = adminViewModel,
            isBusy = session.isBusy,
            onShowNotice = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
          )
        }
      }
    }
  }
}

@Composable
private fun AdminLockGate(
  securityState: UiState<com.example.data.model.AdminSecurity?>,
  isBusy: Boolean,
  onSetupPassword: (String, String) -> Unit,
  onUnlock: (String, com.example.data.model.AdminSecurity) -> Unit,
) {
  var password by rememberSaveable { mutableStateOf("") }
  var confirmPassword by rememberSaveable { mutableStateOf("") }

  Column(
    modifier = Modifier.widthIn(max = 480.dp).fillMaxSize().padding(20.dp),
    verticalArrangement = Arrangement.Center,
  ) {
    Card(
      shape = MaterialTheme.shapes.extraLarge,
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Filled.AdminPanelSettings,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp),
          )
          Spacer(Modifier.width(10.dp))
          Text("Secure Admin Login", style = MaterialTheme.typography.titleLarge)
        }

        when (securityState) {
          is UiState.Loading -> CircularProgressIndicator()
          is UiState.Error -> Text(securityState.message, color = MaterialTheme.colorScheme.error)
          is UiState.Success -> {
            val sec = securityState.data
            if (sec == null) {
              Text(
                text = "First-run setup: Create a strong Admin Password (PBKDF2-SHA256 salted) to protect the WINPAY Admin Console.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Create Admin Password (min 6 chars)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_setup_password_input"),
              )
              OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                label = { Text("Confirm Admin Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_setup_confirm_input"),
              )
              Button(
                onClick = { onSetupPassword(password, confirmPassword) },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_setup_submit_button"),
              ) {
                Text("Set Password & Unlock")
              }
            } else {
              Text(
                text = "Enter your Admin Password to access financial controls, approvals, and audit logs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Admin Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_login_password_input"),
              )
              Button(
                onClick = { onUnlock(password, sec) },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_login_submit_button"),
              ) {
                Text("Unlock Admin Dashboard")
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AdminDashboardContent(
  adminViewModel: AdminViewModel,
  isBusy: Boolean,
  onShowNotice: (String) -> Unit,
) {
  var selectedTab by rememberSaveable { mutableIntStateOf(0) }
  val appConfigState by adminViewModel.appConfig.collectAsStateWithLifecycle()
  val usersState by adminViewModel.allUsers.collectAsStateWithLifecycle()
  val ordersState by adminViewModel.allOrders.collectAsStateWithLifecycle()
  val depositsState by adminViewModel.allDeposits.collectAsStateWithLifecycle()
  val withdrawalsState by adminViewModel.allWithdrawals.collectAsStateWithLifecycle()
  val referralsState by adminViewModel.allReferrals.collectAsStateWithLifecycle()
  val transactionsState by adminViewModel.allTransactions.collectAsStateWithLifecycle()
  val auditLogsState by adminViewModel.auditLogs.collectAsStateWithLifecycle()

  val appConfig = (appConfigState as? UiState.Success)?.data ?: AppConfig()
  val users = (usersState as? UiState.Success)?.data ?: emptyList()
  val orders = (ordersState as? UiState.Success)?.data ?: emptyList()
  val deposits = (depositsState as? UiState.Success)?.data ?: emptyList()
  val withdrawals = (withdrawalsState as? UiState.Success)?.data ?: emptyList()
  val referrals = (referralsState as? UiState.Success)?.data ?: emptyList()
  val transactions = (transactionsState as? UiState.Success)?.data ?: emptyList()
  val auditLogs = (auditLogsState as? UiState.Success)?.data ?: emptyList()
  val hasGatewayBackend =
    remember(appConfig) { PaymentGatewayClient.resolveEffectiveBackendUrl(appConfig).isNotBlank() }

  val tabs = listOf("Reports", "Deposits", "Withdrawals", "Orders & Ref", "Users", "Settings & QR", "Audit & Ledger")

  LazyColumn(
    modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      DemoSandboxBanner(appConfig = appConfig)
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tabs.indices.toList()) { idx ->
          FilterChip(
            selected = selectedTab == idx,
            onClick = { selectedTab = idx },
            label = { Text(tabs[idx]) },
            modifier = Modifier.testTag("admin_tab_$idx"),
          )
        }
      }
    }

    when (selectedTab) {
      0 -> {
        // FINANCIAL REPORTS
        val approvedDeposits = deposits.filter { it.status == "APPROVED" }.sumOf { it.amount }
        val pendingDepositsCount = deposits.count { it.status == "PENDING" }
        val settledWithdrawals = withdrawals.filter { it.status == "APPROVED" }.sumOf { it.amount }
        val pendingWithdrawalsCount = withdrawals.count { it.status == "PENDING" }
        val totalOrderVolume = orders.sumOf { it.packagePrice }
        val activeOrderLiability = orders.filter { it.status == "ACTIVE" }.sumOf { it.rewardAmount }

        item {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            BalanceMetricTile(
              label = "Approved Deposits",
              amountText = SecurityUtils.formatInr(approvedDeposits),
              icon = Icons.Filled.ArrowDownward,
              accentColor = EmeraldMint,
              subtitle = "$pendingDepositsCount Pending",
              modifier = Modifier.weight(1f),
            )
            BalanceMetricTile(
              label = "Settled Withdrawals",
              amountText = SecurityUtils.formatInr(settledWithdrawals),
              icon = Icons.Filled.ArrowUpward,
              accentColor = ChampagneGold,
              subtitle = "$pendingWithdrawalsCount Pending",
              modifier = Modifier.weight(1f),
            )
          }
        }
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            BalanceMetricTile(
              label = "Order Volume",
              amountText = SecurityUtils.formatInr(totalOrderVolume),
              icon = Icons.Filled.ShoppingBag,
              accentColor = SkyInfo,
              subtitle = "Liability: ${SecurityUtils.formatInr(activeOrderLiability)}",
              modifier = Modifier.weight(1f),
            )
            BalanceMetricTile(
              label = "Reward Pool",
              amountText = SecurityUtils.formatInr(appConfig.rewardPoolBalance),
              icon = Icons.Filled.AccountBalanceWallet,
              accentColor = EmeraldMint,
              subtitle = "${users.size} Registered Users",
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      1 -> {
        if (deposits.isEmpty()) {
          item { EmptyStateCard(Icons.Filled.ArrowDownward, "No deposit requests", "Customer UTR deposit submissions will appear here.") }
        } else {
          items(deposits, key = { it.id }) { dep ->
            AdminDepositCard(
              deposit = dep,
              isBusy = isBusy,
              onApprove = { adminViewModel.approveDeposit(dep) },
              onReject = { reason -> adminViewModel.rejectDeposit(dep, reason) },
            )
          }
        }
      }

      2 -> {
        if (withdrawals.isEmpty()) {
          item { EmptyStateCard(Icons.Filled.ArrowUpward, "No withdrawal requests", "Customer payout requests will appear here.") }
        } else {
          items(withdrawals, key = { it.id }) { w ->
            AdminWithdrawalCard(
              withdrawal = w,
              isBusy = isBusy,
              hasGatewayBackend = hasGatewayBackend,
              onSettleViaGateway = { adminViewModel.settleWithdrawalViaGateway(w, appConfig) },
              onApprove = { ref -> adminViewModel.approveWithdrawal(w, ref) },
              onReject = { reason -> adminViewModel.rejectWithdrawal(w, reason) },
            )
          }
        }
      }

      3 -> {
        item { Text("Orders (${orders.size})", style = MaterialTheme.typography.titleMedium) }
        if (orders.isEmpty()) {
          item { EmptyStateCard(Icons.Filled.ShoppingBag, "No orders yet", "Customer order purchases appear here.") }
        } else {
          items(orders, key = { it.id }) { order ->
            AdminOrderCard(
              order = order,
              isBusy = isBusy,
              onComplete = { adminViewModel.completeOrder(order) },
              onCancel = { adminViewModel.cancelOrder(order) },
            )
          }
        }
        item { Text("Referrals (${referrals.size})", style = MaterialTheme.typography.titleMedium) }
        if (referrals.isEmpty()) {
          item { EmptyStateCard(Icons.Filled.People, "No referrals yet", "Referral verification requests appear here.") }
        } else {
          items(referrals, key = { it.id }) { ref ->
            AdminReferralCard(
              referral = ref,
              isBusy = isBusy,
              onApprove = { adminViewModel.approveReferral(ref) },
              onReject = { reason -> adminViewModel.rejectReferral(ref, reason) },
            )
          }
        }
      }

      4 -> {
        if (users.isEmpty()) {
          item { EmptyStateCard(Icons.Filled.People, "No users found", "Registered customers appear here.") }
        } else {
          items(users, key = { it.id }) { u ->
            AdminUserCard(
              user = u,
              isBusy = isBusy,
              onToggleStatus = { adminViewModel.toggleUserStatus(u) },
              onGrantAdmin = { adminViewModel.grantAdmin(u) },
            )
          }
        }
      }

      5 -> {
        item {
          AdminSettingsAndQrSection(
            appConfig = appConfig,
            isBusy = isBusy,
            onSaveConfig = { updated -> adminViewModel.saveAppConfig(updated) },
            onTestGatewayHealth = { url -> adminViewModel.testGatewayHealth(url) },
            onShowNotice = onShowNotice,
          )
        }
      }

      else -> {
        item { Text("Audit Logs (${auditLogs.size})", style = MaterialTheme.typography.titleMedium) }
        if (auditLogs.isEmpty()) {
          item { EmptyStateCard(Icons.Filled.History, "No audit logs yet", "Every admin action writes an immutable audit trail entry.") }
        } else {
          items(auditLogs.take(30), key = { it.id }) { log ->
            AdminAuditLogCard(log = log)
          }
        }
        item { Text("Platform Transaction Ledger (${transactions.size})", style = MaterialTheme.typography.titleMedium) }
        items(transactions.take(30), key = { it.id }) { tx ->
          TransactionLedgerRow(tx = tx)
        }
      }
    }
  }
}
