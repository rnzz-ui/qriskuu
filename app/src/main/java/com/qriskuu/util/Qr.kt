package com.qriskuu.util

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Render string QRIS (EMVCo) jadi bitmap hitam-putih tajam. */
fun qrBitmap(content: String, size: Int = 720): ImageBitmap = qrAndroidBitmap(content, size).asImageBitmap()

/** Versi Bitmap biasa (dipakai widget). */
fun qrAndroidBitmap(content: String, size: Int = 720): Bitmap {
    val m = QRCodeWriter().encode(
        content, BarcodeFormat.QR_CODE, size, size,
        mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
    )
    val w = m.width; val h = m.height
    val px = IntArray(w * h)
    for (y in 0 until h) {
        val off = y * w
        for (x in 0 until w) px[off + x] = if (m[x, y]) 0xFF09090B.toInt() else 0xFFFFFFFF.toInt()
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
}
