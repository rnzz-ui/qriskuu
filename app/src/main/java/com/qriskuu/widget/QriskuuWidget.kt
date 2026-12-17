package com.qriskuu.widget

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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
import com.qriskuu.util.Fmt

private val Ink = Color(0xFF0E0E0F)
private val Ink2 = Color(0xFF232325)
private val Lime = Color(0xFFD4F54A)
private val White = Color(0xFFFFFFFF)
private val Faint = Color(0xFFA3A3A8)

/** Widget layar utama: total uang masuk hari ini + tombol Buat QRIS. */
class QriskuuWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Graph.init(context)
        val p = Graph.prefs
        val connected = p.apiKey.value != null
        val fresh = Fmt.day(p.todayAt) == java.time.LocalDate.now()
        val total = if (fresh) p.todayTotal else 0L
        val count = if (fresh) p.todayCount else 0
        val pending = if (fresh) p.todayPending else 0
        provideContent { GlanceTheme { Content(context, connected, total, count, pending) } }
    }

    @Composable
    private fun Content(ctx: Context, connected: Boolean, total: Long, count: Int, pending: Int) {
        val open = actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse("qriskuu://payment/home"), ctx, MainActivity::class.java))
        val charge = actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse("qriskuu://payment/charge"), ctx, MainActivity::class.java))
        Column(
            GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(Ink).padding(16.dp).clickable(open),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
                Image(ImageProvider(R.drawable.ic_widget_mark), "qriskuu", GlanceModifier.size(16.dp))
                Spacer(GlanceModifier.width(6.dp))
                Text("Masuk hari ini", style = TextStyle(color = ColorProvider(Faint), fontSize = 12.sp))
            }
            Spacer(GlanceModifier.height(6.dp))
            Text(
                if (connected) Fmt.rupiah(total) else "Belum masuk",
                style = TextStyle(color = ColorProvider(Lime), fontSize = 26.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                if (!connected) "Buka aplikasi untuk menghubungkan akun"
                else buildString { append("$count lunas"); if (pending > 0) append(" · $pending menunggu") },
                style = TextStyle(color = ColorProvider(Faint), fontSize = 12.sp),
                maxLines = 1,
            )
            Spacer(GlanceModifier.defaultWeight())
            Box(
                GlanceModifier.fillMaxWidth().height(40.dp).cornerRadius(20.dp).background(if (connected) Lime else Ink2)
                    .clickable(if (connected) charge else open),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (connected) "Buat QRIS" else "Buka qriskuu",
                    style = TextStyle(color = ColorProvider(if (connected) Ink else White), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                )
            }
        }
    }

    companion object {
        /** Panggil setelah data berubah (sinkron / push). Aman dipanggil walau widget belum dipasang. */
        suspend fun refresh(context: Context) {
            runCatching {
                if (GlanceAppWidgetManager(context).getGlanceIds(QriskuuWidget::class.java).isNotEmpty()) {
                    QriskuuWidget().updateAll(context)
                }
            }
        }
    }
}

class QriskuuWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QriskuuWidget()
}
