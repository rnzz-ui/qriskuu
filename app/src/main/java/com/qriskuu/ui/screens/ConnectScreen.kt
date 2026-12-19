package com.qriskuu.ui.screens

import com.qriskuu.util.t

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qriskuu.Graph
import com.qriskuu.R
import com.qriskuu.notify.SyncWorker
import com.qriskuu.ui.components.BtnStyle
import com.qriskuu.ui.components.PillButton
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import com.qriskuu.util.qrBitmap
import kotlinx.coroutines.launch

/**
 * Login: atas = latar lime dengan visual kartu QRIS miring + chip pembayaran mengambang;
 * bawah = bottom sheet putih (judul, input API key, tombol Hubungkan hitam, tombol qriskuu.com).
 */
@Composable
fun ConnectScreen(onConnected: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    var key by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (key.isBlank() || loading) return
        loading = true; error = null
        scope.launch {
            try {
                Graph.repo.connect(key)
                SyncWorker.schedule(ctx)
                com.qriskuu.notify.Push.register(ctx)
                onConnected()
            } catch (e: Exception) {
                error = e.message ?: t("Gagal terhubung.", "Failed to connect.")
            } finally { loading = false }
        }
    }

    com.qriskuu.ui.theme.ForceLight()
    Column(Modifier.fillMaxSize().background(Q.Lime).imePadding()) {
        // logo
        Row(Modifier.padding(start = 20.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_mark), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(Q.Ink))
            Spacer(Modifier.width(8.dp))
            Text("qriskuu", style = QType.title.copy(fontSize = 17.sp))
        }

        // visual
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
            QrCard(Modifier.rotate(-7f))
            Text(
                "+Rp28.500", style = QType.tag.copy(color = Q.White, fontSize = 11.sp),
                modifier = Modifier.align(Alignment.Center).offset(x = (-118).dp, y = (-74).dp).rotate(-5f)
                    .clip(CircleShape).background(Q.Ink).padding(horizontal = 12.dp, vertical = 7.dp),
            )
            Row(
                Modifier.align(Alignment.Center).offset(x = 104.dp, y = 40.dp).rotate(4f)
                    .clip(CircleShape).background(Q.White).padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(Q.Ink), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Check, null, tint = Q.Lime, modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Diterima", style = QType.tag.copy(fontSize = 12.sp))
                    Text("via DANA", style = QType.small.copy(fontSize = 10.sp))
                }
            }
        }

        // bottom sheet
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(Q.Card)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp),
        ) {
            Text("Masuk ke qriskuu", style = QType.display.copy(fontSize = 26.sp, lineHeight = 32.sp))
            Spacer(Modifier.height(4.dp))
            Text("Tempel API key dari akun qriskuu.com kamu.", style = QType.body.copy(color = Q.Muted, fontSize = 13.sp))
            Spacer(Modifier.height(16.dp))

            Row(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp)).background(Q.Card2)
                    .border(1.dp, if (error != null) Q.RedText else Q.Card2, RoundedCornerShape(18.dp))
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Key, null, tint = Q.Muted, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (key.isEmpty()) Text("API key", style = QType.body.copy(color = Q.Faint))
                    BasicTextField(
                        value = key, onValueChange = { key = it.trim(); error = null },
                        singleLine = true, textStyle = QType.bodyBold, cursorBrush = SolidColor(Q.Text),
                        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation('•'),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { submit() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (key.isEmpty()) {
                    Text(
                        t("Tempel", "Paste"), style = QType.bodyBold.copy(fontSize = 13.sp),
                        modifier = Modifier.clip(CircleShape).clickable { clip.getText()?.text?.trim()?.let { key = it; error = null } }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                } else {
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable { show = !show }, contentAlignment = Alignment.Center) {
                        Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, t("Tampilkan", "Show"), tint = Q.Muted, modifier = Modifier.size(20.dp))
                    }
                }
            }
            error?.let { Spacer(Modifier.height(8.dp)); Text(it, style = QType.small.copy(color = Q.RedText)) }

            Spacer(Modifier.height(12.dp))
            PillButton(
                t("Hubungkan", "Connect"), { submit() }, Modifier.fillMaxWidth(), style = BtnStyle.Dark,
                enabled = key.length >= 8, loading = loading, icon = Icons.AutoMirrored.Outlined.ArrowForward, height = 54.dp,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).border(1.dp, Q.Line, CircleShape)
                    .clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://qriskuu.com/signin"))) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Buka qriskuu.com", style = QType.bodyBold)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = Q.Muted, modifier = Modifier.size(17.dp))
            }
        }
    }
}

/** Kartu QRIS hitam untuk visual login (QR demo, bukan pembayaran sungguhan). */
@Composable
private fun QrCard(modifier: Modifier = Modifier) {
    val bmp = remember { runCatching { qrBitmap("https://qriskuu.com", 360) }.getOrNull() }
    Column(
        modifier.width(190.dp).clip(RoundedCornerShape(30.dp)).background(Q.Ink).padding(18.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Q.White).padding(12.dp),
            contentAlignment = Alignment.Center,
        ) { bmp?.let { Image(it, null, Modifier.size(130.dp)) } }
        Spacer(Modifier.height(10.dp))
        Text("QRIS · GoPay", style = QType.small.copy(color = Q.Faint, fontSize = 11.sp))
        Text("Rp150.000", style = QType.bodyBold.copy(color = Q.White, fontSize = 15.sp))
    }
}
