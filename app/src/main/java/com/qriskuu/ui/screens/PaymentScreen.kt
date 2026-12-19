package com.qriskuu.ui.screens

import com.qriskuu.util.t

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Refresh
import android.graphics.BitmapFactory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qriskuu.Graph
import com.qriskuu.data.PayStatus
import com.qriskuu.data.Payment
import com.qriskuu.ui.components.BtnStyle
import com.qriskuu.ui.components.CircleButton
import com.qriskuu.ui.components.Divider
import com.qriskuu.ui.components.MethodAvatar
import com.qriskuu.ui.components.PillButton
import com.qriskuu.ui.components.QCard
import com.qriskuu.ui.components.StatusTag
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
    var copied by remember { mutableStateOf(false) }

    DisposableEffect(trxId) {
        Graph.repo.focusedTrx = trxId
        onDispose { if (Graph.repo.focusedTrx == trxId) Graph.repo.focusedTrx = null }
    }

    // polling live tiap 3 detik selama status masih menunggu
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
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val pendingUntil: Long? = p?.takeIf { it.status == PayStatus.PENDING }?.expiresAt
    LaunchedEffect(pendingUntil) {
        val until = pendingUntil ?: return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            if (now >= until + 2_000) { runCatching { Graph.repo.refreshOne(trxId) }; break }
            delay(1_000)
        }
    }
    LaunchedEffect(copied) { if (copied) { delay(1500); copied = false } }

    var customer by remember { mutableStateOf(false) }
    if (customer && p != null) CustomerDisplay(p, now) { customer = false }

    Box(Modifier.fillMaxSize().background(Q.Bg)) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleButton(Icons.AutoMirrored.Outlined.ArrowBack, onBack, contentDescription = t("Kembali", "Back"))
                Text("Detail pembayaran", style = QType.bodyBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                if (p?.status == PayStatus.PENDING) {
                    CircleButton(Icons.Outlined.Fullscreen, { customer = true }, contentDescription = t("Layar pelanggan", "Customer display"))
                    Spacer(Modifier.width(8.dp))
                }
                CircleButton(Icons.Outlined.Refresh, { scope.launch { runCatching { Graph.repo.refreshOne(trxId) } } }, contentDescription = t("Muat ulang", "Reload"))
            }
            Spacer(Modifier.height(16.dp))

            if (p == null) {
                Text(error ?: t("Memuat transaksi…", "Loading transaction…"), style = QType.small, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 60.dp))
                return@Column
            }

            // ringkasan
            QCard(Modifier.fillMaxWidth(), radius = 28.dp, padding = PaddingValues(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MethodAvatar(p.method?.label, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.method?.label?.let { "QRIS · $it" } ?: "QRIS", style = QType.bodyBold)
                        Text(p.trxId, style = QType.small, maxLines = 1,
                            modifier = Modifier.clickable { clip.setText(AnnotatedString(p.trxId)); copied = true })
                    }
                    StatusTag(p.status)
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(Fmt.rupiah(p.amount), style = QType.hero.copy(fontSize = 34.sp))
                        Text("Nominal tagihan", style = QType.small)
                    }
                    val exp = p.expiresAt
                    val (chipLabel, chipValue, warn) = when {
                        p.status == PayStatus.PENDING && exp != null -> {
                            val left = ((exp - now) / 1000).coerceAtLeast(0)
                            Triple<String?, String?, Boolean>(t("Berlaku", "Valid for"), "%d:%02d".format(left / 60, left % 60), left < 60)
                        }
                        p.status == PayStatus.PAID && p.paidFrom != null -> Triple<String?, String?, Boolean>(t("Dibayar via", "Paid via"), p.paidFrom, false)
                        p.paidAt != null -> Triple<String?, String?, Boolean>(t("Dibayar", "Paid"), Fmt.clock(p.paidAt!!), false)
                        p.createdAt != null -> Triple<String?, String?, Boolean>(t("Dibuat", "Created"), Fmt.clock(p.createdAt!!), false)
                        else -> Triple<String?, String?, Boolean>(null, null, false)
                    }
                    if (chipLabel != null && chipValue != null) {
                        Column(Modifier.clip(RoundedCornerShape(14.dp)).background(if (warn) Q.AmberSoft else Q.Card2).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(chipLabel, style = QType.small.copy(fontSize = 10.sp, color = if (warn) Q.AmberText else Q.Muted))
                            Text(chipValue, style = QType.bodyBold.copy(color = if (warn) Q.AmberText else Q.Text))
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Stepper(p.status)
            }

            Spacer(Modifier.height(12.dp))

            // QR atau hasil
            if (p.status == PayStatus.PENDING) {
                QCard(Modifier.fillMaxWidth(), color = Q.Ink, radius = 28.dp, padding = PaddingValues(16.dp)) {
                    val qr = p.qrString
                    val img = p.qrImage
                    // 1) string QRIS → render sendiri (paling tajam); 2) URL/base64 gambar → unduh; 3) tidak ada → info diagnosa
                    val bmp by produceState<ImageBitmap?>(null, qr, img) {
                        value = when {
                            qr != null -> runCatching { qrBitmap(qr) }.getOrNull()
                            img != null -> Graph.api.imageBytes(img)?.let { b ->
                                runCatching { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }.getOrNull()
                            }
                            else -> null
                        }
                    }
                    if (qr != null || img != null) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(Q.White).clickable { customer = true }.padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            bmp?.let { Image(it, "QRIS", Modifier.fillMaxSize()) }
                                ?: CircularProgressIndicator(Modifier.size(28.dp), color = Q.Ink, strokeWidth = 2.dp)
                        }
                    } else {
                        Column(Modifier.padding(6.dp)) {
                            Text("QR tidak ditemukan di respons API", style = QType.bodyBold.copy(color = Q.White))
                            Spacer(Modifier.height(4.dp))
                            Text("Bagikan link pembayaran, atau salin respons API untuk dicek.", style = QType.small.copy(color = Q.Faint))
                            Spacer(Modifier.height(12.dp))
                            PillButton(t("Salin respons API", "Copy API response"), { clip.setText(AnnotatedString(p.raw ?: "(kosong)")); copied = true },
                                Modifier.fillMaxWidth(), style = BtnStyle.Light, icon = Icons.Outlined.ContentCopy, height = 46.dp)
                        }
                    }
                    Row(Modifier.padding(top = 14.dp, start = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        WaitingRing()
                        Spacer(Modifier.width(10.dp))
                        Text("Menunggu pelanggan memindai…", style = QType.small.copy(color = Q.Faint))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            error?.let { Text(it, style = QType.small.copy(color = Q.RedText), modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) }

            p.payUrl?.let { url ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(t("Bagikan", "Share"), {
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, t("Bayar ${Fmt.rupiah(p.amount)} via QRIS: $url", "Pay ${Fmt.rupiah(p.amount)} via QRIS: $url"))
                        }, t("Bagikan link pembayaran", "Share payment link")))
                    }, Modifier.weight(1f), style = BtnStyle.Light, icon = Icons.Outlined.IosShare, height = 50.dp)
                    PillButton(if (copied) t("Tersalin", "Copied") else t("Salin link", "Copy link"), { clip.setText(AnnotatedString(url)); copied = true },
                        Modifier.weight(1f), style = BtnStyle.Light, icon = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy, height = 50.dp)
                }
                Spacer(Modifier.height(8.dp))
            }
            p.deeplink?.let { dl ->
                PillButton(t("Buka di ${p.method?.label ?: "aplikasi"}", "Open in ${p.method?.label ?: "app"}"), { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dl))) } },
                    Modifier.fillMaxWidth(), style = BtnStyle.Light, icon = Icons.AutoMirrored.Outlined.OpenInNew, height = 50.dp)
                Spacer(Modifier.height(8.dp))
            }
            when (p.status) {
                PayStatus.PENDING -> PillButton(t("Batalkan pembayaran", "Cancel payment"), { askCancel = true }, Modifier.fillMaxWidth(), style = BtnStyle.Danger, enabled = !busy, height = 50.dp)
                PayStatus.PAID, PayStatus.PARTIAL_REFUND -> {
                    PillButton(t("Kirim struk", "Send receipt"), { scope.launch { runCatching { com.qriskuu.util.Receipt.share(ctx, p) }.exceptionOrNull()?.let { error = t("Struk gagal dibuat", "Could not create receipt") } } },
                        Modifier.fillMaxWidth(), style = BtnStyle.Lime, icon = Icons.Outlined.IosShare)
                    Spacer(Modifier.height(8.dp))
                    PillButton(t("Refund ke pelanggan", "Refund customer"), { askRefund = true }, Modifier.fillMaxWidth(), style = BtnStyle.Dark, icon = Icons.AutoMirrored.Outlined.Undo, enabled = !busy)
                }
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
        containerColor = Q.Card,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Batalkan pembayaran ini?", style = QType.title) },
        text = { Text("QR akan berhenti berlaku dan pelanggan tidak bisa membayar lagi.", style = QType.body.copy(color = Q.Muted)) },
        confirmButton = {
            TextButton({
                askCancel = false; busy = true
                scope.launch { runCatching { Graph.repo.cancel(trxId) }.exceptionOrNull()?.let { error = it.message }; busy = false }
            }) { Text("Batalkan", style = QType.bodyBold.copy(color = Q.RedText)) }
        },
        dismissButton = { TextButton({ askCancel = false }) { Text("Kembali", style = QType.bodyBold) } },
    )

    if (askRefund && p != null) {
        val max = p.amount - (p.refundedAmount ?: 0)
        var input by remember { mutableStateOf(max.toString()) }
        val amt = input.filter(Char::isDigit).toLongOrNull() ?: 0
        AlertDialog(
            onDismissRequest = { askRefund = false },
            containerColor = Q.Card,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Refund ke pelanggan", style = QType.title) },
            text = {
                Column {
                    Text("Maksimal ${Fmt.rupiah(max)}. Ubah nominal untuk refund sebagian.", style = QType.body.copy(color = Q.Muted))
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Q.Card2).padding(16.dp)) {
                        Text("Rp", style = QType.bodyBold.copy(color = Q.Muted)); Spacer(Modifier.width(6.dp))
                        BasicTextField(
                            input, { input = it.filter(Char::isDigit).take(10) },
                            textStyle = QType.bodyBold, cursorBrush = SolidColor(Q.Text), singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = amt in 1..max, onClick = {
                    askRefund = false
                    val doRefund = {
                        busy = true
                        scope.launch {
                            runCatching { Graph.repo.refund(trxId, if (amt == max) null else amt) }.exceptionOrNull()?.let { error = it.message }
                            busy = false
                        }
                        Unit
                    }
                    val act = ctx as? androidx.fragment.app.FragmentActivity
                    if (com.qriskuu.security.AppLock.enabled() && act != null)
                        com.qriskuu.security.AppLock.authenticate(act, t("Konfirmasi refund", "Confirm refund"), t("Refund ${Fmt.rupiah(amt)}", "Refund ${Fmt.rupiah(amt)}")) { doRefund() }
                    else doRefund()
                }) { Text("Refund ${Fmt.rupiah(amt)}", style = QType.bodyBold) }
            },
            dismissButton = { TextButton({ askRefund = false }) { Text("Batal", style = QType.bodyBold.copy(color = Q.Muted)) } },
        )
    }
}

