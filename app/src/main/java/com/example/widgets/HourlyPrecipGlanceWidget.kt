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
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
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
import com.example.data.model.TempUnit
import com.example.data.model.formatTemp

class HourlyPrecipWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = HourlyPrecipGlanceWidget()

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

class HourlyPrecipGlanceWidget : GlanceAppWidget() {

  override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
  override val sizeMode: SizeMode = SizeMode.Exact

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(0)
    val (initialCfg, initialSnap) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.HOURLY_PRECIP)
    val initialRefreshing = WidgetSnapshotStore.isRefreshing(context)
    val precomputed = prepareHourlyPrecipBitmaps(initialCfg, initialSnap, initialRefreshing)

    provideContent {
      @Suppress("UNUSED_VARIABLE")
      val rev = currentState<Preferences>()[WidgetPrefsKeys.REVISION] ?: 0
      val (config, snapshot) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.HOURLY_PRECIP)
      val unit = WidgetSnapshotStore.getUnit(context)
      val isRefreshing = WidgetSnapshotStore.isRefreshing(context)

      HourlyPrecipWidgetContent(
        context = context,
        config = config,
        snapshot = snapshot,
        unit = unit,
        isRefreshing = isRefreshing,
        bitmaps = if (config == initialCfg && snapshot.updatedAtMillis == initialSnap.updatedAtMillis && isRefreshing == initialRefreshing) precomputed else null,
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

data class HourlyPrecipBitmaps(
  val backdrop: Bitmap,
  val refreshBg: Bitmap,
  val refreshGlyph: Bitmap,
  val capsuleHighlight: Bitmap,
  val bannerPill: Bitmap,
  val hourlyCurve: Bitmap,
  val hourlyIcons: List<Bitmap>,
)

fun prepareHourlyPrecipBitmaps(
  config: WidgetInstanceConfig,
  snapshot: WidgetSnapshot,
  isRefreshing: Boolean,
): HourlyPrecipBitmaps {
  val tint = findWidgetTint(config.tintId)
  val slots = snapshot.hourlySlots.take(5)
  val temps = slots.mapNotNull { it.tempC ?: snapshot.tempC }
  return HourlyPrecipBitmaps(
    backdrop = WidgetVectorArtwork.renderTintedGlassBackdropBitmap(tint, config.glassStyle, WidgetKind.HOURLY_PRECIP, 256, 256, vividTint = config.vividTint),
    refreshBg = WidgetVectorArtwork.renderGlassCapsuleBitmap(tint, config.glassStyle, highlighted = isRefreshing, widthPx = 44, heightPx = 44, cornerRadiusFraction = 0.5f, vividTint = config.vividTint),
    refreshGlyph = WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.REFRESH, tint, sizePx = 28),
    capsuleHighlight = WidgetVectorArtwork.renderGlassCapsuleBitmap(tint, config.glassStyle, highlighted = true, widthPx = 68, heightPx = 110, cornerRadiusFraction = 0.28f, vividTint = config.vividTint),
    bannerPill = WidgetVectorArtwork.renderGlassCapsuleBitmap(tint, config.glassStyle, highlighted = false, widthPx = 210, heightPx = 56, cornerRadiusFraction = 0.34f, vividTint = config.vividTint),
    hourlyCurve = WidgetVectorArtwork.renderHourlyCurveBitmap(temps, tint, widthPx = 210, heightPx = 46),
    hourlyIcons = slots.map { slot ->
      WidgetVectorArtwork.renderWeatherGlassIconBitmap(slot.weatherCode ?: snapshot.weatherCode, (slot.isDay ?: if (snapshot.isDay) 1 else 0) == 1, tint, sizePx = 42)
    },
  )
}

