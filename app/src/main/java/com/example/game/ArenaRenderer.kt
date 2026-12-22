package com.example.game

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import com.example.data.model.ArenaMapId
import com.example.data.model.CoverObstacle
import com.example.data.model.MatchMode
import com.example.data.model.ObstacleKind
import com.example.data.model.WeaponType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val dmgPaint = Paint().apply {
    isAntiAlias = true
    textAlign = Paint.Align.CENTER
    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    textSize = 26f
}

private val namePaint = Paint().apply {
    isAntiAlias = true
    textAlign = Paint.Align.CENTER
    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    textSize = 18f
}

fun DrawScope.renderVanguardArena(engine: VanguardGameEngine) {
    val map = engine.map
    val isFoundry = map.id == ArenaMapId.FOUNDRY

    // Adaptive tactical zoom: crisp visibility on both portrait phones & wide tablets
    val baseScale = min(size.width / 820f, size.height / 760f).coerceIn(0.68f, 1.35f) * engine.camZoom
    val shakeX = if (engine.shakeIntensity > 0.2f) (Random.nextFloat() - 0.5f) * engine.shakeIntensity * 2f else 0f
    val shakeY = if (engine.shakeIntensity > 0.2f) (Random.nextFloat() - 0.5f) * engine.shakeIntensity * 2f else 0f

    val offsetX = size.width * 0.5f - engine.camX * baseScale + shakeX
    val offsetY = size.height * 0.5f - engine.camY * baseScale + shakeY

    // Deep atmospheric surround
    drawRect(
        brush = Brush.radialGradient(
            colors = if (isFoundry) listOf(Color(0xFF19222C), Color(0xFF0A0F14))
            else listOf(Color(0xFF2B2520), Color(0xFF121114)),
            center = Offset(size.width * 0.5f, size.height * 0.5f),
            radius = maxOf(size.width, size.height) * 0.85f
        )
    )

    withTransform({
        translate(offsetX, offsetY)
        scale(baseScale, baseScale, pivot = Offset.Zero)
    }) {
        drawArenaFloor(map.width, map.height, isFoundry)

        // Subtle grenade target ground blast previews
        for (g in engine.grenades) {
            val t = (g.elapsed / g.flightTime).coerceIn(0f, 1f)
            val pulse = 0.22f + 0.14f * sin(engine.renderTime * 18f)
            drawCircle(
                color = Color(0xFFFF5A36).copy(alpha = pulse),
                radius = g.blastRadius,
                center = Offset(g.targetX, g.targetY)
            )
            drawCircle(
                color = Color(0xFFFF922B).copy(alpha = 0.72f),
                radius = g.blastRadius,
                center = Offset(g.targetX, g.targetY),
                style = Stroke(width = 3f)
            )
            drawCircle(
                color = Color(0xFFFFD166).copy(alpha = 0.35f),
                radius = g.blastRadius * t,
                center = Offset(g.targetX, g.targetY),
                style = Stroke(width = 2.5f)
            )
        }

        // Dash ghost afterimages
        for (ghost in engine.ghostTrails) {
            drawCircle(
                color = Color(ghost.colorHex).copy(alpha = ghost.alpha * 0.45f),
                radius = 20f,
                center = Offset(ghost.x, ghost.y)
            )
            drawCircle(
                color = Color(ghost.colorHex).copy(alpha = ghost.alpha * 0.8f),
                radius = 24f,
                center = Offset(ghost.x, ghost.y),
                style = Stroke(width = 2f)
            )
        }

        // Depth-sorted 2.5D renderables (obstacles + actors sorted by base Y)
        val sortedObstacles = map.obstacles.sortedBy { it.y + it.h }
        val sortedActors = engine.actors.filter { it.alive }.sortedBy { it.y }
        var oi = 0
        var ai = 0
        while (oi < sortedObstacles.size || ai < sortedActors.size) {
            val oY = if (oi < sortedObstacles.size) sortedObstacles[oi].y + sortedObstacles[oi].h else Float.MAX_VALUE
            val aY = if (ai < sortedActors.size) sortedActors[ai].y + 18f else Float.MAX_VALUE
            if (oY <= aY) {
                drawObstacle25D(sortedObstacles[oi], isFoundry)
                oi++
            } else {
                val act = sortedActors[ai]
                drawOperatorRig(act, engine.localActor().team, engine.config.mode, engine.renderTime)
                ai++
            }
        }

        // Flying grenades with 2.5D parabolic height arc
        for (g in engine.grenades) {
            val t = (g.elapsed / g.flightTime).coerceIn(0f, 1f)
            val arcH = sin(t * PI.toFloat()) * 90f
            drawOval(
                color = Color.Black.copy(alpha = 0.42f),
                topLeft = Offset(g.x - 10f, g.y - 6f),
                size = Size(20f, 12f)
            )
            drawCircle(color = Color(0xFF394654), radius = 9f, center = Offset(g.x, g.y - arcH))
            drawCircle(color = Color(0xFFFF6B4A), radius = 4f, center = Offset(g.x, g.y - arcH))
        }

        // Crisp glowing bullet tracers
        for (p in engine.projectiles) {
            val c = Color(p.weapon.tracerHex)
            drawLine(
                color = c.copy(alpha = 0.35f),
                start = Offset(p.prevX, p.prevY),
                end = Offset(p.x, p.y),
                strokeWidth = 8f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White,
                start = Offset((p.prevX + p.x) * 0.5f, (p.prevY + p.y) * 0.5f),
                end = Offset(p.x, p.y),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }

        // Sparks, shell casings, and shockwave rings
        for (pt in engine.particles) {
            val alpha = (pt.life / pt.maxLife).coerceIn(0f, 1f)
            val col = Color(pt.colorHex).copy(alpha = alpha)
            if (pt.isRing) {
                drawCircle(color = col, radius = pt.size, center = Offset(pt.x, pt.y), style = Stroke(width = 4.5f * alpha))
            } else {
                drawCircle(color = col, radius = pt.size * alpha.coerceAtLeast(0.4f), center = Offset(pt.x, pt.y))
            }
        }

        // Aim laser / tactical reticle in world space for crisp TPP precision
        val local = engine.localActor()
        if (local.alive) {
            val aimLen = if (local.weapon == WeaponType.DMR) 320f else 185f
            val tx = local.x + cos(local.aimAngle) * aimLen
            val ty = local.y + sin(local.aimAngle) * aimLen
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(local.accent.toColor().copy(alpha = 0.32f), Color.Transparent),
                    start = Offset(local.x + cos(local.aimAngle) * 34f, local.y + sin(local.aimAngle) * 34f),
                    end = Offset(tx, ty)
                ),
                start = Offset(local.x + cos(local.aimAngle) * 34f, local.y + sin(local.aimAngle) * 34f),
                end = Offset(tx, ty),
                strokeWidth = 2.2f
            )
            drawCircle(
                color = local.accent.toColor().copy(alpha = 0.72f),
                radius = 12f + local.recoilKick * 0.6f,
                center = Offset(tx, ty),
                style = Stroke(width = 2f)
            )
            drawCircle(
                color = Color.White,
                radius = 2.5f,
                center = Offset(tx, ty)
            )
        }

        // Floating damage numbers
        for (fd in engine.floatingDamages) {
            val alpha = (fd.life / 0.65f).coerceIn(0f, 1f)
            dmgPaint.color = android.graphics.Color.argb(
                (alpha * 255).toInt(),
                ((fd.colorHex shr 16) and 0xFF).toInt(),
                ((fd.colorHex shr 8) and 0xFF).toInt(),
                (fd.colorHex and 0xFF).toInt()
            )
            drawContext.canvas.nativeCanvas.drawText(fd.text, fd.x, fd.y, dmgPaint)
        }
    }

    // Center Hitmarker X flash
    if (engine.hitmarkerTimer > 0f) {
        val alpha = (engine.hitmarkerTimer / 0.22f).coerceIn(0f, 1f)
        val cx = size.width * 0.5f
        val cy = size.height * 0.48f
        val r1 = 8f
        val r2 = 20f
        val c = Color.White.copy(alpha = alpha)
        drawLine(c, Offset(cx - r2, cy - r2), Offset(cx - r1, cy - r1), 3.5f, StrokeCap.Round)
        drawLine(c, Offset(cx + r2, cy - r2), Offset(cx + r1, cy - r1), 3.5f, StrokeCap.Round)
        drawLine(c, Offset(cx - r2, cy + r2), Offset(cx - r1, cy + r1), 3.5f, StrokeCap.Round)
        drawLine(c, Offset(cx + r2, cy + r2), Offset(cx + r1, cy + r1), 3.5f, StrokeCap.Round)
    }

    // Damage crimson edge vignette
    if (engine.damageVignette > 0.02f) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color(0xFFFF2E4C).copy(alpha = engine.damageVignette * 0.42f)),
                center = Offset(size.width * 0.5f, size.height * 0.5f),
                radius = maxOf(size.width, size.height) * 0.65f
            )
        )
    }
}

