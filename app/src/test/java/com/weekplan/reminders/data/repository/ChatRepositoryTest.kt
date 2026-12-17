package com.weekplan.reminders.data.repository

import com.weekplan.reminders.data.dao.ChatDao
import com.weekplan.reminders.data.model.ChatMessage
import com.weekplan.reminders.data.model.ChatRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class ChatRepositoryTest {

    @Mock
    private lateinit var dao: ChatDao

    @InjectMocks
    private lateinit var repository: ChatRepository

    private lateinit var closeable: AutoCloseable

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    @Test
    fun `messages exposes dao observeAll flow`() = runTest {
        val items = listOf(ChatMessage(1L, ChatRole.USER, "hi", 100L))
        whenever(dao.observeAll()).thenReturn(flowOf(items))
        val repo = ChatRepository(dao)

        assertEquals(items, repo.messages.first())
    }

    @Test
    fun `add inserts message then prunes to MAX_STORED`() = runTest {
        repository.add(ChatRole.USER, "Plan tomorrow")

        val captor = argumentCaptor<ChatMessage>()
        inOrder(dao) {
            verify(dao).insert(captor.capture())
            verify(dao).prune(ChatRepository.MAX_STORED)
        }
        assertEquals(ChatRole.USER, captor.firstValue.role)
        assertEquals("Plan tomorrow", captor.firstValue.content)
    }

    @Test
    fun `recent delegates with default CONTEXT_LIMIT and custom limit`() = runTest {
        repository.recent()
        verify(dao).getRecent(ChatRepository.CONTEXT_LIMIT)

        repository.recent(5)
        verify(dao).getRecent(5)
    }

    @Test
    fun `clear delegates to dao`() = runTest {
        repository.clear()
        verify(dao).clear()
    }
}
