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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.MainTab
import com.example.ui.theme.LocalLiquidPalette

@Composable
fun LiquidBottomBar(
  activeTab: MainTab,
  onSelectTab: (MainTab) -> Unit,
  isSnowActive: Boolean = false,
  shakenCardIds: Set<String> = emptySet(),
  snowGeneration: Long = 1L,
  onShedSnow: (String) -> Unit = {},
  modifier: Modifier = Modifier,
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
  val barRootOffset = remember { OffsetHolder() }
  val lastAppliedEffect = remember { arrayOfNulls<RenderEffect>(1) }

  val fallbackGlassBrush =
    remember(palette) {
      Brush.linearGradient(
        listOf(palette.glassTop, palette.glassMid, palette.glassBottom),
      )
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
          .onGloballyPositioned { coords ->
            if (coords.isAttached) {
              barRootOffset.value = coords.positionInRoot()
            }
          }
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
            .drawWithContent {
              // Observe backdrop version so scroll/fx changes invalidate bar refraction
              @Suppress("UNUSED_VARIABLE")
              val ver = backdrop.backdropVersion

              val bgLayer = backdrop.bgLayer
              val screensLayer = backdrop.screensLayer
              if (
                backdrop.enabled &&
                pillBackdropLayer != null &&
                effectController != null &&
                bgLayer != null &&
                backdrop.bgReady &&
                size.width >= 2f &&
                size.height >= 2f
              ) {
                val effect =
                  effectController.buildRenderEffect(
                    blurPx = blurPx,
                    widthPx = size.width,
                    heightPx = size.height,
                    pillRadiusPx = pillRadiusPx,
                    activeX = activeXPx,
                    activeWidth = activeWidthPx,
                    isDark = palette.isDark,
                  )
                if (lastAppliedEffect[0] !== effect) {
                  pillBackdropLayer.renderEffect = effect
                  lastAppliedEffect[0] = effect
                }
                val rootOff = barRootOffset.value
                pillBackdropLayer.record {
                  clipRect(0f, 0f, size.width, size.height) {
                    translate(left = -rootOff.x, top = -rootOff.y) {
                      drawLayer(bgLayer)
                      if (backdrop.screensReady && screensLayer != null) {
                        drawLayer(screensLayer)
                      }
                    }
                  }
                }
                drawLayer(pillBackdropLayer)
              } else {
                // Clean translucent glass fallback
                drawRect(brush = fallbackGlassBrush)
              }

              drawContent()

              // Specular top bevel sheen & crisp chromatic glass edge
              drawRoundRect(
                brush = chromaticBorderBrush,
                topLeft = Offset(0.8.dp.toPx(), 0.8.dp.toPx()),
                size = Size((size.width - 1.6.dp.toPx()).coerceAtLeast(1f), (size.height - 1.6.dp.toPx()).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(pillRadiusPx, pillRadiusPx),
                style = Stroke(width = 1.35.dp.toPx()),
              )
            }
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