private fun DrawScope.drawArenaFloor(width: Float, height: Float, isFoundry: Boolean) {
    val floorBase = if (isFoundry) Color(0xFF1F2A35) else Color(0xFFC29E73)
    val gridLine = if (isFoundry) Color(0xFF2B3A49) else Color(0xFFA8835B)
    val laneAccent = if (isFoundry) Color(0xFFFFB020).copy(alpha = 0.14f) else Color(0xFF2B5F7A).copy(alpha = 0.15f)

    drawRect(color = floorBase, topLeft = Offset.Zero, size = Size(width, height))

    // Tactical concrete / sandstone grid tiles
    val tile = 100f
    var x = 0f
    while (x <= width) {
        drawLine(gridLine.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, height), strokeWidth = 1.6f)
        x += tile
    }
    var y = 0f
    while (y <= height) {
        drawLine(gridLine.copy(alpha = 0.5f), Offset(0f, y), Offset(width, y), strokeWidth = 1.6f)
        y += tile
    }

    // Symmetrical center objective ring & spawn zone markings
    drawCircle(
        color = laneAccent,
        radius = 230f,
        center = Offset(width * 0.5f, height * 0.5f),
        style = Stroke(width = 14f)
    )
    drawRect(
        color = Color(0xFF2CE6C5).copy(alpha = 0.10f),
        topLeft = Offset(24f, 220f),
        size = Size(140f, height - 440f)
    )
    drawRect(
        color = Color(0xFFFF4D5A).copy(alpha = 0.10f),
        topLeft = Offset(width - 164f, 220f),
        size = Size(140f, height - 440f)
    )

    // Lighting pools for atmospheric depth
    if (isFoundry) {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFFF8811).copy(alpha = 0.25f), Color.Transparent),
                center = Offset(width * 0.5f, height * 0.5f),
                radius = 330f
            ),
            radius = 330f,
            center = Offset(width * 0.5f, height * 0.5f)
        )
    } else {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFFFDF99).copy(alpha = 0.22f), Color.Transparent),
                center = Offset(width * 0.5f, height * 0.5f),
                radius = 350f
            ),
            radius = 350f,
            center = Offset(width * 0.5f, height * 0.5f)
        )
    }

    // Outer perimeter walls
    drawRect(
        color = if (isFoundry) Color(0xFF0E141B) else Color(0xFF5D4837),
        topLeft = Offset.Zero,
        size = Size(width, height),
        style = Stroke(width = 24f)
    )
    drawRect(
        color = if (isFoundry) Color(0xFFFFB020).copy(alpha = 0.45f) else Color(0xFF2CE6C5).copy(alpha = 0.4f),
        topLeft = Offset(12f, 12f),
        size = Size(width - 24f, height - 24f),
        style = Stroke(width = 3f)
    )
}

