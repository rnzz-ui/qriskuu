package com.qriskuu.ui.screens

import com.qriskuu.util.t

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.qriskuu.Graph
import com.qriskuu.ui.components.BtnStyle
import com.qriskuu.ui.components.CircleButton
import com.qriskuu.ui.components.PillButton
import com.qriskuu.ui.components.QCard
import com.qriskuu.ui.components.Tag
import com.qriskuu.ui.components.Tone
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.DeviceSetup

private enum class Need { Ready, Required, Recommended, Manual }

private data class Step(
    val icon: ImageVector,
    val title: String,
    val why: String,
    val need: Need,
    val action: String?,
    val onAction: () -> Unit,
    val note: String? = null,
)

/**
 * t("Siapkan HP kasir", "Set up cashier phone"): satu checklist berisi semua izin & pengaturan yang membuat notifikasi
 * uang masuk selalu sampai. Status diperiksa ulang setiap kali kembali dari pengaturan sistem.
 */
@Composable
fun SetupScreen(firstRun: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }

    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Graph.prefs.notifDeniedOnce = true
        tick++
    }

    val steps = remember(tick) {
        buildList {
            val allowed = DeviceSetup.notificationsAllowed(ctx)
            val channelOn = DeviceSetup.paidChannelOn(ctx)
            add(
                Step(
                    Icons.Outlined.NotificationsActive, t("Notifikasi pembayaran", "Payment notifications"),
                    when {
                        !allowed -> t("Supaya HP bunyi saat uang masuk.", "So the phone rings when money comes in.")
                        !channelOn -> t("Kategori \"Pembayaran masuk\" sedang dimatikan.", "The \"Incoming payments\" category is turned off.")
                        else -> t("Uang masuk akan berbunyi dan tampil di layar kunci.", "Incoming money will ring and show on the lock screen.")
                    },
                    if (allowed && channelOn) Need.Ready else Need.Required,
                    when { !allowed -> t("Izinkan", "Allow"); !channelOn -> t("Nyalakan", "Turn on"); else -> null },
                    {
                        when {
                            !allowed && Build.VERSION.SDK_INT >= 33 && !Graph.prefs.notifDeniedOnce ->
                                askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                            !allowed -> DeviceSetup.openAppNotificationSettings(ctx)
                            else -> DeviceSetup.openPaidChannelSettings(ctx)
                        }
                    },
                ),
            )
            val battery = DeviceSetup.batteryUnrestricted(ctx)
            add(
                Step(
                    Icons.Outlined.BatteryChargingFull, t("Tanpa batasan baterai", "No battery restrictions"),
                    t("Supaya push dan mode kasir tidak dihentikan HP saat layar mati.", "So push and cashier mode are not stopped when the screen is off."),
                    if (battery) Need.Ready else Need.Required,
                    if (battery) null else t("Izinkan", "Allow"),
                    { DeviceSetup.requestBatteryUnrestricted(ctx) },
                ),
            )
            val install = DeviceSetup.canInstallUpdates(ctx)
            add(
                Step(
                    Icons.Outlined.SystemUpdate, t("Pasang pembaruan", "Install updates"),
                    t("Supaya versi baru bisa dipasang langsung dari aplikasi.", "So new versions can be installed right from the app."),
                    if (install) Need.Ready else Need.Recommended,
                    if (install) null else t("Izinkan", "Allow"),
                    { DeviceSetup.openInstallPermission(ctx) },
                ),
            )
            val lock = DeviceSetup.screenLockAvailable(ctx)
            add(
                Step(
                    Icons.Outlined.Fingerprint, t("Kunci layar HP", "Phone screen lock"),
                    if (lock) t("Bisa dipakai untuk Kunci aplikasi di Pengaturan › Keamanan.", "Can be used for App lock in Settings › Security.")
                    else t("Dibutuhkan bila ingin mengunci qriskuu dengan sidik jari / PIN.", "Needed to lock qriskuu with fingerprint / PIN."),
                    if (lock) Need.Ready else Need.Recommended,
                    if (lock) null else t("Atur", "Set up"),
                    { DeviceSetup.openSecuritySettings(ctx) },
                ),
            )
        }
    }
    val doneCount = steps.count { it.need == Need.Ready }

    Column(Modifier.fillMaxSize().background(Q.Bg)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!firstRun) CircleButton(Icons.AutoMirrored.Outlined.ArrowBack, onDone, contentDescription = t("Kembali", "Back")) else Spacer(Modifier.size(44.dp))
            Spacer(Modifier.weight(1f))
            if (firstRun) Text(
                t("Lewati", "Skip"), style = QType.bodyBold.copy(color = Q.Muted),
                modifier = Modifier.clip(CircleShape).clickable(onClick = onDone).padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QCard(Modifier.fillMaxWidth(), color = Q.Ink, radius = 28.dp, padding = PaddingValues(20.dp)) {
                Text("Siapkan HP kasir", style = QType.display.copy(color = Q.White))
                Spacer(Modifier.height(6.dp))
                Text("Pastikan setiap uang masuk langsung berbunyi, walau aplikasi ditutup.", style = QType.body.copy(color = Q.Faint))
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { doneCount.toFloat() / steps.size }, color = Q.Lime, trackColor = Q.Ink2, strokeCap = StrokeCap.Round,
                        modifier = Modifier.weight(1f).height(8.dp).clip(CircleShape),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("$doneCount/${steps.size} siap", style = QType.tag.copy(color = Q.White))
                }
            }
            steps.forEach { StepCard(it) }
            Spacer(Modifier.height(4.dp))
        }

        val missingRequired = steps.any { it.need == Need.Required }
        PillButton(
            if (missingRequired) t("Lanjut dulu", "Continue anyway") else t("Selesai", "Done"), onDone,
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            style = if (missingRequired) BtnStyle.Light else BtnStyle.Lime,
            icon = if (missingRequired) null else Icons.Outlined.Check,
        )
    }
}

@Composable
private fun StepCard(s: Step) {
    val tone = when (s.need) {
        Need.Ready -> Tone(Q.LimeSoft, Q.LimeText)
        Need.Required -> Tone(Q.RedSoft, Q.RedText)
        Need.Recommended -> Tone(Q.AmberSoft, Q.AmberText)
        Need.Manual -> Tone(Q.Card2, Q.Muted)
    }
    val label = when (s.need) { Need.Ready -> t("Siap", "Ready"); Need.Required -> t("Perlu", "Needed"); Need.Recommended -> t("Disarankan", "Recommended"); Need.Manual -> t("Cek manual", "Check manually") }
    QCard(Modifier.fillMaxWidth(), radius = 22.dp, padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(if (s.need == Need.Ready) Q.LimeSoft else Q.Card2),
                contentAlignment = Alignment.Center,
            ) { Icon(s.icon, null, tint = if (s.need == Need.Ready) Q.LimeText else Q.Text, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.title, style = QType.bodyBold, modifier = Modifier.weight(1f))
                    Tag(label, tone)
                }
                Spacer(Modifier.height(3.dp))
                Text(s.why, style = QType.small)
                s.note?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = QType.small.copy(color = Q.Text), modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Q.Card2).padding(8.dp))
                }
                s.action?.let { a ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        a, style = QType.tag.copy(color = Q.White), textAlign = TextAlign.Center,
                        modifier = Modifier.clip(CircleShape).background(Q.Ink).clickable(onClick = s.onAction)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }
            }
        }
    }
}
