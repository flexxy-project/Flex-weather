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
import com.example.data.model.formatKp
import com.example.data.model.formatTemp
import com.example.data.model.weatherVisual

class AllInOneWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = AllInOneGlanceWidget()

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

class AllInOneGlanceWidget : GlanceAppWidget() {

  override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
  override val sizeMode: SizeMode = SizeMode.Exact

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(0)
    val (initialCfg, initialSnap) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.ALL_IN_ONE)
    val initialRefreshing = WidgetSnapshotStore.isRefreshing(context)
    val precomputed = prepareAllInOneBitmaps(initialCfg, initialSnap, initialRefreshing)

    provideContent {
      @Suppress("UNUSED_VARIABLE")
      val rev = currentState<Preferences>()[WidgetPrefsKeys.REVISION] ?: 0
      val (config, snapshot) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.ALL_IN_ONE)
      val unit = WidgetSnapshotStore.getUnit(context)
      val moon = MoonPhaseCalculator.calculate()
      val isRefreshing = WidgetSnapshotStore.isRefreshing(context)

      AllInOneWidgetContent(
        context = context,
        config = config,
        snapshot = snapshot,
        unit = unit,
        moon = moon,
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

data class AllInOneBitmaps(
  val backdrop: Bitmap,
  val refreshBg: Bitmap,
  val refreshGlyph: Bitmap,
  val heroIcon: Bitmap,
  val windGlyph: Bitmap,
  val dropletGlyph: Bitmap,
  val hourlyIcons: List<Bitmap>,
)

fun prepareAllInOneBitmaps(
  config: WidgetInstanceConfig,
  snapshot: WidgetSnapshot,
  isRefreshing: Boolean,
): AllInOneBitmaps {
  val tint = findWidgetTint(config.tintId)
  val slots = fallbackHourlySlots(snapshot).take(5)
  return AllInOneBitmaps(
    backdrop = WidgetVectorArtwork.renderTintedGlassBackdropBitmap(tint, config.glassStyle, WidgetKind.ALL_IN_ONE, 256, 256, vividTint = config.vividTint),
    refreshBg = WidgetVectorArtwork.renderGlassCapsuleBitmap(tint, config.glassStyle, highlighted = isRefreshing, widthPx = 44, heightPx = 44, cornerRadiusFraction = 0.5f, vividTint = config.vividTint),
    refreshGlyph = WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.REFRESH, tint, sizePx = 28),
    heroIcon = WidgetVectorArtwork.renderWeatherGlassIconBitmap(snapshot.weatherCode, snapshot.isDay, tint, sizePx = 80),
    windGlyph = WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.WIND, tint, sizePx = 28),
    dropletGlyph = WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.DROPLET, tint, sizePx = 28),
    hourlyIcons = slots.map { slot ->
      WidgetVectorArtwork.renderWeatherGlassIconBitmap(slot.weatherCode ?: snapshot.weatherCode, (slot.isDay ?: if (snapshot.isDay) 1 else 0) == 1, tint, sizePx = 40)
    },
  )
}