@Composable
fun HourlyPrecipWidgetContent(
  context: Context,
  config: WidgetInstanceConfig,
  snapshot: WidgetSnapshot,
  unit: TempUnit,
  isRefreshing: Boolean,
  bitmaps: HourlyPrecipBitmaps? = null,
) {
  val bmps = bitmaps ?: prepareHourlyPrecipBitmaps(config, snapshot, isRefreshing)
  val precipSummary =
    snapshot.precipAlertText.ifBlank {
      if (snapshot.hasWeatherData) "Без осадков 12ч" else "Ожидание прогноза"
    }
  val slots = snapshot.hourlySlots.take(5)
  val scale = currentWidgetScale()

  GlassWidgetScaffold(
    context = context,
    kind = WidgetKind.HOURLY_PRECIP,
    config = config,
    isRefreshing = isRefreshing,
    destination = DEST_WEATHER,
    backdropBitmap = bmps.backdrop,
    refreshBgBitmap = bmps.refreshBg,
    refreshGlyphBitmap = bmps.refreshGlyph,
  ) { tier ->
    val isCompact = tier == WidgetSizeTier.COMPACT_1X2
    WidgetHeaderLine(
      title = if (isCompact) "Часы" else "Почасовой прогноз",
      subtitle = if (!isCompact && config.showCity && tier == WidgetSizeTier.EXPANDED_4X4) snapshot.cityName else null,
      compact = isCompact,
    )

    when (tier) {
      WidgetSizeTier.COMPACT_1X2 -> {
        Spacer(GlanceModifier.defaultWeight())
        if (slots.isNotEmpty()) {
          slots.take(2).forEachIndexed { idx, slot ->
            val iconBmp = bmps.hourlyIcons.getOrNull(idx)
            Row(
              modifier = GlanceModifier.fillMaxWidth().padding(vertical = scale.sdp(2f)),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = hourlySlotDisplayLabel(idx, slot),
                maxLines = 1,
                style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(10.5f)),
              )
              Spacer(GlanceModifier.defaultWeight())
              if (iconBmp != null) {
                Image(provider = ImageProvider(iconBmp), contentDescription = null, modifier = GlanceModifier.size(scale.sdp(16f)))
              }
              Spacer(GlanceModifier.defaultWeight())
              Text(
                text = formatTemp(slot.tempC, unit),
                maxLines = 1,
                style = TextStyle(color = WidgetColors.Primary, fontSize = scale.ssp(11.5f), fontWeight = FontWeight.Bold),
              )
            }
          }
        } else {
          Text(
            text = "Нет данных",
            maxLines = 1,
            style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(10f)),
          )
        }
        Spacer(GlanceModifier.defaultWeight())
        Box(
          modifier = GlanceModifier.fillMaxWidth().cornerRadius(scale.sdp(12f)).padding(horizontal = scale.sdp(6f), vertical = scale.sdp(4f)),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = precipSummary,
            maxLines = 2,
            style = TextStyle(color = WidgetColors.AccentBlue, fontSize = scale.ssp(10f), fontWeight = FontWeight.Medium),
          )
        }
      }

      WidgetSizeTier.SQUARE_2X2, WidgetSizeTier.WIDE_3X2, WidgetSizeTier.EXPANDED_4X4 -> {
        val visibleSlots = if (tier == WidgetSizeTier.SQUARE_2X2) slots.take(4) else slots.take(5)
        Spacer(GlanceModifier.defaultWeight())

        Box(
          modifier =
            GlanceModifier
              .fillMaxWidth()
              .height(scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 90f else 62f)),
          contentAlignment = Alignment.Center,
        ) {
          if (visibleSlots.isNotEmpty()) {
            Image(
              provider = ImageProvider(bmps.hourlyCurve),
              contentDescription = null,
              contentScale = ContentScale.FillBounds,
              modifier =
                GlanceModifier
                  .fillMaxWidth()
                  .height(scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 34f else 24f)),
            )

            Row(
              modifier = GlanceModifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              visibleSlots.forEachIndexed { idx, slot ->
                val isNow = idx == 0
                val iconBmp = bmps.hourlyIcons.getOrNull(idx)
                Box(
                  modifier = GlanceModifier.defaultWeight().cornerRadius(scale.sdp(14f)),
                  contentAlignment = Alignment.Center,
                ) {
                  if (isNow) {
                    Image(
                      provider = ImageProvider(bmps.capsuleHighlight),
                      contentDescription = null,
                      contentScale = ContentScale.FillBounds,
                      modifier = GlanceModifier.fillMaxSize(),
                    )
                  }
                  Column(
                    modifier = GlanceModifier.padding(horizontal = scale.sdp(2f), vertical = scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 7f else 4f)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Text(
                      text = hourlySlotDisplayLabel(idx, slot),
                      maxLines = 1,
                      style =
                        TextStyle(
                          color = if (isNow) WidgetColors.Primary else WidgetColors.Muted,
                          fontSize = scale.ssp(if (tier == WidgetSizeTier.EXPANDED_4X4) 10f else 8f),
                          fontWeight = if (isNow) FontWeight.Medium else FontWeight.Normal,
                        ),
                    )
                    Spacer(GlanceModifier.height(scale.sdp(3f)))
                    if (iconBmp != null) {
                      Image(
                        provider = ImageProvider(iconBmp),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier.size(scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 21f else 15f)),
                      )
                    }
                    Spacer(GlanceModifier.height(scale.sdp(3f)))
                    Text(
                      text = formatTemp(slot.tempC, unit),
                      maxLines = 1,
                      style =
                        TextStyle(
                          color = WidgetColors.Primary,
                          fontSize = scale.ssp(if (tier == WidgetSizeTier.EXPANDED_4X4) 12f else 10f),
                          fontWeight = FontWeight.Bold,
                        ),
                    )
                  }
                }
              }
            }
          } else {
            Text(
              text = "Нажмите для загрузки часов",
              maxLines = 1,
              style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(10.5f)),
            )
          }
        }

        Spacer(GlanceModifier.defaultWeight())

        Box(
          modifier =
            GlanceModifier
              .fillMaxWidth()
              .height(scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 40f else 27f))
              .cornerRadius(scale.sdp(14f)),
          contentAlignment = Alignment.Center,
        ) {
          Image(
            provider = ImageProvider(bmps.bannerPill),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxSize(),
          )
          Text(
            text = precipSummary,
            maxLines = if (tier == WidgetSizeTier.EXPANDED_4X4) 2 else 1,
            modifier = GlanceModifier.padding(horizontal = scale.sdp(8f)),
            style =
              TextStyle(
                color = WidgetColors.Secondary,
                fontSize = scale.ssp(if (tier == WidgetSizeTier.EXPANDED_4X4) 11f else 9.5f),
                fontWeight = FontWeight.Medium,
              ),
          )
        }
      }
    }
  }
}
