package com.weekplan.reminders.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.weekplan.reminders.data.model.ChatMessage
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {

    @Insert
    suspend fun insert(message: ChatMessage): Long

    @Query("SELECT * FROM chat_messages ORDER BY id ASC")
    fun observeAll(): Flow<List<ChatMessage>>

    /** The newest [limit] messages, returned oldest-first so they can be sent to the model as-is. */
    @Query("SELECT * FROM (SELECT * FROM chat_messages ORDER BY id DESC LIMIT :limit) ORDER BY id ASC")
    suspend fun getRecent(limit: Int): List<ChatMessage>

    @Query("DELETE FROM chat_messages WHERE id NOT IN (SELECT id FROM chat_messages ORDER BY id DESC LIMIT :keep)")
    suspend fun prune(keep: Int)

    @Query("DELETE FROM chat_messages")
    suspend fun clear()
}