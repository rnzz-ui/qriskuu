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
    fun spoken(v: Long): String = when {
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
            today -> "Hari ini"
            today.minusDays(1) -> "Kemarin"
            else -> d.format(DateTimeFormatter.ofPattern("EEEE, d MMM", ID))
        }
    }

    fun clock(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("HH.mm", ID))

    fun full(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("d MMM yyyy · HH.mm", ID))

    fun relative(ms: Long, now: Long = System.currentTimeMillis()): String {
        val s = (now - ms) / 1000
        return when {
            s < 45 -> "baru saja"
            s < 3600 -> "${s / 60} mnt lalu"
            s < 86_400 -> "${s / 3600} jam lalu"
            s < 172_800 -> "kemarin"
            else -> full(ms)
        }
    }

    fun shortWeekday(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEEE", ID))
}
