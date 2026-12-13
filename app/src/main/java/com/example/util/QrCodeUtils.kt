package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.ByteArrayOutputStream
import java.net.URLEncoder

object QrCodeUtils {

  private fun urlEncode(value: String): String =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20")

  fun buildUpiPaymentUri(
    upiId: String,
    merchantName: String,
    amount: Long,
    transactionRef: String,
    note: String = "WINPAY Sandbox Deposit",
  ): String {
    val safePa = urlEncode(upiId.ifBlank { "winpay.merchant@upi" })
    val safePn = urlEncode(merchantName.ifBlank { "WINPAY" })
    val safeTn = urlEncode(note)
    val safeTr = urlEncode(transactionRef)
    val amountParam = if (amount > 0L) "&am=$amount.00" else ""
    return "upi://pay?pa=$safePa&pn=$safePn$amountParam&cu=INR&tr=$safeTr&tn=$safeTn"
  }

  fun generateQrBitmap(content: String, sizePx: Int = 512): ImageBitmap? {
    return try {
      val hints = mapOf(EncodeHintType.MARGIN to 1)
      val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
      val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
      for (x in 0 until sizePx) {
        for (y in 0 until sizePx) {
          bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
        }
      }
      bitmap.asImageBitmap()
    } catch (_: Exception) {
      null
    }
  }

  fun encodeUriToCompressedBase64(context: Context, uri: Uri): String? {
    return try {
      val stream = context.contentResolver.openInputStream(uri) ?: return null
      val original = stream.use { BitmapFactory.decodeStream(it) } ?: return null
      val maxDim = 420
      val ratio = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1f)
      val targetW = (original.width * ratio).toInt().coerceAtLeast(1)
      val targetH = (original.height * ratio).toInt().coerceAtLeast(1)
      val scaled = Bitmap.createScaledBitmap(original, targetW, targetH, true)
      val out = ByteArrayOutputStream()
      scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
      val bytes = out.toByteArray()
      if (bytes.size > 240_000) null else Base64.encodeToString(bytes, Base64.NO_WRAP)
    } catch (_: Exception) {
      null
    }
  }

  fun decodeBase64ToImageBitmap(base64: String?): ImageBitmap? {
    if (base64.isNullOrBlank()) return null
    return try {
      val bytes = Base64.decode(base64, Base64.DEFAULT)
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: Exception) {
      null
    }
  }
}
