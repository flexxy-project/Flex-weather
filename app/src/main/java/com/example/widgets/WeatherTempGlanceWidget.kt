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
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.R
import com.example.data.model.TempUnit
import com.example.data.model.formatTemp
import com.example.data.model.weatherVisual

class WeatherTempWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = WeatherTempGlanceWidget()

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

class WeatherTempGlanceWidget : GlanceAppWidget() {

  override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
  override val sizeMode: SizeMode = SizeMode.Exact

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(0)
    val (initialCfg, initialSnap) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.TEMP_WEATHER)
    val initialUnit = WidgetSnapshotStore.getUnit(context)
    val initialRefreshing = WidgetSnapshotStore.isRefreshing(context)
    val precomputed = prepareWeatherTempBitmaps(context, initialCfg, initialSnap, initialUnit, initialRefreshing)

    provideContent {
      @Suppress("UNUSED_VARIABLE")
      val rev = currentState<Preferences>()[WidgetPrefsKeys.REVISION] ?: 0
      val (config, snapshot) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.TEMP_WEATHER)
      val unit = WidgetSnapshotStore.getUnit(context)
      val isRefreshing = WidgetSnapshotStore.isRefreshing(context)

      WeatherTempWidgetContent(
        context = context,
        config = config,
        snapshot = snapshot,
        unit = unit,
        isRefreshing = isRefreshing,
        bitmaps = if (config == initialCfg && unit == initialUnit && snapshot.updatedAtMillis == initialSnap.updatedAtMillis && isRefreshing == initialRefreshing) precomputed else null,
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

data class WeatherTempBitmaps(
  val backdrop: Bitmap,
  val refreshBg: Bitmap,
  val refreshGlyph: Bitmap,
  val heroTemp: Bitmap,
  val heroIcon: Bitmap,
  val hourlyIcons: List<Bitmap>,
)

fun prepareWeatherTempBitmaps(
  context: Context,
  config: WidgetInstanceConfig,
  snapshot: WidgetSnapshot,
  unit: TempUnit,
  isRefreshing: Boolean,
): WeatherTempBitmaps {
  val tint = findWidgetTint(config.tintId)
  val tempStr = formatTemp(snapshot.tempC, unit)
  val slots = fallbackHourlySlots(snapshot).take(5)
  return WeatherTempBitmaps(
    backdrop = WidgetVectorArtwork.renderTintedGlassBackdropBitmap(tint, config.glassStyle, WidgetKind.TEMP_WEATHER, 256, 256, vividTint = config.vividTint),
    refreshBg = WidgetVectorArtwork.renderGlassCapsuleBitmap(tint, config.glassStyle, highlighted = isRefreshing, widthPx = 44, heightPx = 44, cornerRadiusFraction = 0.5f, vividTint = config.vividTint),
    refreshGlyph = WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.REFRESH, tint, sizePx = 28),
    heroTemp = WidgetVectorArtwork.renderHeroTempBitmap(context, tempStr, tint, widthPx = 220, heightPx = 92, textSizePx = 74f),
    heroIcon = WidgetVectorArtwork.renderWeatherGlassIconBitmap(snapshot.weatherCode, snapshot.isDay, tint, sizePx = 92),
    hourlyIcons = slots.map { slot ->
      WidgetVectorArtwork.renderWeatherGlassIconBitmap(slot.weatherCode ?: snapshot.weatherCode, (slot.isDay ?: if (snapshot.isDay) 1 else 0) == 1, tint, sizePx = 42)
    },
  )
}

