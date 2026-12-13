package com.example

import com.example.data.model.AppConfig
import com.example.data.model.OrderPackageCatalog
import com.example.data.remote.PaymentGatewayClient
import com.example.util.QrCodeUtils
import com.example.util.SecurityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WinPayLogicTest {

  @Test
  fun orderPackageCatalog_containsAllSevenExactTiers() {
    val expected =
      listOf(
        100L to 150L,
        200L to 300L,
        500L to 750L,
        1000L to 1500L,
        2000L to 3000L,
        5000L to 7500L,
        10000L to 15000L,
      )
    assertEquals(7, OrderPackageCatalog.tiers.size)
    assertEquals(expected, OrderPackageCatalog.tiers.map { it.price to it.reward })
  }

  @Test
  fun pbkdf2PasswordHash_verifiesValidAndRejectsInvalid() {
    val salt = SecurityUtils.generateSalt()
    val hash = SecurityUtils.hashPassword("WinPay@2026", salt)
    assertTrue(SecurityUtils.verifyPassword("WinPay@2026", salt, hash))
    assertFalse(SecurityUtils.verifyPassword("WrongPassword", salt, hash))
  }

  @Test
  fun sanitizeIdSegment_stripsInvalidCharacters() {
    val cleaned = SecurityUtils.sanitizeIdSegment("  utr#1234-abcd! ")
    assertEquals("UTR1234-ABCD", cleaned)
  }

  @Test
  fun upiUriBuilder_includesMerchantAmountAndRef() {
    val uri =
      QrCodeUtils.buildUpiPaymentUri(
        upiId = "winpay@upi",
        merchantName = "WINPAY",
        amount = 500L,
        transactionRef = "WPDEP1234",
      )
    assertTrue(uri.startsWith("upi://pay?"))
    assertTrue(uri.contains("pa=winpay%40upi"))
    assertTrue(uri.contains("am=500.00"))
    assertTrue(uri.contains("tr=WPDEP1234"))
    assertTrue(uri.contains("cu=INR"))
  }

  @Test
  fun appConfig_isRealMoneyActive_requiresAllFourComplianceFlags() {
    assertFalse(AppConfig().isRealMoneyActive())
    assertFalse(
      AppConfig(
        realMoneyEnabled = true,
        businessModelVerified = true,
        paymentGatewayVerified = true,
        legalComplianceVerified = false,
      ).isRealMoneyActive()
    )
    assertTrue(
      AppConfig(
        realMoneyEnabled = true,
        businessModelVerified = true,
        paymentGatewayVerified = true,
        legalComplianceVerified = true,
      ).isRealMoneyActive()
    )
  }

  @Test
  fun paymentGatewayClient_validateBackendUrl_enforcesHttpsAndRejectsPlaceholders() {
    assertEquals(
      "https://pay.winpay-live.in/",
      PaymentGatewayClient.validateBackendUrl("https://pay.winpay-live.in/"),
    )
    assertEquals(
      "http://10.0.2.2:8787/",
      PaymentGatewayClient.validateBackendUrl("http://10.0.2.2:8787"),
    )

    val rejected =
      listOf(
        "",
        "http://pay.winpay-live.in",
        "https://api.winpay.example.com",
      )
    rejected.forEach { badUrl ->
      var threw = false
      try {
        PaymentGatewayClient.validateBackendUrl(badUrl)
      } catch (_: IllegalArgumentException) {
        threw = true
      }
      assertTrue("Expected rejection for URL: $badUrl", threw)
    }
  }
}
