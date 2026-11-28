package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.theme.LocalLiquidPalette
import com.example.update.AppReleaseInfo

@Composable
fun UpdateAvailableDialog(
  release: AppReleaseInfo,
  currentVersion: String,
  onDownload: () -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalLiquidPalette.current
  val shape = RoundedCornerShape(30.dp)

  Dialog(onDismissRequest = onDismiss) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("update_dialog")
          .clip(shape)
          .background(
            Brush.verticalGradient(
              listOf(
                palette.glassTop,
                palette.glassMid,
                palette.glassBottom,
              )
            )
          )
          .border(1.dp, palette.glassOuterBorder, shape)
          .padding(22.dp),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f))
                .padding(horizontal = 12.dp, vertical = 5.dp),
          ) {
            Text(
              text = "v${release.versionName}",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = palette.accent,
            )
          }
          Text(
            text = "текущая v$currentVersion",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary,
          )
        }

        Spacer(Modifier.height(12.dp))
        Text(
          text = "Обновите приложение",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.SemiBold,
          color = palette.textPrimary,
        )
        Spacer(Modifier.height(8.dp))

        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(max = 220.dp)
              .clip(RoundedCornerShape(18.dp))
              .background(palette.chipBg)
              .padding(12.dp)
              .verticalScroll(rememberScrollState()),
        ) {
          Text(
            text = release.changelog,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 20.sp,
            color = palette.textPrimary,
          )
        }

        Spacer(Modifier.height(18.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("update_later_button"),
          ) {
            Text(
              text = "Позже",
              color = palette.textSecondary,
              fontWeight = FontWeight.Medium,
            )
          }
          Spacer(Modifier.width(8.dp))
          Button(
            onClick = onDownload,
            shape = CircleShape,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = Color.White,
              ),
            modifier = Modifier.testTag("update_download_button"),
          ) {
            Text(
              text = "Перейти в репозиторий",
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }
  }
}
