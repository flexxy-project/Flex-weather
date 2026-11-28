package com.example.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.R

class MoonPhaseWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = MoonPhaseGlanceWidget()

  override fun onEnabled(context: Context) {
    super.onEnabled(context)
    WidgetSyncScheduler.schedulePeriodicSync(context)
    WidgetSyncScheduler.enqueueImmediateSync(context)
  }

  override fun onDeleted(context: Context, appWidgetIds: IntArray) {
    super.onDeleted(context, appWidgetIds)
    appWidgetIds.forEach { WidgetSnapshotStore.deleteWidgetConfig(context, it) }
    WidgetSyncScheduler.cancelPeriodicSyncIfNoWidgets(context)
  }

  override fun onDisabled(context: Context) {
    super.onDisabled(context)
    WidgetSyncScheduler.cancelPeriodicSyncIfNoWidgets(context)
  }
}

class MoonPhaseGlanceWidget : GlanceAppWidget() {

  override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
  override val sizeMode: SizeMode = SizeMode.Exact

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(0)
    val (initialCfg, initialSnap) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.MOON_PHASE)
    val initialMoon = MoonPhaseCalculator.calculate()
    val initialRefreshing = WidgetSnapshotStore.isRefreshing(context)
    val precomputed = prepareMoonPhaseBitmaps(initialCfg, initialMoon, initialRefreshing)

    provideContent {
      @Suppress("UNUSED_VARIABLE")
      val rev = currentState<Preferences>()[WidgetPrefsKeys.REVISION] ?: 0
      val (config, snapshot) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.MOON_PHASE)
      val moon = MoonPhaseCalculator.calculate()
      val isRefreshing = WidgetSnapshotStore.isRefreshing(context)

      MoonPhaseWidgetContent(
        context = context,
        config = config,
        snapshot = snapshot,
        moon = moon,
        moonBitmap = null,
        isRefreshing = isRefreshing,
        bitmaps = if (config == initialCfg && isRefreshing == initialRefreshing) precomputed else null,
      )
    }
  }

  override fun onCompositionError(
    context: Context,
    glanceId: GlanceId,
    appWidgetId: Int,
    throwable: Throwable,
  ) {
    val fallback = RemoteViews(context.packageName, R.layout.widget_loading_glass)
    AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
  }
}

data class MoonPhaseBitmaps(
  val backdrop: Bitmap,
  val refreshBg: Bitmap,
  val refreshGlyph: Bitmap,
  val orbitalMoon: Bitmap,
  val sunriseGlyph: Bitmap,
  val sunsetGlyph: Bitmap,
)

fun prepareMoonPhaseBitmaps(
  config: WidgetInstanceConfig,
  moon: MoonPhaseInfo,
  isRefreshing: Boolean,
): MoonPhaseBitmaps {
  val tint = findWidgetTint(config.tintId)
  return MoonPhaseBitmaps(
    backdrop = WidgetVectorArtwork.renderTintedGlassBackdropBitmap(tint, config.glassStyle, WidgetKind.MOON_PHASE, 256, 256, vividTint = config.vividTint),
    refreshBg = WidgetVectorArtwork.renderGlassCapsuleBitmap(tint, config.glassStyle, highlighted = isRefreshing, widthPx = 44, heightPx = 44, cornerRadiusFraction = 0.5f, vividTint = config.vividTint),
    refreshGlyph = WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.REFRESH, tint, sizePx = 28),
    orbitalMoon = WidgetVectorArtwork.renderOrbitalMoonBitmap(moon.phaseFraction, moon.illuminationPercent, tint, sizePx = 180, includeText = false),
    sunriseGlyph = WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.SUNRISE, tint, sizePx = 30),
    sunsetGlyph = WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.SUNSET, tint, sizePx = 30),
  )
}

