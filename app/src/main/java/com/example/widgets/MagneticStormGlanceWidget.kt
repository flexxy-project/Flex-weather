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
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.R
import com.example.data.model.classifyKp
import com.example.data.model.formatKp

class MagneticStormWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = MagneticStormGlanceWidget()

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

class MagneticStormGlanceWidget : GlanceAppWidget() {

  override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
  override val sizeMode: SizeMode = SizeMode.Exact

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(0)
    val (initialCfg, initialSnap) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.MAGNETIC_STORM)
    val initialRefreshing = WidgetSnapshotStore.isRefreshing(context)
    val precomputed = prepareMagneticStormBitmaps(initialCfg, initialSnap, initialRefreshing)

    provideContent {
      @Suppress("UNUSED_VARIABLE")
      val rev = currentState<Preferences>()[WidgetPrefsKeys.REVISION] ?: 0
      val (config, snapshot) = WidgetSnapshotStore.getSnapshotForWidget(context, appWidgetId, WidgetKind.MAGNETIC_STORM)
      val isRefreshing = WidgetSnapshotStore.isRefreshing(context)

      MagneticStormWidgetContent(
        context = context,
        config = config,
        snapshot = snapshot,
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

data class MagneticStormBitmaps(
  val backdrop: Bitmap,
  val refreshBg: Bitmap,
  val refreshGlyph: Bitmap,
  val kpSpline: Bitmap,
)

fun prepareMagneticStormBitmaps(
  config: WidgetInstanceConfig,
  snapshot: WidgetSnapshot,
  isRefreshing: Boolean,
): MagneticStormBitmaps {
  val tint = findWidgetTint(config.tintId)
  val kpSeries =
    when {
      snapshot.kpCurvePoints.size >= 2 -> snapshot.kpCurvePoints
      snapshot.kpDays.isNotEmpty() -> snapshot.kpDays.map { it.maxKp }
      snapshot.currentKp != null -> listOf(snapshot.currentKp)
      else -> emptyList()
    }
  return MagneticStormBitmaps(
    backdrop = WidgetVectorArtwork.renderTintedGlassBackdropBitmap(tint, config.glassStyle, WidgetKind.MAGNETIC_STORM, 256, 256, vividTint = config.vividTint),
    refreshBg = WidgetVectorArtwork.renderGlassCapsuleBitmap(tint, config.glassStyle, highlighted = isRefreshing, widthPx = 44, heightPx = 44, cornerRadiusFraction = 0.5f, vividTint = config.vividTint),
    refreshGlyph = WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.REFRESH, tint, sizePx = 28),
    kpSpline = WidgetVectorArtwork.renderKpSplineBitmap(kpSeries, tint, widthPx = 210, heightPx = 92),
  )
}

@Composable
fun MagneticStormWidgetContent(
  context: Context,
  config: WidgetInstanceConfig,
  snapshot: WidgetSnapshot,
  isRefreshing: Boolean,
  bitmaps: MagneticStormBitmaps? = null,
) {
  val bmps = bitmaps ?: prepareMagneticStormBitmaps(config, snapshot, isRefreshing)
  val kpNow = snapshot.currentKp
  val kpPeak = snapshot.maxKp7d
  val minKp =
    snapshot.kpDays.minOfOrNull { it.maxKp }
      ?: snapshot.kpCurvePoints.minOrNull()
      ?: kpNow
  val info = kpNow?.let { classifyKp(it) }
  val kpText = kpNow?.let { formatKp(it) } ?: "–"
  val peakText = kpPeak?.let { "Kp ${formatKp(it)}" } ?: "–"
  val minText = minKp?.let { formatKp(it) } ?: "–"
  val maxNumText = kpPeak?.let { formatKp(it) } ?: "–"
  val kpColor = kpColorProvider(kpNow)
  val scale = currentWidgetScale()

  GlassWidgetScaffold(
    context = context,
    kind = WidgetKind.MAGNETIC_STORM,
    config = config,
    isRefreshing = isRefreshing,
    destination = DEST_STORMS,
    backdropBitmap = bmps.backdrop,
    refreshBgBitmap = bmps.refreshBg,
    refreshGlyphBitmap = bmps.refreshGlyph,
  ) { tier ->
    when (tier) {
      WidgetSizeTier.COMPACT_1X2 -> {
        WidgetHeaderLine(title = "Бури", compact = true)
        Spacer(GlanceModifier.defaultWeight())
        Text(
          text = "Kp $kpText",
          maxLines = 1,
          style = TextStyle(color = kpColor, fontSize = scale.ssp(22f), fontWeight = FontWeight.Bold),
        )
        Text(
          text = info?.title ?: "Нет данных NOAA",
          maxLines = 1,
          style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(10.5f)),
        )
        Spacer(GlanceModifier.height(scale.sdp(6f)))
        Image(
          provider = ImageProvider(bmps.kpSpline),
          contentDescription = "График магнитных бурь Kp",
          contentScale = ContentScale.FillBounds,
          modifier = GlanceModifier.fillMaxWidth().height(scale.sdp(36f)),
        )
      }

      WidgetSizeTier.SQUARE_2X2, WidgetSizeTier.WIDE_3X2, WidgetSizeTier.EXPANDED_4X4 -> {
        Row(
          modifier = GlanceModifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
        ) {
          Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
              text = "Kp $kpText",
              maxLines = 1,
              style =
                TextStyle(
                  color = WidgetColors.Primary,
                  fontSize = scale.ssp(if (tier == WidgetSizeTier.EXPANDED_4X4) 29f else 22f),
                  fontWeight = FontWeight.Bold,
                ),
            )
            Text(
              text = info?.title ?: "Ожидание NOAA",
              maxLines = 1,
              style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(10.5f), fontWeight = FontWeight.Medium),
            )
          }

          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "Макс · Мин",
              maxLines = 1,
              style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(8.5f)),
            )
            Text(
              text = if (kpPeak != null) "$minText–$maxNumText" else "–",
              maxLines = 1,
              style = TextStyle(color = WidgetColors.Secondary, fontSize = scale.ssp(10f), fontWeight = FontWeight.Medium),
            )
            if (tier == WidgetSizeTier.EXPANDED_4X4) {
              Text(
                text = peakText,
                maxLines = 1,
                style = TextStyle(color = kpColorProvider(kpPeak), fontSize = scale.ssp(10f), fontWeight = FontWeight.Bold),
              )
            }
          }
        }

        if (tier == WidgetSizeTier.EXPANDED_4X4 && info != null) {
          Spacer(GlanceModifier.height(scale.sdp(4f)))
          Text(
            text = info.summary,
            maxLines = 2,
            style = TextStyle(color = WidgetColors.Muted, fontSize = scale.ssp(10.5f)),
          )
        }

        Spacer(GlanceModifier.defaultWeight())

        Image(
          provider = ImageProvider(bmps.kpSpline),
          contentDescription = "График магнитной активности Kp",
          contentScale = ContentScale.FillBounds,
          modifier =
            GlanceModifier
              .fillMaxWidth()
              .height(scale.sdp(if (tier == WidgetSizeTier.EXPANDED_4X4) 82f else 48f)),
        )
      }
    }
  }
}
