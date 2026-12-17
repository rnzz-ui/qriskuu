package com.qriskuu.ui.screens

import com.qriskuu.util.t

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import com.qriskuu.Graph
import com.qriskuu.ui.components.BtnStyle
import com.qriskuu.ui.components.PillButton
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt
import kotlinx.coroutines.launch

private const val MIN_PAYOUT = 25_000L

/** Pesan error /withdraw dari server (Inggris) → bahasa pengguna. */
private fun friendly(msg: String?): String {
    val m = msg.orEmpty()
    return when {
        m.contains("not enough", true) -> t("Saldo belum cukup. Minimal penarikan Rp25.000.", "Balance is not enough. A payout needs at least Rp25,000.")
        m.contains("one payout per day", true) -> t("Penarikan hanya bisa 1x per hari. Coba lagi besok.", "You can only request one payout per day. Try again tomorrow.")
        m.contains("Connect your GoPay", true) -> t("Hubungkan akun GoPay Business dulu di qriskuu.com.", "Connect your GoPay Business account first at qriskuu.com.")
        m.contains("session expired", true) -> t("Sesi GoBiz kedaluwarsa. Buka saldo untuk menyegarkan, lalu coba lagi.", "GoBiz session expired. Open the balance to refresh it, then try again.")
        m.contains("only available with the GoBiz", true) -> t("Penarikan GoPay hanya tersedia untuk provider GoBiz.", "GoPay withdrawal is only available with the GoBiz provider.")
        m.contains("did not create a payout", true) -> t("GoBiz tidak membuat penarikan. Cek status akun GoBiz kamu lalu coba lagi.", "GoBiz did not create a payout. Check your GoBiz account and try again.")
        m.contains("Email not verified", true) -> t("Email akun belum terverifikasi.", "Account email is not verified yet.")
        m.isNotBlank() -> m
        else -> t("Penarikan gagal. Coba lagi.", "Withdrawal failed. Try again.")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WithdrawSheet(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val balance by Graph.repo.balance.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(true) }

    var history by remember { mutableStateOf<List<com.qriskuu.data.Payout>?>(null) }
    suspend fun loadHistory() { history = runCatching { Graph.api.payouts() }.getOrNull() ?: history ?: emptyList() }

    // GoBiz butuh "buka saldo" agar sesinya segar sebelum penarikan
    LaunchedEffect(Unit) { runCatching { Graph.repo.loadBalance(force = true) }; refreshing = false }
    LaunchedEffect(done) { loadHistory() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Q.Card, dragHandle = null) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp).navigationBarsPadding()) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 40.dp, height = 4.dp).clip(CircleShape).background(Q.Line))
            Spacer(Modifier.height(18.dp))

            when {
                done != null -> Result(Icons.Outlined.Check, Q.Lime, Q.Ink,
                    t("Penarikan diajukan", "Payout requested"),
                    t("Saldo GoPay sedang dikirim ke rekening bank terdaftar. ID: ", "Your GoPay balance is being sent to your registered bank account. ID: ") + done)

                error != null -> Result(Icons.Outlined.ErrorOutline, Q.RedSoft, Q.RedText, t("Belum bisa ditarik", "Can't withdraw yet"), error!!)

                else -> {
                    Text(t("Tarik saldo", "Withdraw balance"), style = QType.title)
                    Spacer(Modifier.height(4.dp))
                    Text(t("Seluruh saldo dikirim ke rekening bank yang terdaftar di GoPay Business.", "Your whole balance is sent to the bank account registered in GoPay Business."), style = QType.small)
                    Spacer(Modifier.height(16.dp))
                    // pilihan dompet: GoPay aktif, ShopeePay menyusul
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Channel("GoPay", t("Ke rekening bank", "To bank account"), selected = true, soon = false, modifier = Modifier.weight(1f))
                        Channel("ShopeePay", t("Segera hadir", "Coming soon"), selected = false, soon = true, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Q.Ink).padding(18.dp)) {
                        Text(t("Saldo GoPay", "GoPay balance"), style = QType.small.copy(color = Q.Faint))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when { balance != null -> Fmt.rupiah(balance!!); refreshing -> "…"; else -> "—" },
                            style = QType.hero.copy(color = Q.Lime), maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Info(Icons.Outlined.AccountBalance, t("Minimal Rp25.000 · maksimal 1x per hari", "Minimum Rp25,000 · once per day"))
                }
            }

            Spacer(Modifier.height(20.dp))
            if (done != null || error != null) {
                PillButton(t("Tutup", "Close"), onDismiss, Modifier.fillMaxWidth(), style = BtnStyle.Dark)
            } else {
                val tooLow = balance != null && balance!! < MIN_PAYOUT
                PillButton(
                    if (tooLow) t("Saldo belum cukup", "Balance too low") else t("Tarik sekarang", "Withdraw now"),
                    {
                        loading = true
                        scope.launch {
                            runCatching { Graph.repo.withdraw() }
                                .onSuccess { done = it ?: "-" }
                                .onFailure { error = friendly(it.message) }
                            loading = false
                        }
                    },
                    Modifier.fillMaxWidth(), icon = ImageVector.vectorResource(com.qriskuu.R.drawable.ic_withdraw), enabled = !tooLow && !loading, loading = loading,
                )
            }

            // riwayat penarikan
            Spacer(Modifier.height(22.dp))
            Text(t("Riwayat penarikan", "Payout history"), style = QType.small, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            val list = history
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Q.Bg).padding(horizontal = 14.dp, vertical = 4.dp)) {
                when {
                    list == null -> Text(t("Memuat…", "Loading…"), style = QType.small, modifier = Modifier.padding(vertical = 14.dp))
                    list.isEmpty() -> Text(t("Belum ada penarikan", "No payouts yet"), style = QType.small, modifier = Modifier.padding(vertical = 14.dp))
                    else -> list.take(6).forEachIndexed { i, p ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Q.Line))
                        PayoutRow(p)
                    }
                }
            }
        }
    }
}

