package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalLiquidPalette

fun Modifier.minimalGlassSurface(
  shape: Shape,
  cornerRadius: Dp = 24.dp,
): Modifier = composed {
  val palette = LocalLiquidPalette.current
  val backdrop = LocalAppBackdropState.current
  val rootOffset = remember { OffsetHolder() }

  val glassBrush =
    remember(palette) {
      Brush.linearGradient(
        colors = listOf(palette.glassTop, palette.glassMid, palette.glassBottom),
      )
    }
  val borderColor = remember(palette.glassBorder, palette.isDark) {
    palette.glassBorder.copy(alpha = if (palette.isDark) 0.36f else 0.78f)
  }

  this
    .onGloballyPositioned { coords ->
      if (coords.isAttached) {
        rootOffset.value = coords.positionInRoot()
      }
    }
    .clip(shape)
    .drawWithCache {
      val rPx = cornerRadius.toPx()
      val cr = CornerRadius(rPx, rPx)
      val strokeOffsetPx = 0.8.dp.toPx()
      val topLeft = Offset(strokeOffsetPx, strokeOffsetPx)
      val strokeSize =
        Size(
          (size.width - strokeOffsetPx * 2f).coerceAtLeast(1f),
          (size.height - strokeOffsetPx * 2f).coerceAtLeast(1f),
        )
      val strokeStyle = Stroke(width = 0.85.dp.toPx())
      val invScale = 1f / backdrop.bgBlurScale

      onDrawWithContent {
        if (backdrop.enabled && backdrop.bgReady && backdrop.bgBlurLayer != null) {
          val off = rootOffset.value
          translate(left = -off.x, top = -off.y) {
            scale(scaleX = invScale, scaleY = invScale, pivot = Offset.Zero) {
              drawLayer(backdrop.bgBlurLayer)
            }
          }
        }
        drawRect(brush = glassBrush)
        drawContent()
        drawRoundRect(
          color = borderColor,
          topLeft = topLeft,
          size = strokeSize,
          cornerRadius = cr,
          style = strokeStyle,
        )
      }
    }
    .border(width = 0.9.dp, color = palette.glassOuterBorder, shape = shape)
}

@Composable
fun LiquidGlassCard(
  cardId: String,
  isSnowActive: Boolean,
  isShaken: Boolean,
  snowGeneration: Long,
  onShedSnow: (String) -> Unit,
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 32.dp,
  contentPadding: PaddingValues = PaddingValues(18.dp),
  content: @Composable BoxScope.() -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val backdrop = LocalAppBackdropState.current
  val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
  val rootOffset = remember { OffsetHolder() }

  val cardBrush =
    remember(palette) {
      Brush.linearGradient(
        colors = listOf(palette.glassTop, palette.glassMid, palette.glassBottom),
      )
    }
  val specularStrokeColor =
    remember(palette.glassBorder, palette.isDark) {
      palette.glassBorder.copy(alpha = if (palette.isDark) 0.42f else 0.86f)
    }

  val shadowColor =
    if (palette.isDark) Color(0x66000000) else Color(0x281D3557)

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .onGloballyPositioned { coords ->
          if (coords.isAttached) {
            rootOffset.value = coords.positionInRoot()
          }
        }
        .snowCap(
          capId = cardId,
          isSnowActive = isSnowActive,
          isShaken = isShaken,
          snowGeneration = snowGeneration,
          onShedSnow = onShedSnow,
        )
        .shadow(
          elevation = if (palette.isDark) 14.dp else 10.dp,
          shape = shape,
          ambientColor = shadowColor,
          spotColor = shadowColor,
          clip = false,
        )
        .clip(shape)
        .background(Color.Transparent)
        .drawWithCache {
          val rPx = cornerRadius.toPx()
          val innerRPx = (cornerRadius - 1.dp).toPx()
          val outerCorner = CornerRadius(rPx, rPx)
          val innerCorner = CornerRadius(innerRPx, innerRPx)
          val strokePx = 1.dp.toPx()
          val innerTopLeft = Offset(strokePx, strokePx)
          val innerSize =
            Size(
              (size.width - strokePx * 2f).coerceAtLeast(1f),
              (size.height - strokePx * 2f).coerceAtLeast(1f),
            )
          val innerStroke = Stroke(width = strokePx)
          val sheenBrush =
            Brush.radialGradient(
              colors = listOf(palette.glassHighlight, Color.Transparent),
              center = Offset(size.width * 0.14f, 0f),
              radius = (size.maxDimension * 0.85f).coerceAtLeast(1f),
            )
          val invScale = 1f / backdrop.bgBlurScale

          onDrawWithContent {
            // Downscaled blurred background of Weather FX upscaled cleanly to card coordinates
            if (backdrop.enabled && backdrop.bgReady && backdrop.bgBlurLayer != null) {
              val off = rootOffset.value
              translate(left = -off.x, top = -off.y) {
                scale(scaleX = invScale, scaleY = invScale, pivot = Offset.Zero) {
                  drawLayer(backdrop.bgBlurLayer)
                }
              }
            }

            // Translucent liquid glass surface tint
            drawRect(brush = cardBrush)

            // Soft top-left specular sheen
            drawRoundRect(
              brush = sheenBrush,
              cornerRadius = outerCorner,
            )

            drawContent()

            // Inner bright specular bevel stroke so glass contour pops on any sky
            drawRoundRect(
              color = specularStrokeColor,
              topLeft = innerTopLeft,
              size = innerSize,
              cornerRadius = innerCorner,
              style = innerStroke,
            )
          }
        }
        .border(width = 1.dp, color = palette.glassOuterBorder, shape = shape)
        .padding(contentPadding),
    content = content,
  )
}
