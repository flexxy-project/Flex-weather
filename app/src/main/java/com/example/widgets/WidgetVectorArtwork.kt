package com.example.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import com.example.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class WeatherIconCategory {
  CLEAR_DAY,
  CLEAR_NIGHT,
  PARTLY_CLOUDY_DAY,
  PARTLY_CLOUDY_NIGHT,
  CLOUDY,
  FOG,
  RAIN,
  SNOW,
  STORM,
}

enum class MiniGlyphType {
  WIND,
  DROPLET,
  SUNRISE,
  SUNSET,
  REFRESH,
  STATUS_RING,
}

fun resolveWeatherIconCategory(weatherCode: Int?, isDay: Boolean): WeatherIconCategory {
  val code = weatherCode ?: 2
  return when {
    code >= 95 -> WeatherIconCategory.STORM
    (code in 71..77) || code == 85 || code == 86 -> WeatherIconCategory.SNOW
    (code in 51..67) || (code in 80..82) -> WeatherIconCategory.RAIN
    code in 45..49 -> WeatherIconCategory.FOG
    code == 3 -> WeatherIconCategory.CLOUDY
    code == 1 || code == 2 ->
      if (isDay) WeatherIconCategory.PARTLY_CLOUDY_DAY else WeatherIconCategory.PARTLY_CLOUDY_NIGHT
    else ->
      if (isDay) WeatherIconCategory.CLEAR_DAY else WeatherIconCategory.CLEAR_NIGHT
  }
}

object WidgetVectorArtwork {

