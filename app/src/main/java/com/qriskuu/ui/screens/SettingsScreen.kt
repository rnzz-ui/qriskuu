package com.qriskuu.ui.screens

import com.qriskuu.util.t

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qriskuu.BuildConfig
import com.qriskuu.Graph
import com.qriskuu.notify.CashierService
import com.qriskuu.notify.SyncWorker
import com.qriskuu.ui.components.Avatar
import com.qriskuu.ui.components.MerchantAvatar
import com.qriskuu.ui.components.Divider
import com.qriskuu.ui.components.QCard
import com.qriskuu.ui.components.ScreenHeader
import com.qriskuu.ui.components.Tag
import com.qriskuu.ui.components.Tone
import com.qriskuu.ui.components.qSwitchColors
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt
import kotlinx.coroutines.launch
import com.qriskuu.util.I18n
import com.qriskuu.ui.components.Segmented

@Composable
fun SettingsScreen(onDisconnected: () -> Unit, contentPadding: PaddingValues, onSetup: () -> Unit = {}) {
    val ctx = LocalContext.current
    val n by Graph.prefs.notif.collectAsState()
    val merchant by Graph.repo.merchant.collectAsState()
    var confirmOut by remember { mutableStateOf(false) }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun open(url: String) = ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    val name = merchant?.name ?: Graph.prefs.merchantName ?: "Merchant"

    Column(
        Modifier.fillMaxSize().background(Q.Bg).verticalScroll(rememberScrollState())
            .padding(bottom = contentPadding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(t("Pengaturan", "Settings"))

        // profil — kartu hitam
        QCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), color = Q.Ink, radius = 28.dp, padding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MerchantAvatar(name, merchant?.logoUrl, size = 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = QType.title.copy(color = Q.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(merchant?.username?.let { "@$it" }, merchant?.email).joinToString(" · ").ifEmpty { t("Terhubung via API key", "Connected via API key") }, style = QType.small.copy(color = Q.Faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val m = merchant
            if (m != null && (m.channels.isNotEmpty() || m.planName != null)) {
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    m.planName?.let { Tag(t("Paket $it", "$it plan"), Tone(Q.Lime, Q.Text)) }
                    m.channels.forEach { Tag(it, Tone(Q.Ink2, Q.Lime)) }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(Q.Ink2).clickable { open("https://qriskuu.com/signin") }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Buka dashboard qriskuu.com", style = QType.bodyBold.copy(color = Q.White), modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = Q.Lime, modifier = Modifier.size(18.dp))
            }
        }

        Group(t("Bahasa", "Language")) {
            val choice = I18n.choice
            Segmented(
                I18n.Lang.entries, choice,
                { when (it) { I18n.Lang.SYSTEM -> t("Ikuti HP", "System"); I18n.Lang.ID -> "Indonesia"; I18n.Lang.EN -> "English" } },
                { l ->
                    I18n.choice = l
                    Graph.prefs.lang = l.name
                    Graph.notifier.createChannels() // nama kategori notifikasi ikut bahasa
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch { com.qriskuu.widget.Widgets.refreshAll(ctx.applicationContext) }
                },
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
            )
        }

        Group(t("Notifikasi", "Notifications")) {
            ToggleRow(Icons.Outlined.NotificationsActive, t("Pembayaran masuk", "Incoming payments"), t("Bunyi + getar saat QRIS dibayar", "Sound + vibration when a QRIS is paid"), n.paid) { v -> Graph.prefs.updateNotif { it.copy(paid = v) } }
            Divider()
            ToggleRow(Icons.Outlined.NotificationsNone, t("Status lain", "Other statuses"), t("Kedaluwarsa, dibatalkan, refund", "Expired, canceled, refunds"), n.updates) { v -> Graph.prefs.updateNotif { it.copy(updates = v) } }
            Divider()
            ToggleRow(Icons.Outlined.GraphicEq, t("Mode kasir", "Cashier mode"), t("Pantau tiap 8 detik di latar depan", "Check every 8 seconds in the foreground"), n.cashierMode) { v ->
                if (v && Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                Graph.prefs.updateNotif { it.copy(cashierMode = v) }
                if (v) CashierService.start(ctx) else CashierService.stop(ctx)
            }
            Divider()
            ToggleRow(Icons.Outlined.RecordVoiceOver, t("Suara di mode kasir", "Voice announcements"), t("“Pembayaran diterima, 50 ribu rupiah”", "“Payment received, 50 thousand rupiah”"), n.voice) { v -> Graph.prefs.updateNotif { it.copy(voice = v) } }
            Divider()
            ToggleRow(Icons.AutoMirrored.Outlined.VolumeUp, t("Suara tetap terdengar", "Always audible voice"), t("Pakai volume alarm, tetap bunyi walau volume media nol", "Use alarm volume so it plays even when media volume is zero"), n.voiceLoud) { v -> Graph.prefs.updateNotif { it.copy(voiceLoud = v) } }
        }

        Group(t("Keamanan", "Security")) {
            val lockAvailable = remember { com.qriskuu.security.AppLock.available(ctx) }
            ToggleRow(
                Icons.Outlined.Fingerprint, t("Kunci aplikasi", "App lock"),
                if (lockAvailable) t("Sidik jari / PIN saat membuka aplikasi & sebelum refund", "Fingerprint / PIN when opening the app and before refunds") else t("Aktifkan kunci layar HP dulu", "Set up a phone screen lock first"),
                n.appLock && lockAvailable,
            ) { v ->
                val act = ctx as? androidx.fragment.app.FragmentActivity
                if (!lockAvailable || act == null) return@ToggleRow
                // minta verifikasi dulu agar pengguna yakin kuncinya bekerja (juga saat mematikan)
                com.qriskuu.security.AppLock.authenticate(act, if (v) t("Aktifkan kunci", "Turn on lock") else t("Matikan kunci", "Turn off lock")) {
                    Graph.prefs.updateNotif { it.copy(appLock = v) }
                }
            }
        }

        Group(t("Alat", "Tools")) {
            LinkRow(Icons.Outlined.Checklist, t("Siapkan HP kasir", "Set up cashier phone"), t("Cek izin notifikasi, baterai, dan pembaruan", "Check notification, battery, and update permissions")) { onSetup() }
            Divider()
            LinkRow(Icons.Outlined.Tune, t("Pengaturan notifikasi sistem", "System notification settings"), t("Nada, prioritas, layar kunci", "Sound, priority, lock screen"), external = true) {
                ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
            }
            Divider()
            LinkRow(Icons.Outlined.Wifi, t("Status layanan", "Service status"), "qriskuu.com/status", external = true) { open("https://qriskuu.com/status") }
        }

        Group(t("Akun", "Account")) {
            LinkRow(Icons.AutoMirrored.Outlined.Logout, t("Putuskan akun", "Disconnect account"), t("Hapus API key dari HP ini", "Remove the API key from this phone"), danger = true) { confirmOut = true }
        }

        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Schedule, null, tint = Q.Faint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                t("Sinkron terakhir", "Last sync") + " ${Graph.prefs.lastSync.takeIf { it > 0 }?.let(Fmt::relative) ?: t("belum", "never")} · v${BuildConfig.VERSION_NAME}",
                style = QType.small.copy(color = Q.Faint),
            )
        }
    }

    if (confirmOut) AlertDialog(
        onDismissRequest = { confirmOut = false },
        containerColor = Q.Card,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Putuskan akun?", style = QType.title) },
        text = { Text("API key, riwayat notifikasi, dan pengaturan di HP ini akan dihapus. Data di qriskuu.com tidak terpengaruh.", style = QType.body.copy(color = Q.Muted)) },
        confirmButton = {
            TextButton({
                confirmOut = false
                com.qriskuu.notify.Push.unregister(ctx)
                CashierService.stop(ctx); SyncWorker.cancel(ctx)
                Graph.notifier.cancelAll(); Graph.prefs.clearAll()
                onDisconnected()
            }) { Text("Putuskan", style = QType.bodyBold.copy(color = Q.RedText)) }
        },
        dismissButton = { TextButton({ confirmOut = false }) { Text("Batal", style = QType.bodyBold) } },
    )
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(title, style = QType.small, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        QCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp), content = content)
    }
}

@Composable
private fun RowIcon(icon: ImageVector, bg: Color = Q.Card2, tint: Color = Q.Text) {
    Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun ToggleRow(icon: ImageVector, title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onChange(!value) }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon, bg = if (value) Q.LimeSoft else Q.Card2, tint = if (value) Q.LimeText else Q.Text)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = QType.bodyBold)
            Text(sub, style = QType.small)
        }
        Switch(value, onChange, colors = qSwitchColors())
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, sub: String, external: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon, bg = if (danger) Q.RedSoft else Q.Card2, tint = if (danger) Q.RedText else Q.Text)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = QType.bodyBold.copy(color = if (danger) Q.RedText else Q.Text))
            Text(sub, style = QType.small)
        }
        if (external) Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = Q.Faint, modifier = Modifier.size(18.dp))
    }
}
