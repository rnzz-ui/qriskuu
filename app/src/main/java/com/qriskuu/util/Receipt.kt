package com.qriskuu.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.qriskuu.Graph
import com.qriskuu.R
import com.qriskuu.data.Payment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Struk digital: gambar PNG 1080px (gaya kartu qriskuu) untuk dikirim ke pembeli lewat WhatsApp dll.
 */
object Receipt {

    private const val W = 1080
    private const val INK = 0xFF0E0E0F.toInt()
    private const val BG = 0xFFEDEDEA.toInt()
    private const val LIME = 0xFFD4F54A.toInt()
    private const val LIME_TEXT = 0xFF3F5200.toInt()
    private const val MUTED = 0xFF6E6E73.toInt()
    private const val LINE = 0xFFE7E7E3.toInt()

    suspend fun share(ctx: Context, p: Payment) {
        val file = withContext(Dispatchers.IO) { render(ctx, p) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val name = Graph.repo.merchant.value?.name ?: Graph.prefs.merchantName ?: "qriskuu"
        ctx.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND)
                    .setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_TEXT, t("Struk pembayaran ${Fmt.rupiah(p.amount)} di $name. Terima kasih!", "Payment receipt ${Fmt.rupiah(p.amount)} at $name. Thank you!"))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                t("Kirim struk", "Send receipt"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private suspend fun render(ctx: Context, p: Payment): File {
        val bold = ResourcesCompat.getFont(ctx, R.font.jakarta_bold) ?: Typeface.DEFAULT_BOLD
        val xbold = ResourcesCompat.getFont(ctx, R.font.jakarta_extrabold) ?: bold
        val medium = ResourcesCompat.getFont(ctx, R.font.jakarta_medium) ?: Typeface.DEFAULT
        val merchant = Graph.repo.merchant.value
        val name = merchant?.name ?: Graph.prefs.merchantName ?: "Merchant"
        val logo = merchant?.logoUrl?.let { url -> Graph.api.imageBytes(url)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }

        val rows = buildList {
            val at = p.paidAt ?: p.createdAt
            at?.let { add(t("Waktu", "Time") to Fmt.full(it)) }
            p.method?.let { add(t("Metode", "Method") to "QRIS · ${it.label}") }
            p.paidFrom?.takeIf { it.isNotBlank() }?.let { add(t("Dibayar via", "Paid via") to it) }
            add(t("ID transaksi", "Transaction ID") to p.trxId)
            p.refundedAmount?.takeIf { it > 0 }?.let { add(t("Direfund", "Refunded") to Fmt.rupiah(it)) }
        }
        val H = 980 + rows.size * 96
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(BG)

        // kartu putih
        val card = RectF(60f, 60f, W - 60f, H - 140f)
        paint.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(card, 64f, 64f, paint)

        // header: logo + nama merchant
        val cx = W / 2f
        val avatar = RectF(cx - 70, 130f, cx + 70, 270f)
        if (logo != null) {
            c.save()
            c.clipPath(Path().apply { addOval(avatar, Path.Direction.CW) })
            c.drawBitmap(logo, null, avatar, paint)
            c.restore()
        } else {
            paint.color = LIME; c.drawOval(avatar, paint)
            text(c, name.take(1).uppercase(), cx, 225f, 64f, bold, INK, center = true)
        }
        text(c, name, cx, 340f, 46f, bold, INK, center = true)

        // centang + status
        paint.color = INK; c.drawCircle(cx, 450f, 50f, paint)
        paint.color = LIME; paint.style = Paint.Style.STROKE; paint.strokeWidth = 10f; paint.strokeCap = Paint.Cap.ROUND
        c.drawPath(Path().apply { moveTo(cx - 22, 452f); lineTo(cx - 6, 468f); lineTo(cx + 24, 436f) }, paint)
        paint.style = Paint.Style.FILL
        text(c, t("Pembayaran diterima", "Payment received"), cx, 560f, 38f, medium, MUTED, center = true)
        text(c, Fmt.rupiah(p.amount), cx, 670f, 104f, xbold, INK, center = true)

        // pill status
        val pill = RectF(cx - 90, 710f, cx + 90, 770f)
        paint.color = 0xFFEDF8C4.toInt(); c.drawRoundRect(pill, 30f, 30f, paint)
        text(c, p.status.label, cx, 752f, 30f, bold, LIME_TEXT, center = true)

        // garis sobekan
        paint.color = LINE; paint.strokeWidth = 4f
        var x = 120f
        while (x < W - 120) { c.drawLine(x, 830f, x + 20, 830f, paint); x += 40 }

        // baris detail
        var y = 910f
        rows.forEach { (k, v) ->
            text(c, k, 120f, y, 34f, medium, MUTED)
            text(c, v, W - 120f, y, 34f, bold, INK, right = true)
            y += 96
        }

        // footer
        text(c, t("Dibuat dengan qriskuu", "Made with qriskuu"), cx, H - 70f, 30f, medium, MUTED, center = true)

        val dir = File(ctx.cacheDir, "receipts").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        return File(dir, "struk-${p.trxId}.png").apply { outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, tf: Typeface, color: Int, center: Boolean = false, right: Boolean = false) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf; textSize = size; this.color = color
            textAlign = when { center -> Paint.Align.CENTER; right -> Paint.Align.RIGHT; else -> Paint.Align.LEFT }
        }
        c.drawText(s, x, y, p)
    }
}