@Composable
fun AllInOneWidgetContent(
  context: Context,
  config: WidgetInstanceConfig,
  snapshot: WidgetSnapshot,
  unit: TempUnit,
  moon: MoonPhaseInfo,
  isRefreshing: Boolean,
  bitmaps: AllInOneBitmaps? = null,
) {
  val bmps = bitmaps ?: prepareAllInOneBitmaps(config, snapshot, isRefreshing)
  val visual = weatherVisual(snapshot.weatherCode, !snapshot.isDay)
  val tempStr = formatTemp(snapshot.tempC, unit)
  val kpRaw = snapshot.currentKp?.let { formatKp(it) } ?: "–"
  val kpStr = "Kp $kpRaw"
  val windStr = compactWindDisplay(snapshot.windKmh)
  val humStr = snapshot.humidityPercent?.let { "$it%" } ?: "–"
  val slots = snapshot.hourlySlots.take(5)
  val scale = currentWidgetScale()

  GlassWidgetScaffold(
    context = context,
    kind = WidgetKind.ALL_IN_ONE,
    config = config,
    isRefreshing = isRefreshing,
    destination = DEST_WEATHER,
    backdropBitmap = bmps.backdrop,
    refreshBgBitmap = bmps.refreshBg,
    refreshGlyphBitmap = bmps.refreshGlyph,
  ) { tier ->
    when (tier) {
      WidgetSizeTier.COMPACT_1X2 -> {
        WidgetHeaderLine(title = if (config.showCity) snapshot.cityName else "Сводка", compact = true)
        Spacer(GlanceModifier.defaultWeight())
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = tempStr,
            maxLines = 1,
            style = TextStyle(color = WidgetColors.Primary, fontSize = scale.ssp(24f), fontWeight = FontWeight.Medium),
          )
          Spacer(GlanceModifier.width(scale.sdp(4f)))
          Image(
            provider = ImageProvider(bmps.heroIcon),
            contentDescription = visual.label,
            modifier = GlanceModifier.size(scale.sdp(26f)),
          )
        }
        Spacer(GlanceModifier.height(scale.sdp(4f)))
        Text(
          text = kpStr,
          maxLines = 1,
          style = TextStyle(color = kpColorProvider(snapshot.currentKp), fontSize = scale.ssp(11.5f), fontWeight = FontWeight.Bold),
        )
        Text(
          text = "$windStr · $humStr",
          maxLines = 1,
          style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(10f)),
        )
      }

      WidgetSizeTier.SQUARE_2X2, WidgetSizeTier.WIDE_3X2, WidgetSizeTier.EXPANDED_4X4 -> {
        val visibleSlots = if (scale.widthDp < 130f && slots.size > 4) slots.take(4) else slots
        Row(
          modifier = GlanceModifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
        ) {
          // Left hero: Temp above dynamic vector glass weather icon
          Column(
            modifier = GlanceModifier.defaultWeight(),
            horizontalAlignment = Alignment.Start,
          ) {
            Text(
              text = tempStr,
              maxLines = 1,
              style =
                TextStyle(
                  color = WidgetColors.Primary,
                  fontSize = scale.ssp(if (tier == WidgetSizeTier.EXPANDED_4X4) 35f else 25f),
                  fontWeight = FontWeight.Medium,
                ),
            )
            Spacer(GlanceModifier.height(scale.sdp(2f)))
            Image(
              provider = ImageProvider(bmps.heroIcon),
              contentDescription = visual.label,
              contentScale = ContentScale.Fit,
              modifier = GlanceModifier.size(scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 48f else 33f)),
            )
          }

          // Right stats column: Wind, Humidity, Kp
          Column(
            modifier = GlanceModifier.defaultWeight(),
            horizontalAlignment = Alignment.Start,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Image(provider = ImageProvider(bmps.windGlyph), contentDescription = null, modifier = GlanceModifier.size(scale.sdp(12f)))
              Spacer(GlanceModifier.width(scale.sdp(3f)))
              Column {
                Text(text = "Ветер", maxLines = 1, style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(8.5f)))
                Text(text = windStr, maxLines = 1, style = TextStyle(color = WidgetColors.Primary, fontSize = scale.ssp(10.5f), fontWeight = FontWeight.Bold))
              }
            }
            Spacer(GlanceModifier.height(scale.sdp(3f)))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Image(provider = ImageProvider(bmps.dropletGlyph), contentDescription = null, modifier = GlanceModifier.size(scale.sdp(12f)))
              Spacer(GlanceModifier.width(scale.sdp(3f)))
              Column {
                Text(text = "Влажность", maxLines = 1, style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(8.5f)))
                Text(text = humStr, maxLines = 1, style = TextStyle(color = WidgetColors.Primary, fontSize = scale.ssp(10.5f), fontWeight = FontWeight.Bold))
              }
            }
            Spacer(GlanceModifier.height(scale.sdp(3f)))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = kpStr,
                maxLines = 1,
                style = TextStyle(color = kpColorProvider(snapshot.currentKp), fontSize = scale.ssp(11.5f), fontWeight = FontWeight.Bold),
              )
              if (tier == WidgetSizeTier.EXPANDED_4X4) {
                Spacer(GlanceModifier.width(scale.sdp(4f)))
                Text(
                  text = "· ${moon.illuminationPercent}%",
                  maxLines = 1,
                  style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(10f)),
                )
              }
            }
          }
        }

        Spacer(GlanceModifier.defaultWeight())

        // Bottom hourly mini strip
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
                  modifier = GlanceModifier.size(scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 20f else 14f)),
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
