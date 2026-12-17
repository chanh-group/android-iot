package com.chanhgroup.granaryiot.ui.nodes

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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NodesViewModelTest {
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
    fun `loads dashboard nodes with presence and latest telemetry`() = runTest {
        val vm = NodesViewModel(
            repository = FakeGranaryRepository(),
            autoPollIntervalMs = 0L,
        )
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.loading)
        assertEquals(1, state.nodes.size)
        assertEquals("node-01", state.nodes[0].node.nodeId)
        assertEquals(true, state.nodes[0].presence?.online)
        assertEquals(68.5, state.nodes[0].latestTelemetry?.humidityPct ?: 0.0, 0.01)
    }
}
