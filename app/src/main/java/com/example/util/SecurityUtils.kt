package com.example.util

import com.google.firebase.Timestamp
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object SecurityUtils {
  private val secureRandom = SecureRandom()
  private val codeAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

  fun generateSalt(): String {
    val bytes = ByteArray(16)
    secureRandom.nextBytes(bytes)
    return Base64.getEncoder().encodeToString(bytes)
  }

  fun hashPassword(password: String, saltBase64: String): String {
    val salt = Base64.getDecoder().decode(saltBase64)
    val spec = PBEKeySpec(password.toCharArray(), salt, 65536, 256)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val hash = factory.generateSecret(spec).encoded
    return hash.joinToString("") { "%02x".format(it) }
  }

  fun verifyPassword(password: String, saltBase64: String, expectedHashHex: String): Boolean {
    val computed = hashPassword(password, saltBase64)
    return MessageDigest.isEqual(computed.toByteArray(), expectedHashHex.toByteArray())
  }

  fun generateCustomerCode(uid: String): String {
    val suffix = uid.filter { it.isLetterOrDigit() }.uppercase(Locale.US).take(6).ifEmpty {
      (1..6).map { codeAlphabet[secureRandom.nextInt(codeAlphabet.length)] }.joinToString("")
    }
    return "WP$suffix"
  }

  fun generateReferralCode(uid: String): String {
    val seed = uid.filter { it.isLetterOrDigit() }.uppercase(Locale.US).take(4)
    val rand = (1..4).map { codeAlphabet[secureRandom.nextInt(codeAlphabet.length)] }.joinToString("")
    return "WIN$seed$rand".take(12)
  }

  fun generatePaymentOrderRef(): String {
    val rand = (1..8).map { codeAlphabet[secureRandom.nextInt(codeAlphabet.length)] }.joinToString("")
    return "WPDEP$rand"
  }

  fun generateDemoOtp(): String {
    val code = 100000 + secureRandom.nextInt(900000)
    return code.toString()
  }

  fun sanitizeIdSegment(input: String): String {
    return input.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9_\\-]"), "")
  }

  fun formatInr(amount: Long): String {
    val inLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()
    val formatter = NumberFormat.getNumberInstance(inLocale)
    return "₹${formatter.format(amount)}"
  }

  fun formatTimestamp(timestamp: Timestamp?): String {
    if (timestamp == null) return "Just now"
    val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    return sdf.format(timestamp.toDate())
  }
}
