package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WeaponType(
    val displayName: String,
    val roleLabel: String,
    val damage: Int,
    val fireIntervalSec: Float,
    val pellets: Int,
    val spreadRad: Float,
    val projectileSpeed: Float,
    val reloadSec: Float,
    val magSize: Int,
    val range: Float,
    val tracerHex: Long,
    val moveSpeedMult: Float
) {
    CARBINE(
        displayName = "M4-V Carbine",
        roleLabel = "ASSAULT",
        damage = 22,
        fireIntervalSec = 0.125f,
        pellets = 1,
        spreadRad = 0.045f,
        projectileSpeed = 1280f,
        reloadSec = 1.45f,
        magSize = 28,
        range = 760f,
        tracerHex = 0xFFFFC145,
        moveSpeedMult = 1.0f
    ),
    SMG(
        displayName = "Kestrel SMG",
        roleLabel = "FLANKER",
        damage = 14,
        fireIntervalSec = 0.075f,
        pellets = 1,
        spreadRad = 0.095f,
        projectileSpeed = 1140f,
        reloadSec = 1.15f,
        magSize = 36,
        range = 560f,
        tracerHex = 0xFF2CE6C5,
        moveSpeedMult = 1.12f
    ),
    SHOTGUN(
        displayName = "Breacher SG-8",
        roleLabel = "BREACH",
        damage = 13,
        fireIntervalSec = 0.62f,
        pellets = 6,
        spreadRad = 0.24f,
        projectileSpeed = 980f,
        reloadSec = 1.85f,
        magSize = 8,
        range = 390f,
        tracerHex = 0xFFFF6B4A,
        moveSpeedMult = 0.98f
    ),
    DMR(
        displayName = "Helios DMR",
        roleLabel = "MARKSMAN",
        damage = 44,
        fireIntervalSec = 0.44f,
        pellets = 1,
        spreadRad = 0.012f,
        projectileSpeed = 1620f,
        reloadSec = 1.65f,
        magSize = 12,
        range = 980f,
        tracerHex = 0xFF91F5FF,
        moveSpeedMult = 0.94f
    );

    companion object {
        fun fromRaw(raw: String?): WeaponType =
            entries.firstOrNull { it.name == raw } ?: CARBINE
    }
}

enum class AccentColor(val displayName: String, val colorHex: Long) {
    AMBER("Amber", 0xFFFFB020),
    CYAN("Cyan", 0xFF2CE6C5),
    CRIMSON("Crimson", 0xFFFF4D5A),
    LIME("Lime", 0xFF7EE787);

    fun toColor(): Color = Color(colorHex)

    companion object {
        fun fromRaw(raw: String?): AccentColor =
            entries.firstOrNull { it.name == raw } ?: AMBER
    }
}

enum class MatchMode(val displayName: String, val shortLabel: String, val description: String) {
    TDM("Team Deathmatch", "TDM", "2v2 Squad elimination race"),
    FFA("Free For All", "FFA", "Every operator fights solo");

    companion object {
        fun fromRaw(raw: String?): MatchMode =
            entries.firstOrNull { it.name == raw } ?: TDM
    }
}

enum class ArenaMapId(
    val displayName: String,
    val tag: String,
    val subtitle: String
) {
    FOUNDRY("Iron Foundry", "CLOSE-MID", "Industrial cover lanes & furnace core"),
    OUTPOST("Solar Outpost", "MID-LONG", "Desert relay bunker & open flanks");

    companion object {
        fun fromRaw(raw: String?): ArenaMapId =
            entries.firstOrNull { it.name == raw } ?: FOUNDRY
    }
}

data class CoverObstacle(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val height: Float = 38f,
    val kind: ObstacleKind = ObstacleKind.CONCRETE
)

enum class ObstacleKind {
    CONCRETE, CONTAINER, BUNKER, FURNACE, SOLAR
}

data class ArenaMapData(
    val id: ArenaMapId,
    val width: Float = 1600f,
    val height: Float = 1200f,
    val obstacles: List<CoverObstacle>,
    val team0Spawns: List<Pair<Float, Float>>,
    val team1Spawns: List<Pair<Float, Float>>
)

