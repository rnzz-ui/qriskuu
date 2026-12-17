package com.qriskuu.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qriskuu.Graph
import com.qriskuu.data.PayStatus
import com.qriskuu.data.Payment
import com.qriskuu.ui.components.GhostButton
import com.qriskuu.ui.components.Hairline
import com.qriskuu.ui.components.IconChip
import com.qriskuu.ui.components.Label
import com.qriskuu.ui.components.StatusPill
import com.qriskuu.ui.components.TearLine
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt
import com.qriskuu.util.qrBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PaymentScreen(trxId: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val all by Graph.repo.payments.collectAsState()
    val p: Payment? = all.firstOrNull { it.trxId == trxId }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var celebrate by remember { mutableStateOf(false) }
    var askCancel by remember { mutableStateOf(false) }
    var askRefund by remember { mutableStateOf(false) }

    // tahan notifikasi sistem untuk transaksi ini selama layar terbuka
    DisposableEffect(trxId) {
        Graph.repo.focusedTrx = trxId
        onDispose { if (Graph.repo.focusedTrx == trxId) Graph.repo.focusedTrx = null }
    }

    // polling live: 3 detik saat menunggu, berhenti saat status final
    LaunchedEffect(trxId) {
        var last = p?.status
        while (true) {
            val r = runCatching { Graph.repo.refreshOne(trxId) }
            r.exceptionOrNull()?.let { error = it.message }
            r.getOrNull()?.let { np ->
                error = null
                if (last == PayStatus.PENDING && np.status == PayStatus.PAID) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    celebrate = true
                }
                last = np.status
            }
            if (last != null && last != PayStatus.PENDING) break
            delay(3_000)
        }
    }

    Box(Modifier.fillMaxSize().background(Q.Ink)) {
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconChip(Icons.AutoMirrored.Outlined.ArrowBack, onBack)
                Spacer(Modifier.weight(1f))
                p?.let { StatusPill(it.status, live = true) }
                Spacer(Modifier.width(8.dp))
                IconChip(Icons.Outlined.Refresh, { scope.launch { runCatching { Graph.repo.refreshOne(trxId) } } })
            }

            if (p == null) {
                Spacer(Modifier.height(80.dp))
                Text(error ?: "Memuat transaksi…", style = QType.small, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                return@Column
            }

            Spacer(Modifier.height(24.dp))
            // "Struk": kartu putih berisi QR — kontras maksimal agar mudah dipindai di bawah lampu toko
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Q.Raise).border(1.dp, Q.Line, RoundedCornerShape(24.dp)),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Label(p.method?.label?.let { "QRIS · $it" } ?: "QRIS")
                    Spacer(Modifier.height(6.dp))
                    Text(Fmt.rupiah(p.amount), style = QType.amount.copy(fontSize = 34.sp))
                }
                TearLine()
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    val qr = p.qrString
                    if (p.status == PayStatus.PENDING && qr != null) {
                        val bmp = remember(qr) { runCatching { qrBitmap(qr) }.getOrNull() }
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.White).padding(14.dp)) {
                            bmp?.let { Image(it, "QRIS", Modifier.fillMaxSize()) }
                        }
                    } else {
                        Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                when (p.status) {
                                    PayStatus.PAID -> "Pembayaran diterima"
                                    PayStatus.PENDING -> "QR tidak tersedia — bagikan link pembayaran"
                                    else -> p.status.label
                                },
                                style = QType.body.copy(color = if (p.status == PayStatus.PAID) Q.Lime else Q.Muted),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                if (p.status == PayStatus.PENDING) {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        WaitingRing()
                        Spacer(Modifier.width(10.dp))
                        Text("Menunggu pelanggan memindai…", style = QType.small)
                    }
                }
                Hairline()
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Meta("ID transaksi", p.trxId, mono = true) { clip.setText(AnnotatedString(p.trxId)) }
                    p.createdAt?.let { Meta("Dibuat", Fmt.full(it)) }
                    p.paidAt?.let { Meta("Dibayar", Fmt.full(it)) }
                    p.refundedAmount?.takeIf { it > 0 }?.let { Meta("Direfund", Fmt.rupiah(it)) }
                }
            }

            error?.let { Spacer(Modifier.height(10.dp)); Text(it, color = Q.Red, fontSize = 13.sp) }
            Spacer(Modifier.height(16.dp))

            // Aksi kontekstual
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                p.payUrl?.let { url ->
                    GhostButton("Bagikan", {
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Bayar ${Fmt.rupiah(p.amount)} via QRIS: $url")
                        }, "Bagikan link pembayaran"))
                    }, Modifier.weight(1f), icon = Icons.Outlined.IosShare)
                    GhostButton("Salin link", { clip.setText(AnnotatedString(url)) }, Modifier.weight(1f), icon = Icons.Outlined.ContentCopy)
                }
            }
            p.deeplink?.let { dl ->
                Spacer(Modifier.height(10.dp))
                GhostButton("Buka di ${p.method?.label ?: "aplikasi"}", {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dl))) }
                }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Outlined.OpenInNew)
            }
            Spacer(Modifier.height(10.dp))
            when (p.status) {
                PayStatus.PENDING -> GhostButton("Batalkan pembayaran", { askCancel = true }, Modifier.fillMaxWidth(), color = Q.Red, enabled = !busy)
                PayStatus.PAID, PayStatus.PARTIAL_REFUND -> GhostButton("Refund", { askRefund = true }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Outlined.Undo, enabled = !busy)
                else -> {}
            }
            Spacer(Modifier.height(32.dp))
        }

        AnimatedVisibility(celebrate, enter = fadeIn(tween(200)), exit = fadeOut(tween(300))) {
            PaidOverlay(p?.amount ?: 0, p?.method?.label) { celebrate = false }
        }
    }

    if (askCancel) AlertDialog(
        onDismissRequest = { askCancel = false },
        containerColor = Q.Raise2,
        title = { Text("Batalkan pembayaran ini?", style = QType.body.copy(fontWeight = FontWeight.SemiBold)) },
        text = { Text("QR akan berhenti berlaku. Pelanggan yang sudah memindai tidak bisa membayar lagi.", style = QType.small) },
        confirmButton = {
            TextButton({
                askCancel = false; busy = true
                scope.launch { runCatching { Graph.repo.cancel(trxId) }.exceptionOrNull()?.let { error = it.message }; busy = false }
            }) { Text("Batalkan", color = Q.Red) }
        },
        dismissButton = { TextButton({ askCancel = false }) { Text("Kembali", color = Q.Text) } },
    )

    if (askRefund && p != null) {
        val max = p.amount - (p.refundedAmount ?: 0)
        var input by remember { mutableStateOf(max.toString()) }
        val amt = input.filter(Char::isDigit).toLongOrNull() ?: 0
        AlertDialog(
            onDismissRequest = { askRefund = false },
            containerColor = Q.Raise2,
            title = { Text("Refund ke pelanggan", style = QType.body.copy(fontWeight = FontWeight.SemiBold)) },
            text = {
                Column {
                    Text("Maksimal ${Fmt.rupiah(max)}. Kosongkan sebagian untuk refund parsial.", style = QType.small)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth().border(1.dp, Q.Line, RoundedCornerShape(12.dp)).padding(14.dp)) {
                        Text("Rp", style = QType.amountSm.copy(color = Q.Muted)); Spacer(Modifier.width(6.dp))
                        BasicTextField(
                            input, { input = it.filter(Char::isDigit).take(10) },
                            textStyle = QType.amountSm, cursorBrush = SolidColor(Q.Lime), singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = amt in 1..max, onClick = {
                    askRefund = false; busy = true
                    scope.launch {
                        runCatching { Graph.repo.refund(trxId, if (amt == max) null else amt) }
                            .exceptionOrNull()?.let { error = it.message }
                        busy = false
                    }
                }) { Text("Refund ${Fmt.rupiah(amt)}", color = Q.Lime) }
            },
            dismissButton = { TextButton({ askRefund = false }) { Text("Batal", color = Q.Text) } },
        )
    }
}

