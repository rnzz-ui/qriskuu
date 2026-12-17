package com.qriskuu.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

data class NotifSettings(
    val paid: Boolean = true,
    val updates: Boolean = true,
    val voice: Boolean = true,
    val cashierMode: Boolean = false,
    val appLock: Boolean = false,
    /** Putar pengumuman lewat volume alarm supaya tetap terdengar saat volume media nol. */
    val voiceLoud: Boolean = false,
)

/** API key disimpan terenkripsi (Android Keystore); sisanya di prefs biasa. */
class Prefs(ctx: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private val secure: SharedPreferences = runCatching {
        EncryptedSharedPreferences.create(
            ctx, "qriskuu_secure",
            MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse {
        // Keystore rusak (jarang, mis. setelah restore) → reset, user login ulang.
        ctx.deleteSharedPreferences("qriskuu_secure")
        ctx.getSharedPreferences("qriskuu_secure_fallback", Context.MODE_PRIVATE)
    }
    private val p = ctx.getSharedPreferences("qriskuu", Context.MODE_PRIVATE)

    private val _apiKey = MutableStateFlow(secure.getString("api_key", null))
    val apiKey: StateFlow<String?> = _apiKey.asStateFlow()

    fun setApiKey(k: String?) {
        secure.edit { if (k == null) remove("api_key") else putString("api_key", k) }
        _apiKey.value = k
    }

    private val _notif = MutableStateFlow(
        NotifSettings(
            paid = p.getBoolean("n_paid", true),
            updates = p.getBoolean("n_updates", true),
            voice = p.getBoolean("n_voice", true),
            cashierMode = p.getBoolean("n_cashier", false),
            appLock = p.getBoolean("app_lock", false),
            voiceLoud = p.getBoolean("voice_loud", false),
        )
    )
    val notif: StateFlow<NotifSettings> = _notif.asStateFlow()

    fun updateNotif(f: (NotifSettings) -> NotifSettings) {
        _notif.update(f)
        val n = _notif.value
        p.edit {
            putBoolean("n_paid", n.paid); putBoolean("n_updates", n.updates)
            putBoolean("n_voice", n.voice); putBoolean("n_cashier", n.cashierMode)
            putBoolean("app_lock", n.appLock); putBoolean("voice_loud", n.voiceLoud)
        }
    }

    /* ---- status terakhir per transaksi, untuk mendeteksi perubahan ---- */
    private val mapSer = MapSerializer(String.serializer(), String.serializer())

    var seen: Map<String, String>
        get() = p.getString("seen", null)?.let { runCatching { json.decodeFromString(mapSer, it) }.getOrNull() } ?: emptyMap()
        set(v) = p.edit { putString("seen", json.encodeToString(mapSer, v.entries.toList().takeLast(600).associate { it.key to it.value })) }

    var seeded: Boolean
        get() = p.getBoolean("seeded", false)
        set(v) = p.edit { putBoolean("seeded", v) }

    var lastSync: Long
        get() = p.getLong("last_sync", 0)
        set(v) = p.edit { putLong("last_sync", v) }

    var merchantName: String?
        get() = p.getString("merchant_name", null)
        set(v) = p.edit { putString("merchant_name", v) }

    /** Saldo GoPay terakhir yang diketahui (-1 = belum tersedia / tidak didukung). */
    var gopayBalance: Long
        get() = p.getLong("gopay_balance", -1L)
        set(v) = p.edit { putLong("gopay_balance", v) }
    var gopayBalanceAt: Long
        get() = p.getLong("gopay_balance_at", 0L)
        set(v) = p.edit { putLong("gopay_balance_at", v) }

    /* ---- widget: ringkasan hari ini ---- */
    fun saveToday(total: Long, count: Int, pending: Int) = p.edit {
        putLong("w_total", total); putInt("w_count", count); putInt("w_pending", pending)
        putLong("w_at", System.currentTimeMillis())
    }
    val todayTotal get() = p.getLong("w_total", 0)
    val todayCount get() = p.getInt("w_count", 0)
    val todayPending get() = p.getInt("w_pending", 0)
    val todayAt get() = p.getLong("w_at", 0)

    /** Data widget: transaksi terbaru (baris "id\tnominal\tstatus\tmetode\twaktu") & total 7 hari. */
    fun saveWidgetExtras(recent: String, week: String) = p.edit { putString("w_recent", recent); putString("w_week", week) }
    val widgetRecent: String get() = p.getString("w_recent", "") ?: ""
    val widgetWeek: String get() = p.getString("w_week", "") ?: ""

    /** Bahasa aplikasi: SYSTEM / ID / EN. */
    var themeMode: String
        get() = p.getString("theme_mode", "SYSTEM") ?: "SYSTEM"
        set(v) = p.edit { putString("theme_mode", v) }

    var lang: String
        get() = p.getString("lang", "SYSTEM") ?: "SYSTEM"
        set(v) = p.edit { putString("lang", v) }

    /** Layar "Siapkan HP kasir" sudah dilewati setelah login. */
    var setupDone: Boolean
        get() = p.getBoolean("setup_done", false)
        set(v) = p.edit { putBoolean("setup_done", v) }

    /** Izin notifikasi pernah ditolak lewat popup sistem (berikutnya buka pengaturan). */
    var notifDeniedOnce: Boolean
        get() = p.getBoolean("notif_denied", false)
        set(v) = p.edit { putBoolean("notif_denied", v) }

    /* ---- push FCM ---- */
    var pushToken: String?
        get() = p.getString("push_token", null)
        set(v) = p.edit { if (v == null) remove("push_token") else putString("push_token", v) }

    var pushRegistered: Boolean
        get() = p.getBoolean("push_registered", false)
        set(v) = p.edit { putBoolean("push_registered", v) }

    /** true bila event_id belum pernah diproses (menyimpan 200 terakhir). */
    @Synchronized
    fun markEventSeen(id: String): Boolean {
        val list = p.getString("push_events", "")!!.split('\n').filter { it.isNotBlank() }
        if (id in list) return false
        p.edit { putString("push_events", (list + id).takeLast(200).joinToString("\n")) }
        return true
    }

    /* ---- inbox notifikasi dalam aplikasi ---- */
    private val inboxSer = ListSerializer(InboxItem.serializer())
    private val _inbox = MutableStateFlow(
        p.getString("inbox", null)?.let { runCatching { json.decodeFromString(inboxSer, it) }.getOrNull() } ?: emptyList()
    )
    val inbox: StateFlow<List<InboxItem>> = _inbox.asStateFlow()

    fun editInbox(f: (List<InboxItem>) -> List<InboxItem>) {
        _inbox.update { f(it).sortedByDescending { i -> i.at }.take(200) }
        p.edit { putString("inbox", json.encodeToString(inboxSer, _inbox.value)) }
    }

    fun clearAll() {
        setApiKey(null)
        p.edit { clear() }
        _inbox.value = emptyList()
        _notif.value = NotifSettings()
    }
}
