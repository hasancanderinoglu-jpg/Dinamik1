package com.example.dynamicisland

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val CardBg = Color(0xFF1C1C1E)
private val GreenC = Color(0xFF30D158)
private val RedC = Color(0xFFFF453A)
private val PinkC = Color(0xFFFF5A7A)
private val GrayC = Color(0xFF8E8E93)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        IslandPrefs.init(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color.Black, surface = Color.Black)) {
                Surface(Modifier.fillMaxSize(), color = Color.Black) { SetupScreen() }
            }
        }
    }
}

@Composable
private fun SetupScreen() {
    val ctx = LocalContext.current

    // Ayarlardan dönünce izin durumlarını yeniden oku.
    var refresh by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val overlayOk = remember(refresh) { Settings.canDrawOverlays(ctx) }
    val listenerOk = remember(refresh) {
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    }
    val a11yOk = remember(refresh) {
        (Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: "").contains("IslandAccessibilityService")
    }
    val running by IslandBus.serviceRunning.collectAsState()
    val showClock by IslandPrefs.showClock.collectAsState()
    val showPreview by IslandPrefs.showPreview.collectAsState()
    val showCharging by IslandPrefs.showCharging.collectAsState()
    val haptics by IslandPrefs.haptics.collectAsState()
    val autoStart by IslandPrefs.autoStart.collectAsState()
    val scale by IslandPrefs.sizeScale.collectAsState()
    val yOff by IslandPrefs.yOffsetDp.collectAsState()
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
    }

    fun startIsland() {
        ContextCompat.startForegroundService(ctx, Intent(ctx, IslandService::class.java))
    }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        startIsland()
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IslandPreview()

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Dynamic Island", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                "Kamera deliğinin altında müzik, arama, bildirim, zamanlayıcı ve şarj bilgisi gösterir.",
                fontSize = 14.sp, color = GrayC,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (running) GreenC else GrayC)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (running) "Çalışıyor" else "Durdu",
                color = if (running) GreenC else GrayC, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Text("Sürüm $version", color = GrayC, fontSize = 12.sp)
        }

        Text("İZİNLER", color = GrayC, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        PermissionCard(
            icon = Icons.Rounded.Layers,
            title = "Diğer uygulamaların üzerinde göster",
            description = "Adayı ekranın üstüne çizmek için gerekli.",
            granted = overlayOk,
        ) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
            )
        }
        PermissionCard(
            icon = Icons.Rounded.Notifications,
            title = "Bildirim erişimi",
            description = "Bildirim, arama, zamanlayıcı ve müziği okumak için gerekli.",
            granted = listenerOk,
        ) {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        PermissionCard(
            icon = Icons.Rounded.Accessibility,
            title = "Erişilebilirlik",
            description = "Video uygulamalarında adayı gizler. Ekran içeriği okunmaz.",
            granted = a11yOk,
            optional = true,
        ) {
            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        Text("AYARLAR", color = GrayC, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        SettingRow("Boşta küçük saati göster", showClock) { IslandPrefs.setClock(it) }
        SettingRow("Bildirim önizlemesi", showPreview) { IslandPrefs.setPreview(it) }
        SettingRow("Şarj animasyonu", showCharging) { IslandPrefs.setCharging(it) }
        SettingRow("Titreşim geri bildirimi", haptics) { IslandPrefs.setHaptics(it) }
        SettingRow("Telefon açılınca otomatik başlat", autoStart) { IslandPrefs.setAutoStart(it) }

        Text("GÖRÜNÜM", color = GrayC, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        SliderRow("Ada boyutu", "${(scale * 100).roundToInt()}%", scale, 0.8f..1.3f) { IslandPrefs.setScale(it) }
        SliderRow("Dikey konum", "${yOff.roundToInt()} dp", yOff, -24f..80f) { IslandPrefs.setYOffset(it) }
        TextButton(onClick = { IslandPrefs.resetLayout() }) { Text("Varsayılana döndür", color = GrayC) }

        Spacer(Modifier.height(4.dp))
        Button(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            enabled = overlayOk,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Color.Black,
                disabledContainerColor = Color(0xFF2C2C2E),
                disabledContentColor = GrayC,
            ),
            onClick = {
                val needsNotifPermission = Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                if (needsNotifPermission) {
                    notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    startIsland()
                }
            },
        ) { Text("Adayı başlat", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        if (!overlayOk) {
            Text(
                "Başlatmak için önce \"Diğer uygulamaların üzerinde göster\" iznini ver.",
                color = GrayC, fontSize = 12.sp,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = {
                IslandBus.flash(IslandEvent.Notice("test", "Dynamic Island", "Merhaba!", "Ada çalışıyor ✓", null, null))
            }) { Text("Örnek bildirim", color = Color.White) }
            TextButton(onClick = { IslandBus.flashCharging() }) {
                Text("Şarj animasyonu", color = Color.White)
            }
        }
        TextButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = { ctx.stopService(Intent(ctx, IslandService::class.java)) },
        ) { Text("Durdur", color = RedC, fontWeight = FontWeight.SemiBold) }

        Text(
            "İpucu: Android 13 ve üzerinde dışarıdan kurulan uygulamalarda bildirim erişimi ve " +
                "erişilebilirlik gri görünebilir. Uygulama bilgisi ekranında sağ üstteki ⋮ menüsünden " +
                "\"Kısıtlanmış ayarlara izin ver\" seçeneğini aç.",
            fontSize = 12.sp,
            color = GrayC,
        )
    }
}

/** Ayar ekranının üstündeki küçük canlı önizleme: ada saat ile müzik arasında genişleyip daralır. */
@Composable
private fun IslandPreview() {
    var wide by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2600)
            wide = !wide
        }
    }
    val width by animateDpAsState(
        if (wide) 210.dp else 92.dp,
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), label = "pw",
    )
    val height by animateDpAsState(
        if (wide) 40.dp else 30.dp,
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), label = "ph",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2A2A5A), Color(0xFF14142B)))),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier
                .padding(top = 22.dp)
                .size(width, height)
                .clip(CircleShape)
                .background(Color.Black)
                .border(1.dp, Color(0x22FFFFFF), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(wide, label = "pc") { isWide ->
                if (isWide) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.MusicNote, null, tint = PinkC, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Şimdi çalıyor", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Text("09:41", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    optional: Boolean = false,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CardBg)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Color(0xFF2C2C2E)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title + if (optional) " (isteğe bağlı)" else "",
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(description, color = GrayC, fontSize = 12.sp)
        }
        Spacer(Modifier.width(10.dp))
        if (granted) {
            Text("✓ Verildi", color = GreenC, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        } else {
            Button(
                onClick = onOpen,
                shape = CircleShape,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) { Text("Aç", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun SettingRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), color = Color.White, fontSize = 14.sp)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = GreenC,
                uncheckedTrackColor = Color(0xFF3A3A3C),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun SliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = Color.White, fontSize = 14.sp)
            Text(valueLabel, color = GrayC, fontSize = 13.sp)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color(0x33FFFFFF),
            ),
        )
    }
}
