package com.qriskuu.util

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Fmt {
    val ID: Locale = Locale.forLanguageTag("id-ID")
    private val zone get() = ZoneId.systemDefault()

    fun rupiah(v: Long): String = "Rp" + NumberFormat.getNumberInstance(ID).format(v)

    fun number(v: Long): String = NumberFormat.getNumberInstance(ID).format(v)

    /** 150000 → "150 ribu" — dipakai untuk pengumuman suara. */
    fun spoken(v: Long): String = if (I18n.en) when {
        v >= 1_000_000 && v % 1_000_000 == 0L -> "${v / 1_000_000} million rupiah"
        v >= 1_000 && v % 1_000 == 0L -> "${v / 1_000} thousand rupiah"
        else -> "$v rupiah"
    } else when {
        v >= 1_000_000 && v % 1_000_000 == 0L -> "${v / 1_000_000} juta rupiah"
        v >= 1_000 && v % 1_000 == 0L -> "${number(v / 1_000)} ribu rupiah"
        else -> "${number(v)} rupiah"
    }

    fun parseTime(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        s.toLongOrNull()?.let { return if (it < 10_000_000_000L) it * 1000 else it }
        return runCatching { Instant.parse(s).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching {
                LocalDateTime.parse(s.replace(' ', 'T')).atZone(zone).toInstant().toEpochMilli()
            }.getOrNull()
    }

    fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun dayHeader(d: LocalDate): String {
        val today = LocalDate.now(zone)
        return when (d) {
            today -> t("Hari ini", "Today")
            today.minusDays(1) -> t("Kemarin", "Yesterday")
            else -> d.format(DateTimeFormatter.ofPattern("EEEE, d MMM", I18n.locale))
        }
    }

    fun clock(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("HH.mm", ID))

    fun full(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern(if (I18n.en) "d MMM yyyy · HH:mm" else "d MMM yyyy · HH.mm", I18n.locale))

    fun relative(ms: Long, now: Long = System.currentTimeMillis()): String {
        val s = (now - ms) / 1000
        return when {
            s < 45 -> t("baru saja", "just now")
            s < 3600 -> t("${s / 60} mnt lalu", "${s / 60} min ago")
            s < 86_400 -> t("${s / 3600} jam lalu", "${s / 3600} h ago")
            s < 172_800 -> t("kemarin", "yesterday")
            else -> full(ms)
        }
    }

    fun shortWeekday(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEEE", I18n.locale))
}
