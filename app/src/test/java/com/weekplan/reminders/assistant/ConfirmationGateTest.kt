package com.weekplan.reminders.assistant

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConfirmationGateTest {

    private val sampleAction = PendingAction(
        kind = PendingKind.UPDATE,
        eventTitle = "Study session",
        details = listOf("Time: 10:00–11:00 → 11:00–12:00"),
    )

    @Test
    fun `confirm exposes pending action, resolves true, and clears pending`() = runTest {
        val gate = ConfirmationGate()
        assertNull(gate.pending.value)

        val decision = async { gate.confirm(sampleAction) }
        runCurrent()

        assertEquals(sampleAction, gate.pending.value)
        gate.resolve(true)
        assertTrue(decision.await())
        assertNull(gate.pending.value)
    }

    @Test
    fun `confirm returns false when resolved false and clears pending`() = runTest {
        val gate = ConfirmationGate()
        val decision = async { gate.confirm(sampleAction) }
        runCurrent()

        gate.resolve(false)
        assertFalse(decision.await())
        assertNull(gate.pending.value)
    }

    @Test
    fun `cancelling awaiting coroutine clears pending action`() = runTest {
        val gate = ConfirmationGate()
        val job = launch { gate.confirm(sampleAction) }
        runCurrent()
        assertEquals(sampleAction, gate.pending.value)

        job.cancel()
        runCurrent()
        assertNull(gate.pending.value)
    }
}
