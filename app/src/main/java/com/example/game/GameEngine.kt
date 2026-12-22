package com.example.game

import com.example.data.model.AccentColor
import com.example.data.model.ArenaCatalog
import com.example.data.model.ArenaMapData
import com.example.data.model.CoverObstacle
import com.example.data.model.HitEvent
import com.example.data.model.MatchLaunchConfig
import com.example.data.model.MatchMode
import com.example.data.model.MatchSummary
import com.example.data.model.RoomPlayerState
import com.example.data.model.UserProfile
import com.example.data.model.WeaponType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class ActorKind { LOCAL, BOT, REMOTE }

data class GhostTrail(
    val x: Float,
    val y: Float,
    val aimAngle: Float,
    val alpha: Float,
    val colorHex: Long
)

data class CombatActor(
    val id: String,
    val callsign: String,
    val kind: ActorKind,
    val team: Int,
    var accent: AccentColor,
    var weapon: WeaponType,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var targetX: Float = x,
    var targetY: Float = y,
    var targetAim: Float = 0f,
    var aimAngle: Float = 0f,
    var stridePhase: Float = 0f,
    var hp: Int = 100,
    var maxHp: Int = 100,
    var alive: Boolean = true,
    var respawnTimer: Float = 0f,
    var ammo: Int = weapon.magSize,
    var reloadTimer: Float = 0f,
    var fireCooldown: Float = 0f,
    var recoilKick: Float = 0f,
    var muzzleFlashTimer: Float = 0f,
    var hitFlashTimer: Float = 0f,
    var dashTimer: Float = 0f,
    var dashCooldown: Float = 0f,
    var dashDirX: Float = 1f,
    var dashDirY: Float = 0f,
    var grenadeCooldown: Float = 0f,
    var kills: Int = 0,
    var deaths: Int = 0,
    var damageDealt: Int = 0,
    var lastShotSeqSeen: Long = 0L,
    var shotSeqOut: Int = 0,
    var lastShotDirOut: Float = 0f,
    var aiStrafeDir: Float = 1f,
    var aiDecisionTimer: Float = 0f,
    var aiWanderX: Float = 800f,
    var aiWanderY: Float = 600f,
    var invulnTimer: Float = 0f
) {
    val radius: Float = 22f
    val isReloading: Boolean get() = reloadTimer > 0f
    val isDashing: Boolean get() = dashTimer > 0f
}

data class Projectile(
    val x: Float,
    val y: Float,
    val prevX: Float,
    val prevY: Float,
    val vx: Float,
    val vy: Float,
    val ownerId: String,
    val ownerCallsign: String,
    val ownerTeam: Int,
    val damage: Int,
    val weapon: WeaponType,
    val remainingDist: Float
)

data class Grenade(
    var x: Float,
    var y: Float,
    val startX: Float,
    val startY: Float,
    val targetX: Float,
    val targetY: Float,
    val ownerId: String,
    val ownerCallsign: String,
    val ownerTeam: Int,
    var elapsed: Float = 0f,
    val flightTime: Float = 0.78f,
    var fuseAfterLand: Float = 0.35f,
    val blastRadius: Float = 135f
)

data class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var size: Float,
    var life: Float,
    val maxLife: Float,
    val colorHex: Long,
    val isRing: Boolean = false
)

data class FloatingDamage(
    var x: Float,
    var y: Float,
    val text: String,
    var life: Float,
    val colorHex: Long
)

data class KillFeedEntry(
    val killer: String,
    val victim: String,
    val weapon: String,
    var life: Float,
    val localInvolved: Boolean
)

data class HudSnapshot(
    val hp: Int = 100,
    val maxHp: Int = 100,
    val alive: Boolean = true,
    val respawnSec: Float = 0f,
    val ammo: Int = 28,
    val maxAmmo: Int = 28,
    val weapon: WeaponType = WeaponType.CARBINE,
    val secondaryWeapon: WeaponType = WeaponType.SHOTGUN,
    val reloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val dashReadyFraction: Float = 1f,
    val grenadeReadyFraction: Float = 1f,
    val team0Score: Int = 0,
    val team1Score: Int = 0,
    val localKills: Int = 0,
    val localDeaths: Int = 0,
    val targetKills: Int = 15,
    val timeRemainingSec: Int = 180,
    val hitmarkerAlpha: Float = 0f,
    val damageVignette: Float = 0f,
    val killFeed: List<KillFeedEntry> = emptyList(),
    val matchOver: Boolean = false,
    val mode: MatchMode = MatchMode.TDM,
    val playerCount: Int = 4,
    val isMultiplayer: Boolean = false
)

data class OutgoingNetworkState(
    val x: Float,
    val y: Float,
    val aimAngle: Float,
    val hp: Int,
    val alive: Boolean,
    val dashing: Boolean,
    val kills: Int,
    val deaths: Int,
    val shotSeq: Int,
    val shotDir: Float,
    val weapon: WeaponType
)

