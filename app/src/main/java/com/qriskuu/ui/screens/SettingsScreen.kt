package com.qriskuu.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qriskuu.BuildConfig
import com.qriskuu.Graph
import com.qriskuu.data.PayMethod
import com.qriskuu.data.PayStatus
import com.qriskuu.data.Payment
import com.qriskuu.data.PaymentEvent
import com.qriskuu.notify.CashierService
import com.qriskuu.notify.SyncWorker
import com.qriskuu.ui.components.Hairline
import com.qriskuu.ui.components.Label
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt

@Composable
fun SettingsScreen(onDisconnected: () -> Unit, contentPadding: PaddingValues) {
    val ctx = LocalContext.current
    val n by Graph.prefs.notif.collectAsState()
    val merchant by Graph.repo.merchant.collectAsState()
    var confirmOut by remember { mutableStateOf(false) }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column(Modifier.fillMaxSize().background(Q.Ink).verticalScroll(rememberScrollState()).padding(contentPadding)) {
        Text("Pengaturan", style = QType.title, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 20.dp))

        Section("Akun")
        Item(merchant?.name ?: Graph.prefs.merchantName ?: "Merchant", merchant?.email ?: "Terhubung via API key")
        if (merchant?.channels?.isNotEmpty() == true) Item("Channel aktif", merchant!!.channels.joinToString(" · "))
        Item("Dashboard qriskuu.com", "Payment link, webhook, laporan", trailingLink = true) {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://qriskuu.com/signin")))
        }

        Section("Notifikasi")
        Toggle("Pembayaran masuk", "Bunyi + getar saat QRIS dibayar", n.paid) { v -> Graph.prefs.updateNotif { it.copy(paid = v) } }
        Toggle("Status lain", "Kedaluwarsa, dibatalkan, refund", n.updates) { v -> Graph.prefs.updateNotif { it.copy(updates = v) } }
        Toggle("Suara di mode kasir", "“Pembayaran diterima, 50 ribu rupiah”", n.voice) { v -> Graph.prefs.updateNotif { it.copy(voice = v) } }
        Toggle("Mode kasir", "Pantau tiap 8 detik di latar depan", n.cashierMode) { v ->
            if (v && Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            Graph.prefs.updateNotif { it.copy(cashierMode = v) }
            if (v) CashierService.start(ctx) else CashierService.stop(ctx)
        }
        Item("Kirim notifikasi uji", "Cek bunyi & tampilan di HP ini") {
            if (Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            val demo = Payment("TEST-${System.currentTimeMillis() % 100000}", 50_000, PayMethod.GOPAY, PayStatus.PAID, null, null, null, System.currentTimeMillis(), System.currentTimeMillis(), null)
            Graph.notifier.onEvent(PaymentEvent(demo, PayStatus.PENDING, PayStatus.PAID))
        }
        Item("Pengaturan notifikasi sistem", "Nada, prioritas, tampil di layar kunci", trailingLink = true) {
            ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        }
        Text(
            "Tanpa mode kasir, aplikasi memeriksa transaksi tiap ±15 menit (batas Android). " +
                "Sinkron terakhir: ${Graph.prefs.lastSync.takeIf { it > 0 }?.let(Fmt::relative) ?: "belum"}.",
            style = QType.small, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )

        Section("Lainnya")
        Item("Status layanan", "qriskuu.com/status", trailingLink = true) {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://qriskuu.com/status")))
        }
        Item("Putuskan akun", "Hapus API key dari HP ini", danger = true) { confirmOut = true }
        Text("qriskuu android ${BuildConfig.VERSION_NAME}", style = QType.trx, modifier = Modifier.padding(20.dp))
    }

    if (confirmOut) AlertDialog(
        onDismissRequest = { confirmOut = false },
        containerColor = Q.Raise2,
        title = { Text("Putuskan akun?", style = QType.body.copy(fontWeight = FontWeight.SemiBold)) },
        text = { Text("API key, riwayat notifikasi, dan pengaturan di HP ini akan dihapus. Data di qriskuu.com tidak terpengaruh.", style = QType.small) },
        confirmButton = {
            TextButton({
                confirmOut = false
                CashierService.stop(ctx); SyncWorker.cancel(ctx)
                Graph.notifier.cancelAll(); Graph.prefs.clearAll()
                onDisconnected()
            }) { Text("Putuskan", color = Q.Red) }
        },
        dismissButton = { TextButton({ confirmOut = false }) { Text("Batal", color = Q.Text) } },
    )
}

@Composable
private fun Section(t: String) {
    Label(t, Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp))
    Hairline()
}

@Composable
private fun Item(title: String, sub: String, trailingLink: Boolean = false, danger: Boolean = false, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = QType.body.copy(color = if (danger) Q.Red else Q.Text, fontWeight = FontWeight.Medium))
            Spacer(Modifier.height(2.dp))
            Text(sub, style = QType.small)
        }
        if (trailingLink) { Spacer(Modifier.width(12.dp)); Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = Q.Faint) }
    }
    Hairline(Modifier.padding(start = 20.dp))
}

@Composable
private fun Toggle(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = QType.body.copy(fontWeight = FontWeight.Medium))
            Spacer(Modifier.height(2.dp))
            Text(sub, style = QType.small)
        }
        Switch(
            value, onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Q.LimeInk, checkedTrackColor = Q.Lime,
                uncheckedThumbColor = Q.Muted, uncheckedTrackColor = Q.Raise2, uncheckedBorderColor = Q.Line,
            ),
        )
    }
    Hairline(Modifier.padding(start = 20.dp))
}
