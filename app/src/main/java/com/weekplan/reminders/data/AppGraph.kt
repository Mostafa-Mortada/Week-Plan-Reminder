package com.weekplan.reminders.data

import android.content.Context
import androidx.room.Room
import com.weekplan.reminders.assistant.llm.GeminiClient
import com.weekplan.reminders.assistant.llm.LlmClient
import com.weekplan.reminders.data.dao.EventDao
import com.weekplan.reminders.data.database.AppDatabase
import com.weekplan.reminders.data.database.MIGRATION_1_2
import com.weekplan.reminders.data.repository.ChatRepository
import com.weekplan.reminders.data.repository.EventRepository
import com.weekplan.reminders.data.repository.RoomEventRepository

object AppGraph {
    @Volatile
    private var database: AppDatabase? = null

    @Volatile
    private var repository: EventRepository? = null

    @Volatile
    private var chats: ChatRepository? = null

    internal val eventDao: EventDao
        get() = checkNotNull(database).eventDao()

    val eventRepository: EventRepository
        get() = checkNotNull(repository) {
            "AppGraph.initialize(context) must be called before accessing eventRepository"
        }

    val chatRepository: ChatRepository
        get() = checkNotNull(chats) {
            "AppGraph.initialize(context) must be called before accessing chatRepository"
        }

    val llmClient: LlmClient by lazy { GeminiClient() }

    @Synchronized
    fun initialize(context: Context) {
        if (repository != null) return

        val appContext = context.applicationContext
        val db = Room.databaseBuilder(
            appContext,
            AppDatabase::class.java,
            "week_plan_reminders.db",
        )
            .addMigrations(MIGRATION_1_2)
            .build()
        database = db
        chats = ChatRepository(db.chatDao())
        repository = RoomEventRepository(db.eventDao(), db.settingsDao())
    }
}
