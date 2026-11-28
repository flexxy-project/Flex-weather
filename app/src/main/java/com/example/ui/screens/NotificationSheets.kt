package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.TempUnit
import com.example.data.model.UserSettings
import com.example.data.model.formatTemp
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.LocalLiquidPalette
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningBg
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSetupSheet(
  cityName: String,
  unit: TempUnit,
  isBatteryUnrestricted: Boolean,
  onOpenBatterySettings: () -> Unit,
  onSave: (
    frostEnabled: Boolean,
    frostThresholdC: Int,
    stormEnabled: Boolean,
    stormThresholdKp: Int,
    moonPhaseEnabled: Boolean,
    eclipseEnabled: Boolean,
    meteorEnabled: Boolean,
    eventLeadDays: Int,
    dailyCountdownEnabled: Boolean,
    dailyEnabled: Boolean,
    dailyHour: Int,
    dailyMinute: Int,
  ) -> Unit,
  onSkip: () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var frostEnabled by remember { mutableStateOf(true) }
  var frostThresholdC by remember { mutableIntStateOf(-5) }
  var stormEnabled by remember { mutableStateOf(true) }
  var stormThresholdKp by remember { mutableIntStateOf(5) }
  var moonPhaseEnabled by remember { mutableStateOf(true) }
  var eclipseEnabled by remember { mutableStateOf(true) }
  var meteorEnabled by remember { mutableStateOf(true) }
  var eventLeadDays by remember { mutableIntStateOf(3) }
  var dailyCountdownEnabled by remember { mutableStateOf(false) }
  var dailyEnabled by remember { mutableStateOf(true) }
  var dailyHour by remember { mutableIntStateOf(8) }
  var dailyMinute by remember { mutableIntStateOf(0) }
  var showTimePicker by remember { mutableStateOf(false) }

  BackHandler(onBack = onSkip)

  ModalBottomSheet(
    onDismissRequest = onSkip,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = palette.textPrimary,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 8.dp)
          .testTag("notification_setup_sheet"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier
              .size(40.dp)
              .clip(CircleShape)
              .background(palette.accent.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.NotificationsActive,
            contentDescription = "Уведомления",
            tint = palette.accent,
            modifier = Modifier.size(22.dp),
          )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Умные уведомления",
            style = MaterialTheme.typography.headlineSmall,
            color = palette.textPrimary,
          )
          Text(
            text = "Для города $cityName · можно изменить в настройках",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary,
          )
        }
      }

      Spacer(Modifier.height(14.dp))

      // 1. Мороз
      NotificationCategorySetupBox(
        emoji = "🧊",
        title = "Мороз",
        description = "Разные живые советы по одежде, когда температура опускается до порога (не чаще 1 раза в день).",
        enabled = frostEnabled,
        onToggle = { frostEnabled = it },
        switchTag = "onboarding_frost_switch",
      ) {
        ThresholdStepperRow(
          label = "Порог мороза",
          valueText = formatTemp(frostThresholdC.toDouble(), unit),
          canDecrease = frostThresholdC > -30,
          canIncrease = frostThresholdC < 5,
          onDecrease = { frostThresholdC = (frostThresholdC - 1).coerceAtLeast(-30) },
          onIncrease = { frostThresholdC = (frostThresholdC + 1).coerceAtMost(5) },
          minusTag = "onboarding_frost_minus",
          plusTag = "onboarding_frost_plus",
        )
      }

      Spacer(Modifier.height(10.dp))

      // 2. Магнитные бури
      NotificationCategorySetupBox(
        emoji = "🧲",
        title = "Магнитные бури",
        description = "Предупредит при росте Kp о возможном недомогании у метеочувствительных (не чаще 1 раза в день).",
        enabled = stormEnabled,
        onToggle = { stormEnabled = it },
        switchTag = "onboarding_storm_switch",
      ) {
        ThresholdStepperRow(
          label = "Порог активности",
          valueText = "Kp $stormThresholdKp",
          canDecrease = stormThresholdKp > 4,
          canIncrease = stormThresholdKp < 8,
          onDecrease = { stormThresholdKp = (stormThresholdKp - 1).coerceAtLeast(4) },
          onIncrease = { stormThresholdKp = (stormThresholdKp + 1).coerceAtMost(8) },
          minusTag = "onboarding_storm_minus",
          plusTag = "onboarding_storm_plus",
        )
      }

      Spacer(Modifier.height(10.dp))

      // 3. Астрономия и заблаговременные предупреждения о событиях
      val anyAstroOrStorm = stormEnabled || moonPhaseEnabled || eclipseEnabled || meteorEnabled
      NotificationCategorySetupBox(
        emoji = "🌕",
        title = "События: Луна, затмения, звездопады",
        description = "Реальные фазы Луны (USNO API), затмения и метеорные потоки с предупреждением заранее.",
        enabled = moonPhaseEnabled || eclipseEnabled || meteorEnabled,
        onToggle = { turnOn ->
          moonPhaseEnabled = turnOn
          eclipseEnabled = turnOn
          meteorEnabled = turnOn
        },
        switchTag = "onboarding_astro_switch",
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          CompactEventToggleRow("🌕 Фазы Луны", moonPhaseEnabled, { moonPhaseEnabled = it }, "onboarding_moon_switch")
          CompactEventToggleRow("🌒 Затмения", eclipseEnabled, { eclipseEnabled = it }, "onboarding_eclipse_switch")
          CompactEventToggleRow("🌠 Звездопады", meteorEnabled, { meteorEnabled = it }, "onboarding_meteor_switch")
        }
      }

      if (anyAstroOrStorm) {
        Spacer(Modifier.height(10.dp))
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(22.dp))
              .background(palette.chipBg)
              .border(1.dp, palette.glassBorder, RoundedCornerShape(22.dp))
              .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ThresholdStepperRow(
            label = "Предупреждать заранее",
            valueText = "За $eventLeadDays дн.",
            canDecrease = eventLeadDays > 1,
            canIncrease = eventLeadDays < 7,
            onDecrease = { eventLeadDays = (eventLeadDays - 1).coerceAtLeast(1) },
            onIncrease = { eventLeadDays = (eventLeadDays + 1).coerceAtMost(7) },
            minusTag = "onboarding_lead_minus",
            plusTag = "onboarding_lead_plus",
          )
          CompactEventToggleRow(
            label = "⏳ Каждый день напоминать, сколько дней осталось",
            checked = dailyCountdownEnabled,
            onCheckedChange = { dailyCountdownEnabled = it },
            testTag = "onboarding_countdown_switch",
          )
        }
      }

      Spacer(Modifier.height(10.dp))

      // 4. Отчёт о погоде
      NotificationCategorySetupBox(
        emoji = "🌤",
        title = "Отчёт о погоде",
        description = "Ежедневная сводка с температурой, скоростью ветра и временем начала дождя, если он ожидается.",
        enabled = dailyEnabled,
        onToggle = { dailyEnabled = it },
        switchTag = "onboarding_daily_switch",
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Время отчёта",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
          )
          TimePillButton(
            hour = dailyHour,
            minute = dailyMinute,
            onClick = { showTimePicker = true },
            modifier = Modifier.testTag("onboarding_daily_time_button"),
          )
        }
      }

      Spacer(Modifier.height(12.dp))

      // Battery optimization banner
      BatteryModeCard(
        isBatteryUnrestricted = isBatteryUnrestricted,
        onOpenBatterySettings = onOpenBatterySettings,
        buttonTag = "onboarding_battery_settings_button",
      )

      Spacer(Modifier.height(16.dp))

      Button(
        onClick = {
          onSave(
            frostEnabled,
            frostThresholdC,
            stormEnabled,
            stormThresholdKp,
            moonPhaseEnabled,
            eclipseEnabled,
            meteorEnabled,
            eventLeadDays,
            dailyCountdownEnabled,
            dailyEnabled,
            dailyHour,
            dailyMinute,
          )
        },
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("notification_setup_save_button"),
      ) {
        Text(
          text = "Сохранить и включить",
          color = Color.White,
          fontWeight = FontWeight.SemiBold,
        )
      }

      TextButton(
        onClick = onSkip,
        modifier = Modifier.fillMaxWidth().testTag("notification_setup_skip_button"),
      ) {
        Text(
          text = "Настроить позже",
          color = palette.textSecondary,
        )
      }
      Spacer(Modifier.height(14.dp))
    }
  }

  if (showTimePicker) {
    DailyReportTimeDialog(
      initialHour = dailyHour,
      initialMinute = dailyMinute,
      onConfirm = { h, m ->
        dailyHour = h
        dailyMinute = m
        showTimePicker = false
      },
      onDismiss = { showTimePicker = false },
    )
  }
}

