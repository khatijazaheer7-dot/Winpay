package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.AppConfig
import com.example.data.model.UiState
import com.example.data.remote.AdminRepository
import com.example.data.remote.WinPayRepository
import com.example.ui.screens.AdminPortalScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardHomeScreen
import com.example.ui.screens.OnboardingVerificationScreen
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.ReferralAndProfileScreen
import com.example.ui.screens.WalletAndPaymentsScreen
import com.example.ui.theme.WinPayTheme
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.CustomerViewModel
import com.example.util.attemptAutoSignIn
import com.example.util.signOutUser
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      WinPayTheme {
        WinPayAppContent()
      }
    }
  }
}

private data class CustomerNavDestination(
  val index: Int,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val customerDestinations =
  listOf(
    CustomerNavDestination(0, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    CustomerNavDestination(1, "Orders", Icons.Filled.ShoppingBag, Icons.Outlined.ShoppingBag, "nav_orders"),
    CustomerNavDestination(2, "Wallet", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_wallet"),
    CustomerNavDestination(3, "Refer", Icons.Filled.CardGiftcard, Icons.Outlined.CardGiftcard, "nav_refer"),
  )

@Composable
fun WinPayAppContent() {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
  var autoSignInAttempted by remember { mutableStateOf(false) }
  var isSigningOut by remember { mutableStateOf(false) }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth ->
      if (!isSigningOut) {
        currentUser = auth.currentUser
      }
    }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  LaunchedEffect(isSigningOut) {
    if (isSigningOut) {
      kotlinx.coroutines.yield()
      signOutUser(
        credentialManager = credentialManager,
        scope = scope,
        onSignOutComplete = {
          currentUser = null
          isSigningOut = false
        },
      )
    }
  }

  LaunchedEffect(Unit) {
    if (!autoSignInAttempted && Firebase.auth.currentUser == null) {
      autoSignInAttempted = true
      attemptAutoSignIn(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        onUnauthenticated = {},
        scope = scope,
      )
    }
  }

  val user = if (isSigningOut) null else currentUser
  if (user == null) {
    AuthScreen(
      onAuthSuccess = {
        isSigningOut = false
        currentUser = Firebase.auth.currentUser
      },
    )
  } else {
    val uid = user.uid
    key(uid) {
      AuthenticatedWinPayRoot(
        currentUserId = uid,
        onSignOut = {
          isSigningOut = true
        },
      )
    }
  }
}

@Composable
private fun AuthenticatedWinPayRoot(
  currentUserId: String,
  onSignOut: () -> Unit,
) {
  val customerViewModel: CustomerViewModel =
    viewModel(
      key = currentUserId,
      factory =
        viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
            CustomerViewModel(WinPayRepository(db), currentUserId)
          }
        },
    )

  var showAdminPortal by rememberSaveable { mutableStateOf(false) }

  if (showAdminPortal) {
    val adminViewModel: AdminViewModel =
      viewModel(
        key = "admin_$currentUserId",
        factory =
          viewModelFactory {
            initializer {
              val app = checkNotNull(this[APPLICATION_KEY])
              val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
              AdminViewModel(AdminRepository(db), WinPayRepository(db), currentUserId)
            }
          },
      )
    AdminPortalScreen(
      adminViewModel = adminViewModel,
      onBackToCustomer = { showAdminPortal = false },
    )
    return
  }

  val profileState by customerViewModel.userProfile.collectAsStateWithLifecycle()
  val appConfigState by customerViewModel.appConfig.collectAsStateWithLifecycle()
  val ordersState by customerViewModel.orders.collectAsStateWithLifecycle()
  val depositsState by customerViewModel.deposits.collectAsStateWithLifecycle()
  val withdrawalsState by customerViewModel.withdrawals.collectAsStateWithLifecycle()
  val transactionsState by customerViewModel.transactions.collectAsStateWithLifecycle()
  val referralsState by customerViewModel.referrals.collectAsStateWithLifecycle()
  val feedback by customerViewModel.feedback.collectAsStateWithLifecycle()

  val appConfig = (appConfigState as? UiState.Success)?.data ?: AppConfig()
  val orders = (ordersState as? UiState.Success)?.data ?: emptyList()
  val deposits = (depositsState as? UiState.Success)?.data ?: emptyList()
  val withdrawals = (withdrawalsState as? UiState.Success)?.data ?: emptyList()
  val transactions = (transactionsState as? UiState.Success)?.data ?: emptyList()
  val referrals = (referralsState as? UiState.Success)?.data ?: emptyList()

  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val context = LocalContext.current

  LaunchedEffect(feedback.message) {
    val msg = feedback.message
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      customerViewModel.clearMessage()
    }
  }

  when (val pState = profileState) {
    is UiState.Loading -> {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    }

    is UiState.Error -> {
      Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Text("Unable to load WINPAY account", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(pState.message, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        Button(onClick = { customerViewModel.ensureProfileInitialized() }) {
          Text("Retry")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onSignOut) {
          Text("Secure Logout")
        }
      }
    }

    is UiState.Success -> {
      val profile = pState.data
      if (profile == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      } else if (!profile.phoneVerified) {
        OnboardingVerificationScreen(
          profile = profile,
          appConfig = appConfig,
          feedback = feedback,
          onRequestOtp = { phone -> customerViewModel.requestSandboxOtp(phone) },
          onVerifyAndComplete = { name, phone, otp, refCode ->
            customerViewModel.verifyOtpAndCompleteRegistration(
              profile = profile,
              displayName = name,
              phoneNumber = phone,
              enteredOtp = otp,
              referralCode = refCode,
              appConfig = appConfig,
            )
          },
          onLogout = onSignOut,
        )
      } else {
        var selectedNav by rememberSaveable { mutableIntStateOf(0) }
        var walletInitialSection by rememberSaveable { mutableIntStateOf(0) }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val useRail = maxWidth >= 600.dp

          Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
              if (!useRail) {
                NavigationBar {
                  customerDestinations.forEach { dest ->
                    NavigationBarItem(
                      selected = selectedNav == dest.index,
                      onClick = { selectedNav = dest.index },
                      icon = {
                        Icon(
                          imageVector = if (selectedNav == dest.index) dest.selectedIcon else dest.unselectedIcon,
                          contentDescription = dest.label,
                        )
                      },
                      label = { Text(dest.label, maxLines = 1) },
                      modifier = Modifier.testTag(dest.testTag),
                    )
                  }
                }
              }
            },
          ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
              if (useRail) {
                NavigationRail(modifier = Modifier.fillMaxHeight()) {
                  customerDestinations.forEach { dest ->
                    NavigationRailItem(
                      selected = selectedNav == dest.index,
                      onClick = { selectedNav = dest.index },
                      icon = {
                        Icon(
                          imageVector = if (selectedNav == dest.index) dest.selectedIcon else dest.unselectedIcon,
                          contentDescription = dest.label,
                        )
                      },
                      label = { Text(dest.label, maxLines = 1) },
                      modifier = Modifier.testTag(dest.testTag),
                    )
                  }
                }
              }

              Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (selectedNav) {
                  0 ->
                    DashboardHomeScreen(
                      profile = profile,
                      appConfig = appConfig,
                      transactions = transactions,
                      onNavigateToDeposit = {
                        walletInitialSection = 0
                        selectedNav = 2
                      },
                      onNavigateToWithdraw = {
                        walletInitialSection = 1
                        selectedNav = 2
                      },
                      onNavigateToOrders = { selectedNav = 1 },
                      onNavigateToReferral = { selectedNav = 3 },
                      onOpenAdmin = { showAdminPortal = true },
                    )

                  1 ->
                    OrdersScreen(
                      profile = profile,
                      appConfig = appConfig,
                      orders = orders,
                      isBusy = feedback.isBusy,
                      onBuyPackage = { tier -> customerViewModel.placeOrder(profile, tier, appConfig) },
                    )

                  2 ->
                    WalletAndPaymentsScreen(
                      profile = profile,
                      appConfig = appConfig,
                      deposits = deposits,
                      withdrawals = withdrawals,
                      transactions = transactions,
                      initialSection = walletInitialSection,
                      isBusy = feedback.isBusy,
                      activeGatewayOrder = feedback.activeGatewayOrder,
                      onCreateGatewayOrder = { amt, ref ->
                        customerViewModel.createGatewayDepositOrder(
                          profile = profile,
                          amount = amt,
                          receiptRef = ref,
                          appConfig = appConfig,
                          onCheckoutReady = { order ->
                            if (order.checkoutUrl.isNotBlank()) {
                              try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(order.checkoutUrl)))
                              } catch (_: Exception) {
                                scope.launch {
                                  snackbarHostState.showSnackbar("Gateway order ready. Tap 'Open Checkout Link' to pay.")
                                }
                              }
                            }
                          },
                        )
                      },
                      onVerifyGatewayPayment = { amt, gwOrderId, gwPaymentId, gwSignature, utr, ref ->
                        customerViewModel.verifyGatewayPaymentAndSubmitDeposit(
                          profile = profile,
                          amount = amt,
                          gatewayOrderId = gwOrderId,
                          gatewayPaymentId = gwPaymentId,
                          gatewaySignature = gwSignature,
                          utrReference = utr,
                          paymentOrderRef = ref,
                          appConfig = appConfig,
                        )
                      },
                      onClearGatewayOrder = { customerViewModel.clearGatewaySession() },
                      onSubmitDeposit = { amt, appName, upi, utr, ref ->
                        customerViewModel.submitDeposit(profile, amt, appName, upi, utr, ref, appConfig)
                      },
                      onSubmitWithdrawal = { amt, method, upi, holder, acc, ifsc, bName ->
                        customerViewModel.submitWithdrawal(profile, amt, method, upi, holder, acc, ifsc, bName, appConfig)
                      },
                      onShowNotice = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                    )

                  else ->
                    ReferralAndProfileScreen(
                      profile = profile,
                      appConfig = appConfig,
                      referrals = referrals,
                      isBusy = feedback.isBusy,
                      onApplyReferralCode = { code ->
                        customerViewModel.applyReferralCode(profile, code, appConfig)
                      },
                      onSaveProfileAndPayout = { name, upi, holder, acc, ifsc, bName ->
                        customerViewModel.updatePayoutDetails(profile, name, upi, holder, acc, ifsc, bName)
                      },
                      onOpenAdmin = { showAdminPortal = true },
                      onLogout = onSignOut,
                      onShowNotice = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                    )
                }
              }
            }
          }
        }
      }
    }
  }
}
