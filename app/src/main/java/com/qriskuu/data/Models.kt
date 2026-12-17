package com.qriskuu.data

import com.qriskuu.util.Fmt
import com.qriskuu.util.t
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

enum class PayStatus {
    PENDING,
    PAID,
    EXPIRED,
    CANCELED,
    REFUNDED,
    PARTIAL_REFUND,
    UNKNOWN;

    val label: String
        get() = when (this) {
            PENDING -> t("Menunggu", "Pending")
            PAID -> t("Lunas", "Paid")
            EXPIRED -> t("Kedaluwarsa", "Expired")
            CANCELED -> t("Dibatalkan", "Canceled")
            REFUNDED -> t("Refund", "Refunded")
            PARTIAL_REFUND -> t("Refund sebagian", "Partly refunded")
            UNKNOWN -> "—"
        }

    val isFinal get() = this != PENDING && this != UNKNOWN

    companion object {
        fun from(raw: String?): PayStatus = when (raw?.lowercase()?.trim()) {
            "pending", "unpaid", "waiting", "created", "open" -> PENDING
            "paid", "success", "succeeded", "settled", "settlement", "completed", "capture" -> PAID
            "expired", "expire" -> EXPIRED
            "canceled", "cancelled", "cancel", "void" -> CANCELED
            "refunded", "refund" -> REFUNDED
            "partially_refunded", "partial_refund", "partially-refunded" -> PARTIAL_REFUND
            else -> UNKNOWN
        }
    }
}

enum class PayMethod(val api: String, val label: String) {
    GOPAY("gopay", "GoPay"),
    SHOPEEPAY("shopee", "ShopeePay");

    companion object {
        fun from(raw: String?): PayMethod? = when (raw?.lowercase()?.replace("_", "")?.replace("-", "")?.trim()) {
            "gopay" -> GOPAY
            "shopee", "shopeepay", "spay" -> SHOPEEPAY
            else -> null
        }
    }
}

data class Payment(
    val trxId: String,
    val amount: Long,
    val method: PayMethod?,
    val status: PayStatus,
    val qrString: String?,
    val payUrl: String?,
    val deeplink: String?,
    val createdAt: Long?,
    val paidAt: Long?,
    val refundedAmount: Long?,
    /** URL gambar QR atau data:image/...;base64 — dipakai bila API tidak memberi string QRIS. */
    val qrImage: String? = null,
    /** Batas waktu bayar (expired_at). */
    val expiresAt: Long? = null,
    /** Dompet pembayar, mis. "DANA" (payment_from). */
    val paidFrom: String? = null,
    /** JSON mentah dari API, untuk diagnosa bila ada field yang tidak dikenali. */
    val raw: String? = null,
)

data class Merchant(
    val name: String?,
    val email: String?,
    val logoUrl: String?,
    val channels: List<String>,
    val username: String? = null,
    val planName: String? = null,
    /** Batas transaksi aktif bersamaan (max_active_trx). */
    val maxActive: Int? = null,
)

@Serializable
data class InboxItem(
    val id: String,
    val trxId: String?,
    val kind: String, // paid | expired | canceled | refunded | system
    val title: String,
    val body: String,
    val at: Long,
    val read: Boolean = false,
)

class ApiException(val http: Int, message: String) : Exception(message)

/* ---------- Parsing lunak ----------
 * Dokumentasi qriskuu.com hanya menjamin envelope {success, code, message, data, meta},
 * isi `data` belum didokumentasikan. Jadi kita baca beberapa kemungkinan nama field.
 */

internal fun JsonObject.str(vararg keys: String): String? {
    for (k in keys) {
        val v = this[k]
        if (v is JsonPrimitive) v.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }?.let { return it }
    }
    return null
}

internal fun JsonObject.num(vararg keys: String): Long? {
    for (k in keys) {
        val v = this[k] as? JsonPrimitive ?: continue
        v.longOrNull?.let { return it }
        v.doubleOrNull?.let { return it.toLong() }
        v.contentOrNull?.filter { it.isDigit() }?.toLongOrNull()?.let { return it }
    }
    return null
}

internal fun JsonObject.obj(vararg keys: String): JsonObject? =
    keys.firstNotNullOfOrNull { this[it] as? JsonObject }

/** Cari string pertama di seluruh pohon JSON yang memenuhi syarat (key, value). */
internal fun deepFind(el: JsonElement?, pred: (String, String) -> Boolean, key: String = ""): String? = when (el) {
    is JsonPrimitive -> el.contentOrNull?.takeIf { el.isString && pred(key.lowercase(), it) }
    is JsonObject -> el.entries.firstNotNullOfOrNull { (k, v) -> deepFind(v, pred, k) }
    is JsonArray -> el.firstNotNullOfOrNull { deepFind(it, pred, key) }
    else -> null
}

/** String QRIS (EMVCo) selalu diawali "000201" dan berisi tag 6304 (CRC) di akhir. */
internal fun isQrisPayload(v: String) = v.startsWith("000201") && v.length >= 60 && v.contains("6304")

