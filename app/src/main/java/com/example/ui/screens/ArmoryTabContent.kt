package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AccentColor
import com.example.data.model.ArenaMapId
import com.example.data.model.MatchRecord
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WeaponType
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.OpticsCyan
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.ShieldLime
import com.example.ui.theme.SteelSurface
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.VoidSlate

@Composable
fun ArmoryTabContent(
    profile: UserProfile,
    historyState: UiState<List<MatchRecord>>,
    isBusy: Boolean,
    onSaveLoadout: (String, WeaponType, WeaponType, AccentColor) -> Unit,
    onSaveSettings: (Double, Boolean, Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    var callsign by remember(profile.callsign) { mutableStateOf(profile.callsign) }
    var primary by remember(profile.primaryWeapon) { mutableStateOf(WeaponType.fromRaw(profile.primaryWeapon)) }
    var secondary by remember(profile.secondaryWeapon) { mutableStateOf(WeaponType.fromRaw(profile.secondaryWeapon)) }
    var accent by remember(profile.accentColor) { mutableStateOf(AccentColor.fromRaw(profile.accentColor)) }
    var sensitivity by remember(profile.sensitivity) { mutableFloatStateOf(profile.sensitivity.toFloat().coerceIn(0.5f, 2.0f)) }
    var autoFire by remember(profile.autoFire) { mutableStateOf(profile.autoFire) }
    var aimAssist by remember(profile.aimAssist) { mutableStateOf(profile.aimAssist) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("ARMORY & CONTROLS", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                Text(
                    "Customize your loadout, operator rig, and dual-thumb feel.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Callsign & Accent Color Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SteelSurface,
                border = BorderStroke(1.dp, PanelStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("OPERATOR IDENTITY", style = MaterialTheme.typography.titleMedium, color = TacticalAmber)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = callsign,
                        onValueChange = { callsign = it.take(20) },
                        label = { Text("Callsign (3-20 chars)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TacticalAmber,
                            unfocusedBorderColor = PanelStroke,
                            focusedLabelColor = TacticalAmber
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("callsign_input")
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("VISOR & ARMOR ACCENT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AccentColor.entries.forEach { colorOpt ->
                            val selected = accent == colorOpt
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(colorOpt.toColor().copy(alpha = if (selected) 1f else 0.45f))
                                    .clickable { accent = colorOpt },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = colorOpt.displayName, tint = VoidSlate)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Primary Weapon Grid
        item {
            Text("PRIMARY WEAPON", style = MaterialTheme.typography.labelLarge, color = OpticsCyan)
        }
        items(WeaponType.entries, key = { "pri_${it.name}" }) { weapon ->
            WeaponSelectCard(
                weapon = weapon,
                selected = primary == weapon,
                tagLabel = if (primary == weapon) "PRIMARY" else if (secondary == weapon) "SECONDARY" else null,
                onClick = {
                    if (secondary == weapon) secondary = primary
                    primary = weapon
                }
            )
        }

        item {
            Button(
                onClick = { onSaveLoadout(callsign.trim(), primary, secondary, accent) },
                enabled = callsign.trim().length in 3..20 && !isBusy,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = VoidSlate),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_loadout_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("SAVE LOADOUT", style = MaterialTheme.typography.labelLarge)
            }
        }

        // Control Settings
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SteelSurface,
                border = BorderStroke(1.dp, PanelStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("COMBAT CONTROLS", style = MaterialTheme.typography.titleMedium, color = OpticsCyan)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Aim Turn Sensitivity: ${"%.1f".format(sensitivity)}x",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    Slider(
                        value = sensitivity,
                        onValueChange = { sensitivity = it },
                        onValueChangeFinished = { onSaveSettings(sensitivity.toDouble(), autoFire, aimAssist) },
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = OpticsCyan, activeTrackColor = OpticsCyan)
                    )
                    ControlSwitchRow("Auto-Fire On Line of Sight", autoFire) {
                        autoFire = it
                        onSaveSettings(sensitivity.toDouble(), autoFire, aimAssist)
                    }
                    ControlSwitchRow("Magnetic Aim Assist", aimAssist) {
                        aimAssist = it
                        onSaveSettings(sensitivity.toDouble(), autoFire, aimAssist)
                    }
                }
            }
        }

        // Recent Match History
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = TacticalAmber, modifier = Modifier.size(20.dp))
                Text("RECENT MATCHES", style = MaterialTheme.typography.labelLarge, color = TacticalAmber)
            }
        }

        when (historyState) {
            is UiState.Success -> {
                if (historyState.data.isEmpty()) {
                    item {
                        Text(
                            "Complete a skirmish or multiplayer match to record your stats.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(historyState.data.take(6), key = { it.id }) { m ->
                        val mapName = ArenaMapId.fromRaw(m.mapId).displayName
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ElevatedPanel,
                            border = BorderStroke(1.dp, if (m.victory) ShieldLime.copy(alpha = 0.45f) else AlertCrimson.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = (if (m.victory) "VICTORY" else "DEFEAT") + " • $mapName",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (m.victory) ShieldLime else AlertCrimson
                                    )
                                    Text(
                                        text = "${m.mode} • ${if (m.matchType == "MULTIPLAYER") "ONLINE" else "BOTS"} • ${m.weaponUsed}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${m.kills}/${m.deaths} K/D", style = MaterialTheme.typography.labelMedium, color = Color.White)
                                    Text("+${m.xpEarned} XP", style = MaterialTheme.typography.labelSmall, color = TacticalAmber)
                                }
                            }
                        }
                    }
                }
            }
            else -> Unit
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("SIGN OUT", color = AlertCrimson, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun WeaponSelectCard(
    weapon: WeaponType,
    selected: Boolean,
    tagLabel: String?,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) ElevatedPanel else SteelSurface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) TacticalAmber else PanelStroke),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(weapon.displayName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        "${weapon.roleLabel} • MAG ${weapon.magSize}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                tagLabel?.let {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (it == "PRIMARY") TacticalAmber.copy(alpha = 0.2f) else OpticsCyan.copy(alpha = 0.18f)
                    ) {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (it == "PRIMARY") TacticalAmber else OpticsCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            StatBar("DMG", ((weapon.damage * weapon.pellets) / 80f).coerceIn(0f, 1f), TacticalAmber)
            Spacer(Modifier.height(5.dp))
            StatBar("ROF", (1f - (weapon.fireIntervalSec / 0.65f)).coerceIn(0.15f, 1f), OpticsCyan)
            Spacer(Modifier.height(5.dp))
            StatBar("RNG", (weapon.range / 1000f).coerceIn(0f, 1f), ShieldLime)
        }
    }
}

@Composable
private fun StatBar(label: String, fraction: Float, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(34.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(VoidSlate)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun ControlSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = VoidSlate, checkedTrackColor = OpticsCyan)
        )
    }
}
