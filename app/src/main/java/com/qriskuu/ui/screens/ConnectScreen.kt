package com.qriskuu.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ContentPaste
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
import com.qriskuu.Graph
import com.qriskuu.R
import com.qriskuu.notify.SyncWorker
import com.qriskuu.ui.components.BtnStyle
import com.qriskuu.ui.components.PillButton
import com.qriskuu.ui.components.QCard
import com.qriskuu.ui.components.Tag
import com.qriskuu.ui.components.Tone
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType
import kotlinx.coroutines.launch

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
                error = e.message ?: "Gagal terhubung."
            } finally { loading = false }
        }
    }

    Column(Modifier.fillMaxSize().background(Q.Bg).navigationBarsPadding().imePadding().padding(16.dp)) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(Q.Ink), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_mark), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(Q.Lime))
            }
            Spacer(Modifier.width(10.dp))
            Text("qriskuu", style = QType.title)
        }

        Spacer(Modifier.weight(1f))

        // kartu hero hitam
        QCard(Modifier.fillMaxWidth(), color = Q.Ink, radius = 28.dp, padding = PaddingValues(22.dp)) {
            Tag("QRIS · GoPay · ShopeePay", Tone(Q.Ink2, Q.White))
            Spacer(Modifier.height(16.dp))
            Text("Uang masuk,\nlangsung terasa.", style = QType.display.copy(color = Q.White))
            Spacer(Modifier.height(10.dp))
            Text(
                "Hubungkan akun qriskuu.com kamu. Dana tetap masuk langsung ke akun GoPay/ShopeePay merchant.",
                style = QType.body.copy(color = Q.Faint),
            )
        }
        Spacer(Modifier.height(12.dp))

        QCard(Modifier.fillMaxWidth(), radius = 24.dp, padding = PaddingValues(16.dp)) {
            Text("API key", style = QType.small)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).background(Q.Card2)
                    .border(1.dp, if (error != null) Q.RedText else Q.Card2, RoundedCornerShape(16.dp))
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (key.isEmpty()) Text("Tempel API key di sini", style = QType.body.copy(color = Q.Faint))
                    BasicTextField(
                        value = key, onValueChange = { key = it.trim(); error = null },
                        singleLine = true, textStyle = QType.bodyBold, cursorBrush = SolidColor(Q.Text),
                        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation('•'),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { submit() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable {
                        if (key.isEmpty()) clip.getText()?.text?.trim()?.let { key = it } else show = !show
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        when { key.isEmpty() -> Icons.Outlined.ContentPaste; show -> Icons.Outlined.VisibilityOff; else -> Icons.Outlined.Visibility },
                        if (key.isEmpty()) "Tempel" else "Tampilkan", tint = Q.Muted, modifier = Modifier.size(20.dp),
                    )
                }
            }
            error?.let { Spacer(Modifier.height(8.dp)); Text(it, style = QType.small.copy(color = Q.RedText)) }
            Spacer(Modifier.height(12.dp))
            PillButton("Hubungkan", { submit() }, Modifier.fillMaxWidth(), style = BtnStyle.Lime, enabled = key.length >= 8,
                loading = loading, icon = Icons.AutoMirrored.Outlined.ArrowForward)
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp).clip(CircleShape)
                .clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://qriskuu.com/signin"))) }
                .padding(8.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            Text("Belum punya key? ", style = QType.small)
            Text("Settings › Account di qriskuu.com", style = QType.small.copy(color = Q.Text))
        }
    }
}
