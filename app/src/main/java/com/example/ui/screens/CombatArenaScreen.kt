package com.example.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.HitEvent
import com.example.data.model.MatchLaunchConfig
import com.example.data.model.MatchSummary
import com.example.data.model.RoomPlayerState
import com.example.data.model.UserProfile
import com.example.data.model.WeaponType
import com.example.game.HudSnapshot
import com.example.game.OutgoingNetworkState
import com.example.game.VanguardGameEngine
import com.example.game.renderTacticalMinimap
import com.example.game.renderVanguardArena
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.OpticsCyan
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.ShieldLime
import com.example.ui.theme.SteelSurface
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.VoidSlate
import kotlin.math.hypot

@Composable
fun CombatArenaScreen(
    config: MatchLaunchConfig,
    profile: UserProfile,
    localUid: String,
    remotePlayers: List<RoomPlayerState>,
    incomingHits: List<HitEvent>,
    onNetworkStateSync: (OutgoingNetworkState) -> Unit,
    onRemoteHitReported: (targetUid: String, damage: Int, weapon: WeaponType) -> Unit,
    onAckHit: (String) -> Unit,
    onMatchFinished: (MatchSummary) -> Unit,
    onSaveSettings: (Double, Boolean, Boolean) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val vibrator = remember(context) { getVibrator(context) }

    var summary by remember { mutableStateOf<MatchSummary?>(null) }
    var paused by remember { mutableStateOf(false) }
    var hud by remember { mutableStateOf(HudSnapshot(mode = config.mode, targetKills = config.targetKills)) }
    var frameTick by remember { mutableIntStateOf(0) }

    var sensitivity by remember { mutableFloatStateOf(profile.sensitivity.toFloat().coerceIn(0.5f, 2f)) }
    var autoFire by remember { mutableStateOf(profile.autoFire) }
    var aimAssist by remember { mutableStateOf(profile.aimAssist) }

    val engine = remember(config, localUid) {
        VanguardGameEngine(
            config = config,
            profile = profile,
            localUid = localUid,
            onLocalHitFeedback = { isKill -> pulseVibrate(vibrator, if (isKill) 45L else 14L, if (isKill) 200 else 90) },
            onLocalDamaged = { pulseVibrate(vibrator, 24L, 140) },
            onFireHaptic = { pulseVibrate(vibrator, 8L, 60) },
            onNetworkStateSync = onNetworkStateSync,
            onRemoteHitReported = onRemoteHitReported,
            onMatchFinished = { result ->
                summary = result
                onMatchFinished(result)
            }
        )
    }

    // Back button pauses or exits gracefully
    BackHandler {
        if (summary != null) onExit() else {
            paused = !paused
            engine.paused = paused
        }
    }

    LaunchedEffect(remotePlayers) {
        if (config.isMultiplayer) engine.syncRemotePlayers(remotePlayers)
    }

    LaunchedEffect(incomingHits) {
        if (config.isMultiplayer) engine.applyIncomingHits(incomingHits, onAckHit)
    }

    LaunchedEffect(sensitivity, autoFire, aimAssist) {
        engine.sensitivity = sensitivity
        engine.autoFire = autoFire
        engine.aimAssist = aimAssist
    }

    // Smooth 60 FPS game loop driven by Choreographer frame timestamps
    LaunchedEffect(engine) {
        var lastNanos = 0L
        var hudAccum = 0f
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos == 0L) lastNanos = nanos
                val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = nanos
                engine.step(dt)
                frameTick++
                hudAccum += dt
                if (hudAccum >= 0.05f) {
                    hudAccum = 0f
                    hud = engine.hudSnapshot
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(VoidSlate)) {
        // Live 2.5D Tactical TPP Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read frameTick so Compose redraws smoothly each frame
            if (frameTick >= 0) {
                renderVanguardArena(engine)
            }
        }

        // Top Tactical HUD bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Tactical Radar Minimap
                Box(modifier = Modifier.size(width = 104.dp, height = 78.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (frameTick >= 0) renderTacticalMinimap(engine)
                    }
                }

                // Match Score Pill
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VoidSlate.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, PanelStroke)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = hud.team0Score.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            color = OpticsCyan
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatClock(hud.timeRemainingSec),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            Text(
                                text = "FT${hud.targetKills}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TacticalAmber
                            )
                        }
                        Text(
                            text = hud.team1Score.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            color = AlertCrimson
                        )
                    }
                }

                // Pause button (48dp accessible touch target)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VoidSlate.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, PanelStroke)
                ) {
                    IconButton(
                        onClick = {
                            paused = !paused
                            engine.paused = paused
                        },
                        modifier = Modifier.testTag("pause_match_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = "Pause match",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Compact Kill Feed
            if (hud.killFeed.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier.align(Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    hud.killFeed.take(2).forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = VoidSlate.copy(alpha = 0.72f),
                            border = BorderStroke(
                                1.dp,
                                if (entry.localInvolved) TacticalAmber.copy(alpha = 0.7f) else PanelStroke
                            )
                        ) {
                            Text(
                                text = "${entry.killer}  [${entry.weapon}]  ${entry.victim}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (entry.localInvolved) TacticalAmber else Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // Respawn Banner
        if (!hud.alive && summary == null) {
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = RoundedCornerShape(14.dp),
                color = VoidSlate.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, AlertCrimson)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("ELIMINATED", style = MaterialTheme.typography.headlineMedium, color = AlertCrimson)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "REDEPLOYING IN ${"%.1f".format(hud.respawnSec)}S",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
        }

        // Bottom Dual-Thumb Smooth Controls & Tactical Status
        if (!paused && summary == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                // Action button strip (Dash, Frag, Reload, Swap)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TacticalActionButton(
                        icon = Icons.Rounded.SwapHoriz,
                        contentDescription = "Switch weapon",
                        accent = OpticsCyan,
                        readyFraction = 1f,
                        onClick = { engine.triggerSwapWeapon() },
                        tag = "swap_weapon_button"
                    )
                    Spacer(Modifier.width(10.dp))
                    TacticalActionButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Reload weapon",
                        accent = if (hud.reloading) TacticalAmber else Color.White,
                        readyFraction = if (hud.reloading) hud.reloadProgress else 1f,
                        onClick = { engine.triggerReload() },
                        tag = "reload_button"
                    )
                    Spacer(Modifier.width(10.dp))
                    TacticalActionButton(
                        icon = Icons.Rounded.LocalFireDepartment,
                        contentDescription = "Throw frag grenade",
                        accent = Color(0xFFFF7A18),
                        readyFraction = hud.grenadeReadyFraction,
                        onClick = { engine.triggerGrenade() },
                        tag = "grenade_button"
                    )
                    Spacer(Modifier.width(10.dp))
                    TacticalActionButton(
                        icon = Icons.Rounded.Bolt,
                        contentDescription = "Tactical dash roll",
                        accent = TacticalAmber,
                        readyFraction = hud.dashReadyFraction,
                        onClick = { engine.triggerDash() },
                        tag = "dash_button"
                    )
                }

                // Dual Virtual Joysticks + Center HP/Ammo Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    VirtualJoystickPad(
                        ringColor = OpticsCyan,
                        label = "MOVE",
                        modifier = Modifier.size(134.dp).testTag("move_joystick"),
                        onVectorChanged = { x, y, _ ->
                            engine.moveInputX = x
                            engine.moveInputY = y
                        }
                    )

                    // Compact HP & Ammo Telemetry Cluster
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = VoidSlate.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, PanelStroke),
                        modifier = Modifier.padding(bottom = 14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${hud.hp} HP",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hud.hp > 40) ShieldLime else AlertCrimson
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(74.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((hud.hp.toFloat() / hud.maxHp).coerceIn(0f, 1f))
                                        .height(5.dp)
                                        .background(if (hud.hp > 40) ShieldLime else AlertCrimson)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (hud.reloading) "RELOAD" else "${hud.ammo}/${hud.maxAmmo}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TacticalAmber
                            )
                            Text(
                                text = hud.weapon.roleLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    VirtualJoystickPad(
                        ringColor = TacticalAmber,
                        label = "AIM • FIRE",
                        modifier = Modifier.size(134.dp).testTag("aim_joystick"),
                        onVectorChanged = { x, y, engaged ->
                            engine.aimInputX = x
                            engine.aimInputY = y
                            engine.aimEngaged = engaged
                        }
                    )
                }
            }
        }

        // Pause & Smooth Controls Settings Overlay
        if (paused && summary == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(VoidSlate.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SteelSurface,
                    border = BorderStroke(1.dp, PanelStroke),
                    modifier = Modifier.padding(24.dp).widthIn(max = 380.dp).fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("TACTICAL PAUSE", style = MaterialTheme.typography.headlineMedium, color = TacticalAmber)
                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = "AIM SENSITIVITY  ${"%.1f".format(sensitivity)}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Slider(
                            value = sensitivity,
                            onValueChange = { sensitivity = it },
                            valueRange = 0.5f..2.0f,
                            colors = SliderDefaults.colors(thumbColor = TacticalAmber, activeTrackColor = TacticalAmber)
                        )

                        ToggleRow("Auto-Fire On Target", autoFire) { autoFire = it }
                        ToggleRow("Magnetic Aim Assist", aimAssist) { aimAssist = it }

                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                onSaveSettings(sensitivity.toDouble(), autoFire, aimAssist)
                                paused = false
                                engine.paused = false
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("resume_match_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = VoidSlate)
                        ) {
                            Text("RESUME", style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                onSaveSettings(sensitivity.toDouble(), autoFire, aimAssist)
                                onExit()
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("leave_match_button"),
                            border = BorderStroke(1.dp, AlertCrimson)
                        ) {
                            Text("LEAVE MATCH", color = AlertCrimson, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Post-Match Victory / Defeat Summary
        summary?.let { res ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(VoidSlate.copy(alpha = 0.86f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = SteelSurface,
                    border = BorderStroke(1.5.dp, if (res.victory) TacticalAmber else AlertCrimson),
                    modifier = Modifier.padding(24.dp).widthIn(max = 400.dp).fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (res.victory) "VICTORY" else "DEFEAT",
                            style = MaterialTheme.typography.displayMedium,
                            color = if (res.victory) TacticalAmber else AlertCrimson
                        )
                        Text(
                            text = "${res.team0Score}  —  ${res.team1Score}  •  MVP: ${res.mvpCallsign}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SummaryStat("KILLS", res.kills.toString(), OpticsCyan, Modifier.weight(1f))
                            SummaryStat("DEATHS", res.deaths.toString(), AlertCrimson, Modifier.weight(1f))
                            SummaryStat("XP", "+${res.xpEarned}", TacticalAmber, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = onExit,
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("return_lobby_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = VoidSlate)
                        ) {
                            Text("RETURN TO BASE", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VirtualJoystickPad(
    ringColor: Color,
    label: String,
    modifier: Modifier = Modifier,
    onVectorChanged: (Float, Float, Boolean) -> Unit
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var active by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    active = true
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    val maxRadius = (minOf(size.width, size.height) * 0.42f).coerceAtLeast(1f)

                    fun emitPos(pos: Offset) {
                        val dx = pos.x - center.x
                        val dy = pos.y - center.y
                        val dist = hypot(dx, dy)
                        val clamped = dist.coerceAtMost(maxRadius)
                        val nx = if (dist > 0.001f) (dx / dist) * (clamped / maxRadius) else 0f
                        val ny = if (dist > 0.001f) (dy / dist) * (clamped / maxRadius) else 0f
                        knobOffset = Offset(nx * maxRadius, ny * maxRadius)
                        onVectorChanged(nx, ny, true)
                    }

                    emitPos(down.position)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change != null) {
                            emitPos(change.position)
                            change.consume()
                        }
                    } while (change != null && change.pressed)

                    active = false
                    knobOffset = Offset.Zero
                    onVectorChanged(0f, 0f, false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = minOf(size.width, size.height) * 0.45f
            drawCircle(
                color = VoidSlate.copy(alpha = if (active) 0.58f else 0.34f),
                radius = r
            )
            drawCircle(
                color = ringColor.copy(alpha = if (active) 0.85f else 0.4f),
                radius = r,
                style = Stroke(width = 3f)
            )
            drawCircle(
                color = ringColor.copy(alpha = if (active) 0.92f else 0.52f),
                radius = r * 0.4f,
                center = center + knobOffset
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.78f),
                radius = r * 0.14f,
                center = center + knobOffset
            )
        }
        if (!active) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.48f),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun TacticalActionButton(
    icon: ImageVector,
    contentDescription: String,
    accent: Color,
    readyFraction: Float,
    onClick: () -> Unit,
    tag: String
) {
    val isReady = readyFraction >= 0.99f
    Box(contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { readyFraction },
            modifier = Modifier.size(54.dp),
            color = accent,
            trackColor = VoidSlate.copy(alpha = 0.65f),
            strokeWidth = 3.dp
        )
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = if (isReady) SteelSurface.copy(alpha = 0.92f) else VoidSlate.copy(alpha = 0.75f),
            border = BorderStroke(1.dp, if (isReady) accent.copy(alpha = 0.8f) else PanelStroke),
            modifier = Modifier.size(48.dp).testTag(tag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (isReady) accent else Color.White.copy(alpha = 0.42f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Color.White)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = VoidSlate, checkedTrackColor = TacticalAmber)
        )
    }
}

@Composable
private fun SummaryStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = ElevatedPanel,
        border = BorderStroke(1.dp, PanelStroke)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatClock(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%d:%02d".format(m, s)
}

private fun getVibrator(context: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

private fun pulseVibrate(vibrator: Vibrator?, millis: Long, amp: Int) {
    if (vibrator == null || !vibrator.hasVibrator()) return
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(millis, amp.coerceIn(1, 255)))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(millis)
        }
    } catch (_: Exception) {
    }
}
