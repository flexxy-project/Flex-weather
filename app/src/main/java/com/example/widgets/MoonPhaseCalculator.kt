package com.example.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.LruCache
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class MoonPhaseInfo(
  val ageDays: Double,
  val phaseFraction: Double,
  val illuminationPercent: Int,
  val phaseName: String,
  val shortName: String,
  val emoji: String,
  val daysToFullMoon: Int,
  val daysToNewMoon: Int,
)

object MoonPhaseCalculator {

  private const val SYNODIC_PERIOD_DAYS = 29.530588853
  private const val DAY_MS = 86_400_000.0

  private val EPOCH_UTC_MILLIS: Long by lazy {
    Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      set(2000, Calendar.JANUARY, 6, 18, 14, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  fun calculate(nowMillis: Long = System.currentTimeMillis()): MoonPhaseInfo {
    val rawDays = (nowMillis - EPOCH_UTC_MILLIS) / DAY_MS
    val ageDays = ((rawDays % SYNODIC_PERIOD_DAYS) + SYNODIC_PERIOD_DAYS) % SYNODIC_PERIOD_DAYS
    val fraction = (ageDays / SYNODIC_PERIOD_DAYS).coerceIn(0.0, 1.0)
    val illumination = (((1.0 - cos(2.0 * PI * fraction)) * 0.5) * 100.0).roundToInt().coerceIn(0, 100)

    val daysToFull =
      (((SYNODIC_PERIOD_DAYS / 2.0 - ageDays + SYNODIC_PERIOD_DAYS) % SYNODIC_PERIOD_DAYS))
        .roundToInt()
        .let { if (it == 0 && illumination < 97) 1 else it }

    val daysToNew =
      (((SYNODIC_PERIOD_DAYS - ageDays + SYNODIC_PERIOD_DAYS) % SYNODIC_PERIOD_DAYS))
        .roundToInt()
        .let { if (it == 0 && illumination > 3) 1 else it }

    val (name, shortName, emoji) =
      when {
        fraction < 0.035 || fraction >= 0.965 -> Triple("Новолуние", "Новолуние", "🌑")
        fraction < 0.215 -> Triple("Растущий серп", "Растущий серп", "🌒")
        fraction < 0.285 -> Triple("Первая четверть", "1-я четверть", "🌓")
        fraction < 0.465 -> Triple("Растущая луна", "Растущая", "🌔")
        fraction < 0.535 -> Triple("Полнолуние", "Полнолуние", "🌕")
        fraction < 0.715 -> Triple("Убывающая луна", "Убывающая", "🌖")
        fraction < 0.785 -> Triple("Последняя четверть", "3-я четверть", "🌗")
        else -> Triple("Убывающий серп", "Убыв. серп", "🌘")
      }

    return MoonPhaseInfo(
      ageDays = ageDays,
      phaseFraction = fraction,
      illuminationPercent = illumination,
      phaseName = name,
      shortName = shortName,
      emoji = emoji,
      daysToFullMoon = daysToFull,
      daysToNewMoon = daysToNew,
    )
  }

  private val moonBitmapCache =
    object : LruCache<String, Bitmap>(8) {
      override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) = Unit
    }

  /**
   * Renders a detailed anti-aliased textured lunar sphere with maria basins, impact craters,
   * and 3D spherical terminator relief matching the mockup.
   */
  fun renderMoonBitmap(phaseFraction: Double, sizePx: Int = 128): Bitmap {
    val safeSize = sizePx.coerceIn(48, 160)
    val cacheKey = "${(phaseFraction * 1000.0).roundToInt()}:$safeSize"
    moonBitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return it }

    val bitmap = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

    val cx = safeSize / 2f
    val cy = safeSize / 2f
    val radius = safeSize * 0.40f

    // Warm ivory-silver atmospheric aura behind the lunar disc
    val auraPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            cx,
            cy,
            safeSize * 0.50f,
            intArrayOf(
              Color.argb(82, 245, 224, 178),
              Color.argb(24, 188, 206, 240),
              Color.TRANSPARENT,
            ),
            floatArrayOf(0.58f, 0.84f, 1.0f),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawCircle(cx, cy, safeSize * 0.50f, auraPaint)

    val angle = phaseFraction * 2.0 * PI
    val sx = kotlin.math.sin(angle)
    val sz = -cos(angle)
    val sunDirX = if (sx >= 0) 1.0 else -1.0

    // Predefined lunar maria (dark basalt plains) and craters in normalized disc coords [-1..1]
    val maria =
      arrayOf(
        floatArrayOf(-0.26f, -0.22f, 0.34f, 0.24f),
        floatArrayOf(-0.46f, 0.06f, 0.30f, 0.22f),
        floatArrayOf(0.18f, -0.28f, 0.28f, 0.22f),
        floatArrayOf(0.28f, 0.02f, 0.24f, 0.19f),
        floatArrayOf(-0.08f, 0.28f, 0.25f, 0.16f),
      )
    val craters =
      arrayOf(
        floatArrayOf(-0.34f, 0.34f, 0.12f, 0.34f), // Tycho-like bright ray crater
        floatArrayOf(-0.18f, -0.05f, 0.10f, 0.28f),
        floatArrayOf(0.12f, 0.24f, 0.13f, 0.26f),
        floatArrayOf(-0.52f, -0.18f, 0.09f, 0.24f),
        floatArrayOf(-0.04f, -0.44f, 0.085f, 0.25f),
        floatArrayOf(0.36f, -0.18f, 0.11f, 0.22f),
        floatArrayOf(0.45f, 0.28f, 0.09f, 0.22f),
        floatArrayOf(-0.42f, 0.52f, 0.075f, 0.22f),
        floatArrayOf(-0.22f, 0.54f, 0.065f, 0.20f),
        floatArrayOf(0.05f, -0.18f, 0.06f, 0.20f),
        floatArrayOf(-0.62f, 0.16f, 0.07f, 0.22f),
        floatArrayOf(0.22f, 0.48f, 0.08f, 0.20f),
        floatArrayOf(-0.14f, 0.16f, 0.055f, 0.19f),
        floatArrayOf(0.56f, -0.04f, 0.065f, 0.18f),
        floatArrayOf(-0.36f, -0.48f, 0.07f, 0.20f),
        floatArrayOf(0.30f, -0.46f, 0.06f, 0.18f),
      )

    val pixels = IntArray(safeSize * safeSize)
    for (py in 0 until safeSize) {
      val dy = (py - cy) / radius
      val dy2 = dy * dy
      if (dy2 > 1.02f) continue
      for (px in 0 until safeSize) {
        val dx = (px - cx) / radius
        val d2 = dx * dx + dy2
        if (d2 > 1.0f) continue

        val nz = sqrt((1.0f - d2).coerceAtLeast(0f).toDouble())

        // Lunar maria darkening
        var mariaShade = 0.0
        for (m in maria) {
          val mx = (dx - m[0]) / m[2]
          val my = (dy - m[1]) / m[2]
          val md = mx * mx + my * my
          if (md < 1.0) {
            mariaShade += (1.0 - md) * m[3]
          }
        }

        // Fine procedural regolith & mountain ridge grain
        val grain =
          0.055 * kotlin.math.sin(dx * 17.3 + dy * 11.7) * cos(dx * 13.1 - dy * 19.4) +
            0.035 * kotlin.math.sin(dx * 34.0 - dy * 29.0)

        // Crater rim highlights and concave bowl shading along sun direction
        var craterRelief = 0.0
        for (c in craters) {
          val cdx = dx - c[0]
          val cdy = dy - c[1]
          val cr = c[2]
          val cDist2 = cdx * cdx + cdy * cdy
          if (cDist2 < cr * cr * 1.44f) {
            val distNorm = sqrt(cDist2.toDouble()) / cr
            val rimFactor =
              if (distNorm in 0.72..1.18) {
                val t = 1.0 - kotlin.math.abs(distNorm - 0.94) / 0.24
                t.coerceIn(0.0, 1.0)
              } else 0.0
            val bowlSlope = (cdx / cr) * sunDirX
            craterRelief += c[3] * (rimFactor * 0.85 + (if (distNorm < 0.88) bowlSlope * 0.55 else 0.0))
          }
        }

        val dot = (dx * sx + nz * sz).coerceIn(-1.0, 1.0)
        // Realistic lunar terminator with subtle surface relief perturbation
        val perturbedDot = dot + craterRelief * 0.16 + grain * 0.25
        val lit = ((perturbedDot + 0.06) / 0.22).coerceIn(0.0, 1.0)
        val limb = 0.78 + 0.22 * nz

        val albedo = (0.94 - mariaShade.coerceIn(0.0, 0.36) + grain + craterRelief * 0.38).coerceIn(0.45, 1.25)
        val dayShade = (0.18 + 0.82 * lit) * limb * albedo

        val dist = sqrt(d2.toDouble())
        val edgeAlpha = if (dist > 0.94) ((1.0 - dist) / 0.06).coerceIn(0.0, 1.0) else 1.0

        // Warm ivory-gold highlights on sunlit side, deep smoky slate craters on night side
        val litR = (242 * dayShade).roundToInt().coerceIn(32, 255)
        val litG = (228 * dayShade).roundToInt().coerceIn(36, 250)
        val litB = (196 * dayShade).roundToInt().coerceIn(44, 232)

        val nightAlbedo = (0.78 - mariaShade.coerceIn(0.0, 0.28) + grain * 0.7 + craterRelief * 0.22).coerceIn(0.4, 1.1)
        val darkR = (42 * nightAlbedo).roundToInt().coerceIn(18, 72)
        val darkG = (48 * nightAlbedo).roundToInt().coerceIn(22, 82)
        val darkB = (62 * nightAlbedo).roundToInt().coerceIn(30, 102)

        val darkMix = 1.0 - lit
        val finalR = (litR * lit + darkR * darkMix).roundToInt().coerceIn(0, 255)
        val finalG = (litG * lit + darkG * darkMix).roundToInt().coerceIn(0, 255)
        val finalB = (litB * lit + darkB * darkMix).roundToInt().coerceIn(0, 255)
        val alpha = ((205 + 50 * lit) * edgeAlpha).roundToInt().coerceIn(0, 255)

        pixels[py * safeSize + px] = Color.argb(alpha, finalR, finalG, finalB)
      }
    }
    bitmap.setPixels(pixels, 0, safeSize, 0, 0, safeSize, safeSize)

    val rimPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (safeSize / 68f).coerceAtLeast(1f)
        color = Color.argb(105, 248, 236, 210)
      }
    canvas.drawCircle(cx, cy, radius, rimPaint)
    moonBitmapCache.put(cacheKey, bitmap)

    return bitmap
  }
}
