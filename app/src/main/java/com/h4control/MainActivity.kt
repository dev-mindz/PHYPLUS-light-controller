package com.h4control

import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.togetherWith
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.ui.EffectsSheet
import com.h4control.ui.H4
import com.h4control.ui.BeamColors
import com.h4control.ui.DefaultAccent
import com.h4control.ui.H4Theme
import com.h4control.ui.MainScreen
import com.h4control.ui.MainViewModel
import com.h4control.ui.SetupScreen
import com.h4control.ui.TileEditDialog

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    private var permsOk by mutableStateOf(false)
    private var btOn by mutableStateOf(true)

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

    // ---- music mode: microphone permission, then (phone audio) the screen-capture consent
    private var pendingMusic: com.h4control.audio.MusicInput.Source? = null

    private val audioPerm =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            val src = pendingMusic
            pendingMusic = null
            if (!ok) {
                Toast.makeText(this, "Music mode needs the audio permission", Toast.LENGTH_LONG).show()
            } else if (src != null) {
                startMusic(src)
            }
        }

    fun startMusic(src: com.h4control.audio.MusicInput.Source) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingMusic = src
            audioPerm.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        when (src) {
            com.h4control.audio.MusicInput.Source.MIC -> vm.c.startMusicMic()
            com.h4control.audio.MusicInput.Source.PHONE -> vm.c.startMusicPhone()
        }
    }

    private fun refreshPerms() {
        permsOk = requiredPerms.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshPerms()
        if (!permsOk) {
            val ask = requiredPerms.toMutableList()
            if (Build.VERSION.SDK_INT >= 33) ask += Manifest.permission.POST_NOTIFICATIONS
            permLauncher.launch(ask.toTypedArray())
        }

        setContent {
            val themeCfg by vm.config.collectAsStateWithLifecycle()
            LaunchedEffect(themeCfg.accent) {
                BeamColors.accent = themeCfg.accent?.let { androidx.compose.ui.graphics.Color(it) } ?: DefaultAccent
            }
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
                androidx.compose.runtime.CompositionLocalProvider(com.h4control.ui.LocalShowHints provides themeCfg.debug) {
                    // Tablets / landscape: content keeps a readable phone-like width, centred (M3 max width).
                    Box(
                        Modifier.fillMaxSize().background(H4.Bg).safeDrawingPadding(),
                        contentAlignment = androidx.compose.ui.Alignment.TopCenter,
                    ) {
                        // Landscape uses two panes, so it may grow to the M3 maximum of 1040 dp.
                        val screen = androidx.compose.ui.platform.LocalConfiguration.current
                        val wide = screen.screenWidthDp > screen.screenHeightDp
                        Box(Modifier.widthIn(max = if (wide) 1040.dp else 640.dp).fillMaxSize()) { App() }
                    }
                }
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
        // "" = new custom effect, an id = edit that one, null = editor closed
        var customEdit by rememberSaveable { mutableStateOf<String?>(null) }
        val cfg by vm.config.collectAsStateWithLifecycle()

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
            debugOpen && cfg.debug -> "debug"
            setupOpen -> "setup"
            else -> "main"
        }
        androidx.compose.animation.AnimatedContent(
            targetState = screen,
            transitionSpec = {
                val forward = targetState != "main"
                val dir = if (forward) 1 else -1
                val enter = androidx.compose.animation.slideInHorizontally(
                    androidx.compose.animation.core.tween(400, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                ) { w -> dir * w / 5 } + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(250, delayMillis = 100))
                val exit = androidx.compose.animation.slideOutHorizontally(
                    androidx.compose.animation.core.tween(400, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                ) { w -> -dir * w / 5 } + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(100))
                enter togetherWith exit
            },
            label = "screen",
        ) { target ->
            when (target) {
                "debug" -> com.h4control.ui.DebugScreen(vm) { debugOpen = false }
                "setup" -> SetupScreen(
                    vm, setupFocus,
                    onDone = { setupOpen = false; setupFocus = null },
                    onEdit = { editIndex = it.index },
                )
                else -> MainScreen(
                    vm, banner,
                    onOpenSetup = { setupFocus = it; setupOpen = true },
                    onOpenEffects = { effectsOpen = true },
                    onOpenDebug = { debugOpen = true },
                    onEditTile = { if (!vm.locked.value) editIndex = it.index },
                    onPanic = {
                        vm.c.panic()
                        Toast.makeText(this@MainActivity, "Panic reset: solid lights restored", Toast.LENGTH_SHORT).show()
                    },
                    onStartMusic = { startMusic(it) },
                )
            }
        }
        if (screen == "main" && effectsOpen) {
            EffectsSheet(
                vm,
                onDismiss = { effectsOpen = false },
                onEditCustom = { id -> customEdit = id ?: "" },
                onStartMusic = { startMusic(it) },
            )
        }

        // The custom effect editor slides in over the effects sheet, which stays open underneath with
        // its tab and scroll position, and is there again when the editor slides away.
        customEdit?.let { editing ->
            com.h4control.ui.SlideOverScreen(
                onClosed = {
                    customEdit = null
                    if (vm.c.engine.running.value == com.h4control.effects.Effect.CUSTOM) vm.stopEffect()
                },
            ) { close ->
                com.h4control.ui.CustomEffectEditor(vm, editing.ifEmpty { null }, onClose = close)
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

    @Composable
    private fun Banner(text: String, action: String, onClick: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().background(androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer)
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.TextButton(onClick = onClick) { Text(action) }
        }
    }
}
