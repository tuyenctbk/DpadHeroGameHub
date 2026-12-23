package com.tdpham.games.trex

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.SparseArray
import java.util.Random
import kotlin.math.cos
import kotlin.math.sin

internal object TRexDrawer {

    private const val MAX_CACHED_SHADERS = 64

    // Pre-parsed color constants (avoid per-frame Color.parseColor allocations)
    private const val COLOR_CACTUS_FLOWER = 0xFFF48FB1.toInt()
    private const val COLOR_BROWN_DARK = 0xFF5D4037.toInt()
    private const val COLOR_SLATE_MID = 0xFF455A64.toInt()
    private const val COLOR_SLATE_DARK = 0xFF37474F.toInt()
    private const val COLOR_ROCK_GREY = 0xFF757575.toInt()
    private const val COLOR_CANYON_BLUE = 0xFF0288D1.toInt()
    private const val COLOR_STUMP_TOP = 0xFF8D6E63.toInt()
    private const val COLOR_METEOR_GLOW = 0x96FF6F00.toInt() // argb(150, 255, 111, 0)
    private const val COLOR_METEOR_TAIL_START = 0xFFFF5722.toInt()
    private const val COLOR_GOLD_BRIGHT = 0xFFFFD600.toInt()
    private const val COLOR_METEOR_BODY = 0xFF4E342E.toInt()
    private const val COLOR_YELLOW_HIGHLIGHT = 0xFFFFEB3B.toInt()
    private const val COLOR_THUNDERBOLT = 0xFFFFEA00.toInt()
    private const val COLOR_FIRE_RED = 0xFFFF3D00.toInt()
    private const val COLOR_FIRE_BASE = 0xFFFF6D00.toInt()
    private const val COLOR_DINO_GREEN = 0xFF43A047.toInt()

    private const val COLOR_NINJA = 0xFF212121.toInt()
    private const val COLOR_ASTRONAUT = 0xFFBDBDBD.toInt()
    private const val COLOR_ASTRONAUT_VISOR = 0x78B2EBF2 // argb(120, 178, 235, 242)
    private const val COLOR_ASTRONAUT_PACK = 0xFFE0E0E0.toInt()
    private const val COLOR_MUMMY = 0xFFFFF9C4.toInt()
    private const val COLOR_MUMMY_WRAP = 0xFFD7CCC8.toInt()
    private const val COLOR_TEENAGER = 0xFFFFCA28.toInt()
    private const val COLOR_ATHLETE = 0xFFFF5252.toInt()
    private const val COLOR_ZOMBIE = 0xFF9E9D24.toInt()
    private const val COLOR_ZOMBIE_SPOT = 0xFF689F38.toInt()
    private const val COLOR_ROBOT = 0xFF78909C.toInt()
    private const val COLOR_ROBOT_LINE = 0x64000000 // argb(100, 0, 0, 0)
    private const val COLOR_KING = 0xFFD4AF37.toInt()
    private const val COLOR_BABY_PACIFIER = 0xFF4FC3F7.toInt()
    private const val COLOR_BABY_CAP = 0xFFF8BBD0.toInt()
    private const val COLOR_DRAGON_DARK = 0xFF1B5E20.toInt()
    private const val COLOR_DRAGON_WING = 0xFF2E7D32.toInt()

    private val METEOR_GLOW_COLORS = intArrayOf(COLOR_METEOR_GLOW, Color.TRANSPARENT)
    private val METEOR_TAIL_COLORS = intArrayOf(COLOR_METEOR_TAIL_START, COLOR_GOLD_BRIGHT, Color.TRANSPARENT)
    private val METEOR_TAIL_STOPS = floatArrayOf(0f, 0.4f, 1f)

    private val meteorGlowShaders = SparseArray<Shader>()
    private val meteorTailShaders = SparseArray<Shader>()
    private val dinoBodyPaint = Paint()
    private val fireRandom = Random()

    private fun getMeteorGlowShader(widthKey: Int, r: Float): Shader {
        var shader = meteorGlowShaders.get(widthKey)
        if (shader == null) {
            if (meteorGlowShaders.size() >= MAX_CACHED_SHADERS) {
                meteorGlowShaders.clear()
            }
            shader = RadialGradient(r, r, r * 1.5f, METEOR_GLOW_COLORS, null, Shader.TileMode.CLAMP)
            meteorGlowShaders.put(widthKey, shader)
        }
        return shader
    }

    private fun getMeteorTailShader(widthKey: Int, obsWidth: Float, obsHeight: Float): Shader {
        var shader = meteorTailShaders.get(widthKey)
        if (shader == null) {
            if (meteorTailShaders.size() >= MAX_CACHED_SHADERS) {
                meteorTailShaders.clear()
            }
            shader = LinearGradient(
                0f, 0f, obsWidth * 1.5f, -obsHeight * 1.5f,
                METEOR_TAIL_COLORS, METEOR_TAIL_STOPS, Shader.TileMode.CLAMP
            )
            meteorTailShaders.put(widthKey, shader)
        }
        return shader
    }

