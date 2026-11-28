package com.example.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.TempUnit
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.LocalLiquidPalette
import kotlinx.coroutines.launch

private data class WeatherPreviewCondition(
  val id: String,
  val label: String,
  val weatherCode: Int?,
  val isDay: Boolean?,
)

private val PREVIEW_CONDITIONS =
  listOf(
    WeatherPreviewCondition("live", "Текущая", null, null),
    WeatherPreviewCondition("clear_day", "☀️ Ясно", 0, true),
    WeatherPreviewCondition("clear_night", "🌙 Ночь", 0, false),
    WeatherPreviewCondition("cloudy", "☁️ Облачно", 3, true),
    WeatherPreviewCondition("rain", "🌧 Дождь", 61, true),
    WeatherPreviewCondition("snow", "❄️ Снег", 71, true),
    WeatherPreviewCondition("storm", "⛈ Гроза", 95, true),
  )

@Composable
fun WidgetSettingsCard(
  isSnowActive: Boolean,
  isShaken: Boolean,
  snowGeneration: Long,
  onOpenGallery: () -> Unit,
  onShedSnow: (String) -> Unit,
) {
  val palette = LocalLiquidPalette.current
  LiquidGlassCard(
    cardId = "settings_widgets",
    isSnowActive = isSnowActive,
    isShaken = isShaken,
    snowGeneration = snowGeneration,
    onShedSnow = onShedSnow,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = "Виджеты рабочего стола",
        style = MaterialTheme.typography.titleSmall,
        color = palette.textSecondary,
      )
      Text(
        text = "6 стеклянных виджетов (по умолчанию 2×2 с авто-масштабом под любую сетку экрана), 29 оттенков стекла и векторные иконки погоды. Обновление каждые 15 мин и по нажатию.",
        style = MaterialTheme.typography.labelMedium,
        color = palette.textSecondary,
      )
      Button(
        onClick = onOpenGallery,
        shape = CircleShape,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f),
            contentColor = palette.accent,
          ),
        modifier = Modifier.fillMaxWidth().testTag("open_widget_gallery_button"),
      ) {
        Text("Открыть витрину виджетов (6)", fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetGallerySheet(
  snapshot: WidgetSnapshot,
  unit: TempUnit,
  onDismiss: () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var selectedKind by remember { mutableStateOf<WidgetKind?>(null) }
  var selectedStyle by remember { mutableStateOf(WidgetSnapshotStore.getDefaultGlassStyle(context)) }
  var selectedTintId by remember { mutableStateOf(WidgetSnapshotStore.getDefaultTintId(context)) }
  var selectedVividTint by remember { mutableStateOf(WidgetSnapshotStore.getDefaultVividTint(context)) }
  var selectedTier by remember { mutableStateOf(WidgetSizeTier.SQUARE_2X2) }
  var previewConditionId by remember { mutableStateOf("live") }
  var statusHint by remember { mutableStateOf<String?>(null) }

  BackHandler(enabled = selectedKind != null) {
    selectedKind = null
    statusHint = null
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = palette.textPrimary,
    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      val currentKind = selectedKind
      if (currentKind == null) {
        // Step 1: Pick one of the 6 widget variations arranged in the mockup's 3x2 grid
        Text(
          text = "Выберите виджет",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary,
        )
        Text(
          text = "Нажмите на нужную вариацию — откроется окно выбора из 29 оттенков стекла перед добавлением на экран.",
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
        )

        val gridRows =
          listOf(
            WidgetKind.ATMOSPHERE to WidgetKind.MAGNETIC_STORM,
            WidgetKind.TEMP_WEATHER to WidgetKind.MOON_PHASE,
            WidgetKind.ALL_IN_ONE to WidgetKind.HOURLY_PRECIP,
          )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          gridRows.forEach { (leftKind, rightKind) ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              WidgetVariantGridTile(
                kind = leftKind,
                glassStyle = WidgetSnapshotStore.getDefaultGlassStyleForKind(context, leftKind),
                tintId = WidgetSnapshotStore.getDefaultTintIdForKind(context, leftKind),
                vividTint = WidgetSnapshotStore.getDefaultVividTintForKind(context, leftKind),
                snapshot = snapshot,
                unit = unit,
                modifier = Modifier.weight(1f),
                onClick = {
                  selectedKind = leftKind
                  selectedTintId = WidgetSnapshotStore.getDefaultTintIdForKind(context, leftKind)
                  selectedStyle = WidgetSnapshotStore.getDefaultGlassStyleForKind(context, leftKind)
                  selectedVividTint = WidgetSnapshotStore.getDefaultVividTintForKind(context, leftKind)
                  previewConditionId = "live"
                  statusHint = null
                },
              )
              WidgetVariantGridTile(
                kind = rightKind,
                glassStyle = WidgetSnapshotStore.getDefaultGlassStyleForKind(context, rightKind),
                tintId = WidgetSnapshotStore.getDefaultTintIdForKind(context, rightKind),
                vividTint = WidgetSnapshotStore.getDefaultVividTintForKind(context, rightKind),
                snapshot = snapshot,
                unit = unit,
                modifier = Modifier.weight(1f),
                onClick = {
                  selectedKind = rightKind
                  selectedTintId = WidgetSnapshotStore.getDefaultTintIdForKind(context, rightKind)
                  selectedStyle = WidgetSnapshotStore.getDefaultGlassStyleForKind(context, rightKind)
                  selectedVividTint = WidgetSnapshotStore.getDefaultVividTintForKind(context, rightKind)
                  previewConditionId = "live"
                  statusHint = null
                },
              )
            }
          }
        }
      } else {
        // Step 2: Dedicated 29-color glass tint window for the chosen widget variation
        val activeCondition = PREVIEW_CONDITIONS.firstOrNull { it.id == previewConditionId } ?: PREVIEW_CONDITIONS.first()
        val previewSnapshot =
          remember(snapshot, activeCondition) {
            if (activeCondition.weatherCode == null) snapshot
            else {
              val wCode = activeCondition.weatherCode
              val dayFlag = activeCondition.isDay ?: snapshot.isDay
              val updatedSlots =
                snapshot.hourlySlots.mapIndexed { idx, slot ->
                  if (idx == 0) slot.copy(weatherCode = wCode, isDay = if (dayFlag) 1 else 0)
                  else slot
                }
              snapshot.copy(
                weatherCode = wCode,
                isDay = dayFlag,
                hourlySlots = updatedSlots,
                hasWeatherData = true,
              )
            }
          }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier =
              Modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .background(palette.chipBg)
                .border(1.dp, palette.glassOuterBorder, CircleShape)
                .clickable {
                  selectedKind = null
                  statusHint = null
                }
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("widget_step_back"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Назад к выбору виджета",
              tint = palette.textPrimary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Назад",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = palette.textPrimary,
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${currentKind.previewEmoji} ${currentKind.title}",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = palette.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = currentKind.subtitle,
              style = MaterialTheme.typography.labelMedium,
              color = palette.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(24.dp))
              .background(Color(0xFF0A1424))
              .padding(vertical = 16.dp),
          contentAlignment = Alignment.Center,
        ) {
          WidgetComposePreviewCard(
            kind = currentKind,
            glassStyle = selectedStyle,
            tintId = selectedTintId,
            vividTint = selectedVividTint,
            sizeTier = selectedTier,
            snapshot = previewSnapshot,
            unit = unit,
          )
        }

        // Weather condition switcher to preview luminous glass icons dynamically
        if (currentKind == WidgetKind.TEMP_WEATHER || currentKind == WidgetKind.ALL_IN_ONE || currentKind == WidgetKind.HOURLY_PRECIP) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PREVIEW_CONDITIONS.forEach { cond ->
              val active = previewConditionId == cond.id
              Box(
                modifier =
                  Modifier
                    .heightIn(min = 38.dp)
                    .clip(CircleShape)
                    .background(if (active) palette.accent.copy(alpha = 0.22f) else palette.chipBg)
                    .border(1.dp, if (active) palette.accent else palette.glassOuterBorder, CircleShape)
                    .clickable { previewConditionId = cond.id }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("widget_preview_cond_${cond.id}"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = cond.label,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (active) palette.accent else palette.textPrimary,
                  maxLines = 1,
                )
              }
            }
          }
        }

        // Size tier chips
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf(
            WidgetSizeTier.COMPACT_1X2 to "1×2",
            WidgetSizeTier.SQUARE_2X2 to "2×2",
            WidgetSizeTier.EXPANDED_4X4 to "4×4",
          ).forEach { (tier, label) ->
            val active = selectedTier == tier
            Box(
              modifier =
                Modifier
                  .heightIn(min = 42.dp)
                  .clip(CircleShape)
                  .background(if (active) palette.accent.copy(alpha = 0.20f) else palette.chipBg)
                  .border(1.dp, if (active) palette.accent else palette.glassOuterBorder, CircleShape)
                  .clickable { selectedTier = tier }
                  .padding(horizontal = 14.dp, vertical = 9.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) palette.accent else palette.textPrimary,
              )
            }
          }
        }

        // 29-color smoky glass tint picker + saturation toggle dedicated to the selected widget
        WidgetColorTintPickerCard(
          selectedTintId = selectedTintId,
          onSelectTint = { tintId ->
            selectedTintId = tintId
            WidgetSnapshotStore.saveDefaultAppearanceForKind(context, currentKind, selectedStyle, tintId, selectedVividTint)
            WidgetSnapshotStore.saveDefaultAppearance(context, selectedStyle, tintId, selectedVividTint)
            scope.launch { WidgetSyncScheduler.updateAllPlacedWidgets(context) }
          },
          vividTint = selectedVividTint,
          onToggleVividTint = { vivid ->
            selectedVividTint = vivid
            WidgetSnapshotStore.saveDefaultAppearanceForKind(context, currentKind, selectedStyle, selectedTintId, vivid)
            WidgetSnapshotStore.saveDefaultAppearance(context, selectedStyle, selectedTintId, vivid)
            scope.launch { WidgetSyncScheduler.updateAllPlacedWidgets(context) }
          },
          vividSwitchTestTag = "widget_gallery_vivid_switch",
        )

        // Glass density selector
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          WidgetGlassStyle.entries.forEach { style ->
            val active = selectedStyle == style
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .heightIn(min = 44.dp)
                  .clip(CircleShape)
                  .background(if (active) palette.accent.copy(alpha = 0.20f) else palette.chipBg)
                  .border(1.dp, if (active) palette.accent else palette.glassOuterBorder, CircleShape)
                  .clickable {
                    selectedStyle = style
                    WidgetSnapshotStore.saveDefaultAppearanceForKind(context, currentKind, style, selectedTintId, selectedVividTint)
                    WidgetSnapshotStore.saveDefaultAppearance(context, style, selectedTintId, selectedVividTint)
                    scope.launch { WidgetSyncScheduler.updateAllPlacedWidgets(context) }
                  }
                  .padding(horizontal = 8.dp, vertical = 9.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = style.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) palette.accent else palette.textPrimary,
                maxLines = 1,
              )
            }
          }
        }

        if (statusHint != null) {
          Text(
            text = statusHint!!,
            style = MaterialTheme.typography.labelMedium,
            color = palette.accent,
          )
        }

        Button(
          onClick = {
            WidgetSnapshotStore.saveDefaultAppearanceForKind(context, currentKind, selectedStyle, selectedTintId, selectedVividTint)
            WidgetSnapshotStore.saveDefaultAppearance(context, selectedStyle, selectedTintId, selectedVividTint)
            val requested = requestPinWidget(context, currentKind, selectedTintId, selectedStyle, selectedVividTint)
            statusHint =
              if (requested) {
                "Виджет «${currentKind.title}» (${findWidgetTint(selectedTintId).name}) готов к закреплению."
              } else {
                "Оттенок «${findWidgetTint(selectedTintId).name}» сохранён. Удерживайте рабочий стол → Виджеты → «Погода»."
              }
          },
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = palette.accent,
              contentColor = Color.White,
            ),
          modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("pin_chosen_widget_button"),
        ) {
          Text("Добавить на рабочий стол", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
      }

      Spacer(Modifier.height(10.dp))
    }
  }
}

