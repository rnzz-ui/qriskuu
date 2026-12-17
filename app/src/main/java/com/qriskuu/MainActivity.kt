package com.qriskuu

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.qriskuu.notify.CashierService
import com.qriskuu.ui.components.Hairline
import com.qriskuu.ui.screens.ChargeScreen
import com.qriskuu.ui.screens.ConnectScreen
import com.qriskuu.ui.screens.HomeScreen
import com.qriskuu.ui.screens.InboxScreen
import com.qriskuu.ui.screens.PaymentScreen
import com.qriskuu.ui.screens.SettingsScreen
import com.qriskuu.ui.screens.TransactionsScreen
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QriskuuTheme

class MainActivity : ComponentActivity() {

    /** Deep link tertunda dari notifikasi: qriskuu://payment/{trxid|inbox|home} */
    private val pendingLink = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Q.Ink.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Q.Ink.toArgb()),
        )
        super.onCreate(savedInstanceState)
        handle(intent)

        // lanjutkan mode kasir bila sebelumnya aktif
        if (Graph.prefs.apiKey.value != null && Graph.prefs.notif.value.cashierMode) CashierService.start(this)

        setContent { QriskuuTheme { Root(pendingLink.value) { pendingLink.value = null } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        val u = i?.data ?: return
        if (u.scheme == "qriskuu" && u.host == "payment") pendingLink.value = u.lastPathSegment
    }
}

private object Routes { const val CONNECT = "connect"; const val HOME = "home"; const val TX = "tx"; const val INBOX = "inbox"; const val SET = "settings"; const val CHARGE = "charge"; const val PAY = "pay/{id}" }

private data class Tab(val route: String, val label: String, val icon: ImageVector)
private val tabs = listOf(
    Tab(Routes.HOME, "Beranda", Icons.Outlined.Home),
    Tab(Routes.TX, "Transaksi", Icons.AutoMirrored.Outlined.ReceiptLong),
    Tab(Routes.INBOX, "Notifikasi", Icons.Outlined.NotificationsNone),
    Tab(Routes.SET, "Atur", Icons.Outlined.Tune),
)

@Composable
private fun Root(link: String?, consumeLink: () -> Unit) {
    val nav = rememberNavController()
    val key by Graph.prefs.apiKey.collectAsState()
    val inbox by Graph.prefs.inbox.collectAsState()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(key) {
        if (key != null && Build.VERSION.SDK_INT >= 33 && !Graph.notifier.canPost()) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    LaunchedEffect(link, key) {
        if (link == null || key == null) return@LaunchedEffect
        when (link) {
            "inbox" -> nav.navigate(Routes.INBOX) { launchSingleTop = true }
            "home" -> nav.navigate(Routes.HOME) { launchSingleTop = true }
            else -> nav.navigate("pay/$link") { launchSingleTop = true }
        }
        consumeLink()
    }

    val start = remember { if (key == null) Routes.CONNECT else Routes.HOME }
    val showBar = route != null && tabs.any { it.route == route }
    val barPad = PaddingValues(bottom = if (showBar) 84.dp else 0.dp)

    Box(Modifier.fillMaxSize().background(Q.Ink)) {
        NavHost(
            nav,
            startDestination = start,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
            enterTransition = { fadeIn() }, exitTransition = { fadeOut() },
        ) {
            composable(Routes.CONNECT) {
                ConnectScreen { nav.navigate(Routes.HOME) { popUpTo(Routes.CONNECT) { inclusive = true } } }
            }
            composable(Routes.HOME) {
                HomeScreen(
                    onCharge = { nav.navigate(Routes.CHARGE) },
                    onOpen = { nav.navigate("pay/$it") },
                    onInbox = { nav.go(Routes.INBOX) },
                    onAll = { nav.go(Routes.TX) },
                    contentPadding = barPad,
                )
            }
            composable(Routes.TX) { TransactionsScreen({ nav.navigate("pay/$it") }, barPad) }
            composable(Routes.INBOX) { InboxScreen({ nav.navigate("pay/$it") }, barPad) }
            composable(Routes.SET) {
                SettingsScreen({ nav.navigate(Routes.CONNECT) { popUpTo(nav.graph.id) { inclusive = true } } }, barPad)
            }
            composable(
                Routes.CHARGE,
                enterTransition = { slideInVertically { it } + fadeIn() },
                exitTransition = { fadeOut() },
                popExitTransition = { slideOutVertically { it } + fadeOut() },
            ) {
                ChargeScreen(
                    onClose = { nav.popBackStack() },
                    onCreated = { id -> nav.navigate("pay/$id") { popUpTo(Routes.CHARGE) { inclusive = true } } },
                )
            }
            composable(Routes.PAY, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                PaymentScreen(e.arguments?.getString("id").orEmpty()) { nav.popBackStack() }
            }
        }

        if (showBar) BottomBar(route, unread = inbox.count { !it.read }, Modifier.align(Alignment.BottomCenter)) { nav.go(it) }
    }
}

private fun NavHostController.go(route: String) = navigate(route) {
    popUpTo(Routes.HOME) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/** Bar bawah minimal: ikon + label kecil, indikator titik lime — bukan pill Material default. */
@Composable
private fun BottomBar(route: String?, unread: Int, modifier: Modifier, onSelect: (String) -> Unit) {
    Column(modifier.fillMaxWidth().background(Q.Ink).navigationBarsPadding()) {
        Hairline()
        Row(Modifier.fillMaxWidth().height(64.dp)) {
            tabs.forEach { t ->
                val on = t.route == route
                Column(
                    Modifier.weight(1f).fillMaxSize().clickable { onSelect(t.route) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    Box {
                        Icon(t.icon, t.label, tint = if (on) Q.Text else Q.Faint, modifier = Modifier.size(22.dp))
                        if (t.route == Routes.INBOX && unread > 0) Box(Modifier.align(Alignment.TopEnd).size(7.dp).clip(CircleShape).background(Q.Lime))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(t.label, fontSize = 11.sp, color = if (on) Q.Text else Q.Faint)
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.size(4.dp).clip(CircleShape).background(if (on) Q.Lime else Q.Ink))
                }
            }
        }
    }
}
