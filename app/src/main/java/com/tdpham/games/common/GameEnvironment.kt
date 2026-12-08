package com.tdpham.games.common

import android.graphics.*
import java.util.*

object GameEnvironment {
    private val random = Random()

    private const val COLOR_SOLID_NIGHT = 0xFF0A0A0A.toInt()
    private const val COLOR_GRADIENT_NIGHT_TOP = 0xFF1A237E.toInt()
    private const val COLOR_GRADIENT_DAY_TOP = 0xFF0D47A1.toInt()
    private const val COLOR_GRADIENT_DAY_BOTTOM = 0xFF001030.toInt()
    private const val COLOR_FIELD_1 = 0xFF1B5E20.toInt()
    private const val COLOR_FIELD_2 = 0xFF144E18.toInt()
    private const val COLOR_CHECKER_1 = 0xFF121212.toInt()
    private const val COLOR_CHECKER_2 = 0xFF0A0A0A.toInt()
    private const val COLOR_GRID_BG = 0xFF101820.toInt()
    private const val COLOR_GRID_LINE = 0xFF1A2A3A.toInt()
    private const val COLOR_WOOD_BG = 0xFF3E2723.toInt()
    private const val COLOR_WOOD_GRAIN = 0xFF21130D.toInt()
    private const val COLOR_FELT_BG = 0xFF0D3B11.toInt()
    private const val COLOR_FELT_ARC = 0xFF08260B.toInt()
    private const val COLOR_STRIPES_BG = 0xFF1A1A1B.toInt()
    private const val COLOR_DOTS_BG = 0xFF0A0A0A.toInt()
    private const val COLOR_DOTS_FG = 0xFF1A237E.toInt()
    private const val COLOR_DIAMONDS_BG = 0xFF121212.toInt()
    private const val COLOR_DIAMONDS_FG = 0xFF0A0A0A.toInt()
    private const val COLOR_RAIN = 0x80FFFFFF.toInt()
    private const val COLOR_STORM = 0xAAFFFFFF.toInt()
    private const val COLOR_SAND = 0xFFFFE082.toInt()
    private const val COLOR_SAND_TINT = 0x50795548 // argb(80, 121, 85, 72)
    private const val COLOR_FOG = 0x78C8C8C8 // argb(120, 200, 200, 200)

    private const val STAR_COUNT = 151
    private val starXNorm = FloatArray(STAR_COUNT)
    private val starYNorm = FloatArray(STAR_COUNT)
    private val starRadius = FloatArray(STAR_COUNT)
    private val starAlpha = IntArray(STAR_COUNT)

    init {
        val r = Random(42)
        for (i in 0 until STAR_COUNT) {
            starXNorm[i] = r.nextFloat()
            starYNorm[i] = r.nextFloat()
            starRadius[i] = r.nextFloat() * 2.5f
            starAlpha[i] = r.nextInt(180) + 75
        }
    }

    enum class BackgroundType { GRID, CHECKERBOARD, GRADIENT, STRIPES, WOOD, FELT, SOLID, DOTS, DIAMONDS, STARRY, NONE }
    enum class WeatherType { NONE, RAIN, SNOW, STORM, SANDSTORM, FOG }
    enum class SceneType { FIELD, CITY, DESERT, SPACE, NONE }

    data class Particle(var x: Float, var y: Float, var speed: Float, var vx: Float = 0f, var size: Float = 4f, var color: Int = Color.WHITE)

    private val gradientPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val diamondPath = Path()
    private var lastGradientHeight = -1f
    private var lastIsNight = false

    private fun ensureGradientShader(height: Float, isNight: Boolean) {
        if (height != lastGradientHeight || isNight != lastIsNight || gradientPaint.shader == null) {
            val topColor = if (isNight) COLOR_GRADIENT_NIGHT_TOP else COLOR_GRADIENT_DAY_TOP
            val bottomColor = if (isNight) Color.BLACK else COLOR_GRADIENT_DAY_BOTTOM
            gradientPaint.shader = LinearGradient(0f, 0f, 0f, height, topColor, bottomColor, Shader.TileMode.CLAMP)
            lastGradientHeight = height
            lastIsNight = isNight
        }
    }

