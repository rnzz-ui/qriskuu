package com.qriskuu

import com.qriskuu.util.t

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clipToBounds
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
import com.qriskuu.ui.components.FloatingNavBar
import com.qriskuu.ui.components.NavItem
import com.qriskuu.ui.screens.ChargeScreen
import com.qriskuu.ui.screens.ConnectScreen
import com.qriskuu.ui.screens.HomeScreen
import com.qriskuu.ui.screens.InboxScreen
import com.qriskuu.ui.screens.PaymentScreen
import com.qriskuu.ui.screens.ReportScreen
import com.qriskuu.ui.screens.SetupScreen
import com.qriskuu.ui.screens.LockScreen
import com.qriskuu.ui.screens.SettingsScreen
import com.qriskuu.ui.screens.TransactionsScreen
import com.qriskuu.ui.theme.Q
import com.qriskuu.ui.theme.QriskuuTheme

class MainActivity : FragmentActivity() {

    /** Deep link tertunda dari notifikasi: qriskuu://payment/{trxid|inbox|home} */
    private val pendingLink = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        // tahan splash sampai animasi Q selesai, lalu keluar dengan efek zoom + pudar
        val shownAt = android.os.SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition { android.os.SystemClock.uptimeMillis() - shownAt < 1250 }
        splash.setOnExitAnimationListener { provider ->
            runCatching {
                provider.iconView.animate().scaleX(1.8f).scaleY(1.8f).alpha(0f)
                    .setDuration(280).setInterpolator(android.view.animation.AccelerateInterpolator()).start()
            }
            provider.view.animate().alpha(0f).setStartDelay(90).setDuration(320)
                .withEndAction { provider.remove() }.start()
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        handle(intent)

        // lanjutkan mode kasir bila sebelumnya aktif
        if (Graph.prefs.apiKey.value != null && Graph.prefs.notif.value.cashierMode) CashierService.start(this)
        // daftarkan / segarkan token FCM ke POST /devices
        com.qriskuu.notify.Push.register(this)

        setContent { QriskuuTheme { Root(pendingLink.value) { pendingLink.value = null } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        val u = i?.data ?: return
        if (u.scheme != "qriskuu" || u.host != "payment") return
        val seg = u.lastPathSegment ?: return
        val amount = u.getQueryParameter("amount")?.toLongOrNull()
        pendingLink.value = if (seg == "charge" && amount != null) "charge:$amount" else seg
    }
}

private object Routes { const val CONNECT = "connect"; const val HOME = "home"; const val TX = "tx"; const val INBOX = "inbox"; const val SET = "settings"; const val CHARGE = "charge"; const val CHARGE_PATTERN = "charge?amount={amount}"; const val PAY = "pay/{id}"; const val REPORT = "report"; const val SETUP = "setup" }

private val tabs: List<NavItem>
    get() = listOf(
        NavItem(Routes.HOME, t("Beranda", "Home"), Icons.Outlined.Home),
        NavItem(Routes.TX, t("Transaksi", "Activity"), Icons.AutoMirrored.Outlined.ReceiptLong),
        NavItem(Routes.INBOX, t("Notifikasi", "Alerts"), Icons.Outlined.NotificationsNone),
        NavItem(Routes.SET, t("Atur", "Settings"), Icons.Outlined.Tune),
    )

@Composable
private fun Root(link: String?, consumeLink: () -> Unit) {
    val nav = rememberNavController()
    val key by Graph.prefs.apiKey.collectAsState()
    val inbox by Graph.prefs.inbox.collectAsState()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    LaunchedEffect(key) { if (key != null) com.qriskuu.update.Updater.check() }
    val locked by com.qriskuu.security.AppLock.locked.collectAsState()


    LaunchedEffect(link, key) {
        if (link == null || key == null) return@LaunchedEffect
        if (link.startsWith("charge:")) {
            nav.navigate("charge?amount=${link.substringAfter(':')}") { launchSingleTop = true }
            consumeLink(); return@LaunchedEffect
        }
        when (link) {
            "inbox" -> nav.navigate(Routes.INBOX) { launchSingleTop = true }
            "home" -> nav.navigate(Routes.HOME) { launchSingleTop = true }
            "charge" -> nav.navigate(Routes.CHARGE) { launchSingleTop = true }
            "report" -> nav.navigate(Routes.REPORT) { launchSingleTop = true }
            else -> nav.navigate("pay/$link") { launchSingleTop = true }
        }
        consumeLink()
    }

    val start = remember { if (key == null) Routes.CONNECT else Routes.HOME }
    val showBar = route != null && tabs.any { it.route == route }
    // Navbar tidak menumpuk di atas konten: konten mengisi sisa tinggi layar,
    // navbar duduk di bawahnya, jadi daftar selalu berhenti tepat di atas navbar.
    val barPad = PaddingValues(0.dp)

    // layar login memakai latar lime sampai ke belakang status bar
    val onLogin = route == Routes.CONNECT || (route == null && key == null)
    Box(Modifier.fillMaxSize()) {
      Column(Modifier.fillMaxSize().background(if (onLogin) Q.Lime else Q.Bg)) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
          NavHost(
              nav,
              startDestination = start,
              modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
              enterTransition = { fadeIn() }, exitTransition = { fadeOut() },
          ) {
              composable(Routes.CONNECT) {
                  ConnectScreen { nav.navigate(if (Graph.prefs.setupDone) Routes.HOME else Routes.SETUP) { popUpTo(Routes.CONNECT) { inclusive = true } } }
              }
              composable(Routes.HOME) {
                  HomeScreen(
                      onCharge = { nav.navigate(Routes.CHARGE) },
                      onOpen = { nav.navigate("pay/$it") },
                      onInbox = { nav.go(Routes.INBOX) },
                      onAll = { nav.go(Routes.TX) },
                      onReport = { nav.navigate(Routes.REPORT) },
                    onSetup = { nav.navigate(Routes.SETUP) },
                      contentPadding = barPad,
                  )
              }
              composable(Routes.TX) { TransactionsScreen({ nav.navigate("pay/$it") }, { nav.navigate(Routes.CHARGE) }, barPad) }
              composable(Routes.INBOX) { InboxScreen({ nav.navigate("pay/$it") }, barPad) }
              composable(Routes.SET) {
                  SettingsScreen({ nav.navigate(Routes.CONNECT) { popUpTo(nav.graph.id) { inclusive = true } } }, barPad, onSetup = { nav.navigate(Routes.SETUP) })
              }
              composable(
                  Routes.CHARGE_PATTERN,
                  arguments = listOf(navArgument("amount") { type = NavType.LongType; defaultValue = 0L }),
                  enterTransition = { slideInVertically { it } + fadeIn() },
                  exitTransition = { fadeOut() },
                  popExitTransition = { slideOutVertically { it } + fadeOut() },
              ) { e ->
                  ChargeScreen(
                      onClose = { nav.popBackStack() },
                      onCreated = { id -> nav.navigate("pay/$id") { popUpTo(Routes.CHARGE_PATTERN) { inclusive = true } } },
                      onOpen = { id -> nav.navigate("pay/$id") { popUpTo(Routes.CHARGE_PATTERN) { inclusive = true } } },
                      initialAmount = e.arguments?.getLong("amount") ?: 0L,
                  )
              }
              composable(Routes.SETUP) {
                val firstRun = remember { !Graph.prefs.setupDone }
                SetupScreen(firstRun) {
                    Graph.prefs.setupDone = true
                    if (firstRun) nav.navigate(Routes.HOME) { popUpTo(Routes.SETUP) { inclusive = true } } else nav.popBackStack()
                }
            }
            composable(Routes.REPORT) { ReportScreen { nav.popBackStack() } }
              composable(Routes.PAY, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                  PaymentScreen(e.arguments?.getString("id").orEmpty()) { nav.popBackStack() }
              }
          }

          // pudar halus di tepi bawah daftar, supaya kartu tidak terpotong kasar
          if (showBar) Box(
              Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(20.dp)
                  .background(Brush.verticalGradient(listOf(Q.Bg.copy(alpha = 0f), Q.Bg))),
          )
        }

          AnimatedVisibility(
              showBar,
              enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
              exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
          ) {
              FloatingNavBar(
                  items = tabs, selected = route, onSelect = { nav.go(it) },
                  badgeRoute = if (inbox.any { !it.read }) Routes.INBOX else null,
                  modifier = Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp).fillMaxWidth(),
              )
          }
      }
        // kunci aplikasi menutupi semua layar (state navigasi tetap utuh di belakangnya)
        if (locked && key != null) LockScreen()
    }
}

private fun NavHostController.go(route: String) = navigate(route) {
    popUpTo(Routes.HOME) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