@Composable
fun NotificationSettingsCard(
  settings: UserSettings,
  isSnowActive: Boolean,
  isShaken: Boolean,
  snowGeneration: Long,
  hasNotificationPermission: Boolean,
  isBatteryUnrestricted: Boolean,
  onRequestPermission: () -> Unit,
  onUpdateFrostAlert: (Boolean, Int) -> Unit,
  onUpdateStormAlert: (Boolean, Int) -> Unit,
  onUpdateMoonPhaseAlert: (Boolean) -> Unit = {},
  onUpdateEclipseAlert: (Boolean) -> Unit = {},
  onUpdateMeteorAlert: (Boolean) -> Unit = {},
  onUpdateEventLeadDays: (Int) -> Unit = {},
  onUpdateDailyCountdown: (Boolean) -> Unit = {},
  onUpdateDailyReport: (Boolean, Int, Int) -> Unit,
  onOpenBatterySettings: () -> Unit,
  onShedSnow: (String) -> Unit,
) {
  val palette = LocalLiquidPalette.current
  var showTimePicker by remember { mutableStateOf(false) }

  LiquidGlassCard(
    cardId = "settings_notifications",
    isSnowActive = isSnowActive,
    isShaken = isShaken,
    snowGeneration = snowGeneration,
    onShedSnow = onShedSnow,
  ) {
    Column {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Уведомления",
          style = MaterialTheme.typography.titleSmall,
          color = palette.textSecondary,
        )
        Box(
          modifier =
            Modifier
              .clip(CircleShape)
              .background(
                if (hasNotificationPermission) SuccessGreen.copy(alpha = 0.16f) else WarningBg,
              )
              .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text(
            text = if (hasNotificationPermission) "Разрешены" else "Выключены в системе",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (hasNotificationPermission) SuccessGreen else WarningAmber,
          )
        }
      }

      if (!hasNotificationPermission) {
        Spacer(Modifier.height(10.dp))
        Button(
          onClick = onRequestPermission,
          shape = CircleShape,
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
          modifier = Modifier.fillMaxWidth().testTag("request_notifications_button"),
        ) {
          Text(
            text = "Разрешить уведомления",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      Spacer(Modifier.height(10.dp))

      // 1. Frost alert row
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "🧊 Мороз",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
          )
          Text(
            text = "Разные советы одеться теплее, когда холоднее порога (до 1 раза в день)",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary,
          )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
          checked = settings.frostAlertEnabled,
          onCheckedChange = { onUpdateFrostAlert(it, settings.frostThresholdC) },
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = SuccessGreen,
            ),
          modifier = Modifier.testTag("frost_alert_switch"),
        )
      }
      if (settings.frostAlertEnabled) {
        Spacer(Modifier.height(8.dp))
        ThresholdStepperRow(
          label = "Порог мороза",
          valueText = formatTemp(settings.frostThresholdC.toDouble(), settings.unit),
          canDecrease = settings.frostThresholdC > -30,
          canIncrease = settings.frostThresholdC < 5,
          onDecrease = {
            onUpdateFrostAlert(true, (settings.frostThresholdC - 1).coerceAtLeast(-30))
          },
          onIncrease = {
            onUpdateFrostAlert(true, (settings.frostThresholdC + 1).coerceAtMost(5))
          },
          minusTag = "frost_threshold_minus",
          plusTag = "frost_threshold_plus",
        )
      }

      Spacer(Modifier.height(10.dp))
      HorizontalDivider(color = palette.divider)
      Spacer(Modifier.height(10.dp))

      // 2. Magnetic storm row
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "🧲 Магнитные бури",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
          )
          Text(
            text = "Предупредит метеочувствительных при превышении Kp (до 1 раза в день)",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary,
          )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
          checked = settings.stormAlertEnabled,
          onCheckedChange = { onUpdateStormAlert(it, settings.stormThresholdKp) },
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = SuccessGreen,
            ),
          modifier = Modifier.testTag("storm_alert_switch"),
        )
      }
      if (settings.stormAlertEnabled) {
        Spacer(Modifier.height(8.dp))
        ThresholdStepperRow(
          label = "Порог бури",
          valueText = "Kp ${settings.stormThresholdKp}",
          canDecrease = settings.stormThresholdKp > 4,
          canIncrease = settings.stormThresholdKp < 8,
          onDecrease = {
            onUpdateStormAlert(true, (settings.stormThresholdKp - 1).coerceAtLeast(4))
          },
          onIncrease = {
            onUpdateStormAlert(true, (settings.stormThresholdKp + 1).coerceAtMost(8))
          },
          minusTag = "storm_threshold_minus",
          plusTag = "storm_threshold_plus",
        )
      }

      Spacer(Modifier.height(10.dp))
      HorizontalDivider(color = palette.divider)
      Spacer(Modifier.height(10.dp))

      // 3. Moon, eclipses, meteor showers & advance lead-days warning
      Text(
        text = "События и предупреждения заранее",
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary,
      )
      Text(
        text = "За сколько дней предупреждать о бурях, фазах Луны (USNO API), затмениях и звездопадах",
        style = MaterialTheme.typography.labelMedium,
        color = palette.textSecondary,
      )
      Spacer(Modifier.height(8.dp))
      CompactEventToggleRow(
        label = "🌕 Фазы Луны (полнолуние / новолуние)",
        checked = settings.moonPhaseAlertEnabled,
        onCheckedChange = onUpdateMoonPhaseAlert,
        testTag = "moon_alert_switch",
      )
      CompactEventToggleRow(
        label = "🌒 Затмения (Солнце и Луна)",
        checked = settings.eclipseAlertEnabled,
        onCheckedChange = onUpdateEclipseAlert,
        testTag = "eclipse_alert_switch",
      )
      CompactEventToggleRow(
        label = "🌠 Метеорные потоки",
        checked = settings.meteorAlertEnabled,
        onCheckedChange = onUpdateMeteorAlert,
        testTag = "meteor_alert_switch",
      )
      if (settings.stormAlertEnabled || settings.moonPhaseAlertEnabled || settings.eclipseAlertEnabled || settings.meteorAlertEnabled) {
        Spacer(Modifier.height(8.dp))
        ThresholdStepperRow(
          label = "Предупреждать за",
          valueText = "${settings.eventLeadDays} дн.",
          canDecrease = settings.eventLeadDays > 1,
          canIncrease = settings.eventLeadDays < 7,
          onDecrease = { onUpdateEventLeadDays((settings.eventLeadDays - 1).coerceAtLeast(1)) },
          onIncrease = { onUpdateEventLeadDays((settings.eventLeadDays + 1).coerceAtMost(7)) },
          minusTag = "event_lead_minus",
          plusTag = "event_lead_plus",
        )
        Spacer(Modifier.height(6.dp))
        CompactEventToggleRow(
          label = "⏳ Ежедневно напоминать, сколько дней осталось",
          checked = settings.dailyCountdownEnabled,
          onCheckedChange = onUpdateDailyCountdown,
          testTag = "daily_countdown_switch",
        )
      }

      Spacer(Modifier.height(10.dp))
      HorizontalDivider(color = palette.divider)
      Spacer(Modifier.height(10.dp))

      // 4. Daily report row
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "🌤 Отчёт о погоде",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
          )
          Text(
            text = "Ежедневно: температура, ветер и время начала дождя",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary,
          )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
          checked = settings.dailyReportEnabled,
          onCheckedChange = {
            onUpdateDailyReport(it, settings.dailyReportHour, settings.dailyReportMinute)
          },
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = SuccessGreen,
            ),
          modifier = Modifier.testTag("daily_report_switch"),
        )
      }
      if (settings.dailyReportEnabled) {
        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Время отправки",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
          )
          TimePillButton(
            hour = settings.dailyReportHour,
            minute = settings.dailyReportMinute,
            onClick = { showTimePicker = true },
            modifier = Modifier.testTag("daily_report_time_button"),
          )
        }
      }

      Spacer(Modifier.height(12.dp))
      BatteryModeCard(
        isBatteryUnrestricted = isBatteryUnrestricted,
        onOpenBatterySettings = onOpenBatterySettings,
        buttonTag = "settings_battery_button",
      )
    }
  }

  if (showTimePicker) {
    DailyReportTimeDialog(
      initialHour = settings.dailyReportHour,
      initialMinute = settings.dailyReportMinute,
      onConfirm = { h, m ->
        onUpdateDailyReport(settings.dailyReportEnabled, h, m)
        showTimePicker = false
      },
      onDismiss = { showTimePicker = false },
    )
  }
}

