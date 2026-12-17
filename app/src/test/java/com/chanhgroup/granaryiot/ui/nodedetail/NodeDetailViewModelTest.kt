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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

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
}