@Composable
fun WeatherTempWidgetContent(
  context: Context,
  config: WidgetInstanceConfig,
  snapshot: WidgetSnapshot,
  unit: TempUnit,
  isRefreshing: Boolean,
  bitmaps: WeatherTempBitmaps? = null,
) {
  val bmps = bitmaps ?: prepareWeatherTempBitmaps(context, config, snapshot, unit, isRefreshing)
  val visual = weatherVisual(snapshot.weatherCode, !snapshot.isDay)
  val tempStr = formatTemp(snapshot.tempC, unit)
  val slots = snapshot.hourlySlots.take(5)
  val scale = currentWidgetScale()

  GlassWidgetScaffold(
    context = context,
    kind = WidgetKind.TEMP_WEATHER,
    config = config,
    isRefreshing = isRefreshing,
    destination = DEST_WEATHER,
    backdropBitmap = bmps.backdrop,
    refreshBgBitmap = bmps.refreshBg,
    refreshGlyphBitmap = bmps.refreshGlyph,
  ) { tier ->
    when (tier) {
      WidgetSizeTier.COMPACT_1X2 -> {
        if (config.showCity) {
          WidgetHeaderLine(title = snapshot.cityName, subtitle = null, compact = true)
        }
        Spacer(GlanceModifier.defaultWeight())
        Column(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
          Image(
            provider = ImageProvider(bmps.heroIcon),
            contentDescription = visual.label,
            contentScale = ContentScale.Fit,
            modifier = GlanceModifier.size(scale.sdp(34f)),
          )
          Spacer(GlanceModifier.height(scale.sdp(2f)))
          Image(
            provider = ImageProvider(bmps.heroTemp),
            contentDescription = tempStr,
            contentScale = ContentScale.Fit,
            modifier = GlanceModifier.width(scale.sdp(70f)).height(scale.sdp(29f)),
          )
        }
        Spacer(GlanceModifier.defaultWeight())
        if (slots.isNotEmpty()) {
          Row(modifier = GlanceModifier.fillMaxWidth()) {
            slots.take(2).forEachIndexed { idx, slot ->
              Column(
                modifier = GlanceModifier.defaultWeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = hourlySlotDisplayLabel(idx, slot),
                  maxLines = 1,
                  style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(8.5f)),
                )
                Text(
                  text = formatTemp(slot.tempC, unit),
                  maxLines = 1,
                  style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(10f), fontWeight = FontWeight.Bold),
                )
              }
            }
          }
        } else {
          Text(
            text = if (snapshot.hasWeatherData) visual.label else "Обновите",
            maxLines = 1,
            style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(9f)),
          )
        }
      }

      WidgetSizeTier.SQUARE_2X2, WidgetSizeTier.WIDE_3X2, WidgetSizeTier.EXPANDED_4X4 -> {
        val visibleSlots = if (scale.widthDp < 130f && slots.size > 4) slots.take(4) else slots
        androidx.glance.layout.Box(
          modifier = GlanceModifier.fillMaxWidth(),
        ) {
          if (config.showCity) {
            androidx.glance.layout.Box(
              modifier = GlanceModifier.fillMaxWidth(),
              contentAlignment = Alignment.TopStart,
            ) {
              Text(
                text = snapshot.cityName,
                maxLines = 1,
                style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(10.5f), fontWeight = FontWeight.Medium),
              )
            }
          }

          androidx.glance.layout.Box(
            modifier = GlanceModifier.fillMaxWidth(),
            contentAlignment = Alignment.TopEnd,
          ) {
            Image(
              provider = ImageProvider(bmps.heroIcon),
              contentDescription = visual.label,
              contentScale = ContentScale.Fit,
              modifier = GlanceModifier.size(scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 44f else 30f)),
            )
          }

          androidx.glance.layout.Box(
            modifier =
              GlanceModifier
                .fillMaxWidth()
                .padding(top = scale.sdp(if (config.showCity) 12f else if (tier == WidgetSizeTier.EXPANDED_4X4) 10f else 6f)),
            contentAlignment = Alignment.TopCenter,
          ) {
            Image(
              provider = ImageProvider(bmps.heroTemp),
              contentDescription = tempStr,
              contentScale = ContentScale.Fit,
              modifier =
                GlanceModifier
                  .width(scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 128f else 92f))
                  .height(scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 54f else 39f)),
            )
          }
        }

        Spacer(GlanceModifier.defaultWeight())

        if (visibleSlots.isNotEmpty()) {
          Row(modifier = GlanceModifier.fillMaxWidth()) {
            visibleSlots.forEachIndexed { idx, slot ->
              val iconBmp = bmps.hourlyIcons.getOrNull(idx) ?: bmps.heroIcon
              Column(
                modifier = GlanceModifier.defaultWeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = hourlySlotDisplayLabel(idx, slot),
                  maxLines = 1,
                  style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(if (tier == WidgetSizeTier.EXPANDED_4X4) 9.5f else 7.8f)),
                )
                Spacer(GlanceModifier.height(scale.sdp(2f)))
                Image(
                  provider = ImageProvider(iconBmp),
                  contentDescription = null,
                  contentScale = ContentScale.Fit,
                  modifier = GlanceModifier.size(scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 22f else 14f)),
                )
                Spacer(GlanceModifier.height(scale.sdp(2f)))
                Text(
                  text = formatTemp(slot.tempC, unit),
                  maxLines = 1,
                  style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(if (tier == WidgetSizeTier.EXPANDED_4X4) 11.5f else 9.5f), fontWeight = FontWeight.Medium),
                )
              }
            }
          }
        } else {
          androidx.glance.layout.Box(
            modifier = GlanceModifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = if (snapshot.hasWeatherData) visual.label else "Нажмите для обновления",
              maxLines = 1,
              style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(10f)),
            )
          }
        }
      }
    }
  }
}
