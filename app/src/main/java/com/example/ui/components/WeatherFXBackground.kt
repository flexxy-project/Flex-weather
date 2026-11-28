package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.RadialGradient as AndroidRadialGradient
import android.graphics.Shader
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.model.isFogCode
import com.example.data.model.isRainCode
import com.example.data.model.isSnowCode
import com.example.data.model.isStormCode
import com.example.ui.theme.LocalLiquidPalette
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

private data class StarPoint(
  val xNorm: Float,
  val yNorm: Float,
  val radiusDp: Float,
  val phase: Float,
)

private data class BoltTemplate(
  val mainSegments: List<Pair<Offset, Offset>>,
  val branchSegments: List<Pair<Offset, Offset>>,
  val flashCenterX: Float,
)

private data class FrostBranch(
  val start: Offset,
  val end: Offset,
  val isMain: Boolean,
)

internal data class WeatherSceneFlags(
  val showStorm: Boolean,
  val showRain: Boolean,
  val showFog: Boolean,
  val showSnow: Boolean,
  val isOvercast: Boolean,
  val showClouds: Boolean,
  val showSun: Boolean,
  val showWind: Boolean,
)

internal fun resolveWeatherSceneFlags(
  weatherCode: Int?,
  isNight: Boolean,
  cloudCover: Double?,
  windKmh: Double?,
  weatherFxEnabled: Boolean,
  forceSnow: Boolean = false,
  forceRain: Boolean = false,
): WeatherSceneFlags {
  if (!weatherFxEnabled) {
    return WeatherSceneFlags(
      showStorm = false,
      showRain = false,
      showFog = false,
      showSnow = false,
      isOvercast = false,
      showClouds = false,
      showSun = false,
      showWind = false,
    )
  }
  val showStorm = isStormCode(weatherCode)
  val showRain = isRainCode(weatherCode) || showStorm || forceRain
  val showFog = isFogCode(weatherCode)
  val showSnow = isSnowCode(weatherCode) || forceSnow
  val isOvercast = (weatherCode == 3) || (cloudCover ?: 0.0) >= 65.0
  val showClouds = (weatherCode in 1..3) || (cloudCover ?: 0.0) >= 35.0 || showRain || showStorm || showFog
  val showSun =
    !isNight &&
      !showStorm &&
      !showRain &&
      !showFog &&
      !isOvercast &&
      weatherCode != null &&
      weatherCode in 0..2
  val showWind = (windKmh ?: 0.0) >= 32.0
  return WeatherSceneFlags(
    showStorm = showStorm,
    showRain = showRain,
    showFog = showFog,
    showSnow = showSnow,
    isOvercast = isOvercast,
    showClouds = showClouds,
    showSun = showSun,
    showWind = showWind,
  )
}

private data class SkyPalette(
  val top: Color,
  val mid: Color,
  val bottom: Color,
)

private fun resolveSkyPalette(
  isNight: Boolean,
  showStorm: Boolean,
  showRain: Boolean,
  showFog: Boolean,
  showSnow: Boolean,
  isFrost: Boolean,
  isOvercast: Boolean,
  showClouds: Boolean,
  showSun: Boolean,
): SkyPalette {
  return when {
    showStorm && isNight && isFrost ->
      SkyPalette(Color(0xFF060E1F), Color(0xFF0D1D38), Color(0xFF060B18))
    showStorm && isNight ->
      SkyPalette(Color(0xFF040711), Color(0xFF091224), Color(0xFF050812))
    showStorm && isFrost ->
      SkyPalette(Color(0xFF0F1E34), Color(0xFF1A304E), Color(0xFF101D30))
    showStorm ->
      SkyPalette(Color(0xFF162236), Color(0xFF23334D), Color(0xFF121B2C))

    showRain && isNight && isFrost ->
      SkyPalette(Color(0xFF081426), Color(0xFF102540), Color(0xFF07101E))
    showRain && isNight ->
      SkyPalette(Color(0xFF070E1C), Color(0xFF0E1B31), Color(0xFF060B16))
    showRain && isFrost ->
      SkyPalette(Color(0xFF1F334D), Color(0xFF2D486A), Color(0xFF1C2E45))
    showRain ->
      SkyPalette(Color(0xFF2A3E59), Color(0xFF3E5778), Color(0xFF283B54))

    showFog && isNight && isFrost ->
      SkyPalette(Color(0xFF0B182B), Color(0xFF162A44), Color(0xFF0C1728))
    showFog && isNight ->
      SkyPalette(Color(0xFF0D1522), Color(0xFF172438), Color(0xFF0C1320))
    showFog && isFrost ->
      SkyPalette(Color(0xFF5F7A9B), Color(0xFF839DBD), Color(0xFF6F89A8))
    showFog ->
      SkyPalette(Color(0xFF627691), Color(0xFF8599B2), Color(0xFF70839C))

    showSnow && isNight && isFrost ->
      SkyPalette(Color(0xFF0A182D), Color(0xFF142C4E), Color(0xFF0C1E38))
    showSnow && isNight ->
      SkyPalette(Color(0xFF0C1729), Color(0xFF162845), Color(0xFF0D1A2F))
    showSnow && isFrost ->
      SkyPalette(Color(0xFF5D84B4), Color(0xFF8AB0DB), Color(0xFFAAC7EA))
    showSnow ->
      SkyPalette(Color(0xFF6E91BC), Color(0xFF98B6DB), Color(0xFFB7CDE8))

    isNight && isFrost ->
      SkyPalette(Color(0xFF071428), Color(0xFF102747), Color(0xFF081932))
    isNight && (isOvercast || showClouds) ->
      SkyPalette(Color(0xFF08101E), Color(0xFF121F36), Color(0xFF0A1324))
    isNight ->
      SkyPalette(Color(0xFF070E1D), Color(0xFF0F1D38), Color(0xFF081123))

    isOvercast && isFrost ->
      SkyPalette(Color(0xFF4C688C), Color(0xFF6A87AA), Color(0xFF587496))
    isOvercast ->
      SkyPalette(Color(0xFF526882), Color(0xFF6F85A0), Color(0xFF5C728D))

    showSun && isFrost ->
      SkyPalette(Color(0xFF5698DF), Color(0xFF8FC0F0), Color(0xFFC7E0FA))
    showSun && showClouds ->
      SkyPalette(Color(0xFF619BE0), Color(0xFF98C0EE), Color(0xFFC2D9F4))
    showSun ->
      SkyPalette(Color(0xFF67A8EC), Color(0xFFA7CFF9), Color(0xFFD6E9FF))

    isFrost ->
      SkyPalette(Color(0xFF658DBB), Color(0xFF93B6DE), Color(0xFFB6D0ED))
    showClouds ->
      SkyPalette(Color(0xFF6B89AE), Color(0xFF91ACCA), Color(0xFFB2C7E2))
    else ->
      SkyPalette(Color(0xFF73A5DF), Color(0xFFA6CBF4), Color(0xFFD2E5FA))
  }
}

