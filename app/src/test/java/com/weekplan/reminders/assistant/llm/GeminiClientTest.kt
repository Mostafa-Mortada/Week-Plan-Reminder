package com.weekplan.reminders.assistant.llm

import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException

class GeminiClientTest {

    @Mock
    private lateinit var http: OkHttpClient

    @Mock
    private lateinit var call: Call

    private lateinit var closeable: AutoCloseable

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        whenever(http.newCall(any())).thenReturn(call)
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    private fun enqueueResponse(code: Int, body: String) {
        doAnswer { invocation ->
            val callback = invocation.getArgument<Callback>(0)
            val req = Request.Builder().url("https://example.com").build()
            val response = Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
            callback.onResponse(call, response)
            null
        }.whenever(call).enqueue(any())
    }

    @Test(expected = LlmException.MissingApiKey::class)
    fun `chat throws MissingApiKey when key is blank without HTTP call`() = runTest {
        val client = GeminiClient(apiKey = "   ", http = http)
        try {
            client.chat(listOf(LlmMessage(LlmRole.USER, "hi")))
        } finally {
            verify(http, never()).newCall(any())
        }
    }

    @Test
    fun `chat serializes auth header, messages, rawJson, tool messages, and parses reply`() = runTest {
        val responseJson = """
            {
              "choices": [{
                "message": {
                  "role": "assistant",
                  "content": "  Done!  "
                }
              }]
            }
        """.trimIndent()
        enqueueResponse(200, responseJson)

        val client = GeminiClient(apiKey = "secret-key", model = "test-model", http = http)
        val specs = listOf(ToolSpec("list_events", "Lists events", objectSchema(listOf("from_date"), "from_date" to stringParam("date"))))
        val rawAssistant = """{"role":"assistant","tool_calls":[{"id":"c1","type":"function","function":{"name":"list_events","arguments":"{}"}}],"extra":"sig"}"""
        val messages = listOf(
            LlmMessage(LlmRole.SYSTEM, "Sys"),
            LlmMessage(LlmRole.USER, "Hi"),
            LlmMessage(LlmRole.ASSISTANT, rawJson = rawAssistant),
            LlmMessage(LlmRole.TOOL, content = "{}", toolCallId = "c1", toolName = "list_events"),
        )

        val reply = client.chat(messages, specs)

        assertEquals("Done!", reply.text)
        assertTrue(reply.toolCalls.isEmpty())

        val reqCaptor = argumentCaptor<Request>()
        verify(http).newCall(reqCaptor.capture())
        val request = reqCaptor.firstValue
        assertEquals("Bearer secret-key", request.header("Authorization"))

        val buf = Buffer()
        request.body!!.writeTo(buf)
        val payload = JSONObject(buf.readUtf8())
        assertEquals("test-model", payload.getString("model"))
        assertEquals(4, payload.getJSONArray("messages").length())
        assertEquals("sig", payload.getJSONArray("messages").getJSONObject(2).getString("extra"))
        assertEquals("tool", payload.getJSONArray("messages").getJSONObject(3).getString("role"))
        assertEquals("c1", payload.getJSONArray("messages").getJSONObject(3).getString("tool_call_id"))
        assertEquals(1, payload.getJSONArray("tools").length())
    }

    @Test
    fun `chat parses tool calls and falls back on missing id and blank arguments`() = runTest {
        val responseJson = """
            {
              "choices": [{
                "message": {
                  "role": "assistant",
                  "content": null,
                  "tool_calls": [{
                    "type": "function",
                    "function": {"name": "list_events", "arguments": ""}
                  }]
                }
              }]
            }
        """.trimIndent()
        enqueueResponse(200, responseJson)

        val client = GeminiClient(apiKey = "key", http = http)
        val reply = client.chat(listOf(LlmMessage(LlmRole.USER, "hi")))

        assertEquals("", reply.text)
        assertEquals(1, reply.toolCalls.size)
        assertEquals(ToolCall("call_0", "list_events", "{}"), reply.toolCalls[0])
    }

    @Test(expected = LlmException.RateLimited::class)
    fun `chat maps HTTP 429 to RateLimited`() = runTest {
        enqueueResponse(429, "{}")
        GeminiClient(apiKey = "key", http = http).chat(listOf(LlmMessage(LlmRole.USER, "hi")))
    }

    @Test
    fun `chat maps HTTP error object and array to Api exception`() = runTest {
        enqueueResponse(400, """{"error":{"message":"Bad model"}}""")
        val client = GeminiClient(apiKey = "key", http = http)

        val ex1 = runCatching { client.chat(listOf(LlmMessage(LlmRole.USER, "hi"))) }.exceptionOrNull() as LlmException.Api
        assertEquals(400, ex1.code)
        assertTrue(ex1.message!!.contains("Bad model"))

        enqueueResponse(500, """[{"error":{"message":"Overloaded"}}]""")
        val ex2 = runCatching { client.chat(listOf(LlmMessage(LlmRole.USER, "hi"))) }.exceptionOrNull() as LlmException.Api
        assertEquals(500, ex2.code)
        assertTrue(ex2.message!!.contains("Overloaded"))
    }

    @Test(expected = LlmException.BadResponse::class)
    fun `chat maps empty content without tool_calls to BadResponse`() = runTest {
        enqueueResponse(200, """{"choices":[{"message":{"role":"assistant","content":null}}]}""")
        GeminiClient(apiKey = "key", http = http).chat(listOf(LlmMessage(LlmRole.USER, "hi")))
    }

    @Test(expected = LlmException.BadResponse::class)
    fun `chat maps malformed JSON to BadResponse`() = runTest {
        enqueueResponse(200, "not-json")
        GeminiClient(apiKey = "key", http = http).chat(listOf(LlmMessage(LlmRole.USER, "hi")))
    }

    @Test(expected = LlmException.Network::class)
    fun `chat maps IOException failure to Network`() = runTest {
        doAnswer { invocation ->
            val callback = invocation.getArgument<Callback>(0)
            callback.onFailure(call, IOException("timeout"))
            null
        }.whenever(call).enqueue(any())

        GeminiClient(apiKey = "key", http = http).chat(listOf(LlmMessage(LlmRole.USER, "hi")))
    }
}
