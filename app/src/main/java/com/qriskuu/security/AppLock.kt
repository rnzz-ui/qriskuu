package com.qriskuu.security

import com.qriskuu.util.t

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.qriskuu.Graph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Kunci aplikasi: sidik jari / wajah, atau PIN / pola HP sebagai cadangan.
 * - Terkunci saat aplikasi dibuka dan bila kembali dari latar belakang setelah > 60 detik.
 * - Refund selalu minta verifikasi bila kunci aktif.
 */
object AppLock {
    private const val GRACE_MS = 60_000L
    private val _locked = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()
    private var backgroundAt = 0L

    // WEAK + kredensial perangkat didukung di semua versi Android yang kita targetkan (26+)
    private const val authenticators = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    fun enabled(): Boolean = Graph.prefs.notif.value.appLock && Graph.prefs.apiKey.value != null

    /** Apakah HP punya sidik jari/wajah atau kunci layar yang bisa dipakai. */
    fun available(ctx: Context): Boolean =
        BiometricManager.from(ctx).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    fun install() {
        _locked.value = enabled()
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { backgroundAt = System.currentTimeMillis() }
            override fun onStart(owner: LifecycleOwner) {
                if (enabled() && backgroundAt > 0 && System.currentTimeMillis() - backgroundAt > GRACE_MS) _locked.value = true
            }
        })
    }

    fun lockNow() { if (enabled()) _locked.value = true }
    fun unlockState() { _locked.value = false }

    /**
     * Tampilkan prompt sistem. onSuccess dipanggil di main thread.
     * Bila HP tidak punya kunci layar sama sekali, langsung lolos (tidak mengunci pengguna di luar).
     */
    fun authenticate(activity: FragmentActivity, title: String, subtitle: String? = null, onSuccess: () -> Unit) {
        if (!available(activity)) { onSuccess(); return }
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .apply { subtitle?.let { setSubtitle(it) } }
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }

    fun unlock(activity: FragmentActivity) =
        authenticate(activity, t("Buka qriskuu", "Unlock qriskuu"), t("Pakai sidik jari atau PIN HP", "Use fingerprint or phone PIN")) { _locked.value = false }
}
