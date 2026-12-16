package com.weekplan.reminders.assistant.llm

import org.json.JSONArray
import org.json.JSONObject

/** A function the model may call. [parameters] is a JSON Schema object. */
data class ToolSpec(val name: String, val description: String, val parameters: JSONObject)

fun stringParam(description: String): JSONObject =
    JSONObject().put("type", "string").put("description", description)

fun integerParam(description: String): JSONObject =
    JSONObject().put("type", "integer").put("description", description)

fun objectSchema(required: List<String>, vararg properties: Pair<String, JSONObject>): JSONObject {
    val props = JSONObject()
    properties.forEach { (name, schema) -> props.put(name, schema) }
    val schema = JSONObject().put("type", "object").put("properties", props)
    if (required.isNotEmpty()) schema.put("required", JSONArray(required))
    return schema
}
fun enumParam(description: String, values: List<String>): JSONObject =
    JSONObject().put("type", "string").put("description", description).put("enum", JSONArray(values))