@Composable
fun WeatherFXBackground(
  weatherCode: Int?,
  isNight: Boolean,
  cloudCover: Double?,
  windKmh: Double?,
  weatherFxEnabled: Boolean,
  isFrostActive: Boolean,
  forceSnow: Boolean = false,
  forceRain: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val palette = LocalLiquidPalette.current
  val backdropState = LocalAppBackdropState.current
  val density = LocalDensity.current

  val flags =
    resolveWeatherSceneFlags(
      weatherCode = weatherCode,
      isNight = isNight,
      cloudCover = cloudCover,
      windKmh = windKmh,
      weatherFxEnabled = weatherFxEnabled,
      forceSnow = forceSnow,
      forceRain = forceRain,
    )
  val showStorm = flags.showStorm
  val showRain = flags.showRain
  val showFog = flags.showFog
  val showSnowBg = flags.showSnow
  val isOvercast = flags.isOvercast
  val showClouds = flags.showClouds
  val showSun = flags.showSun
  val showWind = flags.showWind

  val targetSky =
    resolveSkyPalette(
      isNight = isNight,
      showStorm = showStorm,
      showRain = showRain,
      showFog = showFog,
      showSnow = showSnowBg,
      isFrost = isFrostActive,
      isOvercast = isOvercast,
      showClouds = showClouds,
      showSun = showSun,
    )

  val bgTop by animateColorAsState(targetSky.top, tween(850, easing = FastOutSlowInEasing), label = "sky_top")
  val bgMid by animateColorAsState(targetSky.mid, tween(850, easing = FastOutSlowInEasing), label = "sky_mid")
  val bgBottom by animateColorAsState(targetSky.bottom, tween(850, easing = FastOutSlowInEasing), label = "sky_bottom")

  val fxAnimSpec = remember { tween<Float>(durationMillis = 850, easing = FastOutSlowInEasing) }
  val nightWeight by animateFloatAsState(if (isNight) 1f else 0f, fxAnimSpec, label = "night_w")
  val sunWeight by animateFloatAsState(if (showSun) 1f else 0f, fxAnimSpec, label = "sun_w")
  val cloudsWeight by animateFloatAsState(if (showClouds) 1f else 0f, fxAnimSpec, label = "clouds_w")
  val fogWeight by animateFloatAsState(if (showFog) 1f else 0f, fxAnimSpec, label = "fog_w")
  val windWeight by animateFloatAsState(if (showWind) 1f else 0f, fxAnimSpec, label = "wind_w")
  val stormWeight by animateFloatAsState(if (showStorm) 1f else 0f, fxAnimSpec, label = "storm_w")
  val frostWeight by animateFloatAsState(
    targetValue = if (isFrostActive) 1f else if (showSnowBg) 0.34f else 0f,
    animationSpec = fxAnimSpec,
    label = "frost_w",
  )
  val frostCornersWeight by animateFloatAsState(if (isFrostActive) 1f else 0f, fxAnimSpec, label = "frost_c_w")

  val appInForeground = LocalAppInForeground.current

  val cardBlurEffect =
    remember(density, backdropState.enabled, backdropState.bgBlurScale) {
      if (backdropState.enabled) {
        val radiusPx = with(density) { (18f * backdropState.bgBlurScale).dp.toPx().coerceAtLeast(1f) }
        createMinimalCardBlurEffect(radiusPx)
      } else {
        null
      }
    }

  val softGlowBitmap = remember { createRadialGlowBitmap(intArrayOf(0xFFFFFFFF.toInt(), 0x00FFFFFF), null) }
  val sunGlowBitmap =
    remember {
      createRadialGlowBitmap(
        intArrayOf(0xF5FFEA78.toInt(), 0x85FFC93C.toInt(), 0x00FFC93C),
        floatArrayOf(0f, 0.5f, 1f),
      )
    }
  val moonDiscBitmap = remember { createMoonDiscBitmap() }
  val sunBeamBitmap = remember { createVerticalFadeBitmap() }
  val windRibbonBitmap = remember { createHorizontalFadeBitmap() }
  val boltFlashBitmap =
    remember {
      createRadialGlowBitmap(
        intArrayOf(0x529CD4FF, 0x1F6B8CFF, 0x006B8CFF),
        floatArrayOf(0f, 0.5f, 1f),
      )
    }

  val infiniteTransition = rememberInfiniteTransition(label = "weather_fx_bg")
  val driftActive = appInForeground && (weatherFxEnabled || nightWeight > 0.005f || sunWeight > 0.005f)
  val driftPhase by
    if (driftActive) {
      infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(22000, easing = LinearEasing), RepeatMode.Restart),
        label = "blob_drift",
      )
    } else {
      remember { mutableFloatStateOf(0f) }
    }
  val sunSpin by
    if (appInForeground && sunWeight > 0.005f) {
      infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(34000, easing = LinearEasing), RepeatMode.Restart),
        label = "sun_spin",
      )
    } else {
      remember { mutableFloatStateOf(0f) }
    }
  val cloudPhase by
    if (appInForeground && cloudsWeight > 0.005f) {
      infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(38000, easing = LinearEasing), RepeatMode.Restart),
        label = "cloud_phase",
      )
    } else {
      remember { mutableFloatStateOf(0f) }
    }
  val fogPhase by
    if (appInForeground && fogWeight > 0.005f) {
      infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(26000, easing = LinearEasing), RepeatMode.Restart),
        label = "fog_phase",
      )
    } else {
      remember { mutableFloatStateOf(0f) }
    }
  val windPhase by
    if (appInForeground && windWeight > 0.005f) {
      infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "wind_phase",
      )
    } else {
      remember { mutableFloatStateOf(0f) }
    }
  val stormPhase by
    if (appInForeground && stormWeight > 0.005f) {
      infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(11200, easing = LinearEasing), RepeatMode.Restart),
        label = "storm_phase",
      )
    } else {
      remember { mutableFloatStateOf(0f) }
    }

  val stars = remember {
    val rng = Random(777)
    List(40) {
      StarPoint(
        xNorm = rng.nextFloat(),
        yNorm = 0.03f + rng.nextFloat() * 0.44f,
        radiusDp = 0.7f + rng.nextFloat() * 1.15f,
        phase = rng.nextFloat() * (2f * PI.toFloat()),
      )
    }
  }

  val bolts = remember {
    listOf(0.24f, 0.74f, 0.48f, 0.62f).mapIndexed { idx, startX ->
      val rng = Random(9100 + idx * 97)
      val main = mutableListOf<Pair<Offset, Offset>>()
      val branches = mutableListOf<Pair<Offset, Offset>>()
      var cur = Offset(startX, -0.02f)
      val steps = 11
      for (s in 1..steps) {
        val nextY = (s.toFloat() / steps) * 0.56f
        val nextX = (cur.x + (rng.nextFloat() - 0.5f) * 0.085f).coerceIn(0.08f, 0.92f)
        val next = Offset(nextX, nextY)
        main += cur to next

        if (s in 3..8 && rng.nextFloat() < 0.65f) {
          var bCur = next
          val dir = if (rng.nextBoolean()) 1f else -1f
          val bSteps = 3 + rng.nextInt(2)
          for (b in 1..bSteps) {
            val bNext =
              Offset(
                (bCur.x + dir * (0.028f + rng.nextFloat() * 0.035f)).coerceIn(0.04f, 0.96f),
                bCur.y + 0.04f + rng.nextFloat() * 0.03f,
              )
            branches += bCur to bNext
            bCur = bNext
          }
        }
        cur = next
      }
      BoltTemplate(main, branches, startX)
    }
  }

  val lastBlurEffectRef = remember { arrayOfNulls<RenderEffect>(1) }
  var lastBlurSignature by remember { mutableIntStateOf(0) }
  var lastBlurUpdateMs by remember { mutableLongStateOf(0L) }

  val fxAnimating =
    appInForeground &&
      (driftActive ||
        cloudsWeight > 0.005f ||
        fogWeight > 0.005f ||
        windWeight > 0.005f ||
        stormWeight > 0.005f)
  val skyTransitioning =
    bgTop != targetSky.top ||
      bgMid != targetSky.mid ||
      bgBottom != targetSky.bottom ||
      (nightWeight > 0.005f && nightWeight < 0.995f) ||
      (sunWeight > 0.005f && sunWeight < 0.995f) ||
      (cloudsWeight > 0.005f && cloudsWeight < 0.995f) ||
      (fogWeight > 0.005f && fogWeight < 0.995f) ||
      (frostWeight > 0.005f && frostWeight < 0.995f)

  if (backdropState.enabled) {
    val resumeNonce = backdropState.resumeNonce
    LaunchedEffect(
      weatherCode,
      isNight,
      cloudCover,
      windKmh,
      weatherFxEnabled,
      isFrostActive,
      forceSnow,
      forceRain,
      palette.isDark,
      resumeNonce,
    ) {
      backdropState.bgBlurVersion++
      if (!fxAnimating) {
        // Track the 850ms sky palette / FX fade-out transition cleanly when FX are off
        repeat(8) {
          delay(115L)
          backdropState.bgBlurVersion++
        }
      }
    }
    LaunchedEffect(appInForeground, fxAnimating, stormWeight > 0.005f) {
      if (!appInForeground || !fxAnimating) return@LaunchedEffect
      val intervalMs = if (stormWeight > 0.005f) 72L else 140L
      while (true) {
        delay(intervalMs)
        backdropState.bgBlurVersion++
      }
    }
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .drawWithContent {
          val bgLayer = backdropState.bgLayer
          val bgBlurLayer = backdropState.bgBlurLayer
          val resumeNonce = backdropState.resumeNonce
          if (backdropState.enabled && bgLayer != null && bgBlurLayer != null && size.width >= 1f && size.height >= 1f) {
            bgLayer.record {
              this@drawWithContent.drawContent()
            }
            drawLayer(bgLayer)
            if (cardBlurEffect != null) {
              if (lastBlurEffectRef[0] !== cardBlurEffect) {
                bgBlurLayer.renderEffect = cardBlurEffect
                lastBlurEffectRef[0] = cardBlurEffect
              }
              val blurScale = backdropState.bgBlurScale
              val scaledW = ceil(size.width * blurScale).toInt().coerceAtLeast(1)
              val scaledH = ceil(size.height * blurScale).toInt().coerceAtLeast(1)
              var sig = (weatherCode ?: -1)
              sig = sig * 31 + (if (isNight) 1 else 0)
              sig = sig * 31 + (cloudCover?.roundToInt() ?: -1)
              sig = sig * 31 + (windKmh?.roundToInt() ?: -1)
              sig = sig * 31 + (if (isFrostActive) 2 else 0) + (if (weatherFxEnabled) 4 else 0) + (if (forceSnow) 8 else 0) + (if (forceRain) 16 else 0)
              sig = sig * 31 + (if (palette.isDark) 1 else 0)
              sig = sig * 31 + scaledW * 7 + scaledH * 13 + resumeNonce * 17
              sig = sig * 31 + bgTop.value.hashCode()
              sig = sig * 31 + bgMid.value.hashCode()
              sig = sig * 31 + bgBottom.value.hashCode()
              sig = sig * 31 + (nightWeight * 20f).roundToInt()
              sig = sig * 31 + (sunWeight * 20f).roundToInt()
              sig = sig * 31 + (cloudsWeight * 20f).roundToInt()
              sig = sig * 31 + (fogWeight * 20f).roundToInt()
              sig = sig * 31 + (frostWeight * 20f).roundToInt()

              val nowMs = System.currentTimeMillis()
              val minIntervalMs = if (stormWeight > 0.005f) 48L else 96L
              val periodicRefresh = (fxAnimating || skyTransitioning) && (nowMs - lastBlurUpdateMs) >= minIntervalMs
              if (!backdropState.bgReady || sig != lastBlurSignature || periodicRefresh) {
                lastBlurSignature = sig
                lastBlurUpdateMs = nowMs
                bgBlurLayer.record(size = IntSize(scaledW, scaledH)) {
                  scale(scaleX = blurScale, scaleY = blurScale, pivot = Offset.Zero) {
                    drawLayer(bgLayer)
                  }
                }
                if (!backdropState.bgReady) {
                  backdropState.bgReady = true
                }
              }
            }
          } else {
            drawContent()
          }
        }
        .background(Brush.verticalGradient(listOf(bgTop, bgMid, bgBottom))),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .drawWithCache {
            val w = size.width
            val h = size.height
            val maxDim = size.maxDimension

            val starRadiiPx = FloatArray(stars.size) { stars[it].radiusDp.dp.toPx() }
            val starOffsets = Array(stars.size) { Offset(stars[it].xNorm * w, stars[it].yNorm * h) }
            val moonMaxRPx = 92.dp.toPx()
            val moonSlideOffsetPx = 36.dp.toPx()
            val sunSlideOffsetPx = 42.dp.toPx()
            val sunBeamStrokePx = 24.dp.toPx()
            val sunMoteRadiusPx = 20.dp.toPx()

            val cloudSlideOffsetPx = 28.dp.toPx()
            val cloudPadPx = 190.dp.toPx()
            val cloudSpanPx = w + 380.dp.toPx()
            val cloudBasePuffPx = 72.dp.toPx()
            val cloudShadowShiftPx = 14.dp.toPx()

            val fogSlideOffsetPx = 24.dp.toPx()
            val fogSecondaryYPx = 16.dp.toPx()

            val windWaveAmpPx = 14.dp.toPx()
            val windStroke0Px = 1.7f.dp.toPx()
            val windStroke1Px = 2.6f.dp.toPx()

            val boltFlashRadiusPx = w * 0.74f
            val boltMainOuterStrokePx = 11.dp.toPx()
            val boltMainMidStrokePx = 4.5f.dp.toPx()
            val boltMainCoreStrokePx = 1.6f.dp.toPx()
            val boltBranchOuterStrokePx = 6.dp.toPx()
            val boltBranchMidStrokePx = 2.4f.dp.toPx()
            val boltBranchCoreStrokePx = 0.9f.dp.toPx()
            val boltPixelTemplates =
              bolts.map { tpl ->
                val mainPx = tpl.mainSegments.map { (p1, p2) -> Offset(p1.x * w, p1.y * h) to Offset(p2.x * w, p2.y * h) }
                val branchPx = tpl.branchSegments.map { (p1, p2) -> Offset(p1.x * w, p1.y * h) to Offset(p2.x * w, p2.y * h) }
                BoltTemplate(mainPx, branchPx, tpl.flashCenterX * w)
              }

            val corners = arrayOf(Offset(0f, 0f), Offset(w, 0f), Offset(0f, h), Offset(w, h))
            val cornerGlowRadiusPx = w * 0.44f
            val frostHaloStroke = Stroke(width = 4.4f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val frostPrimaryStroke = Stroke(width = 1.5f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val frostFineStroke = Stroke(width = 0.9f.dp.toPx(), cap = StrokeCap.Round)

            val frostBranches = buildFrostBranches(w, h)
            val mainFrostPath = Path()
            val fineFrostPath = Path()
            for (b in frostBranches) {
              val target = if (b.isMain) mainFrostPath else fineFrostPath
              target.moveTo(b.start.x, b.start.y)
              target.lineTo(b.end.x, b.end.y)
            }

            onDrawBehind {
              // Atmospheric depth glow blobs
              val b1Center =
                Offset(
                  x = w * (0.18f + 0.22f * sin(driftPhase)),
                  y = h * (0.15f + 0.14f * cos(driftPhase * 0.8f)),
                )
              drawGlowCircle(softGlowBitmap, b1Center, maxDim * 0.56f, palette.blobPrimary)

              val b2Center =
                Offset(
                  x = w * (0.85f - 0.24f * cos(driftPhase * 0.7f)),
                  y = h * (0.36f - 0.12f * sin(driftPhase * 0.9f)),
                )
              drawGlowCircle(softGlowBitmap, b2Center, maxDim * 0.48f, palette.blobPrimary)

              val b3Center =
                Offset(
                  x = w * (0.32f + 0.20f * sin(driftPhase * 0.6f + 1.4f)),
                  y = h * (0.82f - 0.16f * cos(driftPhase * 0.6f)),
                )
              drawGlowCircle(softGlowBitmap, b3Center, maxDim * 0.54f, palette.blobSecondary)

              // Night stars + Moon (smoothly cross-faded & slid in/out, dimmed naturally through fog/clouds/storm)
              if (nightWeight > 0.005f) {
                val starMask = nightWeight * (1f - stormWeight * 0.9f)
                if (starMask > 0.005f) {
                  val starAlphaScale =
                    when {
                      showFog -> 0.28f
                      showRain -> 0.22f
                      showClouds -> 0.52f
                      else -> 1f
                    } * starMask
                  val baseStarColor = if (isFrostActive) Color(0xFFE3F4FF) else Color.White
                  for (idx in stars.indices) {
                    val st = stars[idx]
                    val twinkle = (0.38f + 0.58f * (0.5f + 0.5f * sin(driftPhase * 2.5f + st.phase))) * starAlphaScale
                    drawCircle(
                      color = baseStarColor,
                      alpha = twinkle,
                      radius = starRadiiPx[idx],
                      center = starOffsets[idx],
                    )
                  }
                }

                val moonR = (w * 0.145f).coerceAtMost(moonMaxRPx)
                val moonSlideY = (1f - nightWeight) * (-moonSlideOffsetPx)
                val moonCenter = Offset(w * 0.80f, h * 0.145f + moonSlideY)
                val moonAlpha =
                  when {
                    showStorm -> 0.24f
                    showFog -> 0.40f
                    showRain -> 0.35f
                    showClouds -> 0.72f
                    else -> 1f
                  } * nightWeight
                val glowTint = if (isFrostActive) Color(0x558BD5FF) else Color(0x45A8C8FF)
                drawGlowCircle(
                  glowBitmap = softGlowBitmap,
                  center = moonCenter,
                  radius = moonR * 2.25f,
                  color = glowTint.copy(alpha = 0.36f * moonAlpha),
                )
                drawImage(
                  image = moonDiscBitmap,
                  dstOffset = IntOffset((moonCenter.x - moonR).roundToInt(), (moonCenter.y - moonR).roundToInt()),
                  dstSize = IntSize((moonR * 2f).roundToInt().coerceAtLeast(1), (moonR * 2f).roundToInt().coerceAtLeast(1)),
                  alpha = moonAlpha.coerceIn(0f, 1f),
                )
                val craterColor = Color(0x206E7D96).copy(alpha = 0.14f * moonAlpha)
                drawCircle(craterColor, moonR * 0.22f, Offset(moonCenter.x - moonR * 0.34f, moonCenter.y - moonR * 0.18f))
                drawCircle(craterColor, moonR * 0.14f, Offset(moonCenter.x + moonR * 0.28f, moonCenter.y + moonR * 0.12f))
              }

              // Sun + rotating volumetric beams + golden motes (cross-fades and slides seamlessly)
              if (sunWeight > 0.005f) {
                val sunIntensity =
                  when {
                    showFog -> 0.38f
                    showSnowBg -> 0.54f
                    showClouds -> 0.56f
                    else -> 1f
                  } * sunWeight
                val sunSlideY = (1f - sunWeight) * (-sunSlideOffsetPx)
                val sunCenter = Offset(w * 0.86f, h * 0.09f + sunSlideY)
                val sunRadius = w * (0.42f + 0.10f * sunWeight)
                drawImage(
                  image = sunGlowBitmap,
                  dstOffset = IntOffset((sunCenter.x - sunRadius).roundToInt(), (sunCenter.y - sunRadius).roundToInt()),
                  dstSize = IntSize((sunRadius * 2f).roundToInt().coerceAtLeast(1), (sunRadius * 2f).roundToInt().coerceAtLeast(1)),
                  alpha = sunIntensity.coerceIn(0f, 1f),
                )
                val beamLenPx = (sunRadius * 1.32f).roundToInt().coerceAtLeast(1)
                val beamW = sunBeamStrokePx.roundToInt().coerceAtLeast(1)
                val beamColor = Color(0xFFFFDC66).copy(alpha = 0.34f * sunIntensity)
                val beamTint = ColorFilter.tint(beamColor, BlendMode.Modulate)
                val beamOffset = IntOffset((sunCenter.x - beamW * 0.5f).roundToInt(), sunCenter.y.roundToInt())
                val beamSize = IntSize(beamW, beamLenPx)
                rotate(degrees = sunSpin, pivot = sunCenter) {
                  for (i in 0 until 12) {
                    rotate(degrees = i * 30f, pivot = sunCenter) {
                      drawImage(
                        image = sunBeamBitmap,
                        dstOffset = beamOffset,
                        dstSize = beamSize,
                        colorFilter = beamTint,
                      )
                    }
                  }
                }
                val moteStartColor = Color(0xFFFFE58F).copy(alpha = 0.34f * sunIntensity)
                for (i in 0 until 8) {
                  val mx = w * (0.14f + i * 0.11f + 0.04f * sin(driftPhase + i))
                  val my = h * (0.14f + (i % 3) * 0.18f + 0.03f * cos(driftPhase + i * 1.5f)) + sunSlideY * 0.5f
                  drawGlowCircle(softGlowBitmap, Offset(mx, my), sunMoteRadiusPx, moteStartColor)
                }
              }

              // Soft volumetric drifting clouds ("тучки") with shaded undersides (cross-fade & glide in)
              if (cloudsWeight > 0.005f) {
                val denseClouds = showStorm || showRain || isOvercast
                val cloudCount = if (denseClouds) 8 else 5
                val windSpeedBoost = if (showWind) 1.55f else 1f
                val cloudSlideY = (1f - cloudsWeight) * (-cloudSlideOffsetPx)
                val rawCloudTop =
                  when {
                    showStorm -> Color(0x7026354C)
                    showRain -> Color(0x6E5D7394)
                    isOvercast && isNight -> Color(0x465E7699)
                    isNight && isFrostActive -> Color(0x4293BEEB)
                    isNight -> Color(0x3CA0B8DC)
                    isOvercast && isFrostActive -> Color(0xA6D2E4F8)
                    isOvercast -> Color(0xB4DCE5F2)
                    isFrostActive -> Color(0x8EE6F3FF)
                    else -> Color(0x9EF6FAFF)
                  }
                val rawCloudShade =
                  when {
                    showStorm -> Color(0x6E141C2B)
                    showRain -> Color(0x643A4D68)
                    isNight -> Color(0x38202E47)
                    isOvercast -> Color(0x9C6E829E)
                    else -> Color(0x628FA8C6)
                  }
                val cloudTopColor = rawCloudTop.copy(alpha = rawCloudTop.alpha * cloudsWeight)
                val cloudShadeColor = rawCloudShade.copy(alpha = rawCloudShade.alpha * cloudsWeight)
                if (isOvercast && !showStorm && !showRain) {
                  val overcastVeil = if (isNight) Color(0x220E1828) else Color(0x2252647C)
                  drawRect(color = overcastVeil.copy(alpha = overcastVeil.alpha * cloudsWeight))
                }
                for (i in 0 until cloudCount) {
                  val yFrac = 0.055f + (i % 4) * 0.095f + (i / 4) * 0.045f
                  val scale = 0.78f + (i % 3) * 0.28f
                  val speed = (0.85f + (i % 3) * 0.30f) * windSpeedBoost
                  val progress = (cloudPhase * speed + i * 0.21f) % 1f
                  val cx = -cloudPadPx + progress * cloudSpanPx
                  val cy = h * yFrac + cloudSlideY
                  val puffR = cloudBasePuffPx * scale
                  val shadeY = cy + cloudShadowShiftPx * scale
                  drawGlowCircle(softGlowBitmap, Offset(cx + puffR * 0.12f, shadeY), puffR * 0.96f, cloudShadeColor)
                  drawGlowCircle(softGlowBitmap, Offset(cx + puffR * 0.95f, shadeY - puffR * 0.05f), puffR * 0.88f, cloudShadeColor)
                  drawGlowCircle(softGlowBitmap, Offset(cx, cy), puffR, cloudTopColor)
                  drawGlowCircle(softGlowBitmap, Offset(cx + puffR * 0.74f, cy - puffR * 0.22f), puffR * 0.92f, cloudTopColor)
                  drawGlowCircle(softGlowBitmap, Offset(cx + puffR * 1.44f, cy + puffR * 0.06f), puffR * 0.80f, cloudTopColor)
                }
              }

              // Giant slow blurred drifting fog cloud banks (cross-fade & slide in)
              if (fogWeight > 0.005f) {
                val windBoost = if (showWind) 1.45f else 1f
                val fogSlideY = (1f - fogWeight) * fogSlideOffsetPx
                val rawFogTint =
                  when {
                    isNight && isFrostActive -> Color(0x40A7D4FF)
                    isNight -> Color(0x38BFD2EC)
                    isFrostActive -> Color(0x64DCEFFF)
                    else -> Color(0x5CEBF2FC)
                  }
                val fogTint = rawFogTint.copy(alpha = rawFogTint.alpha * fogWeight)
                val fogTintSoft = fogTint.copy(alpha = fogTint.alpha * 0.7f)
                val rawFogVeil = if (isNight) Color(0x209DB4D4) else Color(0x2ADDE7F5)
                drawRect(color = rawFogVeil.copy(alpha = rawFogVeil.alpha * fogWeight))
                for (i in 0 until 7) {
                  val yFrac = 0.12f + i * 0.13f
                  val dir = if (i % 2 == 0) 1f else -1f
                  val rawProg = (fogPhase * windBoost * (0.7f + (i % 3) * 0.25f) + i * 0.19f) % 1f
                  val prog = if (dir > 0f) rawProg else 1f - rawProg
                  val cx = -w * 0.35f + prog * (w * 1.7f)
                  val cy = h * yFrac + fogSlideY
                  val radius = w * (0.45f + (i % 3) * 0.14f)
                  drawGlowCircle(softGlowBitmap, Offset(cx, cy), radius, fogTint)
                  drawGlowCircle(softGlowBitmap, Offset(cx + radius * 0.45f, cy + fogSecondaryYPx), radius * 0.85f, fogTintSoft)
                }
              }

              // Sweeping aerodynamic wind gust ribbons (cross-fade seamlessly)
              if (windWeight > 0.005f) {
                val windColor =
                  when {
                    isFrostActive -> Color(0x52DDF2FF)
                    isNight || showStorm || showRain -> Color(0x42D4E8FF)
                    else -> Color(0x5CEBF6FF)
                  }
                for (i in 0 until 6) {
                  val yBase = h * (0.14f + i * 0.145f)
                  val p = (windPhase + i * 0.21f) % 1f
                  val xStart = -w * 0.35f + p * (w * 1.5f)
                  val len = w * (0.30f + (i % 2) * 0.15f)
                  val wave = sin(p * PI.toFloat() * 2f + i) * windWaveAmpPx
                  val alpha = sin(p * PI.toFloat()).coerceIn(0f, 1f) * windWeight
                  val strokeW = if (i % 2 == 0) windStroke0Px else windStroke1Px
                  val segLen = hypot(len.toDouble(), wave.toDouble()).toFloat().coerceAtLeast(1f)
                  val angleDeg = (atan2(wave.toDouble(), len.toDouble()) * (180.0 / PI)).toFloat()
                  val stripH = (strokeW * 1.4f).roundToInt().coerceAtLeast(2)
                  val startOffset = Offset(xStart, yBase)
                  rotate(degrees = angleDeg, pivot = startOffset) {
                    drawImage(
                      image = windRibbonBitmap,
                      dstOffset = IntOffset(xStart.roundToInt(), (yBase - stripH * 0.5f).roundToInt()),
                      dstSize = IntSize(segLen.roundToInt().coerceAtLeast(1), stripH),
                      colorFilter = ColorFilter.tint(windColor.copy(alpha = windColor.alpha * alpha), BlendMode.Modulate),
                    )
                  }
                }
              }

              // Branching Neon Lightning Bolts + Flash for Storm (cross-fade seamlessly)
              if (stormWeight > 0.005f) {
                val boltIndex = stormPhase.toInt().coerceIn(0, boltPixelTemplates.lastIndex)
                val localT = stormPhase - boltIndex
                val rawStrike =
                  when {
                    localT in 0.16f..0.19f -> 1.0f
                    localT in 0.20f..0.22f -> 0.25f
                    localT in 0.23f..0.28f -> 0.88f
                    localT in 0.28f..0.34f -> ((0.34f - localT) / 0.06f) * 0.45f
                    else -> 0f
                  }
                val strikeIntensity = rawStrike * stormWeight

                if (strikeIntensity > 0.02f) {
                  val bolt = boltPixelTemplates[boltIndex]
                  val flashCenter = Offset(bolt.flashCenterX, h * 0.24f)
                  drawImage(
                    image = boltFlashBitmap,
                    dstOffset =
                      IntOffset(
                        (flashCenter.x - boltFlashRadiusPx).roundToInt(),
                        (flashCenter.y - boltFlashRadiusPx).roundToInt(),
                      ),
                    dstSize =
                      IntSize(
                        (boltFlashRadiusPx * 2f).roundToInt().coerceAtLeast(1),
                        (boltFlashRadiusPx * 2f).roundToInt().coerceAtLeast(1),
                      ),
                    alpha = strikeIntensity.coerceIn(0f, 1f),
                  )

                  val outerNeon = Color(0xFF4CC3FF).copy(alpha = 0.44f * strikeIntensity)
                  val midNeon = Color(0xFF9EE6FF).copy(alpha = 0.82f * strikeIntensity)
                  val coreWhite = Color.White.copy(alpha = 0.98f * strikeIntensity)

                  for ((s, e) in bolt.mainSegments) {
                    drawLine(outerNeon, s, e, strokeWidth = boltMainOuterStrokePx, cap = StrokeCap.Round)
                    drawLine(midNeon, s, e, strokeWidth = boltMainMidStrokePx, cap = StrokeCap.Round)
                    drawLine(coreWhite, s, e, strokeWidth = boltMainCoreStrokePx, cap = StrokeCap.Round)
                  }
                  val branchOuter = outerNeon.copy(alpha = outerNeon.alpha * 0.7f)
                  val branchMid = midNeon.copy(alpha = midNeon.alpha * 0.8f)
                  val branchCore = coreWhite.copy(alpha = coreWhite.alpha * 0.85f)
                  for ((s, e) in bolt.branchSegments) {
                    drawLine(branchOuter, s, e, strokeWidth = boltBranchOuterStrokePx, cap = StrokeCap.Round)
                    drawLine(branchMid, s, e, strokeWidth = boltBranchMidStrokePx, cap = StrokeCap.Round)
                    drawLine(branchCore, s, e, strokeWidth = boltBranchCoreStrokePx, cap = StrokeCap.Round)
                  }
                }
              }

              // Winter Window Frost Crystal Patterns (cross-fades smoothly)
              if (frostWeight > 0.005f) {
                val frostHalo = if (isNight) Color(0x408AD0FF) else Color(0x5264B6F7)
                val frostPrimary = if (isNight) Color(0xB8E6F6FF) else Color(0xE0FFFFFF)
                val frostFine = if (isNight) Color(0x88BCE2FF) else Color(0xAAE9F7FF)

                if (frostCornersWeight > 0.005f) {
                  val cornerColor = frostHalo.copy(alpha = 0.24f * frostCornersWeight)
                  for (c in corners) {
                    drawGlowCircle(softGlowBitmap, c, cornerGlowRadiusPx, cornerColor)
                  }
                }

                drawPath(
                  path = mainFrostPath,
                  color = frostHalo.copy(alpha = frostHalo.alpha * frostWeight),
                  style = frostHaloStroke,
                )
                drawPath(
                  path = mainFrostPath,
                  color = frostPrimary.copy(alpha = frostPrimary.alpha * frostWeight),
                  style = frostPrimaryStroke,
                )
                drawPath(
                  path = fineFrostPath,
                  color = frostFine.copy(alpha = frostFine.alpha * frostWeight),
                  style = frostFineStroke,
                )
              }
            }
          },
    )
  }
}

