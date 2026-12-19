package com.qriskuu.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Penyimpanan rahasia kecil (API key) pengganti EncryptedSharedPreferences yang sudah deprecated.
 *
 * Nilai dienkripsi AES-256-GCM dengan kunci yang dibuat & disimpan di Android Keystore
 * (kunci tidak pernah keluar dari Keystore). Hasilnya disimpan di SharedPreferences biasa
 * sebagai Base64(iv ‖ ciphertext). Nama key prefs dipakai sebagai AAD, jadi ciphertext
 * tidak bisa dipindah ke entri lain.
 */
class SecureStore(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(name: String): String? {
        val blob = prefs.getString(name, null) ?: return null
        return runCatching {
            val raw = Base64.decode(blob, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, IV_LEN))
            cipher.updateAAD(name.toByteArray())
            String(cipher.doFinal(raw, IV_LEN, raw.size - IV_LEN), Charsets.UTF_8)
        }.getOrElse {
            // Kunci hilang/rusak (mis. setelah restore ke HP lain) → buang, user login ulang.
            prefs.edit { remove(name) }
            null
        }
    }

    /** false bila Keystore tidak bisa dipakai; nilai tidak disimpan ke disk dalam bentuk polos. */
    fun put(name: String, value: String?): Boolean {
        if (value == null) { prefs.edit { remove(name) }; return true }
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            cipher.updateAAD(name.toByteArray())
            val iv = cipher.iv
            val ct = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            prefs.edit { putString(name, Base64.encodeToString(iv + ct, Base64.NO_WRAP)) }
            true
        }.getOrDefault(false)
    }

    fun has(name: String) = prefs.contains(name)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }

    /**
     * Pindahkan API key dari penyimpanan versi ≤1.6 (EncryptedSharedPreferences "qriskuu_secure",
     * atau cadangan polos "qriskuu_secure_fallback") ke SecureStore, lalu hapus file lamanya.
     * Aman dipanggil berkali-kali: hanya bekerja bila file lama masih ada.
     */
    @Suppress("DEPRECATION")
    fun migrateLegacy(keyName: String) {
        val legacy = listOf(LEGACY_FILE, LEGACY_FALLBACK).filter { legacyExists(it) }
        if (legacy.isEmpty()) return
        if (!has(keyName)) {
            val old = runCatching {
                androidx.security.crypto.EncryptedSharedPreferences.create(
                    ctx, LEGACY_FILE,
                    androidx.security.crypto.MasterKey.Builder(ctx)
                        .setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM).build(),
                    androidx.security.crypto.EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    androidx.security.crypto.EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                ).getString(keyName, null)
            }.getOrNull()
                ?: ctx.getSharedPreferences(LEGACY_FALLBACK, Context.MODE_PRIVATE).getString(keyName, null)
            // Kalau Keystore baru gagal, jangan hapus data lama — coba lagi di pembukaan berikutnya.
            if (old != null && !put(keyName, old)) return
        }
        legacy.forEach { ctx.deleteSharedPreferences(it) }
        runCatching {
            KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(LEGACY_MASTER_KEY)
        }
    }

    private fun legacyExists(name: String) =
        java.io.File(ctx.applicationInfo.dataDir, "shared_prefs/$name.xml").exists()

    private companion object {
        const val FILE = "qriskuu_secure_v2"
        const val ALIAS = "qriskuu_secure_v2"
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LEN = 12
        const val LEGACY_FILE = "qriskuu_secure"
        const val LEGACY_FALLBACK = "qriskuu_secure_fallback"
        const val LEGACY_MASTER_KEY = "_androidx_security_master_key_"
    }
}
