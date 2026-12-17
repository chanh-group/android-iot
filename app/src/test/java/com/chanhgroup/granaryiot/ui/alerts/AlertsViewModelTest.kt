package com.chanhgroup.granaryiot.ui.alerts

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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AlertsViewModelTest {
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
    fun `loads alerts across authorized nodes and filters by severity`() = runTest {
        val vm = AlertsViewModel(repository = FakeGranaryRepository())
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.visibleItems.size)
        vm.selectSeverity(AlertSeverityFilter.ERROR)
        assertEquals(0, vm.uiState.value.visibleItems.size)
        vm.selectSeverity(AlertSeverityFilter.WARNING)
        assertEquals(1, vm.uiState.value.visibleItems.size)
    }
}
