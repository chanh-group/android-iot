package com.chanhgroup.granaryiot.core.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class TimeFormatterTest {
    @Test
    fun `formats UTC ISO string to target local zone and handles blank or invalid inputs`() {
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        assertEquals("17:05:30 08/12/2026", TimeFormatter.formatLocal("2026-12-08T10:05:30.000Z", zone))
        assertEquals("-", TimeFormatter.formatLocal(null, zone))
        assertEquals("not-a-date", TimeFormatter.formatLocal("not-a-date", zone))
    }

    @Test
    fun `formats relative time buckets accurately`() {
        val now = Instant.parse("2026-12-08T10:10:00Z")
        assertEquals("vừa xong", TimeFormatter.formatRelative("2026-12-08T10:09:58Z", now))
        assertEquals("20 giây trước", TimeFormatter.formatRelative("2026-12-08T10:09:40Z", now))
        assertEquals("5 phút trước", TimeFormatter.formatRelative("2026-12-08T10:05:00Z", now))
        assertEquals("2 giờ trước", TimeFormatter.formatRelative("2026-12-08T08:10:00Z", now))
    }
}
