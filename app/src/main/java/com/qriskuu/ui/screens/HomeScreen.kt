package com.qriskuu.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qriskuu.Graph
import com.qriskuu.data.PayStatus
import com.qriskuu.notify.CashierService
import com.qriskuu.ui.components.EmptyState
import com.qriskuu.ui.components.Hairline
import com.qriskuu.ui.components.IconChip
import com.qriskuu.ui.components.Label
import com.qriskuu.ui.components.Panel
import com.qriskuu.ui.components.PaymentRow
import com.qriskuu.ui.components.PrimaryButton
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onCharge: () -> Unit,
    onOpen: (String) -> Unit,
    onInbox: () -> Unit,
    onAll: () -> Unit,
    contentPadding: PaddingValues,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val payments by Graph.repo.payments.collectAsState()
    val merchant by Graph.repo.merchant.collectAsState()
    val inbox by Graph.prefs.inbox.collectAsState()
    val notif by Graph.prefs.notif.collectAsState()
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun refresh() {
        refreshing = true
        error = runCatching { Graph.repo.sync() }.exceptionOrNull()?.message
        refreshing = false
    }
    LaunchedEffect(Unit) { Graph.repo.loadMerchant(); refresh() }

    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val today = LocalDate.now()
    val paidToday = payments.filter { it.status == PayStatus.PAID && (it.paidAt ?: it.createdAt)?.let(Fmt::day) == today }
    val total = paidToday.sumOf { it.amount }
    val pending = payments.count { it.status == PayStatus.PENDING }
    val week = (6 downTo 0).map { d ->
        val day = today.minusDays(d.toLong())
        day to payments.filter { it.status == PayStatus.PAID && (it.paidAt ?: it.createdAt)?.let(Fmt::day) == day }.sumOf { it.amount }
    }

    PullToRefreshBox(isRefreshing = refreshing, onRefresh = { scope.launch { refresh() } }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().background(Q.Ink), contentPadding = contentPadding) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label(Fmt.dayHeader(today))
                        Spacer(Modifier.height(4.dp))
                        Text(merchant?.name ?: Graph.prefs.merchantName ?: "Merchant", style = QType.title, maxLines = 1)
                    }
                    IconChip(Icons.Outlined.NotificationsNone, onInbox, badge = inbox.any { !it.read })
                }
            }

            // Hero: angka hari ini + grafik 7 hari
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Label("Masuk hari ini")
                    Spacer(Modifier.height(8.dp))
                    val shown by animateFloatAsState(total.toFloat(), tween(700), label = "total")
                    Text(Fmt.rupiah(shown.toLong()), style = QType.hero)
                    Spacer(Modifier.height(6.dp))
                    Row {
                        Text("${paidToday.size} transaksi", style = QType.small)
                        if (pending > 0) Text("  ·  $pending menunggu", style = QType.small.copy(color = Q.Amber))
                    }
                    Spacer(Modifier.height(20.dp))
                    WeekBars(week.map { it.second })
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        week.forEach { (d, _) ->
                            Text(Fmt.shortWeekday(d), style = QType.label.copy(color = if (d == today) Q.Text else Q.Faint), modifier = Modifier.width(24.dp))
                        }
                    }
                }
            }

            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    PrimaryButton("Terima pembayaran", onCharge, icon = Icons.Outlined.QrCode2)
                    Spacer(Modifier.height(12.dp))
                    Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(if (notif.cashierMode) Q.Lime else Q.Raise2), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.GraphicEq, null, tint = if (notif.cashierMode) Q.LimeInk else Q.Muted, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Mode kasir", style = QType.body.copy(fontWeight = FontWeight.Medium))
                                Text(
                                    if (notif.cashierMode) "Memantau tiap 8 detik · suara aktif" else "Umumkan pembayaran dengan suara",
                                    style = QType.small,
                                )
                            }
                            Switch(
                                checked = notif.cashierMode,
                                onCheckedChange = { on ->
                                    if (on && Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    Graph.prefs.updateNotif { it.copy(cashierMode = on) }
                                    if (on) CashierService.start(ctx) else CashierService.stop(ctx)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Q.LimeInk, checkedTrackColor = Q.Lime,
                                    uncheckedThumbColor = Q.Muted, uncheckedTrackColor = Q.Raise2, uncheckedBorderColor = Q.Line,
                                ),
                            )
                        }
                    }
                }
            }

            error?.let { msg ->
                item { Text(msg, color = Q.Red, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
            }

            item {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label("Terbaru", Modifier.weight(1f))
                    Text("Lihat semua", fontSize = 13.sp, color = Q.Text, modifier = Modifier.clickable(onClick = onAll).padding(4.dp))
                }
                Hairline()
            }
            if (payments.isEmpty() && !refreshing) {
                item { EmptyState("Belum ada transaksi", "Tekan “Terima pembayaran” untuk membuat QRIS pertama kamu.") }
            }
            items(payments.take(8), key = { it.trxId }) { p ->
                PaymentRow(p) { onOpen(p.trxId) }
                Hairline(Modifier.padding(start = 74.dp))
            }
        }
    }
}

@Composable
private fun WeekBars(values: List<Long>) {
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
    val anim = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { anim.animateTo(1f, tween(900)) }
    val progress = anim.value
    Canvas(Modifier.fillMaxWidth().height(72.dp)) {
        val n = values.size
        val barW = 24.dp.toPx()
        val gap = (size.width - barW * n) / (n - 1)
        values.forEachIndexed { i, v ->
            val x = i * (barW + gap)
            val h = if (v == 0L) 3.dp.toPx() else (v / max) * size.height * progress
            val isToday = i == n - 1
            drawRoundRect(
                color = if (isToday) Q.Lime else if (v == 0L) Q.Line else Q.Muted.copy(alpha = 0.35f),
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(6.dp.toPx()),
            )
        }
    }
}
