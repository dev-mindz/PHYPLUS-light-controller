package com.h4control

import com.h4control.ui.StatusBarShade
import com.h4control.ui.applySystemBars
import androidx.compose.runtime.withFrameNanos
import android.view.ViewTreeObserver
import android.view.View
import android.os.SystemClock
import android.content.res.Configuration
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.ActivityNotFoundException
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.h4control.audio.MusicInput
import com.h4control.effects.Effect
import com.h4control.ui.BeamColors
import com.h4control.ui.BeamSnackbar
import com.h4control.ui.BeamSnackbarHost
import com.h4control.ui.CustomEffectEditor
import com.h4control.ui.DebugScreen
import com.h4control.ui.DebugTab
import com.h4control.ui.DefaultAccent
import com.h4control.ui.H4
import com.h4control.ui.H4Theme
import com.h4control.ui.LocalShowHints
import com.h4control.ui.LocalSnackbar
import com.h4control.ui.MainScreen
import com.h4control.ui.MainViewModel
import com.h4control.ui.MaxContentWidth
import com.h4control.ui.SetupScreen
import com.h4control.ui.SlideOverScreen
import com.h4control.ui.SnackbarLayer
import com.h4control.ui.SnackbarMargin
import com.h4control.ui.Space
import com.h4control.ui.TileEditDialog
import com.h4control.ui.UpdateSection
import com.h4control.ui.sheet.EffectsSheet
import com.h4control.ui.shareTouches
import com.h4control.ui.twoPane
import com.h4control.update.UpdateNotification
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The full screens; the effects sheet and the editor slide in over [MAIN]. */
private enum class Screen { MAIN, SETUP, DEBUG }

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    private var permsOk by mutableStateOf(false)
    private var btOn by mutableStateOf(true)
    private val snackbar = BeamSnackbar(lifecycleScope)

    // ---- in-app updater (only with BuildConfig.UPDATER)
    private val updater get() = (application as H4App).updater

    /** The update notification was tapped. */
    private var openUpdates by mutableStateOf(false)

    private val requiredPerms: Array<String>
        get() = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }.toTypedArray()

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refreshPerms() }

    private val enableBt =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { btOn = vm.c.bus.bluetoothEnabled }

    // ---- music mode: microphone permission first (mic and phone audio both need it)
    private var pendingMusic: MusicInput.Source? = null
    private var pendingLamps: Set<Int>? = null

    private val audioPerm =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            val src = pendingMusic
            pendingMusic = null
            if (!ok) {
                snackbar.show("Music mode needs the audio permission")
            } else if (src != null) {
                startMusic(src, pendingLamps)
            }
        }

    /** @param lamps lamps of the preset that starts music mode; null = the selection. */
    fun startMusic(src: MusicInput.Source, lamps: Set<Int>? = null) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingMusic = src
            pendingLamps = lamps
            audioPerm.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val on = when (src) {
            MusicInput.Source.MIC -> vm.c.startMusicMic(lamps)
            MusicInput.Source.PHONE -> vm.c.startMusicPhone(lamps)
        }
        if (!on) snackbar.show(vm.c.music.status.value ?: "Music mode could not start")
    }

    private fun refreshPerms() {
        permsOk = requiredPerms.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BeamColors.phoneDark = resources.configuration.isNight
        applySystemBars()
        holdFirstFrame()
        refreshPerms()
        if (!permsOk) {
            val ask = requiredPerms.toMutableList()
            if (Build.VERSION.SDK_INT >= 33) ask += Manifest.permission.POST_NOTIFICATIONS
            permLauncher.launch(ask.toTypedArray())
        }
        if (savedInstanceState == null) openUpdates = intent?.action == UpdateNotification.ACTION_SHOW_UPDATE
        if (BuildConfig.UPDATER) {
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.RESUMED) { updater.downloaded.collect { installUpdate() } }
            }
        }

        setContent {
            val themeCfg by vm.config.collectAsStateWithLifecycle()
            LaunchedEffect(themeCfg.loaded, themeCfg.accent, themeCfg.theme) {
                if (!themeCfg.loaded) return@LaunchedEffect
                BeamColors.accent = themeCfg.accent?.let { Color(it) } ?: DefaultAccent
                BeamColors.theme = themeCfg.theme
                colorsSet = true
                withFrameNanos { } // the frame that is drawn with these colours
                colorsReady = true
            }
            LaunchedEffect(Unit) {
                delay(MAX_HOLD_MS)
                colorsSet = true
            }
            LaunchedEffect(BeamColors.theme, BeamColors.phoneDark) { applySystemBars() }
            // Buttons and the top bar fade to a new colour, so they must not exist before the stored one is set.
            if (!colorsSet) return@setContent
            H4Theme {
                // Bluetooth on/off for the banner: the system says when the adapter state changes
                // (also while the app is in the background), so no polling is needed.
                DisposableEffect(Unit) {
                    val receiver = object : BroadcastReceiver() {
                        override fun onReceive(context: Context, intent: Intent) {
                            btOn = vm.c.bus.bluetoothEnabled
                        }
                    }
                    ContextCompat.registerReceiver(
                        this@MainActivity, receiver,
                        IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
                    )
                    btOn = vm.c.bus.bluetoothEnabled
                    onDispose { unregisterReceiver(receiver) }
                }
                CompositionLocalProvider(LocalShowHints provides themeCfg.debug, LocalSnackbar provides snackbar) {
                    // Tablets / landscape: content keeps a readable phone-like width, centred (M3 max width).
                    Box(Modifier.fillMaxSize().background(H4.Bg)) {
                        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                            MaxContentWidth { App() }
                        }
                        StatusBarShade()
                    }
                }
            }
        }
    }

    /** The stored accent and theme are set (or took too long): the screens may be built. */
    private var colorsSet by mutableStateOf(false)

    /** The stored accent and theme are on screen. */
    private var colorsReady = false

    /**
     * Keeps Android's start screen until the stored colours are loaded, so the app never flashes in the
     * wrong theme. A second at most: whatever happens to the settings, the app must open.
     */
    private fun holdFirstFrame() {
        val content = findViewById<View>(android.R.id.content)
        val latest = SystemClock.uptimeMillis() + MAX_HOLD_MS
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!colorsReady && SystemClock.uptimeMillis() < latest) return false
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }

    /** The phone switches between light and dark: the app follows without a restart, effects go on. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        BeamColors.phoneDark = newConfig.isNight
    }

    private val Configuration.isNight get() = uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    /** The app was opened: the daily look for a newer version (never in the demo mode of the tests). */
    override fun onStart() {
        super.onStart()
        if (!BuildConfig.UPDATER || (application as H4App).controller.bus.demo) return
        lifecycleScope.launch {
            val release = updater.checkOnOpen() ?: return@launch
            UpdateNotification.show(this@MainActivity, release)
            snackbar.show("${BuildConfig.APP_NAME} ${release.versionName} is available, see Settings")
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == UpdateNotification.ACTION_SHOW_UPDATE) openUpdates = true
    }

    /**
     * Hands the downloaded APK to Android's installer. That asks for the permission to install apps the
     * first time, shows its own errors, and keeps the settings. It closes the app, so what runs stops
     * first: the lamps then keep their normal light instead of a random moment of an effect.
     */
    private fun installUpdate() {
        lifecycleScope.launch {
            val apk = updater.apkToInstall() ?: return@launch
            if (vm.running.value != null) vm.stopEffect()
            val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.logs", apk)
            try {
                startActivity(
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                )
            } catch (_: ActivityNotFoundException) {
                updater.installerMissing()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPerms()
    }

    @Composable
    private fun App() {
        var setupOpen by rememberSaveable { mutableStateOf(false) }
        var setupFocus by rememberSaveable { mutableStateOf<Int?>(null) }
        var effectsOpen by rememberSaveable { mutableStateOf(false) }
        var editIndex by rememberSaveable { mutableStateOf<Int?>(null) }
        var debugOpen by rememberSaveable { mutableStateOf(false) }
        var debugTab by rememberSaveable { mutableStateOf(DebugTab.LOG) }
        // "" = new custom effect, an id = edit that one, null = editor closed
        var customEdit by rememberSaveable { mutableStateOf<String?>(null) }
        val cfg by vm.config.collectAsStateWithLifecycle()
        val locked by vm.locked.collectAsStateWithLifecycle()
        // Locked = no Effects page, however it was opened (e.g. with another finger while the lock was
        // held). What runs goes on. Closed for good: unlocking must not bring the page back.
        LaunchedEffect(locked) {
            if (locked) {
                effectsOpen = false
                customEdit = null
            }
        }

        // From the update notification: Settings, whatever was open.
        var showUpdates by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(openUpdates) {
            if (openUpdates) {
                openUpdates = false
                if (customEdit != null) vm.leaveEditor()
                customEdit = null
                effectsOpen = false
                debugOpen = false
                showUpdates = true
                setupOpen = true
            }
        }
        val updateNews = BuildConfig.UPDATER && updater.state.collectAsStateWithLifecycle().value.news

        val banner: @Composable () -> Unit = {
            when {
                !permsOk -> Banner("Bluetooth permission is needed to find and control the lights.", "Grant") {
                    permLauncher.launch(requiredPerms)
                }
                !btOn -> Banner("Bluetooth is off.", "Turn on") {
                    try {
                        enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                    } catch (_: SecurityException) {
                    }
                }
            }
        }

        // Material 3 shared-axis (X) transition between the full screens: forward slides in from the
        // right, back slides out to the right. Main = level 0, the other screens = level 1.
        val screen = when {
            debugOpen -> Screen.DEBUG
            setupOpen -> Screen.SETUP
            else -> Screen.MAIN
        }
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                val forward = targetState != Screen.MAIN
                val dir = if (forward) 1 else -1
                val enter = slideInHorizontally(
                    tween(400, easing = FastOutSlowInEasing),
                ) { w -> dir * w / 5 } + fadeIn(tween(250, delayMillis = 100))
                val exit = slideOutHorizontally(
                    tween(400, easing = FastOutSlowInEasing),
                ) { w -> -dir * w / 5 } + fadeOut(tween(100))
                enter togetherWith exit
            },
            label = "screen",
        ) { target ->
            when (target) {
                Screen.DEBUG -> DebugScreen(vm, debugTab) { debugOpen = false }
                Screen.SETUP -> SetupScreen(
                    vm, setupFocus,
                    onDone = { setupOpen = false; setupFocus = null; showUpdates = false },
                    onEdit = { editIndex = it.index },
                    onOpenDebug = { debugTab = it; debugOpen = true },
                    bluetoothOn = btOn,
                    updates = if (BuildConfig.UPDATER) ({ UpdateSection(updater, onInstall = ::installUpdate) }) else null,
                    showUpdates = showUpdates,
                )
                Screen.MAIN -> MainScreen(
                    vm, banner,
                    updateAvailable = updateNews,
                    onOpenSetup = { setupFocus = it; setupOpen = true },
                    onOpenEffects = { effectsOpen = true },
                    onOpenDebug = { debugTab = DebugTab.LOG; debugOpen = true },
                    onEditTile = { if (!vm.locked.value) editIndex = it.index },
                    onPanic = {
                        vm.c.panic()
                        snackbar.show("Panic reset: solid lights restored")
                    },
                    onStartMusic = { src, lamps -> startMusic(src, lamps) },
                )
            }
        }
        val onMain = screen == Screen.MAIN
        BoxWithConstraints(Modifier.fillMaxSize().then(if (onMain) Modifier.shareTouches() else Modifier)) {
            // On the main screen over the Effects button at the bottom, so it never covers brightness or
            // colour. In landscape that button is in the right pane, 4 dp wider than half the screen.
            BeamSnackbarHost(
                SnackbarLayer.SCREEN,
                if (onMain && twoPane) Modifier.align(Alignment.BottomEnd).width(maxWidth / 2 + Space.XS)
                else Modifier.align(Alignment.BottomCenter).padding(bottom = if (onMain) Space.L - SnackbarMargin else 0.dp),
                tapThrough = onMain,
            )
        }
        if (screen == Screen.MAIN && effectsOpen && !locked) {
            EffectsSheet(
                vm,
                onDismiss = { effectsOpen = false },
                onEditCustom = { id -> vm.enterEditor(); customEdit = id ?: "" },
                onStartMusic = { startMusic(it) },
            )
        }

        // The custom effect editor slides in over the effects sheet, which stays open underneath with
        // its tab and scroll position, and is there again when the editor slides away.
        customEdit?.let { editing ->
            SlideOverScreen(
                onClosed = {
                    customEdit = null
                    vm.leaveEditor() // closed with the back gesture
                },
            ) { close ->
                CustomEffectEditor(vm, editing.ifEmpty { null }, onClose = close)
            }
        }

        editIndex?.let { idx ->
            val slot = cfg.slots.getOrNull(idx)
            if (slot == null) {
                editIndex = null
            } else {
                val blinking by vm.c.identifying.collectAsStateWithLifecycle()
                TileEditDialog(
                    slot = slot,
                    deviceName = slot.mac?.let { cfg.deviceNames[it] },
                    blinkState = slot.mac?.let { blinking[it] },
                    onBlink = { slot.mac?.let { vm.c.identify(it) } },
                    onRename = { vm.c.rename(idx, it); editIndex = null },
                    onReassign = { editIndex = null; setupFocus = idx; setupOpen = true },
                    onUnassign = { vm.c.assign(idx, null); editIndex = null },
                    onDismiss = { editIndex = null },
                )
            }
        }
    }

    private companion object {
        /** Longest wait for the settings before the app opens anyway. */
        const val MAX_HOLD_MS = 1_000L
    }

    @Composable
    private fun Banner(text: String, action: String, onClick: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer)
                // The button text (12 dp inside the button) ends on the 16 dp side margin.
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClick) { Text(action) }
        }
    }
}
