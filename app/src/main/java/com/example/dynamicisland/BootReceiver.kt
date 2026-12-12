package com.example.dynamicisland

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat

/** Telefon açılınca, ayarda açıksa adayı kendiliğinden başlatır. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        IslandPrefs.init(context)
        if (!IslandPrefs.autoStart.value) return
        if (!Settings.canDrawOverlays(context)) return
        try {
            ContextCompat.startForegroundService(context, Intent(context, IslandService::class.java))
        } catch (_: Exception) {
        }
    }
}
