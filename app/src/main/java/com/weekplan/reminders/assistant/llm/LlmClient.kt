package com.weekplan.reminders.assistant.llm

/** Who said a message. Wire names match the OpenAI-style "role" field Gemini expects. */
enum class LlmRole(val wireName: String) {
    SYSTEM("system"),
    USER("user"),
    ASSISTANT("assistant"),
    TOOL("tool"),
}

/**
 * One message sent to the model. Normal chat turns only use [role] and [content].
 * - A tool result also sets [toolCallId] and [toolName].
 * - An assistant turn that asked for tools is replayed from [rawJson], exactly as the model sent it.
 *   Gemini 3 hides a "thought signature" in there and rejects the next request without it.
 */
data class LlmMessage(
    val role: LlmRole,
    val content: String? = null,
    val toolCallId: String? = null,
    val toolName: String? = null,
    val rawJson: String? = null,
)

/** The model asking the app to run a tool. [arguments] is the raw JSON text the model wrote. */
data class ToolCall(val id: String, val name: String, val arguments: String)

/** [text] may be empty when the model only asked for tools. [rawJson] is the full assistant message. */
data class LlmReply(val text: String, val toolCalls: List<ToolCall>, val rawJson: String)

/** Everything that can go wrong talking to a model, in a form the UI can explain. */
sealed class LlmException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class MissingApiKey : LlmException("GEMINI_API_KEY is empty")
    class Network(cause: Throwable) : LlmException("Network error: ${cause.message}", cause)
    class RateLimited : LlmException("Rate limit reached (HTTP 429)")
    class Api(val code: Int, detail: String) : LlmException("Gemini returned HTTP $code: $detail")
    class BadResponse(detail: String, cause: Throwable? = null) :
        LlmException("Unreadable model response: $detail", cause)
}

interface LlmClient {
    /** Sends the whole conversation (system prompt first) and returns the model's reply. */
    suspend fun chat(messages: List<LlmMessage>, tools: List<ToolSpec> = emptyList()): LlmReply
}