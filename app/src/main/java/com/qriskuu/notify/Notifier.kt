package com.qriskuu.notify

import com.qriskuu.util.t

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.qriskuu.MainActivity
import com.qriskuu.R
import com.qriskuu.data.InboxItem
import com.qriskuu.data.PayStatus
import com.qriskuu.data.PaymentEvent
import com.qriskuu.data.Prefs
import com.qriskuu.util.Fmt

@android.annotation.SuppressLint("MissingPermission")
class Notifier(private val ctx: Context, private val prefs: Prefs) {

    companion object {
        const val CH_PAID = "payments_paid"
        const val CH_UPDATES = "payments_updates"
        const val CH_CASHIER = "cashier_mode"
        const val CH_SYSTEM = "system"
        const val GROUP = "com.qriskuu.PAYMENTS"
        const val ID_CASHIER = 7001
        const val ID_SUMMARY = 7000
        const val LIME = 0xFFD4F54A.toInt()
    }

    private val nm = NotificationManagerCompat.from(ctx)

    fun createChannels() {
        val sys = ctx.getSystemService(NotificationManager::class.java)
        sys.createNotificationChannelGroup(NotificationChannelGroup("payments", t("Pembayaran", "Payments")))
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

        sys.createNotificationChannels(listOf(
            NotificationChannel(CH_PAID, t("Pembayaran masuk", "Incoming payments"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = t("Saat pelanggan berhasil membayar QRIS", "When a customer pays a QRIS")
                group = "payments"; enableVibration(true)
                vibrationPattern = longArrayOf(0, 60, 80, 60)
                setSound(sound, attrs); enableLights(true); lightColor = LIME
            },
            NotificationChannel(CH_UPDATES, t("Status transaksi", "Transaction status"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = t("Kedaluwarsa, dibatalkan, dan refund", "Expired, canceled, and refunds")
                group = "payments"
            },
            NotificationChannel(CH_CASHIER, t("Mode kasir", "Cashier mode"), NotificationManager.IMPORTANCE_LOW).apply {
                description = t("Notifikasi tetap saat mode kasir aktif", "Persistent notification while cashier mode is on")
                setShowBadge(false)
            },
            NotificationChannel(CH_SYSTEM, t("Akun & sistem", "Account & system"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = t("Masalah koneksi atau API key", "Connection or API key issues")
            },
        ))
    }

    fun canPost(): Boolean =
        nm.areNotificationsEnabled() && (android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun onEvent(e: PaymentEvent, suppressSystem: Boolean = false) {
        val p = e.payment
        val amt = Fmt.rupiah(p.amount)
        val via = p.method?.label?.let { t(" via $it", " via $it") } ?: ""
        val (kind, title, body) = when (e.to) {
            PayStatus.PAID -> Triple("paid", t("+$amt diterima", "+$amt received"), t("Pembayaran QRIS$via berhasil. ${p.trxId}", "QRIS payment$via succeeded. ${p.trxId}"))
            PayStatus.EXPIRED -> Triple("expired", t("QRIS $amt kedaluwarsa", "QRIS $amt expired"), t("Belum dibayar sampai batas waktu. ${p.trxId}", "Not paid before the deadline. ${p.trxId}"))
            PayStatus.CANCELED -> Triple("canceled", t("Pembayaran $amt dibatalkan", "Payment $amt canceled"), p.trxId)
            PayStatus.REFUNDED, PayStatus.PARTIAL_REFUND -> {
                val r = p.refundedAmount?.let { Fmt.rupiah(it) } ?: amt
                Triple("refunded", t("Refund $r diproses", "Refund $r processed"), t("Dari transaksi $amt$via. ${p.trxId}", "From transaction $amt$via. ${p.trxId}"))
            }
            else -> return
        }

        prefs.editInbox { listOf(InboxItem("${p.trxId}:${e.to}", p.trxId, kind, title, body, System.currentTimeMillis())) + it.filterNot { i -> i.id == "${p.trxId}:${e.to}" } }

        val s = prefs.notif.value
        val isPaid = e.to == PayStatus.PAID
        // Uang masuk SELALU diumumkan & dinotifikasi — juga saat layar QR transaksi itu sedang terbuka.
        if (isPaid && s.voice) Announcer.say(ctx, t("Pembayaran diterima, ${Fmt.spoken(p.amount)}", "Payment received, ${Fmt.spoken(p.amount)}"))
        if ((suppressSystem && !isPaid) || !canPost() || (isPaid && !s.paid) || (!isPaid && !s.updates)) return

        val n = NotificationCompat.Builder(ctx, if (isPaid) CH_PAID else CH_UPDATES)
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(LIME)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(if (isPaid) NotificationCompat.CATEGORY_STATUS else NotificationCompat.CATEGORY_EVENT)
            .setWhen(p.paidAt ?: System.currentTimeMillis())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setGroup(GROUP)
            .setContentIntent(openPayment(p.trxId))
            .apply {
                if (e.to == PayStatus.PENDING || isPaid) {
                    addAction(0, t("Lihat struk", "View receipt"), openPayment(p.trxId))
                }
            }
            .build()
        try {
            nm.notify(p.trxId.hashCode(), n)
            postSummary()
        } catch (_: SecurityException) { }
    }

    private fun postSummary() {
        val unread = prefs.inbox.value.count { !it.read }
        val sum = NotificationCompat.Builder(ctx, CH_UPDATES)
            .setSmallIcon(R.drawable.ic_notif).setColor(LIME)
            .setContentTitle("qriskuu")
            .setContentText("$unread pembaruan transaksi")
            .setGroup(GROUP).setGroupSummary(true).setAutoCancel(true)
            .setContentIntent(openInbox())
            .build()
        try { nm.notify(ID_SUMMARY, sum) } catch (_: SecurityException) { }
    }

    fun system(title: String, body: String) {
        prefs.editInbox { listOf(InboxItem("sys:${System.currentTimeMillis()}", null, "system", title, body, System.currentTimeMillis())) + it }
        if (!canPost()) return
        val n = NotificationCompat.Builder(ctx, CH_SYSTEM)
            .setSmallIcon(R.drawable.ic_notif).setColor(LIME)
            .setContentTitle(title).setContentText(body)
            .setAutoCancel(true).setContentIntent(openInbox()).build()
        try { nm.notify(title.hashCode(), n) } catch (_: SecurityException) { }
    }

    fun cashierNotification(lastLine: String) = NotificationCompat.Builder(ctx, CH_CASHIER)
        .setSmallIcon(R.drawable.ic_notif).setColor(LIME)
        .setContentTitle(t("Mode kasir aktif", "Cashier mode on"))
        .setContentText(lastLine)
        .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setContentIntent(launch(Uri.parse("qriskuu://payment/home"), 3))
        .addAction(0, t("Matikan", "Turn off"), PendingIntent.getBroadcast(
            ctx, 4, Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.STOP_CASHIER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .build()

    fun cancelAll() = nm.cancelAll()

    private fun openPayment(trx: String) = launch(Uri.parse("qriskuu://payment/$trx"), trx.hashCode())
    private fun openInbox() = launch(Uri.parse("qriskuu://payment/inbox"), 2)

    private fun launch(uri: Uri, req: Int) = PendingIntent.getActivity(
        ctx, req,
        Intent(Intent.ACTION_VIEW, uri, ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
