package com.example.data.remote

import com.example.BuildConfig
import com.example.data.model.AppConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.tasks.await
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

@JsonClass(generateAdapter = false)
data class GatewayHealthResponse(
  val ok: Boolean = false,
  val service: String = "",
  val razorpayConfigured: Boolean = false,
  val cashfreeConfigured: Boolean = false,
  val postgresConfigured: Boolean = false,
  val razorpayKeyId: String = "",
  val cashfreeEnv: String = "",
)

@JsonClass(generateAdapter = false)
data class CreateGatewayOrderRequest(
  val amountInr: Long,
  val provider: String,
  val balanceMode: String,
  val customerPhone: String,
  val receiptRef: String,
)

@JsonClass(generateAdapter = false)
data class CreateGatewayOrderResponse(
  val provider: String = "",
  val gatewayOrderId: String = "",
  val paymentSessionId: String = "",
  val amountInr: Long = 0L,
  val currency: String = "INR",
  val checkoutUrl: String = "",
  val keyId: String = "",
)

@JsonClass(generateAdapter = false)
data class VerifyGatewayPaymentRequest(
  val provider: String,
  val gatewayOrderId: String,
  val gatewayPaymentId: String,
  val gatewaySignature: String,
  val utrReference: String,
  val amountInr: Long,
)

@JsonClass(generateAdapter = false)
data class VerifyGatewayPaymentResponse(
  val verified: Boolean = false,
  val provider: String = "",
  val gatewayOrderId: String = "",
  val gatewayPaymentId: String = "",
  val utrReference: String = "",
  val gatewayVerificationStatus: String = "AWAITING_SERVER_VERIFICATION",
  val verificationSource: String = "",
  val serverProof: String = "",
)

@JsonClass(generateAdapter = false)
data class InitiatePayoutRequest(
  val amountInr: Long,
  val payoutMethod: String,
  val upiId: String,
  val bankAccountNumber: String,
  val bankIfsc: String,
  val accountHolderName: String,
  val referenceId: String,
)

@JsonClass(generateAdapter = false)
data class InitiatePayoutResponse(
  val gatewayPayoutId: String = "",
  val status: String = "",
  val utr: String = "",
)

private interface WinPayGatewayApi {
  @GET("api/v1/health")
  suspend fun health(): GatewayHealthResponse

  @POST("api/v1/payments/orders")
  suspend fun createPaymentOrder(
    @Header("Authorization") bearerAuth: String,
    @Body request: CreateGatewayOrderRequest,
  ): CreateGatewayOrderResponse

  @POST("api/v1/payments/verify")
  suspend fun verifyPayment(
    @Header("Authorization") bearerAuth: String,
    @Body request: VerifyGatewayPaymentRequest,
  ): VerifyGatewayPaymentResponse

  @POST("api/v1/payouts/initiate")
  suspend fun initiatePayout(
    @Header("Authorization") bearerAuth: String,
    @Body request: InitiatePayoutRequest,
  ): InitiatePayoutResponse
}

object PaymentGatewayClient {

  private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

  private val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(25, TimeUnit.SECONDS)
      .writeTimeout(20, TimeUnit.SECONDS)
      .addInterceptor(
        HttpLoggingInterceptor().apply {
          level =
            if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
            else HttpLoggingInterceptor.Level.NONE
        }
      )
      .build()

  fun resolveEffectiveBackendUrl(appConfig: AppConfig): String {
    val configured = appConfig.gatewayBackendUrl.trim()
    if (configured.isNotEmpty()) return configured
    val buildUrl = BuildConfig.PAYMENT_BACKEND_BASE_URL.trim()
    return if (buildUrl.contains("winpay.example.com")) "" else buildUrl
  }

