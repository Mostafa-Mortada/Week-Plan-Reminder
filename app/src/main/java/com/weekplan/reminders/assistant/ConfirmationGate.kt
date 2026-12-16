package com.weekplan.reminders.assistant

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PendingKind { UPDATE, DELETE }

/** A change the model wants to make, shown to the user for approval before it runs. */
data class PendingAction(
    val kind: PendingKind,
    val eventTitle: String,
    val details: List<String>,
)

interface ActionConfirmer {
    /** Suspends until the user answers. Returns true only if they approved. */
    suspend fun confirm(action: PendingAction): Boolean
}

/**
 * Bridges the agent loop and the UI. The loop calls [confirm] and waits; the screen shows [pending]
 * and calls [resolve] when the user taps Confirm or Cancel. Tools run one at a time, so one pending
 * action at a time is enough.
 */
class ConfirmationGate : ActionConfirmer {

    private val _pending = MutableStateFlow<PendingAction?>(null)
    val pending: StateFlow<PendingAction?> = _pending.asStateFlow()

    private var answer: CompletableDeferred<Boolean>? = null

    override suspend fun confirm(action: PendingAction): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        answer = deferred
        _pending.value = action
        try {
            return deferred.await()
        } finally {
            _pending.value = null
            answer = null
        }
    }

    fun resolve(approved: Boolean) {
        answer?.complete(approved)
    }
}