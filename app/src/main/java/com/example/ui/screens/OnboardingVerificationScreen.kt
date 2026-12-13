package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AppConfig
import com.example.data.model.UserProfile
import com.example.ui.components.DemoSandboxBanner
import com.example.ui.viewmodel.CustomerFeedback
import com.example.util.SecurityUtils

@Composable
fun OnboardingVerificationScreen(
  profile: UserProfile,
  appConfig: AppConfig,
  feedback: CustomerFeedback,
  onRequestOtp: (String) -> Unit,
  onVerifyAndComplete: (String, String, String, String) -> Unit,
  onLogout: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var displayName by rememberSaveable(profile.userId) { mutableStateOf(profile.displayName) }
  var phoneNumber by rememberSaveable(profile.userId) { mutableStateOf(profile.phoneNumber) }
  var otpCode by rememberSaveable { mutableStateOf("") }
  var referralCode by rememberSaveable { mutableStateOf(profile.referredByCode) }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .systemBarsPadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier
          .widthIn(max = 560.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "Complete Registration",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "Verify your mobile number to activate your wallet",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        TextButton(
          onClick = onLogout,
          modifier = Modifier.testTag("onboarding_logout_button"),
        ) {
          Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout", modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Logout")
        }
      }

      DemoSandboxBanner(appConfig = appConfig)

      // Unique User ID Card
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.Badge,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp),
          )
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Your Unique WINPAY User ID",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = profile.customerCode,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer,
          ) {
            Text(
              text = "+${SecurityUtils.formatInr(appConfig.joiningBonusAmount)} Bonus",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
        }
      }

      if (feedback.message != null) {
        Card(
          colors =
            CardDefaults.cardColors(
              containerColor =
                if (feedback.isError) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.primaryContainer
            ),
          shape = MaterialTheme.shapes.medium,
        ) {
          Text(
            text = feedback.message,
            style = MaterialTheme.typography.bodyMedium,
            color =
              if (feedback.isError) MaterialTheme.colorScheme.onErrorContainer
              else MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(14.dp),
          )
        }
      }

      // Profile & Mobile Verification Form
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = { Text("Full Name") },
            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_name_input"),
          )

          OutlinedTextField(
            value = phoneNumber,
            onValueChange = { input ->
              if (input.length <= 15) phoneNumber = input.filter { it.isDigit() || it == '+' }
            },
            label = { Text("Mobile Number (e.g. +919876543210)") },
            leadingIcon = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_phone_input"),
          )

          OutlinedButton(
            onClick = { onRequestOtp(phoneNumber) },
            enabled = !feedback.isBusy,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("send_otp_button"),
          ) {
            Text("Send Sandbox Verification OTP")
          }

          if (feedback.generatedSandboxOtp != null) {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
              Text(
                text = "Sandbox OTP Code: ${feedback.generatedSandboxOtp} (Live SMS OTP requires enabling Phone Auth in Firebase Console)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(10.dp),
              )
            }
          }

          OutlinedTextField(
            value = otpCode,
            onValueChange = { input ->
              if (input.length <= 6) otpCode = input.filter { it.isDigit() }
            },
            label = { Text("6-Digit Verification OTP") },
            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_otp_input"),
          )

          OutlinedTextField(
            value = referralCode,
            onValueChange = { referralCode = it.uppercase().take(20) },
            label = { Text("Referral Code (Optional)") },
            leadingIcon = { Icon(Icons.Filled.CardGiftcard, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_referral_input"),
          )

          Spacer(Modifier.height(4.dp))

          Button(
            onClick = {
              onVerifyAndComplete(displayName, phoneNumber, otpCode, referralCode)
            },
            enabled = !feedback.isBusy,
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("verify_register_button"),
          ) {
            if (feedback.isBusy) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
              )
            } else {
              Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(Modifier.width(8.dp))
              val bonusLabel =
                if (appConfig.joiningBonusEnabled) {
                  "Verify & Claim ${SecurityUtils.formatInr(appConfig.joiningBonusAmount)} Bonus"
                } else {
                  "Verify & Complete Registration"
                }
              Text(bonusLabel)
            }
          }
        }
      }
    }
  }
}
