package com.qriskuu.ui.screens

import com.qriskuu.util.t

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qriskuu.Graph
import com.qriskuu.data.PayStatus
import com.qriskuu.ui.components.AddButton
import com.qriskuu.ui.components.Chip
import com.qriskuu.ui.components.Divider
import com.qriskuu.ui.components.EmptyState
import com.qriskuu.ui.components.PaymentRow
import com.qriskuu.ui.components.QCard
import com.qriskuu.ui.components.ScreenHeader
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class Filter(private val idLabel: String, private val enLabel: String, val match: (PayStatus) -> Boolean) {
    ALL("Semua", "All", { true }),
    PAID("Lunas", "Paid", { it == PayStatus.PAID }),
    PENDING("Menunggu", "Pending", { it == PayStatus.PENDING }),
    REFUND("Refund", "Refunds", { it == PayStatus.REFUNDED || it == PayStatus.PARTIAL_REFUND }),
    CLOSED("Gagal", "Failed", { it == PayStatus.EXPIRED || it == PayStatus.CANCELED });

    val label: String get() = t(idLabel, enLabel)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(onOpen: (String) -> Unit, onCharge: () -> Unit, contentPadding: PaddingValues) {
    val scope = rememberCoroutineScope()
    val payments by Graph.repo.payments.collectAsState()
    var filter by remember { mutableStateOf(Filter.ALL) }
    var query by remember { mutableStateOf("") }
    var refreshing by remember { mutableStateOf(false) }

    suspend fun refresh() { refreshing = true; runCatching { Graph.repo.sync() }; refreshing = false }
    LaunchedEffect(Unit) { if (payments.isEmpty()) refresh() }

    val q = query.trim().lowercase()
    val digits = q.filter(Char::isDigit)
    val shown = payments.filter { p ->
        filter.match(p.status) && (q.isEmpty() || p.trxId.lowercase().contains(q) || (digits.isNotEmpty() && p.amount.toString().contains(digits)))
    }
    val groups = shown.groupBy { it.createdAt?.let(Fmt::day) }
    val hasMore by Graph.repo.hasMore.collectAsState()
    val loadingMore by Graph.repo.loadingMore.collectAsState()
    val todayCount = payments.count { it.createdAt?.let(Fmt::day) == LocalDate.now() }

    PullToRefreshBox(refreshing, { scope.launch { refresh() } }, Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().background(Q.Bg),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ScreenHeader(t("Transaksi", "Transactions"), t("${Fmt.dayHeader(LocalDate.now())} · $todayCount transaksi", "${Fmt.dayHeader(LocalDate.now())} · $todayCount transactions")) { AddButton(onCharge) }
            }
            item {
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(50.dp).clip(CircleShape).background(Q.Card).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Search, null, tint = Q.Faint, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Cari nominal atau ID transaksi", style = QType.body.copy(color = Q.Faint))
                        BasicTextField(query, { query = it }, singleLine = true, textStyle = QType.body, cursorBrush = SolidColor(Q.Text), modifier = Modifier.fillMaxWidth())
                    }
                    if (query.isNotEmpty()) Icon(Icons.Outlined.Close, t("Hapus", "Clear"), tint = Q.Muted, modifier = Modifier.size(20.dp).clickable { query = "" })
                }
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Filter.entries.forEach { f ->
                        val n = payments.count { f.match(it.status) }
                        Chip(if (f == filter) "${f.label} · $n" else "${f.label} $n", f == filter, { filter = f })
                    }
                }
            }
            if (shown.isEmpty() && !refreshing) item {
                QCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { EmptyState(t("Tidak ada transaksi", "No transactions"), t("Coba filter lain atau buat QRIS baru.", "Try another filter or create a new QRIS.")) }
            }
            groups.forEach { (day, list) ->
                item(key = "g-$day") {
                    QCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), padding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
                            Text(day?.let(Fmt::dayHeader) ?: t("Tanpa tanggal", "No date"), style = QType.bodyBold, modifier = Modifier.weight(1f))
                            val sum = list.filter { it.status == PayStatus.PAID }.sumOf { it.amount }
                            if (sum > 0) Text("+" + Fmt.rupiah(sum), style = QType.small.copy(color = Q.LimeText))
                        }
                        list.forEachIndexed { i, p -> PaymentRow(p, { onOpen(p.trxId) }, divider = i < list.lastIndex) }
                    }
                }
            }
            if (payments.isNotEmpty() && hasMore) item(key = "more") {
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Chip(
                        if (loadingMore) t("Memuat…", "Loading…") else t("Muat lebih banyak", "Load more"), false,
                        { if (!loadingMore) scope.launch { runCatching { Graph.repo.loadMore() } } },
                    )
                }
            }
        }
    }
}

@Composable
fun InboxScreen(onOpen: (String) -> Unit, contentPadding: PaddingValues) {
    val inbox by Graph.prefs.inbox.collectAsState()
    LazyColumn(
        Modifier.fillMaxSize().background(Q.Bg),
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val unread = inbox.count { !it.read }
            ScreenHeader(t("Notifikasi", "Notifications"), if (unread > 0) t("$unread belum dibaca", "$unread unread") else t("Semua sudah dibaca", "All caught up")) {
                if (unread > 0) Chip(t("Tandai dibaca", "Mark as read"), false, { Graph.prefs.editInbox { l -> l.map { it.copy(read = true) } } })
            }
        }
        if (inbox.isEmpty()) item {
            QCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                EmptyState(t("Belum ada notifikasi", "No notifications yet"), t("Pembayaran masuk, kedaluwarsa, dan refund akan muncul di sini.", "Incoming payments, expirations, and refunds will show up here."))
            }
        } else item {
            QCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                inbox.forEachIndexed { i, n ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .clickable {
                                Graph.prefs.editInbox { l -> l.map { if (it.id == n.id) it.copy(read = true) else it } }
                                n.trxId?.let(onOpen)
                            }
                            .padding(vertical = 14.dp),
                    ) {
                        val (bg, fg, icon) = when (n.kind) {
                            "paid" -> Triple(Q.LimeSoft, Q.LimeText, Icons.Outlined.CheckCircle)
                            "refunded" -> Triple(Q.SkySoft, Q.SkyText, Icons.AutoMirrored.Outlined.Undo)
                            "system" -> Triple(Q.RedSoft, Q.RedText, Icons.Outlined.ErrorOutline)
                            else -> Triple(Q.Card2, Q.Muted, Icons.Outlined.Schedule)
                        }
                        Box(Modifier.size(40.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(n.title, style = QType.bodyBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!n.read) Box(Modifier.padding(start = 6.dp).size(8.dp).clip(CircleShape).background(Q.Lime))
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(n.body, style = QType.small, maxLines = 2)
                            Spacer(Modifier.height(4.dp))
                            Text(Fmt.relative(n.at), style = QType.small.copy(color = Q.Faint))
                        }
                    }
                    if (i < inbox.lastIndex) Divider()
                }
            }
        }
    }
}
