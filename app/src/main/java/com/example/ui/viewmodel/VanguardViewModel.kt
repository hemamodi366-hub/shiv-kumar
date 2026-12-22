package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.VanguardRepository
import com.example.data.model.AccentColor
import com.example.data.model.ArenaMapId
import com.example.data.model.HitEvent
import com.example.data.model.MatchLaunchConfig
import com.example.data.model.MatchMode
import com.example.data.model.MatchRecord
import com.example.data.model.MatchSummary
import com.example.data.model.MultiplayerRoom
import com.example.data.model.RoomPlayerState
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WeaponType
import com.example.game.OutgoingNetworkState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class VanguardViewModel(
    private val repository: VanguardRepository,
    val uid: String,
    defaultDisplayName: String?
) : ViewModel() {

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(uid)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val matchHistoryState: StateFlow<UiState<List<MatchRecord>>> = repository.observeMatchHistory(uid)
        .map<List<MatchRecord>, UiState<List<MatchRecord>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load match history"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val waitingRoomsState: StateFlow<UiState<List<MultiplayerRoom>>> = repository.observeWaitingRooms()
        .map<List<MultiplayerRoom>, UiState<List<MultiplayerRoom>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load open rooms"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _selectedMap = MutableStateFlow(ArenaMapId.FOUNDRY)
    val selectedMap: StateFlow<ArenaMapId> = _selectedMap.asStateFlow()

    private val _selectedMode = MutableStateFlow(MatchMode.TDM)
    val selectedMode: StateFlow<MatchMode> = _selectedMode.asStateFlow()

    private val _activeRoomId = MutableStateFlow<String?>(null)
    val activeRoomId: StateFlow<String?> = _activeRoomId.asStateFlow()

    private val _activeRoom = MutableStateFlow<MultiplayerRoom?>(null)
    val activeRoom: StateFlow<MultiplayerRoom?> = _activeRoom.asStateFlow()

    private val _roomPlayers = MutableStateFlow<List<RoomPlayerState>>(emptyList())
    val roomPlayers: StateFlow<List<RoomPlayerState>> = _roomPlayers.asStateFlow()

    private val _roomHits = MutableStateFlow<List<HitEvent>>(emptyList())
    val roomHits: StateFlow<List<HitEvent>> = _roomHits.asStateFlow()

    private val _launchConfig = MutableStateFlow<MatchLaunchConfig?>(null)
    val launchConfig: StateFlow<MatchLaunchConfig?> = _launchConfig.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private var roomJob: Job? = null
    private var playersJob: Job? = null
    private var hitsJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureProfile(defaultDisplayName)
        }
    }

    fun selectMap(mapId: ArenaMapId) { _selectedMap.value = mapId }
    fun selectMode(mode: MatchMode) { _selectedMode.value = mode }
    fun clearStatusMessage() { _statusMessage.value = null }

    fun currentProfileOrDefault(): UserProfile =
        (profileState.value as? UiState.Success)?.data ?: UserProfile(userId = uid, callsign = "Vanguard")

    fun launchSoloMatch() {
        _launchConfig.value = MatchLaunchConfig(
            mapId = _selectedMap.value,
            mode = _selectedMode.value,
            targetKills = 15,
            isMultiplayer = false,
            roomId = null,
            includeBots = true,
            localTeam = 0
        )
    }

    fun exitMatch() {
        _launchConfig.value = null
    }

    fun updateLoadout(callsign: String, primary: WeaponType, secondary: WeaponType, accent: AccentColor) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateLoadout(callsign, primary, secondary, accent)
            _isBusy.value = false
            _statusMessage.value = res.fold(
                onSuccess = { "Loadout saved to cloud." },
                onFailure = { it.message ?: "Could not save loadout." }
            )
        }
    }

    fun updateSettings(sensitivity: Double, autoFire: Boolean, aimAssist: Boolean) {
        viewModelScope.launch {
            repository.updateSettings(sensitivity, autoFire, aimAssist)
        }
    }

    fun recordMatchResult(summary: MatchSummary) {
        viewModelScope.launch {
            repository.recordMatchAndStats(summary)
            val roomId = _activeRoomId.value
            if (summary.isMultiplayer && roomId != null) {
                repository.finishRoomMatch(roomId, summary.mvpCallsign)
            }
        }
    }

    fun createMultiplayerRoom(includeBots: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createRoom(
                profile = currentProfileOrDefault(),
                mapId = _selectedMap.value,
                mode = _selectedMode.value,
                targetKills = 15,
                includeBots = includeBots
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { code -> attachRoomListeners(code) },
                onFailure = { _statusMessage.value = it.message ?: "Unable to create room." }
            )
        }
    }

    fun joinMultiplayerRoom(code: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.joinRoom(code, currentProfileOrDefault())
            _isBusy.value = false
            res.fold(
                onSuccess = { joinedCode -> attachRoomListeners(joinedCode) },
                onFailure = { _statusMessage.value = it.message ?: "Unable to join room." }
            )
        }
    }

    fun leaveActiveRoom() {
        val room = _activeRoom.value
        detachRoomListeners()
        if (room != null) {
            viewModelScope.launch {
                repository.leaveRoom(room)
            }
        }
    }

    fun toggleReady() {
        val roomId = _activeRoomId.value ?: return
        val mine = _roomPlayers.value.firstOrNull { it.userId == uid } ?: return
        val weapon = WeaponType.fromRaw(currentProfileOrDefault().primaryWeapon)
        viewModelScope.launch {
            repository.setPlayerReady(roomId, !mine.ready, weapon)
        }
    }

    fun startActiveRoom() {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.startRoomMatch(roomId)
            _isBusy.value = false
            res.onFailure { _statusMessage.value = it.message ?: "Could not start match." }
        }
    }

    fun pushCombatState(roomId: String, state: OutgoingNetworkState) {
        viewModelScope.launch {
            repository.pushCombatState(
                roomId = roomId,
                posX = state.x,
                posY = state.y,
                aimAngle = state.aimAngle,
                hp = state.hp,
                alive = state.alive,
                dashing = state.dashing,
                kills = state.kills,
                deaths = state.deaths,
                shotSeq = state.shotSeq,
                shotDir = state.shotDir,
                weaponId = state.weapon
            )
        }
    }

    fun reportRemoteHit(roomId: String, targetUid: String, damage: Int, weapon: WeaponType) {
        val members = _activeRoom.value?.memberUids ?: return
        val callsign = currentProfileOrDefault().callsign
        viewModelScope.launch {
            repository.sendHitEvent(roomId, callsign, targetUid, damage, weapon, members)
        }
    }

    fun ackHitEvent(roomId: String, hitId: String) {
        viewModelScope.launch {
            repository.deleteHitEvent(roomId, hitId)
        }
    }

    private fun attachRoomListeners(roomId: String) {
        detachRoomListeners()
        _activeRoomId.value = roomId

        roomJob = viewModelScope.launch {
            repository.observeRoom(roomId)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    _statusMessage.value = "Room disconnected."
                }
                .collect { room ->
                    _activeRoom.value = room
                    if (room != null && room.status == "PLAYING" && _launchConfig.value == null) {
                        val myTeam = _roomPlayers.value.firstOrNull { it.userId == uid }?.team?.toInt() ?: 0
                        _launchConfig.value = MatchLaunchConfig(
                            mapId = ArenaMapId.fromRaw(room.mapId),
                            mode = MatchMode.fromRaw(room.mode),
                            targetKills = room.targetKills.toInt().coerceIn(5, 30),
                            isMultiplayer = true,
                            roomId = room.id,
                            includeBots = room.includeBots,
                            localTeam = myTeam
                        )
                    }
                }
        }

        playersJob = viewModelScope.launch {
            repository.observeRoomPlayers(roomId, uid)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                }
                .collect { list -> _roomPlayers.value = list }
        }

        hitsJob = viewModelScope.launch {
            repository.observeRoomHits(roomId, uid)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                }
                .collect { hits -> _roomHits.value = hits }
        }
    }

    private fun detachRoomListeners() {
        roomJob?.cancel(); roomJob = null
        playersJob?.cancel(); playersJob = null
        hitsJob?.cancel(); hitsJob = null
        _activeRoomId.value = null
        _activeRoom.value = null
        _roomPlayers.value = emptyList()
        _roomHits.value = emptyList()
    }

    override fun onCleared() {
        detachRoomListeners()
        super.onCleared()
    }
}
