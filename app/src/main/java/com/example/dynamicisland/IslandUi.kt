package com.example.dynamicisland

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

private val Green = Color(0xFF30D158)
private val Red = Color(0xFFFF453A)
private val Orange = Color(0xFFFF9F0A)
private val Pink = Color(0xFFFF5A7A)
private val Gray = Color(0xFF8E8E93)

private enum class Mode { Idle, Music, Call, Notice, Timer, Charging }

private fun sizeOf(mode: Mode, expanded: Boolean, showIdle: Boolean): DpSize {
    val compact = DpSize(170.dp, 34.dp)
    return when (mode) {
        Mode.Idle -> when {
            expanded -> DpSize(360.dp, 220.dp)
            showIdle -> DpSize(92.dp, 30.dp)
            else -> DpSize(0.dp, 0.dp)
        }
        Mode.Charging -> if (expanded) DpSize(360.dp, 220.dp) else compact
        Mode.Notice -> DpSize(360.dp, 92.dp)
        Mode.Music -> if (expanded) DpSize(360.dp, 168.dp) else compact
        Mode.Timer -> if (expanded) DpSize(340.dp, 104.dp) else compact
        Mode.Call -> if (expanded) DpSize(360.dp, 112.dp) else compact
    }
}

@Composable
fun IslandRoot() {
    // Boyut ayarı: tüm dp ve sp değerlerini çarpanla ölçekler, pencere de buna göre büyür.
    val scale by IslandPrefs.sizeScale.collectAsState()
    val base = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(base.density * scale, base.fontScale)) {
        IslandContent()
    }
}

