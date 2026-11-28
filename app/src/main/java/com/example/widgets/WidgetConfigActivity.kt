package com.example.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.example.data.model.CityLocation
import com.example.data.model.TempUnit
import com.example.data.model.classifyKp
import com.example.data.model.formatKp
import com.example.data.model.formatTemp
import com.example.data.model.formatWind
import com.example.data.model.weatherVisual
import com.example.data.repository.SettingsStore
import com.example.ui.theme.LocalLiquidPalette
import com.example.ui.theme.RubikDisplayFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WeatherGlassTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.math.roundToInt

class WidgetConfigActivity : ComponentActivity() {

  private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    appWidgetId =
      intent?.extras?.getInt(
        AppWidgetManager.EXTRA_APPWIDGET_ID,
        AppWidgetManager.INVALID_APPWIDGET_ID,
      ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

    // Default result is CANCELED if user navigates back without saving
    val cancelResult = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
    setResult(Activity.RESULT_CANCELED, cancelResult)

    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
      finish()
      return
    }

    val kind = resolveWidgetKind(appWidgetId)
    val initialConfig = WidgetSnapshotStore.getWidgetConfig(this, appWidgetId, kind)
    val settings = runBlocking { runCatching { SettingsStore(this@WidgetConfigActivity).settingsFlow.first() }.getOrNull() }
    val activeCity = settings?.city ?: WidgetSnapshotStore.getActiveCity(this)
    val favorites = settings?.favorites.orEmpty()
    val unit = settings?.unit ?: WidgetSnapshotStore.getUnit(this)
    val cachedSnapshot =
      WidgetSnapshotStore.getSnapshot(this, initialConfig.customCity ?: activeCity)
        ?: WidgetSnapshot(cityName = activeCity.name)

    setContent {
      val scope = rememberCoroutineScope()
      WeatherGlassTheme(darkTheme = true, isFrost = false) {
        WidgetConfigScreen(
          kind = kind,
          initialConfig = initialConfig,
          activeCity = activeCity,
          favorites = favorites,
          snapshot = cachedSnapshot,
          lookupCitySnapshot = { targetCity ->
            WidgetSnapshotStore.getSnapshot(this@WidgetConfigActivity, targetCity)
          },
          unit = unit,
          onCancel = { finish() },
          onSave = { updatedConfig ->
            scope.launch {
              WidgetSnapshotStore.saveWidgetConfig(this@WidgetConfigActivity, updatedConfig)
              WidgetSnapshotStore.saveDefaultAppearanceForKind(
                this@WidgetConfigActivity,
                kind,
                updatedConfig.glassStyle,
                updatedConfig.tintId,
                updatedConfig.vividTint,
              )
              val manager = GlanceAppWidgetManager(this@WidgetConfigActivity)
              val glanceId = runCatching { manager.getGlanceIdBy(appWidgetId) }.getOrNull()
              if (glanceId != null) {
                WidgetSyncScheduler.updateSingleWidget(this@WidgetConfigActivity, kind, glanceId)
              }
              WidgetSyncScheduler.schedulePeriodicSync(this@WidgetConfigActivity)
              WidgetSyncScheduler.enqueueImmediateSync(this@WidgetConfigActivity)

              val resultIntent =
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
              setResult(Activity.RESULT_OK, resultIntent)
              finish()
            }
          },
        )
      }
    }
  }

  private fun resolveWidgetKind(widgetId: Int): WidgetKind {
    val providerName =
      runCatching {
        AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider?.className
      }.getOrNull()
    return when {
      providerName?.contains("MagneticStorm") == true -> WidgetKind.MAGNETIC_STORM
      providerName?.contains("MoonPhase") == true -> WidgetKind.MOON_PHASE
      providerName?.contains("AllInOne") == true -> WidgetKind.ALL_IN_ONE
      providerName?.contains("HourlyPrecip") == true -> WidgetKind.HOURLY_PRECIP
      providerName?.contains("Atmosphere") == true -> WidgetKind.ATMOSPHERE
      else -> WidgetKind.TEMP_WEATHER
    }
  }
}

