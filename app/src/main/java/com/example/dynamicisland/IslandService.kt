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
import android.os.SystemClock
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var chargeJob: Job? = null

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_POWER_CONNECTED -> startChargeWatch()
                Intent.ACTION_POWER_DISCONNECTED -> stopChargeWatch()
            }
        }
    }

    private fun startChargeWatch() {
        chargeJob?.cancel()
        chargeJob = scope.launch { watchCharging() }
    }

    private fun stopChargeWatch() {
        chargeJob?.cancel()
        chargeJob = null
        IslandBus.charging.value = null
    }

    /**
     * Android pili yalnızca tam sayı olarak bildirir. Küsuratı şarj sayacından (µAh) hesaplarız:
     * yüzde değiştiği anda sayaç o yüzdeye karşılık gelir, böylece toplam kapasite öğrenilir ve
     * iki yüzde arası sayaca göre ilerletilir. Sayaç yoksa önceki yüzdelerin süresine göre tahmin edilir.
     * Hiçbiri mümkün değilse tam sayı gösterilir.
     */
    private suspend fun watchCharging() {
        val bm = getSystemService(BatteryManager::class.java)
        var lastLevel = -1
        var lastChange = 0L
        var msPerPercent = 0.0
        var capacity = 0.0
        var fullSince = 0L
        while (true) {
            val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            if (level <= 0) {
                delay(2000)
                continue
            }
            val counter = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            val now = SystemClock.elapsedRealtime()
            val counterOk = counter > 0 && counter != Long.MIN_VALUE

            if (level != lastLevel) {
                if (lastLevel >= 0 && level == lastLevel + 1 && lastChange > 0) {
                    msPerPercent = (now - lastChange).toDouble()
                }
                if (lastLevel >= 0 && counterOk) {
                    capacity = counter * 100.0 / level
                }
                lastLevel = level
                lastChange = now
            }

            var percent = level.toFloat()
            var exact = false
            if (counterOk && capacity > 0) {
                percent = (counter * 100.0 / capacity).toFloat().coerceIn(level.toFloat(), level + 0.99f)
                exact = true
            } else if (msPerPercent > 0) {
                percent = (level + (now - lastChange) / msPerPercent).toFloat()
                    .coerceIn(level.toFloat(), level + 0.99f)
                exact = true
            }

            val enabled = IslandPrefs.showCharging.value
            var hiddenAfterFull = false
            if (level >= 100) {
                if (fullSince == 0L) fullSince = now
                hiddenAfterFull = now - fullSince >= 6000
                IslandBus.charging.value =
                    if (enabled && !hiddenAfterFull) IslandEvent.Charging(100f, exact = false, full = true) else null
            } else {
                fullSince = 0L
                IslandBus.charging.value = if (enabled) IslandEvent.Charging(percent, exact, full = false) else null
            }
            delay(if (hiddenAfterFull) 5000 else 1000)
        }
    }

    init {
        savedStateController.performAttach()
    }

    override fun onCreate() {
        savedStateController.performRestore(null)
        super.onCreate()
        IslandPrefs.init(this)
        startAsForeground()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WindowManager::class.java)
        addIsland()
        IslandBus.serviceRunning.value = true
        scope.launch { IslandPrefs.yOffsetDp.collect { applyOffset() } }

        ContextCompat.registerReceiver(
            this,
            powerReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true

        // Servis şarjdayken başladıysa izlemeye hemen başla.
        val sticky = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if ((sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0) startChargeWatch()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    override fun onDestroy() {
        islandView?.let { runCatching { windowManager?.removeView(it) } }
        islandView = null
        IslandBus.serviceRunning.value = false
        chargeJob?.cancel()
        IslandBus.charging.value = null
        scope.cancel()
        if (receiverRegistered) unregisterReceiver(powerReceiver)
        viewModelStore.clear()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- kaplama penceresi

    private var basePlacement: Placement? = null

    private fun offsetY(p: Placement): Int {
        val density = resources.displayMetrics.density
        return (p.yPx + IslandPrefs.yOffsetDp.value * density).toInt().coerceAtLeast(0)
    }

    /** Ayarlardaki dikey kaydırma değişince pencereyi hemen taşır. */
    private fun applyOffset() {
        val view = islandView ?: return
        val base = basePlacement ?: return
        val lp = view.layoutParams as? WindowManager.LayoutParams ?: return
        val newY = offsetY(base)
        if (lp.y != newY) {
            lp.y = newY
            runCatching { windowManager?.updateViewLayout(view, lp) }
        }
    }

    private data class Placement(val xPx: Int, val yPx: Int)

    /** Kamera deliğinin ölçüsünü ve konumunu bulur; delik yoksa varsayılan bir ada boyutu kullanır. */
    private fun measure(): Placement {
        val dm = resources.displayMetrics
        val dp = dm.density
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val r = display?.cutout?.boundingRectTop?.takeIf { !it.isEmpty }
        // Ada kamera deliğinin altında durur.
        return if (r != null) {
            Placement(
                xPx = (r.centerX() - dm.widthPixels / 2f).toInt(),
                yPx = (r.bottom + 6 * dp).toInt(),
            )
        } else {
            Placement(0, (44 * dp).toInt())
        }
    }

    private fun addIsland() {
        val p = measure()
        basePlacement = p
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
            y = offsetY(p)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "DynamicIsland"
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@IslandService)
            setViewTreeSavedStateRegistryOwner(this@IslandService)
            setViewTreeViewModelStoreOwner(this@IslandService)
            setContent { IslandRoot() }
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
