package com.qriskuu.update

import com.qriskuu.util.t

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.qriskuu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class Release(val versionName: String, val versionCode: Int?, val apkUrl: String, val sizeBytes: Long, val notes: String)

sealed interface UpdateState {
    data object Idle : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Failed(val release: Release?, val message: String) : UpdateState
}

/**
 * Pembaruan di dalam aplikasi: cek rilis terbaru, unduh APK release yang sudah ditandatangani,
 * lalu buka penginstal Android. Pengguna tidak melihat alamat sumbernya.
 */
object Updater {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true).followSslRedirects(true)
        .build()

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var lastCheck = 0L

    /** Cek maksimal sekali per 30 menit kecuali dipaksa. */
    suspend fun check(force: Boolean = false) = withContext(Dispatchers.IO) {
        if (!force && System.currentTimeMillis() - lastCheck < 30 * 60_000) return@withContext
        if (_state.value is UpdateState.Downloading) return@withContext
        lastCheck = System.currentTimeMillis()
        runCatching {
            val req = Request.Builder().url(BuildConfig.UPDATE_FEED)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "qriskuu-android/${BuildConfig.VERSION_NAME}")
                .build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@runCatching null
                parse(r.body?.string().orEmpty())
            }
        }.getOrNull()?.let { rel ->
            _state.value = if (isNewer(rel)) UpdateState.Available(rel) else UpdateState.Idle
        }
    }

    private fun parse(body: String): Release? {
        val o = json.parseToJsonElement(body) as? JsonObject ?: return null
        val tag = o["tag_name"]?.jsonPrimitive?.contentOrNull?.removePrefix("v") ?: return null
        val notes = o["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val code = Regex("versionCode\\s+(\\d+)").find(notes)?.groupValues?.get(1)?.toIntOrNull()
        val asset = (o["assets"] as? JsonArray)?.mapNotNull { it as? JsonObject }?.firstOrNull {
            val n = it["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            n.endsWith("-release.apk") // hanya APK yang ditandatangani
        } ?: return null
        return Release(
            versionName = tag,
            versionCode = code,
            apkUrl = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return null,
            sizeBytes = asset["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0,
            notes = notes,
        )
    }

    private fun isNewer(r: Release): Boolean {
        r.versionCode?.let { return it > BuildConfig.VERSION_CODE }
        return compareVersions(r.versionName, BuildConfig.VERSION_NAME) > 0
    }

    private fun compareVersions(a: String, b: String): Int {
        val pa = a.split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = (pa.getOrElse(i) { 0 }) - (pb.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    suspend fun download(ctx: Context, rel: Release) = withContext(Dispatchers.IO) {
        _state.value = UpdateState.Downloading(rel, 0f)
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val out = File(dir, "qriskuu-${rel.versionName}.apk")
        try {
            http.newCall(Request.Builder().url(rel.apkUrl).header("User-Agent", "qriskuu-android").build()).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                val body = r.body ?: error("Kosong")
                val total = body.contentLength().takeIf { it > 0 } ?: rel.sizeBytes
                var done = 0L
                var lastEmit = 0f
                body.byteStream().use { input ->
                    out.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            output.write(buf, 0, n); done += n
                            if (total > 0) {
                                val p = done.toFloat() / total
                                if (p - lastEmit >= 0.01f) { lastEmit = p; _state.value = UpdateState.Downloading(rel, p) }
                            }
                        }
                    }
                }
            }
            _state.value = UpdateState.Ready(rel, out)
        } catch (e: Exception) {
            out.delete()
            _state.value = UpdateState.Failed(rel, t("Unduhan gagal. Periksa internet lalu coba lagi.", "Download failed. Check your internet and try again."))
        }
    }

    /** Android 8+: aplikasi perlu izin "Instal aplikasi tidak dikenal". */
    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun install(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun dismiss() { _state.value = UpdateState.Idle }
}
