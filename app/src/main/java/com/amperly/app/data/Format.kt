package com.amperly.app.data

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object Fmt {
    fun instant(s: String?): Instant? = s?.let {
        runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() ?: runCatching { Instant.parse(it) }.getOrNull()
    }

    fun ago(millis: Long, now: Long = System.currentTimeMillis()): String {
        val sec = ((now - millis) / 1000).coerceAtLeast(0)
        return when {
            sec < 60 -> "just now"
            sec < 3600 -> "${sec / 60} min ago"
            sec < 86400 -> "${sec / 3600} h ago"
            else -> "${sec / 86400} d ago"
        }
    }

    fun ago(iso: String?): String? = instant(iso)?.let { ago(it.toEpochMilli()) }

    fun duration(minutes: Int?): String? {
        if (minutes == null || minutes <= 0) return null
        val h = minutes / 60; val m = minutes % 60
        return if (h > 0) "${h}h ${"%02d".format(m)}m" else "${m} min"
    }

    fun km(v: Number?): String = v?.let { "%,d km".format(Locale.getDefault(), it.toLong()) } ?: "-- km"

    fun kwh(v: Double?): String = v?.let { "%.1f kWh".format(Locale.getDefault(), it) } ?: "--"

    private val dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    fun dateTime(i: Instant): String = dateTime.format(i.atZone(ZoneId.systemDefault()))
    fun day(i: Instant): String = dayFmt.format(i.atZone(ZoneId.systemDefault()))
    fun time(i: Instant): String = timeFmt.format(i.atZone(ZoneId.systemDefault()))

    /** One line describing the charging situation, used by dashboard, widget and notifications. */
    fun chargeLine(b: Battery?): String {
        if (b == null) return "No data yet"
        if (b.charging) {
            val parts = mutableListOf("Charging")
            b.chargingInstantaneousPower?.takeIf { it > 0 }?.let { parts += "%.1f kW".format(Locale.getDefault(), it) }
            duration(b.chargingRemainingTime)?.let { parts += "$it left" }
            return parts.joinToString(" · ")
        }
        return when {
            b.plugStatus == 0 -> "Unplugged"
            b.chargeState == ChargeState.ENDED -> "Plugged in · charge complete"
            b.chargeState == ChargeState.WAITING_PLANNED -> "Plugged in · waiting for schedule"
            b.chargeState == ChargeState.WAITING_CURRENT -> "Plugged in · waiting for current"
            b.plugged -> "Plugged in · not charging"
            else -> b.chargeState.label
        }
    }
}
