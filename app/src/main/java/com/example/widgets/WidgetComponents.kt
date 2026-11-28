package com.example.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.R

object WidgetSizing {
  // Covers 1x2, 2x2, 3x2, and 4x4 cell grids cleanly
  val SIZE_1x2 = DpSize(70.dp, 110.dp)
  val SIZE_2x2 = DpSize(130.dp, 130.dp)
  val SIZE_3x2 = DpSize(210.dp, 130.dp)
  val SIZE_4x4 = DpSize(260.dp, 240.dp)

  val RESPONSIVE_BUCKETS = setOf(SIZE_1x2, SIZE_2x2, SIZE_3x2, SIZE_4x4)
}

enum class WidgetSizeTier {
  COMPACT_1X2,
  SQUARE_2X2,
  WIDE_3X2,
  EXPANDED_4X4,
}

@Composable
fun currentWidgetSizeTier(): WidgetSizeTier {
  val size = LocalSize.current
  return when {
    size.width < 110.dp -> WidgetSizeTier.COMPACT_1X2
    size.height >= 220.dp && size.width >= 220.dp -> WidgetSizeTier.EXPANDED_4X4
    size.width >= 195.dp && size.width > size.height * 1.35f -> WidgetSizeTier.WIDE_3X2
    else -> WidgetSizeTier.SQUARE_2X2
  }
}

data class WidgetScale(
  val tier: WidgetSizeTier,
  val factor: Float,
  val widthDp: Float,
  val heightDp: Float,
) {
  fun sdp(base: Float): Dp = (base * factor).dp
  fun ssp(base: Float): TextUnit = (base * factor).sp
}

@Composable
fun currentWidgetScale(): WidgetScale {
  val size = LocalSize.current
  val tier = currentWidgetSizeTier()
  val w = size.width.value.coerceAtLeast(60f)
  val h = size.height.value.coerceAtLeast(60f)
  val minSide = minOf(w, h)
  val factor =
    when (tier) {
      WidgetSizeTier.COMPACT_1X2 -> (minSide / 76f).coerceIn(0.76f, 1.15f)
      WidgetSizeTier.EXPANDED_4X4 -> (minSide / 240f).coerceIn(0.84f, 1.32f)
      WidgetSizeTier.WIDE_3X2, WidgetSizeTier.SQUARE_2X2 -> (minSide / 140f).coerceIn(0.72f, 1.32f)
    }
  return WidgetScale(tier = tier, factor = factor, widthDp = w, heightDp = h)
}

object WidgetColors {
  val Primary = ColorProvider(Color(0xFFF6FAFF))
  val Secondary = ColorProvider(Color(0xD8DCE9FA))
  val Muted = ColorProvider(Color(0xA6C2D6F0))
  val AccentBlue = ColorProvider(Color(0xFF7EC8FF))
  val AccentAmber = ColorProvider(Color(0xFFFFCA6B))
  val AccentCoral = ColorProvider(Color(0xFFFF7A85))
  val AccentGreen = ColorProvider(Color(0xFF8CE99A))
}

fun widgetGlassBackgroundRes(style: WidgetGlassStyle): Int =
  when (style) {
    WidgetGlassStyle.ULTRA_LIGHT -> R.drawable.bg_widget_glass_ultra
    WidgetGlassStyle.SMOKY -> R.drawable.bg_widget_glass_smoky
    WidgetGlassStyle.FROSTED -> R.drawable.bg_widget_glass_frosted
  }

enum class WidgetPillTint {
  NEUTRAL,
  COOL,
  STORM,
}

fun widgetPillBackgroundRes(tint: WidgetPillTint): Int =
  when (tint) {
    WidgetPillTint.NEUTRAL -> R.drawable.bg_widget_glass_pill
    WidgetPillTint.COOL -> R.drawable.bg_widget_glass_pill_cool
    WidgetPillTint.STORM -> R.drawable.bg_widget_glass_pill_storm
  }

const val EXTRA_WIDGET_DESTINATION = "extra_widget_destination"
const val DEST_WEATHER = "weather"
const val DEST_STORMS = "storms"
const val DEST_EVENTS = "events"

fun buildLaunchMainIntent(context: Context, destination: String): Intent =
  Intent(context, MainActivity::class.java).apply {
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    putExtra(EXTRA_WIDGET_DESTINATION, destination)
  }

/**
 * Precomputed compact bitmaps shared across responsive size buckets of a single widget render.
 */
data class WidgetRenderBitmaps(
  val tint: WidgetGlassTint,
  val backdrop: Bitmap,
  val refreshButtonBg: Bitmap,
  val refreshGlyph: Bitmap,
  val heroWeatherIcon: Bitmap? = null,
  val hourlyIcons: List<Bitmap> = emptyList(),
  val compass: Bitmap? = null,
  val humidityArc: Bitmap? = null,
  val windGlyph: Bitmap? = null,
  val kpSpline: Bitmap? = null,
  val orbitalMoon: Bitmap? = null,
  val sunriseGlyph: Bitmap? = null,
  val sunsetGlyph: Bitmap? = null,
  val dropletGlyph: Bitmap? = null,
  val hourlyCurve: Bitmap? = null,
  val capsuleHighlight: Bitmap? = null,
  val bannerPill: Bitmap? = null,
)

