package com.qriskuu

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import androidx.work.WorkManager
import com.qriskuu.data.Prefs
import com.qriskuu.data.QriskuuApi
import com.qriskuu.data.Repository
import com.qriskuu.notify.Notifier
import com.qriskuu.notify.SyncWorker

/** Service locator sederhana — cukup untuk aplikasi seukuran ini, tanpa DI framework. */
object Graph {
    lateinit var prefs: Prefs; private set
    lateinit var api: QriskuuApi; private set
    lateinit var notifier: Notifier; private set
    lateinit var repo: Repository; private set

    fun init(ctx: Context) {
        if (::repo.isInitialized) return
        prefs = Prefs(ctx)
        com.qriskuu.ui.theme.Q.mode = runCatching { com.qriskuu.ui.theme.Q.Mode.valueOf(prefs.themeMode) }.getOrDefault(com.qriskuu.ui.theme.Q.Mode.SYSTEM)
        com.qriskuu.util.I18n.choice = runCatching { com.qriskuu.util.I18n.Lang.valueOf(prefs.lang) }.getOrDefault(com.qriskuu.util.I18n.Lang.SYSTEM)
        api = QriskuuApi { prefs.apiKey.value }
        notifier = Notifier(ctx, prefs)
        repo = Repository(api, prefs, notifier)
        val app = ctx.applicationContext
        repo.onChanged = { com.qriskuu.widget.QriskuuWidget.refresh(app) }
    }
}

class QriskuuApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        WorkManager.initialize(this, Configuration.Builder().build())
        Graph.notifier.createChannels()
        if (Graph.prefs.apiKey.value != null) SyncWorker.schedule(this)
        com.qriskuu.security.AppLock.install()
    }
}
