package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalLiquidPalette
import kotlin.math.abs

private data class BackdropGlassElement(
  val backdrop: AppBackdropState,
  val cornerRadius: Dp,
  val cardBrush: Brush,
  val fallbackBrush: Brush,
  val borderColor: Color,
  val borderWidthDp: Dp,
  val showSheen: Boolean,
  val sheenColor: Color,
) : ModifierNodeElement<BackdropGlassNode>() {
  override fun create(): BackdropGlassNode =
    BackdropGlassNode(
      backdrop = backdrop,
      cornerRadius = cornerRadius,
      cardBrush = cardBrush,
      fallbackBrush = fallbackBrush,
      borderColor = borderColor,
      borderWidthDp = borderWidthDp,
      showSheen = showSheen,
      sheenColor = sheenColor,
    )

  override fun update(node: BackdropGlassNode) {
    val changed =
      node.backdrop !== backdrop ||
        node.cornerRadius != cornerRadius ||
        node.cardBrush != cardBrush ||
        node.fallbackBrush != fallbackBrush ||
        node.borderColor != borderColor ||
        node.borderWidthDp != borderWidthDp ||
        node.showSheen != showSheen ||
        node.sheenColor != sheenColor
    node.backdrop = backdrop
    node.cornerRadius = cornerRadius
    node.cardBrush = cardBrush
    node.fallbackBrush = fallbackBrush
    node.borderColor = borderColor
    node.borderWidthDp = borderWidthDp
    node.showSheen = showSheen
    node.sheenColor = sheenColor
    if (changed) {
      node.invalidateCachedBrushes()
      node.invalidateDraw()
    }
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "backdropGlassSurface"
  }
}

private class BackdropGlassNode(
  var backdrop: AppBackdropState,
  var cornerRadius: Dp,
  var cardBrush: Brush,
  var fallbackBrush: Brush,
  var borderColor: Color,
  var borderWidthDp: Dp,
  var showSheen: Boolean,
  var sheenColor: Color,
) : Modifier.Node(),
  DrawModifierNode,
  LayoutAwareModifierNode,
  GlobalPositionAwareModifierNode {

  private var rootOffset: Offset = Offset.Zero
  private var hasRootOffset: Boolean = false

  private var cachedSize: Size = Size.Unspecified
  private var cachedSheenColor: Color = Color.Unspecified
  private var cachedSheenBrush: Brush? = null

  fun invalidateCachedBrushes() {
    cachedSize = Size.Unspecified
    cachedSheenBrush = null
  }

  override fun onDetach() {
    hasRootOffset = false
  }

  override fun onPlaced(coordinates: LayoutCoordinates) {
    updateOffset(coordinates)
  }

  override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
    updateOffset(coordinates)
  }

  private fun updateOffset(coordinates: LayoutCoordinates) {
    if (!coordinates.isAttached) return
    val pos = coordinates.positionInRoot()
    if (!hasRootOffset || abs(pos.x - rootOffset.x) > 0.25f || abs(pos.y - rootOffset.y) > 0.25f) {
      rootOffset = pos
      hasRootOffset = true
      invalidateDraw()
    }
  }

  override fun ContentDrawScope.draw() {
    val bgReady = backdrop.bgReady
    @Suppress("UNUSED_VARIABLE")
    val blurVer = backdrop.bgBlurVersion
    val blurLayer = backdrop.bgBlurLayer

    if (
      backdrop.enabled &&
      bgReady &&
      blurLayer != null &&
      hasRootOffset &&
      size.width >= 1f &&
      size.height >= 1f
    ) {
      val invScale = 1f / backdrop.bgBlurScale
      val off = rootOffset
      translate(left = -off.x, top = -off.y) {
        scale(scaleX = invScale, scaleY = invScale, pivot = Offset.Zero) {
          drawLayer(blurLayer)
        }
      }
      drawRect(brush = cardBrush)
    } else {
      drawRect(brush = fallbackBrush)
    }

    val rPx = cornerRadius.toPx()
    if (showSheen) {
      val sheen =
        if (cachedSheenBrush != null && cachedSize == size && cachedSheenColor == sheenColor) {
          cachedSheenBrush!!
        } else {
          Brush.radialGradient(
            colors = listOf(sheenColor, Color.Transparent),
            center = Offset(size.width * 0.14f, 0f),
            radius = (size.maxDimension * 0.85f).coerceAtLeast(1f),
          ).also {
            cachedSize = size
            cachedSheenColor = sheenColor
            cachedSheenBrush = it
          }
        }
      drawRoundRect(
        brush = sheen,
        cornerRadius = CornerRadius(rPx, rPx),
      )
    }

    drawContent()

    val strokePx = borderWidthDp.toPx()
    val innerRPx = (rPx - strokePx).coerceAtLeast(0f)
    drawRoundRect(
      color = borderColor,
      topLeft = Offset(strokePx, strokePx),
      size =
        Size(
          (size.width - strokePx * 2f).coerceAtLeast(1f),
          (size.height - strokePx * 2f).coerceAtLeast(1f),
        ),
      cornerRadius = CornerRadius(innerRPx, innerRPx),
      style = Stroke(width = strokePx),
    )
  }
}

