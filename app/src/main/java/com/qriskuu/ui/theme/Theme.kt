package com.qriskuu.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Arah desain: "struk kasir digital".
 * - Dasar #09090B (warna brand qriskuu.com), permukaan bertingkat, garis tipis 1dp.
 * - SATU warna aksen: lime sinyal — hanya untuk uang masuk & aksi utama.
 * - Angka selalu monospace tabular, besar, dan rata — nominal adalah tokoh utamanya.
 * - Tanpa gradien ungu, tanpa glassmorphism, tanpa ilustrasi 3D generik.
 */
object Q {
    val Ink = Color(0xFF09090B)
    val Raise = Color(0xFF111114)
    val Raise2 = Color(0xFF18181C)
    val Line = Color(0xFF26262B)
    val Text = Color(0xFFF4F4F5)
    val Muted = Color(0xFF8B8B94)
    val Faint = Color(0xFF55555C)
    val Lime = Color(0xFFC8F031)
    val LimeInk = Color(0xFF0E1400)
    val Amber = Color(0xFFF2B544)
    val Red = Color(0xFFFF6B5E)
    val Sky = Color(0xFF8CC8FF)

    val Mono = FontFamily.Monospace
}

object QType {
    val hero = TextStyle(fontFamily = Q.Mono, fontWeight = FontWeight.Medium, fontSize = 44.sp, letterSpacing = (-1.5).sp, color = Q.Text)
    val amount = TextStyle(fontFamily = Q.Mono, fontWeight = FontWeight.Medium, fontSize = 28.sp, letterSpacing = (-0.8).sp, color = Q.Text)
    val amountSm = TextStyle(fontFamily = Q.Mono, fontWeight = FontWeight.Medium, fontSize = 15.sp, letterSpacing = (-0.2).sp, color = Q.Text)
    val title = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, letterSpacing = (-0.4).sp, color = Q.Text)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, color = Q.Text)
    val small = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Q.Muted)
    val label = TextStyle(fontFamily = Q.Mono, fontSize = 11.sp, letterSpacing = 1.2.sp, color = Q.Muted)
    val trx = TextStyle(fontFamily = Q.Mono, fontSize = 12.sp, color = Q.Faint)
}

@Composable
fun QriskuuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Q.Lime, onPrimary = Q.LimeInk,
            background = Q.Ink, onBackground = Q.Text,
            surface = Q.Raise, onSurface = Q.Text,
            surfaceVariant = Q.Raise2, onSurfaceVariant = Q.Muted,
            surfaceContainer = Q.Raise, surfaceContainerHigh = Q.Raise2, surfaceContainerHighest = Q.Raise2,
            outline = Q.Line, outlineVariant = Q.Line,
            error = Q.Red, secondary = Q.Text, onSecondary = Q.Ink,
        ),
        typography = Typography(bodyLarge = QType.body, bodyMedium = QType.body, labelLarge = QType.body),
        content = content,
    )
}
