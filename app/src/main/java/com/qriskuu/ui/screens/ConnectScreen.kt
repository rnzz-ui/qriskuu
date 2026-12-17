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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qriskuu.Graph
import com.qriskuu.R
import com.qriskuu.notify.SyncWorker
import com.qriskuu.ui.components.Label
import com.qriskuu.ui.components.PrimaryButton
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
                onConnected()
            } catch (e: Exception) {
                error = e.message ?: "Gagal terhubung."
            } finally { loading = false }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Q.Ink).systemBarsPadding().imePadding().padding(24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_mark), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(Q.Text))
            Spacer(Modifier.width(10.dp))
            Text("qriskuu", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Q.Text, letterSpacing = (-0.3).sp)
        }

        Spacer(Modifier.weight(1f))

        Label("Langkah 1 dari 1")
        Spacer(Modifier.height(14.dp))
        Text("Uang masuk,\nlangsung terasa.", fontSize = 38.sp, lineHeight = 42.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.2).sp, color = Q.Text)
        Spacer(Modifier.height(14.dp))
        Text(
            "Tempel API key dari dashboard qriskuu.com. Dana tetap masuk langsung ke akun GoPay/ShopeePay merchant kamu.",
            style = QType.body.copy(color = Q.Muted),
        )
        Spacer(Modifier.height(28.dp))

        Row(
            Modifier.fillMaxWidth().height(60.dp)
                .border(1.dp, if (error != null) Q.Red else Q.Line, RoundedCornerShape(16.dp))
                .background(Q.Raise, RoundedCornerShape(16.dp))
                .padding(start = 18.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (key.isEmpty()) Text("API key", style = QType.amountSm.copy(color = Q.Faint))
                BasicTextField(
                    value = key, onValueChange = { key = it.trim(); error = null },
                    singleLine = true,
                    textStyle = QType.amountSm,
                    cursorBrush = SolidColor(Q.Lime),
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation('•'),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (key.isEmpty()) {
                Icon(Icons.Outlined.ContentPaste, "Tempel", tint = Q.Muted,
                    modifier = Modifier.size(44.dp).clickable { clip.getText()?.text?.trim()?.let { key = it } }.padding(12.dp))
            } else {
                Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, "Tampilkan", tint = Q.Muted,
                    modifier = Modifier.size(44.dp).clickable { show = !show }.padding(12.dp))
            }
        }
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = Q.Red, fontSize = 13.sp)
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Hubungkan", { submit() }, enabled = key.length >= 8, loading = loading, icon = Icons.AutoMirrored.Outlined.ArrowForward)
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth().clickable {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://qriskuu.com/signin")))
            }.padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            Text("Belum punya key? ", style = QType.small)
            Text("Buka Settings › Account di qriskuu.com", style = QType.small.copy(color = Q.Text, fontWeight = FontWeight.Medium))
        }
    }
}
