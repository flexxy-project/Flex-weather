package com.example.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import org.intellij.lang.annotations.Language

val LocalAppInForeground = staticCompositionLocalOf { true }

@Stable
class AppBackdropState(
  val enabled: Boolean,
  val bgLayer: GraphicsLayer?,
  val bgBlurLayer: GraphicsLayer?,
  val screensLayer: GraphicsLayer?,
  val bgBlurScale: Float = 0.25f,
) {
  var bgReady by mutableStateOf(false)
  var screensReady by mutableStateOf(false)
  var bgBlurVersion by mutableIntStateOf(0)
  var screensVersion by mutableIntStateOf(0)
  var resumeNonce by mutableIntStateOf(0)
}

val LocalAppBackdropState =
  staticCompositionLocalOf {
    AppBackdropState(
      enabled = false,
      bgLayer = null,
      bgBlurLayer = null,
      screensLayer = null,
    )
  }

fun isRealBackdropEffectsSupported(isInspection: Boolean): Boolean {
  if (isInspection) return false
  if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return false
  return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

fun isAgslLiquidShaderSupported(isInspection: Boolean): Boolean {
  if (!isRealBackdropEffectsSupported(isInspection)) return false
  return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}

@Composable
fun rememberAppBackdropState(): AppBackdropState {
  val isInspection = LocalInspectionMode.current
  val supported = remember(isInspection) { isRealBackdropEffectsSupported(isInspection) }
  if (!supported) {
    return remember {
      AppBackdropState(
        enabled = false,
        bgLayer = null,
        bgBlurLayer = null,
        screensLayer = null,
      )
    }
  }
  val bgLayer = rememberGraphicsLayer()
  val bgBlurLayer = rememberGraphicsLayer()
  val screensLayer = rememberGraphicsLayer()
  return remember(bgLayer, bgBlurLayer, screensLayer) {
    AppBackdropState(
      enabled = true,
      bgLayer = bgLayer,
      bgBlurLayer = bgBlurLayer,
      screensLayer = screensLayer,
    )
  }
}

fun createMinimalCardBlurEffect(radiusPx: Float): RenderEffect {
  return BlurEffect(
    radiusX = radiusPx,
    radiusY = radiusPx,
    edgeTreatment = TileMode.Clamp,
  )
}

@Language("AGSL")
private const val LIQUID_GLASS_BAR_AGSL =
  """
  uniform shader content;
  uniform float2 iResolution;
  uniform float pillRadius;
  uniform float activeX;
  uniform float activeWidth;
  uniform float isDark;

  float sdRoundedBox(float2 p, float2 b, float r) {
      float2 q = abs(p) - b + r;
      return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
  }

  half4 main(float2 fragCoord) {
      float2 halfSize = max(iResolution * 0.5, float2(1.0));
      float2 p = fragCoord - halfSize;
      float rPill = min(pillRadius, min(halfSize.x, halfSize.y));
      float d = sdRoundedBox(p, halfSize, rPill);

      float edgeDist = max(-d, 0.0);
      float bevelWidth = clamp(halfSize.y * 0.68, 12.0, 44.0);
      float edgeFactor = 1.0 - smoothstep(0.0, bevelWidth, edgeDist);

      float eps = 1.5;
      float nx = sdRoundedBox(p + float2(eps, 0.0), halfSize, rPill)
               - sdRoundedBox(p - float2(eps, 0.0), halfSize, rPill);
      float ny = sdRoundedBox(p + float2(0.0, eps), halfSize, rPill)
               - sdRoundedBox(p - float2(0.0, eps), halfSize, rPill);
      float2 normal = normalize(float2(nx, ny) + float2(0.0001));

      // Curved glass rim refraction (bends underlying switches/text smoothly around edges)
      float2 refractOffset = -normal * (edgeFactor * edgeFactor * 18.0);

      // Active tab lens bubble refraction
      float2 bHalf = float2(max(activeWidth * 0.5, 12.0), max(halfSize.y - 6.0, 12.0));
      float2 bubbleCenter = float2(activeX + activeWidth * 0.5, halfSize.y);
      float2 bp = fragCoord - bubbleCenter;
      float bd = sdRoundedBox(bp, bHalf, min(bHalf.x, bHalf.y));
      float insideBubble = 1.0 - smoothstep(-2.5, 2.0, bd);
      float bubbleEdge = 1.0 - smoothstep(0.0, 20.0, max(-bd, 0.0));
      float2 bubbleNormal = normalize(bp + float2(0.0001));
      float2 bubbleRefract = -bubbleNormal * (bubbleEdge * 7.0 * insideBubble);

      float2 samplePos = fragCoord + refractOffset + bubbleRefract;

      // Optical chromatic dispersion along the bevel rim & active bubble
      float disp = (edgeFactor * edgeFactor * 3.6) + (bubbleEdge * insideBubble * 1.6);
      float2 maxCoord = max(iResolution - float2(1.0), float2(1.0));
      float2 rCoord = clamp(samplePos + normal * disp, float2(0.0), maxCoord);
      float2 gCoord = clamp(samplePos, float2(0.0), maxCoord);
      float2 bCoord = clamp(samplePos - normal * disp, float2(0.0), maxCoord);

      half r = content.eval(rCoord).r;
      half g = content.eval(gCoord).g;
      half b = content.eval(bCoord).b;
      half3 refracted = half3(r, g, b);

      // Subtle frosted liquid glass tint
      half3 glassTint = isDark > 0.5 ? half3(0.08, 0.13, 0.22) : half3(0.95, 0.97, 1.0);
      half tintMix = isDark > 0.5 ? 0.34h : 0.44h;
      half3 col = mix(refracted, glassTint, tintMix);

      // Iridescent cyan / lavender prismatic highlight on curved rim
      half3 rimCyan = half3(0.52, 0.85, 1.0);
      half3 rimViolet = half3(0.84, 0.72, 1.0);
      half3 rimTint = mix(rimCyan, rimViolet, half(0.5 + 0.5 * normal.x));
      col += rimTint * half(edgeFactor * edgeFactor * (isDark > 0.5 ? 0.22 : 0.30));

      // Top glossy specular reflection
      float topSpecular = smoothstep(0.0, -0.82, normal.y) * edgeFactor * edgeFactor;
      col += half3(0.96, 0.99, 1.0) * half(topSpecular * (isDark > 0.5 ? 0.24 : 0.34));

      // Active lens subtle frost tint & bevel glint
      half3 bubbleTint = isDark > 0.5 ? half3(0.24, 0.36, 0.56) : half3(0.75, 0.81, 0.89);
      col = mix(col, bubbleTint, half(insideBubble * (isDark > 0.5 ? 0.24 : 0.26)));
      col += rimTint * half(bubbleEdge * insideBubble * 0.20);

      return half4(clamp(col, 0.0, 1.0), 1.0);
  }
  """

class LiquidBarEffectController(private val useAgsl: Boolean) {
  private val runtimeShader: Any? =
    if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      runCatching { RuntimeShader(LIQUID_GLASS_BAR_AGSL) }.getOrNull()
    } else {
      null
    }

  private var cachedBlurPx: Float = -1f
  private var cachedBlurEffect: Any? = null

  private var lastBlurPx: Float = -1f
  private var lastWidthPx: Float = -1f
  private var lastHeightPx: Float = -1f
  private var lastPillRadiusPx: Float = -1f
  private var lastActiveX: Float = -1f
  private var lastActiveWidth: Float = -1f
  private var lastIsDark: Boolean? = null
  private var lastResult: RenderEffect? = null

  fun buildRenderEffect(
    blurPx: Float,
    widthPx: Float,
    heightPx: Float,
    pillRadiusPx: Float,
    activeX: Float,
    activeWidth: Float,
    isDark: Boolean,
  ): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val clampedBlur = blurPx.coerceAtLeast(1f)
    val clampedW = widthPx.coerceAtLeast(1f)
    val clampedH = heightPx.coerceAtLeast(1f)
    if (
      lastResult != null &&
      lastBlurPx == clampedBlur &&
      lastWidthPx == clampedW &&
      lastHeightPx == clampedH &&
      lastPillRadiusPx == pillRadiusPx &&
      kotlin.math.abs(lastActiveX - activeX) < 0.25f &&
      kotlin.math.abs(lastActiveWidth - activeWidth) < 0.25f &&
      lastIsDark == isDark
    ) {
      return lastResult
    }

    val blur =
      if (cachedBlurEffect != null && cachedBlurPx == clampedBlur) {
        cachedBlurEffect as AndroidRenderEffect
      } else {
        runCatching {
          AndroidRenderEffect.createBlurEffect(
            clampedBlur,
            clampedBlur,
            Shader.TileMode.CLAMP,
          )
        }.getOrNull()?.also {
          cachedBlurPx = clampedBlur
          cachedBlurEffect = it
        } ?: return null
      }

    val shader = runtimeShader
    val effect =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader is RuntimeShader) {
        runCatching {
          shader.setFloatUniform("iResolution", clampedW, clampedH)
          shader.setFloatUniform("pillRadius", pillRadiusPx)
          shader.setFloatUniform("activeX", activeX)
          shader.setFloatUniform("activeWidth", activeWidth)
          shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
          val shaderEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
          AndroidRenderEffect.createChainEffect(shaderEffect, blur).asComposeRenderEffect()
        }.getOrElse { blur.asComposeRenderEffect() }
      } else {
        blur.asComposeRenderEffect()
      }

    lastBlurPx = clampedBlur
    lastWidthPx = clampedW
    lastHeightPx = clampedH
    lastPillRadiusPx = pillRadiusPx
    lastActiveX = activeX
    lastActiveWidth = activeWidth
    lastIsDark = isDark
    lastResult = effect
    return effect
  }
}
