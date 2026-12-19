package com.qriskuu.widget

import com.qriskuu.util.t

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.qriskuu.Graph
import com.qriskuu.R
import com.qriskuu.data.PayMethod
import com.qriskuu.data.PayStatus
import com.qriskuu.util.Fmt
import com.qriskuu.util.qrAndroidBitmap
import kotlinx.coroutines.delay
import java.io.File

/**
 * Widget kasir: ketik nominal langsung di widget → QRIS muncul di widget → berubah "Lunas" saat dibayar.
 * Status disimpan di SharedPreferences terpisah agar tiap aksi cepat dan tahan proses mati.
 */
internal object WState {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("qriskuu_widget", Context.MODE_PRIVATE)

    const val PAD = "pad"; const val LOADING = "loading"; const val QR = "qr"; const val PAID = "paid"; const val ERROR = "error"

    fun mode(ctx: Context) = sp(ctx).getString("mode", PAD) ?: PAD
    fun amount(ctx: Context) = sp(ctx).getString("amount", "") ?: ""
    fun method(ctx: Context) = PayMethod.from(sp(ctx).getString("method", "gopay")) ?: PayMethod.GOPAY
    fun trx(ctx: Context) = sp(ctx).getString("trx", null)
    fun expires(ctx: Context) = sp(ctx).getLong("exp", 0L)
    fun shownAmount(ctx: Context) = sp(ctx).getLong("shown", 0L)
    fun message(ctx: Context) = sp(ctx).getString("msg", "") ?: ""

    fun set(ctx: Context, block: android.content.SharedPreferences.Editor.() -> Unit) = sp(ctx).edit(commit = true, action = block)

    fun qrFile(ctx: Context) = File(ctx.filesDir, "widget_qr.png")

    fun reset(ctx: Context) {
        set(ctx) { putString("mode", PAD); putString("amount", ""); remove("trx"); remove("exp"); remove("msg") }
        qrFile(ctx).delete()
    }
}

class QriskuuWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Graph.init(context)
        val p = Graph.prefs
        val connected = p.apiKey.value != null
        val fresh = Fmt.day(p.todayAt) == java.time.LocalDate.now()
        val today = if (fresh) p.todayTotal else 0L
        val balance = p.gopayBalance.takeIf { it >= 0 }

        var mode = WState.mode(context)
        // sinkronkan dengan status transaksi terbaru (dari push / polling)
        if (mode == WState.QR) {
            val trx = WState.trx(context)
            val status = trx?.let { Graph.repo.cached(it)?.status ?: p.seen[it]?.let { s -> runCatching { PayStatus.valueOf(s) }.getOrNull() } }
            val exp = WState.expires(context)
            when {
                status == PayStatus.PAID -> { WState.set(context) { putString("mode", WState.PAID) }; mode = WState.PAID }
                status != null && status.isFinal || (exp > 0 && System.currentTimeMillis() > exp) -> {
                    WState.set(context) { putString("mode", WState.ERROR); putString("msg", t("QRIS sudah kedaluwarsa atau dibatalkan.", "QRIS expired or was canceled.")) }
                    mode = WState.ERROR
                }
            }
        }
        val qr: Bitmap? = if (mode == WState.QR) runCatching { BitmapFactory.decodeFile(WState.qrFile(context).path) }.getOrNull() else null

        provideContent {
            GlanceTheme {
                Box(GlanceModifier.fillMaxSize().cornerRadius(26.dp).background(W.Ink).padding(14.dp)) {
                    when {
                        !connected -> NotConnected(context)
                        mode == WState.LOADING -> Center(t("Membuat QRIS…", "Creating QRIS…"), Fmt.rupiah(WState.amount(context).toLongOrNull() ?: 0))
                        mode == WState.QR -> QrView(context, qr)
                        mode == WState.PAID -> PaidView(context)
                        mode == WState.ERROR -> ErrorView(context)
                        else -> Pad(context, today, balance)
                    }
                }
            }
        }
    }

    /* ---------- tampilan ---------- */

    @Composable
    private fun Header(label: String, value: String) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(R.drawable.ic_widget_mark), "qriskuu", GlanceModifier.size(16.dp))
            Spacer(GlanceModifier.width(6.dp))
            Text(label, style = ts(11, W.Faint))
            Spacer(GlanceModifier.width(4.dp))
            androidx.glance.text.Text(value, style = ts(11, W.White, bold = true), maxLines = 1)
        }
    }

    @Composable
    private fun Pad(ctx: Context, today: Long, balance: Long?) {
        val amount = WState.amount(ctx).toLongOrNull() ?: 0L
        val method = WState.method(ctx)
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.defaultWeight()) {
                    if (balance != null) Header(t("Saldo", "Balance"), Fmt.rupiah(balance)) else Header(t("Hari ini", "Today"), Fmt.rupiah(today))
                }
                PayMethod.entries.forEach { m ->
                    val on = m == method
                    Spacer(GlanceModifier.width(4.dp))
                    Box(
                        GlanceModifier.cornerRadius(12.dp).background(if (on) W.Lime else W.Ink2).padding(horizontal = 9.dp, vertical = 4.dp)
                            .clickable(actionRunCallback<SetMethod>(actionParametersOf(KeyParam to m.api))),
                    ) { Text(if (m == PayMethod.GOPAY) "GoPay" else "Shopee", style = ts(11, if (on) W.Ink else W.Faint, bold = true)) }
                }
            }
            Spacer(GlanceModifier.height(6.dp))
            Text(
                if (amount == 0L) "Rp0" else Fmt.rupiah(amount),
                style = ts(28, if (amount == 0L) W.Muted else W.Lime, bold = true), maxLines = 1,
            )
            Spacer(GlanceModifier.height(6.dp))
            Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("000", "0", "del")).forEachIndexed { r, row ->
                    if (r > 0) Spacer(GlanceModifier.height(5.dp))
                    Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                        row.forEachIndexed { i, k ->
                            if (i > 0) Spacer(GlanceModifier.width(5.dp))
                            Box(
                                GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(14.dp).background(W.Ink2)
                                    .clickable(actionRunCallback<KeyPress>(actionParametersOf(KeyParam to k))),
                                contentAlignment = Alignment.Center,
                            ) { Text(if (k == "del") "⌫" else k, style = ts(17, W.White, bold = true)) }
                        }
                    }
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            Button(
                if (amount > 0) t("Buat QRIS", "Create QRIS") else t("Ketik nominal", "Enter amount"),
                if (amount > 0) actionRunCallback<CreateQr>() else actionRunCallback<KeyPress>(actionParametersOf(KeyParam to "noop")),
                filled = amount > 0,
            )
        }
    }

    @Composable
    private fun QrView(ctx: Context, qr: Bitmap?) {
        val method = WState.method(ctx)
        val exp = WState.expires(ctx)
        Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(Fmt.rupiah(WState.shownAmount(ctx)), style = ts(20, W.Lime, bold = true), maxLines = 1)
                    Text(
                        method.label + (if (exp > 0) t(" · s/d ", " · until ") + Fmt.clock(exp) else ""),
                        style = ts(11, W.Faint), maxLines = 1,
                    )
                }
                Box(GlanceModifier.cornerRadius(10.dp).background(Color(0xFF3A2E12)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Text(t("Menunggu", "Waiting"), style = ts(10, W.Amber, bold = true))
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            Box(
                GlanceModifier.fillMaxWidth().defaultWeight().cornerRadius(18.dp).background(W.White).padding(8.dp)
                    .clickable(WState.trx(ctx)?.let { open(ctx, it) } ?: open(ctx, "home")),
                contentAlignment = Alignment.Center,
            ) {
                if (qr != null) Image(ImageProvider(qr), "QRIS", GlanceModifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else Text(t("QR tidak tersedia, ketuk untuk buka", "QR unavailable, tap to open"), style = ts(12, W.Muted))
            }
            Spacer(GlanceModifier.height(8.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                Box(GlanceModifier.defaultWeight()) { Button(t("Batalkan", "Cancel"), actionRunCallback<CancelQr>(), filled = false) }
                Spacer(GlanceModifier.width(6.dp))
                Box(GlanceModifier.defaultWeight()) { Button(t("Buka", "Open"), WState.trx(ctx)?.let { open(ctx, it) } ?: open(ctx, "home"), filled = true) }
            }
        }
    }

    @Composable
    private fun PaidView(ctx: Context) {
        Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
            Box(GlanceModifier.size(56.dp).cornerRadius(28.dp).background(W.Lime), contentAlignment = Alignment.Center) {
                Text("✓", style = ts(28, W.Ink, bold = true))
            }
            Spacer(GlanceModifier.height(10.dp))
            Text(t("Lunas", "Paid"), style = ts(14, W.Faint))
            Text("+" + Fmt.rupiah(WState.shownAmount(ctx)), style = ts(26, W.Lime, bold = true), maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            Button(t("Transaksi baru", "New payment"), actionRunCallback<ResetPad>(), filled = true)
        }
    }

    @Composable
    private fun ErrorView(ctx: Context) {
        Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
            Text("!", style = ts(28, W.Amber, bold = true))
            Spacer(GlanceModifier.height(6.dp))
            Text(WState.message(ctx).ifBlank { t("Gagal membuat QRIS.", "Could not create QRIS.") }, style = ts(13, W.White), maxLines = 4)
            Spacer(GlanceModifier.defaultWeight())
            Button(t("Kembali", "Back"), actionRunCallback<BackToPad>(), filled = true)
        }
    }

    @Composable
    private fun Center(title: String, sub: String) {
        Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
            Text(sub, style = ts(24, W.Lime, bold = true), maxLines = 1)
            Spacer(GlanceModifier.height(4.dp))
            Text(title, style = ts(13, W.Faint))
        }
    }

    @Composable
    private fun NotConnected(ctx: Context) {
        Column(GlanceModifier.fillMaxSize()) {
            Header("qriskuu", "")
            Spacer(GlanceModifier.defaultWeight())
            Text(t("Buka aplikasi untuk menghubungkan akun", "Open the app to connect your account"), style = ts(13, W.White), maxLines = 3)
            Spacer(GlanceModifier.height(10.dp))
            Button(t("Buka qriskuu", "Open qriskuu"), open(ctx, "home"), filled = true)
        }
    }

    @Composable
    private fun Button(label: String, action: Action, filled: Boolean) {
        Box(
            GlanceModifier.fillMaxWidth().height(42.dp).cornerRadius(21.dp).background(if (filled) W.Lime else W.Ink2).clickable(action),
            contentAlignment = Alignment.Center,
        ) { Text(label, style = ts(14, if (filled) W.Ink else W.White, bold = true)) }
    }

    @Composable
    private fun Text(text: String, style: androidx.glance.text.TextStyle, maxLines: Int = 1) =
        androidx.glance.text.Text(text, style = style, maxLines = maxLines)

    companion object {
        /** Panggil setelah data berubah (sinkron / push). Aman dipanggil walau widget belum dipasang. */
        suspend fun refresh(context: Context) = Widgets.refreshAll(context)
    }
}

