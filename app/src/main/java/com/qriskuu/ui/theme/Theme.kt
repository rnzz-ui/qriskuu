package com.qriskuu.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.qriskuu.R

/**
 * Desain v2 — "terang, kartu, lime".
 * - Latar abu hangat, kartu putih membulat besar, satu kartu hero hitam per layar.
 * - Lime hanya untuk uang masuk, status aktif, dan CTA utama.
 * - Status pakai tag pastel (lime/amber/biru/abu), bukan warna mencolok.
 * - Navigasi: bar mengambang berbentuk pil; tab aktif berubah jadi pil hitam berlabel.
 * - Huruf: Plus Jakarta Sans, angka tabular.
 */
object Q {
    val Bg = Color(0xFFEDEDEA)
    val Card = Color(0xFFFFFFFF)
    val Card2 = Color(0xFFF4F4F1)
    val Ink = Color(0xFF0E0E0F)
    val Ink2 = Color(0xFF232325)
    val Text = Color(0xFF111112)
    val Muted = Color(0xFF6E6E73)
    val Faint = Color(0xFFA3A3A8)
    val Line = Color(0xFFE7E7E3)
    val Lime = Color(0xFFD4F54A)
    val LimeSoft = Color(0xFFEDF8C4)
    val LimeText = Color(0xFF3F5200)
    val AmberSoft = Color(0xFFFBEBC8)
    val AmberText = Color(0xFF8A5A00)
    val RedSoft = Color(0xFFFBDDD8)
    val RedText = Color(0xFFB4291B)
    val SkySoft = Color(0xFFDCEBFB)
    val SkyText = Color(0xFF1D5FA8)
    val White = Color(0xFFFFFFFF)

    val Jakarta = FontFamily(
        Font(R.font.jakarta_regular, FontWeight.Normal),
        Font(R.font.jakarta_medium, FontWeight.Medium),
        Font(R.font.jakarta_semibold, FontWeight.SemiBold),
        Font(R.font.jakarta_bold, FontWeight.Bold),
        Font(R.font.jakarta_extrabold, FontWeight.ExtraBold),
    )
}

object QType {
    private val base = TextStyle(fontFamily = Q.Jakarta, color = Q.Text, fontFeatureSettings = "tnum")
    val display = base.copy(fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.8).sp)
    val title = base.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.4).sp)
    val hero = base.copy(fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-1.4).sp)
    val number = base.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.6).sp)
    val body = base.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = (-0.1).sp)
    val bodyBold = body.copy(fontWeight = FontWeight.Bold)
    val small = base.copy(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, color = Q.Muted)
    val tag = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp)
    val button = base.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.1).sp)
    val nav = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp)
}

@Composable
fun QriskuuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Q.Ink, onPrimary = Q.White,
            secondary = Q.Lime, onSecondary = Q.Text,
            background = Q.Bg, onBackground = Q.Text,
            surface = Q.Card, onSurface = Q.Text,
            surfaceVariant = Q.Card2, onSurfaceVariant = Q.Muted,
            surfaceContainer = Q.Card, surfaceContainerHigh = Q.Card, surfaceContainerHighest = Q.Card,
            surfaceContainerLow = Q.Card, surfaceContainerLowest = Q.Card,
            outline = Q.Line, outlineVariant = Q.Line,
            error = Q.RedText,
        ),
        typography = Typography(bodyLarge = QType.body, bodyMedium = QType.body, labelLarge = QType.button, titleLarge = QType.title),
        content = content,
    )
}
