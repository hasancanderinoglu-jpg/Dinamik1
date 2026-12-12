package com.example.dynamicisland

import android.app.ActivityOptions
import android.app.PendingIntent
import android.graphics.Bitmap
import android.media.session.MediaController
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Adada gösterilebilecek olaylar. */
sealed interface IslandEvent {
    data class Music(
        val title: String,
        val artist: String,
        val art: Bitmap?,
        val playing: Boolean,
        val position: Long,
        val duration: Long,
        /** SystemClock.elapsedRealtime tabanlı son konum güncelleme zamanı */
        val updateTime: Long,
        val speed: Float,
    ) : IslandEvent

    data class Call(
        val key: String,
        val caller: String,
        val incoming: Boolean,
        val startedAt: Long,
        val accept: PendingIntent?,
        val decline: PendingIntent?,
    ) : IslandEvent

    data class Notice(
        val key: String,
        val app: String,
        val title: String,
        val text: String,
        val icon: Bitmap?,
        val open: PendingIntent?,
    ) : IslandEvent

    data class Timer(val key: String, val label: String, val endsAt: Long) : IslandEvent

    data class Charging(val level: Int) : IslandEvent
}

/** Servisler ile arayüz arasındaki ortak durum. */
object IslandBus {
    val music = MutableStateFlow<IslandEvent.Music?>(null)
    val call = MutableStateFlow<IslandEvent.Call?>(null)
    val timer = MutableStateFlow<IslandEvent.Timer?>(null)

    /** Son bildirimler (panelde listelenir). */
    val recent = MutableStateFlow<List<IslandEvent.Notice>>(emptyList())

    /** Kısa süreli gösterilenler: bildirim önizlemesi ve şarj animasyonu. */
    val transient = MutableStateFlow<IslandEvent?>(null)

    /** Tam ekran video uygulamalarında true olur (erişilebilirlik servisi ayarlar). */
    val hidden = MutableStateFlow(false)

    @Volatile
    var controller: MediaController? = null

    /** Bu uygulamalar öndeyken ada gizlenir. İstediğini ekleyebilirsin. */
    val hideInPackages = setOf(
        "com.google.android.youtube",
        "com.netflix.mediaclient",
        "com.amazon.avod.thirdpartyclient",
        "com.disney.disneyplus",
        "tv.twitch.android.app",
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    fun flash(event: IslandEvent, millis: Long = 4500) {
        job?.cancel()
        transient.value = event
        job = scope.launch {
            delay(millis)
            transient.value = null
        }
    }

    fun addRecent(n: IslandEvent.Notice) {
        recent.value = (listOf(n) + recent.value.filterNot { it.key == n.key }).take(5)
    }

    fun removeRecent(key: String) {
        recent.value = recent.value.filterNot { it.key == key }
    }

    fun dismissTransient() {
        job?.cancel()
        transient.value = null
    }
}

/** Başka uygulamanın PendingIntent'ini arka plandan da çalışacak şekilde gönderir. */
fun PendingIntent.sendSafe() {
    try {
        if (Build.VERSION.SDK_INT >= 34) {
            val options = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                )
            send(null, 0, null, null, null, null, options.toBundle())
        } else {
            send()
        }
    } catch (_: PendingIntent.CanceledException) {
    }
}
