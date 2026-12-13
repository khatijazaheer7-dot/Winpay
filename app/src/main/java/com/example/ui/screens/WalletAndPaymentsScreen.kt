package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AppConfig
import com.example.data.model.DepositRequest
import com.example.data.model.UserProfile
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.data.remote.CreateGatewayOrderResponse
import com.example.data.remote.PaymentGatewayClient
import com.example.ui.components.BalanceMetricTile
import com.example.ui.components.DemoSandboxBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.WinPayStatusChip
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.SkyInfo
import com.example.util.QrCodeUtils
import com.example.util.SecurityUtils

@Composable
fun WalletAndPaymentsScreen(
  profile: UserProfile,
  appConfig: AppConfig,
  deposits: List<DepositRequest>,
  withdrawals: List<WithdrawalRequest>,
  transactions: List<WalletTransaction>,
  initialSection: Int = 0,
  isBusy: Boolean,
  activeGatewayOrder: CreateGatewayOrderResponse? = null,
  onCreateGatewayOrder: (Long, String) -> Unit,
  onVerifyGatewayPayment: (Long, String, String, String, String, String) -> Unit,
  onClearGatewayOrder: () -> Unit,
  onSubmitDeposit: (Long, String, String, String, String) -> Unit,
  onSubmitWithdrawal: (Long, String, String, String, String, String, String) -> Unit,
  onShowNotice: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var activeTab by rememberSaveable(initialSection) { mutableIntStateOf(initialSection) }
  var historyFilter by rememberSaveable { mutableIntStateOf(0) }

  // Deposit Form State
  var depositAmountStr by rememberSaveable { mutableStateOf("500") }
  var selectedUpiApp by rememberSaveable { mutableStateOf("UPI_QR") }
  var utrInput by rememberSaveable { mutableStateOf("") }
  var gatewayPaymentIdInput by rememberSaveable(activeGatewayOrder?.gatewayOrderId) { mutableStateOf("") }
  var gatewaySignatureInput by rememberSaveable(activeGatewayOrder?.gatewayOrderId) { mutableStateOf("") }
  var gatewayUtrInput by rememberSaveable(activeGatewayOrder?.gatewayOrderId) { mutableStateOf("") }
  val paymentOrderRef = remember { SecurityUtils.generatePaymentOrderRef() }
  val depositAmount = depositAmountStr.toLongOrNull() ?: 0L
  val effectiveGatewayBackendUrl = remember(appConfig) { PaymentGatewayClient.resolveEffectiveBackendUrl(appConfig) }
  val isRealMoneyActive = appConfig.isRealMoneyActive()

  val upiUri =
    remember(appConfig.merchantUpiId, appConfig.merchantName, depositAmount, paymentOrderRef) {
      QrCodeUtils.buildUpiPaymentUri(
        upiId = appConfig.merchantUpiId,
        merchantName = appConfig.merchantName,
        amount = depositAmount,
        transactionRef = paymentOrderRef,
      )
    }
  val customAdminQr =
    remember(appConfig.upiQrImageBase64) {
      QrCodeUtils.decodeBase64ToImageBitmap(appConfig.upiQrImageBase64)
    }
  val dynamicQrBitmap = remember(upiUri) { QrCodeUtils.generateQrBitmap(upiUri, 440) }

  // Withdrawal Form State
  var withdrawAmountStr by rememberSaveable { mutableStateOf("200") }
  var payoutMethod by rememberSaveable { mutableStateOf("UPI") }
  var withdrawUpi by rememberSaveable(profile.upiId) { mutableStateOf(profile.upiId) }
  var bankHolder by rememberSaveable(profile.bankAccountHolder) { mutableStateOf(profile.bankAccountHolder) }
  var bankNumber by rememberSaveable(profile.bankAccountNumber) { mutableStateOf(profile.bankAccountNumber) }
  var bankIfsc by rememberSaveable(profile.bankIfsc) { mutableStateOf(profile.bankIfsc) }
  var bankName by rememberSaveable(profile.bankName) { mutableStateOf(profile.bankName) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Text(
          text = "Wallet & Payments",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      item { DemoSandboxBanner(appConfig = appConfig) }

      // Separated Balance Grid
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            BalanceMetricTile(
              label = "Demo Available",
              amountText = SecurityUtils.formatInr(profile.demoAvailableBalance),
              icon = Icons.Filled.AccountBalanceWallet,
              accentColor = EmeraldMint,
              modifier = Modifier.weight(1f),
            )
            BalanceMetricTile(
              label = "Demo Pending",
              amountText = SecurityUtils.formatInr(profile.demoPendingBalance),
              icon = Icons.Filled.HourglassTop,
              accentColor = ChampagneGold,
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            BalanceMetricTile(
              label = "Demo Bonus",
              amountText = SecurityUtils.formatInr(profile.demoBonusBalance),
              icon = Icons.Filled.CardGiftcard,
              accentColor = SkyInfo,
              modifier = Modifier.weight(1f),
            )
            BalanceMetricTile(
              label = "Real Available",
              amountText = SecurityUtils.formatInr(profile.realAvailableBalance),
              icon = Icons.Filled.Lock,
              accentColor = ChampagneGold,
              subtitle = if (isRealMoneyActive) "Active" else "Gateway Locked",
              modifier = Modifier.weight(1f),
            )
          }
          if (isRealMoneyActive || profile.realPendingBalance > 0L) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              BalanceMetricTile(
                label = "Real Pending",
                amountText = SecurityUtils.formatInr(profile.realPendingBalance),
                icon = Icons.Filled.HourglassTop,
                accentColor = ChampagneGold,
                subtitle = "Active Real-Money Orders",
                modifier = Modifier.weight(1f),
              )
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }
      }

      // Mode Switcher
      item {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          listOf("Deposit", "Withdraw", "Ledger").forEachIndexed { idx, label ->
            SegmentedButton(
              selected = activeTab == idx,
              onClick = { activeTab = idx },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
              modifier = Modifier.testTag("wallet_tab_$idx"),
            ) {
              Text(label, maxLines = 1)
            }
          }
        }
      }

      when (activeTab) {
        0 -> {
          // DEPOSIT SECTION
          item {
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Text(
                  text = "UPI Deposit & Dynamic QR",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  listOf(100L, 500L, 1000L, 5000L).forEach { preset ->
                    FilterChip(
                      selected = depositAmount == preset,
                      onClick = { depositAmountStr = preset.toString() },
                      label = { Text("₹$preset") },
                    )
                  }
                }

                OutlinedTextField(
                  value = depositAmountStr,
                  onValueChange = { input ->
                    depositAmountStr = input.filter { it.isDigit() }.take(6)
                  },
                  label = {
                    Text(
                      if (isRealMoneyActive) "Deposit Amount (INR Real-Money)"
                      else "Deposit Amount (INR Demo Credits)"
                    )
                  },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("deposit_amount_input"),
                )

                // Authorized Payment Gateway Checkout (Razorpay / Cashfree)
                val gatewayLabel = appConfig.gatewayProvider.ifBlank { "RAZORPAY" }
                if (gatewayLabel != "MANUAL_UPI") {
                  Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  ) {
                    Column(
                      modifier = Modifier.fillMaxWidth().padding(12.dp),
                      verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                          Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                          )
                          Spacer(Modifier.width(6.dp))
                          Text(
                            text = "Authorized Gateway ($gatewayLabel)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                          )
                        }
                        WinPayStatusChip(
                          status = if (effectiveGatewayBackendUrl.isNotBlank()) "SERVER_LINKED" else "URL_NOT_SET"
                        )
                      }
                      Text(
                        text =
                          if (effectiveGatewayBackendUrl.isNotBlank()) {
                            "Creates a signed $gatewayLabel order on the verification server before crediting your ${if (isRealMoneyActive) "Real-Money" else "Demo"} wallet."
                          } else {
                            "Gateway backend URL is not set in Admin Settings yet. Configure it to use $gatewayLabel checkout, or use Manual UPI below."
                          },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )

                      if (activeGatewayOrder == null) {
                        Button(
                          onClick = { onCreateGatewayOrder(depositAmount, paymentOrderRef) },
                          enabled = !isBusy && depositAmount >= 10L && effectiveGatewayBackendUrl.isNotBlank(),
                          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_gateway_order_button"),
                        ) {
                          Text("Create $gatewayLabel Order & Pay")
                        }
                      } else {
                        Text(
                          text = "Active Order: ${activeGatewayOrder.gatewayOrderId} • ${SecurityUtils.formatInr(activeGatewayOrder.amountInr)}",
                          style = MaterialTheme.typography.labelMedium,
                          color = MaterialTheme.colorScheme.primary,
                        )
                        if (activeGatewayOrder.checkoutUrl.isNotBlank()) {
                          OutlinedButton(
                            onClick = {
                              try {
                                context.startActivity(
                                  Intent(Intent.ACTION_VIEW, Uri.parse(activeGatewayOrder.checkoutUrl))
                                )
                              } catch (_: Exception) {
                                onShowNotice("Could not open checkout link in browser.")
                              }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                          ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open $gatewayLabel Checkout Link")
                          }
                        }
                        OutlinedTextField(
                          value = gatewayPaymentIdInput,
                          onValueChange = { gatewayPaymentIdInput = it.trim() },
                          label = { Text("Gateway Payment ID (e.g. pay_...)") },
                          singleLine = true,
                          modifier = Modifier.fillMaxWidth().testTag("gateway_payment_id_input"),
                        )
                        if (activeGatewayOrder.provider == "RAZORPAY") {
                          OutlinedTextField(
                            value = gatewaySignatureInput,
                            onValueChange = { gatewaySignatureInput = it.trim() },
                            label = { Text("Razorpay Signature (if returned)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                          )
                        }
                        OutlinedTextField(
                          value = gatewayUtrInput,
                          onValueChange = {
                            gatewayUtrInput =
                              it.uppercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '-' }.take(40)
                          },
                          label = { Text("UTR / Bank Reference (optional)") },
                          singleLine = true,
                          modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                          Button(
                            onClick = {
                              onVerifyGatewayPayment(
                                depositAmount,
                                activeGatewayOrder.gatewayOrderId,
                                gatewayPaymentIdInput,
                                gatewaySignatureInput,
                                gatewayUtrInput,
                                paymentOrderRef,
                              )
                            },
                            enabled = !isBusy && gatewayPaymentIdInput.isNotBlank(),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("verify_gateway_payment_button"),
                          ) {
                            Text("Verify & Submit")
                          }
                          OutlinedButton(
                            onClick = onClearGatewayOrder,
                            enabled = !isBusy,
                            modifier = Modifier.height(48.dp),
                          ) {
                            Text("Cancel")
                          }
                        }
                      }
                    }
                  }
                  HorizontalDivider()
                }

                // QR Display
                Box(
                  modifier = Modifier.fillMaxWidth(),
                  contentAlignment = Alignment.Center,
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val qrToShow = customAdminQr ?: dynamicQrBitmap
                    if (qrToShow != null) {
                      Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier.size(196.dp).padding(4.dp),
                      ) {
                        Image(
                          bitmap = qrToShow,
                          contentDescription = "WINPAY UPI Payment QR Code",
                          modifier = Modifier.fillMaxSize().padding(10.dp).clip(RoundedCornerShape(8.dp)),
                        )
                      }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                      text = if (customAdminQr != null) "Merchant Uploaded QR" else "Dynamic UPI QR • Ref $paymentOrderRef",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        text = "UPI: ${appConfig.merchantUpiId.ifBlank { "winpay.merchant@upi" }}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                      IconButton(
                        onClick = {
                          copyText(context, "WINPAY UPI ID", appConfig.merchantUpiId)
                          onShowNotice("Merchant UPI ID copied.")
                        }
                      ) {
                        Icon(
                          imageVector = Icons.Filled.ContentCopy,
                          contentDescription = "Copy Merchant UPI ID",
                          modifier = Modifier.size(16.dp),
                        )
                      }
                    }
                  }
                }

                // UPI App Launchers (GPay / PhonePe / Paytm)
                Text(
                  text = "Pay via Authorized UPI App",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  listOf(
                    Triple("GPAY", "GPay", "com.google.android.apps.nbu.paisa.user"),
                    Triple("PHONEPE", "PhonePe", "com.phonepe.app"),
                    Triple("PAYTM", "Paytm", "net.one97.paytm"),
                  ).forEach { (code, label, pkg) ->
                    OutlinedButton(
                      onClick = {
                        selectedUpiApp = code
                        launchUpiIntent(context, upiUri, pkg, onShowNotice)
                      },
                      modifier = Modifier.weight(1f).height(48.dp).testTag("upi_app_$code"),
                    ) {
                      Text(label, maxLines = 1)
                    }
                  }
                }

                // Anti-fraud warning
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Security,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                      text = "Never credit money from screenshots alone. Enter your 12-digit Payment Reference / UTR ID for server verification and Admin approval.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                  }
                }

                OutlinedTextField(
                  value = utrInput,
                  onValueChange = { utrInput = it.uppercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '-' }.take(40) },
                  label = { Text("Payment Reference / UTR Transaction ID") },
                  leadingIcon = { Icon(Icons.Filled.QrCode2, contentDescription = null) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("deposit_utr_input"),
                )

                Button(
                  onClick = {
                    onSubmitDeposit(
                      depositAmount,
                      selectedUpiApp,
                      appConfig.merchantUpiId,
                      utrInput,
                      paymentOrderRef,
                    )
                    utrInput = ""
                  },
                  enabled = !isBusy && depositAmount >= 10L && utrInput.length >= 6,
                  modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_deposit_button"),
                ) {
                  Icon(Icons.Filled.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Submit for Server Verification")
                }
              }
            }
          }
        }

        1 -> {
          // WITHDRAWAL SECTION
          item {
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Text(
                  text = "Request Withdrawal",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                val withdrawableBalance =
                  if (isRealMoneyActive) profile.realAvailableBalance else profile.demoAvailableBalance
                val withdrawModeLabel = if (isRealMoneyActive) "Real-Money" else "Demo"
                Text(
                  text = "Available ($withdrawModeLabel): ${SecurityUtils.formatInr(withdrawableBalance)} (Min ${SecurityUtils.formatInr(appConfig.minWithdrawalAmount)})",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.primary,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  FilterChip(
                    selected = payoutMethod == "UPI",
                    onClick = { payoutMethod = "UPI" },
                    label = { Text("UPI Payout") },
                  )
                  FilterChip(
                    selected = payoutMethod == "BANK_TRANSFER",
                    onClick = { payoutMethod = "BANK_TRANSFER" },
                    label = { Text("Bank Transfer") },
                  )
                }

                OutlinedTextField(
                  value = withdrawAmountStr,
                  onValueChange = { withdrawAmountStr = it.filter { ch -> ch.isDigit() }.take(6) },
                  label = { Text("Withdrawal Amount") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("withdraw_amount_input"),
                )

                if (payoutMethod == "UPI") {
                  OutlinedTextField(
                    value = withdrawUpi,
                    onValueChange = { withdrawUpi = it },
                    label = { Text("Your UPI ID (e.g. name@okicici)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("withdraw_upi_input"),
                  )
                } else {
                  OutlinedTextField(
                    value = bankHolder,
                    onValueChange = { bankHolder = it },
                    label = { Text("Account Holder Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                  )
                  OutlinedTextField(
                    value = bankNumber,
                    onValueChange = { bankNumber = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Bank Account Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                      value = bankIfsc,
                      onValueChange = { bankIfsc = it.uppercase() },
                      label = { Text("IFSC Code") },
                      singleLine = true,
                      modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                      value = bankName,
                      onValueChange = { bankName = it },
                      label = { Text("Bank Name") },
                      singleLine = true,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }

                val withdrawAmount = withdrawAmountStr.toLongOrNull() ?: 0L
                Button(
                  onClick = {
                    onSubmitWithdrawal(
                      withdrawAmount,
                      payoutMethod,
                      withdrawUpi,
                      bankHolder,
                      bankNumber,
                      bankIfsc,
                      bankName,
                    )
                  },
                  enabled = !isBusy && withdrawAmount >= appConfig.minWithdrawalAmount,
                  modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_withdraw_button"),
                ) {
                  Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Submit Withdrawal Request")
                }
              }
            }
          }
        }

        else -> {
          // LEDGER & HISTORY SECTION
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf("All Ledger", "Deposits", "Withdrawals").forEachIndexed { idx, label ->
                FilterChip(
                  selected = historyFilter == idx,
                  onClick = { historyFilter = idx },
                  label = { Text(label) },
                )
              }
            }
          }

          when (historyFilter) {
            0 -> {
              if (transactions.isEmpty()) {
                item {
                  EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "No ledger entries",
                    description = "Credits and debits will be recorded automatically here.",
                  )
                }
              } else {
                items(transactions, key = { it.id }) { tx ->
                  TransactionLedgerRow(tx = tx)
                }
              }
            }

            1 -> {
              if (deposits.isEmpty()) {
                item {
                  EmptyStateCard(
                    icon = Icons.Filled.ArrowDownward,
                    title = "No deposit requests",
                    description = "Submit a UPI UTR reference in the Deposit tab to start.",
                  )
                }
              } else {
                items(deposits, key = { it.id }) { dep ->
                  Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(14.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = "${SecurityUtils.formatInr(dep.amount)} • ${dep.upiApp} • ${dep.balanceMode}",
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.Bold,
                        )
                        Text(
                          text = "UTR: ${dep.utrReference} • ${dep.gatewayVerificationStatus.replace('_', ' ')}",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (dep.gatewayOrderId.isNotBlank()) {
                          Text(
                            text = "${dep.gatewayProvider} Order: ${dep.gatewayOrderId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                          )
                        }
                        if (dep.rejectionReason.isNotBlank()) {
                          Text(
                            text = "Reason: ${dep.rejectionReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                          )
                        }
                        Text(
                          text = SecurityUtils.formatTimestamp(dep.createdAt),
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      WinPayStatusChip(status = dep.status)
                    }
                  }
                }
              }
            }

            else -> {
              if (withdrawals.isEmpty()) {
                item {
                  EmptyStateCard(
                    icon = Icons.Filled.AccountBalance,
                    title = "No withdrawal requests",
                    description = "Submitted UPI and bank payout requests appear here.",
                  )
                }
              } else {
                items(withdrawals, key = { it.id }) { w ->
                  Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(14.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = "${SecurityUtils.formatInr(w.amount)} • ${w.payoutMethod}",
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.Bold,
                        )
                        Text(
                          text =
                            if (w.payoutMethod == "UPI") "To: ${w.upiId}"
                            else "To: ${w.bankName} (${w.bankAccountNumber.takeLast(4)})",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (w.payoutReference.isNotBlank()) {
                          Text(
                            text = "Payout Ref: ${w.payoutReference}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                          )
                        }
                        if (w.rejectionReason.isNotBlank()) {
                          Text(
                            text = "Reason: ${w.rejectionReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                          )
                        }
                      }
                      WinPayStatusChip(status = w.status)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun copyText(context: Context, label: String, text: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
  clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun launchUpiIntent(
  context: Context,
  upiUri: String,
  packageName: String?,
  onShowNotice: (String) -> Unit,
) {
  val uri = Uri.parse(upiUri)
  val intent = Intent(Intent.ACTION_VIEW, uri).apply {
    if (!packageName.isNullOrBlank()) setPackage(packageName)
  }
  try {
    context.startActivity(intent)
  } catch (_: ActivityNotFoundException) {
    // Fallback to generic UPI chooser if specific app isn't installed
    try {
      context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), "Pay with UPI"))
    } catch (_: Exception) {
      onShowNotice("No UPI app installed on this device. Scan the QR or copy the UPI ID.")
    }
  }
}
