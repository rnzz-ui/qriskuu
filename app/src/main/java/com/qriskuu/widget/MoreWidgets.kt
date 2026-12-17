package com.qriskuu.widget

import com.qriskuu.util.t

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.qriskuu.Graph
import com.qriskuu.MainActivity
import com.qriskuu.R
import com.qriskuu.data.PayStatus
import com.qriskuu.notify.CashierService
import com.qriskuu.util.Fmt

/* ---------------- warna & helper bersama ---------------- */

internal object W {
    val Ink = Color(0xFF0E0E0F)
    val Ink2 = Color(0xFF232325)
    val Lime = Color(0xFFD4F54A)
    val LimeSoft = Color(0xFFEDF8C4)
    val LimeText = Color(0xFF3F5200)
    val Amber = Color(0xFFF2B544)
    val Sky = Color(0xFF8CC8FF)
    val White = Color(0xFFFFFFFF)
    val Faint = Color(0xFFA3A3A8)
    val Muted = Color(0xFF6E6E73)
}

internal fun c(color: Color) = ColorProvider(color)
internal fun ts(size: Int, color: Color, bold: Boolean = false) =
    TextStyle(color = c(color), fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

internal fun open(ctx: Context, path: String): Action =
    actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse("qriskuu://payment/$path"), ctx, MainActivity::class.java))

internal fun compactRp(v: Long): String = when {
    v >= 1_000_000 -> "Rp" + String.format(Fmt.ID, "%.1fjt", v / 1_000_000.0).replace(",0jt", "jt")
    v >= 1_000 -> "Rp${v / 1_000}rb"
    else -> "Rp$v"
}

/** Perbarui semua widget qriskuu yang terpasang. */
object Widgets {
    private val all: List<() -> GlanceAppWidget> = listOf(
        { QriskuuWidget() }, { QuickQrWidget() }, { QuickAmountWidget() },
        { RecentWidget() }, { WeekWidget() }, { CashierWidget() },
    )

    suspend fun refreshAll(ctx: Context) {
        val mgr = GlanceAppWidgetManager(ctx)
        all.forEach { make ->
            val w = make()
            runCatching { if (mgr.getGlanceIds(w.javaClass).isNotEmpty()) w.updateAll(ctx) }
        }
    }
}

/* ---------------- 1. Buat QRIS (kecil) ---------------- */

class QuickQrWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Graph.init(context)
        val connected = Graph.prefs.apiKey.value != null
        provideContent {
            GlanceTheme {
                Column(
                    GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(W.Lime).padding(14.dp)
                        .clickable(open(context, if (connected) "charge" else "home")),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(ImageProvider(R.drawable.ic_shortcut_qr), "QRIS", GlanceModifier.size(30.dp))
                    Spacer(GlanceModifier.height(6.dp))
                    Text("Buat QRIS", style = ts(14, W.Ink, bold = true))
                }
            }
        }
    }
}

/* ---------------- 2. Nominal cepat ---------------- */

class QuickAmountWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Graph.init(context)
        provideContent {
            GlanceTheme {
                Column(GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(W.Ink).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
                        Image(ImageProvider(R.drawable.ic_widget_mark), "qriskuu", GlanceModifier.size(14.dp))
                        Spacer(GlanceModifier.width(6.dp))
                        Text("QRIS cepat", style = ts(12, W.Faint))
                    }
                    Spacer(GlanceModifier.height(8.dp))
                    Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                        listOf(10_000L, 25_000L, 50_000L, 100_000L).forEachIndexed { i, a ->
                            if (i > 0) Spacer(GlanceModifier.width(6.dp))
                            Box(
                                GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(16.dp)
                                    .background(if (i == 2) W.Lime else W.Ink2)
                                    .clickable(open(context, "charge?amount=$a")),
                                contentAlignment = Alignment.Center,
                            ) { Text("${a / 1000}rb", style = ts(15, if (i == 2) W.Ink else W.White, bold = true)) }
                        }
                    }
                }
            }
        }
    }
}

/* ---------------- 3. Transaksi terbaru ---------------- */

class RecentWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Graph.init(context)
        val p = Graph.prefs
        val fresh = Fmt.day(p.todayAt) == java.time.LocalDate.now()
        val rows = p.widgetRecent.lines().filter { it.isNotBlank() }.take(4).mapNotNull { line ->
            val f = line.split('\t'); if (f.size < 5) null else f
        }
        provideContent {
            GlanceTheme {
                Column(GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(W.White).padding(14.dp).clickable(open(context, "home"))) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
                        Text("Terbaru", style = ts(14, W.Ink, bold = true), modifier = GlanceModifier.defaultWeight())
                        Text(if (fresh) "+" + compactRp(p.todayTotal) + t(" hari ini", " today") else "", style = ts(12, W.LimeText, bold = true))
                    }
                    Spacer(GlanceModifier.height(6.dp))
                    if (rows.isEmpty()) Text("Belum ada transaksi", style = ts(12, W.Muted))
                    rows.forEach { f ->
                        val status = runCatching { PayStatus.valueOf(f[2]) }.getOrDefault(PayStatus.UNKNOWN)
                        val (bg, fg) = when (status) {
                            PayStatus.PAID -> W.LimeSoft to W.LimeText
                            PayStatus.PENDING -> Color(0xFFFBEBC8) to Color(0xFF8A5A00)
                            PayStatus.REFUNDED, PayStatus.PARTIAL_REFUND -> Color(0xFFDCEBFB) to Color(0xFF1D5FA8)
                            else -> Color(0xFFF4F4F1) to W.Muted
                        }
                        Row(
                            GlanceModifier.fillMaxWidth().padding(vertical = 5.dp).clickable(open(context, f[0])),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(GlanceModifier.defaultWeight()) {
                                Text((if (status == PayStatus.PAID) "+" else "") + Fmt.rupiah(f[1].toLongOrNull() ?: 0), style = ts(13, W.Ink, bold = true))
                                val t = f[4].toLongOrNull()?.takeIf { it > 0 }?.let { Fmt.clock(it) } ?: ""
                                Text(listOf(f[3], t).filter { it.isNotBlank() }.joinToString(" · "), style = ts(11, W.Muted))
                            }
                            Box(GlanceModifier.cornerRadius(10.dp).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                Text(status.label, style = ts(10, fg, bold = true))
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ---------------- 4. Grafik minggu ini ---------------- */

class WeekWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Graph.init(context)
        val days = Graph.prefs.widgetWeek.split(',').mapNotNull {
            val (l, v) = it.split(':').let { p -> if (p.size == 2) p[0] to (p[1].toLongOrNull() ?: 0L) else return@mapNotNull null }
            l to v
        }
        val total = days.sumOf { it.second }
        val max = (days.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
        provideContent {
            GlanceTheme {
                Column(GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(W.Ink).padding(14.dp).clickable(open(context, "report"))) {
                    Text("7 hari terakhir", style = ts(12, W.Faint))
                    Text(compactRp(total), style = ts(22, W.Lime, bold = true))
                    Spacer(GlanceModifier.defaultWeight())
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        days.forEachIndexed { i, (label, v) ->
                            if (i > 0) Spacer(GlanceModifier.width(5.dp))
                            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                                val h = if (v == 0L) 4 else (4 + 44 * v / max).toInt()
                                Box(GlanceModifier.fillMaxWidth().height(h.dp).cornerRadius(6.dp).background(if (i == days.lastIndex) W.Lime else W.Ink2)) {}
                                Spacer(GlanceModifier.height(4.dp))
                                Text(label, style = ts(10, if (i == days.lastIndex) W.White else W.Muted))
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ---------------- 5. Mode kasir (toggle) ---------------- */

class CashierWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Graph.init(context)
        val on = Graph.prefs.notif.value.cashierMode
        val connected = Graph.prefs.apiKey.value != null
        provideContent {
            GlanceTheme {
                Row(
                    GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(if (on) W.Lime else W.Ink).padding(14.dp)
                        .clickable(if (connected) actionRunCallback<ToggleCashier>() else open(context, "home")),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(ImageProvider(R.drawable.ic_tile_voice), t("Mode kasir", "Cashier mode"), GlanceModifier.size(26.dp),
                        colorFilter = androidx.glance.ColorFilter.tint(c(if (on) W.Ink else W.Lime)))
                    Spacer(GlanceModifier.width(10.dp))
                    Column(GlanceModifier.defaultWeight()) {
                        Text("Mode kasir", style = ts(14, if (on) W.Ink else W.White, bold = true))
                        Text(if (on) t("Aktif · suara on", "On · voice on") else t("Mati · ketuk untuk nyalakan", "Off · tap to turn on"), style = ts(11, if (on) W.LimeText else W.Faint))
                    }
                }
            }
        }
    }
}

class ToggleCashier : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Graph.init(context)
        val on = !Graph.prefs.notif.value.cashierMode
        Graph.prefs.updateNotif { it.copy(cashierMode = on) }
        if (on) runCatching { CashierService.start(context) } else CashierService.stop(context)
        CashierWidget().updateAll(context)
    }
}

/* ---------------- receivers ---------------- */

class QuickQrWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = QuickQrWidget() }
class QuickAmountWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = QuickAmountWidget() }
class RecentWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = RecentWidget() }
class WeekWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WeekWidget() }
class CashierWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = CashierWidget() }
