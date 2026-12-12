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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { SetupScreen() }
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

    fun startIsland() {
        ContextCompat.startForegroundService(ctx, Intent(ctx, IslandService::class.java))
    }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        startIsland()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("Dynamic Island", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(
            "Kamera deliğinin etrafında müzik, arama, bildirim, zamanlayıcı ve şarj bilgisi gösterir.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        PermissionRow(
            title = "Diğer uygulamaların üzerinde göster",
            description = "Adayı ekranın üstüne çizmek için gerekli.",
            granted = overlayOk,
        ) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
            )
        }
        PermissionRow(
            title = "Bildirim erişimi",
            description = "Bildirimleri, aramaları, zamanlayıcıyı ve müziği okumak için gerekli.",
            granted = listenerOk,
        ) {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        PermissionRow(
            title = "Erişilebilirlik (isteğe bağlı)",
            description = "Video uygulamaları açıkken adayı gizler. Ekran içeriği okunmaz.",
            granted = a11yOk,
        ) {
            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        Spacer(Modifier.height(8.dp))
        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = overlayOk,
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
        ) { Text("Adayı başlat") }
        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = { ctx.stopService(Intent(ctx, IslandService::class.java)) },
        ) { Text("Durdur") }

        Text(
            "İpucu: Android 13 ve üzerinde dışarıdan kurulan uygulamalarda bildirim erişimi ve erişilebilirlik " +
                "gri görünebilir. Uygulama bilgisi ekranında sağ üstteki ⋮ menüsünden " +
                "\"Kısıtlanmış ayarlara izin ver\" seçeneğini aç.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PermissionRow(title: String, description: String, granted: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(description, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (granted) {
            Text("✓ Verildi", color = MaterialTheme.colorScheme.primary)
        } else {
            TextButton(onClick = onOpen) { Text("Aç") }
        }
    }
}
