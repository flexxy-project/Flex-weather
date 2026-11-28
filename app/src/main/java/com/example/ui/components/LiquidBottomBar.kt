package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.model.MainTab
import com.example.ui.theme.LocalLiquidPalette
import kotlin.math.abs
import kotlin.math.roundToInt

private data class LiquidBarBackdropElement(
  val backdrop: AppBackdropState,
  val pillBackdropLayer: GraphicsLayer?,
  val effectController: LiquidBarEffectController?,
  val activeListState: LazyListState?,
  val blurPx: Float,
  val pillRadiusPx: Float,
  val activeXPx: Float,
  val activeWidthPx: Float,
  val isDark: Boolean,
  val fallbackGlassBrush: Brush,
  val chromaticBorderBrush: Brush,
  val strokeOffsetPx: Float,
  val strokeWidthPx: Float,
) : ModifierNodeElement<LiquidBarBackdropNode>() {
  override fun create(): LiquidBarBackdropNode =
    LiquidBarBackdropNode(
      backdrop = backdrop,
      pillBackdropLayer = pillBackdropLayer,
      effectController = effectController,
      activeListState = activeListState,
      blurPx = blurPx,
      pillRadiusPx = pillRadiusPx,
      activeXPx = activeXPx,
      activeWidthPx = activeWidthPx,
      isDark = isDark,
      fallbackGlassBrush = fallbackGlassBrush,
      chromaticBorderBrush = chromaticBorderBrush,
      strokeOffsetPx = strokeOffsetPx,
      strokeWidthPx = strokeWidthPx,
    )

  override fun update(node: LiquidBarBackdropNode) {
    val changed =
      node.backdrop !== backdrop ||
        node.pillBackdropLayer !== pillBackdropLayer ||
        node.effectController !== effectController ||
        node.activeListState !== activeListState ||
        node.blurPx != blurPx ||
        node.pillRadiusPx != pillRadiusPx ||
        abs(node.activeXPx - activeXPx) >= 0.25f ||
        abs(node.activeWidthPx - activeWidthPx) >= 0.25f ||
        node.isDark != isDark ||
        node.fallbackGlassBrush != fallbackGlassBrush ||
        node.chromaticBorderBrush != chromaticBorderBrush ||
        node.strokeOffsetPx != strokeOffsetPx ||
        node.strokeWidthPx != strokeWidthPx
    node.backdrop = backdrop
    node.pillBackdropLayer = pillBackdropLayer
    node.effectController = effectController
    node.activeListState = activeListState
    node.blurPx = blurPx
    node.pillRadiusPx = pillRadiusPx
    node.activeXPx = activeXPx
    node.activeWidthPx = activeWidthPx
    node.isDark = isDark
    node.fallbackGlassBrush = fallbackGlassBrush
    node.chromaticBorderBrush = chromaticBorderBrush
    node.strokeOffsetPx = strokeOffsetPx
    node.strokeWidthPx = strokeWidthPx
    if (changed) {
      node.invalidateDraw()
    }
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "liquidBarBackdrop"
  }
}

