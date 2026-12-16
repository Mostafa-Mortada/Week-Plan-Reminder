package com.weekplan.reminders.assistant

import android.util.Log
import com.weekplan.reminders.assistant.llm.LlmClient
import com.weekplan.reminders.assistant.llm.LlmException
import com.weekplan.reminders.assistant.llm.LlmMessage
import com.weekplan.reminders.assistant.llm.LlmRole
import com.weekplan.reminders.assistant.tools.PlannerTools

/**
 * The agent loop: ask the model, run any tools it requests, send the results back, repeat.
 * Tool turns live only inside one call; the chat history stores just the final text.
 */
class AssistantAgent(
    private val llm: LlmClient,
    private val tools: PlannerTools,
    private val maxSteps: Int = MAX_STEPS,
) {

    suspend fun respond(systemPrompt: String, history: List<LlmMessage>): String {
        val conversation = ArrayList<LlmMessage>(history.size + 1)
        conversation.add(LlmMessage(LlmRole.SYSTEM, systemPrompt))
        conversation.addAll(history)

        repeat(maxSteps) {
            val reply = llm.chat(conversation, tools.specs)
            if (reply.toolCalls.isEmpty()) return reply.text

            // Replay the model's own message, then answer every call it made.
            conversation.add(LlmMessage(LlmRole.ASSISTANT, rawJson = reply.rawJson))
            for (call in reply.toolCalls) {
                Log.d(TAG, "tool ${call.name} ${call.arguments}")
                val result = tools.execute(call)
                conversation.add(
                    LlmMessage(LlmRole.TOOL, content = result, toolCallId = call.id, toolName = call.name),
                )
            }
        }

        // Out of steps: no more tools, the model must answer with what it has.
        return llm.chat(conversation).text.ifBlank { throw LlmException.BadResponse("no final answer") }
    }

    private companion object {
        const val TAG = "Assistant"
        const val MAX_STEPS = 5
    }
}