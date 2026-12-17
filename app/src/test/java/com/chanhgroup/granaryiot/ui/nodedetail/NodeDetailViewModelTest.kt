package com.chanhgroup.granaryiot.ui.nodedetail

import com.chanhgroup.granaryiot.FakeGranaryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class NodeDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loads status and telemetry, sends control commands, and validates intervalSec`() = runTest {
        val vm = NodeDetailViewModel(
            nodeId = "node-01",
            repository = FakeGranaryRepository(),
            autoPollIntervalMs = 0L,
        )
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.telemetryAsc.size)
        assertEquals(true, vm.uiState.value.presence?.online)

        vm.sendFanManual(true)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.commandInFlight)
        assertTrue(vm.uiState.value.commandSuccess)

        vm.updateIntervalSec(3)
        assertFalse(vm.uiState.value.configSuccess)
        assertTrue(vm.uiState.value.configMessage?.contains("5 đến 30") == true)

        vm.updateIntervalSec(15)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.configSuccess)
        assertTrue(vm.uiState.value.configMessage?.contains("15s") == true)
    }

    @Test
    fun `validates custom date range against 6-month retention and 1-month span`() = runTest {
        val fixedNow = Instant.parse("2026-12-17T12:00:00Z")
        val vm = NodeDetailViewModel(
            nodeId = "node-01",
            repository = FakeGranaryRepository(),
            nowProvider = { fixedNow },
            autoPollIntervalMs = 0L,
        )
        advanceUntilIdle()

        // Older than 6 months -> rejected
        val tooOld = vm.selectCustomRange(
            from = Instant.parse("2026-05-01T00:00:00Z"),
            to = Instant.parse("2026-05-15T00:00:00Z"),
            label = "01/05–15/05",
        )
        assertNotNull(tooOld)

        // Longer than 1 calendar month -> rejected
        val tooLong = vm.selectCustomRange(
            from = Instant.parse("2026-10-01T00:00:00Z"),
            to = Instant.parse("2026-11-15T00:00:00Z"),
            label = "01/10–15/11",
        )
        assertNotNull(tooLong)

        // Valid 10-day range within last 6 months -> accepted
        val validErr = vm.selectCustomRange(
            from = Instant.parse("2026-12-01T00:00:00Z"),
            to = Instant.parse("2026-12-10T23:59:59Z"),
            label = "01/12–10/12",
        )
        advanceUntilIdle()
        assertNull(validErr)
        assertEquals("01/12–10/12", vm.uiState.value.customRange?.label)
    }
}