@Composable
private fun NotificationCategorySetupBox(
  emoji: String,
  title: String,
  description: String,
  enabled: Boolean,
  onToggle: (Boolean) -> Unit,
  switchTag: String,
  controls: @Composable () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(24.dp))
        .background(palette.chipBg)
        .border(
          width = 1.dp,
          color = if (enabled) palette.accent.copy(alpha = 0.45f) else palette.glassBorder,
          shape = RoundedCornerShape(24.dp),
        )
        .padding(14.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        Text(text = emoji, fontSize = 22.sp)
        Spacer(Modifier.width(10.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = palette.textPrimary,
        )
      }
      Switch(
        checked = enabled,
        onCheckedChange = onToggle,
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = SuccessGreen,
          ),
        modifier = Modifier.testTag(switchTag),
      )
    }
    Spacer(Modifier.height(4.dp))
    Text(
      text = description,
      style = MaterialTheme.typography.labelMedium,
      color = palette.textSecondary,
    )
    if (enabled) {
      Spacer(Modifier.height(10.dp))
      controls()
    }
  }
}

@Composable
private fun CompactEventToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  val palette = LocalLiquidPalette.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = palette.textPrimary,
      modifier = Modifier.weight(1f).padding(end = 10.dp),
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = Color.White,
          checkedTrackColor = SuccessGreen,
        ),
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
private fun ThresholdStepperRow(
  label: String,
  valueText: String,
  canDecrease: Boolean,
  canIncrease: Boolean,
  onDecrease: () -> Unit,
  onIncrease: () -> Unit,
  minusTag: String,
  plusTag: String,
) {
  val palette = LocalLiquidPalette.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = palette.textSecondary,
    )
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      StepperCircleButton(
        icon = Icons.Rounded.Remove,
        contentDescription = "Уменьшить $label",
        enabled = canDecrease,
        onClick = onDecrease,
        modifier = Modifier.testTag(minusTag),
      )
      Text(
        text = valueText,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary,
      )
      StepperCircleButton(
        icon = Icons.Rounded.Add,
        contentDescription = "Увеличить $label",
        enabled = canIncrease,
        onClick = onIncrease,
        modifier = Modifier.testTag(plusTag),
      )
    }
  }
}

