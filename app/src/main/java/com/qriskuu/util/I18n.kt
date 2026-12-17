package com.qriskuu.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Bahasa aplikasi: ikuti HP, Indonesia, atau English.
 * `choice` adalah state Compose, jadi semua teks yang memakai [t] ikut berganti seketika.
 */
object I18n {
    enum class Lang { SYSTEM, ID, EN }

    var choice by mutableStateOf(Lang.SYSTEM)

    val en: Boolean
        get() = when (choice) {
            Lang.EN -> true
            Lang.ID -> false
            Lang.SYSTEM -> Locale.getDefault().language.let { it != "in" && it != "id" }
        }

    /** Locale untuk nama hari/bulan. */
    val locale: Locale get() = if (en) Locale.US else Fmt.ID
}

/** Teks dua bahasa: `t("Lunas", "Paid")`. */
fun t(id: String, en: String): String = if (I18n.en) en else id