internal val KeyParam = ActionParameters.Key<String>("k")

class KeyPress : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val k = parameters[KeyParam] ?: return
        val cur = WState.amount(context)
        val next = when (k) {
            "del" -> cur.dropLast(1)
            "noop" -> return
            else -> (cur + k).trimStart('0').take(10)
        }
        if ((next.toLongOrNull() ?: 0) > 1_000_000_000) return
        WState.set(context) { putString("amount", next) }
        QriskuuWidget().updateAll(context)
    }
}

class SetMethod : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WState.set(context) { putString("method", parameters[KeyParam] ?: "gopay") }
        QriskuuWidget().updateAll(context)
    }
}

class CreateQr : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        if ((WState.amount(context).toLongOrNull() ?: 0) <= 0) return
        WState.set(context) { putString("mode", WState.LOADING) }
        QriskuuWidget().updateAll(context)
        // panggilan jaringan dijalankan di WorkManager (aksi widget punya batas waktu pendek)
        WorkManager.getInstance(context).enqueueUniqueWork(
            WidgetQrWorker.NAME, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<WidgetQrWorker>().build(),
        )
    }
}

class CancelQr : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Graph.init(context)
        val trx = WState.trx(context)
        WorkManager.getInstance(context).cancelUniqueWork(WidgetQrWorker.NAME)
        WState.reset(context)
        QriskuuWidget().updateAll(context)
        if (trx != null) runCatching { Graph.repo.cancel(trx) }
    }
}

