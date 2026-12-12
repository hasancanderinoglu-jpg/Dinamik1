package com.example.dynamicisland

import android.app.Notification
import android.content.ComponentName
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap

/**
 * Bildirimleri, aramaları, zamanlayıcıları ve medya oturumlarını dinler,
 * hepsini IslandBus'a yazar.
 */
class IslandNotificationListener : NotificationListenerService() {

    private var controllers: List<MediaController> = emptyList()
    private val lastShown = mutableMapOf<String, Int>()

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = refreshMedia()
        override fun onMetadataChanged(metadata: MediaMetadata?) = refreshMedia()
        override fun onSessionDestroyed() = refreshMedia()
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> setControllers(list.orEmpty()) }

    // ---------------------------------------------------------------- yaşam döngüsü

    override fun onCreate() {
        super.onCreate()
        IslandPrefs.init(this)
    }

    override fun onListenerConnected() {
        val msm = getSystemService(MediaSessionManager::class.java)
        val component = ComponentName(this, IslandNotificationListener::class.java)
        try {
            msm.addOnActiveSessionsChangedListener(sessionsListener, component)
            setControllers(msm.getActiveSessions(component))
        } catch (_: SecurityException) {
            // Bildirim erişimi henüz verilmemiş.
        }
        activeNotifications?.forEach { handlePosted(it, announce = false) }
    }

    override fun onListenerDisconnected() {
        releaseMedia()
    }

    override fun onDestroy() {
        releaseMedia()
        super.onDestroy()
    }

    private fun releaseMedia() {
        try {
            getSystemService(MediaSessionManager::class.java)
                .removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        controllers.forEach { it.unregisterCallback(controllerCallback) }
        controllers = emptyList()
    }

    // ---------------------------------------------------------------- müzik

    private fun setControllers(list: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(controllerCallback) }
        controllers = list
        list.forEach { it.registerCallback(controllerCallback) }
        refreshMedia()
    }

    private fun refreshMedia() {
        val c = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull()
        val md = c?.metadata
        val ps = c?.playbackState
        if (c == null || md == null || ps == null) {
            IslandBus.music.value = null
            IslandBus.controller = null
            return
        }
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE).orEmpty()
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).orEmpty()
        if (title.isBlank() && artist.isBlank()) {
            IslandBus.music.value = null
            IslandBus.controller = null
            return
        }
        val art: Bitmap? = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        IslandBus.controller = c
        IslandBus.music.value = IslandEvent.Music(
            title = title,
            artist = artist,
            art = art,
            playing = ps.state == PlaybackState.STATE_PLAYING,
            position = ps.position,
            duration = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
            updateTime = ps.lastPositionUpdateTime,
            speed = ps.playbackSpeed,
        )
    }

    // ---------------------------------------------------------------- bildirimler

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        handlePosted(sbn, announce = true)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        lastShown.remove(sbn.key)
        if (IslandBus.call.value?.key == sbn.key) IslandBus.call.value = null
        if (IslandBus.timer.value?.key == sbn.key) IslandBus.timer.value = null
        val t = IslandBus.transient.value
        if (t is IslandEvent.Notice && t.key == sbn.key) IslandBus.dismissTransient()
    }

    private fun handlePosted(sbn: StatusBarNotification, announce: Boolean) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        val extras = n.extras

        when {
            n.category == Notification.CATEGORY_CALL -> publishCall(sbn)
            isCountdown(n) -> {
                val label = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                    .orEmpty().ifBlank { "Zamanlayıcı" }
                IslandBus.timer.value = IslandEvent.Timer(sbn.key, label, n.`when`)
            }
            !announce -> Unit
            else -> publishNotice(sbn)
        }
    }

    private fun isCountdown(n: Notification): Boolean {
        val e = n.extras
        return e.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) &&
            e.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN) &&
            n.`when` > System.currentTimeMillis() - 1000
    }

    private fun publishCall(sbn: StatusBarNotification) {
        val n = sbn.notification
        val e = n.extras
        val caller = e.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            .orEmpty().ifBlank { "Arama" }
        // Notification.EXTRA_CALL_TYPE: 1 = gelen, 2 = devam eden, 3 = taranan (Android 12+)
        val type = if (Build.VERSION.SDK_INT >= 31) e.getInt("android.callType", 0) else 0
        val incoming = type == 1 || (type == 0 && n.fullScreenIntent != null)
        val actions = n.actions?.toList().orEmpty()
        IslandBus.call.value = IslandEvent.Call(
            key = sbn.key,
            caller = caller,
            incoming = incoming,
            startedAt = n.`when`,
            // Çoğu arama uygulamasında sıra: [Reddet, Cevapla] veya [Kapat]
            accept = if (incoming && actions.size >= 2) actions.last().actionIntent else null,
            decline = actions.firstOrNull()?.actionIntent,
        )
    }

    private fun publishNotice(sbn: StatusBarNotification) {
        if (!IslandPrefs.showPreview.value) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.category in IGNORED_CATEGORIES) return

        val e = n.extras
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (e.getCharSequence(Notification.EXTRA_TEXT)
            ?: e.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        // Aynı bildirimin tekrar tekrar güncellenmesini gösterme.
        val hash = (title + "\u0000" + text).hashCode()
        if (lastShown[sbn.key] == hash) return
        lastShown[sbn.key] = hash

        val (appName, icon) = appInfo(sbn.packageName)
        val notice = IslandEvent.Notice(
            key = sbn.key,
            app = appName,
            title = title.ifBlank { appName },
            text = text,
            icon = icon,
            open = n.contentIntent,
        )
        IslandBus.flash(notice)
    }

    private fun appInfo(pkg: String): Pair<String, Bitmap?> = try {
        val pm = packageManager
        val info = pm.getApplicationInfo(pkg, 0)
        pm.getApplicationLabel(info).toString() to pm.getApplicationIcon(info).toBitmap(96, 96)
    } catch (_: Exception) {
        pkg to null
    }

    private companion object {
        val IGNORED_CATEGORIES = setOf(
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_SYSTEM,
        )
    }
}
