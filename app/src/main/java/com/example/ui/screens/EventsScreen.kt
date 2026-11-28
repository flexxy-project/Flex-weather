package com.example.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.WeatherEventItem
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.LocalLiquidPalette
import com.example.ui.viewmodel.AppUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EventsScreen(
  uiState: AppUiState,
  onEventClick: (WeatherEventItem) -> Unit,
  onShedSnow: (String) -> Unit,
  modifier: Modifier = Modifier,
  listState: LazyListState = rememberLazyListState(),
) {
  val palette = LocalLiquidPalette.current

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
      item(key = "events_title") {
        Text(
          text = "Особые события",
          style = MaterialTheme.typography.headlineLarge,
          color = palette.textPrimary,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
      }

      items(uiState.events, key = { it.id }) { event ->
        val cardId = "ev_${event.id}"
        LiquidGlassCard(
          cardId = cardId,
          isSnowActive = uiState.isSnowActive,
          isShaken = cardId in uiState.shakenCardIds,
          snowGeneration = uiState.snowGeneration,
          onShedSnow = onShedSnow,
          modifier =
            Modifier
              .clip(RoundedCornerShape(32.dp))
              .clickable { onEventClick(event) }
              .testTag("event_card_${event.id}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = event.emoji,
              fontSize = 38.sp,
              textAlign = TextAlign.Center,
              modifier = Modifier.width(52.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = event.title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text = event.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
              )
              Spacer(Modifier.height(6.dp))
              Text(
                text = "Нажмите, чтобы открыть подробности",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
              )
            }
            if (event.dateMillis != null) {
              Spacer(Modifier.width(8.dp))
              Column(horizontalAlignment = Alignment.End) {
                Text(
                  text = formatRelativeDays(event.dateMillis),
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = palette.accent,
                  textAlign = TextAlign.End,
                )
                Text(
                  text = formatEventDate(event.dateMillis),
                  style = MaterialTheme.typography.labelMedium,
                  color = palette.textSecondary,
                  textAlign = TextAlign.End,
                )
              }
            }
          }
        }
      }

      item(key = "events_footer") {
        Text(
          text =
            "Погодные события строятся только из текущего прогноза. NOAA — для геомагнитной активности; USNO и NASA — для фаз Луны, затмений и звездопадов.",
          style = MaterialTheme.typography.labelMedium,
          color = palette.textSecondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        )
      }
    }
  }
}

fun formatEventDate(millis: Long): String {
  val fmt = SimpleDateFormat("d MMMM", Locale("ru"))
  return fmt.format(Date(millis))
}

private fun formatRelativeDays(millis: Long): String {
  val today = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
  val target = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
  val diffDays = ((target - today) / 86_400_000.0).roundToInt()
  return when {
    diffDays <= 0 -> "Сегодня"
    diffDays == 1 -> "Завтра"
    diffDays < 60 -> "Через $diffDays дн."
    else -> "Через ~${(diffDays / 30.0).roundToInt()} мес."
  }
}
