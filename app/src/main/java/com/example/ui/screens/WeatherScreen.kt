package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CityLocation
import com.example.data.model.DailyForecast
import com.example.data.model.HourlyForecast
import com.example.data.model.TempUnit
import com.example.data.model.WeatherEnsemble
import com.example.data.model.formatKp
import com.example.data.model.formatPrecip
import com.example.data.model.formatTemp
import com.example.data.model.formatWind
import com.example.data.model.weatherVisual
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LocalAppInForeground
import com.example.ui.components.minimalGlassSurface
import com.example.ui.components.snowCap
import com.example.ui.theme.LocalLiquidPalette
import com.example.ui.theme.ThermalCold
import com.example.ui.theme.ThermalMild
import com.example.ui.theme.ThermalWarm
import com.example.ui.viewmodel.AppUiState
import com.example.ui.viewmodel.KpUiState
import com.example.ui.viewmodel.WeatherUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
  uiState: AppUiState,
  onRefresh: () -> Unit,
  onOpenCityPicker: () -> Unit,
  onSelectFavorite: (CityLocation) -> Unit,
  onToggleFavorite: (CityLocation) -> Unit,
  onOpenDayDetail: (Int) -> Unit,
  onShedSnow: (String) -> Unit,
  modifier: Modifier = Modifier,
  onOpenMagneticStorms: () -> Unit = {},
  onWeatherInteract: () -> Unit = {},
  listState: LazyListState = rememberLazyListState(),
  isNightScene: Boolean = false,
) {
  val palette = LocalLiquidPalette.current
  val settings = uiState.settings

  PullToRefreshBox(
    isRefreshing = uiState.isRefreshing,
    onRefresh = onRefresh,
    modifier = modifier.fillMaxSize(),
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        if (settings.favorites.isNotEmpty()) {
          item(key = "favorites_row") {
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              contentPadding = PaddingValues(top = 6.dp, bottom = 2.dp),
            ) {
              items(settings.favorites, key = { "${it.name}_${it.latitude}" }) { fav ->
                val favCapId = "fav_${fav.name}"
                Box(
                  modifier =
                    Modifier
                      .snowCap(
                        capId = favCapId,
                        isSnowActive = uiState.isSnowActive,
                        isShaken = favCapId in uiState.shakenCardIds,
                        snowGeneration = uiState.snowGeneration,
                        onShedSnow = onShedSnow,
                      )
                      .minimalGlassSurface(shape = CircleShape, cornerRadius = 24.dp)
                      .clickable { onSelectFavorite(fav) }
                      .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                  Text(
                    text = fav.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary,
                  )
                }
              }
            }
          }
        }

        when (val wState = uiState.weatherState) {
          is WeatherUiState.Loading -> {
            item(key = "loading_card") {
              LiquidGlassCard(
                cardId = "loading",
                isSnowActive = uiState.isSnowActive,
                isShaken = "loading" in uiState.shakenCardIds,
                snowGeneration = uiState.snowGeneration,
                onShedSnow = onShedSnow,
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Text(
                    text = "Загружаю погоду…",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textSecondary,
                  )
                  Spacer(Modifier.height(6.dp))
                  Text(
                    text = "Получаю данные сразу из нескольких метеомоделей",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            }
          }

          is WeatherUiState.Error -> {
            item(key = "error_card") {
              LiquidGlassCard(
                cardId = "error",
                isSnowActive = uiState.isSnowActive,
                isShaken = "error" in uiState.shakenCardIds,
                snowGeneration = uiState.snowGeneration,
                onShedSnow = onShedSnow,
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Text(
                    text = "Не удалось получить погоду",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                  )
                  Spacer(Modifier.height(6.dp))
                  Text(
                    text = "Сервер погоды не ответил. Нажмите «Повторить». Поиск города работает отдельно.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                  )
                  Spacer(Modifier.height(6.dp))
                  Text(
                    text = wState.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                  )
                  Spacer(Modifier.height(16.dp))
                  Button(
                    onClick = onRefresh,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier.testTag("retry_button"),
                  ) {
                    Text("Повторить", color = Color.White, fontWeight = FontWeight.Medium)
                  }
                }
              }
            }
          }

          is WeatherUiState.Success -> {
            val ensemble = wState.ensemble
            val current = ensemble.hours.getOrNull(ensemble.currentHourIndex)
            val today = ensemble.days.firstOrNull()

            if (current != null) {
              val kpBadgeText =
                when (val kState = uiState.kpState) {
                  is KpUiState.Success -> {
                    val v = kState.forecast.currentKp ?: kState.forecast.maxKp
                    formatKp(v)
                  }
                  else -> "–"
                }

              item(key = "hero_card") {
                HeroWeatherCard(
                  city = settings.city,
                  isFavorite = settings.favorites.any { it.name == settings.city.name },
                  ensemble = ensemble,
                  current = current,
                  today = today,
                  unit = settings.unit,
                  isNightScene = isNightScene,
                  isRefreshing = uiState.isRefreshing,
                  kpBadgeText = kpBadgeText,
                  isSnowActive = uiState.isSnowActive,
                  isShaken = "hero" in uiState.shakenCardIds,
                  snowGeneration = uiState.snowGeneration,
                  onShedSnow = onShedSnow,
                  onOpenCityPicker = onOpenCityPicker,
                  onToggleFavorite = { onToggleFavorite(settings.city) },
                  onCompareSources = { if (today != null) onOpenDayDetail(0) },
                  onRefresh = onRefresh,
                  onOpenMagneticStorms = onOpenMagneticStorms,
                  onWeatherInteract = onWeatherInteract,
                  modifier = Modifier.animateItem(),
                )
              }

              item(key = "hourly_card") {
                HourlyForecastCard(
                  hours = ensemble.hours.drop(ensemble.currentHourIndex).take(30),
                  unit = settings.unit,
                  isSnowActive = uiState.isSnowActive,
                  isShaken = "hourly" in uiState.shakenCardIds,
                  snowGeneration = uiState.snowGeneration,
                  onShedSnow = onShedSnow,
                  modifier = Modifier.animateItem(),
                )
              }

              if (ensemble.days.isNotEmpty()) {
                item(key = "daily_card") {
                  DailyForecastCard(
                    days = ensemble.days,
                    unit = settings.unit,
                    isSnowActive = uiState.isSnowActive,
                    isShaken = "daily" in uiState.shakenCardIds,
                    snowGeneration = uiState.snowGeneration,
                    onShedSnow = onShedSnow,
                    onDayClick = onOpenDayDetail,
                    modifier = Modifier.animateItem(),
                  )
                }
              }

              item(key = "details_card") {
                TodayDetailsCard(
                  today = today,
                  current = current,
                  unit = settings.unit,
                  isSnowActive = uiState.isSnowActive,
                  isShaken = "details" in uiState.shakenCardIds,
                  snowGeneration = uiState.snowGeneration,
                  onShedSnow = onShedSnow,
                  modifier = Modifier.animateItem(),
                )
              }
            } else {
              item(key = "empty_hours_card") {
                LiquidGlassCard(
                  cardId = "empty_hours",
                  isSnowActive = uiState.isSnowActive,
                  isShaken = "empty_hours" in uiState.shakenCardIds,
                  snowGeneration = uiState.snowGeneration,
                  onShedSnow = onShedSnow,
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Text(
                      text = "Нет почасовых данных для ${settings.city.name}",
                      style = MaterialTheme.typography.titleMedium,
                      color = palette.textPrimary,
                      textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                      onClick = onRefresh,
                      shape = CircleShape,
                      colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    ) {
                      Text("Обновить", color = Color.White, fontWeight = FontWeight.Medium)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HeroWeatherCard(
  city: CityLocation,
  isFavorite: Boolean,
  ensemble: WeatherEnsemble,
  current: HourlyForecast,
  today: DailyForecast?,
  unit: TempUnit,
  isNightScene: Boolean,
  isRefreshing: Boolean,
  kpBadgeText: String,
  isSnowActive: Boolean,
  isShaken: Boolean,
  snowGeneration: Long,
  onShedSnow: (String) -> Unit,
  onOpenCityPicker: () -> Unit,
  onToggleFavorite: () -> Unit,
  onCompareSources: () -> Unit,
  onRefresh: () -> Unit,
  onOpenMagneticStorms: () -> Unit,
  onWeatherInteract: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalLiquidPalette.current
  val updatedStr =
    remember(ensemble.updatedAtMillis) {
      SimpleDateFormat("HH:mm", Locale("ru")).format(Date(ensemble.updatedAtMillis))
    }

  val appInForeground = LocalAppInForeground.current
  val bobOffset =
    if (appInForeground) {
      val bobTransition = rememberInfiniteTransition(label = "hero_icon_bob")
      val animBob by
        bobTransition.animateFloat(
          initialValue = 0f,
          targetValue = -6f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(3000, easing = FastOutSlowInEasing),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "bob_y",
        )
      animBob
    } else {
      0f
    }

  val refreshRotation =
    if (isRefreshing && appInForeground) {
      val spinTransition = rememberInfiniteTransition(label = "refresh_spin")
      val activeSpin by
        spinTransition.animateFloat(
          initialValue = 0f,
          targetValue = 360f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(900, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "spin_deg",
        )
      activeSpin
    } else {
      0f
    }

  LiquidGlassCard(
    cardId = "hero",
    isSnowActive = isSnowActive,
    isShaken = isShaken,
    snowGeneration = snowGeneration,
    onShedSnow = onShedSnow,
    modifier = modifier,
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
      ) {
        // Left: glass circular refresh icon button with HH:mm timestamp neatly underneath
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.width(52.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onRefresh)
                .testTag("hero_refresh_button"),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier
                  .size(38.dp)
                  .minimalGlassSurface(shape = CircleShape, cornerRadius = 19.dp)
                  .background(
                    Brush.radialGradient(
                      colors = listOf(palette.glassHighlight, Color.Transparent),
                    ),
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Обновить погоду",
                tint = palette.textPrimary,
                modifier =
                  Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = refreshRotation },
              )
            }
          }
          Text(
            text = updatedStr,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            maxLines = 1,
          )
        }

        // Center: city selector + favorite toggle
        Row(
          modifier = Modifier.weight(1f).height(48.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${city.name} ▾",
            style = MaterialTheme.typography.headlineSmall,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
              Modifier
                .weight(1f, fill = false)
                .clip(CircleShape)
                .clickable(onClick = onOpenCityPicker)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("hero_city_button"),
          )
          IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("favorite_toggle_button"),
          ) {
            Text(
              text = if (isFavorite) "★" else "☆",
              fontSize = 19.sp,
              color = palette.accent,
            )
          }
        }

        // Right: glass circular monochrome magnet button for 7-day magnetic storms forecast
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.width(52.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onOpenMagneticStorms)
                .testTag("hero_magnet_button"),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier
                  .size(38.dp)
                  .minimalGlassSurface(shape = CircleShape, cornerRadius = 19.dp)
                  .background(
                    Brush.radialGradient(
                      colors = listOf(palette.glassHighlight, Color.Transparent),
                    ),
                  ),
              contentAlignment = Alignment.Center,
            ) {
              MonochromeMagnetIcon(
                tint = palette.textPrimary,
                modifier = Modifier.size(19.dp),
              )
            }
          }
          Text(
            text = kpBadgeText,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            maxLines = 1,
          )
        }
      }

      Spacer(Modifier.height(4.dp))
      AnimatedContent(
        targetState = Triple(current.weatherCode, isNightScene, formatTemp(current.tempC, unit)),
        transitionSpec = {
          (fadeIn(tween(420, easing = FastOutSlowInEasing)) +
            slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it / 3 }) togetherWith
            (fadeOut(tween(240, easing = FastOutSlowInEasing)) +
              slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { -it / 3 })
        },
        label = "hero_weather_transition",
      ) { (wCode, night, tempStr) ->
        val visual = weatherVisual(wCode, isNight = night)
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier =
            Modifier
              .clip(RoundedCornerShape(26.dp))
              .clickable(onClick = onWeatherInteract)
              .padding(horizontal = 14.dp, vertical = 2.dp)
              .testTag("hero_weather_badge"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Text(
              text = tempStr,
              style = MaterialTheme.typography.displayLarge,
              color = palette.textPrimary,
            )
            Spacer(Modifier.width(12.dp))
            Text(
              text = visual.emoji,
              fontSize = 54.sp,
              modifier = Modifier.graphicsLayer { translationY = bobOffset },
            )
          }

          Text(
            text = visual.label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
          )
        }
      }

      if (today != null) {
        Spacer(Modifier.height(2.dp))
        Text(
          text = "Макс ${formatTemp(today.tempMaxC, unit)} · Мин ${formatTemp(today.tempMinC, unit)}",
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
        )
      }

      Spacer(Modifier.height(14.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        HeroMetricTile(
          label = "Ощущается",
          value = formatTemp(current.apparentTempC, unit),
          modifier = Modifier.weight(1f),
        )
        HeroMetricTile(
          label = "Влажность",
          value = current.humidity?.let { "${it.roundToInt()}%" } ?: "–",
          modifier = Modifier.weight(1f),
        )
        HeroMetricTile(
          label = "Ветер",
          value = formatWind(current.windSpeedKmh),
          modifier = Modifier.weight(1f),
        )
      }

      if (today != null) {
        Spacer(Modifier.height(14.dp))
        Button(
          onClick = onCompareSources,
          shape = CircleShape,
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
          contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
          modifier =
            Modifier
              .snowCap(
                capId = "btn_compare",
                isSnowActive = isSnowActive,
                isShaken = isShaken,
                snowGeneration = snowGeneration,
                onShedSnow = onShedSnow,
              )
              .testTag("compare_sources_button"),
        ) {
          Text(
            text = "Сравнить источники",
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun HeroMetricTile(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalLiquidPalette.current
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(24.dp))
        .background(palette.chipBg)
        .padding(horizontal = 10.dp, vertical = 11.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = palette.textSecondary,
      maxLines = 1,
    )
    Spacer(Modifier.height(2.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Bold,
      color = palette.textPrimary,
      maxLines = 1,
    )
  }
}

@Composable
fun MonochromeMagnetIcon(
  tint: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val strokeW = w * 0.21f
    val r = (w - strokeW) * 0.42f
    val cx = w * 0.5f
    val arcCenterY = h * 0.56f

    rotate(degrees = -35f, pivot = Offset(cx, h * 0.5f)) {
      // U-shaped magnet arc (bottom half)
      drawArc(
        color = tint,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(cx - r, arcCenterY - r),
        size = Size(r * 2f, r * 2f),
        style = Stroke(width = strokeW, cap = StrokeCap.Butt),
      )

      val armBottom = arcCenterY + 0.5f
      val gapTop = h * 0.30f
      val tipTop = h * 0.14f
      val tipGap = h * 0.08f

      // Left & right arms up to pole gap
      drawLine(
        color = tint,
        start = Offset(cx - r, armBottom),
        end = Offset(cx - r, gapTop + tipGap),
        strokeWidth = strokeW,
        cap = StrokeCap.Butt,
      )
      drawLine(
        color = tint,
        start = Offset(cx + r, armBottom),
        end = Offset(cx + r, gapTop + tipGap),
        strokeWidth = strokeW,
        cap = StrokeCap.Butt,
      )

      // Monochrome pole tips separated by clean notch
      drawLine(
        color = tint,
        start = Offset(cx - r, gapTop),
        end = Offset(cx - r, tipTop),
        strokeWidth = strokeW,
        cap = StrokeCap.Round,
      )
      drawLine(
        color = tint,
        start = Offset(cx + r, gapTop),
        end = Offset(cx + r, tipTop),
        strokeWidth = strokeW,
        cap = StrokeCap.Round,
      )
    }
  }
}

@Composable
private fun HourlyForecastCard(
  hours: List<HourlyForecast>,
  unit: TempUnit,
  isSnowActive: Boolean,
  isShaken: Boolean,
  snowGeneration: Long,
  onShedSnow: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalLiquidPalette.current
  LiquidGlassCard(
    cardId = "hourly",
    isSnowActive = isSnowActive,
    isShaken = isShaken,
    snowGeneration = snowGeneration,
    onShedSnow = onShedSnow,
    modifier = modifier,
  ) {
    Column {
      Text(
        text = "Почасовой прогноз",
        style = MaterialTheme.typography.titleSmall,
        color = palette.textSecondary,
      )
      Spacer(Modifier.height(12.dp))
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        itemsIndexed(hours, key = { index, item -> "${index}_${item.isoTime}" }) { idx, item ->
          val timeLabel = if (idx == 0) "Сейчас" else item.isoTime.drop(11).take(5)
          val visual = weatherVisual(item.weatherCode, isNight = item.isDay == 0)
          Column(
            modifier =
              Modifier
                .width(62.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(if (idx == 0) palette.chipBg else Color.Transparent)
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = timeLabel,
              style = MaterialTheme.typography.labelMedium,
              color = palette.textSecondary,
            )
            Spacer(Modifier.height(6.dp))
            Text(text = visual.emoji, fontSize = 24.sp)
            Spacer(Modifier.height(6.dp))
            Text(
              text = formatTemp(item.tempC, unit),
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = palette.textPrimary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DailyForecastCard(
  days: List<DailyForecast>,
  unit: TempUnit,
  isSnowActive: Boolean,
  isShaken: Boolean,
  snowGeneration: Long,
  onShedSnow: (String) -> Unit,
  onDayClick: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalLiquidPalette.current
  val globalMin = remember(days) { days.mapNotNull { it.tempMinC }.minOrNull() ?: 0.0 }
  val globalMax = remember(days) { days.mapNotNull { it.tempMaxC }.maxOrNull() ?: 1.0 }
  val range = (globalMax - globalMin).takeIf { it > 0.01 } ?: 1.0

  LiquidGlassCard(
    cardId = "daily",
    isSnowActive = isSnowActive,
    isShaken = isShaken,
    snowGeneration = snowGeneration,
    onShedSnow = onShedSnow,
    modifier = modifier,
  ) {
    Column {
      Text(
        text = "Прогноз на 7 дней",
        style = MaterialTheme.typography.titleSmall,
        color = palette.textSecondary,
      )
      Spacer(Modifier.height(8.dp))
      days.forEachIndexed { idx, day ->
        val dayLabel = if (idx == 0) "Сегодня" else formatDayShort(day.isoDate)
        val visual = weatherVisual(day.weatherCode)
        val loFrac = (((day.tempMinC ?: globalMin) - globalMin) / range).toFloat().coerceIn(0f, 1f)
        val hiFrac = (((day.tempMaxC ?: globalMax) - globalMin) / range).toFloat().coerceIn(loFrac, 1f)

        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(22.dp))
              .clickable { onDayClick(idx) }
              .padding(horizontal = 8.dp, vertical = 11.dp)
              .testTag("day_row_$idx"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = dayLabel,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = palette.textPrimary,
            modifier = Modifier.width(66.dp),
            maxLines = 1,
          )
          Text(
            text = visual.emoji,
            fontSize = 24.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(34.dp),
          )
          Text(
            text = formatTemp(day.tempMinC, unit),
            style = MaterialTheme.typography.bodyLarge,
            color = palette.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(38.dp),
          )
          BoxWithConstraints(
            modifier =
              Modifier
                .weight(1f)
                .height(5.dp)
                .clip(CircleShape)
                .background(palette.chipBg),
          ) {
            val barWidth = (maxWidth * (hiFrac - loFrac)).coerceAtLeast(8.dp)
            val barOffset = maxWidth * loFrac
            Box(
              modifier =
                Modifier
                  .offset(x = barOffset)
                  .width(barWidth)
                  .height(5.dp)
                  .clip(CircleShape)
                  .background(
                    Brush.horizontalGradient(
                      listOf(ThermalCold, ThermalMild, ThermalWarm),
                    )
                  ),
            )
          }
          Text(
            text = formatTemp(day.tempMaxC, unit),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            modifier = Modifier.width(38.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun TodayDetailsCard(
  today: DailyForecast?,
  current: HourlyForecast,
  unit: TempUnit,
  isSnowActive: Boolean,
  isShaken: Boolean,
  snowGeneration: Long,
  onShedSnow: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalLiquidPalette.current
  val items =
    listOf(
      "Температура" to formatTemp(current.tempC, unit),
      "Влажность" to (current.humidity?.let { "${it.roundToInt()}%" } ?: "–"),
      "Ветер сейчас" to formatWind(current.windSpeedKmh),
      "Осадки" to formatPrecip(today?.precipitationMm ?: current.precipitationMm),
      "Рассвет" to formatHm(today?.sunriseIso),
      "Закат" to formatHm(today?.sunsetIso),
    )

  LiquidGlassCard(
    cardId = "details",
    isSnowActive = isSnowActive,
    isShaken = isShaken,
    snowGeneration = snowGeneration,
    onShedSnow = onShedSnow,
    modifier = modifier,
  ) {
    Column {
      Text(
        text = "Сегодня подробнее",
        style = MaterialTheme.typography.titleSmall,
        color = palette.textSecondary,
      )
      Spacer(Modifier.height(12.dp))
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { rowItems ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            rowItems.forEach { (label, value) ->
              Column(
                modifier =
                  Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(26.dp))
                    .background(palette.chipBg)
                    .padding(14.dp),
              ) {
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = palette.textSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                  text = value,
                  style = MaterialTheme.typography.headlineMedium,
                  fontWeight = FontWeight.Light,
                  fontSize = 22.sp,
                  color = palette.textPrimary,
                )
              }
            }
          }
        }
      }
    }
  }
}

fun formatDayShort(isoDate: String): String {
  return runCatching {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = utc }
    val outFmt = SimpleDateFormat("EE, d", Locale("ru")).apply { timeZone = utc }
    val date = inFmt.parse(isoDate) ?: return isoDate
    outFmt.format(date).replaceFirstChar { it.uppercase() }
  }.getOrDefault(isoDate)
}

fun formatHm(isoTime: String?): String {
  if (isoTime.isNullOrBlank() || isoTime.length < 16) return "–"
  return isoTime.substring(11, 16)
}
