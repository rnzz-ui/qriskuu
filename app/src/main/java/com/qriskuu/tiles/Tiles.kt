package com.qriskuu.tiles

import com.qriskuu.util.t

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.qriskuu.Graph
import com.qriskuu.MainActivity
import com.qriskuu.notify.CashierService

/** Buka aplikasi lewat deep link lalu tutup panel Quick Settings. */
@SuppressLint("StartActivityAndCollapseDeprecated")
private fun TileService.openApp(path: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("qriskuu://payment/$path"), this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    if (Build.VERSION.SDK_INT >= 34) {
        startActivityAndCollapse(
            PendingIntent.getActivity(this, path.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        )
    } else {
        @Suppress("DEPRECATION")
        startActivityAndCollapse(intent)
    }
}

/** Tile "Buat QRIS": langsung ke layar Terima pembayaran (kunci aplikasi tetap berlaku). */
class ChargeTile : TileService() {
    override fun onStartListening() {
        qsTile?.apply {
            state = if (Graph.prefs.apiKey.value != null) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
            updateTile()
        }
    }

    override fun onClick() {
        if (Graph.prefs.apiKey.value == null) { openApp("home"); return }
        if (isLocked) unlockAndRun { openApp("charge") } else openApp("charge")
    }
}

/** Tile "Mode kasir": nyala/mati pemantauan + pengumuman suara. */
class CashierTile : TileService() {
    override fun onStartListening() = render()

    private fun render() {
        val tile = qsTile ?: return
        val connected = Graph.prefs.apiKey.value != null
        val on = Graph.prefs.notif.value.cashierMode
        tile.state = when { !connected -> Tile.STATE_UNAVAILABLE; on -> Tile.STATE_ACTIVE; else -> Tile.STATE_INACTIVE }
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = if (on) t("Aktif", "On") else t("Mati", "Off")
        tile.updateTile()
    }

    override fun onClick() {
        if (Graph.prefs.apiKey.value == null) { openApp("home"); return }
        val on = !Graph.prefs.notif.value.cashierMode
        Graph.prefs.updateNotif { it.copy(cashierMode = on) }
        if (on) {
            // Android 12+ bisa menolak foreground service dari latar belakang → buka aplikasi,
            // MainActivity menyalakan mode kasir otomatis karena pengaturannya sudah aktif.
            val started = runCatching { CashierService.start(this) }.isSuccess
            if (!started) openApp("home")
        } else {
            CashierService.stop(this)
        }
        render()
    }
}