    fun draw(
        canvas: Canvas,
        bgType: BackgroundType,
        scene: SceneType = SceneType.NONE,
        weather: WeatherType = WeatherType.NONE,
        isNight: Boolean = false,
        paint: Paint,
        particles: MutableList<Particle>? = null
    ) {
        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()
        if (width <= 0f || height <= 0f) return
        val nightDim = if (isNight) 0.4f else 1.0f

        // 1. Base Background
        when (bgType) {
            BackgroundType.SOLID -> {
                canvas.drawColor(if (isNight) COLOR_SOLID_NIGHT else Color.BLACK)
            }
            BackgroundType.GRADIENT -> {
                ensureGradientShader(height, isNight)
                canvas.drawRect(0f, 0f, width, height, gradientPaint)
            }
            BackgroundType.CHECKERBOARD -> {
                val c1 = dimColor(if (scene == SceneType.FIELD) COLOR_FIELD_1 else COLOR_CHECKER_1, nightDim)
                val c2 = dimColor(if (scene == SceneType.FIELD) COLOR_FIELD_2 else COLOR_CHECKER_2, nightDim)
                canvas.drawColor(c1)
                paint.style = Paint.Style.FILL
                paint.color = c2
                val size = 120f
                val maxX = (width / size).toInt()
                val maxY = (height / size).toInt()
                for (x in 0..maxX) {
                    for (y in 0..maxY) {
                        if ((x + y) % 2 == 0) {
                            canvas.drawRect(x * size, y * size, (x + 1) * size, (y + 1) * size, paint)
                        }
                    }
                }
            }
            BackgroundType.GRID -> {
                canvas.drawColor(dimColor(COLOR_GRID_BG, nightDim))
                paint.color = dimColor(COLOR_GRID_LINE, nightDim)
                paint.strokeWidth = 2f
                val spacing = 100f
                for (i in 0..(width / spacing).toInt()) canvas.drawLine(i * spacing, 0f, i * spacing, height, paint)
                for (i in 0..(height / spacing).toInt()) canvas.drawLine(0f, i * spacing, width, i * spacing, paint)
            }
            BackgroundType.WOOD -> {
                canvas.drawColor(dimColor(COLOR_WOOD_BG, nightDim))
                paint.color = dimColor(COLOR_WOOD_GRAIN, nightDim)
                paint.strokeWidth = 4f
                for (i in 0..(height / 60).toInt()) canvas.drawLine(0f, i * 60f, width, i * 60f, paint)
            }
            BackgroundType.FELT -> {
                canvas.drawColor(dimColor(COLOR_FELT_BG, nightDim))
                paint.color = dimColor(COLOR_FELT_ARC, nightDim)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 8f
                val halfH = height / 2f
                for (i in 0..width.toInt() step 300) canvas.drawCircle(i.toFloat(), halfH, 1500f, paint)
                paint.style = Paint.Style.FILL
            }
            BackgroundType.STRIPES -> {
                canvas.drawColor(dimColor(COLOR_STRIPES_BG, nightDim))
                paint.style = Paint.Style.FILL
                paint.color = Color.BLACK
                val sw = 80f
                val maxI = (width / (sw * 2)).toInt()
                for (i in 0..maxI) {
                    val left = i * sw * 2
                    canvas.drawRect(left, 0f, left + sw, height, paint)
                }
            }
            BackgroundType.DOTS -> {
                canvas.drawColor(dimColor(COLOR_DOTS_BG, nightDim))
                paint.style = Paint.Style.FILL
                paint.color = dimColor(COLOR_DOTS_FG, nightDim)
                val r = 3f
                val step = 80f
                val maxX = (width / step).toInt()
                val maxY = (height / step).toInt()
                for (x in 0..maxX) {
                    for (y in 0..maxY) {
                        canvas.drawCircle(x * step, y * step, r, paint)
                    }
                }
            }
            BackgroundType.DIAMONDS -> {
                canvas.drawColor(dimColor(COLOR_DIAMONDS_BG, nightDim))
                paint.style = Paint.Style.FILL
                paint.color = dimColor(COLOR_DIAMONDS_FG, nightDim)
                val size = 120f
                val halfSize = size * 0.5f
                val maxX = (width / size).toInt() + 1
                val maxY = (height / size).toInt() + 1
                for (x in 0..maxX) {
                    val cx = x * size
                    val yOffset = if (x % 2 == 1) halfSize else 0f
                    for (y in 0..maxY) {
                        val cy = y * size + yOffset
                        diamondPath.reset()
                        diamondPath.moveTo(cx, cy - halfSize)
                        diamondPath.lineTo(cx + halfSize, cy)
                        diamondPath.lineTo(cx, cy + halfSize)
                        diamondPath.lineTo(cx - halfSize, cy)
                        diamondPath.close()
                        canvas.drawPath(diamondPath, paint)
                    }
                }
            }
            BackgroundType.STARRY -> {
                canvas.drawColor(Color.BLACK)
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                for (i in 0 until STAR_COUNT) {
                    paint.alpha = starAlpha[i]
                    canvas.drawCircle(starXNorm[i] * width, starYNorm[i] * height, starRadius[i], paint)
                }
                paint.alpha = 255
            }
            BackgroundType.NONE -> {}
        }

        // 2. Weather
        if (weather != WeatherType.NONE && particles != null) {
            when (weather) {
                WeatherType.RAIN -> {
                    paint.color = COLOR_RAIN
                    paint.strokeWidth = 2f
                    for (i in 0 until particles.size) {
                        val p = particles[i]
                        canvas.drawLine(p.x, p.y, p.x - 2f, p.y + 15f, paint)
                        p.y += p.speed
                        p.x -= 2f
                        resetParticle(p, width, height)
                    }
                }
                WeatherType.SNOW -> {
                    paint.style = Paint.Style.FILL
                    paint.color = Color.WHITE
                    for (i in 0 until particles.size) {
                        val p = particles[i]
                        canvas.drawCircle(p.x, p.y, p.size, paint)
                        p.y += p.speed * 0.5f
                        p.x += p.vx
                        resetParticle(p, width, height)
                    }
                }
                WeatherType.STORM -> {
                    paint.color = COLOR_STORM
                    paint.strokeWidth = 2.5f
                    // Removed lightning flash to prevent visual discomfort
                    for (i in 0 until particles.size) {
                        val p = particles[i]
                        canvas.drawLine(p.x, p.y, p.x - 5f, p.y + 25f, paint)
                        p.y += p.speed * 1.5f
                        p.x -= 5f
                        resetParticle(p, width, height)
                    }
                }
                WeatherType.SANDSTORM -> {
                    paint.style = Paint.Style.FILL
                    paint.color = dimColor(COLOR_SAND, 0.6f)
                    canvas.drawColor(COLOR_SAND_TINT)
                    for (i in 0 until particles.size) {
                        val p = particles[i]
                        canvas.drawRect(p.x, p.y, p.x + 8f, p.y + 2f, paint)
                        p.x -= p.speed * 2f
                        p.y += p.vx
                        if (p.x < 0f) {
                            p.x = width
                            p.y = random.nextFloat() * height
                        }
                    }
                }
                WeatherType.FOG -> {
                    paint.style = Paint.Style.FILL
                    paint.color = COLOR_FOG
                    canvas.drawRect(0f, 0f, width, height, paint)
                }
                else -> {}
            }
        }
    }

    private fun resetParticle(p: Particle, w: Float, h: Float) {
        if (p.y > h) {
            p.y = -20f
            p.x = random.nextFloat() * w
        } else if (p.x < -20f) {
            p.x = w + 20f
        } else if (p.x > w + 20f) {
            p.x = -20f
        }
    }

    fun dimColor(color: Int, factor: Float): Int {
        val a = Color.alpha(color)
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    fun getRandomType(): BackgroundType = BackgroundType.entries.random()
    fun getRandomWeather(): WeatherType = WeatherType.entries.random()
}