private fun DrawScope.drawGlowCircle(
  glowBitmap: ImageBitmap,
  center: Offset,
  radius: Float,
  color: Color,
) {
  if (radius <= 0.5f || color.alpha <= 0.002f) return
  drawImage(
    image = glowBitmap,
    dstOffset = IntOffset((center.x - radius).roundToInt(), (center.y - radius).roundToInt()),
    dstSize = IntSize((radius * 2f).roundToInt().coerceAtLeast(1), (radius * 2f).roundToInt().coerceAtLeast(1)),
    colorFilter = ColorFilter.tint(color, BlendMode.Modulate),
  )
}

private fun createRadialGlowBitmap(stops: IntArray, positions: FloatArray?): ImageBitmap {
  val size = 128
  val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
  val canvas = AndroidCanvas(bmp)
  val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
  paint.shader =
    AndroidRadialGradient(
      size / 2f,
      size / 2f,
      size / 2f,
      stops,
      positions,
      Shader.TileMode.CLAMP,
    )
  canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
  return bmp.asImageBitmap()
}

private fun createMoonDiscBitmap(): ImageBitmap {
  val size = 128
  val r = size / 2f
  val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
  val canvas = AndroidCanvas(bmp)
  val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
  paint.shader =
    AndroidRadialGradient(
      r - r * 0.28f,
      r - r * 0.28f,
      r * 1.4f,
      intArrayOf(
        0xFFFFFFFF.toInt(),
        0xFFE8EDF5.toInt(),
        0xFFB8C2D2.toInt(),
        0xFF8D98AA.toInt(),
      ),
      null,
      Shader.TileMode.CLAMP,
    )
  canvas.drawCircle(r, r, r, paint)
  return bmp.asImageBitmap()
}

