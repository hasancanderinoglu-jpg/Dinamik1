package com.example.dynamicisland

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val PanelGray = Color(0xFF8E8E93)

/** Ada boştayken görünen küçük saat. */
@Composable
fun IdleClock(wall: Long) {
    val text = remember(wall / 60_000L) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(wall))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Boşta adaya dokununca açılan panel. */
@Composable
fun QuickPanel(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val audio = remember { ctx.getSystemService(AudioManager::class.java) }
    val camera = remember { ctx.getSystemService(CameraManager::class.java) }

    var torchOn by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                torchOn = enabled
            }
        }
        camera.registerTorchCallback(callback, null)
        onDispose { camera.unregisterTorchCallback(callback) }
    }

    val sliderColors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = Color.White,
        inactiveTrackColor = Color(0x33FFFFFF),
    )
    val canWrite = remember { Settings.System.canWrite(ctx) }
    var brightness by remember { mutableFloatStateOf(readBrightness(ctx)) }

    var ringerNormal by remember { mutableStateOf(audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) }
    val maxVolume = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember {
        mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume)
    }

    fun toggleTorch() {
        val id = camera.cameraIdList.firstOrNull {
            camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return
        try {
            camera.setTorchMode(id, !torchOn)
        } catch (_: Exception) {
        }
    }

    fun toggleRinger() {
        try {
            audio.ringerMode =
                if (ringerNormal) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
            ringerNormal = !ringerNormal
        } catch (_: SecurityException) {
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Tile(Icons.Rounded.FlashlightOn, torchOn) { toggleTorch() }
            Tile(if (ringerNormal) Icons.Rounded.VolumeUp else Icons.Rounded.Vibration, !ringerNormal) {
                toggleRinger()
            }
            Tile(Icons.Rounded.Wifi, false) {
                ctx.open(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
                onClose()
            }
            Tile(Icons.Rounded.Bluetooth, false) {
                ctx.open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                onClose()
            }
            Tile(Icons.Rounded.CameraAlt, false) {
                ctx.open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                onClose()
            }
            Tile(Icons.Rounded.EditNote, false) {
                ctx.open(Intent(ctx, NoteActivity::class.java))
                onClose()
            }
        }

        // Ses ve parlaklık yan yana, küçük kaydırıcılar.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.VolumeUp, null, tint = PanelGray, modifier = Modifier.size(18.dp))
            Slider(
                value = volume,
                onValueChange = {
                    volume = it
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * maxVolume).roundToInt(), 0)
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                colors = sliderColors,
            )
            Icon(Icons.Rounded.BrightnessMedium, null, tint = PanelGray, modifier = Modifier.size(18.dp))
            if (canWrite) {
                Slider(
                    value = brightness,
                    onValueChange = {
                        brightness = it
                        writeBrightness(ctx, it)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    colors = sliderColors,
                )
            } else {
                Text(
                    "İzin ver",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            ctx.open(
                                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                            )
                            onClose()
                        }
                        .padding(8.dp),
                )
            }
        }

        MiniMusicCard()
    }
}

private fun readBrightness(ctx: Context): Float =
    (Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f).coerceIn(0f, 1f)

/** Kaydırıcı oynayınca otomatik parlaklığı kapatıp elle parlaklık ayarlar. */
private fun writeBrightness(ctx: Context, value: Float) {
    try {
        val cr = ctx.contentResolver
        Settings.System.putInt(
            cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, (value * 255).roundToInt().coerceIn(1, 255))
    } catch (_: Exception) {
    }
}

@Composable
private fun Tile(icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (on) Color.White else Color(0xFF2C2C2E))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (on) Color.Black else Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun MiniMusicCard() {
    val music by IslandBus.music.collectAsState()
    val m = music
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF1C1C1E))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val artMod = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
        val art = m?.art
        if (art != null) {
            Image(art.asImageBitmap(), null, artMod, contentScale = ContentScale.Crop)
        } else {
            Box(artMod.background(Color(0xFF3A3A3C)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                m?.title ?: "Çalan müzik yok",
                color = if (m != null) Color.White else PanelGray,
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (m != null && m.artist.isNotBlank()) {
                Text(m.artist, color = PanelGray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (m != null) {
            Icon(
                if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null,
                tint = Color.White,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable {
                        val tc = IslandBus.controller?.transportControls
                        if (m.playing) tc?.pause() else tc?.play()
                    }
                    .padding(8.dp),
            )
            Icon(
                Icons.Rounded.SkipNext, null,
                tint = Color.White,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable { IslandBus.controller?.transportControls?.skipToNext() }
                    .padding(8.dp),
            )
        }
    }
}

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}