class VanguardGameEngine(
    val config: MatchLaunchConfig,
    val profile: UserProfile,
    val localUid: String,
    private val onLocalHitFeedback: (isKill: Boolean) -> Unit = {},
    private val onLocalDamaged: () -> Unit = {},
    private val onFireHaptic: () -> Unit = {},
    private val onNetworkStateSync: (OutgoingNetworkState) -> Unit = {},
    private val onRemoteHitReported: (targetUid: String, damage: Int, weapon: WeaponType) -> Unit = { _, _, _ -> },
    private val onMatchFinished: (MatchSummary) -> Unit = {}
) {
    val map: ArenaMapData = ArenaCatalog.get(config.mapId)
    val actors = mutableListOf<CombatActor>()
    val projectiles = mutableListOf<Projectile>()
    val grenades = mutableListOf<Grenade>()
    val particles = mutableListOf<Particle>()
    val floatingDamages = mutableListOf<FloatingDamage>()
    val ghostTrails = mutableListOf<GhostTrail>()
    val killFeed = mutableListOf<KillFeedEntry>()

    var localWeaponPrimary: WeaponType = WeaponType.fromRaw(profile.primaryWeapon)
    var localWeaponSecondary: WeaponType = WeaponType.fromRaw(profile.secondaryWeapon)
    private var usingPrimary = true
    private var secondaryAmmo = localWeaponSecondary.magSize

    var moveInputX = 0f
    var moveInputY = 0f
    var aimInputX = 0f
    var aimInputY = 0f
    var aimEngaged = false
    var manualFireHeld = false

    var autoFire = profile.autoFire
    var aimAssist = profile.aimAssist
    var sensitivity = profile.sensitivity.toFloat().coerceIn(0.5f, 2.0f)

    // Dynamic smooth over-the-shoulder camera
    var camX = map.width / 2f
    var camY = map.height / 2f
    var camZoom = 1f
    var shakeIntensity = 0f
    var hitstopTimer = 0f
    var hitmarkerTimer = 0f
    var damageVignette = 0f
    var matchElapsed = 0f
    val matchDurationSec = 180f
    var team0Score = 0
    var team1Score = 0
    var matchOver = false
    var paused = false
    var renderTime = 0f

    private var netSyncTimer = 0f
    private var hitSeqCounter = 0
    private val processedHitIds = HashSet<String>()
    private var localLastShotDir = 0f
    private var damageNumbersTick = 0

    // Frame-reused HudSnapshot backing
    var hudSnapshot = HudSnapshot(
        mode = config.mode,
        targetKills = config.targetKills,
        isMultiplayer = config.isMultiplayer
    )
        private set

    init {
        val localSpawn = if (config.localTeam == 0) map.team0Spawns.first() else map.team1Spawns.first()
        val localActor = CombatActor(
            id = localUid,
            callsign = profile.callsign.ifBlank { "Vanguard" },
            kind = ActorKind.LOCAL,
            team = config.localTeam,
            accent = AccentColor.fromRaw(profile.accentColor),
            weapon = localWeaponPrimary,
            x = localSpawn.first,
            y = localSpawn.second,
            aimAngle = if (config.localTeam == 0) 0f else PI.toFloat()
        )
        actors.add(localActor)
        camX = localActor.x
        camY = localActor.y

        if (config.includeBots || !config.isMultiplayer) {
            spawnInitialBots()
        }
        rebuildHud()
    }

    private fun spawnInitialBots() {
        val botNames = listOf("Kestrel", "Bram", "Nyx", "Rook", "Sable")
        val neededBots = if (config.isMultiplayer) 2 else 5
        val localTeam = config.localTeam
        val enemyTeam = 1 - localTeam
        for (i in 0 until neededBots) {
            val team = if (config.mode == MatchMode.FFA) {
                if (i % 2 == 0) enemyTeam else localTeam
            } else {
                // Keep 3v3 balanced in solo TDM
                if (!config.isMultiplayer && i < 2) localTeam else enemyTeam
            }
            val spawns = if (team == 0) map.team0Spawns else map.team1Spawns
            val sp = spawns[i % spawns.size]
            val weapon = when (i % 4) {
                0 -> WeaponType.CARBINE
                1 -> WeaponType.SMG
                2 -> WeaponType.SHOTGUN
                else -> WeaponType.DMR
            }
            actors.add(
                CombatActor(
                    id = "bot_$i",
                    callsign = botNames[i % botNames.size],
                    kind = ActorKind.BOT,
                    team = team,
                    accent = if (team == localTeam) AccentColor.CYAN else AccentColor.CRIMSON,
                    weapon = weapon,
                    x = sp.first + Random.nextFloat() * 40f - 20f,
                    y = sp.second + Random.nextFloat() * 40f - 20f,
                    aimAngle = if (team == 0) 0f else PI.toFloat()
                )
            )
        }
    }

    fun localActor(): CombatActor = actors.first { it.kind == ActorKind.LOCAL }

    fun syncRemotePlayers(remoteStates: List<RoomPlayerState>) {
        val activeRemoteIds = HashSet<String>()
        for (rp in remoteStates) {
            if (rp.userId == localUid) continue
            activeRemoteIds.add(rp.userId)
            val existing = actors.firstOrNull { it.id == rp.userId }
            val w = WeaponType.fromRaw(rp.weaponId)
            val acc = AccentColor.fromRaw(rp.accentColor)
            if (existing == null) {
                actors.add(
                    CombatActor(
                        id = rp.userId,
                        callsign = rp.callsign,
                        kind = ActorKind.REMOTE,
                        team = rp.team.toInt(),
                        accent = acc,
                        weapon = w,
                        x = rp.posX.toFloat(),
                        y = rp.posY.toFloat(),
                        targetX = rp.posX.toFloat(),
                        targetY = rp.posY.toFloat(),
                        aimAngle = rp.aimAngle.toFloat(),
                        targetAim = rp.aimAngle.toFloat(),
                        hp = rp.hp.toInt(),
                        alive = rp.alive,
                        kills = rp.kills.toInt(),
                        deaths = rp.deaths.toInt(),
                        lastShotSeqSeen = rp.shotSeq
                    )
                )
            } else {
                existing.targetX = rp.posX.toFloat()
                existing.targetY = rp.posY.toFloat()
                existing.targetAim = rp.aimAngle.toFloat()
                existing.hp = rp.hp.toInt()
                existing.alive = rp.alive
                existing.weapon = w
                existing.accent = acc
                existing.kills = rp.kills.toInt()
                existing.deaths = rp.deaths.toInt()
                existing.dashTimer = if (rp.dashing) 0.14f else 0f
                if (rp.shotSeq > existing.lastShotSeqSeen) {
                    existing.lastShotSeqSeen = rp.shotSeq
                    spawnWeaponTracers(existing, rp.shotDir.toFloat(), remoteVisualOnly = true)
                }
            }
        }
        actors.removeAll { it.kind == ActorKind.REMOTE && it.id !in activeRemoteIds }
    }

    fun applyIncomingHits(hits: List<HitEvent>, onAck: (String) -> Unit) {
        val local = localActor()
        for (hit in hits) {
            if (hit.targetUid != localUid) continue
            if (hit.id.isBlank() || hit.id in processedHitIds) continue
            processedHitIds.add(hit.id)
            onAck(hit.id)
            if (local.alive && local.invulnTimer <= 0f && !local.isDashing) {
                applyDamageToActor(
                    target = local,
                    damage = hit.damage.toInt().coerceIn(5, 120),
                    attackerId = hit.attackerUid,
                    attackerCallsign = hit.attackerCallsign,
                    weapon = WeaponType.fromRaw(hit.weaponId)
                )
            }
        }
    }

    fun triggerDash() {
        if (paused || matchOver) return
        val local = localActor()
        if (!local.alive || local.dashCooldown > 0f || local.isDashing) return
        val mag = hypot(moveInputX, moveInputY)
        if (mag > 0.15f) {
            local.dashDirX = moveInputX / mag
            local.dashDirY = moveInputY / mag
        } else {
            local.dashDirX = cos(local.aimAngle)
            local.dashDirY = sin(local.aimAngle)
        }
        local.dashTimer = 0.22f
        local.dashCooldown = 2.4f
        shakeIntensity = maxOf(shakeIntensity, 4.5f)
        onFireHaptic()
    }

    fun triggerReload() {
        if (paused || matchOver) return
        val local = localActor()
        if (!local.alive || local.isReloading || local.ammo >= local.weapon.magSize) return
        local.reloadTimer = local.weapon.reloadSec
    }

    fun triggerSwapWeapon() {
        if (paused || matchOver) return
        val local = localActor()
        if (!local.alive) return
        val prevAmmo = local.ammo
        usingPrimary = !usingPrimary
        local.weapon = if (usingPrimary) localWeaponPrimary else localWeaponSecondary
        local.ammo = secondaryAmmo.coerceIn(0, local.weapon.magSize)
        secondaryAmmo = prevAmmo
        local.reloadTimer = 0f
        local.fireCooldown = 0.2f
    }

    fun triggerGrenade() {
        if (paused || matchOver) return
        val local = localActor()
        if (!local.alive || local.grenadeCooldown > 0f) return
        val dist = 300f
        val tx = (local.x + cos(local.aimAngle) * dist).coerceIn(60f, map.width - 60f)
        val ty = (local.y + sin(local.aimAngle) * dist).coerceIn(60f, map.height - 60f)
        grenades.add(
            Grenade(
                x = local.x,
                y = local.y,
                startX = local.x,
                startY = local.y,
                targetX = tx,
                targetY = ty,
                ownerId = local.id,
                ownerCallsign = local.callsign,
                ownerTeam = local.team
            )
        )
        local.grenadeCooldown = 8.0f
        onFireHaptic()
    }

    fun step(rawDt: Float) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        renderTime += dt
        if (paused || matchOver) {
            updateParticles(dt * 0.5f)
            return
        }

        if (hitstopTimer > 0f) {
            hitstopTimer = (hitstopTimer - dt).coerceAtLeast(0f)
            return
        }

        matchElapsed += dt
        if (matchElapsed >= matchDurationSec) {
            finishMatch()
            return
        }

        hitmarkerTimer = (hitmarkerTimer - dt).coerceAtLeast(0f)
        damageVignette = (damageVignette - dt * 1.9f).coerceAtLeast(0f)
        shakeIntensity *= exp(-12f * dt)

        // Update all actors
        for (actor in actors) {
            when (actor.kind) {
                ActorKind.LOCAL -> updateLocalActor(actor, dt)
                ActorKind.BOT -> updateBotActor(actor, dt)
                ActorKind.REMOTE -> updateRemoteActor(actor, dt)
            }
        }

        updateProjectiles(dt)
        updateGrenades(dt)
        updateParticles(dt)
        updateCamera(dt)

        // Throttled multiplayer sync (~11 Hz)
        if (config.isMultiplayer) {
            netSyncTimer += dt
            if (netSyncTimer >= 0.09f) {
                netSyncTimer = 0f
                val l = localActor()
                onNetworkStateSync(
                    OutgoingNetworkState(
                        x = l.x,
                        y = l.y,
                        aimAngle = l.aimAngle,
                        hp = l.hp,
                        alive = l.alive,
                        dashing = l.isDashing,
                        kills = l.kills,
                        deaths = l.deaths,
                        shotSeq = l.shotSeqOut,
                        shotDir = localLastShotDir,
                        weapon = l.weapon
                    )
                )
            }
        }

        // Check target kill win condition
        if (team0Score >= config.targetKills || team1Score >= config.targetKills) {
            finishMatch()
        }

        rebuildHud()
    }

    private fun updateLocalActor(a: CombatActor, dt: Float) {
        tickActorTimers(a, dt)
        if (!a.alive) return

        val baseSpeed = 295f * a.weapon.moveSpeedMult
        if (a.isDashing) {
            a.vx = a.dashDirX * 780f
            a.vy = a.dashDirY * 780f
            ghostTrails.add(GhostTrail(a.x, a.y, a.aimAngle, 0.52f, a.accent.colorHex))
        } else {
            val mag = hypot(moveInputX, moveInputY).coerceAtMost(1f)
            val targetVx = moveInputX * baseSpeed * (if (mag > 0.78f) 1.1f else 1f)
            val targetVy = moveInputY * baseSpeed * (if (mag > 0.78f) 1.1f else 1f)
            val accel = 1f - exp(-15f * dt)
            a.vx += (targetVx - a.vx) * accel
            a.vy += (targetVy - a.vy) * accel
        }

        moveWithCollision(a, dt)
        val speedNow = hypot(a.vx, a.vy)
        if (speedNow > 20f) a.stridePhase += speedNow * dt * 0.045f

        // Smooth responsive aiming + optional magnetic aim assist cone
        val aimMag = hypot(aimInputX, aimInputY)
        var targetAngle = a.aimAngle
        var hasAimVector = false
        if (aimMag > 0.16f) {
            targetAngle = atan2(aimInputY, aimInputX)
            hasAimVector = true
        } else if (aimAssist) {
            val nearest = findNearestVisibleEnemy(a, maxRange = a.weapon.range * 0.92f)
            if (nearest != null) {
                targetAngle = atan2(nearest.y - a.y, nearest.x - a.x)
                hasAimVector = true
            }
        } else if (speedNow > 50f) {
            targetAngle = atan2(a.vy, a.vx)
            hasAimVector = true
        }

        if (hasAimVector) {
            var assisted = targetAngle
            if (aimAssist && aimMag > 0.16f) {
                val assistTarget = findBestAimAssistTarget(a, targetAngle, maxRange = a.weapon.range)
                if (assistTarget != null) {
                    val toEnemy = atan2(assistTarget.y - a.y, assistTarget.x - a.x)
                    val delta = normalizeAngle(toEnemy - targetAngle)
                    if (abs(delta) < 0.24f) assisted = targetAngle + delta * 0.52f
                }
            }
            val turnRate = (14f * sensitivity).coerceIn(8f, 28f)
            val diff = normalizeAngle(assisted - a.aimAngle)
            a.aimAngle += diff * (1f - exp(-turnRate * dt))
        }

        // Fire logic: right-stick engage or auto-fire when target locked
        val autoTargetLocked = autoFire && findNearestVisibleEnemy(a, a.weapon.range * 0.88f) != null
        val wantsFire = manualFireHeld || (aimEngaged && aimMag > 0.36f) || autoTargetLocked
        if (wantsFire && a.fireCooldown <= 0f && !a.isReloading && !a.isDashing) {
            if (a.ammo > 0) {
                fireWeapon(a)
            } else {
                a.reloadTimer = a.weapon.reloadSec
            }
        }
    }

    private fun updateRemoteActor(a: CombatActor, dt: Float) {
        tickActorTimers(a, dt)
        val lerp = 1f - exp(-12f * dt)
        val dx = a.targetX - a.x
        val dy = a.targetY - a.y
        a.x += dx * lerp
        a.y += dy * lerp
        val distSpeed = hypot(dx, dy) / dt
        if (distSpeed > 25f) a.stridePhase += minOf(distSpeed, 350f) * dt * 0.04f
        val dAim = normalizeAngle(a.targetAim - a.aimAngle)
        a.aimAngle += dAim * lerp
        if (a.isDashing) {
            ghostTrails.add(GhostTrail(a.x, a.y, a.aimAngle, 0.4f, a.accent.colorHex))
        }
    }

    private fun updateBotActor(a: CombatActor, dt: Float) {
        tickActorTimers(a, dt)
        if (!a.alive) return

        a.aiDecisionTimer -= dt
        val target = findNearestVisibleEnemy(a, 780f)
        val speed = 205f * a.weapon.moveSpeedMult

        if (a.aiDecisionTimer <= 0f) {
            a.aiDecisionTimer = Random.nextFloat() * 0.9f + 0.5f
            a.aiStrafeDir = if (Random.nextBoolean()) 1f else -1f
            if (target == null) {
                a.aiWanderX = Random.nextFloat() * (map.width - 280f) + 140f
                a.aiWanderY = Random.nextFloat() * (map.height - 260f) + 130f
            }
        }

        if (target != null) {
            val dx = target.x - a.x
            val dy = target.y - a.y
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            val aimTo = atan2(dy, dx)
            a.aimAngle += normalizeAngle(aimTo - a.aimAngle) * (1f - exp(-8f * dt))

            val preferredDist = when (a.weapon) {
                WeaponType.SHOTGUN -> 170f
                WeaponType.SMG -> 250f
                WeaponType.DMR -> 480f
                WeaponType.CARBINE -> 320f
            }
            val moveRadial = when {
                a.hp < 32 -> -0.65f
                dist > preferredDist + 65f -> 0.85f
                dist < preferredDist - 60f -> -0.55f
                else -> 0.05f
            }
            val nx = dx / dist
            val ny = dy / dist
            val perpX = -ny * a.aiStrafeDir
            val perpY = nx * a.aiStrafeDir
            val desiredVx = (nx * moveRadial + perpX * 0.72f) * speed
            val desiredVy = (ny * moveRadial + perpY * 0.72f) * speed
            a.vx += (desiredVx - a.vx) * (1f - exp(-7f * dt))
            a.vy += (desiredVy - a.vy) * (1f - exp(-7f * dt))

            if (a.ammo == 0 && !a.isReloading) {
                a.reloadTimer = a.weapon.reloadSec * 1.15f
            } else if (dist < a.weapon.range * 0.92f && a.fireCooldown <= 0f && !a.isReloading && abs(normalizeAngle(aimTo - a.aimAngle)) < 0.28f) {
                fireWeapon(a, isBot = true)
            }
            if (a.grenadeCooldown <= 0f && dist in 220f..440f && Random.nextFloat() < 0.008f) {
                grenades.add(
                    Grenade(
                        x = a.x, y = a.y, startX = a.x, startY = a.y,
                        targetX = target.x + Random.nextFloat() * 40f - 20f,
                        targetY = target.y + Random.nextFloat() * 40f - 20f,
                        ownerId = a.id, ownerCallsign = a.callsign, ownerTeam = a.team
                    )
                )
                a.grenadeCooldown = 14f
            }
        } else {
            val dx = a.aiWanderX - a.x
            val dy = a.aiWanderY - a.y
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            if (dist > 45f) {
                a.vx += ((dx / dist) * speed * 0.85f - a.vx) * (1f - exp(-6f * dt))
                a.vy += ((dy / dist) * speed * 0.85f - a.vy) * (1f - exp(-6f * dt))
                val moveAngle = atan2(a.vy, a.vx)
                a.aimAngle += normalizeAngle(moveAngle - a.aimAngle) * (1f - exp(-6f * dt))
            }
        }

        moveWithCollision(a, dt)
        val spd = hypot(a.vx, a.vy)
        if (spd > 20f) a.stridePhase += spd * dt * 0.042f
    }

    private fun tickActorTimers(a: CombatActor, dt: Float) {
        if (a.fireCooldown > 0f) a.fireCooldown -= dt
        if (a.muzzleFlashTimer > 0f) a.muzzleFlashTimer -= dt
        if (a.hitFlashTimer > 0f) a.hitFlashTimer -= dt
        if (a.dashTimer > 0f) a.dashTimer -= dt
        if (a.dashCooldown > 0f) a.dashCooldown -= dt
        if (a.grenadeCooldown > 0f) a.grenadeCooldown -= dt
        if (a.invulnTimer > 0f) a.invulnTimer -= dt
        a.recoilKick *= exp(-16f * dt)

        if (a.reloadTimer > 0f) {
            a.reloadTimer -= dt
            if (a.reloadTimer <= 0f) {
                a.reloadTimer = 0f
                a.ammo = a.weapon.magSize
            }
        }

        if (!a.alive && a.kind != ActorKind.REMOTE) {
            a.respawnTimer -= dt
            if (a.respawnTimer <= 0f) {
                val spawns = if (a.team == 0) map.team0Spawns else map.team1Spawns
                val sp = spawns[Random.nextInt(spawns.size)]
                a.x = sp.first
                a.y = sp.second
                a.hp = a.maxHp
                a.alive = true
                a.ammo = a.weapon.magSize
                a.reloadTimer = 0f
                a.invulnTimer = 1.6f
                spawnRing(a.x, a.y, 44f, a.accent.colorHex)
            }
        }
    }

    private fun fireWeapon(a: CombatActor, isBot: Boolean = false) {
        val w = a.weapon
        a.ammo = (a.ammo - 1).coerceAtLeast(0)
        a.fireCooldown = if (isBot) w.fireIntervalSec * 1.45f else w.fireIntervalSec
        a.recoilKick = if (w == WeaponType.SHOTGUN) 11f else if (w == WeaponType.DMR) 9f else 5.5f
        a.muzzleFlashTimer = 0.065f
        if (a.kind == ActorKind.LOCAL) {
            a.shotSeqOut++
            localLastShotDir = a.aimAngle
            shakeIntensity = maxOf(shakeIntensity, if (w == WeaponType.SHOTGUN) 8.5f else if (w == WeaponType.DMR) 6.5f else 2.2f)
            onFireHaptic()
        }

        spawnWeaponTracers(a, a.aimAngle, remoteVisualOnly = false, botSpreadBonus = if (isBot) 0.065f else 0f)
        if (a.ammo == 0 && a.reloadTimer <= 0f) {
            a.reloadTimer = w.reloadSec
        }
    }

    private fun spawnWeaponTracers(
        a: CombatActor,
        aimAngle: Float,
        remoteVisualOnly: Boolean,
        botSpreadBonus: Float = 0f
    ) {
        val w = a.weapon
        val muzzleDist = 30f
        val mx = a.x + cos(aimAngle) * muzzleDist
        val my = a.y + sin(aimAngle) * muzzleDist
        a.muzzleFlashTimer = 0.07f

        // Eject brass shell casing
        val sideAngle = aimAngle + PI.toFloat() * 0.58f
        particles.add(
            Particle(
                x = a.x + cos(sideAngle) * 10f,
                y = a.y + sin(sideAngle) * 10f,
                vx = cos(sideAngle) * (85f + Random.nextFloat() * 55f),
                vy = sin(sideAngle) * (85f + Random.nextFloat() * 55f),
                size = 3.2f,
                life = 0.36f,
                maxLife = 0.36f,
                colorHex = 0xFFFFD166
            )
        )

        repeat(w.pellets) {
            val spread = (Random.nextFloat() - 0.5f) * 2f * (w.spreadRad + botSpreadBonus)
            val ang = aimAngle + spread
            val speed = w.projectileSpeed
            projectiles.add(
                Projectile(
                    x = mx,
                    y = my,
                    prevX = mx,
                    prevY = my,
                    vx = cos(ang) * speed,
                    vy = sin(ang) * speed,
                    ownerId = if (remoteVisualOnly) "remote_visual_${a.id}" else a.id,
                    ownerCallsign = a.callsign,
                    ownerTeam = a.team,
                    damage = if (remoteVisualOnly) 0 else w.damage,
                    weapon = w,
                    remainingDist = w.range
                )
            )
        }
    }

    private fun updateProjectiles(dt: Float) {
        val it = projectiles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            val nx = p.x + p.vx * dt
            val ny = p.y + p.vy * dt
            val stepDist = hypot(nx - p.x, ny - p.y)

            // Out of bounds or cover impact
            if (nx < 0 || nx > map.width || ny < 0 || ny > map.height || hitsAnyObstacle(nx, ny)) {
                spawnImpactSparks(p.x, p.y, p.weapon.tracerHex, count = 5)
                it.remove()
                continue
            }

            // Hit actor check (ignore self & teammates unless FFA)
            var hitActor: CombatActor? = null
            for (actor in actors) {
                if (!actor.alive || actor.isDashing || actor.invulnTimer > 0f) continue
                if (actor.id == p.ownerId || p.ownerId.endsWith(actor.id)) continue
                if (config.mode == MatchMode.TDM && actor.team == p.ownerTeam) continue
                if (pointToSegmentDist(actor.x, actor.y, p.x, p.y, nx, ny) <= actor.radius + 4f) {
                    hitActor = actor
                    break
                }
            }

            if (hitActor != null && p.damage > 0) {
                spawnImpactSparks(nx, ny, 0xFFFF4D5A, count = 7)
                if (p.ownerId == localUid && hitActor.kind == ActorKind.REMOTE) {
                    // Instant crisp client hitmarker + network hit delivery
                    hitmarkerTimer = 0.22f
                    val l = localActor()
                    l.damageDealt += p.damage
                    floatingDamages.add(
                        FloatingDamage(hitActor.x, hitActor.y - 34f, "${p.damage}", 0.55f, 0xFFFFB020)
                    )
                    onRemoteHitReported(hitActor.id, p.damage, p.weapon)
                    onLocalHitFeedback(false)
                } else if (hitActor.kind != ActorKind.REMOTE) {
                    applyDamageToActor(
                        target = hitActor,
                        damage = p.damage,
                        attackerId = p.ownerId,
                        attackerCallsign = p.ownerCallsign,
                        weapon = p.weapon
                    )
                }
                it.remove()
                continue
            }

            val rem = p.remainingDist - stepDist
            if (rem <= 0f) {
                it.remove()
            } else {
                // Mutate via replacement list slot? Safe iterator update:
                it.remove()
                pendingProjectiles.add(p.copy(x = nx, y = ny, prevX = p.x, prevY = p.y, remainingDist = rem))
            }
        }
        if (pendingProjectiles.isNotEmpty()) {
            projectiles.addAll(pendingProjectiles)
            pendingProjectiles.clear()
        }
    }

    private val pendingProjectiles = mutableListOf<Projectile>()

    private fun updateGrenades(dt: Float) {
        val it = grenades.iterator()
        while (it.hasNext()) {
            val g = it.next()
            g.elapsed += dt
            val t = (g.elapsed / g.flightTime).coerceIn(0f, 1f)
            g.x = g.startX + (g.targetX - g.startX) * t
            g.y = g.startY + (g.targetY - g.startY) * t
            if (t >= 1f) {
                g.fuseAfterLand -= dt
                if (g.fuseAfterLand <= 0f) {
                    explodeGrenade(g)
                    it.remove()
                }
            }
        }
    }

    private fun explodeGrenade(g: Grenade) {
        shakeIntensity = maxOf(shakeIntensity, 14f)
        spawnRing(g.x, g.y, g.blastRadius, 0xFFFF922B)
        spawnImpactSparks(g.x, g.y, 0xFFFFB020, count = 22)
        for (actor in actors) {
            if (!actor.alive || actor.isDashing || actor.invulnTimer > 0f) continue
            val dist = hypot(actor.x - g.x, actor.y - g.y)
            if (dist <= g.blastRadius) {
                if (config.mode == MatchMode.TDM && actor.team == g.ownerTeam && actor.id != g.ownerId) continue
                val falloff = (1f - (dist / g.blastRadius) * 0.6f).coerceIn(0.35f, 1f)
                val dmg = (90f * falloff).toInt()
                if (g.ownerId == localUid && actor.kind == ActorKind.REMOTE) {
                    onRemoteHitReported(actor.id, dmg, WeaponType.SHOTGUN)
                    hitmarkerTimer = 0.25f
                } else if (actor.kind != ActorKind.REMOTE) {
                    applyDamageToActor(actor, dmg, g.ownerId, g.ownerCallsign, WeaponType.SHOTGUN, weaponLabel = "FRAG")
                }
            }
        }
    }

    private fun applyDamageToActor(
        target: CombatActor,
        damage: Int,
        attackerId: String,
        attackerCallsign: String,
        weapon: WeaponType,
        weaponLabel: String = weapon.roleLabel
    ) {
        if (!target.alive) return
        target.hp = (target.hp - damage).coerceAtLeast(0)
        target.hitFlashTimer = 0.14f
        floatingDamages.add(
            FloatingDamage(
                x = target.x + (Random.nextFloat() - 0.5f) * 18f,
                y = target.y - 36f,
                text = "-$damage",
                life = 0.65f,
                colorHex = if (target.kind == ActorKind.LOCAL) 0xFFFF4D5A else 0xFFFFD166
            )
        )

        val attacker = actors.firstOrNull { it.id == attackerId }
        attacker?.let { it.damageDealt += damage }

        if (target.kind == ActorKind.LOCAL) {
            damageVignette = (damageVignette + 0.55f).coerceAtMost(0.95f)
            shakeIntensity = maxOf(shakeIntensity, 6.5f)
            onLocalDamaged()
        }
        if (attackerId == localUid) {
            hitmarkerTimer = 0.2f
            onLocalHitFeedback(target.hp == 0)
        }

        if (target.hp == 0) {
            target.alive = false
            target.deaths++
            target.respawnTimer = 2.8f
            spawnRing(target.x, target.y, 58f, target.accent.colorHex)
            spawnImpactSparks(target.x, target.y, target.accent.colorHex, count = 16)
            attacker?.let { it.kills++ }
            if (target.team == 0) team1Score++ else team0Score++
            if (attackerId == localUid) {
                hitstopTimer = 0.04f
                shakeIntensity = maxOf(shakeIntensity, 10f)
            }
            killFeed.add(
                0,
                KillFeedEntry(
                    killer = attackerCallsign,
                    victim = target.callsign,
                    weapon = weaponLabel,
                    life = 4.5f,
                    localInvolved = attackerId == localUid || target.id == localUid
                )
            )
            if (killFeed.size > 4) killFeed.removeAt(killFeed.lastIndex)
        }
    }

    private fun updateParticles(dt: Float) {
        val pit = particles.iterator()
        while (pit.hasNext()) {
            val pt = pit.next()
            pt.life -= dt
            if (pt.life <= 0f) {
                pit.remove()
            } else {
                pt.x += pt.vx * dt
                pt.y += pt.vy * dt
                pt.vx *= exp(-4f * dt)
                pt.vy *= exp(-4f * dt)
                if (pt.isRing) pt.size += dt * 190f
            }
        }
        val fit = floatingDamages.iterator()
        while (fit.hasNext()) {
            val f = fit.next()
            f.life -= dt
            f.y -= dt * 36f
            if (f.life <= 0f) fit.remove()
        }
        val git = ghostTrails.iterator()
        while (git.hasNext()) {
            val g = git.next()
            val na = g.alpha - dt * 2.8f
            git.remove()
            if (na > 0.03f) pendingGhosts.add(g.copy(alpha = na))
        }
        if (pendingGhosts.isNotEmpty()) {
            ghostTrails.addAll(pendingGhosts)
            pendingGhosts.clear()
        }
        val kit = killFeed.iterator()
        while (kit.hasNext()) {
            val k = kit.next()
            k.life -= dt
            if (k.life <= 0f) kit.remove()
        }
    }

    private val pendingGhosts = mutableListOf<GhostTrail>()

    private fun updateCamera(dt: Float) {
        val local = localActor()
        // Smooth over-the-shoulder lookahead towards aim direction
        val lookDist = if (aimEngaged) 72f else 42f
        val desiredX = local.x + cos(local.aimAngle) * lookDist
        val desiredY = local.y + sin(local.aimAngle) * lookDist
        val smooth = 1f - exp(-8.5f * dt)
        camX += (desiredX - camX) * smooth
        camY += (desiredY - camY) * smooth
        val desiredZoom = if (local.isDashing) 0.94f else 1.0f
        camZoom += (desiredZoom - camZoom) * (1f - exp(-6f * dt))
    }

    private fun moveWithCollision(a: CombatActor, dt: Float) {
        val newX = (a.x + a.vx * dt).coerceIn(a.radius + 14f, map.width - a.radius - 14f)
        if (!collidesWithObstacle(newX, a.y, a.radius)) a.x = newX
        val newY = (a.y + a.vy * dt).coerceIn(a.radius + 14f, map.height - a.radius - 14f)
        if (!collidesWithObstacle(a.x, newY, a.radius)) a.y = newY
    }

    private fun collidesWithObstacle(cx: Float, cy: Float, r: Float): Boolean {
        for (o in map.obstacles) {
            val closestX = cx.coerceIn(o.x, o.x + o.w)
            val closestY = cy.coerceIn(o.y, o.y + o.h)
            val dx = cx - closestX
            val dy = cy - closestY
            if (dx * dx + dy * dy < r * r) return true
        }
        return false
    }

    private fun hitsAnyObstacle(px: Float, py: Float): Boolean {
        for (o in map.obstacles) {
            if (px >= o.x && px <= o.x + o.w && py >= o.y && py <= o.y + o.h) return true
        }
        return false
    }

    private fun hasLineOfSight(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val steps = 12
        for (i in 1 until steps) {
            val t = i / steps.toFloat()
            if (hitsAnyObstacle(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t)) return false
        }
        return true
    }

    private fun findNearestVisibleEnemy(self: CombatActor, maxRange: Float): CombatActor? {
        var best: CombatActor? = null
        var bestDist = maxRange
        for (other in actors) {
            if (!other.alive || other.id == self.id) continue
            if (config.mode == MatchMode.TDM && other.team == self.team) continue
            val d = hypot(other.x - self.x, other.y - self.y)
            if (d < bestDist && hasLineOfSight(self.x, self.y, other.x, other.y)) {
                bestDist = d
                best = other
            }
        }
        return best
    }

    private fun findBestAimAssistTarget(self: CombatActor, aimAngle: Float, maxRange: Float): CombatActor? {
        var best: CombatActor? = null
        var bestScore = Float.MAX_VALUE
        for (other in actors) {
            if (!other.alive || other.id == self.id) continue
            if (config.mode == MatchMode.TDM && other.team == self.team) continue
            val d = hypot(other.x - self.x, other.y - self.y)
            if (d > maxRange || !hasLineOfSight(self.x, self.y, other.x, other.y)) continue
            val angDiff = abs(normalizeAngle(atan2(other.y - self.y, other.x - self.x) - aimAngle))
            if (angDiff < 0.25f && angDiff < bestScore) {
                bestScore = angDiff
                best = other
            }
        }
        return best
    }

    private fun spawnImpactSparks(x: Float, y: Float, colorHex: Long, count: Int) {
        repeat(count) {
            val ang = Random.nextFloat() * 2f * PI.toFloat()
            val spd = 60f + Random.nextFloat() * 230f
            val life = 0.16f + Random.nextFloat() * 0.28f
            particles.add(
                Particle(x, y, cos(ang) * spd, sin(ang) * spd, 2.5f + Random.nextFloat() * 3.5f, life, life, colorHex)
            )
        }
    }

    private fun spawnRing(x: Float, y: Float, startSize: Float, colorHex: Long) {
        particles.add(Particle(x, y, 0f, 0f, startSize * 0.35f, 0.32f, 0.32f, colorHex, isRing = true))
    }

    private fun finishMatch() {
        if (matchOver) return
        matchOver = true
        val l = localActor()
        val victory = if (config.localTeam == 0) team0Score >= team1Score else team1Score >= team0Score
        val xp = (l.kills * 35 + if (victory) 120 else 45 + l.damageDealt / 15).coerceIn(40, 1200)
        val mvp = actors.maxByOrNull { it.kills }?.callsign ?: l.callsign
        rebuildHud()
        onMatchFinished(
            MatchSummary(
                mapId = config.mapId,
                mode = config.mode,
                isMultiplayer = config.isMultiplayer,
                victory = victory,
                kills = l.kills,
                deaths = l.deaths,
                damageDealt = l.damageDealt,
                team0Score = team0Score,
                team1Score = team1Score,
                xpEarned = xp,
                weaponUsed = localWeaponPrimary,
                mvpCallsign = mvp
            )
        )
    }

    private fun rebuildHud() {
        val l = localActor()
        val reloadProgress = if (l.isReloading) (1f - (l.reloadTimer / l.weapon.reloadSec)).coerceIn(0f, 1f) else 0f
        hudSnapshot = HudSnapshot(
            hp = l.hp,
            maxHp = l.maxHp,
            alive = l.alive,
            respawnSec = l.respawnTimer.coerceAtLeast(0f),
            ammo = l.ammo,
            maxAmmo = l.weapon.magSize,
            weapon = l.weapon,
            secondaryWeapon = if (usingPrimary) localWeaponSecondary else localWeaponPrimary,
            reloading = l.isReloading,
            reloadProgress = reloadProgress,
            dashReadyFraction = (1f - (l.dashCooldown / 2.4f)).coerceIn(0f, 1f),
            grenadeReadyFraction = (1f - (l.grenadeCooldown / 8.0f)).coerceIn(0f, 1f),
            team0Score = team0Score,
            team1Score = team1Score,
            localKills = l.kills,
            localDeaths = l.deaths,
            targetKills = config.targetKills,
            timeRemainingSec = (matchDurationSec - matchElapsed).toInt().coerceAtLeast(0),
            hitmarkerAlpha = (hitmarkerTimer / 0.22f).coerceIn(0f, 1f),
            damageVignette = damageVignette,
            killFeed = killFeed.toList(),
            matchOver = matchOver,
            mode = config.mode,
            playerCount = actors.size,
            isMultiplayer = config.isMultiplayer
        )
    }

    private fun normalizeAngle(a: Float): Float {
        var r = a
        while (r > PI) r -= (2 * PI).toFloat()
        while (r < -PI) r += (2 * PI).toFloat()
        return r
    }

    private fun pointToSegmentDist(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val lenSq = dx * dx + dy * dy
        if (lenSq < 0.001f) return hypot(px - x1, py - y1)
        val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = x1 + t * dx
        val projY = y1 + t * dy
        return hypot(px - projX, py - projY)
    }
}
