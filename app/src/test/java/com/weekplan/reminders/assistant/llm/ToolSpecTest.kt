package com.weekplan.reminders.assistant.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolSpecTest {

    @Test
    fun `param and schema builders produce expected JSON structures`() {
        val str = stringParam("A name")
        assertEquals("string", str.getString("type"))
        assertEquals("A name", str.getString("description"))

        val intParam = integerParam("Minutes")
        assertEquals("integer", intParam.getString("type"))
        assertEquals("Minutes", intParam.getString("description"))

        val enum = enumParam("Repeat", listOf("none", "daily"))
        assertEquals("string", enum.getString("type"))
        assertEquals("none", enum.getJSONArray("enum").getString(0))
        assertEquals("daily", enum.getJSONArray("enum").getString(1))

        val withRequired = objectSchema(
            listOf("title"),
            "title" to str,
            "minutes" to intParam,
        )
        assertEquals("object", withRequired.getString("type"))
        assertTrue(withRequired.getJSONObject("properties").has("title"))
        assertTrue(withRequired.getJSONObject("properties").has("minutes"))
        assertEquals(1, withRequired.getJSONArray("required").length())
        assertEquals("title", withRequired.getJSONArray("required").getString(0))

        val withoutRequired = objectSchema(emptyList(), "note" to str)
        assertFalse(withoutRequired.has("required"))
    }
}
