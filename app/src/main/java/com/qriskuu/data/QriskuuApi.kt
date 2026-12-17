package com.qriskuu.data

import com.qriskuu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Klien REST qriskuu.com — lihat https://qriskuu.com/docs
 * Auth: header X-API-Key. Semua respons: { success, code, message, data, meta }.
 */
class QriskuuApi(private val keyProvider: () -> String?) {

    private val base = BuildConfig.API_BASE
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private suspend fun call(
        method: String,
        path: String,
        body: JsonObject? = null,
        keyOverride: String? = null,
    ): JsonElement? = withContext(Dispatchers.IO) {
        val key = keyOverride ?: keyProvider() ?: throw ApiException(401, "Belum terhubung ke qriskuu.")
        val rb = when {
            body != null -> body.toString().toRequestBody(jsonType)
            method == "POST" || method == "PUT" -> "{}".toRequestBody(jsonType)
            else -> null
        }
        val req = Request.Builder()
            .url(base + path)
            .header("X-API-Key", key)
            .header("Accept", "application/json")
            .header("User-Agent", "qriskuu-android/${BuildConfig.VERSION_NAME}")
            .method(method, rb)
            .build()
        try {
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                val env = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
                val ok = (env?.get("success") as? JsonPrimitive)?.booleanOrNull
                if (!resp.isSuccessful || ok == false) {
                    throw ApiException(resp.code, env?.str("message") ?: humanError(resp.code))
                }
                env?.get("data")?.takeIf { it !is JsonNull }
            }
        } catch (e: IOException) {
            throw ApiException(0, "Tidak ada koneksi. Periksa internet kamu.")
        }
    }

    private fun humanError(code: Int) = when (code) {
        400 -> "Data tidak valid, atau QRIS belum diatur di dashboard."
        401 -> "API key tidak dikenali. Buat ulang di qriskuu.com › Settings › Account."
        403 -> "Email akun belum terverifikasi."
        404 -> "Transaksi tidak ditemukan."
        429 -> "Terlalu banyak permintaan. Coba lagi sebentar."
        in 500..599 -> "Server qriskuu sedang bermasalah."
        else -> "Terjadi kesalahan ($code)."
    }

    suspend fun profile(keyOverride: String? = null) =
        parseMerchant(call("GET", "/merchant/profile", keyOverride = keyOverride))

    /** GET /payments?page=&limit= — terbaru dulu. Tanpa limit API hanya memberi 20; maksimal 100. */
    suspend fun payments(page: Int = 1, limit: Int = PAGE_SIZE): List<Payment> =
        parsePaymentList(call("GET", "/payments?page=$page&limit=$limit"))

    companion object { const val PAGE_SIZE = 100 }

    suspend fun status(trxId: String): Payment? =
        parsePayment(call("GET", "/payments/${enc(trxId)}/status"))

    /** withDeeplink=true memakai POST /deeplink sehingga respons memuat deeplink GoPay/ShopeePay. */
    suspend fun create(amount: Long, method: PayMethod, withDeeplink: Boolean = false): Payment {
        require(amount in 1..1_000_000_000) { "Nominal harus Rp1 – Rp1.000.000.000" }
        val body = buildJsonObject { put("amount", amount); put("method", method.api) }
        val data = call("POST", if (withDeeplink) "/deeplink" else "/payments", body)
        return parsePayment(data) ?: throw ApiException(500, "Respons pembayaran tidak dikenali.")
    }

    /* ---- push notification (FCM) ---- */

    suspend fun registerDevice(token: String, appVersion: String, deviceName: String) {
        call("POST", "/devices", buildJsonObject {
            put("token", token); put("platform", "android"); put("app_version", appVersion); put("device_name", deviceName)
        })
    }

    suspend fun unregisterDevice(token: String, keyOverride: String? = null) {
        call("DELETE", "/devices/${enc(token)}", keyOverride = keyOverride)
    }

    /** POST /devices/test → { sent, failed, total } */
    suspend fun testPush(): Pair<Int, Int> {
        val o = call("POST", "/devices/test") as? JsonObject
        return (o?.num("sent")?.toInt() ?: 0) to (o?.num("total")?.toInt() ?: 0)
    }

    suspend fun cancel(trxId: String) = parsePayment(call("POST", "/payments/${enc(trxId)}/cancel"))

    /** amount = null → refund penuh. */
    suspend fun refund(trxId: String, amount: Long?) = parsePayment(
        call("POST", "/payments/${enc(trxId)}/refund", buildJsonObject { amount?.let { put("amount", it) } })
    )

    /** Unduh gambar QR (bila API memberi URL gambar, bukan string QRIS). */
    suspend fun imageBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (url.startsWith("data:image/")) {
            return@withContext runCatching { android.util.Base64.decode(url.substringAfter(","), android.util.Base64.DEFAULT) }.getOrNull()
        }
        runCatching {
            val req = Request.Builder().url(url).apply { keyProvider()?.let { header("X-API-Key", it) } }.build()
            http.newCall(req).execute().use { if (it.isSuccessful) it.body?.bytes() else null }
        }.getOrNull()
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
}
