package com.chanhgroup.granaryiot.core.storage

import com.chanhgroup.granaryiot.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class ServerUrlHistoryTest {
    @Test
    fun `merges recent base URLs without duplicates and keeps max 5 entries`() {
        val merged = EncryptedSessionStorage.mergeRecentUrls(
            latest = "http://192.168.1.20:3000/",
            existing = listOf(
                "http://192.168.1.10:3000",
                "http://192.168.1.20:3000",
                "http://192.168.1.30:3000",
                "http://192.168.1.40:3000",
                "https://iot.example.com",
            ),
        )
        assertEquals(5, merged.size)
        assertEquals("http://192.168.1.20:3000", merged[0])
        assertEquals("http://192.168.1.10:3000", merged[1])

        val withDefault = EncryptedSessionStorage.mergeRecentUrls("http://localhost:3000", emptyList())
        assertEquals(listOf("http://localhost:3000", BuildConfig.DEFAULT_BASE_URL), withDefault)
    }
}
