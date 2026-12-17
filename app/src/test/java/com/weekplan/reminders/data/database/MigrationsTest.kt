package com.weekplan.reminders.data.database

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.verify

class MigrationsTest {

    @Mock
    private lateinit var db: SupportSQLiteDatabase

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
    fun `MIGRATION_1_2 creates chat_messages table`() {
        assertEquals(1, MIGRATION_1_2.startVersion)
        assertEquals(2, MIGRATION_1_2.endVersion)

        MIGRATION_1_2.migrate(db)

        val sqlCaptor = argumentCaptor<String>()
        verify(db).execSQL(sqlCaptor.capture())
        val sql = sqlCaptor.firstValue
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS `chat_messages`"))
        assertTrue(sql.contains("`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"))
        assertTrue(sql.contains("`role` TEXT NOT NULL"))
        assertTrue(sql.contains("`content` TEXT NOT NULL"))
        assertTrue(sql.contains("`createdAt` INTEGER NOT NULL"))
    }
}
