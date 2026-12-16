package com.weekplan.reminders.assistant.llm

import com.weekplan.reminders.BuildConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Talks to Gemini through its OpenAI-compatible endpoint (same one as Lab 07).
 * The key comes from local.properties via BuildConfig; it is never logged.
 */
class GeminiClient(
    private val apiKey: String = BuildConfig.GEMINI_API_KEY,
    private val model: String = MODEL,
    private val http: OkHttpClient = sharedHttpClient,
) : LlmClient {

    override suspend fun chat(messages: List<LlmMessage>, tools: List<ToolSpec>): LlmReply {
        if (apiKey.isBlank()) throw LlmException.MissingApiKey()

        val payload = JSONObject()
            .put("model", model)
            .put("messages", JSONArray().also { array -> messages.forEach { array.put(it.toJson()) } })
        if (tools.isNotEmpty()) {
            payload.put("tools", JSONArray().also { array -> tools.forEach { array.put(it.toJson()) } })
        }

        val request = Request.Builder()
            .url(ENDPOINT)
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(JSON))
            .build()

        return parseReply(http.newCall(request).awaitRaw())
    }

    private fun LlmMessage.toJson(): JSONObject = when {
        // Replay the model's own message untouched (keeps Gemini's thought signatures).
        rawJson != null -> JSONObject(rawJson)
        role == LlmRole.TOOL -> JSONObject()
            .put("role", "tool")
            .put("tool_call_id", toolCallId)
            .put("name", toolName)
            .put("content", content.orEmpty())
        else -> JSONObject().put("role", role.wireName).put("content", content.orEmpty())
    }

    private fun ToolSpec.toJson(): JSONObject = JSONObject()
        .put("type", "function")
        .put(
            "function",
            JSONObject().put("name", name).put("description", description).put("parameters", parameters),
        )

    private fun parseReply(raw: RawResponse): LlmReply {
        if (raw.code == 429) throw LlmException.RateLimited()
        if (raw.code !in 200..299) throw LlmException.Api(raw.code, errorDetail(raw.body))

        try {
            val message = JSONObject(raw.body)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
            // org.json turns JSON null into the string "null", so check explicitly.
            val text = if (message.isNull("content")) "" else message.getString("content").trim()
            val calls = parseToolCalls(message)
            if (text.isEmpty() && calls.isEmpty()) throw LlmException.BadResponse("empty reply")
            return LlmReply(text, calls, message.toString())
        } catch (e: JSONException) {
            throw LlmException.BadResponse(raw.body.take(200), e)
        }
    }

    private fun parseToolCalls(message: JSONObject): List<ToolCall> {
        val array = message.optJSONArray("tool_calls") ?: return emptyList()
        return (0 until array.length()).map { i ->
            val call = array.getJSONObject(i)
            val function = call.getJSONObject("function")
            ToolCall(
                id = call.optString("id").ifBlank { "call_$i" },
                name = function.getString("name"),
                arguments = function.optString("arguments").ifBlank { "{}" },
            )
        }
    }

    /** Errors arrive as {"error":{...}} or, on this endpoint, sometimes wrapped as [{"error":{...}}]. */
    private fun errorDetail(body: String): String = runCatching {
        val text = body.trim()
        val obj = if (text.startsWith("[")) JSONArray(text).getJSONObject(0) else JSONObject(text)
        obj.getJSONObject("error").getString("message")
    }.getOrDefault(body.take(200))

    private class RawResponse(val code: Int, val body: String)

    /** Suspends until the call finishes; cancelling the coroutine cancels the HTTP call. */
    private suspend fun Call.awaitRaw(): RawResponse = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(LlmException.Network(e))
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    try {
                        val raw = RawResponse(it.code, it.body?.string().orEmpty())
                        if (cont.isActive) cont.resume(raw)
                    } catch (e: IOException) {
                        if (cont.isActive) cont.resumeWithException(LlmException.Network(e))
                    }
                }
            }
        })
    }

    companion object {
        const val MODEL = "gemini-3.5-flash-lite"
        private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
        private val JSON = "application/json; charset=utf-8".toMediaType()

        internal val sharedHttpClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .build()
    }
}