@Composable
fun MoonPhaseWidgetContent(
  context: Context,
  config: WidgetInstanceConfig,
  snapshot: WidgetSnapshot,
  moon: MoonPhaseInfo,
  moonBitmap: Bitmap?,
  isRefreshing: Boolean,
  bitmaps: MoonPhaseBitmaps? = null,
) {
  val bmps = bitmaps ?: prepareMoonPhaseBitmaps(config, moon, isRefreshing)
  val riseStr = snapshot.sunriseTime.ifBlank { "–" }
  val setStr = snapshot.sunsetTime.ifBlank { "–" }
  val scale = currentWidgetScale()

  GlassWidgetScaffold(
    context = context,
    kind = WidgetKind.MOON_PHASE,
    config = config,
    isRefreshing = isRefreshing,
    destination = DEST_EVENTS,
    backdropBitmap = bmps.backdrop,
    refreshBgBitmap = bmps.refreshBg,
    refreshGlyphBitmap = bmps.refreshGlyph,
  ) { tier ->
    when (tier) {
      WidgetSizeTier.COMPACT_1X2 -> {
        WidgetHeaderLine(title = "Луна", compact = true)
        Spacer(GlanceModifier.defaultWeight())
        Box(modifier = GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          Image(
            provider = ImageProvider(moonBitmap ?: bmps.orbitalMoon),
            contentDescription = moon.phaseName,
            contentScale = ContentScale.Fit,
            modifier = GlanceModifier.size(scale.sdp(58f)),
          )
        }
        Spacer(GlanceModifier.defaultWeight())
        Text(
          text = "~${moon.illuminationPercent}%",
          maxLines = 1,
          style = TextStyle(color = WidgetColors.Primary, fontSize = scale.ssp(16f), fontWeight = FontWeight.Bold),
        )
        Text(
          text = moon.shortName,
          maxLines = 1,
          style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(10f)),
        )
      }

      WidgetSizeTier.SQUARE_2X2, WidgetSizeTier.WIDE_3X2, WidgetSizeTier.EXPANDED_4X4 -> {
        if (tier == WidgetSizeTier.EXPANDED_4X4) {
          WidgetHeaderLine(
            title = moon.phaseName,
            subtitle = snapshot.daylightDurationText.takeIf { it.isNotBlank() },
            compact = false,
          )
        }

        Spacer(GlanceModifier.defaultWeight())

        val moonSize = scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 112f else 70f)
        Box(
          modifier = GlanceModifier.fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          Image(
            provider = ImageProvider(moonBitmap ?: bmps.orbitalMoon),
            contentDescription = moon.phaseName,
            contentScale = ContentScale.Fit,
            modifier = GlanceModifier.size(moonSize),
          )
          Text(
            text = "~${moon.illuminationPercent}%",
            maxLines = 1,
            modifier = GlanceModifier.padding(start = scale.sdp(14f)),
            style =
              TextStyle(
                color = WidgetColors.Primary,
                fontSize = scale.ssp(if (tier == WidgetSizeTier.EXPANDED_4X4) 14.5f else 11.5f),
                fontWeight = FontWeight.Bold,
              ),
          )
        }

        Spacer(GlanceModifier.defaultWeight())

        Row(
          modifier = GlanceModifier.fillMaxWidth(),
          verticalAlignment = Alignment.Bottom,
        ) {
          Column(horizontalAlignment = Alignment.Start) {
            Image(
              provider = ImageProvider(bmps.sunriseGlyph),
              contentDescription = null,
              modifier = GlanceModifier.size(scale.sdp(12f)),
            )
            Text(
              text = "Восход",
              maxLines = 1,
              style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(8.8f)),
            )
            Text(
              text = riseStr,
              maxLines = 1,
              style = TextStyle(color = WidgetColors.Primary, fontSize = scale.ssp(10.8f), fontWeight = FontWeight.Bold),
            )
          }

          Spacer(GlanceModifier.defaultWeight())

          Column(horizontalAlignment = Alignment.End) {
            Image(
              provider = ImageProvider(bmps.sunsetGlyph),
              contentDescription = null,
              modifier = GlanceModifier.size(scale.sdp(12f)),
            )
            Text(
              text = "Закат",
              maxLines = 1,
              style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(8.8f)),
            )
            Text(
              text = setStr,
              maxLines = 1,
              style = TextStyle(color = WidgetColors.Primary, fontSize = scale.ssp(10.8f), fontWeight = FontWeight.Bold),
            )
          }
        }
      }
    }
  }
}
