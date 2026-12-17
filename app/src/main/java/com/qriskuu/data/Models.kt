package com.qriskuu.data

import com.qriskuu.util.Fmt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

enum class PayStatus(val label: String) {
    PENDING("Menunggu"),
    PAID("Lunas"),
    EXPIRED("Kedaluwarsa"),
    CANCELED("Dibatalkan"),
    REFUNDED("Refund"),
    PARTIAL_REFUND("Refund sebagian"),
    UNKNOWN("—");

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
    SHOPEEPAY("shopeepay", "ShopeePay");

    companion object {
        fun from(raw: String?) = entries.firstOrNull { it.api.equals(raw, true) }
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
)

data class Merchant(
    val name: String?,
    val email: String?,
    val logoUrl: String?,
    val channels: List<String>,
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

fun parsePayment(el: JsonElement?): Payment? {
    var o = el as? JsonObject ?: return null
    o.obj("payment", "transaction", "trx")?.let { o = it }
    val id = o.str("trxid", "trx_id", "trxId", "id", "reference", "ref") ?: return null
    val links = o.obj("links", "urls")
    return Payment(
        trxId = id,
        amount = o.num("amount", "total", "gross_amount") ?: 0,
        method = PayMethod.from(o.str("method", "channel", "provider")),
        status = PayStatus.from(o.str("status", "state")),
        qrString = o.str("qr_string", "qrString", "qris", "qr", "qr_code", "qrcode"),
        payUrl = o.str("payment_url", "pay_url", "payUrl", "link", "url", "checkout_url")
            ?: links?.str("pay", "payment", "checkout", "self"),
        deeplink = o.str("deeplink", "deep_link", "deeplink_url", "app_url")
            ?: links?.str("deeplink", "app"),
        createdAt = Fmt.parseTime(o.str("created_at", "createdAt", "created", "date")),
        paidAt = Fmt.parseTime(o.str("paid_at", "paidAt", "settled_at")),
        refundedAmount = o.num("refunded_amount", "refundedAmount", "refund_amount"),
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
    return Merchant(
        name = o.str("name", "business_name", "merchant_name", "display_name"),
        email = o.str("email"),
        logoUrl = o.str("logo", "logo_url", "logoUrl"),
        channels = channels,
    )
}
