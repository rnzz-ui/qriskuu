package com.qriskuu.notify

import com.qriskuu.util.t

import android.content.Context
import android.os.Build
import android.speech.tts.TextToSpeech
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.qriskuu.BuildConfig
import com.qriskuu.Graph
import com.qriskuu.data.PayStatus
import com.qriskuu.data.parsePayment
import com.qriskuu.util.Fmt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Locale

/**
 * Push FCM dari backend qriskuu (data-only).
 * Payload: type, event_id, trx_id, status, amount, method, payment_from, created_at, paid_at, expired_at, ...
 * Notifikasi dibuat lewat jalur yang sama dengan polling (Repository.diff), jadi tidak dobel.
 */
object Push {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Firebase hanya aktif bila google-services.json ikut di-build. */
    fun available(ctx: Context): Boolean = FirebaseApp.getApps(ctx).isNotEmpty()

    /** Ambil token & daftarkan ke POST /devices (aman dipanggil tiap app dibuka — memperbarui last_seen_at). */
    fun register(ctx: Context) {
        if (!available(ctx) || Graph.prefs.apiKey.value == null) return
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> send(token) }
        }
    }

    fun send(token: String) {
        Graph.prefs.pushToken = token
        if (Graph.prefs.apiKey.value == null) return
        scope.launch {
            runCatching { Graph.api.registerDevice(token, BuildConfig.VERSION_NAME, deviceName()) }
                .onSuccess { Graph.prefs.pushRegistered = true }
                .onFailure { Graph.prefs.pushRegistered = false }
        }
    }

    /** Dipanggil saat logout: hapus token di server memakai key yang masih ada, lalu buang token lokal. */
    fun unregister(ctx: Context) {
        val token = Graph.prefs.pushToken ?: return
        val key = Graph.prefs.apiKey.value ?: return
        scope.launch { runCatching { Graph.api.unregisterDevice(token, keyOverride = key) } }
        if (available(ctx)) runCatching { FirebaseMessaging.getInstance().deleteToken() }
        Graph.prefs.pushToken = null
        Graph.prefs.pushRegistered = false
    }

    private fun deviceName(): String {
        val m = Build.MODEL.orEmpty(); val b = Build.MANUFACTURER.orEmpty()
        return if (m.startsWith(b, ignoreCase = true)) m else "${b.replaceFirstChar(Char::uppercase)} $m"
    }
}

class PushService : FirebaseMessagingService() {

    override fun onNewToken(token: String) = Push.send(token)

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        if (Graph.prefs.apiKey.value == null || data.isEmpty()) return
        val type = data["type"].orEmpty()

        if (type == "test") {
            Graph.notifier.system(t("Push qriskuu aktif", "qriskuu push is active"), t("Notifikasi dari server sudah sampai ke HP ini.", "Server notifications are reaching this phone."))
            return
        }
        // dedupe event_id (FCM bisa mengirim ulang)
        data["event_id"]?.takeIf { it.isNotBlank() }?.let { id ->
            if (!Graph.prefs.markEventSeen(id)) return
        }

        val json = JsonObject(data.mapValues { JsonPrimitive(it.value) })
        val payment = parsePayment(json) ?: return

        // onMessageReceived punya ±10 detik. Notifikasi + suara diterbitkan di dalam ingestPush (Notifier.onEvent).
        runBlocking { withTimeoutOrNull(8_000) { Graph.repo.ingestPush(payment) } }
    }
}

/** TTS bersama untuk pengumuman "Pembayaran diterima …" dari push maupun mode kasir. */
object Announcer : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = mutableListOf<String>()

    @Synchronized
    fun say(ctx: Context, text: String) {
        val t = tts
        if (t == null) { pending += text; tts = TextToSpeech(ctx.applicationContext, this); return }
        if (ready) speak(t, text) else pending += text
    }

    /** Volume alarm (opsi "Suara tetap terdengar") atau volume media (default). */
    private fun speak(t: TextToSpeech, text: String) {
        t.setLanguage(if (com.qriskuu.util.I18n.en) Locale.US else Locale.forLanguageTag("id-ID"))
        val loud = Graph.prefs.notif.value.voiceLoud
        t.setAudioAttributes(
            android.media.AudioAttributes.Builder()
                .setUsage(if (loud) android.media.AudioAttributes.USAGE_ALARM else android.media.AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        t.speak(text, TextToSpeech.QUEUE_ADD, null, text.hashCode().toString())
    }

    @Synchronized
    override fun onInit(status: Int) {
        val t = tts ?: return
        ready = status == TextToSpeech.SUCCESS && t.setLanguage(Locale.forLanguageTag("id-ID")) >= 0
        if (ready) pending.forEach { speak(t, it) }
        pending.clear()
    }
}
