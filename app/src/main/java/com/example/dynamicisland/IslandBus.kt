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

    /** percent: küsuratlı yüzde, exact: küsurat hesaplanabildi mi, full: pil doldu. */
    data class Charging(val percent: Float, val exact: Boolean, val full: Boolean) : IslandEvent
}

/** Servisler ile arayüz arasındaki ortak durum. */
object IslandBus {
    val music = MutableStateFlow<IslandEvent.Music?>(null)
    val call = MutableStateFlow<IslandEvent.Call?>(null)
    val timer = MutableStateFlow<IslandEvent.Timer?>(null)

    /** Şarj olurken sürekli güncellenen gösterge (null = şarjda değil veya gizli). */
    val charging = MutableStateFlow<IslandEvent.Charging?>(null)

    /** Kısa süreli gösterilenler: bildirim önizlemesi ve şarj animasyonu. */
    val transient = MutableStateFlow<IslandEvent?>(null)

    /** Tam ekran video uygulamalarında true olur (erişilebilirlik servisi ayarlar). */
    val hidden = MutableStateFlow(false)

    /** Ada servisi çalışıyor mu (ayar ekranında gösterilir). */
    val serviceRunning = MutableStateFlow(false)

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

    private var demoJob: Job? = null

    /** Ayar ekranındaki "Şarj animasyonu" deneme düğmesi için. */
    fun flashCharging(percent: Float = 84.7f) {
        demoJob?.cancel()
        charging.value = IslandEvent.Charging(percent, exact = true, full = false)
        demoJob = scope.launch {
            delay(4000)
            charging.value = null
        }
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