@Composable
fun WidgetConfigScreen(
  kind: WidgetKind,
  initialConfig: WidgetInstanceConfig,
  activeCity: CityLocation,
  favorites: List<CityLocation>,
  snapshot: WidgetSnapshot,
  unit: TempUnit,
  onCancel: () -> Unit,
  onSave: (WidgetInstanceConfig) -> Unit,
  lookupCitySnapshot: (CityLocation) -> WidgetSnapshot? = { null },
) {
  val palette = LocalLiquidPalette.current
  var glassStyle by remember { mutableStateOf(initialConfig.glassStyle) }
  var selectedTintId by remember { mutableStateOf(initialConfig.tintId) }
  var vividTint by remember { mutableStateOf(initialConfig.vividTint) }
  var selectedCustomCity by remember { mutableStateOf(initialConfig.customCity) }
  var showCity by remember { mutableStateOf(initialConfig.showCity) }
  var showUpdatedTime by remember { mutableStateOf(initialConfig.showUpdatedTime) }
  var tapAction by remember { mutableStateOf(initialConfig.tapAction) }
  var previewSizeTier by remember { mutableStateOf(WidgetSizeTier.SQUARE_2X2) }

  val cityChoices: List<CityLocation?> =
    remember(activeCity, favorites) {
      buildList {
        add(null)
        favorites
          .filterNot { it.name == activeCity.name }
          .forEach { add(it) }
      }
    }

  val displaySnapshot =
    remember(snapshot, selectedCustomCity, activeCity) {
      val target = selectedCustomCity ?: activeCity
      when {
        snapshot.cityName == target.name -> snapshot
        else -> lookupCitySnapshot(target) ?: WidgetSnapshot(cityName = target.name, latitude = target.latitude, longitude = target.longitude)
      }
    }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(Color(0xFF0A1426), Color(0xFF152744), Color(0xFF0A1322))
          )
        ),
    contentAlignment = Alignment.TopCenter,
  ) {
    // Subtle decorative backdrop glow behind preview so glass transparency & tinting shine
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(Color(0x664DA6FF), Color.Transparent),
            center = Offset(size.width * 0.25f, size.height * 0.22f),
            radius = size.width * 0.55f,
          ),
        radius = size.width * 0.55f,
        center = Offset(size.width * 0.25f, size.height * 0.22f),
      )
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(Color(0x4D9F7AEA), Color.Transparent),
            center = Offset(size.width * 0.8f, size.height * 0.3f),
            radius = size.width * 0.45f,
          ),
        radius = size.width * 0.45f,
        center = Offset(size.width * 0.8f, size.height * 0.3f),
      )
    }

    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .widthIn(max = 580.dp)
          .safeDrawingPadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Настройка виджета",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = Color.White,
      )
      Text(
        text = "${kind.previewEmoji} ${kind.title} · по умолчанию 2×2, авто-масштаб (1×2 – 4×4)",
        style = MaterialTheme.typography.bodyMedium,
        color = palette.textSecondary,
      )

      // Size preview selector
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
          WidgetSizeTier.COMPACT_1X2 to "1×2",
          WidgetSizeTier.SQUARE_2X2 to "2×2",
          WidgetSizeTier.EXPANDED_4X4 to "4×4",
        ).forEach { (tier, label) ->
          val active = previewSizeTier == tier
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(if (active) palette.accent.copy(alpha = 0.32f) else Color(0x24FFFFFF))
                .border(1.dp, if (active) palette.accent else Color(0x3DFFFFFF), CircleShape)
                .clickable { previewSizeTier = tier }
                .padding(horizontal = 14.dp, vertical = 7.dp),
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.labelLarge,
              color = Color.White,
              fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            )
          }
        }
      }

      // Live tinted smoky-glass widget preview matching the home screen 1:1
      Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
      ) {
        WidgetComposePreviewCard(
          kind = kind,
          glassStyle = glassStyle,
          tintId = selectedTintId,
          vividTint = vividTint,
          sizeTier = previewSizeTier,
          snapshot = displaySnapshot,
          unit = unit,
          showCity = showCity,
          showUpdatedTime = showUpdatedTime,
        )
      }

      // 29-color smoky glass tint picker + saturation toggle
      WidgetColorTintPickerCard(
        selectedTintId = selectedTintId,
        onSelectTint = { selectedTintId = it },
        vividTint = vividTint,
        onToggleVividTint = { vividTint = it },
        vividSwitchTestTag = "widget_cfg_vivid_switch",
      )

      // Glass transparency selector
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0x241B2B45))
            .border(1.dp, Color(0x3DFFFFFF), RoundedCornerShape(26.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Плотность дымчатого стекла",
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
          fontWeight = FontWeight.SemiBold,
        )
        WidgetGlassStyle.entries.forEach { style ->
          val selected = glassStyle == style
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(if (selected) palette.accent.copy(alpha = 0.25f) else Color(0x14FFFFFF))
                .border(
                  1.dp,
                  if (selected) palette.accent else Color(0x2BFFFFFF),
                  RoundedCornerShape(18.dp),
                )
                .clickable { glassStyle = style }
                .padding(horizontal = 14.dp, vertical = 11.dp)
                .testTag("widget_glass_${style.key}"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = style.label,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              )
              Text(
                text = style.description,
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
              )
            }
            if (selected) {
              Text(
                text = "✓",
                color = palette.accent,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
              )
            }
          }
        }
      }

      // City & visibility options
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0x241B2B45))
            .border(1.dp, Color(0x3DFFFFFF), RoundedCornerShape(26.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Город и детали",
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
          fontWeight = FontWeight.SemiBold,
        )
        if (cityChoices.size > 1) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            cityChoices.take(4).forEach { cityOpt ->
              val isSel =
                if (cityOpt == null) selectedCustomCity == null
                else selectedCustomCity?.name == cityOpt.name
              Box(
                modifier =
                  Modifier
                    .clip(CircleShape)
                    .background(if (isSel) palette.accent.copy(alpha = 0.28f) else Color(0x16FFFFFF))
                    .border(1.dp, if (isSel) palette.accent else Color(0x33FFFFFF), CircleShape)
                    .clickable { selectedCustomCity = cityOpt }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
              ) {
                Text(
                  text = cityOpt?.name ?: "Как в приложении (${activeCity.name})",
                  style = MaterialTheme.typography.labelMedium,
                  color = Color.White,
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Показывать город", color = Color.White, style = MaterialTheme.typography.bodyMedium)
          Switch(
            checked = showCity,
            onCheckedChange = { showCity = it },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SuccessGreen),
            modifier = Modifier.testTag("widget_cfg_show_city"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Обновлять данные по тапу", color = Color.White, style = MaterialTheme.typography.bodyMedium)
          Switch(
            checked = tapAction == WidgetTapAction.REFRESH,
            onCheckedChange = { tapAction = if (it) WidgetTapAction.REFRESH else WidgetTapAction.OPEN_APP },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SuccessGreen),
            modifier = Modifier.testTag("widget_cfg_tap_refresh"),
          )
        }
        Text(
          text = tapAction.description,
          style = MaterialTheme.typography.labelSmall,
          color = palette.textSecondary,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onCancel,
          shape = CircleShape,
          modifier = Modifier.weight(1f),
        ) {
          Text("Отмена", color = Color.White)
        }
        Button(
          onClick = {
            onSave(
              WidgetInstanceConfig(
                appWidgetId = initialConfig.appWidgetId,
                glassStyle = glassStyle,
                tintId = selectedTintId,
                customCity = selectedCustomCity,
                showCity = showCity,
                showUpdatedTime = showUpdatedTime,
                tapAction = tapAction,
                vividTint = vividTint,
              )
            )
          },
          shape = CircleShape,
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
          modifier = Modifier.weight(1.4f).testTag("widget_cfg_save_button"),
        ) {
          Text("Сохранить виджет", fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetColorTintPickerCard(
  selectedTintId: String,
  onSelectTint: (String) -> Unit,
  modifier: Modifier = Modifier,
  vividTint: Boolean = false,
  onToggleVividTint: ((Boolean) -> Unit)? = null,
  vividSwitchTestTag: String = "widget_vivid_tint_switch",
) {
  val palette = LocalLiquidPalette.current
  val selectedTint = findWidgetTint(selectedTintId)

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(26.dp))
        .background(if (palette.isDark) Color(0x241B2B45) else palette.chipBg)
        .border(1.dp, if (palette.isDark) Color(0x3DFFFFFF) else palette.glassOuterBorder, RoundedCornerShape(26.dp))
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(
          text = "Цвет стекла (${WIDGET_GLASS_PALETTE.size} оттенков)",
          style = MaterialTheme.typography.titleMedium,
          color = palette.textPrimary,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "Оттенок: ${selectedTint.name}",
          style = MaterialTheme.typography.labelMedium,
          color = Color(selectedTint.accentArgb),
          fontWeight = FontWeight.Medium,
        )
      }
      Box(
        modifier =
          Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                listOf(Color(selectedTint.tintTopArgb), Color(selectedTint.swatchArgb))
              )
            )
            .border(1.5.dp, Color(selectedTint.rimArgb), CircleShape),
      )
    }

    FlowRow(
      modifier = Modifier.fillMaxWidth().testTag("widget_color_palette_grid"),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      WIDGET_GLASS_PALETTE.forEach { tint ->
        val isSelected = tint.id == selectedTint.id
        Box(
          modifier =
            Modifier
              .size(38.dp)
              .clip(CircleShape)
              .background(
                Brush.linearGradient(
                  listOf(
                    Color(tint.swatchArgb).copy(alpha = 0.88f),
                    Color(tint.tintBottomArgb).copy(alpha = 0.92f),
                  )
                )
              )
              .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) Color.White else Color(tint.rimArgb).copy(alpha = 0.55f),
                shape = CircleShape,
              )
              .semantics { contentDescription = tint.name }
              .clickable { onSelectTint(tint.id) }
              .testTag("widget_tint_${tint.id}"),
          contentAlignment = Alignment.Center,
        ) {
          if (isSelected) {
            Icon(
              imageVector = Icons.Rounded.Check,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }

    if (onToggleVividTint != null) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (palette.isDark) Color(0x18FFFFFF) else palette.chipBg.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            text = "Насыщенный оттенок",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
          )
          Text(
            text = if (vividTint) "Сочный цветной хрусталь" else "Мягкая дымка стекла",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
          )
        }
        Switch(
          checked = vividTint,
          onCheckedChange = onToggleVividTint,
          colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(selectedTint.swatchArgb)),
          modifier = Modifier.testTag(vividSwitchTestTag),
        )
      }
    }
  }
}

