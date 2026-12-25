package by.schoolbypro.ui.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Regression test for the home-screen state race: a snapshot computed off the
 * main thread must never overwrite a newer state (e.g. `isSyncing` cleared by
 * a finished refresh) when it is published back.
 */
class StateFlowRecomputeTest {

    private data class Snapshot(val isSyncing: Boolean, val label: String)

    @Test
    fun `recomputed update preserves state changed during compute`() = runTest {
        val flow = MutableStateFlow(Snapshot(isSyncing = true, label = "initial"))
        var computations = 0

        flow.updateWithRecompute { current ->
            computations++
            if (computations == 1) {
                // The refresh finishes while the background computation based on
                // the stale snapshot is still running.
                flow.value = flow.value.copy(isSyncing = false)
            }
            current.copy(label = "computed")
        }

        // First result was based on the stale snapshot and must be discarded;
        // the recomputation against the newer snapshot wins.
        assertEquals(2, computations)
        assertFalse(flow.value.isSyncing)
        assertEquals("computed", flow.value.label)
    }
}
