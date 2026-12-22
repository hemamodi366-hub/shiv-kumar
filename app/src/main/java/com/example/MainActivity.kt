package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.VanguardRepository
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.signOut
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CombatArenaScreen
import com.example.ui.screens.LobbyHubScreen
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.VanguardTheme
import com.example.ui.viewmodel.VanguardViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VanguardTheme {
                VanguardAppRoot()
            }
        }
    }
}

@Composable
private fun VanguardAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var autoSignInChecked by remember { mutableStateOf(Firebase.auth.currentUser != null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                    autoSignInChecked = true
                },
                onUnauthenticated = {
                    autoSignInChecked = true
                }
            )
        }
    }

    when {
        currentUser == null && !autoSignInChecked -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TacticalAmber)
            }
        }
        currentUser == null -> {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
        else -> {
            val user = currentUser!!
            key(user.uid) {
                val repo = remember(context) { VanguardRepository(context.applicationContext) }
                val vm: VanguardViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            VanguardViewModel(
                                repository = repo,
                                uid = user.uid,
                                defaultDisplayName = user.displayName ?: user.email
                            )
                        }
                    }
                )
                VanguardAuthenticatedContent(
                    viewModel = vm,
                    onSignOut = {
                        signOut(credentialManager, scope) {
                            currentUser = null
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun VanguardAuthenticatedContent(
    viewModel: VanguardViewModel,
    onSignOut: () -> Unit
) {
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val historyState by viewModel.matchHistoryState.collectAsStateWithLifecycle()
    val waitingRoomsState by viewModel.waitingRoomsState.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoom.collectAsStateWithLifecycle()
    val roomPlayers by viewModel.roomPlayers.collectAsStateWithLifecycle()
    val roomHits by viewModel.roomHits.collectAsStateWithLifecycle()
    val selectedMap by viewModel.selectedMap.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val launchConfig by viewModel.launchConfig.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
        ?: UserProfile(userId = viewModel.uid, callsign = "Vanguard")

    val config = launchConfig
    if (config != null) {
        CombatArenaScreen(
            config = config,
            profile = profile,
            localUid = viewModel.uid,
            remotePlayers = roomPlayers,
            incomingHits = roomHits,
            onNetworkStateSync = { netState ->
                config.roomId?.let { viewModel.pushCombatState(it, netState) }
            },
            onRemoteHitReported = { targetUid, damage, weapon ->
                config.roomId?.let { viewModel.reportRemoteHit(it, targetUid, damage, weapon) }
            },
            onAckHit = { hitId ->
                config.roomId?.let { viewModel.ackHitEvent(it, hitId) }
            },
            onMatchFinished = { summary -> viewModel.recordMatchResult(summary) },
            onSaveSettings = { sens, auto, assist -> viewModel.updateSettings(sens, auto, assist) },
            onExit = {
                viewModel.exitMatch()
                if (config.isMultiplayer) viewModel.leaveActiveRoom()
            }
        )
    } else {
        LobbyHubScreen(
            localUid = viewModel.uid,
            profile = profile,
            historyState = historyState,
            waitingRoomsState = waitingRoomsState,
            activeRoom = activeRoom,
            roomPlayers = roomPlayers,
            selectedMap = selectedMap,
            selectedMode = selectedMode,
            isBusy = isBusy,
            statusMessage = statusMessage,
            onClearStatus = { viewModel.clearStatusMessage() },
            onSelectMap = { viewModel.selectMap(it) },
            onSelectMode = { viewModel.selectMode(it) },
            onLaunchSolo = { viewModel.launchSoloMatch() },
            onCreateRoom = { includeBots -> viewModel.createMultiplayerRoom(includeBots) },
            onJoinRoom = { code -> viewModel.joinMultiplayerRoom(code) },
            onLeaveRoom = { viewModel.leaveActiveRoom() },
            onToggleReady = { viewModel.toggleReady() },
            onStartRoom = { viewModel.startActiveRoom() },
            onSaveLoadout = { callsign, pri, sec, acc -> viewModel.updateLoadout(callsign, pri, sec, acc) },
            onSaveSettings = { sens, auto, assist -> viewModel.updateSettings(sens, auto, assist) },
            onSignOut = onSignOut
        )
    }
}