  private val bitmapCache =
    object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
      override fun sizeOf(key: String, value: Bitmap): Int =
        value.allocationByteCount.coerceAtLeast(1)
    }

  @Volatile private var cachedRubikTypeface: Typeface? = null

  private inline fun getOrRenderBitmap(key: String, render: () -> Bitmap): Bitmap {
    bitmapCache.get(key)?.let { cached ->
      if (!cached.isRecycled) return cached
    }
    val bmp = render()
    bitmapCache.put(key, bmp)
    return bmp
  }

  private fun getRubikDisplayTypeface(context: Context): Typeface {
    cachedRubikTypeface?.let { return it }
    val loaded =
      runCatching { ResourcesCompat.getFont(context, R.font.rubik_800) }.getOrNull()
        ?: runCatching { ResourcesCompat.getFont(context, R.font.rubik_700) }.getOrNull()
        ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    cachedRubikTypeface = loaded
    return loaded
  }

  private fun withAlpha(rgbColor: Int, alpha: Int): Int =
    Color.argb(alpha.coerceIn(0, 255), Color.red(rgbColor), Color.green(rgbColor), Color.blue(rgbColor))

  private fun mixColor(a: Int, b: Int, fraction: Float): Int {
    val f = fraction.coerceIn(0f, 1f)
    val r = (Color.red(a) * (1f - f) + Color.red(b) * f).roundToInt().coerceIn(0, 255)
    val g = (Color.green(a) * (1f - f) + Color.green(b) * f).roundToInt().coerceIn(0, 255)
    val bl = (Color.blue(a) * (1f - f) + Color.blue(b) * f).roundToInt().coerceIn(0, 255)
    val al = (Color.alpha(a) * (1f - f) + Color.alpha(b) * f).roundToInt().coerceIn(0, 255)
    return Color.argb(al, r, g, bl)
  }

  /**
   * Renders a volumetric, 3D convex smoky-glass widget backdrop with multi-layered edge refractions,
   * specular bevels, ambient elevation shadows, saturation control, and 1:1 faceted alpine mountains
   * for TEMP_WEATHER matching the mockup.
   */
  fun renderTintedGlassBackdropBitmap(
    tint: WidgetGlassTint,
    glassStyle: WidgetGlassStyle,
    kind: WidgetKind,
    widthPx: Int = 256,
    heightPx: Int = 256,
    vividTint: Boolean = false,
  ): Bitmap {
    val w = widthPx.coerceIn(72, 280)
    val h = heightPx.coerceIn(72, 280)
    val isAlpine = kind == WidgetKind.TEMP_WEATHER
    val key = "bd:${tint.id}:${glassStyle.key}:$isAlpine:$w:$h:$vividTint"
    return getOrRenderBitmap(key) {
      val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

    val topAlpha: Int
    val bottomAlpha: Int
    val rimAlpha: Int
    val glowAlpha: Int
    when (glassStyle) {
      WidgetGlassStyle.ULTRA_LIGHT -> {
        topAlpha = if (vividTint) 128 else 96
        bottomAlpha = if (vividTint) 92 else 64
        rimAlpha = 165
        glowAlpha = if (vividTint) 105 else 64
      }
      WidgetGlassStyle.SMOKY -> {
        topAlpha = if (vividTint) 196 else 172
        bottomAlpha = if (vividTint) 164 else 134
        rimAlpha = 195
        glowAlpha = if (vividTint) 138 else 92
      }
      WidgetGlassStyle.FROSTED -> {
        topAlpha = if (vividTint) 232 else 218
        bottomAlpha = if (vividTint) 208 else 188
        rimAlpha = 215
        glowAlpha = if (vividTint) 156 else 108
      }
    }

    val inset = (w * 0.012f).coerceIn(2.0f, 3.5f)
    val rect = RectF(inset, inset, w - inset, h - inset)
    val radius = (minOf(rect.width(), rect.height()) * 0.145f).coerceIn(12f, 36f)
    val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }

    canvas.save()
    canvas.clipPath(clipPath)

    // 1. Tinted smoky/translucent glass base gradient (controlled by vividTint saturation toggle)
    val topMix = if (vividTint) 0.58f else 0.24f
    val bottomMix = if (vividTint) 0.42f else 0.14f
    val richTop = mixColor(tint.tintTopArgb, tint.swatchArgb, topMix)
    val richBottom = mixColor(tint.tintBottomArgb, tint.swatchArgb, bottomMix)
    val basePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            rect.left,
            rect.top,
            rect.right * 0.92f,
            rect.bottom,
            withAlpha(richTop, topAlpha),
            withAlpha(richBottom, bottomAlpha),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawRect(rect, basePaint)

    // 2. Color mist blooms giving depth & atmospheric tint inside the glass
    val bloom1 =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            w * 0.22f,
            h * 0.18f,
            w * 0.78f,
            intArrayOf(
              withAlpha(tint.swatchArgb, glowAlpha),
              withAlpha(tint.accentArgb, (glowAlpha * 0.48f).roundToInt()),
              Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawRect(rect, bloom1)

    val bloom2 =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            w * 0.84f,
            h * 0.30f,
            w * 0.62f,
            intArrayOf(
              withAlpha(tint.accentArgb, (glowAlpha * 0.78f).roundToInt()),
              Color.TRANSPARENT,
            ),
            null,
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawRect(rect, bloom2)

    // 3. Detailed 1:1 faceted alpine mountains & drifting clouds for TEMP_WEATHER
    if (kind == WidgetKind.TEMP_WEATHER) {
      drawDetailedAlpineMountains(canvas, rect, w.toFloat(), h.toFloat(), tint, bottomAlpha, vividTint)
    }

    // 4. Clean subtle top-edge inner sheen (no bulging dome or heavy dark bevels)
    val innerGlowW = (w * 0.008f).coerceIn(1.2f, 2.2f)
    val innerOutlinePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = innerGlowW
        shader =
          LinearGradient(
            rect.left,
            rect.top,
            rect.right,
            rect.bottom,
            intArrayOf(
              withAlpha(mixColor(Color.WHITE, tint.rimArgb, 0.25f), (rimAlpha * 0.36f).roundToInt()),
              Color.TRANSPARENT,
              withAlpha(tint.accentArgb, (rimAlpha * 0.28f).roundToInt()),
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP,
          )
      }
    val innerInset = inset + innerGlowW * 0.85f
    canvas.drawRoundRect(
      RectF(innerInset, innerInset, w - innerInset, h - innerInset),
      (radius - innerGlowW).coerceAtLeast(8f),
      (radius - innerGlowW).coerceAtLeast(8f),
      innerOutlinePaint,
    )

    canvas.restore()

    // 5. Crisp, sleek luminous glass outline
    val outlineColorTop = mixColor(Color.WHITE, tint.rimArgb, if (vividTint) 0.55f else 0.38f)
    val outlineColorMid = tint.rimArgb
    val outlineColorBot = if (vividTint) tint.swatchArgb else tint.accentArgb
    val borderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (w * 0.0082f).coerceIn(1.5f, 2.4f)
        shader =
          LinearGradient(
            rect.left,
            rect.top,
            rect.right,
            rect.bottom,
            intArrayOf(
              withAlpha(outlineColorTop, (rimAlpha * 1.05f).roundToInt().coerceAtMost(240)),
              withAlpha(outlineColorMid, (rimAlpha * 0.58f).roundToInt()),
              withAlpha(outlineColorBot, (rimAlpha * 0.82f).roundToInt()),
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
          )
      }
      canvas.drawRoundRect(rect, radius, radius, borderPaint)

      bitmap
    }
  }

  /**
   * Renders hero temperature text using the app's condensed Rubik ExtraBold display font (`R.font.rubik_800`)
   * so Glance widgets match the main WeatherScreen typography 1:1.
   */
  fun renderHeroTempBitmap(
    context: Context,
    tempText: String,
    tint: WidgetGlassTint,
    widthPx: Int = 220,
    heightPx: Int = 92,
    textSizePx: Float = 72f,
  ): Bitmap {
    val w = widthPx.coerceIn(60, 320)
    val h = heightPx.coerceIn(32, 160)
    val key = "ht:$tempText:${tint.id}:$w:$h:${textSizePx.roundToInt()}"
    return getOrRenderBitmap(key) {
      val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

      val rubik = getRubikDisplayTypeface(context)

      val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          typeface = rubik
          textSize = textSizePx
          textScaleX = 0.86f
          letterSpacing = -0.04f
          textAlign = Paint.Align.CENTER
          color = Color.argb(248, 246, 250, 255)
          setShadowLayer(4.5f, 0f, 2.5f, withAlpha(mixColor(tint.tintBottomArgb, Color.rgb(4, 9, 18), 0.72f), 115))
        }

      // Auto-fit horizontally if temperature string is unusually wide (e.g. "-28°")
      val availableW = w * 0.92f
      val measured = paint.measureText(tempText)
      if (measured > availableW && measured > 0f) {
        paint.textSize = textSizePx * (availableW / measured)
      }

      val fm = paint.fontMetrics
      val baseline = h * 0.52f - (fm.ascent + fm.descent) * 0.5f
      canvas.drawText(tempText, w * 0.5f, baseline, paint)
      bitmap
    }
  }

  /**
   * Renders multi-layered, 3D faceted alpine mountains with sunlit snow ridges, shadowed rock gullies,
   * distant hazy crests, valley mist, and drifting clouds matching the mockup 1:1.
   */
  private fun drawDetailedAlpineMountains(
    canvas: Canvas,
    rect: RectF,
    w: Float,
    h: Float,
    tint: WidgetGlassTint,
    bottomAlpha: Int,
    vividTint: Boolean,
  ) {
    // Upper sky cloud wisps matching mockup
    val cloudMistLeft =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            w * 0.14f,
            h * 0.14f,
            w * 0.36f,
            intArrayOf(withAlpha(tint.rimArgb, 38), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawCircle(w * 0.14f, h * 0.14f, w * 0.36f, cloudMistLeft)

    val cloudMistRight =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            w * 0.78f,
            h * 0.24f,
            w * 0.34f,
            intArrayOf(withAlpha(tint.rimArgb, 54), withAlpha(tint.accentArgb, 22), Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawCircle(w * 0.78f, h * 0.24f, w * 0.34f, cloudMistRight)

    val snowLit = mixColor(Color.rgb(240, 246, 255), tint.rimArgb, if (vividTint) 0.42f else 0.25f)
    val rockMid = mixColor(tint.tintTopArgb, tint.swatchArgb, if (vividTint) 0.45f else 0.20f)
    val rockShadow = mixColor(tint.tintBottomArgb, Color.rgb(10, 15, 24), 0.58f)
    val farHaze = mixColor(tint.rimArgb, tint.tintTopArgb, 0.55f)

    fun drawFacet(vararg pts: Float, colorTop: Int, colorBottom: Int, topY: Float, botY: Float) {
      val path = Path().apply {
        moveTo(pts[0], pts[1])
        var i = 2
        while (i < pts.size) {
          lineTo(pts[i], pts[i + 1])
          i += 2
        }
        close()
      }
      val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(0f, topY, 0f, botY, colorTop, colorBottom, Shader.TileMode.CLAMP)
      }
      canvas.drawPath(path, p)
    }

    // Layer 1: Distant hazy alpine range behind the hero massif
    drawFacet(
      0f, h * 0.74f,
      w * 0.14f, h * 0.59f,
      w * 0.29f, h * 0.65f,
      w * 0.39f, h * 0.57f,
      w * 0.64f, h * 0.67f,
      w * 0.76f, h * 0.55f,
      w, h * 0.66f,
      w, h * 0.90f,
      0f, h * 0.90f,
      colorTop = withAlpha(farHaze, 92),
      colorBottom = withAlpha(rockShadow, 36),
      topY = h * 0.55f,
      botY = h * 0.86f,
    )

    // Layer 2A: Left shoulder mountain (peak at x=0.22w, y=0.53h)
    // Left sunlit snow slope
    drawFacet(
      0f, h * 0.72f,
      w * 0.11f, h * 0.61f,
      w * 0.16f, h * 0.625f,
      w * 0.22f, h * 0.53f,
      w * 0.23f, h * 0.66f,
      w * 0.14f, h * 0.78f,
      0f, h * 0.84f,
      colorTop = withAlpha(snowLit, 152),
      colorBottom = withAlpha(rockMid, 128),
      topY = h * 0.53f,
      botY = h * 0.84f,
    )
    // Right shadowed crag of left shoulder peak
    drawFacet(
      w * 0.22f, h * 0.53f,
      w * 0.29f, h * 0.60f,
      w * 0.37f, h * 0.66f,
      w * 0.27f, h * 0.78f,
      w * 0.14f, h * 0.78f,
      w * 0.23f, h * 0.66f,
      colorTop = withAlpha(rockShadow, 195),
      colorBottom = withAlpha(rockShadow, 130),
      topY = h * 0.53f,
      botY = h * 0.78f,
    )

    // Layer 2B: Hero central alpine Matterhorn peak (summit at x=0.50w, y=0.485h — cleanly framed below centered temperature)
    // Sunlit snowy left-north-west face + jagged sub-crest
    drawFacet(
      w * 0.24f, h * 0.74f,
      w * 0.36f, h * 0.61f,
      w * 0.42f, h * 0.59f,
      w * 0.455f, h * 0.535f,
      w * 0.50f, h * 0.485f,
      w * 0.495f, h * 0.585f,
      w * 0.45f, h * 0.67f,
      w * 0.38f, h * 0.78f,
      colorTop = withAlpha(snowLit, 205),
      colorBottom = withAlpha(rockMid, 148),
      topY = h * 0.485f,
      botY = h * 0.78f,
    )
    // Bright secondary sunlit rib descending left-center
    drawFacet(
      w * 0.39f, h * 0.64f,
      w * 0.455f, h * 0.56f,
      w * 0.495f, h * 0.585f,
      w * 0.45f, h * 0.68f,
      w * 0.36f, h * 0.76f,
      colorTop = withAlpha(snowLit, 145),
      colorBottom = withAlpha(rockShadow, 120),
      topY = h * 0.56f,
      botY = h * 0.76f,
    )
    // Deep shadowed east face of hero central peak
    drawFacet(
      w * 0.50f, h * 0.485f,
      w * 0.555f, h * 0.55f,
      w * 0.61f, h * 0.58f,
      w * 0.68f, h * 0.67f,
      w * 0.72f, h * 0.79f,
      w * 0.38f, h * 0.79f,
      w * 0.45f, h * 0.67f,
      w * 0.495f, h * 0.585f,
      colorTop = withAlpha(rockShadow, 218),
      colorBottom = withAlpha(rockShadow, 140),
      topY = h * 0.485f,
      botY = h * 0.79f,
    )
    // Subtle reflected rim highlight on right spur of hero peak
    drawFacet(
      w * 0.555f, h * 0.55f,
      w * 0.61f, h * 0.58f,
      w * 0.64f, h * 0.65f,
      w * 0.565f, h * 0.67f,
      colorTop = withAlpha(farHaze, 108),
      colorBottom = withAlpha(rockShadow, 65),
      topY = h * 0.55f,
      botY = h * 0.67f,
    )

    // Layer 2C: Right craggy ridge (peak at x=0.80w, y=0.535h)
    drawFacet(
      w * 0.63f, h * 0.73f,
      w * 0.72f, h * 0.60f,
      w * 0.80f, h * 0.535f,
      w * 0.81f, h * 0.635f,
      w * 0.75f, h * 0.77f,
      colorTop = withAlpha(snowLit, 168),
      colorBottom = withAlpha(rockMid, 128),
      topY = h * 0.535f,
      botY = h * 0.77f,
    )
    drawFacet(
      w * 0.80f, h * 0.535f,
      w * 0.89f, h * 0.60f,
      w, h * 0.69f,
      w, h * 0.82f,
      w * 0.75f, h * 0.78f,
      w * 0.81f, h * 0.635f,
      colorTop = withAlpha(rockShadow, 208),
      colorBottom = withAlpha(rockShadow, 125),
      topY = h * 0.535f,
      botY = h * 0.82f,
    )

    // Layer 3: Foreground rocky foothills + crisp snow ridge highlights
    drawFacet(
      0f, h * 0.75f,
      w * 0.14f, h * 0.69f,
      w * 0.25f, h * 0.74f,
      w * 0.19f, h * 0.84f,
      0f, h * 0.86f,
      colorTop = withAlpha(rockShadow, 185),
      colorBottom = withAlpha(rockShadow, 70),
      topY = h * 0.69f,
      botY = h * 0.86f,
    )
    drawFacet(
      w * 0.57f, h * 0.77f,
      w * 0.71f, h * 0.685f,
      w * 0.85f, h * 0.72f,
      w, h * 0.77f,
      w, h * 0.88f,
      w * 0.57f, h * 0.88f,
      colorTop = withAlpha(rockShadow, 190),
      colorBottom = withAlpha(rockShadow, 55),
      topY = h * 0.685f,
      botY = h * 0.88f,
    )

    // Delicate snow-lit crest hairlines along sunlit ridge edges
    val crestPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (w * 0.0055f).coerceAtLeast(1.0f)
        strokeCap = Paint.Cap.ROUND
        color = withAlpha(snowLit, 175)
      }
    val crests =
      Path().apply {
        moveTo(w * 0.11f, h * 0.61f)
        lineTo(w * 0.22f, h * 0.545f)
        moveTo(w * 0.36f, h * 0.61f)
        lineTo(w * 0.455f, h * 0.535f)
        lineTo(w * 0.50f, h * 0.485f)
        lineTo(w * 0.495f, h * 0.585f)
        moveTo(w * 0.72f, h * 0.60f)
        lineTo(w * 0.80f, h * 0.535f)
      }
    canvas.drawPath(crests, crestPaint)

    // Valley mist puffs hugging mountain bases + soft dark base behind hourly row
    val valleyFog1 =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            w * 0.32f,
            h * 0.74f,
            w * 0.34f,
            intArrayOf(withAlpha(snowLit, 52), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawCircle(w * 0.32f, h * 0.74f, w * 0.34f, valleyFog1)

    val valleyFog2 =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            w * 0.72f,
            h * 0.75f,
            w * 0.32f,
            intArrayOf(withAlpha(snowLit, 46), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawCircle(w * 0.72f, h * 0.75f, w * 0.32f, valleyFog2)

    val baseShade =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            0f,
            h * 0.66f,
            0f,
            rect.bottom,
            Color.TRANSPARENT,
            withAlpha(mixColor(tint.tintBottomArgb, Color.rgb(8, 12, 20), 0.38f), (bottomAlpha * 0.92f).roundToInt()),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawRect(rect.left, h * 0.66f, rect.right, rect.bottom, baseShade)
  }

  /**
   * Renders a volumetric tinted translucent rounded capsule (used for the "Сейчас" highlight,
   * bottom precipitation pill, etc.) with 3D specular edge bevels.
   */
  fun renderGlassCapsuleBitmap(
    tint: WidgetGlassTint,
    glassStyle: WidgetGlassStyle,
    highlighted: Boolean,
    widthPx: Int = 180,
    heightPx: Int = 56,
    cornerRadiusFraction: Float = 0.34f,
    vividTint: Boolean = false,
  ): Bitmap {
    val w = widthPx.coerceIn(28, 240)
    val h = heightPx.coerceIn(24, 200)
    val key = "cap:${tint.id}:${glassStyle.key}:$highlighted:$w:$h:${(cornerRadiusFraction * 100f).roundToInt()}:$vividTint"
    return getOrRenderBitmap(key) {
      val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

      val rect = RectF(1.5f, 1.5f, w - 1.5f, h - 1.5f)
      val rad = (minOf(w, h) * cornerRadiusFraction).coerceAtLeast(8f)

      val fillAlpha =
        when {
          highlighted -> if (vividTint) 118 else 92
          glassStyle == WidgetGlassStyle.ULTRA_LIGHT -> if (vividTint) 64 else 42
          glassStyle == WidgetGlassStyle.FROSTED -> if (vividTint) 108 else 82
          else -> if (vividTint) 86 else 60
        }

      val topCol =
        if (vividTint) mixColor(tint.swatchArgb, tint.rimArgb, 0.35f)
        else mixColor(tint.rimArgb, tint.accentArgb, if (highlighted) 0.55f else 0.25f)
      val fillPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader =
            LinearGradient(
              0f,
              0f,
              w.toFloat(),
              h.toFloat(),
              withAlpha(topCol, fillAlpha),
              withAlpha(tint.tintBottomArgb, (fillAlpha * 0.78f).roundToInt()),
              Shader.TileMode.CLAMP,
            )
        }
      canvas.drawRoundRect(rect, rad, rad, fillPaint)

      // Top-left bevel + bottom-right exit glow
      val borderPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = 1.4f
          shader =
            LinearGradient(
              0f,
              0f,
              w.toFloat(),
              h.toFloat(),
              intArrayOf(
                Color.argb(if (highlighted) 190 else 135, 255, 255, 255),
                withAlpha(tint.rimArgb, if (highlighted) 95 else 60),
                withAlpha(tint.accentArgb, if (highlighted) 140 else 86),
              ),
              floatArrayOf(0f, 0.5f, 1f),
              Shader.TileMode.CLAMP,
            )
        }
      canvas.drawRoundRect(rect, rad, rad, borderPaint)
      bitmap
    }
  }

  /**
   * Renders luminous glass vector weather icons with soft colored ambient glow
   * matching the mockup and adapting dynamically to day/night and weather code.
   */
  fun renderWeatherGlassIconBitmap(
    weatherCode: Int?,
    isDay: Boolean,
    tint: WidgetGlassTint,
    sizePx: Int = 84,
  ): Bitmap {
    val s = sizePx.coerceIn(28, 128)
    val category = resolveWeatherIconCategory(weatherCode, isDay)
    val key = "ico:${category.name}:${tint.id}:$s"
    return getOrRenderBitmap(key) {
      val bitmap = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
    val strokeW = (s * 0.036f).coerceAtLeast(1.4f)
    val lineColor = mixColor(Color.WHITE, tint.rimArgb, 0.22f)

    val ambientColor =
      when (category) {
        WeatherIconCategory.CLEAR_DAY, WeatherIconCategory.PARTLY_CLOUDY_DAY -> Color.rgb(255, 206, 94)
        WeatherIconCategory.CLEAR_NIGHT, WeatherIconCategory.PARTLY_CLOUDY_NIGHT -> Color.rgb(174, 202, 255)
        WeatherIconCategory.CLOUDY -> mixColor(Color.rgb(185, 215, 255), tint.accentArgb, 0.35f)
        WeatherIconCategory.FOG -> Color.rgb(175, 226, 242)
        WeatherIconCategory.RAIN -> Color.rgb(86, 196, 255)
        WeatherIconCategory.SNOW -> Color.rgb(168, 228, 255)
        WeatherIconCategory.STORM -> Color.rgb(255, 198, 88)
      }

    // Soft colored ambient glow behind the glass icon
    val ambientGlow =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            s * 0.50f,
            s * 0.48f,
            s * 0.46f,
            intArrayOf(
              withAlpha(ambientColor, 76),
              withAlpha(ambientColor, 24),
              Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawCircle(s * 0.50f, s * 0.48f, s * 0.46f, ambientGlow)

    val outlinePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeW
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = withAlpha(lineColor, 236)
      }
    val glowPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeW * 2.4f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = withAlpha(ambientColor, 72)
      }
    val fillPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader =
          LinearGradient(
            0f,
            s * 0.14f,
            0f,
            s * 0.78f,
            withAlpha(mixColor(Color.WHITE, ambientColor, 0.25f), 88),
            withAlpha(mixColor(tint.tintBottomArgb, ambientColor, 0.25f), 44),
            Shader.TileMode.CLAMP,
          )
      }

    fun drawSun(cx: Float, cy: Float, r: Float) {
      val sunWarm = Color.rgb(255, 214, 108)
      val sunCore = mixColor(sunWarm, Color.WHITE, 0.22f)
      val sunHalo =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.FILL
          shader =
            RadialGradient(
              cx,
              cy,
              r * 1.85f,
              intArrayOf(withAlpha(sunWarm, 145), withAlpha(sunWarm, 45), Color.TRANSPARENT),
              floatArrayOf(0f, 0.48f, 1f),
              Shader.TileMode.CLAMP,
            )
        }
      canvas.drawCircle(cx, cy, r * 1.85f, sunHalo)

      val sunDiscFill =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.FILL
          shader =
            LinearGradient(
              cx,
              cy - r,
              cx,
              cy + r,
              withAlpha(Color.rgb(255, 240, 178), 165),
              withAlpha(Color.rgb(255, 186, 66), 115),
              Shader.TileMode.CLAMP,
            )
        }
      canvas.drawCircle(cx, cy, r, sunDiscFill)

      val sunStroke = Paint(outlinePaint).apply { color = withAlpha(sunCore, 245) }
      canvas.drawCircle(cx, cy, r, sunStroke)

      for (i in 0 until 8) {
        val a = i * (PI / 4.0)
        val r1 = r * 1.32f
        val r2 = r * 1.72f
        canvas.drawLine(
          (cx + cos(a) * r1).toFloat(),
          (cy + sin(a) * r1).toFloat(),
          (cx + cos(a) * r2).toFloat(),
          (cy + sin(a) * r2).toFloat(),
          sunStroke,
        )
      }
    }

    fun drawCrescentMoon(cx: Float, cy: Float, r: Float) {
      val moonSilver = Color.rgb(218, 232, 255)
      val moonPath = Path()
      val outer = RectF(cx - r, cy - r, cx + r, cy + r)
      val inner = RectF(cx - r * 0.36f, cy - r * 1.15f, cx + r * 1.36f, cy + r * 0.58f)
      val moonGlow =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader =
            RadialGradient(
              cx,
              cy,
              r * 1.75f,
              intArrayOf(withAlpha(moonSilver, 120), withAlpha(Color.rgb(138, 178, 255), 36), Color.TRANSPARENT),
              floatArrayOf(0f, 0.55f, 1f),
              Shader.TileMode.CLAMP,
            )
        }
      canvas.drawCircle(cx, cy, r * 1.75f, moonGlow)

      val mainCircle = Path().apply { addOval(outer, Path.Direction.CW) }
      val cutout = Path().apply { addOval(inner, Path.Direction.CW) }
      moonPath.op(mainCircle, cutout, Path.Op.DIFFERENCE)

      val moonFill =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.FILL
          shader =
            LinearGradient(
              cx - r,
              cy - r,
              cx + r,
              cy + r,
              withAlpha(Color.rgb(245, 249, 255), 145),
              withAlpha(Color.rgb(164, 194, 248), 80),
              Shader.TileMode.CLAMP,
            )
        }
      canvas.drawPath(moonPath, moonFill)
      canvas.drawPath(moonPath, glowPaint)
      canvas.drawPath(moonPath, Paint(outlinePaint).apply { color = withAlpha(moonSilver, 240) })

      fun drawStar(sx: Float, sy: Float, sr: Float) {
        val starPaint = Paint(outlinePaint).apply {
          strokeWidth = (strokeW * 0.72f).coerceAtLeast(1f)
          color = withAlpha(Color.rgb(230, 242, 255), 235)
        }
        canvas.drawLine(sx - sr, sy, sx + sr, sy, starPaint)
        canvas.drawLine(sx, sy - sr, sx, sy + sr, starPaint)
      }
      drawStar(cx + r * 0.95f, cy - r * 0.75f, r * 0.25f)
      drawStar(cx + r * 1.25f, cy + r * 0.1f, r * 0.17f)
    }

    fun buildCloudPath(left: Float, top: Float, width: Float, height: Float): Path {
      val bottom = top + height
      val rBase = height * 0.34f
      val p = Path()
      p.moveTo(left + rBase, bottom)
      p.lineTo(left + width - rBase * 0.9f, bottom)
      p.cubicTo(
        left + width + width * 0.03f,
        bottom,
        left + width + width * 0.03f,
        bottom - height * 0.56f,
        left + width * 0.76f,
        bottom - height * 0.56f,
      )
      p.cubicTo(
        left + width * 0.73f,
        top - height * 0.05f,
        left + width * 0.36f,
        top - height * 0.08f,
        left + width * 0.30f,
        bottom - height * 0.64f,
      )
      p.cubicTo(
        left - width * 0.04f,
        bottom - height * 0.62f,
        left - width * 0.04f,
        bottom,
        left + rBase,
        bottom,
      )
      p.close()
      return p
    }

    fun drawCloud(left: Float, top: Float, width: Float, height: Float) {
      val p = buildCloudPath(left, top, width, height)
      canvas.drawPath(p, fillPaint)
      canvas.drawPath(p, glowPaint)
      canvas.drawPath(p, outlinePaint)
    }

    fun drawSnowflake(cx: Float, cy: Float, r: Float) {
      val iceBlue = Color.rgb(184, 234, 255)
      val sfGlow =
        Paint(outlinePaint).apply {
          strokeWidth = (strokeW * 1.6f).coerceAtLeast(2.2f)
          color = withAlpha(Color.rgb(120, 210, 255), 88)
        }
      val sfPaint =
        Paint(outlinePaint).apply {
          strokeWidth = (strokeW * 0.76f).coerceAtLeast(1.1f)
          color = withAlpha(iceBlue, 240)
        }
      for (i in 0 until 3) {
        val a = i * (PI / 3.0)
        val dx = (cos(a) * r).toFloat()
        val dy = (sin(a) * r).toFloat()
        canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, sfGlow)
        canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, sfPaint)
      }
    }

    when (category) {
      WeatherIconCategory.CLEAR_DAY -> {
        drawSun(s * 0.50f, s * 0.50f, s * 0.19f)
      }
      WeatherIconCategory.CLEAR_NIGHT -> {
        drawCrescentMoon(s * 0.44f, s * 0.52f, s * 0.25f)
      }
      WeatherIconCategory.PARTLY_CLOUDY_DAY -> {
        drawSun(s * 0.33f, s * 0.35f, s * 0.14f)
        drawCloud(s * 0.20f, s * 0.33f, s * 0.66f, s * 0.40f)
      }
      WeatherIconCategory.PARTLY_CLOUDY_NIGHT -> {
        drawCrescentMoon(s * 0.32f, s * 0.34f, s * 0.15f)
        drawCloud(s * 0.20f, s * 0.35f, s * 0.66f, s * 0.40f)
      }
      WeatherIconCategory.CLOUDY -> {
        val backPath = buildCloudPath(s * 0.28f, s * 0.22f, s * 0.56f, s * 0.34f)
        canvas.drawPath(backPath, fillPaint)
        canvas.drawPath(backPath, Paint(outlinePaint).apply { color = withAlpha(lineColor, 150) })
        drawCloud(s * 0.13f, s * 0.33f, s * 0.68f, s * 0.42f)
      }
      WeatherIconCategory.FOG -> {
        drawCloud(s * 0.16f, s * 0.22f, s * 0.68f, s * 0.38f)
        val mistGlow = Paint(outlinePaint).apply {
          strokeWidth = (strokeW * 1.7f).coerceAtLeast(2.2f)
          color = withAlpha(Color.rgb(160, 224, 245), 76)
        }
        val mistStroke = Paint(outlinePaint).apply {
          strokeWidth = (strokeW * 0.84f).coerceAtLeast(1.1f)
          color = withAlpha(Color.rgb(212, 242, 255), 210)
        }
        canvas.drawLine(s * 0.20f, s * 0.68f, s * 0.78f, s * 0.68f, mistGlow)
        canvas.drawLine(s * 0.20f, s * 0.68f, s * 0.78f, s * 0.68f, mistStroke)
        canvas.drawLine(s * 0.28f, s * 0.79f, s * 0.84f, s * 0.79f, mistGlow)
        canvas.drawLine(s * 0.28f, s * 0.79f, s * 0.84f, s * 0.79f, mistStroke)
      }
      WeatherIconCategory.RAIN -> {
        drawCloud(s * 0.15f, s * 0.20f, s * 0.70f, s * 0.40f)
        val rainGlow =
          Paint(outlinePaint).apply {
            strokeWidth = (strokeW * 1.8f).coerceAtLeast(2.2f)
            color = withAlpha(Color.rgb(66, 186, 255), 96)
          }
        val rainPaint =
          Paint(outlinePaint).apply {
            strokeWidth = (strokeW * 0.86f).coerceAtLeast(1.25f)
            color = withAlpha(Color.rgb(122, 214, 255), 245)
          }
        val xs = floatArrayOf(0.32f, 0.49f, 0.66f)
        xs.forEachIndexed { idx, xf ->
          val yOff = if (idx == 1) 0.05f else 0f
          val xTop = s * xf
          val yTop = s * (0.65f + yOff)
          canvas.drawLine(xTop, yTop, xTop - s * 0.06f, yTop + s * 0.15f, rainGlow)
          canvas.drawLine(xTop, yTop, xTop - s * 0.06f, yTop + s * 0.15f, rainPaint)
        }
      }
      WeatherIconCategory.SNOW -> {
        drawCloud(s * 0.15f, s * 0.19f, s * 0.70f, s * 0.39f)
        val sfRadius = s * 0.072f
        drawSnowflake(s * 0.31f, s * 0.69f, sfRadius)
        drawSnowflake(s * 0.50f, s * 0.77f, sfRadius * 1.05f)
        drawSnowflake(s * 0.69f, s * 0.69f, sfRadius)
      }
      WeatherIconCategory.STORM -> {
        drawCloud(s * 0.15f, s * 0.18f, s * 0.70f, s * 0.39f)
        val bolt =
          Path().apply {
            moveTo(s * 0.54f, s * 0.53f)
            lineTo(s * 0.40f, s * 0.72f)
            lineTo(s * 0.52f, s * 0.72f)
            lineTo(s * 0.44f, s * 0.90f)
            lineTo(s * 0.63f, s * 0.67f)
            lineTo(s * 0.51f, s * 0.67f)
            close()
          }
        val boltHalo =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW * 2.2f
            strokeJoin = Paint.Join.ROUND
            color = Color.argb(120, 255, 198, 74)
          }
        val boltFill =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(245, 255, 222, 114)
          }
        canvas.drawPath(bolt, boltHalo)
        canvas.drawPath(bolt, boltFill)
      }
    }

      bitmap
    }
  }

  /**
   * Renders the circular Wind Compass Rose matching the top-left card of the mockup.
   */
  fun renderWindCompassBitmap(
    windKmh: Double?,
    windDirDeg: Double?,
    tint: WidgetGlassTint,
    sizePx: Int = 180,
  ): Bitmap {
    val s = sizePx.coerceIn(96, 220)
    val dirKey = windDirDeg?.let { (((it % 360.0) + 360.0) % 360.0).roundToInt() } ?: -1
    val spdKey = windKmh?.roundToInt()
    val key = "cmp:$spdKey:$dirKey:${tint.id}:$s"
    return getOrRenderBitmap(key) {
      val bitmap = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

    val cx = s / 2f
    val cy = s / 2f
    val outerR = s * 0.39f
    val innerR = s * 0.185f
    val lineColor = mixColor(Color.WHITE, tint.rimArgb, 0.4f)

    // Subtle interior topographic/alpine relief silhouette inside compass dial (matching mockup)
    val dialClip = Path().apply { addCircle(cx, cy, outerR * 0.94f, Path.Direction.CW) }
    canvas.save()
    canvas.clipPath(dialClip)
    val dialTerrain =
      Path().apply {
        moveTo(cx - outerR, cy + outerR * 0.35f)
        lineTo(cx - outerR * 0.45f, cy - outerR * 0.12f)
        lineTo(cx - outerR * 0.12f, cy + outerR * 0.08f)
        lineTo(cx + outerR * 0.15f, cy - outerR * 0.34f)
        lineTo(cx + outerR * 0.52f, cy + outerR * 0.04f)
        lineTo(cx + outerR, cy + outerR * 0.28f)
        lineTo(cx + outerR, cy + outerR)
        lineTo(cx - outerR, cy + outerR)
        close()
      }
    canvas.drawPath(
      dialTerrain,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            cx,
            cy - outerR * 0.34f,
            cx,
            cy + outerR,
            withAlpha(tint.rimArgb, 42),
            withAlpha(tint.tintBottomArgb, 18),
            Shader.TileMode.CLAMP,
          )
      },
    )
    canvas.restore()

    // Subtle concentric compass rings & radial hairlines every 30 degrees
    val ringPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (s * 0.0085f).coerceAtLeast(1f)
        color = withAlpha(lineColor, 82)
      }
    canvas.drawCircle(cx, cy, outerR, ringPaint)
    canvas.drawCircle(cx, cy, outerR * 0.76f, ringPaint)
    canvas.drawCircle(cx, cy, outerR * 0.56f, Paint(ringPaint).apply { color = withAlpha(lineColor, 42) })

    val spokePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 0.8f
        color = withAlpha(lineColor, 34)
      }
    for (deg in 0 until 360 step 30) {
      val rad = Math.toRadians(deg.toDouble() - 90.0)
      canvas.drawLine(
        (cx + cos(rad) * innerR).toFloat(),
        (cy + sin(rad) * innerR).toFloat(),
        (cx + cos(rad) * (outerR * 0.76f)).toFloat(),
        (cy + sin(rad) * (outerR * 0.76f)).toFloat(),
        spokePaint,
      )
    }

    // Degree radial ticks
    val tickPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
      }
    for (deg in 0 until 360 step 10) {
      val rad = Math.toRadians(deg.toDouble() - 90.0)
      val isMajor = deg % 90 == 0
      val isMed = deg % 30 == 0
      val rIn =
        when {
          isMajor -> outerR * 0.81f
          isMed -> outerR * 0.86f
          else -> outerR * 0.91f
        }
      tickPaint.strokeWidth = if (isMajor) 2.0f else if (isMed) 1.3f else 0.9f
      tickPaint.color = withAlpha(lineColor, if (isMajor) 170 else if (isMed) 110 else 60)
      canvas.drawLine(
        (cx + cos(rad) * rIn).toFloat(),
        (cy + sin(rad) * rIn).toFloat(),
        (cx + cos(rad) * outerR).toFloat(),
        (cy + sin(rad) * outerR).toFloat(),
        tickPaint,
      )
    }

    // Wind direction arc glow & pointer arrow (only when real wind direction & speed exist)
    if (windDirDeg != null && windKmh != null) {
      val dirDeg = ((windDirDeg % 360.0) + 360.0) % 360.0
      val arcRect = RectF(cx - outerR * 0.88f, cy - outerR * 0.88f, cx + outerR * 0.88f, cy + outerR * 0.88f)
      val arcPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = (s * 0.032f).coerceAtLeast(3f)
          strokeCap = Paint.Cap.ROUND
          color = withAlpha(tint.accentArgb, 130)
        }
      canvas.drawArc(arcRect, (dirDeg - 90.0 - 26.0).toFloat(), 52f, false, arcPaint)

      // Directional needle pointer
      val needleRad = Math.toRadians(dirDeg - 90.0)
      val tipX = (cx + cos(needleRad) * (outerR * 0.85f)).toFloat()
      val tipY = (cy + sin(needleRad) * (outerR * 0.85f)).toFloat()
      val leftRad = needleRad - Math.toRadians(145.0)
      val rightRad = needleRad + Math.toRadians(145.0)
      val tailR = s * 0.045f
      val baseCx = (cx + cos(needleRad) * (outerR * 0.62f)).toFloat()
      val baseCy = (cy + sin(needleRad) * (outerR * 0.62f)).toFloat()
      val arrowPath =
        Path().apply {
          moveTo(tipX, tipY)
          lineTo((baseCx + cos(leftRad) * tailR).toFloat(), (baseCy + sin(leftRad) * tailR).toFloat())
          lineTo(baseCx, baseCy)
          lineTo((baseCx + cos(rightRad) * tailR).toFloat(), (baseCy + sin(rightRad) * tailR).toFloat())
          close()
        }
      canvas.drawPath(
        arrowPath,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.FILL
          color = withAlpha(tint.accentArgb, 235)
        },
      )

      // Opposite subtle tail marker
      val oppRad = needleRad + PI
      canvas.drawCircle(
        (cx + cos(oppRad) * (outerR * 0.72f)).toFloat(),
        (cy + sin(oppRad) * (outerR * 0.72f)).toFloat(),
        s * 0.018f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(lineColor, 150) },
      )
    }

    // Center tinted smoky disc
    val hubFill =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            cx,
            cy,
            innerR,
            intArrayOf(withAlpha(tint.tintTopArgb, 215), withAlpha(tint.tintBottomArgb, 185)),
            null,
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawCircle(cx, cy, innerR, hubFill)
    canvas.drawCircle(
      cx,
      cy,
      innerR,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
        color = withAlpha(tint.rimArgb, 150)
      },
    )

    // Cardinal labels N / W / S / E
    val labelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = (s * 0.072f).coerceAtLeast(9f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = withAlpha(lineColor, 200)
      }
    val labelDist = outerR + s * 0.068f
    val fm = labelPaint.fontMetrics
    val vOffset = -(fm.ascent + fm.descent) / 2f
    canvas.drawText("N", cx, cy - labelDist + vOffset, labelPaint)
    canvas.drawText("S", cx, cy + labelDist + vOffset, labelPaint)
    canvas.drawText("E", cx + labelDist, cy + vOffset, labelPaint)
    canvas.drawText("W", cx - labelDist, cy + vOffset, labelPaint)

    // Center speed value + "km/h"
    val speedStr = windKmh?.roundToInt()?.toString() ?: "–"
    val valPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = (s * 0.135f).coerceAtLeast(15f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = Color.argb(245, 245, 250, 255)
      }
    val unitPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = (s * 0.068f).coerceAtLeast(8f)
        color = withAlpha(lineColor, 205)
      }
    canvas.drawText(speedStr, cx, cy + s * 0.01f, valPaint)
    canvas.drawText("km/h", cx, cy + s * 0.095f, unitPaint)

      bitmap
    }
  }

  /**
   * Renders the curved semicircular Humidity Arc Gauge matching bottom-right of the Atmosphere mockup.
   */
  fun renderHumidityArcBitmap(
    humidityPercent: Int?,
    tint: WidgetGlassTint,
    widthPx: Int = 112,
    heightPx: Int = 78,
    includeText: Boolean = false,
  ): Bitmap {
    val w = widthPx.coerceIn(64, 160)
    val h = heightPx.coerceIn(48, 120)
    val key = "hum:$humidityPercent:${tint.id}:$w:$h:$includeText"
    return getOrRenderBitmap(key) {
      val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

    val pct = (humidityPercent ?: 0).coerceIn(0, 100)
    val strokeW = (w * 0.075f).coerceIn(5f, 10f)
    val arcR = minOf(w * 0.39f, h * 0.56f)
    val cx = w / 2f
    val cy = h * 0.62f
    val arcRect = RectF(cx - arcR, cy - arcR, cx + arcR, cy + arcR)

    val trackPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeW
        strokeCap = Paint.Cap.ROUND
        color = withAlpha(tint.rimArgb, 58)
      }
    canvas.drawArc(arcRect, 155f, 230f, false, trackPaint)

    val sweep = (230f * (pct / 100f)).coerceAtLeast(6f)
    val fillPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeW
        strokeCap = Paint.Cap.ROUND
        shader =
          LinearGradient(
            cx - arcR,
            cy,
            cx + arcR,
            cy - arcR,
            withAlpha(tint.accentArgb, 210),
            withAlpha(tint.rimArgb, 240),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawArc(arcRect, 155f, sweep, false, fillPaint)

    // Small glass droplet glyph inside top of gauge
    val dropCx = cx
    val dropTop = cy - arcR * 0.54f
    val dropR = w * 0.055f
    val dropPath =
      Path().apply {
        moveTo(dropCx, dropTop)
        cubicTo(
          dropCx + dropR * 1.4f,
          dropTop + dropR * 1.25f,
          dropCx + dropR * 1.15f,
          dropTop + dropR * 2.25f,
          dropCx,
          dropTop + dropR * 2.25f,
        )
        cubicTo(
          dropCx - dropR * 1.15f,
          dropTop + dropR * 2.25f,
          dropCx - dropR * 1.4f,
          dropTop + dropR * 1.25f,
          dropCx,
          dropTop,
        )
        close()
      }
    canvas.drawPath(
      dropPath,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = withAlpha(tint.accentArgb, 185)
      },
    )

    if (includeText) {
      val pctPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          textAlign = Paint.Align.CENTER
          textSize = (w * 0.19f).coerceAtLeast(13f)
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          color = Color.argb(245, 245, 250, 255)
        }
      val pctStr = if (humidityPercent != null) "$pct%" else "–"
      canvas.drawText(pctStr, cx, cy + h * 0.23f, pctPaint)
    }

      bitmap
    }
  }

  /**
   * Renders the smooth glowing Kp spline area chart matching the top-right Magnetic Storms card.
   */
  fun renderKpSplineBitmap(
    kpValues: List<Double>,
    tint: WidgetGlassTint,
    widthPx: Int = 210,
    heightPx: Int = 92,
  ): Bitmap {
    val w = widthPx.coerceIn(100, 240)
    val h = heightPx.coerceIn(48, 128)
    val pts =
      when {
        kpValues.size >= 2 -> kpValues.take(12)
        kpValues.size == 1 -> listOf(kpValues[0], kpValues[0])
        else -> emptyList()
      }
    val ptsKey = if (pts.isEmpty()) "empty" else pts.joinToString(",") { ((it * 10.0).roundToInt()).toString() }
    val key = "kp:$ptsKey:${tint.id}:$w:$h"
    return getOrRenderBitmap(key) {
      val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
      val padX = w * 0.05f
      val baseY = h * 0.88f
      if (pts.isEmpty()) {
        canvas.drawLine(
          padX,
          baseY,
          w - padX,
          baseY,
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 1f
            color = withAlpha(tint.rimArgb, 52)
          },
        )
        return@getOrRenderBitmap bitmap
      }

    val maxVal = (pts.maxOrNull() ?: 3.0).coerceAtLeast(4.2)
    val minVal = (pts.minOrNull() ?: 0.5).coerceAtMost(maxVal - 1.5)
    val topY = h * 0.16f
    val spanX = w - padX * 2f
    val spanY = baseY - topY

    val xs = FloatArray(pts.size)
    val ys = FloatArray(pts.size)
    for (i in pts.indices) {
      xs[i] = padX + (i.toFloat() / (pts.size - 1).coerceAtLeast(1)) * spanX
      val norm = ((pts[i] - minVal) / (maxVal - minVal)).toFloat().coerceIn(0.08f, 0.92f)
      ys[i] = baseY - norm * spanY
    }

    val curvePath = Path().apply { moveTo(xs[0], ys[0]) }
    for (i in 0 until pts.size - 1) {
      val midX = (xs[i] + xs[i + 1]) / 2f
      curvePath.cubicTo(midX, ys[i], midX, ys[i + 1], xs[i + 1], ys[i + 1])
    }

    val fillPath =
      Path(curvePath).apply {
        lineTo(xs.last(), baseY)
        lineTo(xs.first(), baseY)
        close()
      }

    val peakKp = pts.maxOrNull() ?: 0.0
    val curveColor =
      when {
        peakKp >= 6.5 -> Color.rgb(255, 130, 142)
        peakKp >= 4.67 -> Color.rgb(255, 202, 107)
        else -> tint.accentArgb
      }

    val areaPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            0f,
            topY,
            0f,
            baseY,
            withAlpha(curveColor, 118),
            withAlpha(tint.tintBottomArgb, 18),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawPath(fillPath, areaPaint)

    // Soft glow behind spline
    canvas.drawPath(
      curvePath,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5.5f
        strokeCap = Paint.Cap.ROUND
        color = withAlpha(curveColor, 58)
      },
    )

    // Crisp luminous spline stroke
    canvas.drawPath(
      curvePath,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        strokeCap = Paint.Cap.ROUND
        color = withAlpha(mixColor(Color.WHITE, curveColor, 0.45f), 228)
      },
    )

    // Subtle baseline
    canvas.drawLine(
      padX,
      baseY,
      w - padX,
      baseY,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1f
        color = withAlpha(tint.rimArgb, 52)
      },
    )

      bitmap
    }
  }

  /**
   * Renders the glowing orbital Moon ring with Sun marker dots and ~XX% illumination text
   * matching the middle-right card of the mockup.
   */
  fun renderOrbitalMoonBitmap(
    phaseFraction: Double,
    illuminationPercent: Int,
    tint: WidgetGlassTint,
    sizePx: Int = 180,
    includeText: Boolean = true,
  ): Bitmap {
    val s = sizePx.coerceIn(88, 220)
    val key = "orb:${(phaseFraction * 1000.0).roundToInt()}:$illuminationPercent:${tint.id}:$s:$includeText"
    return getOrRenderBitmap(key) {
      val bitmap = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

    val cx = s / 2f
    val cy = s / 2f
    val orbitR = s * 0.435f

    // Moon disc centered inside orbit
    val moonSize = (s * 0.78f).roundToInt().coerceAtMost(160)
    val moonDisc = MoonPhaseCalculator.renderMoonBitmap(phaseFraction, sizePx = moonSize)
    val offset = (s - moonSize) / 2f
    canvas.drawBitmap(moonDisc, offset, offset, null)

    // Glowing orbital ring
    val orbitGlow =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (s * 0.025f).coerceAtLeast(2.2f)
        color = withAlpha(tint.accentArgb, 52)
      }
    canvas.drawCircle(cx, cy, orbitR, orbitGlow)

    val orbitPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (s * 0.011f).coerceAtLeast(1.2f)
        shader =
          LinearGradient(
            cx,
            cy - orbitR,
            cx + orbitR,
            cy + orbitR,
            withAlpha(mixColor(Color.rgb(255, 224, 165), tint.rimArgb, 0.35f), 210),
            withAlpha(tint.rimArgb, 60),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawCircle(cx, cy, orbitR, orbitPaint)

    // Helper for small sun dot markers along orbital ring
    fun drawOrbitSunMarker(angleDeg: Double, markerR: Float) {
      val rad = Math.toRadians(angleDeg)
      val mx = (cx + cos(rad) * orbitR).toFloat()
      val my = (cy + sin(rad) * orbitR).toFloat()
      val glow =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader =
            RadialGradient(
              mx,
              my,
              markerR * 2.2f,
              intArrayOf(Color.argb(175, 255, 222, 148), Color.TRANSPARENT),
              null,
              Shader.TileMode.CLAMP,
            )
        }
      canvas.drawCircle(mx, my, markerR * 2.2f, glow)
      canvas.drawCircle(
        mx,
        my,
        markerR,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 232, 178) },
      )
      val rayP =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          strokeWidth = 1f
          color = Color.argb(190, 255, 232, 178)
        }
      for (i in 0 until 8) {
        val a = i * (PI / 4.0)
        canvas.drawLine(
          (mx + cos(a) * markerR * 1.25f).toFloat(),
          (my + sin(a) * markerR * 1.25f).toFloat(),
          (mx + cos(a) * markerR * 1.75f).toFloat(),
          (my + sin(a) * markerR * 1.75f).toFloat(),
          rayP,
        )
      }
    }

    drawOrbitSunMarker(-90.0, s * 0.025f)
    val orbitalAngle = -90.0 + (phaseFraction * 360.0)
    drawOrbitSunMarker(if (orbitalAngle in -115.0..-65.0) 0.0 else orbitalAngle, s * 0.019f)

    if (includeText) {
      // Illumination label (~47%) cleanly overlaid on moon face just like mockup
      val pctPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          textAlign = Paint.Align.CENTER
          textSize = (s * 0.125f).coerceAtLeast(13f)
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          color = Color.argb(242, 245, 249, 255)
          setShadowLayer(4f, 0f, 1f, Color.argb(180, 8, 12, 20))
        }
      canvas.drawText("~$illuminationPercent%", cx + s * 0.09f, cy + s * 0.04f, pctPaint)
    }

      bitmap
    }
  }

  /**
   * Renders the dual smooth glowing hourly wave curve matching the bottom-right card of the mockup.
   */
  fun renderHourlyCurveBitmap(
    temps: List<Double>,
    tint: WidgetGlassTint,
    widthPx: Int = 210,
    heightPx: Int = 44,
  ): Bitmap {
    val w = widthPx.coerceIn(96, 240)
    val h = heightPx.coerceIn(28, 72)
    val vals =
      when {
        temps.size >= 2 -> temps.take(5)
        temps.size == 1 -> listOf(temps[0], temps[0])
        else -> emptyList()
      }
    val valsKey = if (vals.isEmpty()) "empty" else vals.joinToString(",") { ((it * 10.0).roundToInt()).toString() }
    val key = "hc:$valsKey:${tint.id}:$w:$h"
    return getOrRenderBitmap(key) {
      val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
      if (vals.isEmpty()) {
        return@getOrRenderBitmap bitmap
      }
    val minT = (vals.minOrNull() ?: -5.0) - 0.6
    val maxT = (vals.maxOrNull() ?: 0.0) + 0.6
    val span = (maxT - minT).coerceAtLeast(1.6)

    val xs = FloatArray(vals.size)
    val ys = FloatArray(vals.size)
    for (i in vals.indices) {
      xs[i] = w * (0.08f + 0.84f * (i.toFloat() / (vals.size - 1).coerceAtLeast(1)))
      val norm = ((vals[i] - minT) / span).toFloat().coerceIn(0.15f, 0.85f)
      ys[i] = h * (0.82f - norm * 0.60f)
    }

    val p1 = Path().apply { moveTo(xs[0], ys[0]) }
    val p2 = Path().apply { moveTo(xs[0], (ys[0] + h * 0.10f).coerceAtMost(h - 2f)) }
    for (i in 0 until vals.size - 1) {
      val midX = (xs[i] + xs[i + 1]) / 2f
      p1.cubicTo(midX, ys[i], midX, ys[i + 1], xs[i + 1], ys[i + 1])
      val y2a = (ys[i] + h * 0.12f).coerceAtMost(h - 2f)
      val y2b = (ys[i + 1] + h * 0.08f).coerceAtMost(h - 2f)
      p2.cubicTo(midX, y2a, midX, y2b, xs[i + 1], y2b)
    }

    canvas.drawPath(
      p2,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
        color = withAlpha(tint.rimArgb, 95)
      },
    )
    canvas.drawPath(
      p1,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.0f
        color = withAlpha(tint.accentArgb, 210)
      },
    )

      bitmap
    }
  }

  /**
   * Renders crisp small vector glass glyphs (wind, droplet, sunrise, sunset, refresh)
   * so widgets have consistent glass outline iconography.
   */
  fun renderMiniGlyphBitmap(
    type: MiniGlyphType,
    tint: WidgetGlassTint,
    sizePx: Int = 34,
  ): Bitmap {
    val s = sizePx.coerceIn(20, 64)
    val key = "mg:${type.name}:${tint.id}:$s"
    return getOrRenderBitmap(key) {
      val bitmap = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

    val lineColor = mixColor(Color.WHITE, tint.rimArgb, 0.3f)
    val stroke =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (s * 0.07f).coerceAtLeast(1.4f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = withAlpha(lineColor, 225)
      }

    when (type) {
      MiniGlyphType.WIND -> {
        val p1 =
          Path().apply {
            moveTo(s * 0.15f, s * 0.38f)
            lineTo(s * 0.68f, s * 0.38f)
            cubicTo(s * 0.84f, s * 0.38f, s * 0.84f, s * 0.20f, s * 0.68f, s * 0.22f)
          }
        val p2 =
          Path().apply {
            moveTo(s * 0.15f, s * 0.56f)
            lineTo(s * 0.82f, s * 0.56f)
          }
        val p3 =
          Path().apply {
            moveTo(s * 0.22f, s * 0.73f)
            lineTo(s * 0.64f, s * 0.73f)
            cubicTo(s * 0.76f, s * 0.73f, s * 0.76f, s * 0.88f, s * 0.62f, s * 0.86f)
          }
        canvas.drawPath(p1, stroke)
        canvas.drawPath(p2, stroke)
        canvas.drawPath(p3, stroke)
      }
      MiniGlyphType.DROPLET -> {
        val drop =
          Path().apply {
            moveTo(s * 0.50f, s * 0.16f)
            cubicTo(s * 0.78f, s * 0.48f, s * 0.76f, s * 0.84f, s * 0.50f, s * 0.84f)
            cubicTo(s * 0.24f, s * 0.84f, s * 0.22f, s * 0.48f, s * 0.50f, s * 0.16f)
            close()
          }
        canvas.drawPath(
          drop,
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = withAlpha(tint.accentArgb, 95)
          },
        )
        canvas.drawPath(drop, stroke)
      }
      MiniGlyphType.SUNRISE, MiniGlyphType.SUNSET -> {
        val horY = s * 0.68f
        canvas.drawLine(s * 0.14f, horY, s * 0.86f, horY, stroke)
        val sunArc = RectF(s * 0.30f, horY - s * 0.20f, s * 0.70f, horY + s * 0.20f)
        canvas.drawArc(sunArc, 180f, 180f, false, stroke)
        val arrowY = if (type == MiniGlyphType.SUNRISE) s * 0.22f else s * 0.34f
        canvas.drawLine(s * 0.50f, s * 0.18f, s * 0.50f, s * 0.38f, stroke)
        if (type == MiniGlyphType.SUNRISE) {
          canvas.drawLine(s * 0.41f, arrowY + s * 0.06f, s * 0.50f, arrowY - s * 0.03f, stroke)
          canvas.drawLine(s * 0.59f, arrowY + s * 0.06f, s * 0.50f, arrowY - s * 0.03f, stroke)
        } else {
          canvas.drawLine(s * 0.41f, arrowY - s * 0.04f, s * 0.50f, arrowY + s * 0.05f, stroke)
          canvas.drawLine(s * 0.59f, arrowY - s * 0.04f, s * 0.50f, arrowY + s * 0.05f, stroke)
        }
      }
      MiniGlyphType.REFRESH -> {
        val arcRect = RectF(s * 0.22f, s * 0.22f, s * 0.78f, s * 0.78f)
        canvas.drawArc(arcRect, -35f, 290f, false, stroke)
        val tipX = s * 0.74f
        val tipY = s * 0.36f
        canvas.drawLine(tipX - s * 0.12f, tipY - s * 0.02f, tipX + s * 0.01f, tipY + s * 0.02f, stroke)
        canvas.drawLine(tipX + s * 0.03f, tipY - s * 0.12f, tipX + s * 0.01f, tipY + s * 0.02f, stroke)
      }
      MiniGlyphType.STATUS_RING -> {
        val glowRing =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (s * 0.14f).coerceAtLeast(2.4f)
            color = withAlpha(tint.accentArgb, 75)
          }
        val ring =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (s * 0.075f).coerceAtLeast(1.4f)
            color = withAlpha(tint.rimArgb, 215)
          }
        canvas.drawCircle(s * 0.50f, s * 0.50f, s * 0.32f, glowRing)
        canvas.drawCircle(s * 0.50f, s * 0.50f, s * 0.32f, ring)
      }
    }
      bitmap
    }
  }
}