object ArenaCatalog {
    fun get(mapId: ArenaMapId): ArenaMapData = when (mapId) {
        ArenaMapId.FOUNDRY -> ArenaMapData(
            id = ArenaMapId.FOUNDRY,
            width = 1600f,
            height = 1200f,
            obstacles = listOf(
                // Central foundry furnace pillar
                CoverObstacle(710f, 510f, 180f, 180f, 60f, ObstacleKind.FURNACE),
                // Symmetrical side shipping containers
                CoverObstacle(260f, 220f, 210f, 76f, 44f, ObstacleKind.CONTAINER),
                CoverObstacle(1130f, 220f, 210f, 76f, 44f, ObstacleKind.CONTAINER),
                CoverObstacle(260f, 904f, 210f, 76f, 44f, ObstacleKind.CONTAINER),
                CoverObstacle(1130f, 904f, 210f, 76f, 44f, ObstacleKind.CONTAINER),
                // Mid lane concrete tactical walls
                CoverObstacle(490f, 430f, 64f, 140f, 34f, ObstacleKind.CONCRETE),
                CoverObstacle(1046f, 630f, 64f, 140f, 34f, ObstacleKind.CONCRETE),
                CoverObstacle(490f, 630f, 64f, 140f, 34f, ObstacleKind.CONCRETE),
                CoverObstacle(1046f, 430f, 64f, 140f, 34f, ObstacleKind.CONCRETE),
                // Spawn protection barriers
                CoverObstacle(180f, 535f, 46f, 130f, 32f, ObstacleKind.BUNKER),
                CoverObstacle(1374f, 535f, 46f, 130f, 32f, ObstacleKind.BUNKER),
                // Upper / lower flank crates
                CoverObstacle(740f, 165f, 120f, 68f, 34f, ObstacleKind.CONCRETE),
                CoverObstacle(740f, 967f, 120f, 68f, 34f, ObstacleKind.CONCRETE)
            ),
            team0Spawns = listOf(105f to 420f, 105f to 780f, 190f to 290f),
            team1Spawns = listOf(1495f to 780f, 1495f to 420f, 1410f to 910f)
        )

        ArenaMapId.OUTPOST -> ArenaMapData(
            id = ArenaMapId.OUTPOST,
            width = 1600f,
            height = 1200f,
            obstacles = listOf(
                // Central radar bunker
                CoverObstacle(675f, 485f, 250f, 230f, 58f, ObstacleKind.BUNKER),
                // Solar array cover rows
                CoverObstacle(310f, 330f, 150f, 64f, 30f, ObstacleKind.SOLAR),
                CoverObstacle(310f, 806f, 150f, 64f, 30f, ObstacleKind.SOLAR),
                CoverObstacle(1140f, 330f, 150f, 64f, 30f, ObstacleKind.SOLAR),
                CoverObstacle(1140f, 806f, 150f, 64f, 30f, ObstacleKind.SOLAR),
                // Sandstone tactical L-walls
                CoverObstacle(560f, 200f, 140f, 52f, 36f, ObstacleKind.CONCRETE),
                CoverObstacle(900f, 200f, 140f, 52f, 36f, ObstacleKind.CONCRETE),
                CoverObstacle(560f, 948f, 140f, 52f, 36f, ObstacleKind.CONCRETE),
                CoverObstacle(900f, 948f, 140f, 52f, 36f, ObstacleKind.CONCRETE),
                // Flank containers
                CoverObstacle(220f, 550f, 92f, 100f, 40f, ObstacleKind.CONTAINER),
                CoverObstacle(1288f, 550f, 92f, 100f, 40f, ObstacleKind.CONTAINER)
            ),
            team0Spawns = listOf(105f to 250f, 105f to 950f, 120f to 600f),
            team1Spawns = listOf(1495f to 950f, 1495f to 250f, 1480f to 600f)
        )
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "Vanguard",
    val primaryWeapon: String = WeaponType.CARBINE.name,
    val secondaryWeapon: String = WeaponType.SHOTGUN.name,
    val accentColor: String = AccentColor.AMBER.name,
    val kills: Long = 0L,
    val deaths: Long = 0L,
    val wins: Long = 0L,
    val matchesPlayed: Long = 0L,
    val xp: Long = 0L,
    val sensitivity: Double = 1.0,
    val autoFire: Boolean = true,
    val aimAssist: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val rankLevel: Int get() = (xp / 500L).toInt() + 1
    val rankProgress: Float get() = ((xp % 500L) / 500f).coerceIn(0f, 1f)
    val rankTitle: String
        get() = when {
            rankLevel >= 12 -> "APEX"
            rankLevel >= 8 -> "STRIKER"
            rankLevel >= 5 -> "WARDEN"
            rankLevel >= 3 -> "SCOUT"
            else -> "RECRUIT"
        }
    val kdRatio: Float
        get() = if (deaths == 0L) kills.toFloat() else (kills.toFloat() / deaths.toFloat())
}

@Keep
@IgnoreExtraProperties
data class MatchRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mapId: String = ArenaMapId.FOUNDRY.name,
    val mode: String = MatchMode.TDM.name,
    val matchType: String = "SOLO_BOTS",
    val kills: Long = 0L,
    val deaths: Long = 0L,
    val damageDealt: Long = 0L,
    val victory: Boolean = false,
    val xpEarned: Long = 0L,
    val weaponUsed: String = WeaponType.CARBINE.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MultiplayerRoom(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val hostCallsign: String = "",
    val mapId: String = ArenaMapId.FOUNDRY.name,
    val mode: String = MatchMode.TDM.name,
    val status: String = "WAITING",
    val maxPlayers: Long = 4L,
    val targetKills: Long = 15L,
    val memberUids: List<String> = emptyList(),
    val includeBots: Boolean = true,
    val winnerCallsign: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomPlayerState(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "Operator",
    val team: Long = 0L,
    val weaponId: String = WeaponType.CARBINE.name,
    val accentColor: String = AccentColor.CYAN.name,
    val ready: Boolean = false,
    val posX: Double = 200.0,
    val posY: Double = 600.0,
    val aimAngle: Double = 0.0,
    val hp: Long = 100L,
    val alive: Boolean = true,
    val dashing: Boolean = false,
    val kills: Long = 0L,
    val deaths: Long = 0L,
    val shotSeq: Long = 0L,
    val shotDir: Double = 0.0,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HitEvent(
    @DocumentId val id: String = "",
    val attackerUid: String = "",
    val attackerCallsign: String = "",
    val targetUid: String = "",
    val damage: Long = 10L,
    val weaponId: String = WeaponType.CARBINE.name,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class MatchLaunchConfig(
    val mapId: ArenaMapId,
    val mode: MatchMode,
    val targetKills: Int = 15,
    val isMultiplayer: Boolean = false,
    val roomId: String? = null,
    val includeBots: Boolean = true,
    val localTeam: Int = 0
)

data class MatchSummary(
    val mapId: ArenaMapId,
    val mode: MatchMode,
    val isMultiplayer: Boolean,
    val victory: Boolean,
    val kills: Int,
    val deaths: Int,
    val damageDealt: Int,
    val team0Score: Int,
    val team1Score: Int,
    val xpEarned: Int,
    val weaponUsed: WeaponType,
    val mvpCallsign: String
)
