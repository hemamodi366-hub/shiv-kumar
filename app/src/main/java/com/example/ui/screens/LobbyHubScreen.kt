package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AccentColor
import com.example.data.model.ArenaMapId
import com.example.data.model.MatchMode
import com.example.data.model.MatchRecord
import com.example.data.model.MultiplayerRoom
import com.example.data.model.RoomPlayerState
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WeaponType
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.OpticsCyan
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.SteelSurface
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.VoidSlate

enum class HubTab(val label: String, val icon: ImageVector) {
    DEPLOY("DEPLOY", Icons.Rounded.PlayArrow),
    SQUAD("SQUAD", Icons.Rounded.Groups),
    ARMORY("ARMORY", Icons.Rounded.Tune)
}

@Composable
fun LobbyHubScreen(
    localUid: String,
    profile: UserProfile,
    historyState: UiState<List<MatchRecord>>,
    waitingRoomsState: UiState<List<MultiplayerRoom>>,
    activeRoom: MultiplayerRoom?,
    roomPlayers: List<RoomPlayerState>,
    selectedMap: ArenaMapId,
    selectedMode: MatchMode,
    isBusy: Boolean,
    statusMessage: String?,
    onClearStatus: () -> Unit,
    onSelectMap: (ArenaMapId) -> Unit,
    onSelectMode: (MatchMode) -> Unit,
    onLaunchSolo: () -> Unit,
    onCreateRoom: (Boolean) -> Unit,
    onJoinRoom: (String) -> Unit,
    onLeaveRoom: () -> Unit,
    onToggleReady: () -> Unit,
    onStartRoom: () -> Unit,
    onSaveLoadout: (String, WeaponType, WeaponType, AccentColor) -> Unit,
    onSaveSettings: (Double, Boolean, Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    var activeTab by rememberSaveable { mutableStateOf(HubTab.DEPLOY) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            onClearStatus()
        }
    }

    // Automatically jump into Squad tab when joining/hosting a room
    LaunchedEffect(activeRoom?.id) {
        if (activeRoom != null) activeTab = HubTab.SQUAD
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(VoidSlate)) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            containerColor = VoidSlate,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = SteelSurface,
                        tonalElevation = 0.dp
                    ) {
                        HubTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = VoidSlate,
                                    selectedTextColor = TacticalAmber,
                                    indicatorColor = TacticalAmber,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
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
                        containerColor = SteelSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(16.dp))
                        HubTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = VoidSlate,
                                    selectedTextColor = TacticalAmber,
                                    indicatorColor = TacticalAmber,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (activeTab) {
                        HubTab.DEPLOY -> DeployTabContent(
                            profile = profile,
                            selectedMap = selectedMap,
                            selectedMode = selectedMode,
                            onSelectMap = onSelectMap,
                            onSelectMode = onSelectMode,
                            onLaunchSolo = onLaunchSolo,
                            onOpenSquad = { activeTab = HubTab.SQUAD }
                        )
                        HubTab.SQUAD -> SquadTabContent(
                            localUid = localUid,
                            activeRoom = activeRoom,
                            roomPlayers = roomPlayers,
                            waitingRoomsState = waitingRoomsState,
                            selectedMap = selectedMap,
                            selectedMode = selectedMode,
                            isBusy = isBusy,
                            onCreateRoom = onCreateRoom,
                            onJoinRoom = onJoinRoom,
                            onLeaveRoom = onLeaveRoom,
                            onToggleReady = onToggleReady,
                            onStartRoom = onStartRoom
                        )
                        HubTab.ARMORY -> ArmoryTabContent(
                            profile = profile,
                            historyState = historyState,
                            isBusy = isBusy,
                            onSaveLoadout = onSaveLoadout,
                            onSaveSettings = onSaveSettings,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeployTabContent(
    profile: UserProfile,
    selectedMap: ArenaMapId,
    selectedMode: MatchMode,
    onSelectMap: (ArenaMapId) -> Unit,
    onSelectMode: (MatchMode) -> Unit,
    onLaunchSolo: () -> Unit,
    onOpenSquad: () -> Unit
) {
    val accent = AccentColor.fromRaw(profile.accentColor).toColor()
    val weapon = WeaponType.fromRaw(profile.primaryWeapon)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Operator Status Strip
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SteelSurface,
                border = BorderStroke(1.dp, PanelStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(profile.callsign, style = MaterialTheme.typography.titleLarge, color = Color.White)
                            Text(
                                "LVL ${profile.rankLevel} ${profile.rankTitle} • ${weapon.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TacticalAmber
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${"%.1f".format(profile.kdRatio)} K/D", style = MaterialTheme.typography.labelMedium, color = OpticsCyan)
                        Text("${profile.wins} WINS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Hero Deploy Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(20.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_lobby_1797920157552),
                    contentDescription = "Featured combat zone",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to VoidSlate.copy(alpha = 0.15f),
                                0.6f to VoidSlate.copy(alpha = 0.65f),
                                1.0f to VoidSlate.copy(alpha = 0.94f)
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp)
                ) {
                    Text("OPERATION READY", style = MaterialTheme.typography.labelSmall, color = TacticalAmber)
                    Text(selectedMap.displayName.uppercase(), style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    Text(
                        "${selectedMode.displayName} • ${selectedMap.subtitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Primary Action Buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onLaunchSolo,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = VoidSlate),
                    modifier = Modifier.weight(1.25f).height(56.dp).testTag("deploy_solo_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PLAY NOW", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onOpenSquad,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, OpticsCyan),
                    modifier = Modifier.weight(1f).height(56.dp).testTag("open_multiplayer_button")
                ) {
                    Icon(Icons.Rounded.Groups, contentDescription = null, tint = OpticsCyan, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ONLINE", color = OpticsCyan, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Mode Selector
        item {
            Text("COMBAT MODE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MatchMode.entries.forEach { mode ->
                    val selected = selectedMode == mode
                    Surface(
                        onClick = { onSelectMode(mode) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) ElevatedPanel else SteelSurface,
                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) OpticsCyan else PanelStroke),
                        modifier = Modifier.weight(1f).testTag("mode_${mode.name.lowercase()}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(mode.shortLabel, style = MaterialTheme.typography.titleLarge, color = if (selected) OpticsCyan else Color.White)
                            Text(mode.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Arena Map Selector with Generated Environment Art
        item {
            Text("SELECT ARENA", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ArenaMapCard(
                    map = ArenaMapId.FOUNDRY,
                    imageRes = R.drawable.img_map_foundry_1797920157274,
                    selected = selectedMap == ArenaMapId.FOUNDRY,
                    onClick = { onSelectMap(ArenaMapId.FOUNDRY) },
                    modifier = Modifier.weight(1f).testTag("map_foundry_card")
                )
                ArenaMapCard(
                    map = ArenaMapId.OUTPOST,
                    imageRes = R.drawable.img_map_outpost_1797920158778,
                    selected = selectedMap == ArenaMapId.OUTPOST,
                    onClick = { onSelectMap(ArenaMapId.OUTPOST) },
                    modifier = Modifier.weight(1f).testTag("map_outpost_card")
                )
            }
        }

        // XP Progress Footer
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SteelSurface,
                border = BorderStroke(1.dp, PanelStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("RANK PROGRESS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${profile.xp} XP", style = MaterialTheme.typography.labelSmall, color = TacticalAmber)
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(VoidSlate)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(profile.rankProgress.coerceAtLeast(0.04f))
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(TacticalAmber)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArenaMapCard(
    map: ArenaMapId,
    imageRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.height(148.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) TacticalAmber else PanelStroke)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = imageRes),
                contentDescription = map.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.25f to Color.Transparent,
                            1.0f to VoidSlate.copy(alpha = 0.92f)
                        )
                    )
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
            ) {
                Text(map.tag, style = MaterialTheme.typography.labelSmall, color = if (selected) TacticalAmber else OpticsCyan)
                Text(map.displayName, style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
        }
    }
}
