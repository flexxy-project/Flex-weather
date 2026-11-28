package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalLiquidPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val SNOWFLAKE_COS = FloatArray(3) { cos(it * 60.0 * PI / 180.0).toFloat() }
private val SNOWFLAKE_SIN = FloatArray(3) { sin(it * 60.0 * PI / 180.0).toFloat() }

@Immutable
private data class RimSnowDot(
  val xFraction: Float,
  val xJitterDp: Float,
  val yOffsetDp: Float,
  val radiusDp: Float,
  val driftX: Float,
  val fallFactor: Float,
  val clusterIndex: Int,
  val isTinySnowflake: Boolean = false,
)

@Immutable
private data class RimSnowDotPx(
  val xFraction: Float,
  val xJitterPx: Float,
  val yOffsetPx: Float,
  val radiusPx: Float,
  val driftX: Float,
  val fallFactor: Float,
  val clusterIndex: Int,
  val isTinySnowflake: Boolean,
)

/**
 * Draws crisp, randomized clusters of small white snowballs resting along the top border
 * of any glass element (card, pill, button, bottom bar) and sheds them downward on tap.
 * Apply BEFORE `.clip(...)` so snow sits naturally over the top rim without clipping.
 */
fun Modifier.snowCap(
  capId: String,
  isSnowActive: Boolean,
  isShaken: Boolean,
  snowGeneration: Long,
  onShedSnow: (String) -> Unit,
): Modifier = composed {
  val palette = LocalLiquidPalette.current
  val density = LocalDensity.current
  val latestOnShed by rememberUpdatedState(onShedSnow)

  val dots =
    remember(capId, snowGeneration) {
      val rng = Random((capId.hashCode() * 31L) xor snowGeneration)
      val list = ArrayList<RimSnowDot>(42)
      val clusterCount = 10
      for (c in 0 until clusterCount) {
        val baseX = 0.08f + (c.toFloat() / (clusterCount - 1)) * 0.84f + (rng.nextFloat() - 0.5f) * 0.06f
        val clampedX = baseX.coerceIn(0.06f, 0.94f)
        val puffs = 2 + rng.nextInt(3) // 2..4 overlapping snowballs per mini-cluster
        for (p in 0 until puffs) {
          list +=
            RimSnowDot(
              xFraction = clampedX,
              xJitterDp = (rng.nextFloat() - 0.5f) * 8.5f,
              yOffsetDp = -0.8f + (rng.nextFloat() - 0.5f) * 2.2f,
              radiusDp = 1.6f + rng.nextFloat() * 1.65f,
              driftX = (rng.nextFloat() - 0.5f) * 32f,
              fallFactor = 0.75f + rng.nextFloat() * 0.55f,
              clusterIndex = c,
            )
        }
        // Stray single snow dot near the cluster
        if (rng.nextFloat() < 0.72f) {
          list +=
            RimSnowDot(
              xFraction = (clampedX + (rng.nextFloat() - 0.5f) * 0.07f).coerceIn(0.04f, 0.96f),
              xJitterDp = (rng.nextFloat() - 0.5f) * 5f,
              yOffsetDp = -0.5f + rng.nextFloat() * 2.4f,
              radiusDp = 1.0f + rng.nextFloat() * 1.1f,
              driftX = (rng.nextFloat() - 0.5f) * 38f,
              fallFactor = 0.85f + rng.nextFloat() * 0.65f,
              clusterIndex = c,
            )
        }
        // Occasional delicate 6-ray micro-snowflake accent next to cluster (like Luma screenshot)
        if (c % 4 == 2 && rng.nextFloat() < 0.75f) {
          list +=
            RimSnowDot(
              xFraction = (clampedX + 0.03f).coerceIn(0.08f, 0.94f),
              xJitterDp = 6f,
              yOffsetDp = -1.2f,
              radiusDp = 2.6f,
              driftX = (rng.nextFloat() - 0.5f) * 26f,
              fallFactor = 0.9f,
              clusterIndex = c,
              isTinySnowflake = true,
            )
        }
      }
      list
    }

  val dotsPx =
    remember(dots, density) {
      with(density) {
        dots.map { d ->
          RimSnowDotPx(
            xFraction = d.xFraction,
            xJitterPx = d.xJitterDp.dp.toPx(),
            yOffsetPx = d.yOffsetDp.dp.toPx(),
            radiusPx = d.radiusDp.dp.toPx(),
            driftX = d.driftX,
            fallFactor = d.fallFactor,
            clusterIndex = d.clusterIndex,
            isTinySnowflake = d.isTinySnowflake,
          )
        }
      }
    }

  val shedProgress = remember(capId, snowGeneration) { Animatable(0f) }
  var hasFinishedShed by remember(capId, snowGeneration) { mutableStateOf(false) }

  LaunchedEffect(isShaken, snowGeneration) {
    if (isShaken && !hasFinishedShed) {
      shedProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
      )
      hasFinishedShed = true
    } else if (!isShaken) {
      shedProgress.snapTo(0f)
      hasFinishedShed = false
    }
  }

  val shadowColor = if (palette.isDark) Color(0x45050B16) else Color(0x28283C5A)
  val snowColor = Color.White
  val snowflakeTint = if (palette.isDark) Color(0xFFEAF3FF) else Color(0xFFD6E6FA)

  val touchModifier =
    if (isSnowActive && !isShaken) {
      this.pointerInput(capId, snowGeneration) {
        awaitPointerEventScope {
          while (true) {
            val down =
              awaitPointerEvent(pass = PointerEventPass.Initial)
                .changes
                .firstOrNull { it.pressed } ?: continue
            val downPos = down.position
            val downId = down.id
            var dragged = false
            var released = false
            while (!released && !dragged) {
              val event = awaitPointerEvent(pass = PointerEventPass.Initial)
              val change = event.changes.firstOrNull { it.id == downId } ?: break
              if ((change.position - downPos).getDistance() > viewConfiguration.touchSlop) {
                dragged = true
              } else if (!change.pressed) {
                released = true
              }
            }
            if (released && !dragged) {
              latestOnShed(capId)
            }
          }
        }
      }
    } else {
      this
    }

  touchModifier
    .drawWithContent {
      drawContent()

      if (isSnowActive && !hasFinishedShed) {
        val t = shedProgress.value
        val alphaMult = (1f - t * t).coerceIn(0f, 1f)
        if (alphaMult > 0.01f) {
          val maxDropPx = 34.dp.toPx()
          val edgeMarginPx = 4.dp.toPx()
          val clusterSpacingPx = 36.dp.toPx()
          val strokeW = 0.85.dp.toPx()
          val shadowDy = 0.7.dp.toPx()
          // Adapt cluster density cleanly to narrow pills vs wide cards
          val activeClusters = (size.width / clusterSpacingPx).toInt().coerceIn(2, 10)
          val stride = (10f / activeClusters).coerceAtLeast(1f)
          val scale = (1f - 0.4f * t).coerceAtLeast(0.45f)
          val rayColor = snowflakeTint.copy(alpha = 0.80f * alphaMult)
          val shadowAlphaColor = shadowColor.copy(alpha = shadowColor.alpha * alphaMult)
          val snowAlphaColor = snowColor.copy(alpha = 0.96f * alphaMult)

          for (i in 0 until dotsPx.size) {
            val dot = dotsPx[i]
            // Pick evenly spaced clusters for narrow buttons/pills
            val slot = (dot.clusterIndex / stride).toInt()
            if (dot.clusterIndex != (slot * stride).toInt() && activeClusters < 10) continue

            val cx = size.width * dot.xFraction + dot.xJitterPx + dot.driftX * t
            if (cx < edgeMarginPx || cx > size.width - edgeMarginPx) continue

            val cy = dot.yOffsetPx + maxDropPx * (t * t) * dot.fallFactor
            val r = dot.radiusPx * scale

            if (dot.isTinySnowflake) {
              for (rayIdx in 0 until 3) {
                val dx = SNOWFLAKE_COS[rayIdx] * r
                val dy = SNOWFLAKE_SIN[rayIdx] * r
                drawLine(
                  color = rayColor,
                  start = Offset(cx - dx, cy - dy),
                  end = Offset(cx + dx, cy + dy),
                  strokeWidth = strokeW,
                )
              }
            } else {
              drawCircle(
                color = shadowAlphaColor,
                radius = r,
                center = Offset(cx, cy + shadowDy),
              )
              drawCircle(
                color = snowAlphaColor,
                radius = r,
                center = Offset(cx, cy),
              )
            }
          }
        }
      }
    }
}