private fun createVerticalFadeBitmap(): ImageBitmap {
  val w = 16
  val h = 128
  val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
  val canvas = AndroidCanvas(bmp)
  val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
  paint.shader =
    AndroidLinearGradient(
      0f,
      0f,
      0f,
      h.toFloat(),
      0xFFFFFFFF.toInt(),
      0x00FFFFFF,
      Shader.TileMode.CLAMP,
    )
  canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
  return bmp.asImageBitmap()
}

private fun createHorizontalFadeBitmap(): ImageBitmap {
  val w = 128
  val h = 8
  val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
  val canvas = AndroidCanvas(bmp)
  val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
  paint.shader =
    AndroidLinearGradient(
      0f,
      0f,
      w.toFloat(),
      0f,
      intArrayOf(0x00FFFFFF, 0xFFFFFFFF.toInt(), 0x00FFFFFF),
      floatArrayOf(0f, 0.5f, 1f),
      Shader.TileMode.CLAMP,
    )
  canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
  return bmp.asImageBitmap()
}

private fun buildFrostBranches(w: Float, h: Float): List<FrostBranch> {
  if (w <= 0f || h <= 0f) return emptyList()
  val list = ArrayList<FrostBranch>(180)
  val rng = Random(4207)

  fun addFern(origin: Offset, baseAngleDeg: Double, length: Float, depth: Int) {
    if (depth <= 0 || length < 10f) return
    val rad = baseAngleDeg * (PI / 180.0)
    val tip =
      Offset(
        origin.x + (cos(rad) * length).toFloat(),
        origin.y + (sin(rad) * length).toFloat(),
      )
    list += FrostBranch(origin, tip, isMain = depth >= 2)

    val subCount = if (depth == 3) 4 else 3
    for (i in 1..subCount) {
      val frac = i.toFloat() / (subCount + 0.5f)
      val anchor =
        Offset(
          origin.x + (tip.x - origin.x) * frac,
          origin.y + (tip.y - origin.y) * frac,
        )
      val spread = 32.0 + rng.nextDouble() * 16.0
      val subLen = length * (0.48f - frac * 0.16f)
      addFern(anchor, baseAngleDeg - spread, subLen, depth - 1)
      addFern(anchor, baseAngleDeg + spread, subLen, depth - 1)
    }
  }

  val cornerScale = w * 0.25f
  addFern(Offset(-6f, h * 0.04f), 26.0, cornerScale * 1.05f, 3)
  addFern(Offset(w * 0.03f, -6f), 64.0, cornerScale * 0.90f, 3)
  addFern(Offset(w + 6f, h * 0.05f), 152.0, cornerScale * 1.0f, 3)
  addFern(Offset(w * 0.94f, -6f), 116.0, cornerScale * 0.85f, 3)
  addFern(Offset(-6f, h * 0.86f), -28.0, cornerScale * 0.95f, 3)
  addFern(Offset(w * 0.08f, h + 6f), -68.0, cornerScale * 0.80f, 2)
  addFern(Offset(w + 6f, h * 0.84f), -152.0, cornerScale * 0.95f, 3)
  addFern(Offset(w * 0.90f, h + 6f), -114.0, cornerScale * 0.82f, 2)
  addFern(Offset(-4f, h * 0.44f), 14.0, cornerScale * 0.58f, 2)
  addFern(Offset(w + 4f, h * 0.52f), 166.0, cornerScale * 0.58f, 2)

  return list
}

