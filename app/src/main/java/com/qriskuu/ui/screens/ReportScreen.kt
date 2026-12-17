package com.qriskuu.ui.screens

import com.qriskuu.util.t

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.qriskuu.Graph
import com.qriskuu.data.PayMethod
import com.qriskuu.data.PayStatus
import com.qriskuu.data.Payment
import com.qriskuu.ui.components.BtnStyle
import com.qriskuu.ui.components.CircleButton
import com.qriskuu.ui.components.PillButton
import com.qriskuu.ui.components.QCard
import com.qriskuu.ui.components.Segmented
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private enum class Period(private val idLabel: String, private val enLabel: String) {
    TODAY("Hari ini", "Today"), WEEK("7 hari", "7 days"), MONTH("30 hari", "30 days"), THIS_MONTH("Bulan ini", "This month");

    val label: String get() = t(idLabel, enLabel)
}

@Composable
fun ReportScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val payments by Graph.repo.payments.collectAsState()
    var period by remember { mutableStateOf(Period.WEEK) }
    val loading by Graph.repo.loadingMore.collectAsState()

    val today = LocalDate.now()
    val from = when (period) {
        Period.TODAY -> today
        Period.WEEK -> today.minusDays(6)
        Period.MONTH -> today.minusDays(29)
        Period.THIS_MONTH -> today.withDayOfMonth(1)
    }
    // muat halaman lama sampai seluruh periode tertutup (100 transaksi per halaman)
    LaunchedEffect(period) {
        runCatching {
            if (payments.isEmpty()) Graph.repo.sync()
            Graph.repo.loadSince(from.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
        }
    }
    fun dayOf(p: Payment) = (p.paidAt ?: p.createdAt)?.let(Fmt::day)
    val inRange = payments.filter { p -> dayOf(p)?.let { !it.isBefore(from) && !it.isAfter(today) } == true }
    val paid = inRange.filter { it.status == PayStatus.PAID || it.status == PayStatus.PARTIAL_REFUND }
    val gross = paid.sumOf { it.amount }
    val refunds = inRange.filter { it.status == PayStatus.REFUNDED || it.status == PayStatus.PARTIAL_REFUND }
        .sumOf { it.refundedAmount ?: it.amount }
    val failed = inRange.count { it.status == PayStatus.EXPIRED || it.status == PayStatus.CANCELED }
    val avg = if (paid.isEmpty()) 0L else gross / paid.size
    val successRate = if (inRange.isEmpty()) 0 else paid.size * 100 / inRange.size

    // grafik: per jam untuk hari ini, per hari untuk periode lain
    val series: List<Pair<String, Long>> = if (period == Period.TODAY) {
        (0..23).map { h -> "%02d".format(h) to paid.filter { p -> (p.paidAt ?: p.createdAt)?.let { hourOf(it) } == h }.sumOf { it.amount } }
    } else {
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
            .map { d -> d.format(DateTimeFormatter.ofPattern("d")) to paid.filter { dayOf(it) == d }.sumOf { it.amount } }
    }
    val byMethod = PayMethod.entries.map { m -> m to paid.filter { it.method == m }.sumOf { it.amount } }
    val byWallet = paid.groupBy { it.paidFrom?.takeIf(String::isNotBlank) ?: t("Lainnya", "Other") }
        .mapValues { (_, v) -> v.size }.entries.sortedByDescending { it.value }.take(5)
    val busyHours = paid.groupBy { p -> (p.paidAt ?: p.createdAt)?.let { hourOf(it) } ?: -1 }
        .filterKeys { it >= 0 }.mapValues { it.value.size }.entries.sortedByDescending { it.value }.take(3)

    Column(Modifier.fillMaxSize().background(Q.Bg)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleButton(Icons.AutoMirrored.Outlined.ArrowBack, onBack, contentDescription = t("Kembali", "Back"))
            Text("Laporan", style = QType.bodyBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Spacer(Modifier.size(44.dp))
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Segmented(Period.entries, period, { it.label }, { period = it }, Modifier.fillMaxWidth())

            // hero
            QCard(Modifier.fillMaxWidth(), color = Q.Ink, radius = 28.dp, padding = PaddingValues(20.dp)) {
                Text(
                    t("Uang masuk · ${period.label.lowercase()}", "Received · ${period.label.lowercase()}") + if (loading) t(" · memuat…", " · loading…") else "",
                    style = QType.small.copy(color = Q.Faint),
                )
                Spacer(Modifier.height(8.dp))
                Text(Fmt.rupiah(gross), style = QType.hero.copy(color = Q.Lime), maxLines = 1)
                Spacer(Modifier.height(14.dp))
                Bars(series.map { it.second }, highlightLast = period != Period.TODAY)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    val labels = series.map { it.first }
                    val step = (labels.size / 6).coerceAtLeast(1)
                    labels.forEachIndexed { i, l -> if (i % step == 0 || i == labels.lastIndex) Text(l, style = QType.tag.copy(color = Q.Muted)) }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric(t("Transaksi lunas", "Paid transactions"), paid.size.toString(), Modifier.weight(1f))
                Metric(t("Rata-rata", "Average"), compact(avg), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric(t("Berhasil", "Success rate"), "$successRate%", Modifier.weight(1f))
                Metric(t("Refund", "Refunds"), if (refunds > 0) "−" + compact(refunds) else "0", Modifier.weight(1f), accent = if (refunds > 0) Q.SkyText else null)
            }
            if (failed > 0) Text("$failed transaksi kedaluwarsa atau dibatalkan pada periode ini.", style = QType.small, modifier = Modifier.padding(horizontal = 4.dp))

            // metode
            QCard(Modifier.fillMaxWidth()) {
                Text("Metode", style = QType.bodyBold)
                Spacer(Modifier.height(12.dp))
                val max = (byMethod.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
                byMethod.forEach { (m, v) ->
                    ShareRow(m.label, Fmt.rupiah(v), v.toFloat() / max, if (m == PayMethod.GOPAY) Q.Lime else Q.AmberSoft)
                }
            }

            if (byWallet.isNotEmpty()) QCard(Modifier.fillMaxWidth()) {
                Text("Dibayar pakai", style = QType.bodyBold)
                Spacer(Modifier.height(12.dp))
                val max = byWallet.first().value.coerceAtLeast(1)
                byWallet.forEach { (w, n) -> ShareRow(w, "$n×", n.toFloat() / max, Q.Card2) }
            }

            if (busyHours.isNotEmpty()) QCard(Modifier.fillMaxWidth()) {
                Text("Jam ramai", style = QType.bodyBold)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    busyHours.forEach { (h, n) ->
                        Column(Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(Q.Card2).padding(12.dp)) {
                            Text("%02d.00".format(h), style = QType.number.copy(fontSize = QType.bodyBold.fontSize))
                            Text("$n transaksi", style = QType.small)
                        }
                    }
                }
            }

            Text(
                t("Dihitung dari transaksi yang dimuat dari qriskuu.com di HP ini.", "Calculated from transactions loaded from qriskuu.com on this phone."),
                style = QType.small.copy(color = Q.Faint), modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        PillButton(
            t("Ekspor CSV", "Export CSV"), { exportCsv(ctx, inRange, period.label) },
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            style = BtnStyle.Dark, icon = Icons.Outlined.FileDownload, enabled = inRange.isNotEmpty(),
        )
    }
}

private fun hourOf(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).hour

@Composable
private fun Metric(label: String, value: String, modifier: Modifier = Modifier, accent: Color? = null) {
    QCard(modifier, radius = 20.dp, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, style = QType.small, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text(value, style = QType.number.copy(color = accent ?: Q.Text), maxLines = 1)
    }
}

@Composable
private fun ShareRow(label: String, value: String, fraction: Float, color: Color) {
    Column(Modifier.padding(bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = QType.body, modifier = Modifier.weight(1f))
            Text(value, style = QType.bodyBold)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Q.Card2)) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(8.dp).clip(CircleShape).background(if (color == Q.Card2) Q.Ink else color))
        }
    }
}