    fun drawObstacle(
        canvas: Canvas,
        obs: TRexView.Obstacle,
        theme: TRexView.Theme,
        paint: Paint,
        pathBuffer: Path,
        isNightMode: Boolean,
        animationFrame: Int,
        walkFrame: Int
    ) {
        paint.style = Paint.Style.FILL
        paint.shader = null
        when (obs.type) {
            TRexView.ObstacleType.CACTUS -> {
                paint.color = theme.cactusColor
                val centerX = obs.x + obs.width / 2f
                val stemW = obs.width * 0.4f
                canvas.drawRoundRect(
                    centerX - stemW / 2f, obs.y,
                    centerX + stemW / 2f, obs.y + obs.height,
                    10f, 10f, paint
                )

                if (obs.height > 60f) {
                    val armY = obs.y + obs.height * 0.4f
                    canvas.drawRect(centerX - stemW / 2f - 15f, armY, centerX - stemW / 2f, armY + 12f, paint)
                    canvas.drawRect(centerX - stemW / 2f - 15f, armY - 15f, centerX - stemW / 2f - 5f, armY, paint)
                    val armY2 = obs.y + obs.height * 0.3f
                    canvas.drawRect(centerX + stemW / 2f, armY2, centerX + stemW / 2f + 15f, armY2 + 12f, paint)
                    canvas.drawRect(centerX + stemW / 2f + 5f, armY2 - 20f, centerX + stemW / 2f + 15f, armY2, paint)
                }

                if (obs.variant == 2) {
                    paint.color = COLOR_CACTUS_FLOWER
                    canvas.drawCircle(centerX, obs.y, 8f, paint)
                    if (obs.height > 60f) {
                        canvas.drawCircle(centerX - stemW / 2f - 15f, obs.y + obs.height * 0.4f - 15f, 6f, paint)
                        canvas.drawCircle(centerX + stemW / 2f + 15f, obs.y + obs.height * 0.3f - 20f, 6f, paint)
                    }
                    paint.color = theme.cactusColor
                }

                paint.color = Color.BLACK
                paint.alpha = 40
                canvas.drawRect(centerX - 2f, obs.y + 10f, centerX + 2f, obs.y + obs.height - 10f, paint)
                paint.alpha = 255
            }
            TRexView.ObstacleType.TREE -> {
                paint.color = COLOR_BROWN_DARK
                val trunkW = obs.width * 0.2f
                canvas.drawRect(
                    obs.x + (obs.width - trunkW) / 2f, obs.y + obs.height * 0.5f,
                    obs.x + (obs.width + trunkW) / 2f, obs.y + obs.height,
                    paint
                )

                paint.color = theme.treeColor
                when (obs.variant % 3) {
                    0 -> {
                        pathBuffer.reset()
                        for (i in 0..2) {
                            val ty = obs.y + (i * obs.height * 0.2f)
                            val th = obs.height * 0.4f
                            pathBuffer.moveTo(obs.x + obs.width / 2f, ty)
                            pathBuffer.lineTo(obs.x, ty + th)
                            pathBuffer.lineTo(obs.x + obs.width, ty + th)
                            pathBuffer.close()
                        }
                        canvas.drawPath(pathBuffer, paint)
                    }
                    1 -> {
                        canvas.drawCircle(obs.x + obs.width / 2f, obs.y + obs.height * 0.3f, obs.width * 0.5f, paint)
                        canvas.drawCircle(obs.x + obs.width * 0.3f, obs.y + obs.height * 0.45f, obs.width * 0.4f, paint)
                        canvas.drawCircle(obs.x + obs.width * 0.7f, obs.y + obs.height * 0.45f, obs.width * 0.4f, paint)
                    }
                    else -> {
                        pathBuffer.reset()
                        pathBuffer.moveTo(obs.x + obs.width * 0.5f, obs.y)
                        pathBuffer.lineTo(obs.x, obs.y + obs.height * 0.7f)
                        pathBuffer.lineTo(obs.x + obs.width, obs.y + obs.height * 0.7f)
                        pathBuffer.close()
                        canvas.drawPath(pathBuffer, paint)
                    }
                }
            }
            TRexView.ObstacleType.PTEROSAUR -> {
                paint.color = when (obs.variant % 3) {
                    0 -> COLOR_BROWN_DARK
                    1 -> COLOR_SLATE_MID
                    else -> COLOR_SLATE_DARK
                }

                // Relative coordinates for body
                val bodyLeft = obs.x + obs.width * 0.22f
                val bodyTop = obs.y + obs.height * 0.33f
                val bodyRight = obs.x + obs.width * 0.88f
                val bodyBottom = obs.y + obs.height * 0.83f
                canvas.drawOval(bodyLeft, bodyTop, bodyRight, bodyBottom, paint)

                // Beak/Head
                pathBuffer.reset()
                pathBuffer.moveTo(obs.x + obs.width * 0.44f, obs.y + obs.height * 0.41f)
                pathBuffer.lineTo(obs.x - obs.width * 0.11f, obs.y + obs.height * 0.25f)
                pathBuffer.lineTo(obs.x + obs.width * 0.44f, obs.y + obs.height * 0.75f)
                pathBuffer.close()
                canvas.drawPath(pathBuffer, paint)

                // Back of head
                pathBuffer.reset()
                pathBuffer.moveTo(obs.x + obs.width * 0.44f, obs.y + obs.height * 0.41f)
                pathBuffer.lineTo(obs.x + obs.width * 0.66f, obs.y + obs.height * 0.08f)
                pathBuffer.lineTo(obs.x + obs.width * 0.55f, obs.y + obs.height * 0.58f)
                pathBuffer.close()
                canvas.drawPath(pathBuffer, paint)

                // Wing
                val wingSpan = if (walkFrame == 0) -obs.height * 0.66f else obs.height * 0.66f
                pathBuffer.reset()
                pathBuffer.moveTo(obs.x + obs.width * 0.33f, obs.y + obs.height * 0.5f)
                pathBuffer.lineTo(obs.x + obs.width * 0.55f, obs.y + obs.height * 0.5f + wingSpan)
                pathBuffer.lineTo(obs.x + obs.width * 0.77f, obs.y + obs.height * 0.5f)
                pathBuffer.close()
                canvas.drawPath(pathBuffer, paint)
            }
            TRexView.ObstacleType.ROCK -> {
                paint.color = COLOR_ROCK_GREY
                if (obs.variant == 3) {
                    for (j in 0..4) {
                        val rx = obs.x + (j * obs.width / 5f)
                        val ry = obs.y + obs.height - 15f - (j * 3f % 10f)
                        val rw = 15f + (j * 7f % 10f)
                        canvas.drawRect(rx, ry, rx + rw, obs.y + obs.height, paint)
                    }
                } else {
                    pathBuffer.reset()
                    pathBuffer.moveTo(obs.x, obs.y + obs.height)
                    when (obs.variant % 4) {
                        0 -> {
                            pathBuffer.lineTo(obs.x + obs.width * 0.1f, obs.y + obs.height * 0.4f)
                            pathBuffer.lineTo(obs.x + obs.width * 0.3f, obs.y)
                            pathBuffer.lineTo(obs.x + obs.width * 0.5f, obs.y + obs.height * 0.2f)
                            pathBuffer.lineTo(obs.x + obs.width * 0.7f, obs.y + obs.height * 0.05f)
                            pathBuffer.lineTo(obs.x + obs.width * 0.9f, obs.y + obs.height * 0.5f)
                        }
                        1 -> {
                            pathBuffer.lineTo(obs.x + obs.width * 0.2f, obs.y + obs.height * 0.2f)
                            pathBuffer.lineTo(obs.x + obs.width * 0.4f, obs.y + obs.height * 0.1f)
                            pathBuffer.lineTo(obs.x + obs.width * 0.5f, obs.y)
                            pathBuffer.lineTo(obs.x + obs.width * 0.8f, obs.y + obs.height * 0.3f)
                            pathBuffer.lineTo(obs.x + obs.width * 0.9f, obs.y + obs.height * 0.1f)
                        }
                        else -> {
                            pathBuffer.lineTo(obs.x + obs.width * 0.05f, obs.y + obs.height * 0.3f)
                            pathBuffer.lineTo(obs.x + obs.width * 0.15f, obs.y + obs.height * 0.1f)
                            pathBuffer.lineTo(obs.x + obs.width * 0.4f, obs.y + obs.height * 0.4f)
                            pathBuffer.lineTo(obs.x + obs.width * 0.7f, obs.y)
                            pathBuffer.lineTo(obs.x + obs.width * 0.95f, obs.y + obs.height * 0.2f)
                        }
                    }
                    pathBuffer.lineTo(obs.x + obs.width, obs.y + obs.height)
                    pathBuffer.close()
                    canvas.drawPath(pathBuffer, paint)

                    paint.color = Color.BLACK
                    paint.alpha = 50
                    paint.strokeWidth = 2f
                    canvas.drawLine(obs.x + obs.width * 0.3f, obs.y, obs.x + obs.width * 0.4f, obs.y + obs.height * 0.6f, paint)
                    canvas.drawLine(obs.x + obs.width * 0.7f, obs.y + obs.height * 0.05f, obs.x + obs.width * 0.6f, obs.y + obs.height * 0.7f, paint)
                    paint.color = Color.WHITE
                    paint.alpha = 40
                    canvas.drawCircle(obs.x + obs.width * 0.3f, obs.y + obs.height * 0.25f, obs.width * 0.15f, paint)
                }
                paint.alpha = 255
            }
            TRexView.ObstacleType.CANYON -> {
                val lineY = canvas.height * 0.8f
                paint.color = COLOR_CANYON_BLUE
                pathBuffer.reset()
                pathBuffer.moveTo(obs.x, lineY - 2f)
                when (obs.variant % 3) {
                    0 -> {
                        pathBuffer.lineTo(obs.x + obs.width * 0.1f, lineY + 120f)
                        pathBuffer.lineTo(obs.x + obs.width * 0.9f, lineY + 120f)
                    }
                    1 -> pathBuffer.lineTo(obs.x + obs.width * 0.5f, lineY + 150f)
                    else -> {
                        pathBuffer.lineTo(obs.x + obs.width * 0.2f, lineY + 80f)
                        pathBuffer.lineTo(obs.x + obs.width * 0.4f, lineY + 140f)
                        pathBuffer.lineTo(obs.x + obs.width * 0.6f, lineY + 100f)
                        pathBuffer.lineTo(obs.x + obs.width * 0.8f, lineY + 130f)
                    }
                }
                pathBuffer.lineTo(obs.x + obs.width, lineY - 2f)
                pathBuffer.close()
                canvas.drawPath(pathBuffer, paint)

                paint.color = Color.WHITE
                paint.alpha = 100
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f
                canvas.drawLine(obs.x + 10f, lineY + 2f, obs.x + obs.width - 10f, lineY + 2f, paint)

                paint.style = Paint.Style.FILL
                paint.alpha = 255
            }
            TRexView.ObstacleType.STUMP -> {
                paint.color = COLOR_BROWN_DARK
                canvas.drawRect(obs.x, obs.y + 10f, obs.x + obs.width, obs.y + obs.height, paint)
                paint.color = COLOR_STUMP_TOP
                canvas.drawOval(obs.x, obs.y, obs.x + obs.width, obs.y + 20f, paint)
            }
            TRexView.ObstacleType.METEOR -> {
                val cx = obs.x + obs.width / 2f
                val cy = obs.y + obs.height / 2f
                val r = obs.width / 2f
                if (r > 0f) {
                    val widthKey = obs.width.toInt()
                    paint.shader = getMeteorGlowShader(widthKey, r)
                    val glowSave = canvas.save()
                    try {
                        canvas.translate(obs.x - r * 0.5f, obs.y - r * 0.5f)
                        canvas.drawCircle(r * 1.5f, r * 1.5f, r * 1.5f, paint)
                    } finally {
                        canvas.restoreToCount(glowSave)
                    }

                    paint.shader = getMeteorTailShader(widthKey, obs.width, obs.height)
                    val tailSave = canvas.save()
                    try {
                        canvas.translate(cx, cy)
                        pathBuffer.reset()
                        pathBuffer.moveTo(0f, -r)
                        pathBuffer.lineTo(obs.width * 2f, -obs.height * 2f)
                        pathBuffer.lineTo(r, 0f)
                        pathBuffer.close()
                        canvas.drawPath(pathBuffer, paint)
                    } finally {
                        canvas.restoreToCount(tailSave)
                    }

                    paint.shader = null
                    paint.color = COLOR_METEOR_BODY
                    when (obs.variant) {
                        0 -> canvas.drawCircle(cx, cy, r, paint)
                        else -> canvas.drawOval(obs.x, obs.y + r * 0.2f, obs.x + obs.width, obs.y + obs.height - r * 0.2f, paint)
                    }
                    paint.color = COLOR_YELLOW_HIGHLIGHT
                    paint.alpha = 200
                    canvas.drawCircle(cx - r * 0.3f, cy - r * 0.3f, r * 0.4f, paint)
                    paint.alpha = 255
                }
            }
            TRexView.ObstacleType.THUNDERBOLT -> {
                paint.color = COLOR_THUNDERBOLT
                pathBuffer.reset()
                pathBuffer.moveTo(obs.x + obs.width, obs.y)
                pathBuffer.lineTo(obs.x, obs.y + obs.height * 0.6f)
                pathBuffer.lineTo(obs.x + obs.width * 0.8f, obs.y + obs.height * 0.5f)
                pathBuffer.lineTo(obs.x + obs.width * 0.2f, obs.y + obs.height)
                canvas.drawPath(pathBuffer, paint)
            }
            TRexView.ObstacleType.FIRE -> {
                val cx = obs.x + obs.width / 2f
                val cy = obs.y + obs.height
                fireRandom.setSeed(obs.x.toLong())
                for (i in 0..4) {
                    val fx = cx + (i - 2) * 25f + (sin(animationFrame * 0.2 + i).toFloat() * 10f)
                    val fy = cy - 20f - fireRandom.nextInt(100)
                    paint.color = if (fireRandom.nextBoolean()) COLOR_GOLD_BRIGHT else COLOR_FIRE_RED
                    canvas.drawCircle(fx, fy, 20f + fireRandom.nextInt(20), paint)
                }
                paint.color = COLOR_FIRE_BASE
                paint.alpha = 150
                canvas.drawRect(obs.x, cy - 20f, obs.x + obs.width, cy, paint)
                paint.alpha = 255
            }
            TRexView.ObstacleType.FALLEN_TREE -> {
                paint.color = COLOR_BROWN_DARK
                canvas.drawRoundRect(obs.x, obs.y + obs.height * 0.5f, obs.x + obs.width, obs.y + obs.height, 10f, 10f, paint)
                pathBuffer.reset()
                pathBuffer.moveTo(obs.x, obs.y + obs.height * 0.5f)
                pathBuffer.lineTo(obs.x + 20f, obs.y)
                pathBuffer.lineTo(obs.x + 40f, obs.y + obs.height * 0.5f)
                pathBuffer.close()
                canvas.drawPath(pathBuffer, paint)
            }
            TRexView.ObstacleType.RAISED_EDGE -> {
                paint.color = theme.groundColor
                pathBuffer.reset()
                pathBuffer.moveTo(obs.x, obs.y + obs.height)
                pathBuffer.lineTo(obs.x + obs.width * 0.2f, obs.y)
                pathBuffer.lineTo(obs.x + obs.width * 0.8f, obs.y + 10f)
                pathBuffer.lineTo(obs.x + obs.width, obs.y + obs.height)
                pathBuffer.close()
                canvas.drawPath(pathBuffer, paint)
                paint.color = Color.BLACK
                paint.alpha = 100
                paint.strokeWidth = 2f
                canvas.drawLine(obs.x + obs.width * 0.5f, obs.y + 5f, obs.x + obs.width * 0.5f, obs.y + obs.height, paint)
                paint.alpha = 255
            }
            TRexView.ObstacleType.BIG_DINO -> {
                val dinoColor = when (obs.variant % 3) {
                    0 -> COLOR_DINO_GREEN
                    1 -> COLOR_BROWN_DARK
                    else -> COLOR_SLATE_MID
                }
                paint.color = dinoColor
                val p = obs.width / 30f
                val headSway = sin(animationFrame * 0.1 + obs.variant).toFloat() * 4f * p
                val bigDinoSave = canvas.save()
                try {
                    canvas.translate(obs.x, obs.y)
                    if (obs.variant % 2 != 0) canvas.scale(-1f, 1f, obs.width / 2f, obs.height / 2f)

                    canvas.drawRoundRect(0f, 15f * p, 25f * p, 28f * p, 6f * p, 6f * p, paint)
                    pathBuffer.reset()
                    pathBuffer.moveTo(0f, 18f * p)
                    pathBuffer.lineTo(-10f * p, 22f * p)
                    pathBuffer.lineTo(0f, 26f * p)
                    pathBuffer.close()
                    canvas.drawPath(pathBuffer, paint)

                    val headSave = canvas.save()
                    try {
                        canvas.translate(0f, headSway)
                        when (obs.variant % 3) {
                            0 -> {
                                canvas.drawRoundRect(20f * p, 0f, 32f * p, 8f * p, 4f * p, 4f * p, paint)
                                canvas.drawRect(20f * p, 6f * p, 25f * p, 18f * p, paint)
                            }
                            1 -> {
                                canvas.drawRoundRect(25f * p, 18f * p, 32f * p, 24f * p, 2f * p, 2f * p, paint)
                                canvas.drawRoundRect(0f, 15f * p, 28f * p, 30f * p, 8f * p, 8f * p, paint)
                                for (j in 0..3) {
                                    canvas.drawRect(5f * p + j * 5f * p, 10f * p, 5f * p + j * 5f * p + 3f * p, 15f * p, paint)
                                }
                            }
                            else -> {
                                canvas.drawRoundRect(18f * p, 10f * p, 30f * p, 18f * p, 3f * p, 3f * p, paint)
                                canvas.drawRoundRect(0f, 18f * p, 25f * p, 32f * p, 5f * p, 5f * p, paint)
                                pathBuffer.reset()
                                pathBuffer.moveTo(5f * p, 18f * p)
                                pathBuffer.lineTo(12f * p, 5f * p)
                                pathBuffer.lineTo(20f * p, 18f * p)
                                pathBuffer.close()
                                canvas.drawPath(pathBuffer, paint)
                            }
                        }
                        paint.color = Color.BLACK
                        val eyeX = when (obs.variant % 3) {
                            0 -> 22f * p
                            1 -> 28f * p
                            else -> 24f * p
                        }
                        val eyeY = when (obs.variant % 3) {
                            0 -> 2f * p
                            1 -> 20f * p
                            else -> 12f * p
                        }
                        canvas.drawRect(eyeX, eyeY, eyeX + 2f * p, eyeY + 2f * p, paint)
                    } finally {
                        canvas.restoreToCount(headSave)
                    }

                    paint.color = dinoColor
                    val legH = if (walkFrame == 0) 5f * p else 2f * p
                    canvas.drawRect(5f * p, 28f * p, 9f * p, 28f * p + legH, paint)
                    canvas.drawRect(16f * p, 28f * p, 20f * p, 28f * p + (7f * p - legH), paint)
                } finally {
                    canvas.restoreToCount(bigDinoSave)
                }
            }
        }
    }