private fun DrawScope.drawObstacle25D(o: CoverObstacle, isFoundry: Boolean) {
    val lift = o.height
    // Ground ambient shadow cast southeast
    drawRoundRect(
        color = Color.Black.copy(alpha = if (isFoundry) 0.48f else 0.34f),
        topLeft = Offset(o.x + 14f, o.y + 18f),
        size = Size(o.w, o.h),
        cornerRadius = CornerRadius(6f, 6f)
    )

    val (topColor, frontColor, trimColor) = when (o.kind) {
        ObstacleKind.FURNACE -> Triple(Color(0xFF2A323D), Color(0xFF1A2028), Color(0xFFFF922B))
        ObstacleKind.CONTAINER -> if (isFoundry) {
            Triple(Color(0xFF395066), Color(0xFF223344), Color(0xFF2CE6C5))
        } else {
            Triple(Color(0xFF4C6573), Color(0xFF2D3F49), Color(0xFFFFB020))
        }
        ObstacleKind.BUNKER -> Triple(Color(0xFF414E5C), Color(0xFF252E38), Color(0xFF8AA0B5))
        ObstacleKind.SOLAR -> Triple(Color(0xFF234A6E), Color(0xFF162C42), Color(0xFF4DC9FF))
        ObstacleKind.CONCRETE -> if (isFoundry) {
            Triple(Color(0xFF495663), Color(0xFF2D3741), Color(0xFF6D7E8F))
        } else {
            Triple(Color(0xFF9C7B5C), Color(0xFF6E533B), Color(0xFFC4A180))
        }
    }

    // Extruded south wall face (gives strong 2.5D third-person depth)
    drawRect(
        color = frontColor,
        topLeft = Offset(o.x, o.y + o.h - lift * 0.4f),
        size = Size(o.w, lift * 0.4f)
    )
    // Main roof plane shifted upward by lift
    val topY = o.y - lift * 0.55f
    drawRoundRect(
        color = topColor,
        topLeft = Offset(o.x, topY),
        size = Size(o.w, o.h),
        cornerRadius = CornerRadius(5f, 5f)
    )
    // Crisp top bevel highlight
    drawRoundRect(
        color = trimColor.copy(alpha = 0.55f),
        topLeft = Offset(o.x + 2f, topY + 2f),
        size = Size(o.w - 4f, o.h - 4f),
        cornerRadius = CornerRadius(4f, 4f),
        style = Stroke(width = 2.5f)
    )

    // Detail accents per obstacle type
    when (o.kind) {
        ObstacleKind.FURNACE -> {
            drawRoundRect(
                color = Color(0xFFFF7A18).copy(alpha = 0.85f),
                topLeft = Offset(o.x + 28f, topY + 28f),
                size = Size(o.w - 56f, o.h - 56f),
                cornerRadius = CornerRadius(8f, 8f)
            )
            drawRoundRect(
                color = Color(0xFFFFE066),
                topLeft = Offset(o.x + 48f, topY + 48f),
                size = Size(o.w - 96f, o.h - 96f),
                cornerRadius = CornerRadius(6f, 6f)
            )
        }
        ObstacleKind.SOLAR -> {
            val cols = 3
            val cellW = (o.w - 16f) / cols
            for (c in 1 until cols) {
                drawLine(Color(0xFF9EE6FF).copy(alpha = 0.55f), Offset(o.x + 8f + c * cellW, topY + 6f), Offset(o.x + 8f + c * cellW, topY + o.h - 6f), 2f)
            }
            drawLine(Color(0xFF9EE6FF).copy(alpha = 0.45f), Offset(o.x + 8f, topY + o.h * 0.5f), Offset(o.x + o.w - 8f, topY + o.h * 0.5f), 2f)
        }
        ObstacleKind.CONTAINER -> {
            var rx = o.x + 18f
            while (rx < o.x + o.w - 12f) {
                drawLine(Color.Black.copy(alpha = 0.25f), Offset(rx, topY + 6f), Offset(rx, topY + o.h - 6f), 4f)
                rx += 22f
            }
        }
        else -> Unit
    }
}

