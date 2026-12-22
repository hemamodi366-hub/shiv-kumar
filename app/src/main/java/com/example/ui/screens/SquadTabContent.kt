package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AccentColor
import com.example.data.model.ArenaMapId
import com.example.data.model.MatchMode
import com.example.data.model.MultiplayerRoom
import com.example.data.model.RoomPlayerState
import com.example.data.model.UiState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.OpticsCyan
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.ShieldLime
import com.example.ui.theme.SteelSurface
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.VoidSlate

@Composable
fun SquadTabContent(
    localUid: String,
    activeRoom: MultiplayerRoom?,
    roomPlayers: List<RoomPlayerState>,
    waitingRoomsState: UiState<List<MultiplayerRoom>>,
    selectedMap: ArenaMapId,
    selectedMode: MatchMode,
    isBusy: Boolean,
    onCreateRoom: (includeBots: Boolean) -> Unit,
    onJoinRoom: (code: String) -> Unit,
    onLeaveRoom: () -> Unit,
    onToggleReady: () -> Unit,
    onStartRoom: () -> Unit
) {
    val context = LocalContext.current

    if (activeRoom != null) {
        ActiveWaitingRoomView(
            localUid = localUid,
            room = activeRoom,
            players = roomPlayers,
            isBusy = isBusy,
            onCopyCode = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Vanguard Room Code", activeRoom.id))
            },
            onShareCode = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "Join my Vanguard TPP squad room! Code: ${activeRoom.id}")
                }
                context.startActivity(Intent.createChooser(intent, "Share Room Code"))
            },
            onToggleReady = onToggleReady,
            onStartMatch = onStartRoom,
            onLeave = onLeaveRoom
        )
        return
    }

    var joinCode by remember { mutableStateOf("") }
    var includeBots by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("MULTIPLAYER SQUAD", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                Text(
                    "Host a real-time room or join with a 6-character code.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Create Room Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SteelSurface,
                border = BorderStroke(1.dp, PanelStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("CREATE LIVE ROOM", style = MaterialTheme.typography.titleLarge, color = TacticalAmber)
                            Text(
                                "${selectedMap.displayName} • ${selectedMode.shortLabel} • 4P MAX",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Rounded.Groups, contentDescription = null, tint = TacticalAmber)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Backfill empty slots with AI bots", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                        Switch(
                            checked = includeBots,
                            onCheckedChange = { includeBots = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = VoidSlate, checkedTrackColor = OpticsCyan)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onCreateRoom(includeBots) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = VoidSlate),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("create_room_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("HOST ROOM", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Join by Code Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SteelSurface,
                border = BorderStroke(1.dp, PanelStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("JOIN BY CODE", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { joinCode = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(6) },
                            placeholder = { Text("A7K2QP") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(color = Color.White),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = OpticsCyan,
                                unfocusedBorderColor = PanelStroke,
                                cursorColor = OpticsCyan
                            ),
                            modifier = Modifier.weight(1f).testTag("join_room_code_input")
                        )
                        Button(
                            onClick = { onJoinRoom(joinCode) },
                            enabled = joinCode.length == 6 && !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = OpticsCyan, contentColor = VoidSlate),
                            modifier = Modifier.height(54.dp).testTag("join_room_button")
                        ) {
                            Text("JOIN", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Open Lobbies Browser
        item {
            Text(
                "OPEN LOBBIES",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        when (waitingRoomsState) {
            is UiState.Loading -> item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = OpticsCyan)
                }
            }
            is UiState.Error -> item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AlertCrimson.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.5f))
                ) {
                    Text(
                        waitingRoomsState.message,
                        color = AlertCrimson,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
            is UiState.Success -> {
                val rooms = waitingRoomsState.data
                if (rooms.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ElevatedPanel.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, PanelStroke),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Rounded.Groups, contentDescription = null, tint = OpticsCyan, modifier = Modifier.size(32.dp))
                                Spacer(Modifier.height(8.dp))
                                Text("No open rooms right now", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text(
                                    "Host one above and share your 6-char code with friends.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(rooms, key = { it.id }) { room ->
                        OpenRoomCard(room = room, enabled = !isBusy) {
                            onJoinRoom(room.id)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenRoomCard(room: MultiplayerRoom, enabled: Boolean, onJoin: () -> Unit) {
    val map = ArenaMapId.fromRaw(room.mapId)
    val mode = MatchMode.fromRaw(room.mode)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SteelSurface,
        border = BorderStroke(1.dp, PanelStroke),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(room.id, style = MaterialTheme.typography.labelLarge, color = TacticalAmber)
                    Text("• ${mode.shortLabel}", style = MaterialTheme.typography.labelSmall, color = OpticsCyan)
                }
                Text(
                    "${room.hostCallsign} • ${map.displayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
                Text(
                    "${room.memberUids.size}/${room.maxPlayers} operators" + if (room.includeBots) " + AI fill" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onJoin,
                enabled = enabled && room.memberUids.size < room.maxPlayers,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OpticsCyan, contentColor = VoidSlate),
                modifier = Modifier.height(48.dp)
            ) {
                Text("JOIN", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ActiveWaitingRoomView(
    localUid: String,
    room: MultiplayerRoom,
    players: List<RoomPlayerState>,
    isBusy: Boolean,
    onCopyCode: () -> Unit,
    onShareCode: () -> Unit,
    onToggleReady: () -> Unit,
    onStartMatch: () -> Unit,
    onLeave: () -> Unit
) {
    val isHost = room.hostUid == localUid
    val myState = players.firstOrNull { it.userId == localUid }
    val map = ArenaMapId.fromRaw(room.mapId)
    val mode = MatchMode.fromRaw(room.mode)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SteelSurface,
                border = BorderStroke(1.5.dp, TacticalAmber.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("ROOM CODE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            room.id,
                            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                            color = TacticalAmber
                        )
                        Row {
                            IconButton(onClick = onCopyCode, modifier = Modifier.testTag("copy_room_code_button")) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy room code", tint = Color.White)
                            }
                            IconButton(onClick = onShareCode, modifier = Modifier.testTag("share_room_code_button")) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share room code", tint = OpticsCyan)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${map.displayName}  •  ${mode.displayName}  •  First to ${room.targetKills}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                }
            }
        }

        item {
            Text(
                "SQUAD ROSTER (${players.size}/${room.maxPlayers})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(players, key = { it.userId }) { p ->
            val accent = AccentColor.fromRaw(p.accentColor).toColor()
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ElevatedPanel,
                border = BorderStroke(1.dp, if (p.ready) ShieldLime.copy(alpha = 0.6f) else PanelStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(accent))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = p.callsign + if (p.userId == room.hostUid) " (HOST)" else "",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = "${if (p.team == 0L) "ALPHA" else "OMEGA"} • ${p.weaponId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (p.team == 0L) OpticsCyan else AlertCrimson
                            )
                        }
                    }
                    if (p.ready) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Ready", tint = ShieldLime)
                    } else {
                        Text("WAITING", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            if (isHost) {
                Button(
                    onClick = onStartMatch,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = VoidSlate),
                    modifier = Modifier.fillMaxWidth().height(54.dp).testTag("start_multiplayer_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("DEPLOY MATCH", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Button(
                    onClick = onToggleReady,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (myState?.ready == true) ShieldLime else OpticsCyan,
                        contentColor = VoidSlate
                    ),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("toggle_ready_button")
                ) {
                    Text(if (myState?.ready == true) "READY!" else "MARK READY", style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onLeave,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AlertCrimson),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("leave_room_button")
            ) {
                Text("LEAVE ROOM", color = AlertCrimson, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
