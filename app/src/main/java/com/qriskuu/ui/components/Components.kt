package com.qriskuu.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qriskuu.data.PayStatus
import com.qriskuu.data.Payment
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.Fmt

fun statusColor(s: PayStatus): Color = when (s) {
    PayStatus.PAID -> Q.Lime
    PayStatus.PENDING -> Q.Amber
    PayStatus.EXPIRED, PayStatus.CANCELED -> Q.Faint
    PayStatus.REFUNDED, PayStatus.PARTIAL_REFUND -> Q.Sky
    PayStatus.UNKNOWN -> Q.Faint
}

/** Kartu datar: tanpa bayangan, hanya garis 1dp. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(20.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Q.Raise)
            .border(1.dp, Q.Line, RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding)
    ) { content() }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = Q.Muted) =
    Text(text.uppercase(), style = QType.label.copy(color = color), modifier = modifier)

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(
        modifier
            .fillMaxWidth()
            .height(58.dp)
            .scale(if (pressed) 0.98f else 1f)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) Q.Lime else Q.Raise2)
            .clickable(interactionSource = src, indication = null, enabled = enabled && !loading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = Q.LimeInk, strokeWidth = 2.dp)
        else Row(verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, null, tint = if (enabled) Q.LimeInk else Q.Faint, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)) }
            Text(text, color = if (enabled) Q.LimeInk else Q.Faint, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
    }
}

@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = Q.Text,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, Q.Line, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp)
            .alpha(if (enabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        icon?.let { Icon(it, null, tint = color, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun IconChip(icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, badge: Boolean = false, size: Dp = 44.dp) {
    Box(modifier.size(size)) {
        Box(
            Modifier.size(size).clip(CircleShape).background(Q.Raise).border(1.dp, Q.Line, CircleShape).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Q.Text, modifier = Modifier.size(20.dp)) }
        if (badge) Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(10.dp).clip(CircleShape).background(Q.Ink).padding(2.dp).clip(CircleShape).background(Q.Lime))
    }
}

@Composable
fun StatusDot(status: PayStatus, modifier: Modifier = Modifier, live: Boolean = false) {
    val c = statusColor(status)
    if (live && status == PayStatus.PENDING) {
        val t = rememberInfiniteTransition(label = "pulse")
        val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
        Box(modifier.size(8.dp).alpha(a).clip(CircleShape).background(c))
    } else Box(modifier.size(8.dp).clip(CircleShape).background(c))
}

@Composable
fun StatusPill(status: PayStatus, live: Boolean = false) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(statusColor(status).copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(status, live = live)
        Spacer(Modifier.width(6.dp))
        Text(status.label, color = statusColor(status), fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Baris transaksi: nominal di kiri sebagai tokoh utama, metadata kecil di bawahnya. */
@Composable
fun PaymentRow(p: Payment, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MethodGlyph(p.method?.label)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            val sign = when (p.status) { PayStatus.PAID -> "+"; PayStatus.REFUNDED, PayStatus.PARTIAL_REFUND -> "−"; else -> "" }
            Text(
                sign + Fmt.rupiah(p.amount),
                style = QType.amountSm.copy(color = if (p.status == PayStatus.PAID) Q.Text else Q.Muted),
            )
            Spacer(Modifier.height(3.dp))
            Text(
                listOfNotNull(p.method?.label, p.createdAt?.let(Fmt::clock), p.trxId.takeLast(8)).joinToString("  ·  "),
                style = QType.trx, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(p.status, live = true)
            Spacer(Modifier.width(6.dp))
            Text(p.status.label, color = statusColor(p.status), fontSize = 12.sp)
        }
    }
}

@Composable
fun MethodGlyph(method: String?) {
    val letter = when {
        method == null -> "Q"
        method.startsWith("Go") -> "G"
        method.startsWith("Shopee") -> "S"
        else -> method.take(1)
    }
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Q.Raise2).border(1.dp, Q.Line, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) { Text(letter, style = QType.amountSm.copy(fontWeight = FontWeight.Bold)) }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().height(1.dp).background(Q.Line))

/** Garis putus-putus ala sobekan struk. */
@Composable
fun TearLine(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(1.dp)) {
        var x = 0f
        while (x < size.width) {
            drawLine(Q.Line, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x + 6.dp.toPx(), 0f), strokeWidth = 1.dp.toPx())
            x += 12.dp.toPx()
        }
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 56.dp, horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, Q.Line, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(Q.Faint))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = QType.body.copy(fontWeight = FontWeight.Medium))
        Spacer(Modifier.height(6.dp))
        Text(body, style = QType.small, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
