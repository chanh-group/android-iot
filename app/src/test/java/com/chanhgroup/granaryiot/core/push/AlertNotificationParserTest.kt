package com.chanhgroup.granaryiot.core.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertNotificationParserTest {
    @Test
    fun `parses opened, acknowledged, and resolved FCM data payloads`() {
        val opened = AlertNotificationHelper.parsePayload(
            mapOf("alert_id" to "a1", "node_id" to "kho_A_01", "transition" to "opened"),
        )
        assertEquals("a1", opened.alertId)
        assertEquals("kho_A_01", opened.nodeId)
        assertTrue(opened.title.contains("kho_A_01"))

        val acked = AlertNotificationHelper.parsePayload(
            mapOf("alert_id" to "a1", "node_id" to "kho_A_01", "transition" to "acknowledged"),
        )
        assertTrue(acked.title.contains("xác nhận"))

        val resolved = AlertNotificationHelper.parsePayload(
            mapOf("alert_id" to "a1", "node_id" to "kho_A_01", "transition" to "resolved"),
        )
        assertTrue(resolved.title.contains("hồi phục"))
    }

    @Test
    fun `handles missing fields safely`() {
        val fallback = AlertNotificationHelper.parsePayload(emptyMap())
        assertNull(fallback.alertId)
        assertNull(fallback.nodeId)
        assertTrue(fallback.title.isNotBlank())
    }
}
