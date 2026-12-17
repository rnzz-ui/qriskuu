package com.qriskuu.notify

import com.qriskuu.util.t

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.qriskuu.Graph
import com.qriskuu.data.ApiException
import com.qriskuu.data.PayStatus
import com.qriskuu.util.Fmt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.glance.appwidget.updateAll
import java.util.Locale

/**
 * "Soundbox" di HP: memantau GET /payments tiap 8 detik (≈8 req/menit, jauh di bawah
 * batas 100/menit paket Starter) dan mengumumkan pembayaran masuk dengan suara.
 */
@android.annotation.SuppressLint("MissingPermission")
class CashierService : Service(), TextToSpeech.OnInitListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS &&
            (tts?.setLanguage(Locale.forLanguageTag("id-ID")) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= 0
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = Graph.notifier.cashierNotification(t("Menunggu pembayaran…", "Waiting for payments…"))
        ServiceCompat.startForeground(
            this, Notifier.ID_CASHIER, n,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        if (loop?.isActive != true) loop = scope.launch { poll() }
        scope.launch { runCatching { com.qriskuu.widget.CashierWidget().updateAll(this@CashierService) } }
        return START_STICKY
    }

    private suspend fun poll() {
        var todayTotal = 0L
        var failures = 0
        while (scope.isActive) {
            try {
                Graph.repo.sync(notify = true)
                failures = 0
                val today = java.time.LocalDate.now()
                todayTotal = Graph.repo.payments.value
                    .filter { it.status == PayStatus.PAID && (it.paidAt ?: it.createdAt)?.let(Fmt::day) == today }
                    .sumOf { it.amount }
                // suara "Pembayaran diterima" diputar oleh Notifier saat event diterbitkan
                update(t("Hari ini ${Fmt.rupiah(todayTotal)} · cek ${Fmt.clock(System.currentTimeMillis())}", "Today ${Fmt.rupiah(todayTotal)} · checked ${Fmt.clock(System.currentTimeMillis())}"))
            } catch (e: ApiException) {
                failures++
                if (e.http == 401 || e.http == 403) {
                    Graph.notifier.system(t("Mode kasir berhenti", "Cashier mode stopped"), e.message ?: t("API key tidak valid", "Invalid API key"))
                    Graph.prefs.updateNotif { it.copy(cashierMode = false) }
                    stopSelf(); return
                }
                update(if (e.http == 0) t("Offline — mencoba lagi…", "Offline — retrying…") else t("Gangguan: ${e.message}", "Problem: ${e.message}"))
            }
            // backoff ringan saat gagal; 429 → tunggu lebih lama
            val base = if (Push.available(this) && Graph.prefs.pushRegistered) 30_000L else 8_000L
            delay(if (failures == 0) base else minOf(60_000L, base * (1 shl minOf(failures, 3))))
        }
    }

    private fun update(line: String) {
        try {
            NotificationManagerCompat.from(this).notify(Notifier.ID_CASHIER, Graph.notifier.cashierNotification(line))
        } catch (_: SecurityException) { }
    }

    override fun onDestroy() {
        val app = applicationContext
        kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch { runCatching { com.qriskuu.widget.CashierWidget().updateAll(app) } }
        scope.cancel()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(ctx: Context) =
            ContextCompat.startForegroundService(ctx, Intent(ctx, CashierService::class.java))
        fun stop(ctx: Context) = ctx.stopService(Intent(ctx, CashierService::class.java))
    }
}
