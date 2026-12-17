package com.qriskuu.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qriskuu.Graph
import com.qriskuu.data.PayMethod
import com.qriskuu.ui.components.IconChip
import com.qriskuu.ui.components.Label
import com.qriskuu.ui.components.PrimaryButton
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt
import kotlinx.coroutines.launch

private const val MAX = 1_000_000_000L

@Composable
fun ChargeScreen(onClose: () -> Unit, onCreated: (String) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var amount by remember { mutableLongStateOf(0L) }
    var method by remember { mutableStateOf(PayMethod.GOPAY) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var shake by remember { mutableStateOf(0) }

    fun press(k: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        error = null
        amount = when (k) {
            "⌫" -> amount / 10
            "000" -> (amount * 1000).takeIf { it <= MAX } ?: amount.also { shake++ }
            else -> (amount * 10 + k.toLong()).takeIf { it <= MAX } ?: amount.also { shake++ }
        }
    }

    Column(Modifier.fillMaxSize().background(Q.Ink).systemBarsPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconChip(Icons.Outlined.Close, onClose)
            Spacer(Modifier.weight(1f))
            // pemilih metode: dua segmen, bukan dropdown
            Row(Modifier.clip(RoundedCornerShape(50)).border(1.dp, Q.Line, RoundedCornerShape(50)).padding(4.dp)) {
                PayMethod.entries.forEach { m ->
                    val on = m == method
                    Text(
                        m.label,
                        color = if (on) Q.Ink else Q.Muted,
                        fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Q.Text else Q.Ink)
                            .clickable { method = m }.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))
        Label("Nominal", Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(10.dp))
        AnimatedContent(
            targetState = amount,
            transitionSpec = {
                val up = targetState > initialState
                (slideInVertically(tween(160)) { if (up) it / 3 else -it / 3 } + fadeIn(tween(160)))
                    .togetherWith(slideOutVertically(tween(120)) { if (up) -it / 3 else it / 3 } + fadeOut(tween(120)))
            },
            modifier = Modifier.fillMaxWidth(),
            label = "amount",
        ) { a ->
            Text(
                Fmt.rupiah(a),
                style = QType.hero.copy(
                    fontSize = when { a >= 100_000_000 -> 36.sp; a >= 1_000_000 -> 44.sp; else -> 52.sp },
                    color = if (a == 0L) Q.Faint else Q.Text,
                ),
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            listOf(10_000L, 25_000L, 50_000L, 100_000L).forEach { q ->
                Text(
                    "+" + (q / 1000) + "rb", style = QType.amountSm.copy(fontSize = 13.sp, color = Q.Muted),
                    modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Q.Line, RoundedCornerShape(50))
                        .clickable { amount = (amount + q).coerceAtMost(MAX); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = Q.Red, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.weight(1f))

        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "000", "0", "⌫")
        keys.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { k ->
                    Box(
                        Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(16.dp)).clickable { press(k) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (k == "⌫") Icon(Icons.AutoMirrored.Outlined.Backspace, "Hapus", tint = Q.Muted)
                        else Text(k, style = QType.amount.copy(fontSize = 26.sp))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (amount == 0L) "Masukkan nominal" else "Buat QRIS ${Fmt.rupiah(amount)}",
            enabled = amount > 0,
            loading = loading,
            icon = Icons.Outlined.QrCode2,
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
        )
        Spacer(Modifier.height(16.dp))
    }
}