@Composable
private fun IslandContent() {
    val hidden by IslandBus.hidden.collectAsState()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    if (hidden || landscape) return

    val music by IslandBus.music.collectAsState()
    val call by IslandBus.call.collectAsState()
    val timer by IslandBus.timer.collectAsState()
    val transient by IslandBus.transient.collectAsState()
    val showIdle by IslandPrefs.showClock.collectAsState()
    val charging by IslandBus.charging.collectAsState()
    val hapticsOn by IslandPrefs.haptics.collectAsState()
    val haptic = LocalHapticFeedback.current

    // Müzik duraklatılınca 8 saniye daha gösterilir ki tekrar başlatılabilsin.
    var recentlyPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(music?.playing) {
        if (music?.playing == true) {
            recentlyPlaying = true
        } else {
            delay(8000)
            recentlyPlaying = false
        }
    }

    val m = music
    val c = call
    val musicVisible = m != null && (m.playing || recentlyPlaying)
    val mode = when {
        c != null -> Mode.Call
        transient is IslandEvent.Notice -> Mode.Notice
        charging != null -> Mode.Charging
        timer != null -> Mode.Timer
        musicVisible -> Mode.Music
        else -> Mode.Idle
    }

    // Saniye saniye değişen göstergeler için saat (yalnızca ada doluyken çalışır).
    var wall by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var elapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val active = mode != Mode.Idle
    LaunchedEffect(active) {
        while (true) {
            wall = System.currentTimeMillis()
            elapsed = SystemClock.elapsedRealtime()
            delay(if (active) 500 else 10_000)
        }
    }

    var userExpanded by remember { mutableStateOf(false) }
    var lastTouch by remember { mutableLongStateOf(0L) }
    LaunchedEffect(mode) {
        userExpanded = false
        if (hapticsOn && mode != Mode.Idle) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    // Açık panel 12 saniye dokunulmazsa kendiliğinden kapanır.
    LaunchedEffect(userExpanded, lastTouch) {
        if (userExpanded) {
            delay(12_000)
            userExpanded = false
        }
    }
    val autoExpanded = mode == Mode.Notice || (mode == Mode.Call && c?.incoming == true)
    val expandable = mode == Mode.Idle || mode == Mode.Music || mode == Mode.Timer || mode == Mode.Call ||
        mode == Mode.Charging
    val expanded = autoExpanded || (userExpanded && expandable)

    val target = sizeOf(mode, expanded, showIdle)
    val spec = spring<Dp>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
    val width by animateDpAsState(target.width, spec, label = "w")
    val height by animateDpAsState(target.height, spec, label = "h")
    val radius = minOf(height / 2, 32.dp)

    Box(
        modifier = Modifier
            .size(width, height)
            .clip(RoundedCornerShape(radius))
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        lastTouch = SystemClock.elapsedRealtime()
                    }
                }
            }
            .pointerInput(mode, autoExpanded, hapticsOn) {
                detectTapGestures {
                    when (mode) {
                        Mode.Notice -> {
                            (IslandBus.transient.value as? IslandEvent.Notice)?.open?.sendSafe()
                            IslandBus.dismissTransient()
                        }
                        Mode.Idle, Mode.Music, Mode.Timer, Mode.Call, Mode.Charging ->
                            if (!autoExpanded) {
                                userExpanded = !userExpanded
                                if (hapticsOn) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        else -> Unit
                    }
                }
            }
            .pointerInput(mode, autoExpanded) {
                detectVerticalDragGestures { _, dy ->
                    if (dy < -10f) {
                        if (mode == Mode.Notice) IslandBus.dismissTransient() else userExpanded = false
                    } else if (dy > 10f && expandable && !autoExpanded) {
                        userExpanded = true
                    }
                }
            },
    ) {
        Crossfade(targetState = mode to expanded, animationSpec = tween(160), label = "island") { (md, ex) ->
            val s = sizeOf(md, ex, showIdle)
            Box(
                Modifier
                    .fillMaxSize()
                    .wrapContentSize(Alignment.TopCenter, unbounded = true)
                    .size(s.width, s.height)
            ) {
                when (md) {
                    Mode.Idle -> if (ex) QuickPanel(onClose = { userExpanded = false }) else IdleClock(wall)
                    Mode.Music -> m?.let { if (ex) MusicExpanded(it, elapsed) else MusicCompact(it) }
                    Mode.Call -> c?.let { if (ex) CallExpanded(it, wall) else CallCompact(it, wall) }
                    Mode.Notice -> (transient as? IslandEvent.Notice)?.let { NoticeExpanded(it) }
                    Mode.Timer -> timer?.let { if (ex) TimerExpanded(it, wall) else TimerCompact(it, wall) }
                    Mode.Charging -> charging?.let {
                        if (ex) QuickPanel(onClose = { userExpanded = false }) else ChargingCompact(it)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ ortak parçalar

@Composable
private fun CompactRow(left: @Composable () -> Unit, right: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        left()
        right()
    }
}

@Composable
private fun AlbumArt(bitmap: Bitmap?, sizeDp: Dp, radius: Dp) {
    val mod = Modifier
        .size(sizeDp)
        .clip(RoundedCornerShape(radius))
    if (bitmap != null) {
        Image(bitmap.asImageBitmap(), null, mod, contentScale = ContentScale.Crop)
    } else {
        Box(mod.background(Color(0xFF3A3A3C)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(sizeDp * 0.6f))
        }
    }
}

@Composable
private fun Equalizer(active: Boolean, color: Color) {
    val transition = rememberInfiniteTransition(label = "eq")
    val durations = listOf(420, 560, 360, 500)
    Row(
        Modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        durations.forEachIndexed { i, d ->
            val h by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(d, easing = LinearEasing), RepeatMode.Reverse),
                label = "bar$i",
            )
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight(if (active) h else 0.3f)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun TapIcon(icon: ImageVector, size: Dp, onClick: () -> Unit) {
    Icon(
        icon, null,
        tint = Color.White,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(4.dp),
    )
}

@Composable
private fun CircleButton(color: Color, icon: ImageVector, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
    else String.format(Locale.ROOT, "%02d:%02d", m, sec)
}

/** Albüm kapağının baskın rengini canlı bir vurgu rengine çevirir. */
private fun accentOf(bitmap: Bitmap?): Color {
    if (bitmap == null) return Pink
    return try {
        val px = Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0)
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(px, hsv)
        hsv[1] = maxOf(hsv[1], 0.55f)
        hsv[2] = maxOf(hsv[2], 0.85f)
        Color(android.graphics.Color.HSVToColor(hsv))
    } catch (_: Exception) {
        Pink
    }
}

// ------------------------------------------------------------------ müzik

@Composable
private fun MusicCompact(m: IslandEvent.Music) {
    val accent = remember(m.art) { accentOf(m.art) }
    CompactRow(
        left = { AlbumArt(m.art, 24.dp, 7.dp) },
        right = { Equalizer(m.playing, accent) },
    )
}

@Composable
private fun MusicExpanded(m: IslandEvent.Music, elapsed: Long) {
    val pos = if (m.playing) m.position + ((elapsed - m.updateTime) * m.speed).toLong() else m.position
    val fraction = if (m.duration > 0) (pos.toFloat() / m.duration).coerceIn(0f, 1f) else 0f
    val accent = remember(m.art) { accentOf(m.art) }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(m.art, 52.dp, 12.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    m.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    m.artist, color = Gray, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Equalizer(m.playing, accent)
        }
        Spacer(Modifier.height(8.dp))
        // Çubuğa dokununca şarkı o noktaya sarar.
        Box(
            Modifier
                .fillMaxWidth()
                .height(16.dp)
                .pointerInput(m.duration) {
                    detectTapGestures { off ->
                        if (m.duration > 0) {
                            IslandBus.controller?.transportControls
                                ?.seekTo((off.x / size.width * m.duration).toLong())
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color(0x33FFFFFF))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .background(accent)
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TapIcon(Icons.Rounded.SkipPrevious, 36.dp) {
                IslandBus.controller?.transportControls?.skipToPrevious()
            }
            TapIcon(if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 44.dp) {
                val tc = IslandBus.controller?.transportControls
                if (m.playing) tc?.pause() else tc?.play()
            }
            TapIcon(Icons.Rounded.SkipNext, 36.dp) {
                IslandBus.controller?.transportControls?.skipToNext()
            }
        }
    }
}

// ------------------------------------------------------------------ arama

@Composable
private fun CallCompact(c: IslandEvent.Call, wall: Long) = CompactRow(
    left = { Icon(Icons.Rounded.Call, null, tint = Green, modifier = Modifier.size(20.dp)) },
    right = {
        Text(
            if (c.incoming) "···" else fmt(wall - c.startedAt),
            color = Green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        )
    },
)

@Composable
private fun CallExpanded(c: IslandEvent.Call, wall: Long) {
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                c.caller, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (c.incoming) "Gelen arama" else fmt(wall - c.startedAt),
                color = if (c.incoming) Gray else Green, fontSize = 14.sp,
            )
        }
        CircleButton(Red, Icons.Rounded.CallEnd) { c.decline?.sendSafe() }
        if (c.incoming) {
            Spacer(Modifier.width(14.dp))
            CircleButton(Green, Icons.Rounded.Call) { c.accept?.sendSafe() }
        }
    }
}

// ------------------------------------------------------------------ bildirim

@Composable
private fun NoticeExpanded(n: IslandEvent.Notice) {
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val iconMod = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
        if (n.icon != null) {
            Image(n.icon.asImageBitmap(), null, iconMod, contentScale = ContentScale.Crop)
        } else {
            Box(iconMod.background(Color(0xFF3A3A3C)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Notifications, null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(n.app, color = Gray, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                n.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (n.text.isNotBlank()) {
                Text(
                    n.text, color = Color(0xFFD1D1D6), fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ zamanlayıcı

@Composable
private fun TimerCompact(t: IslandEvent.Timer, wall: Long) = CompactRow(
    left = { Icon(Icons.Rounded.Timer, null, tint = Orange, modifier = Modifier.size(20.dp)) },
    right = {
        Text(fmt(t.endsAt - wall), color = Orange, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    },
)

@Composable
private fun TimerExpanded(t: IslandEvent.Timer, wall: Long) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(t.label, color = Gray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(fmt(t.endsAt - wall), color = Orange, fontSize = 34.sp, fontWeight = FontWeight.Bold)
    }
}

// ------------------------------------------------------------------ şarj

@Composable
private fun ChargingCompact(ch: IslandEvent.Charging) {
    val pulse = rememberInfiniteTransition(label = "bolt")
    val alphaPulse by pulse.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "boltAlpha",
    )
    val label = when {
        ch.full -> "100% ✓"
        ch.exact -> String.format(Locale.getDefault(), "%.1f%%", ch.percent)
        else -> "${ch.percent.toInt()}%"
    }
    CompactRow(
        left = {
            Icon(
                Icons.Rounded.BatteryChargingFull, null,
                tint = Green.copy(alpha = if (ch.full) 1f else alphaPulse),
                modifier = Modifier.size(22.dp),
            )
        },
        right = { Text(label, color = Green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
    )
}