private class LiquidBarBackdropNode(
  var backdrop: AppBackdropState,
  var pillBackdropLayer: GraphicsLayer?,
  var effectController: LiquidBarEffectController?,
  var activeListState: LazyListState?,
  var blurPx: Float,
  var pillRadiusPx: Float,
  var activeXPx: Float,
  var activeWidthPx: Float,
  var isDark: Boolean,
  var fallbackGlassBrush: Brush,
  var chromaticBorderBrush: Brush,
  var strokeOffsetPx: Float,
  var strokeWidthPx: Float,
) : Modifier.Node(),
  DrawModifierNode,
  LayoutAwareModifierNode,
  GlobalPositionAwareModifierNode {

  private var rootOffset: Offset = Offset.Zero
  private var hasRootOffset: Boolean = false
  private var lastAppliedEffect: RenderEffect? = null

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
    // Synchronously observe scroll, background updates, tab crossfades, and readiness
    val list = activeListState
    @Suppress("UNUSED_VARIABLE")
    val scrollIndex = list?.firstVisibleItemIndex ?: 0
    @Suppress("UNUSED_VARIABLE")
    val scrollOffset = list?.firstVisibleItemScrollOffset ?: 0
    @Suppress("UNUSED_VARIABLE")
    val blurVer = backdrop.bgBlurVersion
    @Suppress("UNUSED_VARIABLE")
    val screensVer = backdrop.screensVersion
    val bgReady = backdrop.bgReady
    val screensReady = backdrop.screensReady

    val layer = pillBackdropLayer
    val controller = effectController
    val bgLayer = backdrop.bgLayer
    val screensLayer = backdrop.screensLayer

    if (
      backdrop.enabled &&
      layer != null &&
      controller != null &&
      bgLayer != null &&
      bgReady &&
      hasRootOffset &&
      size.width >= 2f &&
      size.height >= 2f
    ) {
      val effect =
        controller.buildRenderEffect(
          blurPx = blurPx,
          widthPx = size.width,
          heightPx = size.height,
          pillRadiusPx = pillRadiusPx,
          activeX = activeXPx,
          activeWidth = activeWidthPx,
          isDark = isDark,
        )
      if (lastAppliedEffect !== effect) {
        layer.renderEffect = effect
        lastAppliedEffect = effect
      }
      val off = rootOffset
      val layerSize =
        IntSize(
          size.width.roundToInt().coerceAtLeast(1),
          size.height.roundToInt().coerceAtLeast(1),
        )
      layer.record(size = layerSize) {
        clipRect(0f, 0f, size.width, size.height) {
          translate(left = -off.x, top = -off.y) {
            drawLayer(bgLayer)
            if (screensReady && screensLayer != null) {
              drawLayer(screensLayer)
            }
          }
        }
      }
      drawLayer(layer)
    } else {
      drawRect(brush = fallbackGlassBrush)
    }

    drawContent()

    drawRoundRect(
      brush = chromaticBorderBrush,
      topLeft = Offset(strokeOffsetPx, strokeOffsetPx),
      size =
        Size(
          (size.width - strokeOffsetPx * 2f).coerceAtLeast(1f),
          (size.height - strokeOffsetPx * 2f).coerceAtLeast(1f),
        ),
      cornerRadius = CornerRadius(pillRadiusPx, pillRadiusPx),
      style = Stroke(width = strokeWidthPx),
    )
  }
}

