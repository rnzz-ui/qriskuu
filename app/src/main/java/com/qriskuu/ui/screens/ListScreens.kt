package com.qriskuu.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qriskuu.Graph
import com.qriskuu.data.PayStatus
import com.qriskuu.ui.components.EmptyState
import com.qriskuu.ui.components.Hairline
import com.qriskuu.ui.components.Label
import com.qriskuu.ui.components.PaymentRow
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt
import kotlinx.coroutines.launch

private enum class Filter(val label: String, val match: (PayStatus) -> Boolean) {
    ALL("Semua", { true }),
    PAID("Lunas", { it == PayStatus.PAID }),
    PENDING("Menunggu", { it == PayStatus.PENDING }),
    REFUND("Refund", { it == PayStatus.REFUNDED || it == PayStatus.PARTIAL_REFUND }),
    CLOSED("Gagal", { it == PayStatus.EXPIRED || it == PayStatus.CANCELED }),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(onOpen: (String) -> Unit, contentPadding: PaddingValues) {
    val scope = rememberCoroutineScope()
    val payments by Graph.repo.payments.collectAsState()
    var filter by remember { mutableStateOf(Filter.ALL) }
    var refreshing by remember { mutableStateOf(false) }

    suspend fun refresh() { refreshing = true; runCatching { Graph.repo.sync() }; refreshing = false }
    LaunchedEffect(Unit) { if (payments.isEmpty()) refresh() }

    val shown = payments.filter { filter.match(it.status) }
    val groups = shown.groupBy { it.createdAt?.let(Fmt::day) }

    PullToRefreshBox(refreshing, { scope.launch { refresh() } }, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().background(Q.Ink), contentPadding = contentPadding) {
            item {
                Text("Transaksi", style = QType.title, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 14.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Filter.entries.forEach { f ->
                        val on = f == filter
                        val n = payments.count { f.match(it.status) }
                        Text(
                            "${f.label} $n",
                            fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            color = if (on) Q.Ink else Q.Muted,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Q.Text else Q.Ink)
                                .border(1.dp, if (on) Q.Text else Q.Line, RoundedCornerShape(50))
                                .clickable { filter = f }.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            if (shown.isEmpty() && !refreshing) item { EmptyState("Kosong", "Tidak ada transaksi untuk filter ini.") }
            groups.forEach { (day, list) ->
                item(key = "h-$day") {
                    Row(Modifier.fillMaxWidth().background(Q.Ink).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)) {
                        Label(day?.let(Fmt::dayHeader) ?: "Tanpa tanggal", Modifier.weight(1f))
                        val sum = list.filter { it.status == PayStatus.PAID }.sumOf { it.amount }
                        if (sum > 0) Text("+" + Fmt.rupiah(sum), style = QType.label.copy(color = Q.Lime))
                    }
                    Hairline()
                }
                items(list, key = { it.trxId }) { p ->
                    PaymentRow(p) { onOpen(p.trxId) }
                    Hairline(Modifier.padding(start = 74.dp))
                }
            }
        }
    }
}

@Composable
fun InboxScreen(onOpen: (String) -> Unit, contentPadding: PaddingValues) {
    val inbox by Graph.prefs.inbox.collectAsState()
    LazyColumn(Modifier.fillMaxSize().background(Q.Ink), contentPadding = contentPadding) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Notifikasi", style = QType.title, modifier = Modifier.weight(1f))
                if (inbox.any { !it.read }) Text(
                    "Tandai dibaca", fontSize = 13.sp, color = Q.Text,
                    modifier = Modifier.clickable { Graph.prefs.editInbox { l -> l.map { it.copy(read = true) } } }.padding(6.dp),
                )
            }
            Hairline()
        }
        if (inbox.isEmpty()) item {
            EmptyState("Belum ada notifikasi", "Pembayaran masuk, kedaluwarsa, dan refund akan muncul di sini.")
        }
        items(inbox, key = { it.id }) { n ->
            Row(
                Modifier.fillMaxWidth()
                    .background(if (n.read) Q.Ink else Q.Raise)
                    .clickable {
                        Graph.prefs.editInbox { l -> l.map { if (it.id == n.id) it.copy(read = true) else it } }
                        n.trxId?.let(onOpen)
                    }
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                val c = when (n.kind) { "paid" -> Q.Lime; "refunded" -> Q.Sky; "system" -> Q.Red; else -> Q.Faint }
                Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(c))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(n.title, style = if (n.kind == "paid") QType.amountSm else QType.body.copy(fontWeight = FontWeight.Medium))
                    Spacer(Modifier.height(3.dp))
                    Text(n.body, style = QType.small, maxLines = 2)
                }
                Spacer(Modifier.width(12.dp))
                Text(Fmt.relative(n.at), style = QType.trx)
            }
            Hairline()
        }
    }
}
