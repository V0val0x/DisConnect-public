package com.example.disconnect.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.disconnect.data.PreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            val prefs = PreferencesManager(context)
            if (prefs.monitoringActiveFlow.first()) {
                context.startForegroundService(WellnessMonitorService.startIntent(context))
            }
        }
    }
}
