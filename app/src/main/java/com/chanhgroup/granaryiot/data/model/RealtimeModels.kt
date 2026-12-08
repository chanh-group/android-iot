package com.chanhgroup.granaryiot.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class RealtimeReadingData(
    @SerialName("node_id") val nodeId: String,
    val temperature: Double,
    val humidity: Double,
    val gas: Double,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class RealtimeAlertData(
    val id: String,
    @SerialName("node_id") val nodeId: String,
    val type: String,
    val status: String,
    @SerialName("created_at") val createdAt: String,
)

sealed interface RealtimeEvent {
    data class Reading(val data: RealtimeReadingData) : RealtimeEvent
    data class Alert(val data: RealtimeAlertData) : RealtimeEvent
}

fun parseRealtimeEvent(raw: String, json: Json): RealtimeEvent? = runCatching {
    val root = json.decodeFromString<JsonObject>(raw)
    val type = root["type"]?.jsonPrimitive?.content ?: return null
    val dataElement = root["data"] ?: return null
    when (type) {
        "reading" -> RealtimeEvent.Reading(json.decodeFromJsonElement<RealtimeReadingData>(dataElement))
        "alert" -> RealtimeEvent.Alert(json.decodeFromJsonElement<RealtimeAlertData>(dataElement))
        else -> null
    }
}.getOrNull()