  fun validateBackendUrl(rawUrl: String): String {
    val cleaned = rawUrl.trim().trimEnd('/')
    require(cleaned.isNotBlank()) {
      "Payment Gateway Backend URL is not configured yet. Deploy /backend and set its HTTPS URL in Admin Settings."
    }
    val uri = URI(cleaned)
    val scheme = (uri.scheme ?: "").lowercase()
    val host = (uri.host ?: "").lowercase()
    require(host.isNotBlank()) { "Invalid Payment Gateway Backend URL host." }
    require(!host.endsWith("example.com")) {
      "Replace the placeholder backend URL with your live deployed gateway server URL."
    }
    val isLocalDev = host == "10.0.2.2" || host == "localhost" || host == "127.0.0.1"
    require(scheme == "https" || (scheme == "http" && isLocalDev)) {
      "Payment Gateway Backend URL must use HTTPS."
    }
    return "$cleaned/"
  }

  private fun createApi(baseUrl: String): WinPayGatewayApi {
    val validBaseUrl = validateBackendUrl(baseUrl)
    return Retrofit.Builder()
      .baseUrl(validBaseUrl)
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(WinPayGatewayApi::class.java)
  }

  private suspend fun requireBearerToken(): String {
    val user =
      Firebase.auth.currentUser
        ?: throw IllegalStateException("Please sign in with Google before calling the payment server.")
    val tokenResult = user.getIdToken(false).await()
    val token = tokenResult.token
    require(!token.isNullOrBlank()) { "Failed to acquire Firebase authentication token." }
    return "Bearer $token"
  }

  suspend fun checkHealth(baseUrl: String): Result<GatewayHealthResponse> {
    return try {
      val api = createApi(baseUrl)
      Result.success(api.health())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun createOrder(
    appConfig: AppConfig,
    amountInr: Long,
    provider: String,
    balanceMode: String,
    customerPhone: String,
    receiptRef: String,
  ): Result<CreateGatewayOrderResponse> {
    return try {
      val baseUrl = resolveEffectiveBackendUrl(appConfig)
      val api = createApi(baseUrl)
      val bearer = requireBearerToken()
      val response =
        api.createPaymentOrder(
          bearerAuth = bearer,
          request =
            CreateGatewayOrderRequest(
              amountInr = amountInr,
              provider = provider,
              balanceMode = balanceMode,
              customerPhone = customerPhone,
              receiptRef = receiptRef,
            ),
        )
      Result.success(response)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun verifyPayment(
    appConfig: AppConfig,
    provider: String,
    gatewayOrderId: String,
    gatewayPaymentId: String,
    gatewaySignature: String,
    utrReference: String,
    amountInr: Long,
  ): Result<VerifyGatewayPaymentResponse> {
    return try {
      val baseUrl = resolveEffectiveBackendUrl(appConfig)
      val api = createApi(baseUrl)
      val bearer = requireBearerToken()
      val response =
        api.verifyPayment(
          bearerAuth = bearer,
          request =
            VerifyGatewayPaymentRequest(
              provider = provider,
              gatewayOrderId = gatewayOrderId,
              gatewayPaymentId = gatewayPaymentId,
              gatewaySignature = gatewaySignature,
              utrReference = utrReference,
              amountInr = amountInr,
            ),
        )
      Result.success(response)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun initiatePayout(
    appConfig: AppConfig,
    amountInr: Long,
    payoutMethod: String,
    upiId: String,
    bankAccountNumber: String,
    bankIfsc: String,
    accountHolderName: String,
    referenceId: String,
  ): Result<InitiatePayoutResponse> {
    return try {
      val baseUrl = resolveEffectiveBackendUrl(appConfig)
      val api = createApi(baseUrl)
      val bearer = requireBearerToken()
      val response =
        api.initiatePayout(
          bearerAuth = bearer,
          request =
            InitiatePayoutRequest(
              amountInr = amountInr,
              payoutMethod = payoutMethod,
              upiId = upiId,
              bankAccountNumber = bankAccountNumber,
              bankIfsc = bankIfsc,
              accountHolderName = accountHolderName,
              referenceId = referenceId,
            ),
        )
      Result.success(response)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }
}
