package com.qriskuu.data

import com.qriskuu.notify.Notifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PaymentEvent(val payment: Payment, val from: PayStatus?, val to: PayStatus)

private const val MAX_KEEP = 3000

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

    /** Dipanggil setelah data transaksi berubah (mis. untuk memperbarui widget). */
    var onChanged: (suspend () -> Unit)? = null

    private suspend fun afterChange() {
        val today = java.time.LocalDate.now()
        val list = _payments.value
        val paid = list.filter { it.status == PayStatus.PAID && (it.paidAt ?: it.createdAt)?.let(com.qriskuu.util.Fmt::day) == today }
        prefs.saveToday(paid.sumOf { it.amount }, paid.size, list.count { it.status == PayStatus.PENDING })
        // widget: 5 transaksi terbaru + total per hari selama 7 hari
        val recent = list.take(5).joinToString("\n") { p ->
            listOf(p.trxId, p.amount, p.status.name, p.method?.label ?: "", p.paidAt ?: p.createdAt ?: 0).joinToString("\t")
        }
        val week = (6 downTo 0).joinToString(",") { d ->
            val day = today.minusDays(d.toLong())
            val sum = list.filter { it.status == PayStatus.PAID && (it.paidAt ?: it.createdAt)?.let(com.qriskuu.util.Fmt::day) == day }.sumOf { it.amount }
            "${com.qriskuu.util.Fmt.shortWeekday(day)}:$sum"
        }
        prefs.saveWidgetExtras(recent, week)
        runCatching { onChanged?.invoke() }
    }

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

    private val _balance = MutableStateFlow(prefs.gopayBalance.takeIf { it >= 0 })
    /** Saldo GoPay; null bila belum ada / akun tidak memakai GoBiz. */
    val balance: StateFlow<Long?> = _balance.asStateFlow()

    /** Ambil saldo GoPay. Gagal (mis. belum GoBiz) → saldo disembunyikan. Dibatasi tiap 60 detik kecuali force. */
    suspend fun loadBalance(force: Boolean = false): Long? {
        if (!force && System.currentTimeMillis() - prefs.gopayBalanceAt < 60_000) return _balance.value
        val b = try { api.gopayBalance() } catch (e: ApiException) { if (e.http == 400 || e.http == 403) -1L else return _balance.value } catch (e: Exception) { return _balance.value }
        prefs.gopayBalance = b ?: -1L
        prefs.gopayBalanceAt = System.currentTimeMillis()
        _balance.value = b?.takeIf { it >= 0 }
        runCatching { onChanged?.invoke() }
        return _balance.value
    }

    suspend fun withdraw(): String? {
        val id = api.withdraw("gopay")
        runCatching { loadBalance(force = true) }
        return id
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
    suspend fun sync(notify: Boolean = true): List<PaymentEvent> {
        // Ambil data DI LUAR kunci, supaya push yang masuk bersamaan tidak menunggu jaringan.
        val fetched = api.payments(1)
        return lock.withLock { applySync(fetched, notify) }
    }

    private suspend fun applySync(fetched: List<Payment>, notify: Boolean): List<PaymentEvent> {
        // halaman 1 (100 terbaru). GET /payments tidak membawa QR/link — pertahankan yang sudah ada.
        val page1 = fetched.map(::mergeKnown)
        val ids = page1.mapTo(HashSet()) { it.trxId }
        // gabungkan dengan halaman lama yang sudah dimuat (Muat lebih banyak / laporan)
        val older = _payments.value.filter { it.trxId !in ids }
        val list = (page1 + older).sortedByDescending { it.createdAt ?: 0 }.take(MAX_KEEP)
        _payments.value = list
        if (_nextPage.value < 2) { _nextPage.value = 2; _hasMore.value = page1.size >= QriskuuApi.PAGE_SIZE }
        val events = diff(page1, notify && prefs.seeded)
        prefs.seeded = true
        prefs.lastSync = System.currentTimeMillis()
        afterChange()
        return events
    }

    /* ---- riwayat lebih lama (pagination) ---- */
    private val _nextPage = MutableStateFlow(2)
    private val _hasMore = MutableStateFlow(true)
    val hasMore: StateFlow<Boolean> = _hasMore.asStateFlow()
    private val _loadingMore = MutableStateFlow(false)
    val loadingMore: StateFlow<Boolean> = _loadingMore.asStateFlow()

    /** Muat satu halaman berikutnya (100 transaksi). */
    suspend fun loadMore(): Int {
        if (!_hasMore.value || _loadingMore.value) return 0
        _loadingMore.value = true
        return try {
            val page = api.payments(_nextPage.value).map(::mergeKnown)
            val known = _payments.value.mapTo(HashSet()) { it.trxId }
            val fresh = page.filter { it.trxId !in known }
            _payments.value = (_payments.value + fresh).sortedByDescending { it.createdAt ?: 0 }.take(MAX_KEEP)
            // tandai sebagai sudah dilihat tanpa notifikasi
            lock.withLock { diff(fresh, notify = false) }
            _nextPage.value += 1
            _hasMore.value = page.size >= QriskuuApi.PAGE_SIZE
            fresh.size
        } finally { _loadingMore.value = false }
    }

    /** Pastikan semua transaksi sejak [sinceMs] sudah dimuat (untuk laporan). Maks 20 halaman. */
    suspend fun loadSince(sinceMs: Long) {
        var guard = 0
        while (_hasMore.value && guard++ < 20) {
            val oldest = _payments.value.mapNotNull { it.createdAt }.minOrNull()
            if (oldest != null && oldest <= sinceMs) break
            if (loadMore() == 0 && !_hasMore.value) break
        }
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
        val events = lock.withLock { diff(listOf(merged), notify = true, fromPush = true) }
        afterChange()
        return events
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