private fun isImageRef(k: String, v: String) =
    v.startsWith("data:image/") ||
        (v.startsWith("http") && (Regex("\\.(png|jpe?g|webp|svg)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(v) || ("qr" in k && ("image" in k || "img" in k || "url" in k))))

fun parsePayment(el: JsonElement?): Payment? {
    var o = el as? JsonObject ?: return null
    o.obj("payment", "transaction", "trx")?.let { o = it }
    val id = o.str("trxid", "trx_id", "trxId", "transaction_id", "transactionId", "id", "order_id", "invoice_id", "reference", "ref") ?: return null
    val links = o.obj("links", "urls")
    return Payment(
        trxId = id,
        amount = o.num("amount", "total", "gross_amount") ?: 0,
        method = PayMethod.from(o.str("method", "channel", "provider")),
        status = PayStatus.from(o.str("status", "state")),
        qrString = o.str("qr_string", "qrString", "qris_string", "qris", "qr", "qr_code", "qrcode", "qr_content", "qris_payload", "payload")
            ?.takeIf(::isQrisPayload)
            ?: deepFind(el, { _, v -> isQrisPayload(v) }),
        payUrl = o.str("payment_url", "pay_url", "payUrl", "payment_link", "pay_link", "link", "url", "checkout_url")
            ?.takeIf { it.startsWith("http") && !isImageRef("", it) }
            ?: links?.str("pay", "payment", "checkout", "self")
            ?: deepFind(el, { k, v -> v.startsWith("http") && !isImageRef(k, v) && ("pay" in k || "link" in k || "/pay" in v) }),
        deeplink = o.str("deeplink", "deep_link", "deeplink_url", "app_url")
            ?: links?.str("deeplink", "app"),
        createdAt = Fmt.parseTime(o.str("created_at", "createdAt", "created", "date")),
        paidAt = Fmt.parseTime(o.str("paid_at", "paidAt", "settled_at")),
        refundedAmount = o.num("refunded_amount", "refundedAmount", "refund_amount"),
        qrImage = o.str("qr_image", "qr_image_url", "qr_url", "qris_image", "qris_url", "qr_code_url", "qrImage", "image")
            ?.takeIf { isImageRef("qr_image", it) }
            ?: deepFind(el, ::isImageRef),
        expiresAt = Fmt.parseTime(o.str("expired_at", "expires_at", "expiredAt", "expiry")),
        paidFrom = o.str("payment_from", "paid_from", "payer", "issuer"),
        raw = el.toString(),
    )
}

fun parsePaymentList(el: JsonElement?): List<Payment> {
    val arr: JsonArray = when (el) {
        is JsonArray -> el
        is JsonObject -> listOf("items", "payments", "transactions", "data", "results", "rows")
            .firstNotNullOfOrNull { el[it] as? JsonArray } ?: JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }
    return arr.mapNotNull { parsePayment(it) }
}

fun parseMerchant(el: JsonElement?): Merchant? {
    var o = el as? JsonObject ?: return null
    o.obj("merchant", "profile")?.let { o = it }
    val channels = buildList {
        (o["channels"] as? JsonArray)?.forEach { c ->
            when (c) {
                is JsonPrimitive -> c.contentOrNull?.let(::add)
                is JsonObject -> c.str("name", "method", "channel", "provider")?.let(::add)
                else -> {}
            }
        }
        (o["channels"] as? JsonObject)?.forEach { (k, v) ->
            val on = (v as? JsonPrimitive)?.contentOrNull?.let { it == "true" || it == "1" }
                ?: (v as? JsonObject)?.let { it.str("status", "connected", "enabled") != "false" }
                ?: false
            if (on) add(k)
        }
    }
    // format qriskuu.com: gopay_connected / shopee_connected
    val flags = buildList {
        if (o.str("gopay_connected") == "true") add("GoPay")
        if (o.str("shopee_connected") == "true") add("ShopeePay")
    }
    return Merchant(
        name = o.str("merchant_name", "name", "business_name", "display_name", "username"),
        email = o.str("email"),
        logoUrl = o.str("logo_url", "logo", "logoUrl"),
        channels = (flags + channels).distinct(),
        username = o.str("username"),
        planName = o.obj("plan")?.str("name", "id"),
        maxActive = o.num("max_active_trx")?.toInt(),
    )
}

/** Satu penarikan dari GET /payouts. */
data class Payout(
    val id: String,
    val amount: Long?,
    val status: String,
    val channel: String?,
    val at: Long?,
)

fun parsePayouts(el: JsonElement?): List<Payout> {
    val arr: JsonArray = when (el) {
        is JsonArray -> el
        is JsonObject -> listOf("items", "payouts", "data", "results", "rows", "list")
            .firstNotNullOfOrNull { el[it] as? JsonArray } ?: JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }
    return arr.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        Payout(
            id = o.str("payout_id", "id", "reference", "ref") ?: return@mapNotNull null,
            amount = o.num("amount", "net_amount", "total", "value"),
            status = o.str("status", "state")?.lowercase() ?: "pending",
            channel = o.str("channel", "provider", "method", "source"),
            at = com.qriskuu.util.Fmt.parseTime(o.str("created_at", "requested_at", "date", "timestamp", "updated_at")),
        )
    }
}
