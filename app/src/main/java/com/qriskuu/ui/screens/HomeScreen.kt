package com.qriskuu.ui.screens

import com.qriskuu.util.t

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.qriskuu.util.DeviceSetup
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qriskuu.Graph
import com.qriskuu.data.PayStatus
import com.qriskuu.notify.CashierService
import com.qriskuu.ui.components.Avatar
import com.qriskuu.ui.components.MerchantAvatar
import com.qriskuu.ui.components.BtnStyle
import com.qriskuu.ui.components.CircleButton
import com.qriskuu.ui.components.EmptyState
import com.qriskuu.ui.components.PaymentRow
import com.qriskuu.ui.components.PillButton
import com.qriskuu.ui.components.PulseDot
import com.qriskuu.ui.components.QCard
import com.qriskuu.ui.components.SectionHeader
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onCharge: () -> Unit,
    onOpen: (String) -> Unit,
    onInbox: () -> Unit,
    onAll: () -> Unit,
    onReport: () -> Unit = onAll,
    onSetup: () -> Unit = {},
    contentPadding: PaddingValues,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val payments by Graph.repo.payments.collectAsState()
    val merchant by Graph.repo.merchant.collectAsState()
    val inbox by Graph.prefs.inbox.collectAsState()
    val notif by Graph.prefs.notif.collectAsState()
    var refreshing by remember { mutableStateOf(false) }
    var withdraw by remember { mutableStateOf(false) }
    if (withdraw) WithdrawSheet(onDismiss = { withdraw = false })
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun refresh() {
        refreshing = true
        error = runCatching { Graph.repo.sync() }.exceptionOrNull()?.message
        runCatching { Graph.repo.loadBalance(force = true) }
        refreshing = false
    }
    LaunchedEffect(Unit) { Graph.repo.loadMerchant(); refresh() }

    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var deviceReady by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        deviceReady = DeviceSetup.notificationsReady(ctx) && DeviceSetup.batteryUnrestricted(ctx)
        onPauseOrDispose { }
    }

    val today = LocalDate.now()
    fun paidOn(d: LocalDate) = payments.filter { it.status == PayStatus.PAID && (it.paidAt ?: it.createdAt)?.let(Fmt::day) == d }
    val paidToday = paidOn(today)
    val total = paidToday.sumOf { it.amount }
    val pending = payments.count { it.status == PayStatus.PENDING }
    val avg: Long = if (paidToday.isEmpty()) 0L else total / paidToday.size
    val week = (6 downTo 0).map { today.minusDays(it.toLong()) }.map { it to paidOn(it).sumOf { p -> p.amount } }
    val name = merchant?.name ?: Graph.prefs.merchantName ?: "Merchant"
    val greeting = when (LocalTime.now().hour) { in 4..10 -> t("Selamat pagi,", "Good morning,"); in 11..14 -> t("Selamat siang,", "Good afternoon,"); in 15..17 -> t("Selamat sore,", "Good afternoon,"); else -> t("Selamat malam,", "Good evening,") }

    PullToRefreshBox(isRefreshing = refreshing, onRefresh = { scope.launch { refresh() } }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().background(Q.Bg),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // header
            item {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    MerchantAvatar(name, merchant?.logoUrl, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(greeting, style = QType.small)
                        Text(name, style = QType.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    CircleButton(Icons.Outlined.NotificationsNone, onInbox, badge = inbox.any { !it.read }, contentDescription = t("Notifikasi", "Notifications"))
                }
            }

            item { com.qriskuu.ui.components.UpdateCard() }

            // peringatan bila notifikasi / baterai belum siap
            if (!deviceReady) item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Q.RedSoft).clickable(onClick = onSetup)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.NotificationsOff, null, tint = Q.RedText, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Notifikasi bisa terlambat", style = QType.bodyBold.copy(color = Q.RedText))
                        Text("Ketuk untuk menyiapkan HP kasir", style = QType.small.copy(color = Q.RedText))
                    }
                    Text("Perbaiki", style = QType.tag.copy(color = Q.White),
                        modifier = Modifier.clip(CircleShape).background(Q.RedText).padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }

            // hero hitam
            item {
                val yesterday = week[5].second
                val weekTotal = week.sumOf { it.second }
                QCard(color = Q.Ink, radius = 28.dp, padding = PaddingValues(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulseDot(Q.Lime)
                        Spacer(Modifier.width(8.dp))
                        Text(t("Masuk hari ini", "Received today"), style = QType.small.copy(color = Q.White), modifier = Modifier.alpha(0.7f).weight(1f))
                        Text(
                            today.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", java.util.Locale(t("id", "en")))),
                            style = QType.tag.copy(color = Q.White),
                            modifier = Modifier.clip(CircleShape).background(Q.Ink2).padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val shown by animateFloatAsState(total.toFloat(), tween(700), label = "total")
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("Rp", style = QType.number.copy(color = Q.Lime), modifier = Modifier.padding(bottom = 6.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(Fmt.rupiah(shown.toLong()).removePrefix("Rp"), style = QType.hero.copy(color = Q.Lime), maxLines = 1)
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val (label, up) = when {
                                    total == 0L && yesterday == 0L -> t("Belum ada pembayaran", "No payments yet") to null
                                    yesterday == 0L -> t("Baru hari ini", "New today") to true
                                    else -> {
                                        val pct = ((total - yesterday) * 100 / yesterday)
                                        (if (pct >= 0) "▲ $pct%" else "▼ ${-pct}%") + t(" vs kemarin", " vs yesterday") to (pct >= 0)
                                    }
                                }
                                Text(
                                    label,
                                    style = QType.tag.copy(color = when (up) { true -> Q.Lime; false -> Color(0xFFFF8A7A); null -> Q.Faint }),
                                    modifier = Modifier.clip(CircleShape).background(Q.Ink2).padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(t("${paidToday.size} transaksi", "${paidToday.size} transactions"), style = QType.tag.copy(color = Q.Faint))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        CircleButton(
                            androidx.compose.ui.graphics.vector.ImageVector.vectorResource(com.qriskuu.R.drawable.ic_withdraw),
                            { withdraw = true }, bg = Q.Lime, tint = Q.Ink, size = 52.dp, contentDescription = t("Tarik saldo", "Withdraw"),
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    // grafik 7 hari di panel tersendiri
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF18181A)).padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t("7 hari terakhir", "Last 7 days"), style = QType.small.copy(color = Q.Faint), modifier = Modifier.weight(1f))
                            Text(compact(weekTotal), style = QType.bodyBold.copy(color = Q.White))
                        }
                        Spacer(Modifier.height(12.dp))
                        WeekBars(week)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(t("Terima pembayaran", "Receive payment"), onCharge, Modifier.weight(1f), icon = Icons.Outlined.QrCode2, height = 52.dp)
                        CircleButton(Icons.Outlined.Insights, onReport, bg = Q.Ink2, tint = Q.White, size = 52.dp, contentDescription = t("Laporan", "Reports"))
                    }
                }
            }

            // statistik
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat("Lunas", paidToday.size.toString(), Modifier.weight(1f))
                    Stat("Menunggu", pending.toString(), Modifier.weight(1f), dot = if (pending > 0) Q.AmberText else null)
                    Stat("Rata-rata", compact(avg), Modifier.weight(1f))
                }
            }

            // mode kasir
            item {
                val on = notif.cashierMode
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (on) Q.LimeSoft else Q.Card)
                        .clickable {
                            val v = !on
                            if (v && Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                            Graph.prefs.updateNotif { it.copy(cashierMode = v) }
                            if (v) CashierService.start(ctx) else CashierService.stop(ctx)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Q.Card else Q.Card2), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.GraphicEq, null, tint = Q.Text, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (on) t("Mode kasir aktif", "Cashier mode on") else t("Mode kasir", "Cashier mode"), style = QType.bodyBold)
                        Text(
                            if (on) t("Cek tiap 8 detik · suara on", "Checks every 8s · voice on") else t("Umumkan uang masuk dengan suara", "Announce incoming money by voice"),
                            style = QType.small.copy(color = if (on) Q.LimeText else Q.Muted),
                        )
                    }
                    Text(
                        if (on) "On" else "Off",
                        style = QType.tag.copy(color = if (on) Q.White else Q.Muted),
                        modifier = Modifier.clip(CircleShape).background(if (on) Q.Ink else Q.Card2).padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            error?.let { msg ->
                item { Text(msg, style = QType.small.copy(color = Q.RedText), modifier = Modifier.padding(horizontal = 4.dp)) }
            }

            item { SectionHeader(t("Terbaru", "Recent"), Modifier.padding(top = 6.dp), action = t("Lihat semua", "See all"), onAction = onAll) }
            item {
                QCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    val recent = payments.take(6)
                    if (recent.isEmpty() && !refreshing) EmptyState(t("Belum ada transaksi", "No transactions yet"), t("Tekan “Terima pembayaran” untuk membuat QRIS pertama.", "Tap “Receive payment” to create your first QRIS."))
                    recent.forEachIndexed { i, p -> PaymentRow(p, { onOpen(p.trxId) }, divider = i < recent.lastIndex) }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier, dot: androidx.compose.ui.graphics.Color? = null) {
    QCard(modifier, radius = 20.dp, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = QType.small, modifier = Modifier.weight(1f), maxLines = 1)
            dot?.let { Box(Modifier.size(8.dp).clip(CircleShape).background(it)) }
        }
        Spacer(Modifier.height(6.dp))
        Text(value, style = QType.number, maxLines = 1)
    }
}

@Composable
private fun WeekBars(week: List<Pair<LocalDate, Long>>) {
    val max = (week.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L).toFloat()
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { anim.animateTo(1f, tween(900)) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        week.forEachIndexed { i, (d, v) ->
            val today = i == week.lastIndex
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                // jalur penuh + isi sesuai nilai
                Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF202022)), contentAlignment = Alignment.BottomCenter) {
                    val frac = if (v == 0L) 0f else (v / max * anim.value).coerceIn(0.08f, 1f)
                    if (frac > 0f) Box(Modifier.fillMaxWidth().fillMaxHeight(frac).clip(RoundedCornerShape(10.dp)).background(if (today) Q.Lime else Color(0xFF3A3A3D)))
                }
                Spacer(Modifier.height(6.dp))
                Text(Fmt.shortWeekday(d), style = QType.tag.copy(color = if (today) Q.Lime else Q.Muted))
            }
        }
    }
}

internal fun initials(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "Q" }

internal fun compact(v: Long): String = when {
    v >= 1_000_000 -> String.format(Fmt.ID, "%.1fjt", v / 1_000_000.0).replace(",0jt", "jt")
    v >= 1_000 -> "${v / 1_000}rb"
    else -> v.toString()
}
