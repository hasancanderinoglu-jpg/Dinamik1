package com.example.dynamicisland

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * Ekranın üstüne, kamera deliğinin etrafına Compose ile çizilen kaplama penceresini yönetir.
 */
class IslandService : LifecycleService(), SavedStateRegistryOwner, ViewModelStoreOwner {

    private val savedStateController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    private var windowManager: WindowManager? = null
    private var islandView: ComposeView? = null
    private var receiverRegistered = false

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = getSystemService(BatteryManager::class.java)
                .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            IslandBus.flash(IslandEvent.Charging(level), 3500)
        }
    }

    init {
        savedStateController.performAttach()
    }

    override fun onCreate() {
        savedStateController.performRestore(null)
        super.onCreate()
        startAsForeground()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WindowManager::class.java)
        addIsland()

        ContextCompat.registerReceiver(
            this,
            powerReceiver,
            IntentFilter(Intent.ACTION_POWER_CONNECTED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    override fun onDestroy() {
        islandView?.let { runCatching { windowManager?.removeView(it) } }
        islandView = null
        if (receiverRegistered) unregisterReceiver(powerReceiver)
        viewModelStore.clear()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- kaplama penceresi

    private data class Placement(val widthDp: Float, val heightDp: Float, val xPx: Int, val yPx: Int)

    /** Kamera deliğinin ölçüsünü ve konumunu bulur; delik yoksa varsayılan bir ada boyutu kullanır. */
    private fun measure(): Placement {
        val dm = resources.displayMetrics
        val dp = dm.density
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val r = display?.cutout?.boundingRectTop?.takeIf { !it.isEmpty }
        return if (r != null) {
            val h = maxOf(r.height() + 8 * dp, 32 * dp)
            val w = maxOf(r.width() + 12 * dp, 40 * dp)
            Placement(
                widthDp = w / dp,
                heightDp = h / dp,
                xPx = (r.centerX() - dm.widthPixels / 2f).toInt(),
                yPx = maxOf(r.centerY() - h / 2f, 2 * dp).toInt(),
            )
        } else {
            Placement(126f, 32f, 0, (10 * dp).toInt())
        }
    }

    private fun addIsland() {
        val p = measure()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = p.xPx
            y = p.yPx
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "DynamicIsland"
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@IslandService)
            setViewTreeSavedStateRegistryOwner(this@IslandService)
            setViewTreeViewModelStoreOwner(this@IslandService)
            setContent { IslandRoot(collapsedWidth = p.widthDp.dp, collapsedHeight = p.heightDp.dp) }
        }
        windowManager?.addView(view, params)
        islandView = view
    }

    // ---------------------------------------------------------------- ön plan bildirimi

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Dynamic Island", NotificationManager.IMPORTANCE_MIN)
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle("Dynamic Island çalışıyor")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private companion object {
        const val CHANNEL_ID = "island"
        const val NOTIFICATION_ID = 1
    }
}