@Composable
fun LiquidBottomBar(
  activeTab: MainTab,
  onSelectTab: (MainTab) -> Unit,
  isSnowActive: Boolean = false,
  shakenCardIds: Set<String> = emptySet(),
  snowGeneration: Long = 1L,
  onShedSnow: (String) -> Unit = {},
  modifier: Modifier = Modifier,
  activeListState: LazyListState? = null,
) {
  val palette = LocalLiquidPalette.current
  val backdrop = LocalAppBackdropState.current
  val isInspection = LocalInspectionMode.current
  val density = LocalDensity.current
  val tabs = MainTab.entries
  val selectedIndex = tabs.indexOf(activeTab).coerceAtLeast(0)
  val pillShape = remember { RoundedCornerShape(99.dp) }
  val bubbleShape = remember { RoundedCornerShape(28.dp) }

  val pillBackdropLayer = if (backdrop.enabled) rememberGraphicsLayer() else null
  val effectController =
    remember(backdrop.enabled, isInspection) {
      if (backdrop.enabled) LiquidBarEffectController(isAgslLiquidShaderSupported(isInspection)) else null
    }

  val fallbackGlassBrush =
    remember(palette) {
      if (palette.isDark) {
        Brush.linearGradient(
          listOf(Color(0xC21C2B46), Color(0xB4121D32), Color(0xC0243B60)),
        )
      } else {
        Brush.linearGradient(
          listOf(Color(0xDEFFFFFF), Color(0xCCEAF2FC), Color(0xBED2E4FA)),
        )
      }
    }
  val bubbleBgBrush =
    remember(palette.isDark) {
      Brush.verticalGradient(
        if (palette.isDark) {
          listOf(Color(0x46FFFFFF), Color(0x286DA8F8), Color(0x30A6C8FF))
        } else {
          listOf(Color(0x98D2DCEB), Color(0xB8C3CFE0), Color(0x88DCE6F5))
        },
      )
    }
  val bubbleBorderBrush =
    remember(palette.isDark) {
      Brush.linearGradient(
        if (palette.isDark) {
          listOf(Color(0x66A8E4FF), Color(0x44FFFFFF), Color(0x55C8BAFF))
        } else {
          listOf(Color(0xE8FFFFFF), Color(0xAA88D4FF), Color(0xD8FFFFFF))
        },
      )
    }

  val chromaticBorderBrush =
    remember(palette.isDark) {
      if (palette.isDark) {
        Brush.linearGradient(
          colors =
            listOf(
              Color(0x8874D4FF),
              Color(0x66FFFFFF),
              Color(0x88C8B4FF),
              Color(0x6680D8FF),
            ),
        )
      } else {
        Brush.linearGradient(
          colors =
            listOf(
              Color(0xD887DAFF),
              Color(0xFAFFFFFF),
              Color(0xCCD5C6FF),
              Color(0xDC98DEFF),
            ),
        )
      }
    }

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    BoxWithConstraints(
      modifier =
        Modifier
          .widthIn(max = 380.dp)
          .fillMaxWidth()
          .height(66.dp)
          .snowCap(
            capId = "bottom_bar",
            isSnowActive = isSnowActive,
            isShaken = "bottom_bar" in shakenCardIds,
            snowGeneration = snowGeneration,
            onShedSnow = onShedSnow,
          )
          .shadow(
            elevation = if (palette.isDark) 20.dp else 14.dp,
            shape = pillShape,
            ambientColor = if (palette.isDark) Color(0x88000000) else Color(0x361E3557),
            spotColor = if (palette.isDark) Color(0x88000000) else Color(0x361E3557),
          )
          .clip(pillShape),
    ) {
      val padPx = with(density) { 5.dp.toPx() }
      val blurPx = with(density) { 9.dp.toPx() }
      val pillRadiusPx = with(density) { 33.dp.toPx() }
      val strokeOffsetPx = with(density) { 0.8.dp.toPx() }
      val strokeWidthPx = with(density) { 1.35.dp.toPx() }
      val itemWidth = (maxWidth - 10.dp) / tabs.size
      val indicatorOffset by
        animateDpAsState(
          targetValue = itemWidth * selectedIndex,
          animationSpec =
            spring(
              dampingRatio = 0.78f,
              stiffness = Spring.StiffnessMediumLow,
            ),
          label = "tab_indicator_offset",
        )
      val activeXPx = with(density) { indicatorOffset.toPx() } + padPx
      val activeWidthPx = with(density) { itemWidth.toPx() }

      // Backdrop blur + Liquid Glass lens distortion + chromatic rim pass
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .then(
              LiquidBarBackdropElement(
                backdrop = backdrop,
                pillBackdropLayer = pillBackdropLayer,
                effectController = effectController,
                activeListState = activeListState,
                blurPx = blurPx,
                pillRadiusPx = pillRadiusPx,
                activeXPx = activeXPx,
                activeWidthPx = activeWidthPx,
                isDark = palette.isDark,
                fallbackGlassBrush = fallbackGlassBrush,
                chromaticBorderBrush = chromaticBorderBrush,
                strokeOffsetPx = strokeOffsetPx,
                strokeWidthPx = strokeWidthPx,
              ),
            )
            .border(0.75.dp, palette.glassOuterBorder, pillShape)
            .padding(5.dp),
      ) {
        // Sliding elevated liquid glass lens bubble
        Box(
          modifier =
            Modifier
              .offset(x = indicatorOffset)
              .width(itemWidth)
              .fillMaxHeight()
              .clip(bubbleShape)
              .background(bubbleBgBrush)
              .border(
                width = 1.dp,
                brush = bubbleBorderBrush,
                shape = bubbleShape,
              ),
        )

        Row(
          modifier = Modifier.fillMaxSize(),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          tabs.forEach { tab ->
            val isSelected = tab == activeTab
            val tint =
              if (isSelected) {
                palette.accent
              } else if (palette.isDark) {
                Color(0xFFD5DFEE)
              } else {
                Color(0xFF2F3E54)
              }
            val iconVector =
              when (tab) {
                MainTab.WEATHER -> Icons.Rounded.WbSunny
                MainTab.EVENTS -> Icons.Rounded.AutoAwesome
                MainTab.SETTINGS -> Icons.Rounded.Tune
              }

            Column(
              modifier =
                Modifier
                  .weight(1f)
                  .fillMaxHeight()
                  .minimumInteractiveComponentSize()
                  .clip(CircleShape)
                  .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onSelectTab(tab) },
                  )
                  .testTag("tab_${tab.name.lowercase()}"),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Text(
                text = tab.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color = tint,
                maxLines = 1,
              )
              Spacer(Modifier.height(2.dp))
              Icon(
                imageVector = iconVector,
                contentDescription = tab.label,
                tint = tint,
                modifier = Modifier.size(21.dp),
              )
            }
          }
        }
      }
    }
  }
}
