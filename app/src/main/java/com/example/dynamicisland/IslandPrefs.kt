package com.example.dynamicisland

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/** Kullanıcı ayarları. Arayüz bu akışları dinler, değişince hemen güncellenir. */
object IslandPrefs {
    private var prefs: SharedPreferences? = null

    val showClock = MutableStateFlow(true)
    val showPreview = MutableStateFlow(true)
    val showCharging = MutableStateFlow(true)
    val haptics = MutableStateFlow(true)
    val autoStart = MutableStateFlow(false)

    /** Ada boyutu çarpanı (1.0 = normal) ve dikey kaydırma (dp). */
    val sizeScale = MutableStateFlow(1f)
    val yOffsetDp = MutableStateFlow(0f)

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("island", Context.MODE_PRIVATE)
        prefs = p
        showClock.value = p.getBoolean("clock", true)
        showPreview.value = p.getBoolean("preview", true)
        showCharging.value = p.getBoolean("charging", true)
        haptics.value = p.getBoolean("haptics", true)
        autoStart.value = p.getBoolean("autostart", false)
        sizeScale.value = p.getFloat("scale", 1f)
        yOffsetDp.value = p.getFloat("yoff", 0f)
    }

    private fun put(flow: MutableStateFlow<Boolean>, key: String, value: Boolean) {
        flow.value = value
        prefs?.edit()?.putBoolean(key, value)?.apply()
    }

    fun setClock(v: Boolean) = put(showClock, "clock", v)
    fun setPreview(v: Boolean) = put(showPreview, "preview", v)
    fun setCharging(v: Boolean) = put(showCharging, "charging", v)
    fun setHaptics(v: Boolean) = put(haptics, "haptics", v)
    fun setAutoStart(v: Boolean) = put(autoStart, "autostart", v)

    fun setScale(v: Float) {
        sizeScale.value = v
        prefs?.edit()?.putFloat("scale", v)?.apply()
    }

    fun setYOffset(v: Float) {
        yOffsetDp.value = v
        prefs?.edit()?.putFloat("yoff", v)?.apply()
    }

    fun resetLayout() {
        setScale(1f)
        setYOffset(0f)
    }
}