@Composable
fun WidgetComposePreviewCard(
  kind: WidgetKind,
  glassStyle: WidgetGlassStyle,
  tintId: String = DEFAULT_WIDGET_TINT_ID,
  sizeTier: WidgetSizeTier,
  snapshot: WidgetSnapshot,
  unit: TempUnit,
  showCity: Boolean = defaultShowCityForKind(kind),
  @Suppress("UNUSED_PARAMETER") showUpdatedTime: Boolean = false,
  compactGridMode: Boolean = false,
  vividTint: Boolean = false,
) {
  val tint = remember(tintId) { findWidgetTint(tintId) }

  val cardWidth =
    if (compactGridMode) 144.dp
    else when (sizeTier) {
      WidgetSizeTier.COMPACT_1X2 -> 114.dp
      WidgetSizeTier.SQUARE_2X2 -> 196.dp
      WidgetSizeTier.WIDE_3X2 -> 288.dp
      WidgetSizeTier.EXPANDED_4X4 -> 304.dp
    }
  val cardHeight =
    if (compactGridMode) 144.dp
    else when (sizeTier) {
      WidgetSizeTier.COMPACT_1X2 -> 170.dp
      WidgetSizeTier.SQUARE_2X2 -> 196.dp
      WidgetSizeTier.WIDE_3X2 -> 182.dp
      WidgetSizeTier.EXPANDED_4X4 -> 268.dp
    }

  val moon = remember { MoonPhaseCalculator.calculate() }
  val slots = remember(snapshot) { snapshot.hourlySlots.take(5) }
  val tempStr = formatTemp(snapshot.tempC, unit)
  val kpStr = snapshot.currentKp?.let { formatKp(it) } ?: "–"
  val windStr = formatWind(snapshot.windKmh)
  val humPct = snapshot.humidityPercent
  val humText = humPct?.let { "$it%" } ?: "–"

  val backdropBmp =
    remember(tint.id, glassStyle, kind, vividTint) {
      WidgetVectorArtwork.renderTintedGlassBackdropBitmap(tint, glassStyle, kind, 256, 256, vividTint = vividTint)
    }
  val heroIconBmp =
    remember(tint.id, snapshot.weatherCode, snapshot.isDay) {
      WidgetVectorArtwork.renderWeatherGlassIconBitmap(snapshot.weatherCode, snapshot.isDay, tint, 92)
    }
  val slotIconsBmp =
    remember(tint.id, slots, snapshot.weatherCode, snapshot.isDay) {
      slots.map { slot ->
        WidgetVectorArtwork.renderWeatherGlassIconBitmap(
          slot.weatherCode ?: snapshot.weatherCode,
          (slot.isDay ?: if (snapshot.isDay) 1 else 0) == 1,
          tint,
          44,
        )
      }
    }

  Box(
    modifier =
      Modifier
        .width(cardWidth)
        .height(cardHeight)
        .clip(RoundedCornerShape(24.dp)),
  ) {
    Image(
      bitmap = backdropBmp.asImageBitmap(),
      contentDescription = null,
      contentScale = ContentScale.FillBounds,
      modifier = Modifier.fillMaxSize(),
    )

    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(
            if (compactGridMode) 12.dp
            else if (sizeTier == WidgetSizeTier.EXPANDED_4X4) 18.dp
            else 14.dp
          ),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      when (kind) {
        WidgetKind.ATMOSPHERE -> {
          val compassBmp =
            remember(tint.id, snapshot.windKmh, snapshot.windDirectionDeg) {
              WidgetVectorArtwork.renderWindCompassBitmap(snapshot.windKmh, snapshot.windDirectionDeg, tint, 180)
            }
          val arcBmp =
            remember(tint.id, humPct) {
              WidgetVectorArtwork.renderHumidityArcBitmap(humPct, tint, 110, 76, includeText = false)
            }
          val windGlyph = remember(tint.id) { WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.WIND, tint, 32) }
          val statusRing = remember(tint.id) { WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.STATUS_RING, tint, 30) }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            if (showCity) {
              Text(
                text = if (sizeTier == WidgetSizeTier.COMPACT_1X2) snapshot.cityName else "${snapshot.cityName} ▾",
                color = Color(0xE8F2F7FF),
                fontSize = if (compactGridMode) 10.5.sp else 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
              )
            } else {
              Spacer(Modifier.width(1.dp))
            }
            if (sizeTier != WidgetSizeTier.COMPACT_1X2) {
              Image(bitmap = statusRing.asImageBitmap(), contentDescription = null, modifier = Modifier.size(13.dp))
            }
          }

          Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Image(
              bitmap = compassBmp.asImageBitmap(),
              contentDescription = "Компас ветра",
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(if (compactGridMode) 58.dp else if (sizeTier == WidgetSizeTier.COMPACT_1X2) 60.dp else if (sizeTier == WidgetSizeTier.EXPANDED_4X4) 114.dp else 74.dp),
            )
          }

          if (sizeTier == WidgetSizeTier.COMPACT_1X2) {
            Column {
              Text(windStr, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              Text("Влага $humText", color = Color(0xCCDAE7FA), fontSize = 10.sp)
            }
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Image(bitmap = windGlyph.asImageBitmap(), contentDescription = null, modifier = Modifier.size(11.dp))
                  Spacer(Modifier.width(3.dp))
                  Text("Ветер", color = Color(0xB3C8D9F0), fontSize = if (compactGridMode) 8.sp else 9.5.sp)
                }
                Text(windStr, color = Color.White, fontSize = if (compactGridMode) 10.sp else 12.sp, fontWeight = FontWeight.Bold)
              }
              Box(
                modifier = Modifier.size(width = if (compactGridMode) 48.dp else 60.dp, height = if (compactGridMode) 33.dp else 40.dp),
                contentAlignment = Alignment.BottomCenter,
              ) {
                Image(bitmap = arcBmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                Text(humText, color = Color.White, fontSize = if (compactGridMode) 9.sp else 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
              }
            }
          }
        }

        WidgetKind.MAGNETIC_STORM -> {
          val kpSeries =
            remember(snapshot) {
              when {
                snapshot.kpCurvePoints.size >= 2 -> snapshot.kpCurvePoints
                snapshot.kpDays.isNotEmpty() -> snapshot.kpDays.map { it.maxKp }
                snapshot.currentKp != null -> listOf(snapshot.currentKp)
                else -> emptyList()
              }
            }
          val splineBmp =
            remember(tint.id, kpSeries) {
              WidgetVectorArtwork.renderKpSplineBitmap(kpSeries, tint, 210, 92)
            }
          val kpInfo = snapshot.currentKp?.let { classifyKp(it) }
          val minKp = snapshot.kpDays.minOfOrNull { it.maxKp } ?: snapshot.kpCurvePoints.minOrNull() ?: snapshot.currentKp
          val maxKp = snapshot.maxKp7d

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
          ) {
            Column {
              Text(
                text = "Kp $kpStr",
                color = Color.White,
                fontSize = if (compactGridMode) 20.sp else if (sizeTier == WidgetSizeTier.COMPACT_1X2) 21.sp else 26.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = kpInfo?.title ?: "Ожидание NOAA",
                color = Color(0xCCDCE9FA),
                fontSize = if (compactGridMode) 9.5.sp else 11.sp,
                fontWeight = FontWeight.Medium,
              )
            }
            if (sizeTier != WidgetSizeTier.COMPACT_1X2) {
              Column(horizontalAlignment = Alignment.End) {
                Text("Макс · Мин", color = Color(0x9EC2D6F0), fontSize = if (compactGridMode) 8.sp else 9.sp)
                Text(
                  text = if (minKp != null && maxKp != null) "${formatKp(minKp)}–${formatKp(maxKp)}" else "–",
                  color = Color(0xD8DCE9FA),
                  fontSize = if (compactGridMode) 9.sp else 10.5.sp,
                )
              }
            }
          }

          Image(
            bitmap = splineBmp.asImageBitmap(),
            contentDescription = "График Kp",
            contentScale = ContentScale.FillBounds,
            modifier =
              Modifier
                .fillMaxWidth()
                .height(if (compactGridMode) 52.dp else if (sizeTier == WidgetSizeTier.EXPANDED_4X4) 104.dp else 66.dp),
          )
        }

        WidgetKind.TEMP_WEATHER -> {
          val tempStyle =
            androidx.compose.ui.text.TextStyle(
              fontFamily = RubikDisplayFamily,
              fontWeight = FontWeight.ExtraBold,
              fontSize =
                when {
                  compactGridMode -> 27.sp
                  sizeTier == WidgetSizeTier.COMPACT_1X2 -> 28.sp
                  sizeTier == WidgetSizeTier.EXPANDED_4X4 -> 46.sp
                  else -> 36.sp
                },
              letterSpacing = (-1.2).sp,
              textGeometricTransform = TextGeometricTransform(scaleX = 0.86f),
              color = Color.White,
            )

          if (sizeTier == WidgetSizeTier.COMPACT_1X2) {
            if (showCity) {
              Text(text = snapshot.cityName, color = Color(0xD8DCE9FA), fontSize = 10.sp, maxLines = 1)
            }
            Column(
              modifier = Modifier.fillMaxWidth().weight(1f),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Image(bitmap = heroIconBmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(34.dp))
              Text(tempStr, style = tempStyle)
            }
            if (slots.isNotEmpty()) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                slots.take(2).forEachIndexed { idx, slot ->
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(hourlySlotDisplayLabel(idx, slot), color = Color(0x9EC2D6F0), fontSize = 8.5.sp)
                    Text(formatTemp(slot.tempC, unit), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            } else {
              Text(
                text = weatherVisual(snapshot.weatherCode, !snapshot.isDay).label,
                color = Color(0x9EC2D6F0),
                fontSize = 8.5.sp,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
              )
            }
          } else {
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
              if (showCity) {
                Text(
                  text = snapshot.cityName,
                  color = Color(0xD8DCE9FA),
                  fontSize = if (compactGridMode) 9.5.sp else 10.5.sp,
                  maxLines = 1,
                  modifier = Modifier.align(Alignment.TopStart),
                )
              }
              Image(
                bitmap = heroIconBmp.asImageBitmap(),
                contentDescription = weatherVisual(snapshot.weatherCode, !snapshot.isDay).label,
                contentScale = ContentScale.Fit,
                modifier =
                  Modifier
                    .align(Alignment.TopEnd)
                    .size(if (compactGridMode) 24.dp else if (sizeTier == WidgetSizeTier.EXPANDED_4X4) 44.dp else 30.dp),
              )
              Text(
                text = tempStr,
                style = tempStyle,
                modifier =
                  Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (showCity) 12.dp else if (compactGridMode) 4.dp else 6.dp),
              )
            }
            if (slots.isNotEmpty()) {
              Row(modifier = Modifier.fillMaxWidth()) {
                slots.forEachIndexed { idx, slot ->
                  Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                      text = hourlySlotDisplayLabel(idx, slot),
                      color = Color(0x9EC2D6F0),
                      fontSize = if (compactGridMode) 6.5.sp else 7.8.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Clip,
                    )
                    Spacer(Modifier.height(if (compactGridMode) 1.dp else 2.dp))
                    Image(
                      bitmap = slotIconsBmp[idx].asImageBitmap(),
                      contentDescription = null,
                      modifier = Modifier.size(if (compactGridMode) 12.dp else 14.dp),
                    )
                    Spacer(Modifier.height(if (compactGridMode) 1.dp else 2.dp))
                    Text(
                      text = formatTemp(slot.tempC, unit),
                      color = Color(0xE8DCE9FA),
                      fontSize = if (compactGridMode) 8.2.sp else 9.5.sp,
                      fontWeight = FontWeight.Medium,
                    )
                  }
                }
              }
            } else {
              Text(
                text = weatherVisual(snapshot.weatherCode, !snapshot.isDay).label,
                color = Color(0x9EC2D6F0),
                fontSize = if (compactGridMode) 8.5.sp else 10.sp,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        WidgetKind.MOON_PHASE -> {
          val orbitalMoonBmp =
            remember(tint.id, moon.phaseFraction, moon.illuminationPercent) {
              WidgetVectorArtwork.renderOrbitalMoonBitmap(moon.phaseFraction, moon.illuminationPercent, tint, 180, includeText = false)
            }
          val riseBmp = remember(tint.id) { WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.SUNRISE, tint, 28) }
          val setBmp = remember(tint.id) { WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.SUNSET, tint, 28) }

          Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Image(
              bitmap = orbitalMoonBmp.asImageBitmap(),
              contentDescription = moon.phaseName,
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(
                if (compactGridMode) 62.dp
                else if (sizeTier == WidgetSizeTier.COMPACT_1X2) 58.dp
                else if (sizeTier == WidgetSizeTier.EXPANDED_4X4) 114.dp
                else 80.dp
              ),
            )
            Text(
              text = "~${moon.illuminationPercent}%",
              color = Color.White,
              fontSize = if (compactGridMode || sizeTier == WidgetSizeTier.COMPACT_1X2) 10.sp else 12.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(start = if (compactGridMode) 10.dp else 14.dp),
            )
          }

          if (sizeTier == WidgetSizeTier.COMPACT_1X2) {
            Text(moon.shortName, color = Color(0xD4DCE9FA), fontSize = 10.sp, maxLines = 1)
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Bottom,
            ) {
              Column(horizontalAlignment = Alignment.Start) {
                Image(bitmap = riseBmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(if (compactGridMode) 9.5.dp else 12.dp))
                Text("Восход", color = Color(0x9EC2D6F0), fontSize = if (compactGridMode) 7.5.sp else 8.8.sp)
                Text(snapshot.sunriseTime.ifBlank { "–" }, color = Color.White, fontSize = if (compactGridMode) 9.sp else 11.sp, fontWeight = FontWeight.Bold)
              }
              Column(horizontalAlignment = Alignment.End) {
                Image(bitmap = setBmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(if (compactGridMode) 9.5.dp else 12.dp))
                Text("Закат", color = Color(0x9EC2D6F0), fontSize = if (compactGridMode) 7.5.sp else 8.8.sp)
                Text(snapshot.sunsetTime.ifBlank { "–" }, color = Color.White, fontSize = if (compactGridMode) 9.sp else 11.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        WidgetKind.ALL_IN_ONE -> {
          val windGlyph = remember(tint.id) { WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.WIND, tint, 28) }
          val dropGlyph = remember(tint.id) { WidgetVectorArtwork.renderMiniGlyphBitmap(MiniGlyphType.DROPLET, tint, 28) }

          if (sizeTier == WidgetSizeTier.COMPACT_1X2) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tempStr, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(4.dp))
                Image(bitmap = heroIconBmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(26.dp))
              }
              Text("Kp $kpStr", color = Color(tint.accentArgb), fontSize = 11.sp, fontWeight = FontWeight.Bold)
              Text("$windStr · $humText", color = Color(0xCCDCE9FA), fontSize = 10.sp)
            }
          } else {
            Row(
              modifier = Modifier.fillMaxWidth().weight(1f),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = tempStr,
                  color = Color.White,
                  fontSize = if (compactGridMode) 22.sp else if (sizeTier == WidgetSizeTier.EXPANDED_4X4) 34.sp else 28.sp,
                  fontWeight = FontWeight.Medium,
                )
                Image(
                  bitmap = heroIconBmp.asImageBitmap(),
                  contentDescription = null,
                  modifier = Modifier.size(if (compactGridMode) 30.dp else if (sizeTier == WidgetSizeTier.EXPANDED_4X4) 48.dp else 38.dp),
                )
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compactGridMode) 2.dp else 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Image(bitmap = windGlyph.asImageBitmap(), contentDescription = null, modifier = Modifier.size(if (compactGridMode) 10.dp else 12.dp))
                  Spacer(Modifier.width(3.dp))
                  Column {
                    Text("Ветер", color = Color(0x9EC2D6F0), fontSize = if (compactGridMode) 7.5.sp else 8.5.sp)
                    Text(windStr, color = Color.White, fontSize = if (compactGridMode) 9.sp else 10.5.sp, fontWeight = FontWeight.Bold)
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Image(bitmap = dropGlyph.asImageBitmap(), contentDescription = null, modifier = Modifier.size(if (compactGridMode) 10.dp else 12.dp))
                  Spacer(Modifier.width(3.dp))
                  Column {
                    Text("Влажность", color = Color(0x9EC2D6F0), fontSize = if (compactGridMode) 7.5.sp else 8.5.sp)
                    Text(humText, color = Color.White, fontSize = if (compactGridMode) 9.sp else 10.5.sp, fontWeight = FontWeight.Bold)
                  }
                }
                Text("Kp $kpStr", color = Color(0xFF8CE99A), fontSize = if (compactGridMode) 10.sp else 12.sp, fontWeight = FontWeight.Bold)
              }
            }

            if (slots.isNotEmpty()) {
              Row(modifier = Modifier.fillMaxWidth()) {
                slots.forEachIndexed { idx, slot ->
                  Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(hourlySlotDisplayLabel(idx, slot), color = Color(0x9EC2D6F0), fontSize = if (compactGridMode) 6.8.sp else 8.sp, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Image(bitmap = slotIconsBmp[idx].asImageBitmap(), contentDescription = null, modifier = Modifier.size(if (compactGridMode) 12.dp else 15.dp))
                    Spacer(Modifier.height(2.dp))
                    Text(formatTemp(slot.tempC, unit), color = Color(0xE8DCE9FA), fontSize = if (compactGridMode) 8.5.sp else 10.sp)
                  }
                }
              }
            } else {
              Text(
                text = weatherVisual(snapshot.weatherCode, !snapshot.isDay).label,
                color = Color(0x9EC2D6F0),
                fontSize = if (compactGridMode) 8.5.sp else 10.sp,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        WidgetKind.HOURLY_PRECIP -> {
          val curveBmp =
            remember(tint.id, slots, snapshot.tempC) {
              WidgetVectorArtwork.renderHourlyCurveBitmap(slots.mapNotNull { it.tempC ?: snapshot.tempC }, tint, 210, 46)
            }
          val capsuleBmp =
            remember(tint.id, glassStyle, vividTint) {
              WidgetVectorArtwork.renderGlassCapsuleBitmap(tint, glassStyle, highlighted = true, 68, 110, 0.28f, vividTint = vividTint)
            }
          val bannerBmp =
            remember(tint.id, glassStyle, vividTint) {
              WidgetVectorArtwork.renderGlassCapsuleBitmap(tint, glassStyle, highlighted = false, 210, 56, 0.34f, vividTint = vividTint)
            }
          val precipBannerText =
            snapshot.precipAlertText.ifBlank {
              if (snapshot.hasWeatherData) "Без осадков 12ч" else "Ожидание прогноза"
            }

          Text(
            text = if (sizeTier == WidgetSizeTier.COMPACT_1X2) "Часы" else "Почасовой прогноз",
            color = Color(0xE8F2F7FF),
            fontSize = if (compactGridMode) 10.sp else 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
          )

          if (sizeTier == WidgetSizeTier.COMPACT_1X2) {
            if (slots.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                slots.take(2).forEachIndexed { idx, slot ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(hourlySlotDisplayLabel(idx, slot), color = Color(0xCCDCE9FA), fontSize = 10.sp)
                    Image(bitmap = slotIconsBmp[idx].asImageBitmap(), contentDescription = null, modifier = Modifier.size(15.dp))
                    Text(formatTemp(slot.tempC, unit), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            } else {
              Text("Нет данных", color = Color(0x9EC2D6F0), fontSize = 9.5.sp)
            }
            Text(
              text = precipBannerText,
              color = Color(tint.accentArgb),
              fontSize = 9.5.sp,
              maxLines = 2,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth(),
            )
          } else {
            val visibleSlots = if (sizeTier == WidgetSizeTier.SQUARE_2X2) slots.take(4) else slots.take(5)
            Box(
              modifier = Modifier.fillMaxWidth().weight(1f),
              contentAlignment = Alignment.Center,
            ) {
              if (visibleSlots.isNotEmpty()) {
                Image(
                  bitmap = curveBmp.asImageBitmap(),
                  contentDescription = null,
                  contentScale = ContentScale.FillBounds,
                  modifier = Modifier.fillMaxWidth().height(if (compactGridMode) 22.dp else 30.dp),
                )
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                  visibleSlots.forEachIndexed { idx, slot ->
                    val isNow = idx == 0
                    Box(
                      modifier = Modifier.weight(1f).clip(RoundedCornerShape(if (compactGridMode) 10.dp else 13.dp)),
                      contentAlignment = Alignment.Center,
                    ) {
                      if (isNow) {
                        Image(
                          bitmap = capsuleBmp.asImageBitmap(),
                          contentDescription = null,
                          contentScale = ContentScale.FillBounds,
                          modifier = Modifier.matchParentSize(),
                        )
                      }
                      Column(
                        modifier = Modifier.padding(vertical = if (compactGridMode) 4.dp else 6.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                      ) {
                        Text(
                          text = hourlySlotDisplayLabel(idx, slot),
                          color = if (isNow) Color.White else Color(0x9EC2D6F0),
                          fontSize = if (compactGridMode) 7.sp else 8.5.sp,
                          maxLines = 1,
                        )
                        Spacer(Modifier.height(if (compactGridMode) 2.dp else 4.dp))
                        Image(
                          bitmap = slotIconsBmp[idx].asImageBitmap(),
                          contentDescription = null,
                          modifier = Modifier.size(if (compactGridMode) 13.dp else 17.dp),
                        )
                        Spacer(Modifier.height(if (compactGridMode) 2.dp else 4.dp))
                        Text(
                          text = formatTemp(slot.tempC, unit),
                          color = Color.White,
                          fontSize = if (compactGridMode) 8.5.sp else 10.5.sp,
                          fontWeight = FontWeight.Bold,
                        )
                      }
                    }
                  }
                }
              } else {
                Text(
                  text = "Ожидание почасовых данных",
                  color = Color(0x9EC2D6F0),
                  fontSize = if (compactGridMode) 8.5.sp else 10.sp,
                  textAlign = TextAlign.Center,
                )
              }
            }

            Box(
              modifier = Modifier.fillMaxWidth().height(if (compactGridMode) 25.dp else 34.dp).clip(RoundedCornerShape(if (compactGridMode) 11.dp else 14.dp)),
              contentAlignment = Alignment.Center,
            ) {
              Image(
                bitmap = bannerBmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
              )
              Text(
                text = precipBannerText,
                color = Color(0xE8DCE9FA),
                fontSize = if (compactGridMode) 8.sp else 9.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp),
              )
            }
          }
        }
      }
    }
  }
}
