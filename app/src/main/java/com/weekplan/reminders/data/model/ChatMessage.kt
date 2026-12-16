package com.weekplan.reminders.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One visible chat bubble. Only user text and final assistant replies are stored. */
@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val role: ChatRole,
    val content: String,
    val createdAt: Long,
)