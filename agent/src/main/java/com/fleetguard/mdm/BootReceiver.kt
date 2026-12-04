package com.fleetguard.mdm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 재부팅 후 폴링 서비스 자동 재시작. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            PollService.start(context)
        }
    }
}
