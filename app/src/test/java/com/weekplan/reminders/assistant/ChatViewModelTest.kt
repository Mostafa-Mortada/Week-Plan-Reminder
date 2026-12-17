package com.weekplan.reminders.assistant

import com.weekplan.reminders.MainDispatcherRule
import com.weekplan.reminders.assistant.llm.LlmClient
import com.weekplan.reminders.assistant.llm.LlmException
import com.weekplan.reminders.assistant.llm.LlmMessage
import com.weekplan.reminders.assistant.llm.LlmReply
import com.weekplan.reminders.assistant.llm.LlmRole
import com.weekplan.reminders.assistant.llm.ToolSpec
import com.weekplan.reminders.data.model.ChatMessage
import com.weekplan.reminders.data.model.ChatRole
import com.weekplan.reminders.data.repository.ChatRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Mock
    private lateinit var chats: ChatRepository

    @Mock
    private lateinit var agent: AssistantAgent

    private lateinit var closeable: AutoCloseable
    private lateinit var gate: ConfirmationGate
    private lateinit var storedMessages: MutableStateFlow<List<ChatMessage>>
    private val fixedNow = ZonedDateTime.of(2026, 12, 16, 14, 0, 0, 0, ZoneId.of("UTC"))

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        gate = ConfirmationGate()
        storedMessages = MutableStateFlow(emptyList())
        whenever(chats.messages).thenReturn(storedMessages)
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    private fun createViewModel() = ChatViewModel(chats, agent, gate) { fixedNow }

    @Test
    fun `send ignores blank text without calling repository`() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

        vm.send("   \n  ")
        runCurrent()

        verify(chats, never()).add(any(), any())
    }

    @Test
    fun `send trims text, drops leading assistant messages, saves reply, and toggles isSending`() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

        whenever(chats.recent()).thenReturn(
            listOf(
                ChatMessage(1L, ChatRole.ASSISTANT, "Stale assistant greeting", 1L),
                ChatMessage(2L, ChatRole.USER, "hello", 2L),
            ),
        )
        whenever(agent.respond(eq(SystemPrompt.build(fixedNow)), eq(listOf(LlmMessage(LlmRole.USER, "hello")))))
            .thenReturn("Hi!")

        vm.send("  hello  ")
        runCurrent()

        verify(chats).add(ChatRole.USER, "hello")
        verify(chats).add(ChatRole.ASSISTANT, "Hi!")
        assertFalse(vm.state.value.isSending)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `send maps all LlmException subtypes and generic Exception to ChatError`() = runTest(mainDispatcherRule.testDispatcher) {
        val cases = listOf(
            LlmException.MissingApiKey() to ChatError.NO_KEY,
            LlmException.Network(IOException("down")) to ChatError.NETWORK,
            LlmException.RateLimited() to ChatError.RATE_LIMITED,
            LlmException.Api(500, "err") to ChatError.API,
            LlmException.BadResponse("bad") to ChatError.BAD_RESPONSE,
            RuntimeException("boom") to ChatError.UNKNOWN,
        )

        for ((ex, expectedError) in cases) {
            val localChats: ChatRepository = mock()
            val localAgent: AssistantAgent = mock()
            whenever(localChats.messages).thenReturn(MutableStateFlow(emptyList()))
            whenever(localChats.recent()).thenReturn(listOf(ChatMessage(1L, ChatRole.USER, "hi", 1L)))
            whenever(localAgent.respond(any(), any())).thenAnswer { throw ex }

            val vm = ChatViewModel(localChats, localAgent, ConfirmationGate()) { fixedNow }
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

            vm.send("hi")
            runCurrent()

            assertEquals(expectedError, vm.state.value.error)
            assertFalse(vm.state.value.isSending)
        }
    }

    @Test
    fun `retry requests reply only when last message is from USER`() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

        whenever(chats.recent(1)).thenReturn(listOf(ChatMessage(2L, ChatRole.ASSISTANT, "Already replied", 2L)))
        vm.retry()
        runCurrent()
        verify(agent, never()).respond(any(), any())

        whenever(chats.recent(1)).thenReturn(listOf(ChatMessage(3L, ChatRole.USER, "Retry me", 3L)))
        whenever(chats.recent()).thenReturn(listOf(ChatMessage(3L, ChatRole.USER, "Retry me", 3L)))
        whenever(agent.respond(any(), any())).thenReturn("Retried!")
        vm.retry()
        runCurrent()
        verify(chats).add(ChatRole.ASSISTANT, "Retried!")
    }

    @Test
    fun `confirmPending and declinePending resolve ConfirmationGate pending action`() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

        val action = PendingAction(PendingKind.DELETE, "Gym", listOf("2026-12-16 18:00–19:00"))
        val approved = async { gate.confirm(action) }
        runCurrent()
        assertEquals(action, vm.state.value.pending)

        vm.confirmPending()
        runCurrent()
        assertTrue(approved.await())
        assertNull(vm.state.value.pending)

        val declined = async { gate.confirm(action) }
        runCurrent()
        vm.declinePending()
        runCurrent()
        assertFalse(declined.await())
    }

    @Test
    fun `clearHistory clears when idle`() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

        vm.clearHistory()
        runCurrent()
        verify(chats).clear()
    }

    @Test
    fun `clearHistory does nothing while send is in progress`() = runTest(mainDispatcherRule.testDispatcher) {
        val gateForAgent = ConfirmationGate()
        whenever(chats.recent()).thenReturn(listOf(ChatMessage(1L, ChatRole.USER, "go", 1L)))

        // Real AssistantAgent with suspending LlmClient lets us pause mid-send cleanly:
        val fakeLlm = object : LlmClient {
            override suspend fun chat(
                messages: List<LlmMessage>,
                tools: List<ToolSpec>,
            ): LlmReply {
                gateForAgent.confirm(PendingAction(PendingKind.UPDATE, "Pause", emptyList()))
                return LlmReply("ok", emptyList(), "{}")
            }
        }
        val realAgent = AssistantAgent(fakeLlm, mock())
        val vm = ChatViewModel(chats, realAgent, gate) { fixedNow }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

        vm.send("hello")
        runCurrent()
        assertTrue(vm.state.value.isSending)

        vm.clearHistory()
        runCurrent()
        verify(chats, never()).clear()

        gateForAgent.resolve(true)
        runCurrent()
        assertFalse(vm.state.value.isSending)
    }
}
