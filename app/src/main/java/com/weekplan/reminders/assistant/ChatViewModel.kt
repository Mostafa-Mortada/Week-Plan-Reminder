package com.weekplan.reminders.assistant

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.weekplan.reminders.assistant.llm.LlmClient
import com.weekplan.reminders.assistant.llm.LlmException
import com.weekplan.reminders.assistant.llm.LlmMessage
import com.weekplan.reminders.assistant.llm.LlmRole
import com.weekplan.reminders.assistant.tools.PlannerTools
import com.weekplan.reminders.data.model.ChatMessage
import com.weekplan.reminders.data.model.ChatRole
import com.weekplan.reminders.data.repository.ChatRepository
import com.weekplan.reminders.data.repository.EventRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

/** What went wrong, without any Android strings: the fragment decides how to word it. */
enum class ChatError { NO_KEY, NETWORK, RATE_LIMITED, API, BAD_RESPONSE, UNKNOWN }

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isSending: Boolean = false,
    val error: ChatError? = null,
    val pending: PendingAction? = null,
    val voiceLocale: VoiceLocale = VoiceLocale.ENGLISH,
)

class ChatViewModel(
    private val chats: ChatRepository,
    private val agent: AssistantAgent,
    private val gate: ConfirmationGate,
    private val clockNow: () -> ZonedDateTime = { ZonedDateTime.now() },
) : ViewModel() {

    private val sending = MutableStateFlow(false)
    private val error = MutableStateFlow<ChatError?>(null)
    private val voiceLocale = MutableStateFlow(VoiceLocale.ENGLISH)

    val state: StateFlow<ChatUiState> =
        combine(
            combine(chats.messages, sending, error, gate.pending) { messages, isSending, err, pending ->
                ChatUiState(messages, isSending, err, pending)
            },
            voiceLocale,
        ) { base, locale ->
            base.copy(voiceLocale = locale)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatUiState())

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        launchSending {
            chats.add(ChatRole.USER, trimmed)
            requestReply()
        }
    }

    /** Asks again for the last user message when its reply failed. */
    fun retry() = launchSending {
        if (chats.recent(1).lastOrNull()?.role == ChatRole.USER) requestReply()
    }

    fun confirmPending() = gate.resolve(true)

    fun declinePending() = gate.resolve(false)

    fun clearHistory() {
        if (sending.value) return
        error.value = null
        viewModelScope.launch { chats.clear() }
    }

    fun toggleVoiceLocale() {
        voiceLocale.value = voiceLocale.value.toggle()
    }

    private suspend fun requestReply() {
        // The window can start mid-conversation; the model should not begin with its own reply.
        val history = chats.recent()
            .dropWhile { it.role == ChatRole.ASSISTANT }
            .map { LlmMessage(it.role.toLlmRole(), it.content) }
        val reply = agent.respond(SystemPrompt.build(clockNow()), history)
        chats.add(ChatRole.ASSISTANT, reply)
    }

    private fun launchSending(block: suspend () -> Unit) {
        if (sending.value) return
        sending.value = true
        error.value = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: LlmException) {
                Log.w(TAG, e.message ?: "LLM error")
                error.value = e.toChatError()
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected chat error", e)
                error.value = ChatError.UNKNOWN
            } finally {
                sending.value = false
            }
        }
    }

    private fun ChatRole.toLlmRole(): LlmRole = when (this) {
        ChatRole.USER -> LlmRole.USER
        ChatRole.ASSISTANT -> LlmRole.ASSISTANT
    }

    private fun LlmException.toChatError(): ChatError = when (this) {
        is LlmException.MissingApiKey -> ChatError.NO_KEY
        is LlmException.Network -> ChatError.NETWORK
        is LlmException.RateLimited -> ChatError.RATE_LIMITED
        is LlmException.Api -> ChatError.API
        is LlmException.BadResponse -> ChatError.BAD_RESPONSE
    }

    class Factory(
        private val chats: ChatRepository,
        private val llm: LlmClient,
        private val events: EventRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val gate = ConfirmationGate()
            val agent = AssistantAgent(llm, PlannerTools(events, gate))
            return ChatViewModel(chats, agent, gate) as T
        }
    }

    private companion object {
        const val TAG = "Assistant"
    }
}