@Composable
fun GlassWidgetScaffold(
  context: Context,
  kind: WidgetKind,
  config: WidgetInstanceConfig,
  isRefreshing: Boolean,
  destination: String = DEST_WEATHER,
  backdropBitmap: Bitmap? = null,
  @Suppress("UNUSED_PARAMETER") refreshBgBitmap: Bitmap? = null,
  @Suppress("UNUSED_PARAMETER") refreshGlyphBitmap: Bitmap? = null,
  content: @Composable ColumnScope.(WidgetSizeTier) -> Unit,
) {
  val size = LocalSize.current
  val scale = currentWidgetScale()
  val tier = scale.tier
  val tint = findWidgetTint(config.tintId)
  val paddingDp: Dp =
    when (tier) {
      WidgetSizeTier.COMPACT_1X2 -> (9f * scale.factor).coerceIn(6f, 12f).dp
      WidgetSizeTier.EXPANDED_4X4 -> (17f * scale.factor).coerceIn(13f, 22f).dp
      else -> (12f * scale.factor).coerceIn(8f, 16f).dp
    }
  val launchIntent = buildLaunchMainIntent(context, destination)

  val resolvedBackdrop =
    backdropBitmap
      ?: WidgetVectorArtwork.renderTintedGlassBackdropBitmap(
        tint = tint,
        glassStyle = config.glassStyle,
        kind = kind,
        widthPx = 256,
        heightPx = 256,
        vividTint = config.vividTint,
      )

  val tapModifier =
    if (config.tapAction == WidgetTapAction.REFRESH) {
      GlanceModifier
        .semantics { contentDescription = "Обновить виджет" }
        .clickable(
          actionRunCallback<RefreshWidgetAction>(
            actionParametersOf(RefreshWidgetAction.KEY_WIDGET_KIND to kind.key)
          )
        )
    } else {
      GlanceModifier
        .semantics { contentDescription = "Открыть приложение" }
        .clickable(actionStartActivity(launchIntent))
    }

  val cardSizeModifier =
    when {
      tier == WidgetSizeTier.SQUARE_2X2 && size.height > size.width * 1.20f ->
        GlanceModifier.width(size.width).height(size.width * 1.12f)
      tier == WidgetSizeTier.SQUARE_2X2 && size.width > size.height * 1.35f ->
        GlanceModifier.width(size.height * 1.25f).height(size.height)
      else -> GlanceModifier.fillMaxSize()
    }

  Box(
    modifier = GlanceModifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        cardSizeModifier
          .cornerRadius((24f * scale.factor).coerceIn(16f, 28f).dp),
      contentAlignment = Alignment.TopEnd,
    ) {
      // Volumetric 3D convex tinted smoky-glass backdrop
      Image(
        provider = ImageProvider(resolvedBackdrop),
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier = GlanceModifier.fillMaxSize(),
      )

      // Clean edge-to-edge card content matching the mockup; tap refreshes or opens app
      Column(
        modifier =
          GlanceModifier
            .fillMaxSize()
            .then(tapModifier)
            .padding(paddingDp),
      ) {
        content(tier)
      }
    }
  }
}

@Composable
fun WidgetHeaderLine(
  title: String,
  subtitle: String? = null,
  compact: Boolean = false,
) {
  Row(
    modifier = GlanceModifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      maxLines = 1,
      style =
        TextStyle(
          color = WidgetColors.Secondary,
          fontSize = if (compact) 11.sp else 12.5.sp,
          fontWeight = FontWeight.Medium,
        ),
    )
    if (!subtitle.isNullOrBlank()) {
      Spacer(GlanceModifier.width(5.dp))
      Text(
        text = subtitle,
        maxLines = 1,
        style =
          TextStyle(
            color = WidgetColors.Muted,
            fontSize = 10.sp,
          ),
      )
    }
  }
}

@Composable
fun GlassMicroPill(
  label: String,
  value: String,
  modifier: GlanceModifier = GlanceModifier,
  tint: WidgetPillTint = WidgetPillTint.NEUTRAL,
  valueColor: ColorProvider = WidgetColors.Primary,
  compact: Boolean = false,
) {
  Column(
    modifier =
      modifier
        .background(ImageProvider(widgetPillBackgroundRes(tint)))
        .padding(
          horizontal = if (compact) 7.dp else 9.dp,
          vertical = if (compact) 5.dp else 6.dp,
        ),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      maxLines = 1,
      style = TextStyle(color = WidgetColors.Muted, fontSize = if (compact) 9.5.sp else 10.sp),
    )
    Spacer(GlanceModifier.height(1.dp))
    Text(
      text = value,
      maxLines = 1,
      style =
        TextStyle(
          color = valueColor,
          fontSize = if (compact) 12.sp else 13.sp,
          fontWeight = FontWeight.Bold,
        ),
    )
  }
}

fun hourlySlotDisplayLabel(index: Int, slot: WidgetHourSlot): String =
  if (index == 0) "Сейчас" else slot.hourLabel

fun fallbackHourlySlots(snapshot: WidgetSnapshot): List<WidgetHourSlot> =
  snapshot.hourlySlots

fun kpColorProvider(kp: Double?): ColorProvider =
  when {
    kp == null -> WidgetColors.Primary
    kp >= 6.5 -> WidgetColors.AccentCoral
    kp >= 4.67 -> WidgetColors.AccentAmber
    else -> WidgetColors.AccentGreen
  }

fun kpPillTint(kp: Double?): WidgetPillTint =
  when {
    kp != null && kp >= 4.67 -> WidgetPillTint.STORM
    else -> WidgetPillTint.NEUTRAL
  }
