package com.weekplan.reminders.data.repository

import com.weekplan.reminders.data.dao.ChatDao
import com.weekplan.reminders.data.model.ChatMessage
import com.weekplan.reminders.data.model.ChatRole
import kotlinx.coroutines.flow.Flow

class ChatRepository(private val dao: ChatDao) {

    /** Full stored history, for the chat screen. */
    val messages: Flow<List<ChatMessage>> = dao.observeAll()

    suspend fun add(role: ChatRole, content: String) {
        dao.insert(ChatMessage(role = role, content = content, createdAt = System.currentTimeMillis()))
        dao.prune(MAX_STORED)
    }

    /** Only the last few messages go to the model, to save tokens. */
    suspend fun recent(limit: Int = CONTEXT_LIMIT): List<ChatMessage> = dao.getRecent(limit)

    suspend fun clear() = dao.clear()

    companion object {
        const val MAX_STORED = 200
        const val CONTEXT_LIMIT = 20
    }
}