@Composable
private fun WidgetVariantGridTile(
  kind: WidgetKind,
  glassStyle: WidgetGlassStyle,
  tintId: String,
  vividTint: Boolean,
  snapshot: WidgetSnapshot,
  unit: TempUnit,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val tint = remember(tintId) { findWidgetTint(tintId) }

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(24.dp))
        .background(Color(0xFF0A1424))
        .border(1.dp, palette.glassOuterBorder, RoundedCornerShape(24.dp))
        .clickable(onClick = onClick)
        .padding(8.dp)
        .testTag("widget_variant_${kind.key}"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    WidgetComposePreviewCard(
      kind = kind,
      glassStyle = glassStyle,
      tintId = tintId,
      sizeTier = WidgetSizeTier.SQUARE_2X2,
      snapshot = snapshot,
      unit = unit,
      compactGridMode = true,
      vividTint = vividTint,
    )
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(Color(tint.swatchArgb))
            .border(0.75.dp, Color.White.copy(alpha = 0.65f), CircleShape),
      )
      Text(
        text = kind.title,
        color = Color(0xFFEAF2FF),
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

private fun requestPinWidget(
  context: Context,
  kind: WidgetKind,
  tintId: String,
  glassStyle: WidgetGlassStyle,
  vividTint: Boolean,
): Boolean {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
  val appWidgetManager = AppWidgetManager.getInstance(context) ?: return false
  if (!appWidgetManager.isRequestPinAppWidgetSupported) return false
  val receiverClass =
    when (kind) {
      WidgetKind.TEMP_WEATHER -> WeatherTempWidgetReceiver::class.java
      WidgetKind.MAGNETIC_STORM -> MagneticStormWidgetReceiver::class.java
      WidgetKind.MOON_PHASE -> MoonPhaseWidgetReceiver::class.java
      WidgetKind.ALL_IN_ONE -> AllInOneWidgetReceiver::class.java
      WidgetKind.HOURLY_PRECIP -> HourlyPrecipWidgetReceiver::class.java
      WidgetKind.ATMOSPHERE -> AtmosphereWidgetReceiver::class.java
    }
  val provider = ComponentName(context, receiverClass)
  val callbackIntent =
    Intent(context, WidgetPinCallbackReceiver::class.java).apply {
      putExtra(WidgetPinCallbackReceiver.EXTRA_PIN_KIND, kind.key)
      putExtra(WidgetPinCallbackReceiver.EXTRA_PIN_TINT_ID, tintId)
      putExtra(WidgetPinCallbackReceiver.EXTRA_PIN_STYLE, glassStyle.key)
      putExtra(WidgetPinCallbackReceiver.EXTRA_PIN_VIVID, vividTint)
    }
  val flags =
    PendingIntent.FLAG_UPDATE_CURRENT or
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
  val successCallback = PendingIntent.getBroadcast(context, kind.ordinal + 100, callbackIntent, flags)
  return runCatching { appWidgetManager.requestPinAppWidget(provider, null, successCallback) }
    .getOrDefault(false)
}