private fun DrawScope.drawOperatorRig(
    a: CombatActor,
    localTeam: Int,
    mode: MatchMode,
    renderTime: Float
) {
    val isFriendly = a.kind == ActorKind.LOCAL || (mode == MatchMode.TDM && a.team == localTeam)
    val accent = if (a.hitFlashTimer > 0f) Color.White else a.accent.toColor()
    val armorBase = if (isFriendly) Color(0xFF283747) else Color(0xFF3E262E)
    val deg = (a.aimAngle * 180f / PI).toFloat()

    // Soft contact ground shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.44f),
        topLeft = Offset(a.x - 21f, a.y - 4f),
        size = Size(42f, 24f)
    )

    // Diegetic team/health ring around operator feet
    val ringColor = if (a.kind == ActorKind.LOCAL) Color(0xFFFFB020) else if (isFriendly) Color(0xFF2CE6C5) else Color(0xFFFF4D5A)
    drawCircle(
        color = ringColor.copy(alpha = 0.24f),
        radius = 27f,
        center = Offset(a.x, a.y + 4f),
        style = Stroke(width = 3.5f)
    )
    if (a.invulnTimer > 0f) {
        drawCircle(
            color = Color(0xFF7EE787).copy(alpha = 0.45f + 0.25f * sin(renderTime * 16f)),
            radius = 34f,
            center = Offset(a.x, a.y),
            style = Stroke(width = 3f)
        )
    }

    // Articulated upper body rotated smoothly toward aim angle
    withTransform({
        translate(a.x, a.y - 10f)
        rotate(deg, pivot = Offset.Zero)
    }) {
        // Animated boots / stride
        val stride = sin(a.stridePhase) * 8f
        drawRoundRect(
            color = Color(0xFF151C24),
            topLeft = Offset(-6f + stride, -15f),
            size = Size(13f, 8f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        drawRoundRect(
            color = Color(0xFF151C24),
            topLeft = Offset(-6f - stride, 7f),
            size = Size(13f, 8f),
            cornerRadius = CornerRadius(3f, 3f)
        )

        // Tactical backpack
        drawRoundRect(
            color = Color(0xFF1B242E),
            topLeft = Offset(-19f, -11f),
            size = Size(12f, 22f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRect(color = accent, topLeft = Offset(-18f, -6f), size = Size(3f, 12f))

        // Armored shoulder pads
        drawRoundRect(
            color = armorBase,
            topLeft = Offset(-9f, -19f),
            size = Size(18f, 38f),
            cornerRadius = CornerRadius(9f, 9f)
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.75f),
            topLeft = Offset(-6f, -18f),
            size = Size(10f, 6f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.75f),
            topLeft = Offset(-6f, 12f),
            size = Size(10f, 6f),
            cornerRadius = CornerRadius(3f, 3f)
        )

        // Weapon rig with recoil kickback
        val kick = -a.recoilKick
        val gunLen = when (a.weapon) {
            WeaponType.DMR -> 42f
            WeaponType.SHOTGUN -> 33f
            WeaponType.CARBINE -> 34f
            WeaponType.SMG -> 25f
        }
        drawRoundRect(
            color = Color(0xFF121820),
            topLeft = Offset(4f + kick, 4f),
            size = Size(gunLen, 7.5f),
            cornerRadius = CornerRadius(2f, 2f)
        )
        drawRect(
            color = accent,
            topLeft = Offset(10f + kick, 6f),
            size = Size(gunLen * 0.45f, 3f)
        )

        // Muzzle flash cone
        if (a.muzzleFlashTimer > 0f) {
            val flashPath = Path().apply {
                moveTo(gunLen + 3f + kick, 7.5f)
                lineTo(gunLen + 26f + kick, -2f)
                lineTo(gunLen + 32f + kick, 7.5f)
                lineTo(gunLen + 26f + kick, 17f)
                close()
            }
            drawPath(flashPath, color = Color(0xFFFFE066).copy(alpha = 0.92f))
        }

        // Helmet & visor optical glint
        drawCircle(color = if (a.hitFlashTimer > 0f) Color.White else Color(0xFF202B36), radius = 12f, center = Offset.Zero)
        drawArc(
            color = accent,
            startAngle = -55f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(-8.5f, -8.5f),
            size = Size(17f, 17f),
            style = Stroke(width = 4.2f, cap = StrokeCap.Round)
        )
    }

    // Floating overhead compact HP bar & callsign
    val hpFrac = (a.hp.toFloat() / a.maxHp).coerceIn(0f, 1f)
    if (a.kind != ActorKind.LOCAL || hpFrac < 1f) {
        val barW = 46f
        val barY = a.y - 46f
        drawRoundRect(
            color = Color(0xCC0A0F14),
            topLeft = Offset(a.x - barW * 0.5f, barY),
            size = Size(barW, 6f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        drawRoundRect(
            color = ringColor,
            topLeft = Offset(a.x - barW * 0.5f + 1f, barY + 1f),
            size = Size((barW - 2f) * hpFrac, 4f),
            cornerRadius = CornerRadius(2f, 2f)
        )
    }
    if (a.kind != ActorKind.LOCAL) {
        namePaint.color = if (isFriendly) android.graphics.Color.rgb(44, 230, 197) else android.graphics.Color.rgb(255, 110, 120)
        drawContext.canvas.nativeCanvas.drawText(a.callsign, a.x, a.y - 52f, namePaint)
    }
}

fun DrawScope.renderTacticalMinimap(engine: VanguardGameEngine) {
    val map = engine.map
    val scaleX = size.width / map.width
    val scaleY = size.height / map.height

    drawRoundRect(
        color = Color(0xCC0A0F14),
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = CornerRadius(10f, 10f)
    )
    drawRoundRect(
        color = Color(0xFF2B3B4B),
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = CornerRadius(10f, 10f),
        style = Stroke(width = 2f)
    )

    // Cover blocks
    for (o in map.obstacles) {
        drawRect(
            color = Color(0xFF425466),
            topLeft = Offset(o.x * scaleX, o.y * scaleY),
            size = Size(o.w * scaleX, o.h * scaleY)
        )
    }

    val localTeam = engine.localActor().team
    for (a in engine.actors) {
        if (!a.alive) continue
        val dotX = a.x * scaleX
        val dotY = a.y * scaleY
        val isFriendly = a.kind == ActorKind.LOCAL || (engine.config.mode == MatchMode.TDM && a.team == localTeam)
        val dotColor = when {
            a.kind == ActorKind.LOCAL -> Color(0xFFFFB020)
            isFriendly -> Color(0xFF2CE6C5)
            else -> Color(0xFFFF4D5A)
        }
        drawCircle(
            color = dotColor,
            radius = if (a.kind == ActorKind.LOCAL) 4.8f else 3.6f,
            center = Offset(dotX, dotY)
        )
    }
}
