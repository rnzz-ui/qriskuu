package com.qriskuu.notify

import com.qriskuu.util.t

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.qriskuu.Graph
import com.qriskuu.data.ApiException
import java.util.concurrent.TimeUnit

/**
 * Sinkron latar belakang tiap ±15 menit (batas minimum Android).
 * Untuk notifikasi instan di kasir, pakai Mode Kasir (CashierService).
 */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (Graph.prefs.apiKey.value == null) return Result.success()
        return try {
            Graph.repo.sync(notify = true)
            runCatching { Graph.repo.loadBalance() }
            Result.success()
        } catch (e: ApiException) {
            when (e.http) {
                401, 403 -> { Graph.notifier.system(t("Koneksi qriskuu terputus", "qriskuu disconnected"), e.message ?: ""); Result.success() }
                else -> Result.retry()
            }
        }
    }

    companion object {
        private const val NAME = "qriskuu-sync"
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }
        fun cancel(ctx: Context) = WorkManager.getInstance(ctx).cancelUniqueWork(NAME)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (Graph.prefs.apiKey.value == null) return
        SyncWorker.schedule(ctx)
        // Android 12+ melarang memulai foreground service dari boot untuk tipe specialUse
        // di sebagian perangkat; jadi Mode Kasir dilanjutkan saat aplikasi dibuka lagi.
    }
}

class ActionReceiver : BroadcastReceiver() {
    companion object { const val STOP_CASHIER = "com.qriskuu.STOP_CASHIER" }
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == STOP_CASHIER) {
            Graph.prefs.updateNotif { it.copy(cashierMode = false) }
            CashierService.stop(ctx)
        }
    }
}