    private fun drawDinoBodyPaths(canvas: Canvas, pathBuffer: Path, p: Float, bodyPaint: Paint) {
        pathBuffer.reset()
        pathBuffer.moveTo(12f * p, 0f)
        pathBuffer.lineTo(26f * p, 0f)
        pathBuffer.lineTo(26f * p, 8f * p)
        pathBuffer.lineTo(16f * p, 8f * p)
        pathBuffer.lineTo(16f * p, 18f * p)
        pathBuffer.lineTo(10f * p, 18f * p)
        pathBuffer.lineTo(10f * p, 4f * p)
        pathBuffer.close()
        canvas.drawPath(pathBuffer, bodyPaint)

        pathBuffer.reset()
        pathBuffer.moveTo(0f, 8f * p)
        pathBuffer.lineTo(16f * p, 8f * p)
        pathBuffer.lineTo(16f * p, 18f * p)
        pathBuffer.lineTo(0f, 18f * p)
        pathBuffer.close()
        canvas.drawPath(pathBuffer, bodyPaint)

        pathBuffer.reset()
        pathBuffer.moveTo(0f, 8f * p)
        pathBuffer.lineTo(-14f * p, 8f * p)
        pathBuffer.lineTo(0f, 14f * p)
        pathBuffer.close()
        canvas.drawPath(pathBuffer, bodyPaint)
    }

