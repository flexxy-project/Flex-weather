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
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.R
import com.example.data.model.TempUnit
import com.example.data.model.formatTemp
import kotlin.math.roundToInt

class AtmosphereWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = AtmosphereGlanceWidget()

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

class AtmosphereGlanceWidget : GlanceAppWidget() {

  override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
  override val sizeMode: SizeMode = SizeMode.Exact

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(0)
    val (initialCfg, initialSnap) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.ATMOSPHERE)
    val initialRefreshing = WidgetSnapshotStore.isRefreshing(context)
    val precomputed = prepareAtmosphereBitmaps(initialCfg, initialSnap, initialRefreshing)

    provideContent {
      @Suppress("UNUSED_VARIABLE")
      val rev = currentState<Preferences>()[WidgetPrefsKeys.REVISION] ?: 0
      val (config, snapshot) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.ATMOSPHERE)
      val unit = WidgetSnapshotStore.getUnit(context)
      val isRefreshing = WidgetSnapshotStore.isRefreshing(context)

      AtmosphereWidgetContent(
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

data class AtmosphereBitmaps(
  val backdrop: Bitmap,
  val statusRing: Bitmap,
  val compass: Bitmap,
  val humidityArc: Bitmap,
  val windGlyph: Bitmap,
)

fun prepareAtmosphereBitmaps(
  config: WidgetInstanceConfig,
  snapshot: WidgetSnapshot,
  @Suppress("UNUSED_PARAMETER") isRefreshing: Boolean,
): AtmosphereBitmaps {
  val tint = findWidgetTint(config.tintId)
  return AtmosphereBitmaps(
    backdrop = WidgetVectorArtwork.renderTintedGlassBackdropBitmap(tint, config.glassStyle, WidgetKind.ATMOSPHERE, 256, 256, vividTint = config.vividTint),
    statusRing = WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.STATUS_RING, tint, sizePx = 30),
    compass = WidgetVectorArtwork.renderWindCompassBitmap(snapshot.windKmh, snapshot.windDirectionDeg, tint, sizePx = 180),
    humidityArc = WidgetVectorArtwork.renderHumidityArcBitmap(snapshot.humidityPercent, tint, widthPx = 108, heightPx = 76, includeText = false),
    windGlyph = WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.WIND, tint, sizePx = 30),
  )
}

@Composable
fun AtmosphereWidgetContent(
  context: Context,
  config: WidgetInstanceConfig,
  snapshot: WidgetSnapshot,
  unit: TempUnit,
  isRefreshing: Boolean,
  bitmaps: AtmosphereBitmaps? = null,
) {
  val bmps = bitmaps ?: prepareAtmosphereBitmaps(config, snapshot, isRefreshing)
  val windText = compactWindDisplay(snapshot.windKmh)
  val humidityText = snapshot.humidityPercent?.let { "$it%" } ?: "–"
  val uvText = snapshot.uvIndex?.let { "УФ ${it.roundToInt()}" } ?: "УФ –"
  val scale = currentWidgetScale()

  GlassWidgetScaffold(
    context = context,
    kind = WidgetKind.ATMOSPHERE,
    config = config,
    isRefreshing = isRefreshing,
    destination = DEST_WEATHER,
    backdropBitmap = bmps.backdrop,
  ) { tier ->
    val isCompact = tier == WidgetSizeTier.COMPACT_1X2
    Row(
      modifier = GlanceModifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (config.showCity) {
        Text(
          text = if (isCompact) snapshot.cityName else "${snapshot.cityName} ▾",
          maxLines = 1,
          style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(if (isCompact) 11f else 12f), fontWeight = FontWeight.Medium),
        )
      } else if (tier == WidgetSizeTier.EXPANDED_4X4) {
        Text(
          text = "Ветер и влага · $uvText",
          maxLines = 1,
          style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(12f), fontWeight = FontWeight.Medium),
        )
      }
      Spacer(GlanceModifier.defaultWeight())
      if (!isCompact) {
        Image(
          provider = ImageProvider(bmps.statusRing),
          contentDescription = null,
          modifier = GlanceModifier.size(scale.sdp(14f)),
        )
      }
    }

    when (tier) {
      WidgetSizeTier.COMPACT_1X2 -> {
        Spacer(GlanceModifier.defaultWeight())
        Box(modifier = GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          Image(
            provider = ImageProvider(bmps.compass),
            contentDescription = "Компас ветра $windText",
            contentScale = ContentScale.Fit,
            modifier = GlanceModifier.size(scale.sdp(62f)),
          )
        }
        Spacer(GlanceModifier.defaultWeight())
        Text(
          text = windText,
          maxLines = 1,
          style = TextStyle(color = WidgetColors.Primary, fontSize = scale.ssp(11.5f), fontWeight = FontWeight.Bold),
        )
        Text(
          text = "Влага $humidityText",
          maxLines = 1,
          style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(10.5f)),
        )
      }

      WidgetSizeTier.SQUARE_2X2, WidgetSizeTier.WIDE_3X2, WidgetSizeTier.EXPANDED_4X4 -> {
        val compassSize =
          when (tier) {
            WidgetSizeTier.EXPANDED_4X4 -> scale.sdp(112f)
            WidgetSizeTier.WIDE_3X2 -> scale.sdp(66f)
            else -> scale.sdp(62f)
          }
        Spacer(GlanceModifier.defaultWeight())
        Box(modifier = GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          Image(
            provider = ImageProvider(bmps.compass),
            contentDescription = "Компас ветра $windText",
            contentScale = ContentScale.Fit,
            modifier = GlanceModifier.size(compassSize),
          )
        }
        Spacer(GlanceModifier.defaultWeight())

        Row(
          modifier = GlanceModifier.fillMaxWidth(),
          verticalAlignment = Alignment.Bottom,
        ) {
          Column(modifier = GlanceModifier.defaultWeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Image(
                provider = ImageProvider(bmps.windGlyph),
                contentDescription = null,
                modifier = GlanceModifier.size(scale.sdp(12f)),
              )
              Spacer(GlanceModifier.width(scale.sdp(4f)))
              Text(
                text = "Ветер",
                maxLines = 1,
                style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(9.5f)),
              )
            }
            Spacer(GlanceModifier.height(scale.sdp(1f)))
            Text(
              text = windText,
              maxLines = 1,
              style = TextStyle(color = WidgetColors.Primary, fontSize = scale.ssp(11.5f), fontWeight = FontWeight.Bold),
            )
          }

          val arcW = scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 74f else 56f)
          val arcH = scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 48f else 36f)
          Box(
            modifier = GlanceModifier.width(arcW).height(arcH),
            contentAlignment = Alignment.BottomCenter,
          ) {
            Image(
              provider = ImageProvider(bmps.humidityArc),
              contentDescription = "Влажность $humidityText",
              contentScale = ContentScale.FillBounds,
              modifier = GlanceModifier.size(width = arcW, height = arcH),
            )
            Text(
              text = humidityText,
              maxLines = 1,
              modifier = GlanceModifier.padding(bottom = scale.sdp(3f)),
              style = TextStyle(color = WidgetColors.Primary, fontSize = scale.ssp(10.5f), fontWeight = FontWeight.Bold),
            )
          }
        }
      }
    }
  }
}