/** Progres ala "Lead → Contacted → Proposal → Won": Dibuat → Menunggu → Lunas (atau hasil akhir lain). */
@Composable
private fun Stepper(status: PayStatus) {
    val last = when (status) {
        PayStatus.EXPIRED -> t("Kedaluwarsa", "Expired"); PayStatus.CANCELED -> t("Batal", "Cancel")
        PayStatus.REFUNDED, PayStatus.PARTIAL_REFUND -> t("Refund", "Refund"); else -> t("Lunas", "Paid")
    }
    val steps = listOf(t("Dibuat", "Created"), t("Menunggu", "Pending"), last)
    val reached = when (status) { PayStatus.PENDING, PayStatus.UNKNOWN -> 1; else -> 2 }
    val failed = status == PayStatus.EXPIRED || status == PayStatus.CANCELED
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Q.Card2).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        steps.forEachIndexed { i, label ->
            val done = i < reached || (i == reached && status.isFinal)
            val current = i == reached && !status.isFinal
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(2.dp).background(if (i == 0) Q.Card2 else if (i <= reached) Q.Ink else Q.Line))
                    Box(
                        Modifier.size(26.dp).clip(CircleShape)
                            .background(when { failed && i == 2 -> Q.Faint; done -> Q.Ink; current -> Q.Lime; else -> Q.Card })
                            .then(if (!done && !current) Modifier.border(1.dp, Q.Line, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) Icon(Icons.Outlined.Check, null, tint = if (failed && i == 2) Q.White else Q.Lime, modifier = Modifier.size(14.dp))
                        else if (current) Box(Modifier.size(8.dp).clip(CircleShape).background(Q.Ink))
                    }
                    Box(Modifier.weight(1f).height(2.dp).background(if (i == steps.lastIndex) Q.Card2 else if (i < reached) Q.Ink else Q.Line))
                }
                Spacer(Modifier.height(6.dp))
                Text(label, style = QType.tag.copy(color = if (done || current) Q.Text else Q.Faint))
            }
        }
    }
}