@Composable
private fun Bars(values: List<Long>, highlightLast: Boolean) {
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
    val anim = remember(values.size) { Animatable(0f) }
    LaunchedEffect(values.size) { anim.animateTo(1f, tween(700)) }
    Canvas(Modifier.fillMaxWidth().height(72.dp)) {
        val n = values.size.coerceAtLeast(1)
        val gap = if (n > 20) 3.dp.toPx() else 6.dp.toPx()
        val barW = (size.width - gap * (n - 1)) / n
        values.forEachIndexed { i, v ->
            val h = if (v == 0L) 3.dp.toPx() else ((v / max) * size.height * anim.value).coerceAtLeast(3.dp.toPx())
            val hot = if (highlightLast) i == n - 1 else v.toFloat() == max && v > 0
            drawRoundRect(
                color = if (hot) Q.Lime else Q.Ink2,
                topLeft = Offset(i * (barW + gap), size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius((barW / 2).coerceAtMost(8.dp.toPx())),
            )
        }
    }
}

private fun exportCsv(ctx: Context, rows: List<Payment>, label: String) {
    fun esc(s: String?) = "\"" + (s ?: "").replace("\"", "\"\"") + "\""
    val fmtDate = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    val csv = buildString {
        appendLine("id,tanggal,jam,status,metode,dibayar_via,nominal,refund")
        rows.sortedBy { it.createdAt ?: 0 }.forEach { p ->
            val t = p.paidAt ?: p.createdAt
            appendLine(listOf(
                esc(p.trxId),
                t?.let { Fmt.day(it).format(fmtDate) } ?: "",
                t?.let { Fmt.clock(it) } ?: "",
                p.status.name.lowercase(),
                p.method?.api ?: "",
                esc(p.paidFrom),
                p.amount.toString(),
                (p.refundedAmount ?: 0).toString(),
            ).joinToString(","))
        }
    }
    val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
    val file = File(dir, "qriskuu-${label.replace(' ', '-').lowercase()}-${LocalDate.now()}.csv").apply { writeText(csv) }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    ctx.startActivity(Intent.createChooser(
        Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        t("Ekspor laporan", "Export report"),
    ))
}