fun Modifier.minimalGlassSurface(
  shape: Shape,
  cornerRadius: Dp = 24.dp,
): Modifier = composed {
  val palette = LocalLiquidPalette.current
  val backdrop = LocalAppBackdropState.current

  val glassBrush =
    remember(palette) {
      Brush.linearGradient(
        colors = listOf(palette.glassTop, palette.glassMid, palette.glassBottom),
      )
    }
  val fallbackBrush =
    remember(palette) {
      if (palette.isDark) {
        Brush.linearGradient(
          colors = listOf(Color(0xAD1D2C47), Color(0x9C152238), Color(0xAD233759)),
        )
      } else {
        Brush.linearGradient(
          colors = listOf(Color(0xD6FFFFFF), Color(0xBAEAF2FC), Color(0xABD4E6FA)),
        )
      }
    }
  val borderColor = remember(palette.glassBorder, palette.isDark) {
    palette.glassBorder.copy(alpha = if (palette.isDark) 0.36f else 0.78f)
  }

  this
    .clip(shape)
    .then(
      BackdropGlassElement(
        backdrop = backdrop,
        cornerRadius = cornerRadius,
        cardBrush = glassBrush,
        fallbackBrush = fallbackBrush,
        borderColor = borderColor,
        borderWidthDp = 0.85.dp,
        showSheen = false,
        sheenColor = Color.Transparent,
      ),
    )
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
  onClick: (() -> Unit)? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val backdrop = LocalAppBackdropState.current
  val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

  val cardBrush =
    remember(palette) {
      Brush.linearGradient(
        colors = listOf(palette.glassTop, palette.glassMid, palette.glassBottom),
      )
    }
  val fallbackBrush =
    remember(palette) {
      if (palette.isDark) {
        Brush.linearGradient(
          colors = listOf(Color(0xB41C2B46), Color(0xA4121D32), Color(0xB2243B60)),
        )
      } else {
        Brush.linearGradient(
          colors = listOf(Color(0xD8FFFFFF), Color(0xBCEAF2FC), Color(0xB0D2E4FA)),
        )
      }
    }
  val specularStrokeColor =
    remember(palette.glassBorder, palette.isDark) {
      palette.glassBorder.copy(alpha = if (palette.isDark) 0.42f else 0.86f)
    }

  val shadowColor =
    if (palette.isDark) Color(0x66000000) else Color(0x281D3557)

  val baseModifier =
    modifier
      .fillMaxWidth()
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
      .let { m -> if (onClick != null) m.clickable(onClick = onClick) else m }
      .then(
        BackdropGlassElement(
          backdrop = backdrop,
          cornerRadius = cornerRadius,
          cardBrush = cardBrush,
          fallbackBrush = fallbackBrush,
          borderColor = specularStrokeColor,
          borderWidthDp = 1.dp,
          showSheen = true,
          sheenColor = palette.glassHighlight,
        ),
      )
      .border(width = 1.dp, color = palette.glassOuterBorder, shape = shape)
      .padding(contentPadding)

  Box(
    modifier = baseModifier,
    content = content,
  )
}