@Composable
private fun WaitingRing() {
    val rot = remember { Animatable(0f) }
    LaunchedEffect(Unit) { while (true) { rot.animateTo(360f, tween(1100)); rot.snapTo(0f) } }
    Canvas(Modifier.size(16.dp)) {
        drawCircle(Q.Ink2, style = Stroke(2.dp.toPx()))
        drawArc(Q.Lime, rot.value, 90f, false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Momen "uang masuk": layar lime penuh, centang tergambar, nominal besar. Tap untuk tutup. */
@Composable
private fun PaidOverlay(amount: Long, method: String?, onDone: () -> Unit) {
    com.qriskuu.ui.theme.ForceLight()
    val check = remember { Animatable(0f) }
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) {
        launch { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
        check.animateTo(1f, tween(450, delayMillis = 120))
        delay(2600); onDone()
    }
    Column(
        Modifier.fillMaxSize().background(Q.Lime).clickable(onClick = onDone).navigationBarsPadding().padding(28.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(96.dp).scale(pop.value).clip(CircleShape).background(Q.Ink), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(44.dp)) {
                val a = Offset(size.width * 0.12f, size.height * 0.52f)
                val b = Offset(size.width * 0.40f, size.height * 0.80f)
                val c = Offset(size.width * 0.90f, size.height * 0.20f)
                val t = check.value
                val w = 5.dp.toPx()
                drawLine(Q.Lime, a, a + (b - a) * (t / 0.4f).coerceAtMost(1f), w, StrokeCap.Round)
                if (t > 0.4f) drawLine(Q.Lime, b, b + (c - b) * ((t - 0.4f) / 0.6f), w, StrokeCap.Round)
            }
        }
        Spacer(Modifier.height(28.dp))
        Text("Pembayaran diterima", style = QType.bodyBold)
        Spacer(Modifier.height(8.dp))
        Text(Fmt.rupiah(amount), style = QType.hero.copy(fontSize = 46.sp))
        method?.let { Spacer(Modifier.height(6.dp)); Text("via $it", style = QType.body.copy(color = Q.LimeText)) }
    }
}

/**
 * Layar pelanggan: QR satu layar penuh, kecerahan maksimal, layar tidak mati.
 * Untuk HP yang dihadapkan ke pembeli. Otomatis berubah jadi "Pembayaran diterima" saat lunas.
 */
@Composable
private fun CustomerDisplay(p: Payment, now: Long, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = androidx.compose.ui.platform.LocalView.current
        val ctx = LocalContext.current
        DisposableEffect(Unit) {
            val windows = listOfNotNull(
                (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window,
                (ctx as? android.app.Activity)?.window,
            )
            val before = windows.map { it.attributes.screenBrightness }
            windows.forEach { w ->
                w.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                w.attributes = w.attributes.apply { screenBrightness = 1f }
            }
            onDispose {
                windows.forEachIndexed { i, w ->
                    w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    w.attributes = w.attributes.apply { screenBrightness = before[i] }
                }
            }
        }
        val qr = p.qrString
        val img = p.qrImage
        val bmp by produceState<ImageBitmap?>(null, qr, img) {
            value = when {
                qr != null -> runCatching { qrBitmap(qr, 900) }.getOrNull()
                img != null -> Graph.api.imageBytes(img)?.let { b -> runCatching { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }.getOrNull() }
                else -> null
            }
        }
        val merchant = Graph.repo.merchant.collectAsState().value?.name ?: Graph.prefs.merchantName ?: "qriskuu"
        val paid = p.status == PayStatus.PAID
        val ink = Color(0xFF111112)
        Column(
            Modifier.fillMaxSize().background(if (paid) Color(0xFFD4F54A) else Color.White).clickable(onClick = onClose)
                .systemBarsPadding().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(merchant, style = QType.bodyBold.copy(color = ink), maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(Fmt.rupiah(p.amount), style = QType.hero.copy(color = ink, fontSize = 44.sp), maxLines = 1)
            Spacer(Modifier.height(24.dp))
            if (paid) {
                Box(Modifier.size(140.dp).clip(CircleShape).background(ink), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Check, null, tint = Color(0xFFD4F54A), modifier = Modifier.size(72.dp))
                }
                Spacer(Modifier.height(24.dp))
                Text(t("Pembayaran diterima", "Payment received"), style = QType.title.copy(color = ink, fontSize = 26.sp))
                Spacer(Modifier.height(6.dp))
                Text(t("Terima kasih!", "Thank you!"), style = QType.body.copy(color = ink))
            } else {
                Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                    bmp?.let { Image(it, "QRIS", Modifier.fillMaxSize()) }
                        ?: CircularProgressIndicator(Modifier.size(36.dp), color = ink, strokeWidth = 3.dp)
                }
                Spacer(Modifier.height(20.dp))
                Text(t("Scan pakai aplikasi e-wallet atau m-banking", "Scan with any e-wallet or banking app"), style = QType.body.copy(color = Color(0xFF6E6E73)), textAlign = TextAlign.Center)
                p.expiresAt?.let { exp ->
                    val left = ((exp - now) / 1000).coerceAtLeast(0)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        t("Berlaku ", "Valid for ") + "%d:%02d".format(left / 60, left % 60),
                        style = QType.tag.copy(color = ink),
                        modifier = Modifier.clip(CircleShape).background(Color(0xFFF4F4F1)).padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(t("Ketuk layar untuk menutup", "Tap to close"), style = QType.small.copy(color = Color(0xFFA3A3A8)))
        }
    }
}