@Composable
private fun Meta(k: String, v: String, mono: Boolean = false, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Text(k, style = QType.small, modifier = Modifier.weight(1f))
        Text(v, style = if (mono) QType.trx.copy(color = Q.Text) else QType.small.copy(color = Q.Text), maxLines = 1)
    }
}

@Composable
private fun WaitingRing() {
    val rot = remember { Animatable(0f) }
    LaunchedEffect(Unit) { while (true) { rot.animateTo(360f, tween(1100)); rot.snapTo(0f) } }
    Canvas(Modifier.size(16.dp)) {
        drawCircle(Q.Line, style = Stroke(2.dp.toPx()))
        drawArc(Q.Amber, rot.value, 90f, false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Momen "uang masuk": layar lime penuh, centang tergambar, nominal besar. Tap untuk tutup. */
@Composable
private fun PaidOverlay(amount: Long, method: String?, onDone: () -> Unit) {
    val check = remember { Animatable(0f) }
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) {
        launch { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
        check.animateTo(1f, tween(450, delayMillis = 120))
        delay(2600); onDone()
    }
    Column(
        Modifier.fillMaxSize().background(Q.Lime).clickable(onClick = onDone).systemBarsPadding().padding(28.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(96.dp).scale(pop.value).clip(CircleShape).background(Q.LimeInk), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(44.dp)) {
                val a = Offset(size.width * 0.12f, size.height * 0.52f)
                val b = Offset(size.width * 0.40f, size.height * 0.80f)
                val c = Offset(size.width * 0.90f, size.height * 0.20f)
                val t = check.value
                val s = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
                val first = (t / 0.4f).coerceAtMost(1f)
                drawLine(Q.Lime, a, a + (b - a) * first, s.width, StrokeCap.Round)
                if (t > 0.4f) drawLine(Q.Lime, b, b + (c - b) * ((t - 0.4f) / 0.6f), s.width, StrokeCap.Round)
            }
        }
        Spacer(Modifier.height(28.dp))
        Text("DITERIMA", style = QType.label.copy(color = Q.LimeInk, fontSize = 13.sp, letterSpacing = 3.sp))
        Spacer(Modifier.height(10.dp))
        Text(Fmt.rupiah(amount), style = QType.hero.copy(color = Q.LimeInk, fontSize = 48.sp))
        method?.let { Spacer(Modifier.height(8.dp)); Text("via $it", color = Q.LimeInk.copy(alpha = 0.7f), fontSize = 15.sp) }
    }
}
