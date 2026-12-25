package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.security.configureAppCheck
import com.example.ui.screens.ApiKeysScreen
import com.example.ui.screens.AudioControlsScreen
import com.example.ui.screens.DiagnosticsAndMoreScreen
import com.example.ui.screens.EnginesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LanguageDialectsScreen
import com.example.ui.screens.OverlaySettingsScreen
import com.example.ui.theme.CyanNeon
import com.example.ui.theme.FayroozTheme
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavySurface
import com.example.ui.viewmodel.FayroozViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch Intent BEFORE any UI/ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            FayroozTheme {
                FayroozAppRoot()
            }
        }
    }
}

private data class NavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val primaryDestinations = listOf(
    NavDestination("home", "الرئيسية", Icons.Rounded.Home),
    NavDestination("engines", "المحركات", Icons.Rounded.Memory),
    NavDestination("dialects", "اللهجات", Icons.Rounded.Translate),
    NavDestination("audio", "الصوت", Icons.Rounded.GraphicEq),
    NavDestination("diagnostics", "الأداء", Icons.Rounded.MonitorHeart)
)

@Composable
fun FayroozAppRoot(vm: FayroozViewModel = viewModel()) {
    val ctx = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val banner by vm.statusBanner.collectAsStateWithLifecycle()
    var currentRoute by remember { mutableStateOf("home") }
    var diagnosticsTab by remember { mutableStateOf("perf") }

    LaunchedEffect(banner) {
        if (!banner.isNullOrBlank()) {
            snackbarHostState.showSnackbar(banner.orEmpty())
            vm.clearBanner()
        }
    }

    // Back handler returns secondary screens to Home cleanly
    BackHandler(enabled = currentRoute != "home") {
        currentRoute = "home"
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val data = res.data
        if (res.resultCode == Activity.RESULT_OK && data != null) {
            vm.startCaptureService(res.resultCode, data)
        }
    }

    fun launchProjectionConsent() {
        val mpm = ctx.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        launchProjectionConsent()
    }

    val recordAudioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                launchProjectionConsent()
            }
        }
    }

    fun requestStartSystemCapture() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            recordAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchProjectionConsent()
        }
    }

    fun openOverlayAndShow() {
        if (Settings.canDrawOverlays(ctx)) {
            vm.showOverlayOnlyService()
        } else {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${ctx.packageName}")
            )
            runCatching { ctx.startActivity(intent) }
        }
    }

    fun navigate(route: String) {
        when (route) {
            "presets" -> {
                diagnosticsTab = "presets"
                currentRoute = "diagnostics"
            }
            "history" -> {
                diagnosticsTab = "history"
                currentRoute = "diagnostics"
            }
            "privacy" -> {
                diagnosticsTab = "privacy"
                currentRoute = "diagnostics"
            }
            "diagnostics" -> {
                diagnosticsTab = "perf"
                currentRoute = "diagnostics"
            }
            else -> currentRoute = route
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = NavyDeep,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = NavySurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        primaryDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route ||
                                (dest.route == "engines" && currentRoute == "keys") ||
                                (dest.route == "audio" && currentRoute == "overlay")
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigate(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${dest.route}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NavyDeep,
                                    selectedTextColor = CyanNeon,
                                    indicatorColor = CyanNeon,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = NavySurface,
                        modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        primaryDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigate(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) }
                            )
                        }
                        NavigationRailItem(
                            selected = currentRoute == "keys",
                            onClick = { navigate("keys") },
                            icon = { Icon(Icons.Rounded.Key, contentDescription = "المفاتيح") },
                            label = { Text("المفاتيح") }
                        )
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 900.dp).fillMaxSize()) {
                        when (currentRoute) {
                            "home" -> HomeScreen(
                                vm = vm,
                                onRequestStartCapture = ::requestStartSystemCapture,
                                onStopCapture = { vm.stopCaptureService() },
                                onOpenOverlayPermissionAndShow = ::openOverlayAndShow,
                                onNavigate = ::navigate
                            )
                            "engines" -> EnginesScreen(vm)
                            "keys" -> ApiKeysScreen(vm)
                            "dialects" -> LanguageDialectsScreen(vm)
                            "audio" -> AudioControlsScreen(vm)
                            "overlay" -> OverlaySettingsScreen(vm, ::openOverlayAndShow)
                            "diagnostics" -> DiagnosticsAndMoreScreen(vm, diagnosticsTab)
                            else -> HomeScreen(
                                vm = vm,
                                onRequestStartCapture = ::requestStartSystemCapture,
                                onStopCapture = { vm.stopCaptureService() },
                                onOpenOverlayPermissionAndShow = ::openOverlayAndShow,
                                onNavigate = ::navigate
                            )
                        }
                    }
                }
            }
        }
    }
}
