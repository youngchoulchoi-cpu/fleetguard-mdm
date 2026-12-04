package com.fleetguard.shared

data class AppEntry(val label: String, val pkg: String, val system: Boolean)

data class Device(
    val id: String,
    val name: String,
    val model: String?,
    val adminActive: Boolean,
    val a11yActive: Boolean,
    val apps: List<AppEntry>,
    val blocklist: List<String>,
    val lastSeen: String?
)

data class Command(
    val id: String,
    val type: String,
    val payloadJson: String
)

object CommandType {
    const val SET_BLOCKLIST = "SET_BLOCKLIST"
    const val LOCK_NOW = "LOCK_NOW"
    const val SET_CAMERA = "SET_CAMERA"
    const val STRONG_PASSWORD = "STRONG_PASSWORD"
}
