package com.jingerlab.wakegauntlet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getIntExtra("alarm_id", -1)
        if (alarmId != -1) {
            // Auto-toggle off the fired alarm in storage so one-shot alarms stay clean
            val alarms = AlarmStorage.loadAlarms(context).map {
                if (it.id == alarmId) it.copy(enabled = false) else it
            }
            AlarmStorage.saveAlarms(context, alarms)
            AlarmStorage.syncAllAlarms(context, alarms)
        }

        val serviceIntent = Intent(context, AlarmForegroundService::class.java).apply {
            action = AlarmForegroundService.ACTION_START_ALARM
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}
