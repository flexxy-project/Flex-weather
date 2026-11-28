package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.CityLocation
import com.example.data.model.DailyForecast
import com.example.data.model.HourlyForecast
import com.example.data.model.TempUnit
import com.example.data.model.WeatherEventItem
import com.example.data.model.classifyKp
import com.example.data.model.formatKp
import com.example.data.model.formatPrecip
import com.example.data.model.formatTemp
import com.example.data.model.formatWind
import com.example.data.model.simpleWeatherSummary
import com.example.data.model.weatherVisual
import com.example.ui.audio.LocalPlayUiSound
import com.example.ui.audio.UiSound
import com.example.ui.components.LocalAppInForeground
import com.example.ui.haptic.LocalPlayUiHaptic
import com.example.ui.haptic.UiHaptic
import com.example.ui.theme.LocalLiquidPalette
import com.example.ui.viewmodel.KpUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDetailSheet(
  cityName: String,
  dayIndex: Int,
  day: DailyForecast,
  dayHours: List<HourlyForecast>,
  unit: TempUnit,
  onDismiss: () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val playSound = LocalPlayUiSound.current
  val playHaptic = LocalPlayUiHaptic.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var showComparison by remember(dayIndex) { mutableStateOf(false) }
  val visual = weatherVisual(day.weatherCode)

  BackHandler(onBack = onDismiss)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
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
          .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "$cityName · ${if (dayIndex == 0) "Сегодня" else formatDayShort(day.isoDate)}",
          style = MaterialTheme.typography.titleSmall,
          color = palette.textSecondary,
        )
        TextButton(onClick = onDismiss) {
          Text("Готово", color = palette.accent, fontWeight = FontWeight.SemiBold)
        }
      }

      Row(verticalAlignment = Alignment.Bottom) {
        Text(text = visual.emoji, fontSize = 46.sp)
        Spacer(Modifier.width(10.dp))
        Text(
          text = formatTemp(day.tempMaxC, unit),
          style = MaterialTheme.typography.displayMedium,
          color = palette.textPrimary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = formatTemp(day.tempMinC, unit),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Normal,
          color = palette.textSecondary,
          modifier = Modifier.padding(bottom = 6.dp),
        )
      }

      Text(
        text = visual.label,
        style = MaterialTheme.typography.titleMedium,
        color = palette.textPrimary,
      )
      Spacer(Modifier.height(6.dp))
      Text(
        text =
          "Простыми словами: ${
            simpleWeatherSummary(day.weatherCode, day.tempMaxC, day.tempMinC, day.windMaxKmh, unit)
          }",
        style = MaterialTheme.typography.bodyMedium,
        color = palette.textSecondary,
      )

      Spacer(Modifier.height(14.dp))
      val threeHour = remember(dayHours) { dayHours.filterIndexed { i, _ -> i % 3 == 0 } }
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(threeHour, key = { it.isoTime }) { h ->
          Column(
            modifier =
              Modifier
                .width(60.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(palette.chipBg)
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = h.isoTime.drop(11).take(5),
              style = MaterialTheme.typography.labelMedium,
              color = palette.textSecondary,
            )
            Spacer(Modifier.height(4.dp))
            Text(text = weatherVisual(h.weatherCode, isNight = h.isDay == 0).emoji, fontSize = 22.sp)
            Spacer(Modifier.height(4.dp))
            Text(
              text = formatTemp(h.tempC, unit),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              color = palette.textPrimary,
            )
          }
        }
      }

      Spacer(Modifier.height(14.dp))
      val metrics =
        listOf(
          "Ветер до" to formatWind(day.windMaxKmh),
          "Осадки" to formatPrecip(day.precipitationMm),
          "Рассвет" to formatHm(day.sunriseIso),
          "Закат" to formatHm(day.sunsetIso),
        )
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        metrics.chunked(2).forEach { pair ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            pair.forEach { (label, value) ->
              Column(
                modifier =
                  Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(palette.chipBg)
                    .padding(14.dp),
              ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                Spacer(Modifier.height(2.dp))
                Text(value, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
              }
            }
          }
        }
      }

      Spacer(Modifier.height(16.dp))
      Button(
        onClick = {
          playHaptic(UiHaptic.TOGGLE)
          playSound(UiSound.TOGGLE)
          showComparison = !showComparison
        },
        shape = CircleShape,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (showComparison) palette.chipBg else palette.accent,
            contentColor = if (showComparison) palette.textPrimary else Color.White,
          ),
        modifier = Modifier.fillMaxWidth().testTag("toggle_model_table_button"),
      ) {
        Text(
          text = if (showComparison) "Скрыть сравнение" else "Сравнить источники",
          fontWeight = FontWeight.SemiBold,
        )
      }

      if (showComparison) {
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
          Text("Источник", Modifier.weight(1.5f), style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
          Text("Макс", Modifier.weight(0.7f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
          Text("Мин", Modifier.weight(0.7f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
          Text("Осадки", Modifier.weight(0.9f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
          Text("Согл.", Modifier.weight(0.7f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
        }
        HorizontalDivider(color = palette.divider)
        day.byModel.forEach { m ->
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(m.modelName, Modifier.weight(1.5f), style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Text(formatTemp(m.tempMaxC, unit), Modifier.weight(0.7f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Text(formatTemp(m.tempMinC, unit), Modifier.weight(0.7f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Text(formatPrecip(m.precipitationMm), Modifier.weight(0.9f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Text("${m.score}%", Modifier.weight(0.7f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium, color = palette.accent)
          }
          HorizontalDivider(color = palette.divider)
        }
        Spacer(Modifier.height(8.dp))
        Text(
          text =
            "Процент — не официальный рейтинг точности. Это внутренняя оценка согласованности модели с остальными на ближайших 48 часах.",
          style = MaterialTheme.typography.labelMedium,
          color = palette.textSecondary,
        )
      }
      Spacer(Modifier.height(20.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailSheet(
  event: WeatherEventItem,
  onDismiss: () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  BackHandler(onBack = onDismiss)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = palette.textPrimary,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${event.emoji} ${event.title}",
          style = MaterialTheme.typography.titleMedium,
          color = palette.textPrimary,
        )
        TextButton(onClick = onDismiss) {
          Text("Готово", color = palette.accent, fontWeight = FontWeight.SemiBold)
        }
      }
      Spacer(Modifier.height(10.dp))
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(palette.chipBg)
            .padding(18.dp),
      ) {
        Text(
          text = if (event.dateMillis != null) formatEventDate(event.dateMillis) else "Сейчас",
          style = MaterialTheme.typography.titleSmall,
          color = palette.textPrimary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
          text = event.detail,
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
          lineHeight = 22.sp,
        )
      }
      Spacer(Modifier.height(20.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityPickerSheet(
  query: String,
  results: List<CityLocation>,
  isSearching: Boolean,
  errorText: String?,
  forced: Boolean,
  onQueryChange: (String) -> Unit,
  onSelectCity: (CityLocation) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  BackHandler(enabled = !forced, onBack = onDismiss)

  ModalBottomSheet(
    onDismissRequest = { if (!forced) onDismiss() },
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = palette.textPrimary,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Выберите город",
          style = MaterialTheme.typography.headlineMedium,
          color = palette.textPrimary,
        )
        if (!forced) {
          TextButton(onClick = onDismiss) {
            Text("Закрыть", color = palette.accent)
          }
        }
      }
      Spacer(Modifier.height(4.dp))
      Text(
        text = "Он сохранится на этом устройстве. Изменить его можно позже в настройках.",
        style = MaterialTheme.typography.labelMedium,
        color = palette.textSecondary,
      )
      Spacer(Modifier.height(12.dp))
      OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text("Название города", color = palette.textSecondary) },
        singleLine = true,
        shape = RoundedCornerShape(26.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.glassBorder,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
          ),
        modifier = Modifier.fillMaxWidth().testTag("city_search_input"),
      )
      Spacer(Modifier.height(12.dp))

      if (isSearching) {
        Text(
          text = "Поиск…",
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
          modifier = Modifier.padding(vertical = 8.dp),
        )
      } else if (errorText != null) {
        Text(
          text = errorText,
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
          modifier = Modifier.padding(vertical = 8.dp),
        )
      }

      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(results, key = { "${it.name}_${it.latitude}_${it.longitude}" }) { city ->
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(palette.glassMid)
                .border(1.dp, palette.glassBorder, RoundedCornerShape(24.dp))
                .clickable { onSelectCity(city) }
                .padding(horizontal = 18.dp, vertical = 12.dp),
          ) {
            Text(
              text = city.name,
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = palette.textPrimary,
            )
            if (city.subtitle.isNotBlank()) {
              Text(
                text = city.subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
              )
            }
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
fun TutorialDialog(
  step: Int,
  onNext: () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val slides =
    listOf(
      Triple(
        "👋",
        "Добро пожаловать",
        "Погода собирается из нескольких мировых метеомоделей, а не из одного случайного источника.",
      ),
      Triple(
        "❄️",
        "Новый снег",
        "Мелкий снег лежит прямо на верхних краях стеклянных окон и скроллится вместе с ними. Нажмите на карточку, чтобы стряхнуть сугробики.",
      ),
      Triple(
        "🌦",
        "Погода оживает",
        "В настройках можно включить адаптивный фон: солнце, дождь, облака, туман, мороз и многослойный снегопад меняют интерфейс.",
      ),
      Triple(
        "✨",
        "Особые события",
        "Нажмите на событие, чтобы открыть подробное объяснение простым языком.",
      ),
    )
  val current = slides[step.coerceIn(0, slides.lastIndex)]

  Dialog(onDismissRequest = {}) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(32.dp))
          .background(MaterialTheme.colorScheme.surface)
          .border(1.dp, palette.glassBorder, RoundedCornerShape(32.dp))
          .padding(horizontal = 24.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(text = current.first, fontSize = 56.sp)
      Spacer(Modifier.height(10.dp))
      Text(
        text = current.second,
        style = MaterialTheme.typography.headlineMedium,
        color = palette.textPrimary,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(8.dp))
      Text(
        text = current.third,
        style = MaterialTheme.typography.bodyMedium,
        color = palette.textSecondary,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(16.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        slides.indices.forEach { idx ->
          val active = idx == step
          Box(
            modifier =
              Modifier
                .height(7.dp)
                .width(if (active) 20.dp else 7.dp)
                .clip(CircleShape)
                .background(
                  if (active) palette.accent else palette.textSecondary.copy(alpha = 0.35f)
                ),
          )
        }
      }
      Spacer(Modifier.height(18.dp))
      Button(
        onClick = onNext,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
        modifier = Modifier.fillMaxWidth().testTag("tutorial_next_button"),
      ) {
        Text(
          text = if (step < slides.lastIndex) "Дальше" else "Начать",
          color = Color.White,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MagneticStormSheet(
  kpState: KpUiState,
  isRefreshing: Boolean,
  onRefresh: () -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val appInForeground = LocalAppInForeground.current
  val playSound = LocalPlayUiSound.current
  val playHaptic = LocalPlayUiHaptic.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedDayIdx by remember { mutableIntStateOf(0) }

  val refreshRotation =
    if (isRefreshing && appInForeground) {
      val spinTransition = rememberInfiniteTransition(label = "kp_refresh_spin")
      val activeSpin by
        spinTransition.animateFloat(
          initialValue = 0f,
          targetValue = 360f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(900, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "kp_spin_deg",
        )
      activeSpin
    } else {
      0f
    }

  BackHandler(onBack = onDismiss)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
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
          .testTag("magnetic_storm_sheet"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier
              .size(36.dp)
              .clip(CircleShape)
              .background(palette.chipBg),
          contentAlignment = Alignment.Center,
        ) {
          MonochromeMagnetIcon(
            tint = palette.textPrimary,
            modifier = Modifier.size(18.dp),
          )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Магнитные бури",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
          )
          Text(
            text = "Ближайшие 7 дней",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary,
          )
        }
        IconButton(
          onClick = onRefresh,
          modifier = Modifier.testTag("kp_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Обновить прогноз магнитных бурь",
            tint = palette.textPrimary,
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = refreshRotation },
          )
        }
        TextButton(onClick = onDismiss) {
          Text("Готово", color = palette.accent, fontWeight = FontWeight.SemiBold)
        }
      }

      Spacer(Modifier.height(12.dp))

      when (kpState) {
        is KpUiState.Loading -> {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.chipBg)
                .padding(vertical = 30.dp, horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(28.dp),
              color = palette.accent,
              strokeWidth = 2.5.dp,
            )
            Spacer(Modifier.height(12.dp))
            Text(
              text = "Загружаю прогноз магнитных бурь…",
              style = MaterialTheme.typography.titleSmall,
              color = palette.textPrimary,
              textAlign = TextAlign.Center,
            )
          }
        }

        is KpUiState.Error -> {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.chipBg)
                .padding(vertical = 24.dp, horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "Не удалось загрузить прогноз",
              style = MaterialTheme.typography.titleMedium,
              color = palette.textPrimary,
              textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text = kpState.message,
              style = MaterialTheme.typography.bodySmall,
              color = palette.textSecondary,
              textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Button(
              onClick = onRefresh,
              shape = CircleShape,
              colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
              modifier = Modifier.testTag("kp_retry_button"),
            ) {
              Text("Повторить", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
          }
        }

        is KpUiState.Success -> {
          val forecast = kpState.forecast
          val currentKp = forecast.currentKp ?: forecast.maxKp
          val currentInfo = classifyKp(currentKp)
          val currentColor = kpSeverityColor(currentKp)
          val updatedStr =
            remember(forecast.updatedAtMillis) {
              SimpleDateFormat("HH:mm", Locale("ru")).format(Date(forecast.updatedAtMillis))
            }

          // Hero Summary Card
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.chipBg)
                .padding(16.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column {
                Text(
                  text = "Сейчас · обн. $updatedStr",
                  style = MaterialTheme.typography.labelMedium,
                  color = palette.textSecondary,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                  Text(
                    text = "Kp ${formatKp(currentKp)}",
                    style = MaterialTheme.typography.headlineLarge,
                    color = palette.textPrimary,
                  )
                  Spacer(Modifier.width(8.dp))
                  Box(
                    modifier =
                      Modifier
                        .padding(bottom = 4.dp)
                        .clip(CircleShape)
                        .background(currentColor.copy(alpha = 0.2f))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                  ) {
                    Text(
                      text = "${currentInfo.scale} · ${currentInfo.title}",
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Bold,
                      color = currentColor,
                    )
                  }
                }
              }
            }
            Spacer(Modifier.height(8.dp))
            Text(
              text = currentInfo.summary,
              style = MaterialTheme.typography.bodyMedium,
              color = palette.textSecondary,
            )
            if (forecast.maxKp >= 4.0) {
              val peakInfo = classifyKp(forecast.maxKp)
              val peakColor = kpSeverityColor(forecast.maxKp)
              val peakDateStr =
                remember(forecast.peakTimeMillis) {
                  SimpleDateFormat("d MMM, HH:mm", Locale("ru")).format(Date(forecast.peakTimeMillis))
                }
              Spacer(Modifier.height(8.dp))
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(peakColor.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
              ) {
                Text(
                  text = "Пик за 7 дней: Kp ${formatKp(forecast.maxKp)} (${peakInfo.scale}) · $peakDateStr",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = peakColor,
                )
              }
            }
          }

          Spacer(Modifier.height(16.dp))
          Text(
            text = "Прогноз на 7 дней по силе",
            style = MaterialTheme.typography.titleSmall,
            color = palette.textSecondary,
          )
          Spacer(Modifier.height(8.dp))

          val safeSelectedIdx = selectedDayIdx.coerceIn(0, (forecast.days.size - 1).coerceAtLeast(0))
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            forecast.days.forEachIndexed { idx, day ->
              val info = classifyKp(day.maxKp)
              val barColor = kpSeverityColor(day.maxKp)
              val isSelected = idx == safeSelectedIdx
              val targetFraction = (day.maxKp / 9.0).toFloat().coerceIn(0.08f, 1f)
              val animFraction by animateFloatAsState(
                targetValue = targetFraction,
                animationSpec = tween(durationMillis = 480),
                label = "kp_bar_$idx",
              )

              val dayLabel =
                when (idx) {
                  0 -> "Сегодня"
                  1 -> "Завтра"
                  else -> formatDayShort(day.isoDate)
                }
              val subDate =
                remember(day.dateMillis) {
                  SimpleDateFormat("d MMM", Locale("ru")).format(Date(day.dateMillis))
                }

              Column(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(if (isSelected) palette.glassMid else palette.chipBg)
                    .border(
                      width = if (isSelected) 1.2.dp else 0.dp,
                      color = if (isSelected) barColor.copy(alpha = 0.65f) else Color.Transparent,
                      shape = RoundedCornerShape(22.dp),
                    )
                    .clickable {
                      playHaptic(UiHaptic.TAP)
                      playSound(UiSound.TAP)
                      selectedDayIdx = idx
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("kp_day_row_$idx"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.width(88.dp)) {
                    Text(
                      text = dayLabel,
                      style = MaterialTheme.typography.bodyLarge,
                      fontWeight = FontWeight.SemiBold,
                      color = palette.textPrimary,
                      maxLines = 1,
                    )
                    Text(
                      text = subDate,
                      style = MaterialTheme.typography.labelSmall,
                      color = palette.textSecondary,
                      maxLines = 1,
                    )
                  }

                  Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text(
                      text = info.title,
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Medium,
                      color = palette.textPrimary,
                      maxLines = 1,
                    )
                    Spacer(Modifier.height(5.dp))
                    BoxWithConstraints(
                      modifier =
                        Modifier
                          .fillMaxWidth()
                          .height(7.dp)
                          .clip(CircleShape)
                          .background(palette.textSecondary.copy(alpha = 0.16f)),
                    ) {
                      Box(
                        modifier =
                          Modifier
                            .width(maxWidth * animFraction)
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(
                              Brush.horizontalGradient(
                                colors = listOf(barColor.copy(alpha = 0.72f), barColor),
                              ),
                            ),
                      )
                    }
                  }

                  Spacer(Modifier.width(8.dp))
                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      text = "Kp ${formatKp(day.maxKp)}",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = barColor,
                    )
                    Text(
                      text = info.scale,
                      style = MaterialTheme.typography.labelSmall,
                      color = palette.textSecondary,
                    )
                  }
                }
              }
            }
          }

          val selectedDay = forecast.days.getOrNull(safeSelectedIdx)
          if (selectedDay != null && selectedDay.hourlyPoints.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(
              text = "Почасовой ход Kp (интервал 3 ч)",
              style = MaterialTheme.typography.titleSmall,
              color = palette.textSecondary,
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(selectedDay.hourlyPoints, key = { it.timeMillis }) { pt ->
                val ptColor = kpSeverityColor(pt.kp)
                val timeStr =
                  remember(pt.timeMillis) {
                    SimpleDateFormat("HH:mm", Locale("ru")).format(Date(pt.timeMillis))
                  }
                Column(
                  modifier =
                    Modifier
                      .width(64.dp)
                      .clip(RoundedCornerShape(20.dp))
                      .background(palette.chipBg)
                      .padding(vertical = 10.dp, horizontal = 6.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                  )
                  Spacer(Modifier.height(4.dp))
                  Box(
                    modifier =
                      Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ptColor),
                  )
                  Spacer(Modifier.height(4.dp))
                  Text(
                    text = formatKp(pt.kp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                  )
                  if (!pt.noaaScale.isNullOrBlank()) {
                    Text(
                      text = pt.noaaScale,
                      style = MaterialTheme.typography.labelSmall,
                      color = ptColor,
                      fontWeight = FontWeight.SemiBold,
                    )
                  }
                }
              }
            }
          }

          Spacer(Modifier.height(16.dp))
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.chipBg)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "Шкала силы геомагнитных бурь",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = palette.textPrimary,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              KpLegendChip("Kp 0–3 · Спокойно", kpSeverityColor(2.0), Modifier.weight(1f))
              KpLegendChip("Kp 4 · Возмущения", kpSeverityColor(4.0), Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              KpLegendChip("G1–G2 (5–6) · Буря", kpSeverityColor(5.5), Modifier.weight(1f))
              KpLegendChip("G3–G5 (7–9) · Сильная", kpSeverityColor(7.5), Modifier.weight(1f))
            }
          }
        }
      }

      Spacer(Modifier.height(22.dp))
    }
  }
}

@Composable
private fun KpLegendChip(
  label: String,
  dotColor: Color,
  modifier: Modifier = Modifier,
) {
  val palette = LocalLiquidPalette.current
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier
          .size(8.dp)
          .clip(CircleShape)
          .background(dotColor),
    )
    Spacer(Modifier.width(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = palette.textSecondary,
      maxLines = 1,
    )
  }
}

private fun kpSeverityColor(kp: Double): Color =
  when {
    kp >= 7.5 -> Color(0xFFAF52DE)
    kp >= 6.5 -> Color(0xFFFF3B30)
    kp >= 4.67 -> Color(0xFFFF9500)
    kp >= 3.67 -> Color(0xFFE5A100)
    else -> Color(0xFF34C759)
  }
