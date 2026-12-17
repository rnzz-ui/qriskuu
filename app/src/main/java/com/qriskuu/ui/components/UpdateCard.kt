package com.qriskuu.ui.components

import com.qriskuu.util.t

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.qriskuu.update.UpdateState
import com.qriskuu.update.Updater
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import kotlinx.coroutines.launch

/** Kartu pembaruan di Beranda: Tersedia → Mengunduh (progres) → Pasang. Tidak menampilkan alamat sumber. */
@Composable
fun UpdateCard(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsState()

    val (title, sub, action) = when (val s = state) {
        UpdateState.Idle -> return
        is UpdateState.Available -> Triple(t("Versi ${s.release.versionName} tersedia", "Version ${s.release.versionName} available"), sizeText(s.release.sizeBytes), t("Perbarui", "Update"))
        is UpdateState.Downloading -> Triple(t("Mengunduh versi ${s.release.versionName}…", "Downloading version ${s.release.versionName}…"), "${(s.progress * 100).toInt()}%", null)
        is UpdateState.Ready -> Triple(t("Versi ${s.release.versionName} siap dipasang", "Version ${s.release.versionName} ready to install"), t("Ketuk Pasang untuk memperbarui", "Tap Install to update"), t("Pasang", "Install"))
        is UpdateState.Failed -> Triple(t("Pembaruan gagal", "Update failed"), s.message, if (s.release != null) t("Coba lagi", "Retry") else null)
    }

    QCard(modifier.fillMaxWidth(), color = Q.Ink, radius = 20.dp, padding = PaddingValues(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Q.Lime), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.SystemUpdate, null, tint = Q.Ink, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = QType.bodyBold.copy(color = Q.White))
                Text(sub, style = QType.small.copy(color = Q.Faint))
            }
            action?.let {
                Text(
                    it, style = QType.tag.copy(color = Q.Text),
                    modifier = Modifier.clip(CircleShape).background(Q.Lime)
                        .clickable {
                            when (val s = state) {
                                is UpdateState.Available -> scope.launch { Updater.download(ctx, s.release) }
                                is UpdateState.Failed -> s.release?.let { r -> scope.launch { Updater.download(ctx, r) } }
                                is UpdateState.Ready -> if (Updater.canInstall(ctx)) Updater.install(ctx, s.file) else Updater.openInstallPermission(ctx)
                                else -> {}
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
            if (state is UpdateState.Available || state is UpdateState.Failed) {
                Box(Modifier.size(36.dp).clip(CircleShape).clickable { Updater.dismiss() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, t("Tutup", "Close"), tint = Q.Faint, modifier = Modifier.size(18.dp))
                }
            }
        }
        (state as? UpdateState.Downloading)?.let { d ->
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { d.progress }, color = Q.Lime, trackColor = Q.Ink2, strokeCap = StrokeCap.Round,
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            )
        }
    }
}

private fun sizeText(bytes: Long) = if (bytes > 0) t("%.1f MB · pasang langsung dari aplikasi", "%.1f MB · install right from the app").format(bytes / 1_048_576.0) else t("Pasang langsung dari aplikasi", "Install right from the app")