@Composable
private fun StepperCircleButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalLiquidPalette.current
  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .size(38.dp)
        .clip(CircleShape)
        .background(palette.glassMid.copy(alpha = if (enabled) 1f else 0.45f))
        .border(1.dp, palette.glassOuterBorder, CircleShape)
        .clickable(enabled = enabled, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = if (enabled) palette.textPrimary else palette.textSecondary.copy(alpha = 0.45f),
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
private fun TimePillButton(
  hour: Int,
  minute: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalLiquidPalette.current
  val formatted = String.format(Locale.US, "%02d:%02d", hour, minute)
  Row(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(CircleShape)
        .background(palette.glassMid)
        .border(1.dp, palette.glassOuterBorder, CircleShape)
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Icon(
      imageVector = Icons.Rounded.Schedule,
      contentDescription = "Выбрать время",
      tint = palette.accent,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = formatted,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = palette.textPrimary,
    )
  }
}

@Composable
private fun BatteryModeCard(
  isBatteryUnrestricted: Boolean,
  onOpenBatterySettings: () -> Unit,
  buttonTag: String,
) {
  val palette = LocalLiquidPalette.current
  val badgeColor = if (isBatteryUnrestricted) SuccessGreen else WarningAmber
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(22.dp))
        .background(if (isBatteryUnrestricted) SuccessGreen.copy(alpha = 0.10f) else WarningBg)
        .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
        .padding(14.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = Icons.Rounded.BatteryChargingFull,
        contentDescription = "Режим батареи",
        tint = badgeColor,
        modifier = Modifier.size(20.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text(
        text =
          if (isBatteryUnrestricted) "Фон: без ограничений батареи"
          else "Сбалансированный режим батареи",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary,
      )
    }
    Spacer(Modifier.height(4.dp))
    Text(
      text =
        if (isBatteryUnrestricted) {
          "Система не ограничивает фоновые проверки и утренние отчёты."
        } else {
          "Чтобы отчёт о погоде и оповещения приходили вовремя даже при заблокированном экране, выберите «Без ограничений» для приложения в настройках батареи."
        },
      style = MaterialTheme.typography.labelMedium,
      color = palette.textSecondary,
    )
    Spacer(Modifier.height(10.dp))
    Button(
      onClick = onOpenBatterySettings,
      shape = CircleShape,
      colors =
        ButtonDefaults.buttonColors(
          containerColor = if (isBatteryUnrestricted) palette.chipBg else palette.accent,
          contentColor = if (isBatteryUnrestricted) palette.textPrimary else Color.White,
        ),
      modifier = Modifier.fillMaxWidth().testTag(buttonTag),
    ) {
      Text(
        text =
          if (isBatteryUnrestricted) "Проверить настройки батареи"
          else "Снять ограничения батареи",
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailyReportTimeDialog(
  initialHour: Int,
  initialMinute: Int,
  onConfirm: (Int, Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val timeState =
    rememberTimePickerState(
      initialHour = initialHour,
      initialMinute = initialMinute,
      is24Hour = true,
    )

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = RoundedCornerShape(32.dp),
    containerColor = MaterialTheme.colorScheme.surface,
    title = {
      Text(
        text = "Время отчёта о погоде",
        style = MaterialTheme.typography.titleLarge,
        color = palette.textPrimary,
      )
    },
    text = {
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TimePicker(state = timeState)
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(timeState.hour, timeState.minute) },
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
      ) {
        Text("Готово", color = Color.White, fontWeight = FontWeight.SemiBold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Отмена", color = palette.textSecondary)
      }
    },
  )
}