@Composable
private fun Result(icon: ImageVector, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color, title: String, body: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = QType.title)
        Spacer(Modifier.height(6.dp))
        Text(body, style = QType.body.copy(color = Q.Muted), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun Info(icon: ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Q.Bg), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Q.Text, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = QType.body)
    }
}

@Composable
private fun Channel(name: String, sub: String, selected: Boolean, soon: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) Q.LimeSoft else Q.Bg)
            .then(if (selected) Modifier.border(1.5.dp, Q.LimeText, RoundedCornerShape(20.dp)) else Modifier)
            .alpha(if (soon) 0.55f else 1f)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = QType.bodyBold, modifier = Modifier.weight(1f))
            if (selected) Box(Modifier.size(18.dp).clip(CircleShape).background(Q.LimeText), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Check, null, tint = Q.White, modifier = Modifier.size(12.dp))
            }
        }
        Spacer(Modifier.height(2.dp))
        if (soon) Text(sub, style = QType.tag.copy(color = Q.AmberText),
            modifier = Modifier.clip(CircleShape).background(Q.AmberSoft).padding(horizontal = 8.dp, vertical = 2.dp))
        else Text(sub, style = QType.small.copy(color = Q.LimeText))
    }
}

@Composable
private fun PayoutRow(p: com.qriskuu.data.Payout) {
    val (label, bg, fg) = when {
        p.status.contains("success") || p.status.contains("complete") || p.status.contains("paid") || p.status.contains("done") || p.status.contains("settled") ->
            Triple(t("Berhasil", "Done"), Q.LimeSoft, Q.LimeText)
        p.status.contains("fail") || p.status.contains("reject") || p.status.contains("cancel") || p.status.contains("error") ->
            Triple(t("Gagal", "Failed"), Q.RedSoft, Q.RedText)
        else -> Triple(t("Diproses", "Processing"), Q.AmberSoft, Q.AmberText)
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Q.Card), contentAlignment = Alignment.Center) {
            Icon(ImageVector.vectorResource(com.qriskuu.R.drawable.ic_withdraw), null, tint = Q.Text, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(p.amount?.let { Fmt.rupiah(it) } ?: p.id, style = QType.bodyBold, maxLines = 1)
            Text(
                listOfNotNull(p.channel?.replaceFirstChar { it.uppercase() }, p.at?.let { Fmt.dayHeader(Fmt.day(it)) + " · " + Fmt.clock(it) }).joinToString(" · "),
                style = QType.small, maxLines = 1,
            )
        }
        Text(label, style = QType.tag.copy(color = fg), modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = 9.dp, vertical = 4.dp))
    }
}
