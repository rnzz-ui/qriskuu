package com.qriskuu.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.app.Activity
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
    /** Mode tampilan: ikuti HP, terang, atau gelap. State Compose → semua warna ikut berganti seketika. */
    enum class Mode { SYSTEM, LIGHT, DARK }
    var mode by mutableStateOf(Mode.SYSTEM)
    var systemDark by mutableStateOf(false)
    /** >0 saat layar berlatar lime penuh (login, animasi lunas) sedang tampil — paksa warna terang. */
    var forceLight by mutableStateOf(0)
    val dark: Boolean get() = forceLight == 0 && when (mode) { Mode.LIGHT -> false; Mode.DARK -> true; Mode.SYSTEM -> systemDark }
    private fun c(light: Long, night: Long) = Color(if (dark) night else light)

    val Bg get() = c(0xFFEDEDEA, 0xFF0D0D0F)
    val Card get() = c(0xFFFFFFFF, 0xFF18181B)
    val Card2 get() = c(0xFFF4F4F1, 0xFF232326)
    val Ink get() = c(0xFF0E0E0F, 0xFF232326)
    val Ink2 get() = c(0xFF232325, 0xFF2F2F33)
    val Text get() = c(0xFF111112, 0xFFF2F2EF)
    val Muted get() = c(0xFF6E6E73, 0xFF9C9CA1)
    val Faint get() = c(0xFFA3A3A8, 0xFF6E6E73)
    val Line get() = c(0xFFE7E7E3, 0xFF2A2A2E)
    val Lime get() = c(0xFFD4F54A, 0xFFD4F54A)
    val LimeSoft get() = c(0xFFEDF8C4, 0xFF2B3410)
    val LimeText get() = c(0xFF3F5200, 0xFFD4F54A)
    val AmberSoft get() = c(0xFFFBEBC8, 0xFF3A2E12)
    val AmberText get() = c(0xFF8A5A00, 0xFFF2B544)
    val RedSoft get() = c(0xFFFBDDD8, 0xFF3B1A17)
    val RedText get() = c(0xFFB4291B, 0xFFFF8A7A)
    val SkySoft get() = c(0xFFDCEBFB, 0xFF142538)
    val SkyText get() = c(0xFF1D5FA8, 0xFF8CC8FF)
    val White get() = c(0xFFFFFFFF, 0xFFFFFFFF)
    /** Teks/ikon di atas lime — selalu gelap. */
    val OnLime get() = Color(0xFF111112)

    val Jakarta = FontFamily(
        Font(R.font.jakarta_regular, FontWeight.Normal),
        Font(R.font.jakarta_medium, FontWeight.Medium),
        Font(R.font.jakarta_semibold, FontWeight.SemiBold),
        Font(R.font.jakarta_bold, FontWeight.Bold),
        Font(R.font.jakarta_extrabold, FontWeight.ExtraBold),
    )
}

object QType {
    private val base get() = TextStyle(fontFamily = Q.Jakarta, color = Q.Text, fontFeatureSettings = "tnum")
    val display get() = base.copy(fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.8).sp)
    val title get() = base.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.4).sp)
    val hero get() = base.copy(fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-1.4).sp)
    val number get() = base.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.6).sp)
    val body get() = base.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = (-0.1).sp)
    val bodyBold get() = body.copy(fontWeight = FontWeight.Bold)
    val small get() = base.copy(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, color = Q.Muted)
    val tag get() = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp)
    val button get() = base.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.1).sp)
    val nav get() = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp)
}

@Composable
fun QriskuuTheme(content: @Composable () -> Unit) {
    val sys = isSystemInDarkTheme()
    if (Q.systemDark != sys) Q.systemDark = sys
    val dark = Q.dark
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            w.decorView.setBackgroundColor(Q.Bg.toArgb())
        }
    }
    val scheme = if (dark) darkColorScheme(
        primary = Q.Lime, onPrimary = Q.Ink,
        secondary = Q.Lime, onSecondary = Q.Ink,
        background = Q.Bg, onBackground = Q.Text,
        surface = Q.Card, onSurface = Q.Text,
        surfaceVariant = Q.Card2, onSurfaceVariant = Q.Muted,
        surfaceContainer = Q.Card, surfaceContainerHigh = Q.Card, surfaceContainerHighest = Q.Card,
        surfaceContainerLow = Q.Card, surfaceContainerLowest = Q.Card,
        outline = Q.Line, outlineVariant = Q.Line,
        error = Q.RedText,
    ) else lightColorScheme(
        primary = Q.Ink, onPrimary = Q.White,
        secondary = Q.Lime, onSecondary = Q.Text,
        background = Q.Bg, onBackground = Q.Text,
        surface = Q.Card, onSurface = Q.Text,
        surfaceVariant = Q.Card2, onSurfaceVariant = Q.Muted,
        surfaceContainer = Q.Card, surfaceContainerHigh = Q.Card, surfaceContainerHighest = Q.Card,
        surfaceContainerLow = Q.Card, surfaceContainerLowest = Q.Card,
        outline = Q.Line, outlineVariant = Q.Line,
        error = Q.RedText,
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(bodyLarge = QType.body, bodyMedium = QType.body, labelLarge = QType.button, titleLarge = QType.title),
        content = content,
    )
}

/** Paksa palet terang selama composable ini tampil (untuk layar berlatar lime penuh). */
@Composable
fun ForceLight() {
    androidx.compose.runtime.DisposableEffect(Unit) {
        Q.forceLight++
        onDispose { Q.forceLight-- }
    }
}
