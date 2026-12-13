package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AppConfig
import com.example.data.model.AuditLog
import com.example.data.model.DepositRequest
import com.example.data.model.OrderRecord
import com.example.data.model.ReferralRecord
import com.example.data.model.UserProfile
import com.example.data.model.WithdrawalRequest
import com.example.ui.components.WinPayStatusChip
import com.example.util.QrCodeUtils
import com.example.util.SecurityUtils

@Composable
fun AdminDepositCard(
  deposit: DepositRequest,
  isBusy: Boolean,
  onApprove: () -> Unit,
  onReject: (String) -> Unit,
) {
  var showRejectDialog by remember { mutableStateOf(false) }
  var rejectReason by remember { mutableStateOf("UTR not found in gateway settlement") }

  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${deposit.userDisplayName} • ${SecurityUtils.formatInr(deposit.amount)} (${deposit.balanceMode})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "UTR: ${deposit.utrReference} • Gateway: ${deposit.gatewayProvider}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          if (deposit.gatewayOrderId.isNotBlank() || deposit.gatewayPaymentId.isNotBlank()) {
            Text(
              text = "Order: ${deposit.gatewayOrderId.ifBlank { "-" }} • Payment: ${deposit.gatewayPaymentId.ifBlank { "-" }}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Text(
            text = "Order Ref: ${deposit.paymentOrderRef} • ${SecurityUtils.formatTimestamp(deposit.createdAt)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          WinPayStatusChip(status = deposit.status)
          WinPayStatusChip(status = deposit.gatewayVerificationStatus)
        }
      }

      if (deposit.status == "PENDING") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = onApprove,
            enabled = !isBusy,
            modifier = Modifier.weight(1f).height(48.dp).testTag("approve_deposit_${deposit.id}"),
          ) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Approve")
          }
          OutlinedButton(
            onClick = { showRejectDialog = true },
            enabled = !isBusy,
            modifier = Modifier.weight(1f).height(48.dp).testTag("reject_deposit_${deposit.id}"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Reject")
          }
        }
      }
    }
  }

  if (showRejectDialog) {
    AlertDialog(
      onDismissRequest = { showRejectDialog = false },
      title = { Text("Reject Deposit") },
      text = {
        OutlinedTextField(
          value = rejectReason,
          onValueChange = { rejectReason = it },
          label = { Text("Rejection Reason") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onReject(rejectReason)
            showRejectDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) { Text("Confirm Reject") }
      },
      dismissButton = {
        TextButton(onClick = { showRejectDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
fun AdminWithdrawalCard(
  withdrawal: WithdrawalRequest,
  isBusy: Boolean,
  hasGatewayBackend: Boolean,
  onSettleViaGateway: () -> Unit,
  onApprove: (String) -> Unit,
  onReject: (String) -> Unit,
) {
  var showApproveDialog by remember { mutableStateOf(false) }
  var showRejectDialog by remember { mutableStateOf(false) }
  var payoutRef by remember { mutableStateOf("PAYOUT${System.currentTimeMillis() % 100000}") }
  var rejectReason by remember { mutableStateOf("Payout verification mismatch") }

  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${withdrawal.userDisplayName} • ${SecurityUtils.formatInr(withdrawal.amount)}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              if (withdrawal.payoutMethod == "UPI") "UPI: ${withdrawal.upiId}"
              else "Bank: ${withdrawal.bankAccountHolder} • ${withdrawal.bankAccountNumber} (${withdrawal.bankIfsc})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "${withdrawal.balanceMode} • ${withdrawal.gatewayProvider} • ${SecurityUtils.formatTimestamp(withdrawal.createdAt)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (withdrawal.gatewayPayoutId.isNotBlank()) {
            Text(
              text = "Gateway Payout ID: ${withdrawal.gatewayPayoutId}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
        WinPayStatusChip(status = withdrawal.status)
      }

      if (withdrawal.status == "PENDING") {
        if (hasGatewayBackend) {
          Button(
            onClick = onSettleViaGateway,
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gateway_payout_${withdrawal.id}"),
          ) {
            Icon(Icons.Filled.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Pay via Gateway")
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(
            onClick = { showApproveDialog = true },
            enabled = !isBusy,
            modifier = Modifier.weight(1f).height(48.dp),
          ) {
            Text("Manual Settle")
          }
          OutlinedButton(
            onClick = { showRejectDialog = true },
            enabled = !isBusy,
            modifier = Modifier.weight(1f).height(48.dp),
          ) {
            Text("Reject & Refund")
          }
        }
      }
    }
  }

  if (showApproveDialog) {
    AlertDialog(
      onDismissRequest = { showApproveDialog = false },
      title = { Text("Settle Withdrawal") },
      text = {
        OutlinedTextField(
          value = payoutRef,
          onValueChange = { payoutRef = it },
          label = { Text("Payout Reference ID") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(onClick = {
          onApprove(payoutRef)
          showApproveDialog = false
        }) { Text("Mark Settled") }
      },
      dismissButton = {
        TextButton(onClick = { showApproveDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showRejectDialog) {
    AlertDialog(
      onDismissRequest = { showRejectDialog = false },
      title = { Text("Reject & Refund Withdrawal") },
      text = {
        OutlinedTextField(
          value = rejectReason,
          onValueChange = { rejectReason = it },
          label = { Text("Rejection Reason") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onReject(rejectReason)
            showRejectDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) { Text("Reject & Refund") }
      },
      dismissButton = {
        TextButton(onClick = { showRejectDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
fun AdminOrderCard(
  order: OrderRecord,
  isBusy: Boolean,
  onComplete: () -> Unit,
  onCancel: () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${order.userDisplayName} • ${SecurityUtils.formatInr(order.packagePrice)} -> ${SecurityUtils.formatInr(order.rewardAmount)}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${order.backingSource} • ${SecurityUtils.formatTimestamp(order.createdAt)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        WinPayStatusChip(status = order.status)
      }
      if (order.status == "ACTIVE") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = onComplete,
            enabled = !isBusy,
            modifier = Modifier.weight(1f).height(48.dp),
          ) { Text("Settle Reward") }
          OutlinedButton(
            onClick = onCancel,
            enabled = !isBusy,
            modifier = Modifier.weight(1f).height(48.dp),
          ) { Text("Cancel & Refund") }
        }
      }
    }
  }
}

@Composable
fun AdminReferralCard(
  referral: ReferralRecord,
  isBusy: Boolean,
  onApprove: () -> Unit,
  onReject: (String) -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Referred: ${referral.referredUserName} • ${SecurityUtils.formatInr(referral.rewardAmount)}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Code: ${referral.referrerCode} • ${referral.eligibilityNote}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        WinPayStatusChip(status = referral.status)
      }
      if (referral.status == "PENDING_VERIFICATION") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = onApprove,
            enabled = !isBusy,
            modifier = Modifier.weight(1f).height(48.dp),
          ) { Text("Verify & Credit") }
          OutlinedButton(
            onClick = { onReject("Eligibility requirements not met") },
            enabled = !isBusy,
            modifier = Modifier.weight(1f).height(48.dp),
          ) { Text("Reject") }
        }
      }
    }
  }
}

@Composable
fun AdminUserCard(
  user: UserProfile,
  isBusy: Boolean,
  onToggleStatus: () -> Unit,
  onGrantAdmin: () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${user.displayName} (${user.customerCode})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${user.email} • ${user.phoneNumber.ifBlank { "No phone" }}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "Demo: ${SecurityUtils.formatInr(user.demoAvailableBalance)} | Pend: ${SecurityUtils.formatInr(user.demoPendingBalance)} | Bonus: ${SecurityUtils.formatInr(user.demoBonusBalance)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          if (user.realAvailableBalance > 0L || user.realPendingBalance > 0L) {
            Text(
              text = "Real: ${SecurityUtils.formatInr(user.realAvailableBalance)} | Real Pend: ${SecurityUtils.formatInr(user.realPendingBalance)}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.tertiary,
            )
          }
        }
        WinPayStatusChip(status = user.accountStatus)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = onToggleStatus,
          enabled = !isBusy,
          modifier = Modifier.weight(1f).height(48.dp),
        ) {
          Text(if (user.accountStatus == "ACTIVE") "Suspend" else "Activate")
        }
        OutlinedButton(
          onClick = onGrantAdmin,
          enabled = !isBusy,
          modifier = Modifier.weight(1f).height(48.dp),
        ) {
          Text("Grant Admin")
        }
      }
    }
  }
}

@Composable
fun AdminSettingsAndQrSection(
  appConfig: AppConfig,
  isBusy: Boolean,
  onSaveConfig: (AppConfig) -> Unit,
  onTestGatewayHealth: (String) -> Unit,
  onShowNotice: (String) -> Unit,
) {
  val context = LocalContext.current

  var joiningBonusStr by rememberSaveable(appConfig.joiningBonusAmount) { mutableStateOf(appConfig.joiningBonusAmount.toString()) }
  var referralRewardStr by rememberSaveable(appConfig.referralRewardAmount) { mutableStateOf(appConfig.referralRewardAmount.toString()) }
  var joiningEnabled by rememberSaveable(appConfig.joiningBonusEnabled) { mutableStateOf(appConfig.joiningBonusEnabled) }
  var referralEnabled by rememberSaveable(appConfig.referralEnabled) { mutableStateOf(appConfig.referralEnabled) }
  var merchantUpiId by rememberSaveable(appConfig.merchantUpiId) { mutableStateOf(appConfig.merchantUpiId) }
  var merchantName by rememberSaveable(appConfig.merchantName) { mutableStateOf(appConfig.merchantName) }
  var qrBase64 by rememberSaveable(appConfig.upiQrImageBase64) { mutableStateOf(appConfig.upiQrImageBase64) }
  var rewardPoolStr by rememberSaveable(appConfig.rewardPoolBalance) { mutableStateOf(appConfig.rewardPoolBalance.toString()) }
  var minWithdrawStr by rememberSaveable(appConfig.minWithdrawalAmount) { mutableStateOf(appConfig.minWithdrawalAmount.toString()) }

  var gatewayProvider by rememberSaveable(appConfig.gatewayProvider) {
    mutableStateOf(appConfig.gatewayProvider.ifBlank { "RAZORPAY" })
  }
  var gatewayBackendUrl by rememberSaveable(appConfig.gatewayBackendUrl) {
    mutableStateOf(appConfig.gatewayBackendUrl)
  }
  var razorpayKeyId by rememberSaveable(appConfig.razorpayKeyId) {
    mutableStateOf(appConfig.razorpayKeyId)
  }

  var bizVerified by rememberSaveable(appConfig.businessModelVerified) { mutableStateOf(appConfig.businessModelVerified) }
  var gwVerified by rememberSaveable(appConfig.paymentGatewayVerified) { mutableStateOf(appConfig.paymentGatewayVerified) }
  var legalVerified by rememberSaveable(appConfig.legalComplianceVerified) { mutableStateOf(appConfig.legalComplianceVerified) }
  var realMoneyEnabled by rememberSaveable(appConfig.realMoneyEnabled) { mutableStateOf(appConfig.realMoneyEnabled) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        val encoded = QrCodeUtils.encodeUriToCompressedBase64(context, uri)
        if (encoded != null) {
          qrBase64 = encoded
          onShowNotice("QR image loaded. Tap 'Save Settings & UPI QR' to publish.")
        } else {
          onShowNotice("Could not encode image or file too large.")
        }
      }
    }

  val previewBitmap = remember(qrBase64) { QrCodeUtils.decodeBase64ToImageBitmap(qrBase64) }

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text("UPI ID & QR Management", style = MaterialTheme.typography.titleMedium)

      OutlinedTextField(
        value = merchantUpiId,
        onValueChange = { merchantUpiId = it },
        label = { Text("Merchant UPI ID") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_upi_id_input"),
      )
      OutlinedTextField(
        value = merchantName,
        onValueChange = { merchantName = it },
        label = { Text("Merchant Display Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      if (previewBitmap != null) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = Color.White,
          modifier = Modifier.size(160.dp).align(Alignment.CenterHorizontally),
        ) {
          Image(
            bitmap = previewBitmap,
            contentDescription = "Uploaded Merchant UPI QR",
            modifier = Modifier.fillMaxSize().padding(8.dp),
          )
        }
      } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(Modifier.width(8.dp))
          Text(
            text = "Using Dynamic ZXing UPI QR generated from Merchant UPI ID.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          modifier = Modifier.weight(1f).height(48.dp).testTag("admin_upload_qr_button"),
        ) {
          Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(if (previewBitmap == null) "Upload QR" else "Change QR")
        }
        if (previewBitmap != null) {
          OutlinedButton(
            onClick = { qrBase64 = null },
            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_remove_qr_button"),
          ) {
            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Remove QR")
          }
        }
      }

      HorizontalDivider()
      Text("Bonus & Reward Configuration", style = MaterialTheme.typography.titleMedium)

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = joiningBonusStr,
          onValueChange = { joiningBonusStr = it.filter { ch -> ch.isDigit() } },
          label = { Text("Joining Bonus (₹)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          value = referralRewardStr,
          onValueChange = { referralRewardStr = it.filter { ch -> ch.isDigit() } },
          label = { Text("Referral Reward (₹)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = rewardPoolStr,
          onValueChange = { rewardPoolStr = it.filter { ch -> ch.isDigit() } },
          label = { Text("Reward Pool Funds (₹)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          value = minWithdrawStr,
          onValueChange = { minWithdrawStr = it.filter { ch -> ch.isDigit() } },
          label = { Text("Min Withdrawal (₹)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
      }

      AdminSwitchRow("Joining Bonus Enabled", joiningEnabled) { joiningEnabled = it }
      AdminSwitchRow("Referral Rewards Enabled", referralEnabled) { referralEnabled = it }

      HorizontalDivider()
      Text("Authorized Payment Gateway Settings", style = MaterialTheme.typography.titleMedium)
      Text(
        text = "Private Razorpay/Cashfree secret keys and webhooks are stored strictly on your /backend Node.js + PostgreSQL server.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("RAZORPAY", "CASHFREE", "MANUAL_UPI").forEach { providerOption ->
          FilterChip(
            selected = gatewayProvider == providerOption,
            onClick = { gatewayProvider = providerOption },
            label = { Text(providerOption) },
          )
        }
      }
      OutlinedTextField(
        value = gatewayBackendUrl,
        onValueChange = { gatewayBackendUrl = it },
        label = { Text("Gateway Backend HTTPS URL") },
        placeholder = { Text("https://winpay-api.yourdomain.com") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_gateway_url_input"),
      )
      OutlinedTextField(
        value = razorpayKeyId,
        onValueChange = { razorpayKeyId = it },
        label = { Text("Razorpay Public Key ID (rzp_live_... or rzp_test_...)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_razorpay_key_input"),
      )
      OutlinedButton(
        onClick = { onTestGatewayHealth(gatewayBackendUrl) },
        enabled = !isBusy && gatewayBackendUrl.isNotBlank(),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_test_gateway_button"),
      ) {
        Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Test Gateway Connection")
      }

      HorizontalDivider()
      Text("Real-Money Activation & Compliance Gate", style = MaterialTheme.typography.titleMedium)
      Text(
        text = "Real-money deposits, rewards, and payouts remain locked until all three compliance checks are verified.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      AdminSwitchRow("1. Business Model Sustainability Verified", bizVerified) {
        bizVerified = it
        if (!it) realMoneyEnabled = false
      }
      AdminSwitchRow("2. Authorized Payment Gateway Integrated", gwVerified) {
        gwVerified = it
        if (!it) realMoneyEnabled = false
      }
      AdminSwitchRow("3. Legal & Regulatory Compliance Approved", legalVerified) {
        legalVerified = it
        if (!it) realMoneyEnabled = false
      }
      AdminSwitchRow(
        label = "Activate Real-Money Mode",
        checked = realMoneyEnabled && bizVerified && gwVerified && legalVerified,
        enabled = bizVerified && gwVerified && legalVerified,
      ) { realMoneyEnabled = it }

      Button(
        onClick = {
          onSaveConfig(
            appConfig.copy(
              joiningBonusAmount = joiningBonusStr.toLongOrNull() ?: 200L,
              referralRewardAmount = referralRewardStr.toLongOrNull() ?: 500L,
              joiningBonusEnabled = joiningEnabled,
              referralEnabled = referralEnabled,
              merchantUpiId = merchantUpiId,
              merchantName = merchantName,
              upiQrImageBase64 = qrBase64,
              rewardPoolBalance = rewardPoolStr.toLongOrNull() ?: 500000L,
              minWithdrawalAmount = minWithdrawStr.toLongOrNull() ?: 100L,
              gatewayProvider = gatewayProvider,
              gatewayBackendUrl = gatewayBackendUrl.trim(),
              razorpayKeyId = razorpayKeyId.trim(),
              businessModelVerified = bizVerified,
              paymentGatewayVerified = gwVerified,
              legalComplianceVerified = legalVerified,
              realMoneyEnabled = realMoneyEnabled && bizVerified && gwVerified && legalVerified,
            )
          )
        },
        enabled = !isBusy,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_save_config_button"),
      ) {
        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Save Settings & UPI QR")
      }
    }
  }
}

@Composable
private fun AdminSwitchRow(
  label: String,
  checked: Boolean,
  enabled: Boolean = true,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
  }
}

@Composable
fun AdminAuditLogCard(log: AuditLog) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = log.action,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = SecurityUtils.formatTimestamp(log.createdAt),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(text = log.details, style = MaterialTheme.typography.bodySmall)
      Text(
        text = "Actor: ${log.actorEmail} • Target: ${log.targetType}/${log.targetId}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
