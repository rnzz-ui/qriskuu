package com.qriskuu.ui.screens

import com.qriskuu.util.t

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qriskuu.Graph
import com.qriskuu.data.PayMethod
import com.qriskuu.data.PayStatus
import com.qriskuu.ui.components.BtnStyle
import com.qriskuu.ui.components.CircleButton
import com.qriskuu.ui.components.PillButton
import com.qriskuu.ui.components.QCard
import com.qriskuu.ui.components.Segmented
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt
import kotlinx.coroutines.launch

private const val MAX = 1_000_000_000L

@Composable
fun ChargeScreen(onClose: () -> Unit, onCreated: (String) -> Unit, onOpen: (String) -> Unit = onCreated, initialAmount: Long = 0L) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var amount by remember { mutableLongStateOf(initialAmount.coerceIn(0L, MAX)) }
    var method by remember { mutableStateOf(PayMethod.GOPAY) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val payments by Graph.repo.payments.collectAsState()
    val merchant by Graph.repo.merchant.collectAsState()
    val active = payments.filter { it.status == PayStatus.PENDING && (it.expiresAt == null || it.expiresAt > System.currentTimeMillis()) }
    val limit = merchant?.maxActive
    val blocked = limit != null && active.size >= limit

    fun tick() = haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    fun press(k: String) {
        tick(); error = null
        amount = when (k) {
            "⌫" -> amount / 10
            "000" -> (amount * 1000).takeIf { it <= MAX } ?: amount
            else -> (amount * 10 + k.toLong()).takeIf { it <= MAX } ?: amount
        }
    }

    Column(Modifier.fillMaxSize().background(Q.Bg).navigationBarsPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleButton(Icons.Outlined.Close, onClose, contentDescription = t("Tutup", "Close"))
            Text("Terima pembayaran", style = QType.bodyBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Spacer(Modifier.size(44.dp))
        }
        if (blocked) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Q.AmberSoft).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Masih ada ${active.size} QRIS aktif", style = QType.bodyBold.copy(color = Q.AmberText))
                    Text("Paketmu maksimal $limit transaksi aktif. Selesaikan atau batalkan dulu.", style = QType.small.copy(color = Q.AmberText))
                }
                Text("Lihat", style = QType.tag.copy(color = Q.White),
                    modifier = Modifier.clip(CircleShape).background(Q.Ink).clickable { onOpen(active.first().trxId) }.padding(horizontal = 14.dp, vertical = 9.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Segmented(PayMethod.entries, method, { it.label }, { method = it; tick() }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))

        QCard(Modifier.fillMaxWidth().weight(1f), radius = 28.dp, padding = PaddingValues(20.dp)) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Nominal", style = QType.small)
                Spacer(Modifier.height(8.dp))
                AnimatedContent(
                    targetState = amount,
                    transitionSpec = {
                        val up = targetState > initialState
                        (slideInVertically(tween(160)) { if (up) it / 3 else -it / 3 } + fadeIn(tween(160)))
                            .togetherWith(slideOutVertically(tween(120)) { if (up) -it / 3 else it / 3 } + fadeOut(tween(120)))
                    },
                    label = "amount",
                ) { a ->
                    Text(
                        Fmt.rupiah(a),
                        style = QType.hero.copy(
                            fontSize = when { a >= 100_000_000 -> 34.sp; a >= 1_000_000 -> 40.sp; else -> 48.sp },
                            color = if (a == 0L) Q.Faint else Q.Text,
                        ),
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10_000L, 25_000L, 50_000L, 100_000L).forEach { q ->
                        Text(
                            "+${q / 1000}rb", style = QType.tag.copy(fontSize = 12.sp),
                            modifier = Modifier.clip(CircleShape).background(Q.Card2)
                                .clickable { amount = (amount + q).coerceAtMost(MAX); tick() }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                error?.let { Spacer(Modifier.height(10.dp)); Text(it, style = QType.small.copy(color = Q.RedText), textAlign = TextAlign.Center) }
            }
        }

        Spacer(Modifier.height(12.dp))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "000", "0", "⌫")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        Box(
                            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(18.dp))
                                .background(if (k == "⌫") Q.Card2 else Q.Card).clickable { press(k) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (k == "⌫") Icon(Icons.AutoMirrored.Outlined.Backspace, t("Hapus", "Delete"), tint = Q.Text, modifier = Modifier.size(22.dp))
                            else Text(k, style = QType.number)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        PillButton(
            text = if (amount == 0L) t("Masukkan nominal", "Enter amount") else t("Buat QRIS · ${Fmt.rupiah(amount)}", "Create QRIS · ${Fmt.rupiah(amount)}"),
            onClick = {
                loading = true; error = null
                scope.launch {
                    try {
                        val p = Graph.repo.create(amount, method, deeplink = false)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCreated(p.trxId)
                    } catch (e: Exception) {
                        error = e.message
                    } finally { loading = false }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            style = BtnStyle.Lime, enabled = amount > 0, loading = loading, icon = Icons.Outlined.QrCode2,
        )
        Spacer(Modifier.height(12.dp))
    }
}