    fun drawDino(
        canvas: Canvas,
        x: Float,
        y: Float,
        color: Int,
        eyeColor: Int,
        p: Float,
        isGameOver: Boolean,
        causeOfDeath: TRexView.ObstacleType?,
        walkFrame: Int,
        isNightMode: Boolean,
        animationFrame: Int,
        obstacles: List<TRexView.Obstacle>,
        paint: Paint,
        pathBuffer: Path,
        member: TRexView.DinoMember
    ) {
        var bodyColor = when (member) {
            TRexView.DinoMember.NINJA -> COLOR_NINJA
            TRexView.DinoMember.ASTRONAUT -> COLOR_ASTRONAUT
            TRexView.DinoMember.MUMMY -> COLOR_MUMMY
            TRexView.DinoMember.TEENAGER -> COLOR_TEENAGER
            TRexView.DinoMember.CHEF -> Color.WHITE
            TRexView.DinoMember.ATHLETE -> COLOR_ATHLETE
            TRexView.DinoMember.DRAGON -> COLOR_DINO_GREEN
            TRexView.DinoMember.ZOMBIE -> COLOR_ZOMBIE
            TRexView.DinoMember.ROBOT -> COLOR_ROBOT
            TRexView.DinoMember.KING -> COLOR_KING
            else -> color
        }

        if (isGameOver) {
            when (causeOfDeath) {
                TRexView.ObstacleType.FIRE,
                TRexView.ObstacleType.METEOR,
                TRexView.ObstacleType.THUNDERBOLT -> bodyColor = Color.DKGRAY
                else -> {}
            }
        }

        paint.shader = null
        paint.clearShadowLayer()
        paint.color = bodyColor
        paint.alpha = 255
        paint.style = Paint.Style.FILL

        val dinoSave = canvas.save()
        try {
        var drawY = y
        var drawX = x
        if (isGameOver && causeOfDeath == TRexView.ObstacleType.CANYON) {
            val dinoCenter = x + 12f * p
            var foundCanyon: TRexView.Obstacle? = null
            for (i in 0 until obstacles.size) {
                val obs = obstacles[i]
                if (obs.type == TRexView.ObstacleType.CANYON && dinoCenter > obs.x && dinoCenter < obs.x + obs.width) {
                    foundCanyon = obs
                    break
                }
            }
            if (foundCanyon != null) {
                drawX = foundCanyon.x + (foundCanyon.width / 2f) - (12f * p)
            }
            drawY += 24f * p
            canvas.rotate(-45f, drawX + 12f * p, drawY + 10f * p)
        } else if (isGameOver) {
            val rotation = when (causeOfDeath) {
                TRexView.ObstacleType.PTEROSAUR -> -90f
                TRexView.ObstacleType.FIRE, TRexView.ObstacleType.METEOR -> 5f
                else -> 10f
            }
            canvas.rotate(rotation, drawX + 12f * p, drawY + 10f * p)
        }
        canvas.translate(drawX, drawY)

        dinoBodyPaint.set(paint)
        val isBrightSkin = bodyColor == Color.WHITE || bodyColor == COLOR_ASTRONAUT
        if (isBrightSkin) {
            dinoBodyPaint.style = Paint.Style.STROKE
            dinoBodyPaint.strokeWidth = 0.5f * p
            dinoBodyPaint.color = if (isNightMode) {
                Color.argb(
                    180,
                    (Color.red(bodyColor) + 50).coerceAtMost(255),
                    (Color.green(bodyColor) + 50).coerceAtMost(255),
                    (Color.blue(bodyColor) + 50).coerceAtMost(255)
                )
            } else {
                Color.argb(
                    180,
                    (Color.red(bodyColor) * 0.7f).toInt(),
                    (Color.green(bodyColor) * 0.7f).toInt(),
                    (Color.blue(bodyColor) * 0.7f).toInt()
                )
            }
            drawDinoBodyPaths(canvas, pathBuffer, p, dinoBodyPaint)
        }
        dinoBodyPaint.style = Paint.Style.FILL
        dinoBodyPaint.color = bodyColor
        dinoBodyPaint.alpha = 255
        drawDinoBodyPaths(canvas, pathBuffer, p, dinoBodyPaint)

        canvas.drawRect(16f * p, 10f * p, 19f * p, 12f * p, paint)
        paint.color = if (isGameOver) Color.BLACK else eyeColor
        canvas.drawRect(14f * p, 2f * p, 16f * p, 4f * p, paint)
        if (isGameOver) {
            paint.color = Color.WHITE
            paint.strokeWidth = 2f
            canvas.drawLine(14f * p, 2f * p, 16f * p, 4f * p, paint)
            canvas.drawLine(16f * p, 2f * p, 14f * p, 4f * p, paint)
        }
        paint.color = bodyColor
        val ly = 18f * p
        if (walkFrame == 0) {
            canvas.drawRect(4f * p, ly, 7f * p, ly + 5f * p, paint)
            canvas.drawRect(10f * p, ly, 13f * p, ly + 2f * p, paint)
        } else {
            canvas.drawRect(4f * p, ly, 7f * p, ly + 2f * p, paint)
            canvas.drawRect(10f * p, ly, 13f * p, ly + 5f * p, paint)
        }

        paint.style = Paint.Style.FILL
        val headX = 14f * p
        val headY = 0f

        when (member) {
            TRexView.DinoMember.NINJA -> {
                paint.color = Color.RED
                canvas.drawRect(headX - 2f * p, headY + p, headX + 12f * p, headY + 3f * p, paint)
                pathBuffer.reset()
                pathBuffer.moveTo(headX, headY + 2f * p)
                val tailSway = sin(animationFrame * 0.2).toFloat() * 4f * p
                pathBuffer.lineTo(headX - 10f * p, headY + 3f * p + tailSway)
                pathBuffer.lineTo(headX - 8f * p, headY + 6f * p + tailSway)
                pathBuffer.close()
                canvas.drawPath(pathBuffer, paint)
            }
            TRexView.DinoMember.ASTRONAUT -> {
                paint.color = COLOR_ASTRONAUT_VISOR
                canvas.drawCircle(headX + 5f * p, headY + 4f * p, 10f * p, paint)
                paint.style = Paint.Style.STROKE
                paint.color = Color.WHITE
                paint.strokeWidth = 1.5f * p
                canvas.drawCircle(headX + 5f * p, headY + 4f * p, 10f * p, paint)
                paint.style = Paint.Style.FILL
                paint.alpha = 150
                canvas.drawCircle(headX + 2f * p, headY + 2f * p, 3f * p, paint)
                paint.alpha = 255
                paint.color = COLOR_ASTRONAUT_PACK
                canvas.drawRoundRect(headX - 14f * p, headY + 6f * p, headX - 4f * p, headY + 18f * p, 3f * p, 3f * p, paint)
                paint.color = Color.RED
                canvas.drawCircle(headX - 9f * p, headY + 12f * p, p, paint)
            }
            TRexView.DinoMember.ATHLETE -> {
                paint.color = Color.WHITE
                canvas.drawRect(headX - p, headY - p, headX + 11f * p, headY + 2f * p, paint)
                val prevAlign = paint.textAlign
                paint.textAlign = Paint.Align.LEFT
                paint.textSize = 6f * p
                paint.color = Color.BLACK
                canvas.drawText("1", headX + 4f * p, headY + 12f * p, paint)
                paint.textAlign = prevAlign
                paint.color = Color.WHITE
                canvas.drawRect(8f * p, 12f * p, 10f * p, 14f * p, paint)
            }
            TRexView.DinoMember.BABY -> {
                paint.color = COLOR_BABY_PACIFIER
                canvas.drawCircle(headX + 10f * p, headY + 6f * p, 2.5f * p, paint)
                paint.color = COLOR_BABY_CAP
                canvas.drawCircle(headX + 5f * p, headY - 3f * p, 4f * p, paint)
            }
            TRexView.DinoMember.SCIENTIST -> {
                paint.color = Color.BLACK
                canvas.drawRect(headX + 2f * p, headY + 6f * p, headX + 8f * p, headY + 8f * p, paint)
                paint.color = Color.WHITE
                canvas.drawRect(headX + 4f * p, headY + 7f * p, headX + 6f * p, headY + 8f * p, paint)
                if (animationFrame % 20 < 10) {
                    paint.color = Color.CYAN
                    paint.setShadowLayer(4f, 0f, 0f, Color.CYAN)
                    canvas.drawCircle(headX + 14f * p, headY + 14f * p - (animationFrame % 10), 2f * p, paint)
                    paint.clearShadowLayer()
                }
            }
            TRexView.DinoMember.DRAGON -> {
                paint.color = COLOR_DRAGON_DARK
                pathBuffer.reset()
                pathBuffer.moveTo(headX, headY)
                pathBuffer.lineTo(headX - 5f * p, headY - 5f * p)
                pathBuffer.lineTo(headX, headY - 10f * p)
                pathBuffer.close()
                canvas.drawPath(pathBuffer, paint)
                for (i in 0..2) {
                    pathBuffer.reset()
                    pathBuffer.moveTo(i * 5f * p, 8f * p)
                    pathBuffer.lineTo(i * 5f * p + 2.5f * p, 3f * p)
                    pathBuffer.lineTo(i * 5f * p + 5f * p, 8f * p)
                    pathBuffer.close()
                    canvas.drawPath(pathBuffer, paint)
                }
                val wingSway = sin(animationFrame * 0.15).toFloat() * 12f * p
                paint.color = COLOR_DRAGON_WING
                pathBuffer.reset()
                pathBuffer.moveTo(headX - 10f * p, headY + 10f * p)
                pathBuffer.lineTo(headX - 30f * p, headY + wingSway)
                pathBuffer.lineTo(headX - 15f * p, headY + 25f * p)
                pathBuffer.close()
                canvas.drawPath(pathBuffer, paint)
            }
            TRexView.DinoMember.ROBOT -> {
                paint.color = Color.RED
                canvas.drawCircle(headX + 2f * p, headY + 3f * p, p, paint)
                paint.color = Color.BLACK
                canvas.drawRect(headX - p, headY - 4f * p, headX + p, headY, paint)
                if ((animationFrame / 15) % 2 == 0) {
                    paint.color = Color.YELLOW
                    paint.setShadowLayer(8f, 0f, 0f, Color.YELLOW)
                    canvas.drawCircle(headX, headY - 6f * p, 2.5f * p, paint)
                    paint.clearShadowLayer()
                }
                paint.color = COLOR_ROBOT_LINE
                canvas.drawRect(2f * p, 10f * p, 14f * p, 11f * p, paint)
                canvas.drawRect(2f * p, 14f * p, 14f * p, 15f * p, paint)
            }
            TRexView.DinoMember.ZOMBIE -> {
                paint.color = COLOR_ZOMBIE_SPOT
                canvas.drawCircle(headX + 3f * p, headY + 12f * p, 3f * p, paint)
                paint.color = Color.BLACK
                canvas.drawRect(headX + 8f * p, headY + 2f * p, headX + 11f * p, headY + 5f * p, paint)
                paint.color = Color.WHITE
                canvas.drawRect(-12f * p, 9f * p, -8f * p, 11f * p, paint)
            }
            TRexView.DinoMember.KING -> {
                paint.color = COLOR_GOLD_BRIGHT
                pathBuffer.reset()
                pathBuffer.moveTo(headX, headY)
                pathBuffer.lineTo(headX, headY - 8f * p)
                pathBuffer.lineTo(headX + 3f * p, headY - 5f * p)
                pathBuffer.lineTo(headX + 6f * p, headY - 12f * p)
                pathBuffer.lineTo(headX + 9f * p, headY - 5f * p)
                pathBuffer.lineTo(headX + 12f * p, headY - 8f * p)
                pathBuffer.lineTo(headX + 12f * p, headY)
                pathBuffer.close()
                canvas.drawPath(pathBuffer, paint)
                paint.color = Color.RED
                canvas.drawCircle(headX + 6f * p, headY - 6f * p, 1.5f * p, paint)
            }
            TRexView.DinoMember.CHEF -> {
                paint.color = Color.WHITE
                canvas.drawRoundRect(headX, headY - 10f * p, headX + 13f * p, headY, 3f * p, 3f * p, paint)
                paint.color = Color.LTGRAY
                canvas.drawRect(headX + 12f * p, headY + 10f * p, headX + 20f * p, headY + 13f * p, paint)
            }
            TRexView.DinoMember.MUMMY -> {
                paint.color = COLOR_MUMMY_WRAP
                paint.strokeWidth = 2f
                for (i in 0..3) {
                    canvas.drawLine(headX, headY + i * 4f * p, headX + 11f * p, headY + i * 4f * p, paint)
                }
                val looseSway = sin(animationFrame * 0.1).toFloat() * 6f * p
                paint.strokeWidth = 2f * p
                canvas.drawLine(headX - 6f * p, headY + 16f * p, headX - 18f * p, headY + 18f * p + looseSway, paint)
                paint.strokeWidth = 1f
            }
            TRexView.DinoMember.PIRATE -> {
                paint.color = Color.BLACK
                canvas.drawRect(headX - p, headY + 2f * p, headX + 3f * p, headY + 5f * p, paint)
                paint.strokeWidth = 1f * p
                canvas.drawLine(headX - 6f * p, headY + 4f * p, headX + 14f * p, headY + p, paint)
                paint.color = COLOR_GOLD_BRIGHT
                paint.style = Paint.Style.STROKE
                canvas.drawCircle(headX + 13f * p, headY + 8f * p, 2.5f * p, paint)
                paint.style = Paint.Style.FILL
            }
            TRexView.DinoMember.GRANDPA -> {
                paint.color = Color.BLACK
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.8f * p
                canvas.drawCircle(headX + 2f * p, headY + 3f * p, 3.5f * p, paint)
                canvas.drawCircle(headX + 9f * p, headY + 3f * p, 3.5f * p, paint)
                canvas.drawLine(headX + 5.5f * p, headY + 3f * p, headX + 6.5f * p, headY + 3f * p, paint)
                paint.style = Paint.Style.FILL
                paint.color = COLOR_BROWN_DARK
                canvas.drawRect(headX + 12f * p, headY + 8f * p, headX + 14f * p, headY + 22f * p, paint)
                canvas.drawRect(headX + 12f * p, headY + 8f * p, headX + 18f * p, headY + 10f * p, paint)
            }
            TRexView.DinoMember.DADDY, TRexView.DinoMember.TEENAGER -> {}
        }

        if (isGameOver && (causeOfDeath == TRexView.ObstacleType.TREE ||
                causeOfDeath == TRexView.ObstacleType.CACTUS ||
                causeOfDeath == TRexView.ObstacleType.ROCK)
        ) {
            paint.color = Color.YELLOW
            val starRot = (animationFrame * 5) % 360
            for (i in 0..2) {
                val angle = Math.toRadians((starRot + i * 120).toDouble())
                val sx = 18f * p + cos(angle).toFloat() * 15f * p
                val sy = -5f * p + sin(angle).toFloat() * 5f * p
                canvas.drawCircle(sx, sy, 2f * p, paint)
            }
        }
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        } finally {
            canvas.restoreToCount(dinoSave)
        }
    }
}
