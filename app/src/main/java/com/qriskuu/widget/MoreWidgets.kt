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
        { QriskuuWidget() },
    )

    suspend fun refreshAll(ctx: Context) {
        val mgr = GlanceAppWidgetManager(ctx)
        all.forEach { make ->
            val w = make()
            runCatching { if (mgr.getGlanceIds(w.javaClass).isNotEmpty()) w.updateAll(ctx) }
        }
    }
}

