package com.chanhgroup.granaryiot.core.time

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object TimeFormatter {
    private val localFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss dd/MM/yyyy")

    fun formatLocal(
        isoUtc: String?,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (isoUtc.isNullOrBlank()) return "-"
        val instant = runCatching { Instant.parse(isoUtc) }.getOrNull() ?: return isoUtc
        return localFormatter.format(instant.atZone(zoneId))
    }

    fun formatRelative(
        isoUtc: String?,
        now: Instant = Instant.now(),
    ): String {
        if (isoUtc.isNullOrBlank()) return "-"
        val instant = runCatching { Instant.parse(isoUtc) }.getOrNull() ?: return isoUtc
        val seconds = Duration.between(instant, now).seconds
        return when {
            seconds < 0 -> "vừa xong"
            seconds < 5 -> "vừa xong"
            seconds < 60 -> "${seconds} giây trước"
            seconds < 3600 -> "${seconds / 60} phút trước"
            seconds < 86400 -> "${seconds / 3600} giờ trước"
            else -> "${seconds / 86400} ngày trước"
        }
    }
}
