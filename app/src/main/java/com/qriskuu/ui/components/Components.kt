package com.qriskuu.ui.components

import com.qriskuu.util.t

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.qriskuu.Graph
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qriskuu.data.PayStatus
import com.qriskuu.data.Payment
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt

/* ---------------- status ---------------- */

data class Tone(val bg: Color, val fg: Color)

fun statusTone(s: PayStatus): Tone = when (s) {
    PayStatus.PAID -> Tone(Q.LimeSoft, Q.LimeText)
    PayStatus.PENDING -> Tone(Q.AmberSoft, Q.AmberText)
    PayStatus.REFUNDED, PayStatus.PARTIAL_REFUND -> Tone(Q.SkySoft, Q.SkyText)
    PayStatus.EXPIRED, PayStatus.CANCELED, PayStatus.UNKNOWN -> Tone(Q.Card2, Q.Muted)
}

@Composable
fun Tag(text: String, tone: Tone, modifier: Modifier = Modifier) {
    Text(
        text, style = QType.tag.copy(color = tone.fg), maxLines = 1,
        modifier = modifier.clip(CircleShape).background(tone.bg).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
fun StatusTag(status: PayStatus, modifier: Modifier = Modifier) = Tag(status.label, statusTone(status), modifier)

/** Titik berdenyut untuk status "live / menunggu". */
@Composable
fun PulseDot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    Box(modifier.size(size).alpha(a).clip(CircleShape).background(color))
}

/* ---------------- surfaces ---------------- */

@Composable
fun QCard(
    modifier: Modifier = Modifier,
    color: Color = Q.Card,
    radius: Dp = 24.dp,
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(color)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun Divider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Q.Line))

/* ---------------- buttons ---------------- */

enum class BtnStyle { Lime, Dark, Light, Danger }

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BtnStyle = BtnStyle.Lime,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = 56.dp,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val (bg, fg) = when {
        !enabled -> Q.Card2 to Q.Faint
        style == BtnStyle.Lime -> Q.Lime to Q.OnLime
        style == BtnStyle.Dark -> Q.Ink to Q.White
        style == BtnStyle.Danger -> Q.RedSoft to Q.RedText
        else -> Q.Card to Q.Text
    }
    Row(
        modifier
            .height(height)
            .scale(if (pressed) 0.97f else 1f)
            .clip(CircleShape)
            .background(bg)
            .clickable(interactionSource = src, indication = null, enabled = enabled && !loading, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = fg, strokeWidth = 2.dp)
        else {
            icon?.let { Icon(it, null, tint = if (style == BtnStyle.Dark && enabled) Q.Lime else fg, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
            Text(text, style = QType.button.copy(color = fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun CircleButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Boolean = false,
    bg: Color = Q.Card,
    tint: Color = Q.Text,
    size: Dp = 44.dp,
    contentDescription: String? = null,
) {
    Box(modifier.size(size)) {
        Box(
            Modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(20.dp)) }
        if (badge) Box(
            Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 9.dp).size(10.dp)
                .clip(CircleShape).background(bg).padding(2.dp).clip(CircleShape).background(Q.Lime),
        )
    }
}

/** Tombol "+" hitam kotak membulat, seperti referensi. */
@Composable
fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Q.Ink).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.Add, t("Tambah", "Add"), tint = Q.White, modifier = Modifier.size(22.dp)) }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg by animateColorAsState(if (selected) Q.Ink else Q.Card, label = "chip")
    Text(
        text, style = QType.tag.copy(fontSize = 12.sp, color = if (selected) Q.White else Q.Text),
        modifier = modifier.clip(CircleShape).background(bg).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(CircleShape).background(Q.Card).padding(4.dp)) {
        options.forEach { o ->
            val on = o == selected
            val bg by animateColorAsState(if (on) Q.Ink else Q.Card, label = "seg")
            Box(
                Modifier.weight(1f).clip(CircleShape).background(bg).clickable { onSelect(o) }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label(o), style = QType.bodyBold.copy(color = if (on) Q.White else Q.Muted)) }
        }
    }
}

@Composable
fun qSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Q.Lime, checkedTrackColor = Q.Ink, checkedBorderColor = Q.Ink,
    uncheckedThumbColor = Q.Faint, uncheckedTrackColor = Q.Card2, uncheckedBorderColor = Q.Line,
)

/* ---------------- avatars & rows ---------------- */

@Composable
fun Avatar(text: String, modifier: Modifier = Modifier, bg: Color = Q.LimeSoft, fg: Color = Q.LimeText, size: Dp = 40.dp) {
    Box(modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Text(text, style = QType.bodyBold.copy(color = fg))
    }
}