class ResetPad : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WState.reset(context)
        QriskuuWidget().updateAll(context)
    }
}

class BackToPad : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WState.set(context) { putString("mode", WState.PAD); remove("trx"); remove("msg") }
        QriskuuWidget().updateAll(context)
    }
}

/** Membuat QRIS untuk widget, lalu memantau statusnya sampai lunas / kedaluwarsa (maks ±9 menit). */
class WidgetQrWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    companion object { const val NAME = "widget_qr" }

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        Graph.init(ctx)
        val amount = WState.amount(ctx).toLongOrNull() ?: return Result.success()
        val method = WState.method(ctx)
        val p = try {
            Graph.repo.create(amount, method, deeplink = false)
        } catch (e: Exception) {
            WState.set(ctx) { putString("mode", WState.ERROR); putString("msg", e.message ?: t("Gagal membuat QRIS.", "Could not create QRIS.")) }
            QriskuuWidget().updateAll(ctx)
            return Result.success()
        }
        val bmp: Bitmap? = when {
            p.qrString != null -> runCatching { qrAndroidBitmap(p.qrString, 480) }.getOrNull()
            p.qrImage != null -> Graph.api.imageBytes(p.qrImage)?.let { b -> runCatching { BitmapFactory.decodeByteArray(b, 0, b.size) }.getOrNull() }
                ?.let { if (it.width > 600) Bitmap.createScaledBitmap(it, 600, 600 * it.height / it.width, true) else it }
            else -> null
        }
        runCatching { WState.qrFile(ctx).outputStream().use { o -> bmp?.compress(Bitmap.CompressFormat.PNG, 100, o) } }
        WState.set(ctx) {
            putString("mode", WState.QR); putString("trx", p.trxId); putLong("shown", p.amount)
            putLong("exp", p.expiresAt ?: 0L); putString("amount", "")
        }
        QriskuuWidget().updateAll(ctx)

        // pantau status (push FCM juga memperbarui; ini cadangan bila push terlambat)
        val until = System.currentTimeMillis() + 9 * 60_000L
        while (System.currentTimeMillis() < until && WState.mode(ctx) == WState.QR && WState.trx(ctx) == p.trxId) {
            delay(4_000)
            val s = runCatching { Graph.repo.refreshOne(p.trxId)?.status }.getOrNull()
            if (s != null && s != PayStatus.PENDING) {
                if (s == PayStatus.PAID) runCatching { Graph.repo.loadBalance(force = true) }
                QriskuuWidget().updateAll(ctx); break
            }
            val exp = WState.expires(ctx)
            if (exp > 0 && System.currentTimeMillis() > exp) { QriskuuWidget().updateAll(ctx); break }
        }
        return Result.success()
    }
}

class QriskuuWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QriskuuWidget()
}
