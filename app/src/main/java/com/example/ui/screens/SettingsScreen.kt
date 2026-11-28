package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SnowMode
import com.example.data.model.TempUnit
import com.example.data.model.ThemePreference
import com.example.data.model.WEATHER_PROVIDERS
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.LocalLiquidPalette
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.AppUiState
import com.example.ui.viewmodel.WeatherUiState

@Composable
fun SettingsScreen(
  uiState: AppUiState,
  onOpenCityPicker: () -> Unit,
  onSelectTheme: (ThemePreference) -> Unit,
  onSelectUnit: (TempUnit) -> Unit,
  onSelectSnowMode: (SnowMode) -> Unit,
  onToggleWeatherFx: (Boolean) -> Unit,
  onToggleSounds: (Boolean) -> Unit = {},
  onToggleHaptics: (Boolean) -> Unit = {},
  onRequestNotificationPermission: () -> Unit = {},
  onUpdateFrostAlert: (Boolean, Int) -> Unit = { _, _ -> },
  onUpdateStormAlert: (Boolean, Int) -> Unit = { _, _ -> },
  onUpdateMoonPhaseAlert: (Boolean) -> Unit = {},
  onUpdateEclipseAlert: (Boolean) -> Unit = {},
  onUpdateMeteorAlert: (Boolean) -> Unit = {},
  onUpdateEventLeadDays: (Int) -> Unit = {},
  onUpdateDailyCountdown: (Boolean) -> Unit = {},
  onUpdateDailyReport: (Boolean, Int, Int) -> Unit = { _, _, _ -> },
  onOpenBatterySettings: () -> Unit = {},
  onOpenWidgetGallery: () -> Unit = {},
  onCheckUpdates: () -> Unit = {},
  onToggleModel: (String, Boolean) -> Unit,
  onShowTutorial: () -> Unit,
  onShedSnow: (String) -> Unit,
  modifier: Modifier = Modifier,
  listState: LazyListState = rememberLazyListState(),
) {
  val palette = LocalLiquidPalette.current
  val settings = uiState.settings
  val scores = (uiState.weatherState as? WeatherUiState.Success)?.ensemble?.modelScores.orEmpty()

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).statusBarsPadding(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item(key = "settings_title") {
        Text(
          text = "Настройки",
          style = MaterialTheme.typography.headlineLarge,
          color = palette.textPrimary,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
      }

      item(key = "settings_main") {
        LiquidGlassCard(
          cardId = "settings_main",
          isSnowActive = uiState.isSnowActive,
          isShaken = "settings_main" in uiState.shakenCardIds,
          snowGeneration = uiState.snowGeneration,
          onShedSnow = onShedSnow,
        ) {
          Column {
            SettingsRow(title = "Город") {
              GlassActionChip(
                text = settings.city.name,
                onClick = onOpenCityPicker,
                modifier = Modifier.testTag("change_city_button"),
              )
            }
            HorizontalDivider(color = palette.divider)

            SettingsRow(title = "Тема") {
              SegmentedPill(
                options = ThemePreference.entries.map { it to it.label },
                selected = settings.theme,
                onSelect = onSelectTheme,
              )
            }
            HorizontalDivider(color = palette.divider)

            SettingsRow(title = "Градусы") {
              SegmentedPill(
                options = TempUnit.entries.map { it to it.label },
                selected = settings.unit,
                onSelect = onSelectUnit,
              )
            }
            HorizontalDivider(color = palette.divider)

            SettingsRow(title = "Снег") {
              SegmentedPill(
                options = SnowMode.entries.map { it to it.label },
                selected = settings.snowMode,
                onSelect = onSelectSnowMode,
              )
            }
            HorizontalDivider(color = palette.divider)

            SettingsRow(title = "Интерфейс по погоде") {
              Switch(
                checked = settings.weatherFxEnabled,
                onCheckedChange = onToggleWeatherFx,
                colors =
                  SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = SuccessGreen,
                  ),
                modifier = Modifier.testTag("weather_fx_switch"),
              )
            }
            HorizontalDivider(color = palette.divider)

            SettingsRow(title = "Звуки интерфейса") {
              Switch(
                checked = settings.soundsEnabled,
                onCheckedChange = onToggleSounds,
                colors =
                  SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = SuccessGreen,
                  ),
                modifier = Modifier.testTag("ui_sounds_switch"),
              )
            }
            HorizontalDivider(color = palette.divider)

            SettingsRow(title = "Тактильный отклик") {
              Switch(
                checked = settings.hapticsEnabled,
                onCheckedChange = onToggleHaptics,
                colors =
                  SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = SuccessGreen,
                  ),
                modifier = Modifier.testTag("haptics_switch"),
              )
            }

            Spacer(Modifier.height(6.dp))
            Text(
              text = "«По погоде» включает снег только при снежных условиях.",
              style = MaterialTheme.typography.labelMedium,
              color = palette.textSecondary,
            )
          }
        }
      }

      item(key = "settings_notifications") {
        NotificationSettingsCard(
          settings = settings,
          isSnowActive = uiState.isSnowActive,
          isShaken = "settings_notifications" in uiState.shakenCardIds,
          snowGeneration = uiState.snowGeneration,
          hasNotificationPermission = uiState.hasNotificationPermission,
          isBatteryUnrestricted = uiState.isBatteryUnrestricted,
          onRequestPermission = onRequestNotificationPermission,
          onUpdateFrostAlert = onUpdateFrostAlert,
          onUpdateStormAlert = onUpdateStormAlert,
          onUpdateMoonPhaseAlert = onUpdateMoonPhaseAlert,
          onUpdateEclipseAlert = onUpdateEclipseAlert,
          onUpdateMeteorAlert = onUpdateMeteorAlert,
          onUpdateEventLeadDays = onUpdateEventLeadDays,
          onUpdateDailyCountdown = onUpdateDailyCountdown,
          onUpdateDailyReport = onUpdateDailyReport,
          onOpenBatterySettings = onOpenBatterySettings,
          onShedSnow = onShedSnow,
        )
      }

      item(key = "settings_widgets") {
        com.example.widgets.WidgetSettingsCard(
          isSnowActive = uiState.isSnowActive,
          isShaken = "settings_widgets" in uiState.shakenCardIds,
          snowGeneration = uiState.snowGeneration,
          onOpenGallery = onOpenWidgetGallery,
          onShedSnow = onShedSnow,
        )
      }

      item(key = "settings_models") {
        LiquidGlassCard(
          cardId = "settings_models",
          isSnowActive = uiState.isSnowActive,
          isShaken = "settings_models" in uiState.shakenCardIds,
          snowGeneration = uiState.snowGeneration,
          onShedSnow = onShedSnow,
        ) {
          Column {
            Text(
              text = "Рабочие метеомодели",
              style = MaterialTheme.typography.titleSmall,
              color = palette.textSecondary,
            )
            Spacer(Modifier.height(8.dp))
            WEATHER_PROVIDERS.forEachIndexed { idx, provider ->
              val isOn = provider.id in settings.selectedModels
              val score = scores[provider.id]
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .alpha(if (isOn) 1f else 0.54f)
                    .clickable { onToggleModel(provider.id, !isOn) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier
                      .size(40.dp)
                      .clip(CircleShape)
                      .background(palette.chipBg),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(text = provider.icon, fontSize = 17.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = provider.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                  )
                  Text(
                    text =
                      if (isOn && score != null) "${provider.org} · согласованность $score%"
                      else provider.org,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                  )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                  checked = isOn,
                  onCheckedChange = { onToggleModel(provider.id, it) },
                  colors =
                    SwitchDefaults.colors(
                      checkedThumbColor = Color.White,
                      checkedTrackColor = SuccessGreen,
                    ),
                )
              }
              if (idx < WEATHER_PROVIDERS.lastIndex) {
                HorizontalDivider(color = palette.divider)
              }
            }
            Spacer(Modifier.height(8.dp))
            Text(
              text =
                "Процент — не официальная точность. Это внутренняя согласованность моделей между собой на ближайших 48 часах.",
              style = MaterialTheme.typography.labelMedium,
              color = palette.textSecondary,
            )
          }
        }
      }

      item(key = "settings_tutorial") {
        LiquidGlassCard(
          cardId = "settings_tutorial",
          isSnowActive = uiState.isSnowActive,
          isShaken = "settings_tutorial" in uiState.shakenCardIds,
          snowGeneration = uiState.snowGeneration,
          onShedSnow = onShedSnow,
        ) {
          Button(
            onClick = onShowTutorial,
            shape = CircleShape,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = palette.chipBg,
                contentColor = palette.textPrimary,
              ),
            modifier = Modifier.fillMaxWidth().testTag("show_tutorial_button"),
          ) {
            Text("Показать обучение", fontWeight = FontWeight.Medium)
          }
        }
      }

      item(key = "settings_version") {
        LiquidGlassCard(
          cardId = "settings_version",
          isSnowActive = uiState.isSnowActive,
          isShaken = "settings_version" in uiState.shakenCardIds,
          snowGeneration = uiState.snowGeneration,
          onShedSnow = onShedSnow,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Версия и обновления",
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text =
                  uiState.updateStatusMessage
                    ?: "Версия ${com.example.update.AppUpdateChecker.currentVersionName()}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
              )
            }
            Spacer(Modifier.width(12.dp))
            GlassActionChip(
              text = if (uiState.isCheckingUpdate) "Поиск…" else "Проверить",
              onClick = { if (!uiState.isCheckingUpdate) onCheckUpdates() },
              modifier = Modifier.testTag("check_updates_button"),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsRow(
  title: String,
  control: @Composable () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.bodyLarge,
      color = palette.textPrimary,
      modifier = Modifier.weight(1f),
    )
    Spacer(Modifier.width(12.dp))
    control()
  }
}

@Composable
private fun <T> SegmentedPill(
  options: List<Pair<T, String>>,
  selected: T,
  onSelect: (T) -> Unit,
) {
  val palette = LocalLiquidPalette.current
  Row(
    modifier =
      Modifier
        .clip(RoundedCornerShape(20.dp))
        .background(palette.chipBg)
        .padding(4.dp),
    horizontalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    options.forEach { (value, label) ->
      val isSelected = value == selected
      Box(
        modifier =
          Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
            .clickable { onSelect(value) }
            .padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.bodyMedium,
          fontSize = 13.sp,
          fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
          color = palette.textPrimary,
        )
      }
    }
  }
}

@Composable
private fun GlassActionChip(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  selected: Boolean = false,
) {
  val palette = LocalLiquidPalette.current
  val bg = if (selected) palette.accent.copy(alpha = if (palette.isDark) 0.34f else 0.20f) else palette.glassMid
  val borderColor = if (selected) palette.accent else palette.glassOuterBorder
  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(24.dp))
        .background(bg)
        .border(1.dp, borderColor, RoundedCornerShape(24.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 11.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
      color = if (selected) palette.accent else palette.textPrimary,
    )
  }
}
