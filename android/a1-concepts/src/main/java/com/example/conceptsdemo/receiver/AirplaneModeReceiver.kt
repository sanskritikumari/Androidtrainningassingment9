package com.example.conceptsdemo.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * CONCEPT: BroadcastReceiver for a SYSTEM broadcast.
 * Registered dynamically in MainActivity.onStart / unregistered in onStop,
 * so it only listens while the screen is visible (lifecycle-aware).
 */
class AirplaneModeReceiver(
    private val onChanged: (Boolean) -> Unit
) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_AIRPLANE_MODE_CHANGED) {
            onChanged(intent.getBooleanExtra("state", false))
        }
    }
}
