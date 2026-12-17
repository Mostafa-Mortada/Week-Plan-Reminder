package com.weekplan.reminders.assistant

import com.weekplan.reminders.assistant.llm.LlmClient
import com.weekplan.reminders.assistant.llm.LlmException
import com.weekplan.reminders.assistant.llm.LlmMessage
import com.weekplan.reminders.assistant.llm.LlmReply
import com.weekplan.reminders.assistant.llm.LlmRole
import com.weekplan.reminders.assistant.llm.ToolCall
import com.weekplan.reminders.assistant.llm.ToolSpec
import com.weekplan.reminders.assistant.tools.PlannerTools
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class AssistantAgentTest {

    @Mock
    private lateinit var llm: LlmClient

    @Mock
    private lateinit var tools: PlannerTools

    private lateinit var closeable: AutoCloseable
    private lateinit var agent: AssistantAgent

    private val dummySpecs = listOf(ToolSpec("list_events", "List", JSONObject()))

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        whenever(tools.specs).thenReturn(dummySpecs)
        agent = AssistantAgent(llm, tools, maxSteps = 2)
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    @Test
    fun `respond returns direct reply when model requests no tools`() = runTest {
        val history = listOf(LlmMessage(LlmRole.USER, "Hello"))
        whenever(llm.chat(any(), eq(dummySpecs))).thenReturn(
            LlmReply("Hi there!", emptyList(), """{"role":"assistant","content":"Hi there!"}"""),
        )

        val result = agent.respond("SYS", history)

        assertEquals("Hi there!", result)
        val messagesCaptor = argumentCaptor<List<LlmMessage>>()
        verify(llm).chat(messagesCaptor.capture(), eq(dummySpecs))
        assertEquals(
            listOf(LlmMessage(LlmRole.SYSTEM, "SYS"), LlmMessage(LlmRole.USER, "Hello")),
            messagesCaptor.firstValue,
        )
    }

    @Test
    fun `respond loops through tool calls and replays rawJson and tool output`() = runTest {
        val call = ToolCall("call_1", "list_events", """{"from_date":"2026-12-16"}""")
        val rawAssistant = """{"role":"assistant","tool_calls":[{"id":"call_1"}]}"""
        whenever(tools.execute(call)).thenReturn("""{"count":0,"events":[]}""")
        whenever(llm.chat(any(), eq(dummySpecs)))
            .thenReturn(LlmReply("", listOf(call), rawAssistant))
            .thenReturn(LlmReply("Your day is free.", emptyList(), """{"role":"assistant","content":"Your day is free."}"""))

        val result = agent.respond("SYS", listOf(LlmMessage(LlmRole.USER, "What's today?")))

        assertEquals("Your day is free.", result)
        verify(tools).execute(call)
        val captor = argumentCaptor<List<LlmMessage>>()
        verify(llm, times(2)).chat(captor.capture(), eq(dummySpecs))
        val secondConversation = captor.secondValue
        assertEquals(4, secondConversation.size)
        assertEquals(LlmMessage(LlmRole.ASSISTANT, rawJson = rawAssistant), secondConversation[2])
        assertEquals(
            LlmMessage(LlmRole.TOOL, content = """{"count":0,"events":[]}""", toolCallId = "call_1", toolName = "list_events"),
            secondConversation[3],
        )
    }

    @Test
    fun `respond performs final tool-less call when maxSteps is reached`() = runTest {
        val call = ToolCall("c1", "list_events", "{}")
        whenever(tools.execute(call)).thenReturn("{}")
        whenever(llm.chat(any(), eq(dummySpecs)))
            .thenReturn(LlmReply("", listOf(call), "{}"))
            .thenReturn(LlmReply("", listOf(call), "{}"))
        whenever(llm.chat(any(), eq(emptyList())))
            .thenReturn(LlmReply("Summary after step limit", emptyList(), "{}"))

        val result = agent.respond("SYS", listOf(LlmMessage(LlmRole.USER, "Hi")))

        assertEquals("Summary after step limit", result)
        verify(llm).chat(any(), eq(emptyList()))
    }

    @Test(expected = LlmException.BadResponse::class)
    fun `respond throws BadResponse if final fallback after maxSteps is blank`() = runTest {
        val call = ToolCall("c1", "list_events", "{}")
        whenever(tools.execute(call)).thenReturn("{}")
        whenever(llm.chat(any(), eq(dummySpecs)))
            .thenReturn(LlmReply("", listOf(call), "{}"))
            .thenReturn(LlmReply("", listOf(call), "{}"))
        whenever(llm.chat(any(), eq(emptyList())))
            .thenReturn(LlmReply("   ", emptyList(), "{}"))

        agent.respond("SYS", listOf(LlmMessage(LlmRole.USER, "Hi")))
    }
}
