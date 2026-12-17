package com.qriskuu.data

import com.qriskuu.util.t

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
        .apply { pinner()?.let { certificatePinner(it) } }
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
        val key = keyOverride ?: keyProvider() ?: throw ApiException(401, t("Belum terhubung ke qriskuu.", "Not connected to qriskuu yet."))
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
        } catch (e: javax.net.ssl.SSLPeerUnverifiedException) {
            throw ApiException(0, t("Koneksi tidak aman terdeteksi. Jangan pakai Wi-Fi ini, atau perbarui aplikasi.", "Insecure connection detected. Avoid this Wi-Fi, or update the app."))
        } catch (e: IOException) {
            throw ApiException(0, t("Tidak ada koneksi. Periksa internet kamu.", "No connection. Check your internet."))
        }
    }

    /** Pin sertifikat untuk qriskuu.com & www.qriskuu.com (bila tersedia dan belum kedaluwarsa). */
    private fun pinner(): okhttp3.CertificatePinner? {
        val pins = BuildConfig.QRISKUU_PINS.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (pins.isEmpty() || System.currentTimeMillis() > BuildConfig.PINS_EXPIRE) return null
        return okhttp3.CertificatePinner.Builder().apply {
            pins.forEach { pin -> add("qriskuu.com", "sha256/$pin"); add("www.qriskuu.com", "sha256/$pin") }
        }.build()
    }

    private fun humanError(code: Int) = when (code) {
        400 -> t("Data tidak valid, atau QRIS belum diatur di dashboard.", "Invalid data, or QRIS is not set up in the dashboard yet.")
        401 -> t("API key tidak dikenali. Buat ulang di qriskuu.com › Settings › Account.", "API key not recognized. Create a new one at qriskuu.com › Settings › Account.")
        403 -> t("Email akun belum terverifikasi.", "Account email is not verified yet.")
        404 -> t("Transaksi tidak ditemukan.", "Transaction not found.")
        429 -> t("Terlalu banyak permintaan. Coba lagi sebentar.", "Too many requests. Try again shortly.")
        in 500..599 -> t("Server qriskuu sedang bermasalah.", "qriskuu server is having problems.")
        else -> t("Terjadi kesalahan ($code).", "Something went wrong ($code).")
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
        require(amount in 1..1_000_000_000) { t("Nominal harus Rp1 – Rp1.000.000.000", "Amount must be Rp1 – Rp1,000,000,000") }
        val body = buildJsonObject { put("amount", amount); put("method", method.api) }
        val data = call("POST", if (withDeeplink) "/deeplink" else "/payments", body)
        return parsePayment(data) ?: throw ApiException(500, t("Respons pembayaran tidak dikenali.", "Unrecognized payment response."))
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

    /** GET /merchant/gopay/balance → saldo GoPay (butuh provider GoBiz yang terhubung). */
    suspend fun gopayBalance(): Long? {
        val o = call("GET", "/merchant/gopay/balance") as? JsonObject
        return o?.num("balance", "payable", "net_amount")
    }

    /** GET /payouts — riwayat penarikan, terbaru dulu. */
    suspend fun payouts(): List<Payout> = parsePayouts(call("GET", "/payouts"))

    /** POST /withdraw — tarik seluruh saldo GoPay ke rekening bank terdaftar. Mengembalikan payout_id. */
    suspend fun withdraw(channel: String = "gopay"): String? {
        val o = call("POST", "/withdraw", buildJsonObject { put("channel", channel) }) as? JsonObject
        return o?.str("payout_id", "id")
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