@Composable
fun MethodAvatar(method: String?, size: Dp = 40.dp) {
    val shopee = method?.startsWith("Shopee") == true
    Avatar(
        text = when { method == null -> "Q"; shopee -> "S"; else -> method.take(1) },
        bg = if (shopee) Q.AmberSoft else Q.LimeSoft,
        fg = if (shopee) Q.AmberText else Q.LimeText,
        size = size,
    )
}

/** Baris transaksi di dalam kartu putih. */
@Composable
fun PaymentRow(p: Payment, onClick: () -> Unit, divider: Boolean = true) {
    Column {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MethodAvatar(p.method?.label)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                val sign = when (p.status) { PayStatus.PAID -> "+"; PayStatus.REFUNDED, PayStatus.PARTIAL_REFUND -> "−"; else -> "" }
                Text(sign + Fmt.rupiah(p.amount), style = QType.bodyBold.copy(color = if (p.status.isFinal && p.status != PayStatus.PAID) Q.Muted else Q.Text))
                Spacer(Modifier.height(2.dp))
                Text(
                    listOfNotNull(p.method?.label, p.createdAt?.let(Fmt::clock), p.trxId.takeLast(8)).joinToString(" · "),
                    style = QType.small, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusTag(p.status)
        }
        if (divider) Divider()
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = QType.title.copy(fontSize = 17.sp, lineHeight = 22.sp), modifier = Modifier.weight(1f))
        if (action != null && onAction != null) Text(action, style = QType.small, modifier = Modifier.clip(CircleShape).clickable(onClick = onAction).padding(6.dp))
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = QType.display)
            subtitle?.let { Spacer(Modifier.height(2.dp)); Text(it, style = QType.small) }
        }
        trailing()
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Q.Card2), contentAlignment = Alignment.Center) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(Q.Lime))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = QType.bodyBold)
        Spacer(Modifier.height(4.dp))
        Text(body, style = QType.small, textAlign = TextAlign.Center)
    }
}

/* ---------------- floating nav bar ---------------- */

data class NavItem(val route: String, val label: String, val icon: ImageVector)

/**
 * Bar navigasi mengambang: kapsul putih berbayang, tiap tab berupa lingkaran;
 * tab aktif melebar jadi pil hitam dengan ikon lime + label.
 */
@Composable
fun FloatingNavBar(items: List<NavItem>, selected: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier, badgeRoute: String? = null) {
    Row(
        modifier
            .shadow(24.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.10f))
            .clip(CircleShape)
            .background(Q.Card)
            .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val on = item.route == selected
            val bg by animateColorAsState(if (on) Q.Ink else Q.Card2, tween(220), label = "navbg")
            Row(
                Modifier.height(48.dp).clip(CircleShape).background(bg)
                    .clickable { onSelect(item.route) }
                    .padding(horizontal = if (on) 16.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Icon(item.icon, item.label, tint = if (on) Q.Lime else Q.Text, modifier = Modifier.size(20.dp))
                    if (item.route == badgeRoute && !on) Box(Modifier.align(Alignment.TopEnd).size(7.dp).clip(CircleShape).background(Q.Lime))
                }
                AnimatedVisibility(
                    on,
                    enter = expandHorizontally(spring(stiffness = 500f)) + fadeIn(),
                    exit = shrinkHorizontally(spring(stiffness = 500f)) + fadeOut(),
                ) {
                    Text(item.label, style = QType.nav.copy(color = Q.White), maxLines = 1, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

/* ---------------- gambar dari URL (logo merchant, QR) ---------------- */

@Composable
fun rememberRemoteBitmap(url: String?): ImageBitmap? {
    val state = produceState<ImageBitmap?>(null, url) {
        value = url?.let { u ->
            Graph.api.imageBytes(u)?.let { b ->
                runCatching { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }.getOrNull()
            }
        }
    }
    return state.value
}

/** Logo merchant dari qriskuu.com; jatuh ke inisial bila belum ada / gagal dimuat. */
@Composable
fun MerchantAvatar(name: String, logoUrl: String?, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val bmp = rememberRemoteBitmap(logoUrl)
    if (bmp != null) {
        Image(
            bmp, name,
            modifier.size(size).clip(CircleShape).background(Q.Card),
            contentScale = ContentScale.Crop,
        )
    } else {
        val initials = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "Q" }
        Avatar(initials, modifier, bg = Q.Lime, fg = Q.OnLime, size = size)
    }
}
