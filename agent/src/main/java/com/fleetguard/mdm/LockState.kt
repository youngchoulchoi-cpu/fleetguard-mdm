package com.fleetguard.mdm

/** PollService 가 갱신하고 AppBlockerService 가 읽는 현재 잠금 플래그. */
object LockState {
    @Volatile var locked: Boolean = false
    @Volatile var reason: String = ""
}
