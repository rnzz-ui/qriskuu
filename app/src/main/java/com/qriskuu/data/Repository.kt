package com.qriskuu.data

import com.qriskuu.notify.Notifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PaymentEvent(val payment: Payment, val from: PayStatus?, val to: PayStatus)

class Repository(
    private val api: QriskuuApi,
    private val prefs: Prefs,
    private val notifier: Notifier,
) {
    private val lock = Mutex()

    private val _payments = MutableStateFlow<List<Payment>>(emptyList())
    val payments: StateFlow<List<Payment>> = _payments.asStateFlow()

    private val _merchant = MutableStateFlow<Merchant?>(null)
    val merchant: StateFlow<Merchant?> = _merchant.asStateFlow()

    /** trxId yang sedang dibuka di layar — notifikasi sistemnya ditahan, diganti animasi in-app. */
    @Volatile var focusedTrx: String? = null

    suspend fun connect(key: String): Merchant? {
        val m = api.profile(keyOverride = key.trim())
        prefs.setApiKey(key.trim())
        prefs.merchantName = m?.name
        _merchant.value = m
        prefs.seeded = false
        sync(notify = false)
        return m
    }

    suspend fun loadMerchant() {
        runCatching { api.profile() }.getOrNull()?.let {
            _merchant.value = it; prefs.merchantName = it.name
        }
    }

    /**
     * Tarik GET /payments, bandingkan dengan status terakhir yang diketahui,
     * lalu terbitkan notifikasi untuk setiap perubahan.
     * Sinkron pertama setelah login hanya "menanam" status tanpa notifikasi.
     */
    suspend fun sync(notify: Boolean = true): List<PaymentEvent> = lock.withLock {
        // GET /payments bisa jadi tidak membawa QR/link — pertahankan yang sudah kita punya.
        val list = api.payments().map(::mergeKnown).sortedByDescending { it.createdAt ?: 0 }
        _payments.value = list
        val events = diff(list, notify && prefs.seeded)
        prefs.seeded = true
        prefs.lastSync = System.currentTimeMillis()
        events
    }

    suspend fun refreshOne(trxId: String): Payment? {
        val p = api.status(trxId) ?: return null
        val merged = mergeKnown(p)
        upsert(merged)
        lock.withLock { diff(listOf(merged), notify = true) }
        return merged
    }

    /** Status baru dari push FCM: gabungkan ke cache lalu terbitkan notifikasi lewat jalur yang sama dengan polling. */
    suspend fun ingestPush(p: Payment): List<PaymentEvent> {
        val merged = mergeKnown(p)
        upsert(merged)
        return lock.withLock { diff(listOf(merged), notify = true, fromPush = true) }
    }

    suspend fun create(amount: Long, method: PayMethod, deeplink: Boolean): Payment {
        val p = api.create(amount, method, deeplink)
        upsert(p)
        prefs.seen = prefs.seen + (p.trxId to p.status.name)
        return p
    }

    suspend fun cancel(trxId: String) {
        api.cancel(trxId)
        refreshOne(trxId)
    }

    suspend fun refund(trxId: String, amount: Long?) {
        api.refund(trxId, amount)
        refreshOne(trxId)
    }

    fun cached(trxId: String) = _payments.value.firstOrNull { it.trxId == trxId }

    /* --- internal --- */

    /** /status bisa jadi hanya mengembalikan sebagian field — lengkapi dari cache. */
    private fun mergeKnown(p: Payment): Payment {
        val old = cached(p.trxId) ?: return p
        return p.copy(
            amount = if (p.amount > 0) p.amount else old.amount,
            method = p.method ?: old.method,
            qrString = p.qrString ?: old.qrString,
            qrImage = p.qrImage ?: old.qrImage,
            expiresAt = p.expiresAt ?: old.expiresAt,
            paidFrom = p.paidFrom ?: old.paidFrom,
            raw = if (p.qrString == null && old.qrString != null) old.raw else p.raw ?: old.raw,
            payUrl = p.payUrl ?: old.payUrl,
            deeplink = p.deeplink ?: old.deeplink,
            createdAt = p.createdAt ?: old.createdAt,
            status = if (p.status == PayStatus.UNKNOWN) old.status else p.status,
        )
    }

    private fun upsert(p: Payment) {
        val cur = _payments.value.toMutableList()
        val i = cur.indexOfFirst { it.trxId == p.trxId }
        if (i >= 0) cur[i] = p else cur.add(0, p)
        _payments.value = cur
    }

    private fun diff(list: List<Payment>, notify: Boolean, fromPush: Boolean = false): List<PaymentEvent> {
        val seen = prefs.seen.toMutableMap()
        val events = mutableListOf<PaymentEvent>()
        val since = prefs.lastSync
        for (p in list) {
            if (p.status == PayStatus.UNKNOWN) continue
            val prev = seen[p.trxId]?.let { runCatching { PayStatus.valueOf(it) }.getOrNull() }
            val changed = if (prev == null) {
                // transaksi baru yang belum pernah kita lihat (mis. dari Payment Link di dashboard)
                p.status.isFinal && (fromPush || (p.createdAt ?: Long.MAX_VALUE) >= since - 60_000)
            } else prev != p.status
            if (changed) events += PaymentEvent(p, prev, p.status)
            seen[p.trxId] = p.status.name
        }
        prefs.seen = seen
        if (notify) events.forEach { notifier.onEvent(it, suppressSystem = it.payment.trxId == focusedTrx) }
        return events
    }
}
