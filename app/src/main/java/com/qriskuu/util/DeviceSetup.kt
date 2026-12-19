package com.qriskuu.util

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.qriskuu.Graph
import com.qriskuu.notify.Notifier
import com.qriskuu.security.AppLock
import com.qriskuu.update.Updater

/**
 * Pemeriksaan & pintasan pengaturan HP supaya notifikasi uang masuk selalu sampai.
 */
object DeviceSetup {

    /* ---------- notifikasi ---------- */

    fun notificationsAllowed(ctx: Context) = Graph.notifier.canPost()

    /** Channel "Pembayaran masuk" bisa dimatikan terpisah walau izin notifikasi aktif. */
    fun paidChannelOn(ctx: Context): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return true
        val ch = nm.getNotificationChannel(Notifier.CH_PAID) ?: return true
        return ch.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun notificationsReady(ctx: Context) = notificationsAllowed(ctx) && paidChannelOn(ctx)

    fun openAppNotificationSettings(ctx: Context) = launch(ctx,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))

    fun openPaidChannelSettings(ctx: Context) = launch(ctx,
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, Notifier.CH_PAID))

    /* ---------- baterai ---------- */

    fun batteryUnrestricted(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) ?: true

    @SuppressLint("BatteryLife") // aplikasi kasir: notifikasi uang masuk harus tepat waktu
    fun requestBatteryUnrestricted(ctx: Context) {
        val ok = launch(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
        if (!ok) launch(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    /* ---------- autostart (khusus merek tertentu, tidak bisa dicek dari kode) ---------- */

    data class Autostart(val brand: String, val steps: String, val intents: List<Intent>)

    fun autostart(ctx: Context): Autostart? {
        val m = Build.MANUFACTURER.lowercase()
        fun cmp(pkg: String, cls: String) = Intent().setComponent(ComponentName(pkg, cls))
        return when {
            "xiaomi" in m || "redmi" in m || "poco" in m -> Autostart(
                "Xiaomi", "Keamanan › Izin › Mulai otomatis › nyalakan qriskuu",
                listOf(cmp("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            )
            "oppo" in m || "realme" in m || "oneplus" in m -> Autostart(
                Build.MANUFACTURER.replaceFirstChar(Char::uppercase), "Pengaturan › Aplikasi › qriskuu › Penggunaan baterai › Izinkan aktivitas latar belakang & Mulai otomatis",
                listOf(
                    cmp("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                    cmp("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                    cmp("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
                ),
            )
            "vivo" in m || "iqoo" in m -> Autostart(
                "Vivo", "i Manager › Manajemen aplikasi › Mulai otomatis › nyalakan qriskuu",
                listOf(
                    cmp("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                    cmp("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
                ),
            )
            "huawei" in m || "honor" in m -> Autostart(
                Build.MANUFACTURER.replaceFirstChar(Char::uppercase), "Pengelola Telepon › Peluncuran aplikasi › qriskuu › Kelola manual (nyalakan semua)",
                listOf(cmp("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")),
            )
            "samsung" in m -> Autostart(
                "Samsung", "Pengaturan › Baterai › Batas penggunaan latar belakang › pastikan qriskuu tidak ada di 'Aplikasi tidur'",
                listOf(cmp("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity")),
            )
            else -> null
        }
    }

    fun openAutostart(ctx: Context) {
        val a = autostart(ctx)
        if (a == null || a.intents.none { launch(ctx, it) }) openAppSettings(ctx)
    }

    /* ---------- lainnya ---------- */

    fun canInstallUpdates(ctx: Context) = Updater.canInstall(ctx)
    fun openInstallPermission(ctx: Context) = Updater.openInstallPermission(ctx)

    fun screenLockAvailable(ctx: Context) = AppLock.available(ctx)
    fun openSecuritySettings(ctx: Context) { if (!launch(ctx, Intent(Settings.ACTION_SECURITY_SETTINGS))) openAppSettings(ctx) }

    fun openAppSettings(ctx: Context) {
        launch(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    }

    private fun launch(ctx: Context, i: Intent): Boolean = try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: Exception) { false }
}
