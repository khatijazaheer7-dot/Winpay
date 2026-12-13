package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppConfig
import com.example.data.model.ReferralRecord
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.WinPayStatusChip
import com.example.util.SecurityUtils

@Composable
fun ReferralAndProfileScreen(
  profile: UserProfile,
  appConfig: AppConfig,
  referrals: List<ReferralRecord>,
  isBusy: Boolean,
  onApplyReferralCode: (String) -> Unit,
  onSaveProfileAndPayout: (String, String, String, String, String, String) -> Unit,
  onOpenAdmin: () -> Unit,
  onLogout: () -> Unit,
  onShowNotice: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var applyRefInput by rememberSaveable { mutableStateOf("") }

  var displayName by rememberSaveable(profile.displayName) { mutableStateOf(profile.displayName) }
  var upiId by rememberSaveable(profile.upiId) { mutableStateOf(profile.upiId) }
  var bankHolder by rememberSaveable(profile.bankAccountHolder) { mutableStateOf(profile.bankAccountHolder) }
  var bankNumber by rememberSaveable(profile.bankAccountNumber) { mutableStateOf(profile.bankAccountNumber) }
  var bankIfsc by rememberSaveable(profile.bankIfsc) { mutableStateOf(profile.bankIfsc) }
  var bankName by rememberSaveable(profile.bankName) { mutableStateOf(profile.bankName) }

  val shareLink = "https://winpay.app/invite?ref=${profile.referralCode}"

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Text(
          text = "Referrals & Profile",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      // Referral Hero Card
      item {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.extraLarge),
        ) {
          Image(
            painter = painterResource(id = R.drawable.winpay_referral_art_1797175146121),
            contentDescription = "WINPAY Referral Program artwork",
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
          )
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(
                  Brush.verticalGradient(
                    colors = listOf(Color(0xFF0B132B).copy(alpha = 0.65f), Color(0xFF0B132B).copy(alpha = 0.94f))
                  )
                )
                .padding(18.dp),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "EARN ${SecurityUtils.formatInr(appConfig.referralRewardAmount)} DEMO REWARD",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "Invite Verified Members",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
              )
              Text(
                text = "Referral rewards are credited in Demo Bonus Balance only after the invited user completes mobile verification and passes Admin eligibility review.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
              )
              Spacer(Modifier.height(4.dp))
              Text(
                text = "Your Code: ${profile.referralCode}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                  onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("WINPAY Referral Code", profile.referralCode))
                    onShowNotice("Referral code ${profile.referralCode} copied.")
                  },
                  modifier = Modifier.weight(1f).height(48.dp).testTag("copy_referral_button"),
                ) {
                  Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Copy Code")
                }
                Button(
                  onClick = {
                    val sendIntent =
                      Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                          Intent.EXTRA_TEXT,
                          "Join WINPAY Demo Sandbox with my referral code ${profile.referralCode}: $shareLink",
                        )
                      }
                    context.startActivity(Intent.createChooser(sendIntent, "Share WINPAY Referral Link"))
                  },
                  modifier = Modifier.weight(1f).height(48.dp).testTag("share_referral_button"),
                ) {
                  Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Share Link")
                }
              }
            }
          }
        }
      }

      if (profile.referredByCode.isBlank() && appConfig.referralEnabled) {
        item {
          Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text("Have a friend's referral code?", style = MaterialTheme.typography.titleSmall)
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedTextField(
                  value = applyRefInput,
                  onValueChange = { applyRefInput = it.uppercase().take(20) },
                  label = { Text("Enter Code") },
                  singleLine = true,
                  modifier = Modifier.weight(1f),
                )
                Button(
                  onClick = { onApplyReferralCode(applyRefInput) },
                  enabled = !isBusy && applyRefInput.length >= 4,
                  modifier = Modifier.height(50.dp),
                ) {
                  Text("Apply")
                }
              }
            }
          }
        }
      }

      // Referral History
      item {
        SectionHeader(title = "Referral History (${referrals.size})")
      }

      if (referrals.isEmpty()) {
        item {
          EmptyStateCard(
            icon = Icons.Filled.GroupAdd,
            title = "No referrals yet",
            description = "Share your unique referral link with friends to track verified referrals here.",
          )
        }
      } else {
        items(referrals, key = { it.id }) { ref ->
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
                  text = "${ref.referredUserName} • ${SecurityUtils.formatInr(ref.rewardAmount)}",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = ref.eligibilityNote,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              WinPayStatusChip(status = ref.status)
            }
          }
        }
      }

      // Profile & Payout Settings
      item {
        SectionHeader(title = "Customer Profile & Payouts")
      }

      item {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text("Unique User ID: ${profile.customerCode}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text("Mobile: ${profile.phoneNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Email: ${profile.email}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              if (profile.phoneVerified) {
                Icon(Icons.Filled.Verified, contentDescription = "Verified", tint = MaterialTheme.colorScheme.primary)
              }
            }

            OutlinedTextField(
              value = displayName,
              onValueChange = { displayName = it },
              label = { Text("Display Name") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = upiId,
              onValueChange = { upiId = it },
              label = { Text("Saved Withdrawal UPI ID") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = bankHolder,
              onValueChange = { bankHolder = it },
              label = { Text("Bank Account Holder") },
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
            Button(
              onClick = {
                onSaveProfileAndPayout(displayName, upiId, bankHolder, bankNumber, bankIfsc, bankName)
              },
              enabled = !isBusy,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_profile_button"),
            ) {
              Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Save Profile & Bank Details")
            }
          }
        }
      }

      // Admin Dashboard Entry & Logout
      item {
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            FilledTonalButton(
              onClick = onOpenAdmin,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("profile_admin_button"),
            ) {
              Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Open Password-Protected Admin Dashboard")
            }
            OutlinedButton(
              onClick = onLogout,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("secure_logout_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Secure Logout")
            }
          }
        }
      }
    }
  }
}