private class SnowFlake(
  var xNorm: Float,
  var yNorm: Float,
  val radiusDp: Float,
  val speedNorm: Float,
  val swayAmpNorm: Float,
  val swayFreq: Float,
  var phase: Float,
  val alpha: Float,
  val layer: Int,
  val isSparkle: Boolean,
)

private class RainDrop(
  var xNorm: Float,
  var yNorm: Float,
  val lengthDp: Float,
  val speedNorm: Float,
  val alpha: Float,
  val strokeDp: Float,
)

private class RainSplash(
  var xNorm: Float,
  var yNorm: Float,
  var progress: Float,
  val speed: Float,
  val angleOffset: Float,
)

@Composable
fun WeatherForegroundFX(
  isSnowActive: Boolean,
  isRainActive: Boolean,
  isStormActive: Boolean,
  windKmh: Double? = null,
  modifier: Modifier = Modifier,
) {
  val hasRain = isRainActive || isStormActive
  val fxSpec = remember { tween<Float>(durationMillis = 800, easing = FastOutSlowInEasing) }
  val snowWeight by animateFloatAsState(if (isSnowActive) 1f else 0f, fxSpec, label = "fg_snow_w")
  val rainWeight by animateFloatAsState(if (hasRain) 1f else 0f, fxSpec, label = "fg_rain_w")

  val snowRenderActive = isSnowActive || snowWeight > 0.005f
  val rainRenderActive = hasRain || rainWeight > 0.005f
  if (!snowRenderActive && !rainRenderActive) return

  val palette = LocalLiquidPalette.current
  val isWindy = (windKmh ?: 0.0) >= 32.0

  val flakes = remember {
    val rng = Random(2026)
    val list = ArrayList<SnowFlake>(56)
    repeat(24) {
      list +=
        SnowFlake(
          xNorm = rng.nextFloat(),
          yNorm = rng.nextFloat(),
          radiusDp = 0.8f + rng.nextFloat() * 0.55f,
          speedNorm = 0.026f + rng.nextFloat() * 0.016f,
          swayAmpNorm = 0.008f + rng.nextFloat() * 0.008f,
          swayFreq = 0.8f + rng.nextFloat() * 0.6f,
          phase = rng.nextFloat() * (2f * PI.toFloat()),
          alpha = 0.34f + rng.nextFloat() * 0.16f,
          layer = 0,
          isSparkle = it % 6 == 0,
        )
    }
    repeat(20) {
      list +=
        SnowFlake(
          xNorm = rng.nextFloat(),
          yNorm = rng.nextFloat(),
          radiusDp = 1.35f + rng.nextFloat() * 0.75f,
          speedNorm = 0.044f + rng.nextFloat() * 0.022f,
          swayAmpNorm = 0.014f + rng.nextFloat() * 0.012f,
          swayFreq = 1.1f + rng.nextFloat() * 0.7f,
          phase = rng.nextFloat() * (2f * PI.toFloat()),
          alpha = 0.54f + rng.nextFloat() * 0.20f,
          layer = 1,
          isSparkle = it % 5 == 0,
        )
    }
    repeat(12) {
      list +=
        SnowFlake(
          xNorm = rng.nextFloat(),
          yNorm = rng.nextFloat(),
          radiusDp = 2.0f + rng.nextFloat() * 0.85f,
          speedNorm = 0.064f + rng.nextFloat() * 0.028f,
          swayAmpNorm = 0.018f + rng.nextFloat() * 0.014f,
          swayFreq = 1.4f + rng.nextFloat() * 0.8f,
          phase = rng.nextFloat() * (2f * PI.toFloat()),
          alpha = 0.68f + rng.nextFloat() * 0.20f,
          layer = 2,
          isSparkle = it % 4 == 0,
        )
    }
    list
  }

  val raindrops = remember {
    val rng = Random(3031)
    List(62) {
      RainDrop(
        xNorm = rng.nextFloat(),
        yNorm = rng.nextFloat(),
        lengthDp = 14f + rng.nextFloat() * 16f,
        speedNorm = 0.95f + rng.nextFloat() * 0.65f,
        alpha = 0.28f + rng.nextFloat() * 0.34f,
        strokeDp = 0.85f + rng.nextFloat() * 0.6f,
      )
    }
  }

  val splashes = remember {
    val rng = Random(4049)
    List(18) { i ->
      RainSplash(
        xNorm = 0.08f + rng.nextFloat() * 0.84f,
        yNorm = 0.12f + rng.nextFloat() * 0.76f,
        progress = i / 18f,
        speed = 1.5f + rng.nextFloat() * 1.1f,
        angleOffset = rng.nextFloat() * 0.5f,
      )
    }
  }

  var frameTick by remember { mutableLongStateOf(0L) }
  val appInForeground = LocalAppInForeground.current

  LaunchedEffect(appInForeground, snowRenderActive, rainRenderActive, isStormActive, isWindy) {
    if (!appInForeground) return@LaunchedEffect
    var lastNanos = 0L
    val rng = Random(System.nanoTime())
    val rainSpeedMult = if (isStormActive) 1.35f else 1.0f
    val rainSlant = if (isWindy || isStormActive) 0.26f else 0.13f
    val snowWindDrift = if (isWindy) 0.055f else 0.0f
    val snowSpeedMult = if (isWindy) 1.25f else 1.0f

    while (true) {
      withFrameNanos { nanos ->
        if (lastNanos != 0L) {
          val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
          if (snowRenderActive) {
            for (i in 0 until flakes.size) {
              val f = flakes[i]
              f.yNorm += f.speedNorm * snowSpeedMult * dt
              f.phase += f.swayFreq * dt
              f.xNorm += (sin(f.phase) * f.swayAmpNorm + snowWindDrift * (0.65f + f.layer * 0.25f)) * dt
              if (f.yNorm > 1.03f) {
                f.yNorm = -0.03f
                f.xNorm = 0.02f + rng.nextFloat() * 0.96f
              }
              if (f.xNorm < -0.04f) f.xNorm = 1.03f
              if (f.xNorm > 1.04f) f.xNorm = -0.03f
            }
          }
          if (rainRenderActive) {
            for (i in 0 until raindrops.size) {
              val d = raindrops[i]
              d.yNorm += d.speedNorm * rainSpeedMult * dt
              d.xNorm += d.speedNorm * rainSlant * rainSpeedMult * dt
              if (d.yNorm > 1.05f) {
                d.yNorm = -0.06f
                d.xNorm = -0.08f + rng.nextFloat() * 1.08f
              }
              if (d.xNorm > 1.06f) {
                d.xNorm -= 1.10f
              }
            }
            for (i in 0 until splashes.size) {
              val sp = splashes[i]
              sp.progress += sp.speed * dt
              if (sp.progress >= 1f) {
                sp.progress = 0f
                sp.xNorm = 0.07f + rng.nextFloat() * 0.86f
                sp.yNorm = 0.11f + rng.nextFloat() * 0.78f
              }
            }
          }
          frameTick = nanos
        }
        lastNanos = nanos
      }
    }
  }

  val density = LocalDensity.current
  val dpToPx = density.density
  val flakeRadiiPx = remember(flakes, dpToPx) { FloatArray(flakes.size) { flakes[it].radiusDp * dpToPx } }
  val rainLengthsPx = remember(raindrops, dpToPx) { FloatArray(raindrops.size) { raindrops[it].lengthDp * dpToPx } }
  val rainStrokesPx = remember(raindrops, dpToPx) { FloatArray(raindrops.size) { raindrops[it].strokeDp * dpToPx } }
  val splashRingStroke = remember(dpToPx) { Stroke(width = 0.9f * dpToPx) }
  val splashSpreadPx = 13f * dpToPx
  val splashArcLiftPx = 9f * dpToPx
  val splashDropPx = 10f * dpToPx
  val minSplashDropRadiusPx = 0.5f * dpToPx
  val sparkleStrokePx = 0.8f * dpToPx

  val flakeColor = if (palette.isDark) Color(0xFFF4F8FF) else Color(0xFFFFFFFF)
  val haloColor = if (palette.isDark) Color(0x36DCEBFF) else Color(0x4DFFFFFF)
  val rainColor = if (palette.isDark || isStormActive) Color(0xFFCDE5FF) else Color(0xFFEBF5FF)
  val slantRatio = if (isWindy || isStormActive) 0.25f else 0.14f

  Canvas(modifier = modifier.fillMaxSize()) {
    @Suppress("UNUSED_VARIABLE")
    val tick = frameTick
    val w = size.width
    val h = size.height

    if (rainWeight > 0.005f) {
      for (i in raindrops.indices) {
        val d = raindrops[i]
        val x1 = d.xNorm * w
        val y1 = d.yNorm * h
        val len = rainLengthsPx[i]
        drawLine(
          color = rainColor.copy(alpha = d.alpha * rainWeight),
          start = Offset(x1, y1),
          end = Offset(x1 + len * slantRatio, y1 + len),
          strokeWidth = rainStrokesPx[i],
          cap = StrokeCap.Round,
        )
      }

      for (i in splashes.indices) {
        val sp = splashes[i]
        val p = sp.progress
        val alpha = ((1f - p) * 0.78f).coerceIn(0f, 0.78f) * rainWeight
        if (alpha <= 0.02f) continue
        val cx = sp.xNorm * w
        val cy = sp.yNorm * h

        val ringRx = (3f + p * 12f) * dpToPx
        val ringRy = (1.1f + p * 3.8f) * dpToPx
        drawOval(
          color = rainColor.copy(alpha = alpha * 0.45f),
          topLeft = Offset(cx - ringRx, cy - ringRy),
          size = Size(ringRx * 2f, ringRy * 2f),
          style = splashRingStroke,
        )

        val dropR = ((1.35f - p * 0.65f) * dpToPx).coerceAtLeast(minSplashDropRadiusPx)
        val arcSin = sin(p * PI.toFloat())
        for (k in 0..3) {
          val dir = if (k < 2) -1f else 1f
          val mag = if (k % 2 == 0) 0.55f else 1.0f
          val dx = dir * mag * splashSpreadPx * p
          val dy = (-splashArcLiftPx * arcSin * (0.7f + mag * 0.35f)) + (p * p * splashDropPx)
          drawCircle(
            color = rainColor.copy(alpha = alpha),
            radius = dropR,
            center = Offset(cx + dx, cy + dy),
          )
        }
      }
    }

    if (snowWeight > 0.005f) {
      val haloDrawColor = haloColor.copy(alpha = haloColor.alpha * snowWeight)
      for (i in flakes.indices) {
        val f = flakes[i]
        val cx = f.xNorm * w
        val cy = f.yNorm * h
        val r = flakeRadiiPx[i]
        val center = Offset(cx, cy)
        if (f.isSparkle) {
          val arm = r * 1.9f
          val color = flakeColor.copy(alpha = f.alpha * 0.85f * snowWeight)
          drawLine(color, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = sparkleStrokePx)
          drawLine(color, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = sparkleStrokePx)
          drawCircle(color, radius = r * 0.55f, center = center)
        } else {
          if (f.layer == 2) {
            drawCircle(
              color = haloDrawColor,
              radius = r * 1.8f,
              center = center,
            )
          }
          drawCircle(
            color = flakeColor.copy(alpha = f.alpha * snowWeight),
            radius = r,
            center = center,
          )
        }
      }
    }
  }
}
