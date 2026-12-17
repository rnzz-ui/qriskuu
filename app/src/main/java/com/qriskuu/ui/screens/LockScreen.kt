package com.qriskuu.ui.screens

import com.qriskuu.util.t

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.qriskuu.Graph
import com.qriskuu.R
import com.qriskuu.security.AppLock
import com.qriskuu.ui.components.BtnStyle
import com.qriskuu.ui.components.MerchantAvatar
import com.qriskuu.ui.components.PillButton
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QType

/** Layar terkunci: menutupi seluruh aplikasi sampai sidik jari / PIN berhasil. */
@Composable
fun LockScreen() {
    val act = LocalContext.current as? FragmentActivity
    val name = Graph.repo.merchant.value?.name ?: Graph.prefs.merchantName ?: "qriskuu"
    LaunchedEffect(Unit) { act?.let(AppLock::unlock) }

    Column(
        Modifier.fillMaxSize().background(Q.Ink)
            // tangkap semua sentuhan supaya layar di belakang tidak bisa diketuk
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Q.Lime), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_mark), null, Modifier.size(26.dp), colorFilter = ColorFilter.tint(Q.Ink))
        }
        Spacer(Modifier.height(24.dp))
        MerchantAvatar(name, Graph.repo.merchant.value?.logoUrl, size = 64.dp)
        Spacer(Modifier.height(14.dp))
        Text(name, style = QType.title.copy(color = Q.White), textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text("qriskuu terkunci", style = QType.small.copy(color = Q.Faint))
        Spacer(Modifier.weight(1f))
        PillButton(
            t("Buka dengan sidik jari / PIN", "Unlock with fingerprint / PIN"), { act?.let(AppLock::unlock) },
            Modifier.fillMaxWidth(), style = BtnStyle.Lime, icon = Icons.Outlined.Fingerprint,
        )
    }
}
