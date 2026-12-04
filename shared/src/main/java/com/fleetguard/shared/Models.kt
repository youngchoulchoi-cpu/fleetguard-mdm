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
    val lastSeen: String?,
    val policyJson: String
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
    const val LOCK = "LOCK"                 // 패밀리링크식 전체화면 잠금 on/off {locked:bool}
    const val SET_DOWNTIME = "SET_DOWNTIME" // {enabled, start:"HH:mm", end:"HH:mm"}
    const val SET_DAILY_LIMIT = "SET_DAILY_LIMIT" // {enabled, minutes:int}
    const val SET_MANAGED_APPS = "SET_MANAGED_APPS" // {apps:[{pkg,versionCode,url,label}]}
    const val DEREGISTER = "DEREGISTER" // 원격 정리 후 기기 등록 해제/삭제
    const val SET_SELF_PROTECT = "SET_SELF_PROTECT" // {enabled:bool} 앱정보 화면 자기보호
    const val REBOOT = "REBOOT"         // Device Owner 재부팅
    const val POWER_OFF = "POWER_OFF"   // 루트 기기 전원 끄기 시도
}
