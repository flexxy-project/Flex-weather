package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.app.Notification
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object WeatherNotificationManager {

  const val CHANNEL_FROST = "frost_alerts"
  const val CHANNEL_STORMS = "magnetic_storm_alerts"
  const val CHANNEL_DAILY = "daily_weather_report"
  const val CHANNEL_ASTRONOMY = "astronomy_events"

  private const val NOTIF_ID_FROST = 1001
  private const val NOTIF_ID_STORM = 1002
  private const val NOTIF_ID_DAILY = 1003

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val channels =
      listOf(
        NotificationChannel(
          CHANNEL_FROST,
          "Мороз и похолодание",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = "Предупреждения, когда температура опускается ниже выбранного порога"
        },
        NotificationChannel(
          CHANNEL_STORMS,
          "Магнитные бури",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = "Предупреждения о повышенной геомагнитной активности Kp"
        },
        NotificationChannel(
          CHANNEL_DAILY,
          "Отчёт о погоде",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "Ежедневная утренняя сводка с температурой, ветром и осадками"
        },
        NotificationChannel(
          CHANNEL_ASTRONOMY,
          "Луна, затмения и звездопады",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "Заблаговременные напоминания о фазах Луны, затмениях и метеорных потоках"
        },
      )
    manager.createNotificationChannels(channels)
  }

  fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
  }

  fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val powerManager = context.getSystemService(PowerManager::class.java) ?: return false
    return runCatching { powerManager.isIgnoringBatteryOptimizations(context.packageName) }
      .getOrDefault(false)
  }

  fun openBatteryOptimizationSettings(context: Context) {
    val batteryIntent =
      Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    val launched =
      runCatching {
        context.startActivity(batteryIntent)
        true
      }.getOrDefault(false)

    if (!launched) {
      val detailsIntent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.fromParts("package", context.packageName, null)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      runCatching { context.startActivity(detailsIntent) }
    }
  }

  fun openAppNotificationSettings(context: Context) {
    val intent =
      Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    val launched =
      runCatching {
        context.startActivity(intent)
        true
      }.getOrDefault(false)
    if (!launched) {
      val detailsIntent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.fromParts("package", context.packageName, null)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      runCatching { context.startActivity(detailsIntent) }
    }
  }

  fun postFrostNotification(context: Context, payload: FrostNotificationPayload) {
    post(
      context = context,
      channelId = CHANNEL_FROST,
      notificationId = NOTIF_ID_FROST,
      title = payload.title,
      body = payload.body,
      card = payload.card,
      priority = NotificationCompat.PRIORITY_HIGH,
    )
  }

  fun postStormNotification(context: Context, payload: StormNotificationPayload) {
    post(
      context = context,
      channelId = CHANNEL_STORMS,
      notificationId = NOTIF_ID_STORM,
      title = payload.title,
      body = payload.body,
      card = payload.card,
      priority = NotificationCompat.PRIORITY_HIGH,
    )
  }

  fun postDailyReportNotification(context: Context, payload: DailyReportPayload) {
    post(
      context = context,
      channelId = CHANNEL_DAILY,
      notificationId = NOTIF_ID_DAILY,
      title = payload.title,
      body = payload.body,
      card = payload.card,
      priority = NotificationCompat.PRIORITY_DEFAULT,
    )
  }

  fun postEventNotification(context: Context, payload: EventNotificationPayload) {
    post(
      context = context,
      channelId = payload.channelId,
      notificationId = payload.notificationId,
      title = payload.title,
      body = payload.body,
      card = payload.card,
      priority = NotificationCompat.PRIORITY_DEFAULT,
    )
  }

  internal fun buildStyledNotification(
    context: Context,
    channelId: String,
    notificationId: Int,
    title: String,
    body: String,
    card: NotificationVisualCard,
    priority: Int,
  ): Notification {
    val launchIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val compactView = buildCompactRemoteViews(context, card)
    val expandedView = buildExpandedRemoteViews(context, card)
    val accentColorRes =
      when (card.heroTone) {
        NotificationChipTone.FROST -> R.color.notif_accent_frost
        NotificationChipTone.STORM -> R.color.notif_accent_storm
        NotificationChipTone.RAIN, NotificationChipTone.NEUTRAL -> R.color.notif_accent_daily
      }

    return NotificationCompat.Builder(context, channelId)
      .setSmallIcon(R.drawable.ic_notification_weather)
      .setColor(ContextCompat.getColor(context, accentColorRes))
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.DecoratedCustomViewStyle())
      .setCustomContentView(compactView)
      .setCustomBigContentView(expandedView)
      .setPriority(priority)
      .setAutoCancel(true)
      .setContentIntent(pendingIntent)
      .build()
  }

  private fun buildCompactRemoteViews(
    context: Context,
    card: NotificationVisualCard,
  ): RemoteViews =
    RemoteViews(context.packageName, R.layout.notification_weather_compact).apply {
      setInt(R.id.notif_compact_badge, "setBackgroundResource", pillBackgroundRes(card.heroTone))
      setTextViewText(R.id.notif_compact_emoji, card.emoji)
      setTextViewText(R.id.notif_compact_metric, card.heroMetric)
      setTextViewText(R.id.notif_compact_title, "${card.headerTitle} · ${card.headerSubtitle}")
      setTextViewText(R.id.notif_compact_subtitle, card.compactSubtitle)
    }

  private fun buildExpandedRemoteViews(
    context: Context,
    card: NotificationVisualCard,
  ): RemoteViews =
    RemoteViews(context.packageName, R.layout.notification_weather_expanded).apply {
      setInt(R.id.notif_expanded_hero_badge, "setBackgroundResource", heroBadgeRes(card.heroTone))
      setTextViewText(R.id.notif_expanded_emoji, card.emoji)
      setTextViewText(R.id.notif_expanded_metric, card.heroMetric)
      setTextViewText(R.id.notif_expanded_title, card.headerTitle)
      setTextViewText(R.id.notif_expanded_city, card.headerSubtitle)
      setInt(R.id.notif_expanded_tag, "setBackgroundResource", pillBackgroundRes(card.heroTone))
      setTextViewText(R.id.notif_expanded_tag, card.tagLabel)
      setTextViewText(R.id.notif_expanded_body, card.body)

      val chipBoxes = intArrayOf(R.id.notif_chip_1_box, R.id.notif_chip_2_box, R.id.notif_chip_3_box)
      val chipLabels = intArrayOf(R.id.notif_chip_1_label, R.id.notif_chip_2_label, R.id.notif_chip_3_label)
      val chipValues = intArrayOf(R.id.notif_chip_1_value, R.id.notif_chip_2_value, R.id.notif_chip_3_value)

      for (i in 0 until 3) {
        val chip = card.chips.getOrNull(i)
        if (chip != null) {
          setInt(chipBoxes[i], "setBackgroundResource", pillBackgroundRes(chip.tone))
          setTextViewText(chipLabels[i], chip.label)
          setTextViewText(chipValues[i], chip.value)
        }
      }
    }

  private fun pillBackgroundRes(tone: NotificationChipTone): Int =
    when (tone) {
      NotificationChipTone.FROST -> R.drawable.bg_notif_pill_frost
      NotificationChipTone.STORM -> R.drawable.bg_notif_pill_storm
      NotificationChipTone.RAIN -> R.drawable.bg_notif_pill_rain
      NotificationChipTone.NEUTRAL -> R.drawable.bg_notif_pill
    }

  private fun heroBadgeRes(tone: NotificationChipTone): Int =
    when (tone) {
      NotificationChipTone.FROST -> R.drawable.bg_notif_pill_frost
      NotificationChipTone.STORM -> R.drawable.bg_notif_pill_storm
      NotificationChipTone.RAIN -> R.drawable.bg_notif_pill_rain
      NotificationChipTone.NEUTRAL -> R.drawable.bg_notif_hero_badge
    }

  private fun post(
    context: Context,
    channelId: String,
    notificationId: Int,
    title: String,
    body: String,
    card: NotificationVisualCard,
    priority: Int,
  ) {
    if (!hasNotificationPermission(context)) return
    ensureChannels(context)
    val notification =
      buildStyledNotification(
        context = context,
        channelId = channelId,
        notificationId = notificationId,
        title = title,
        body = body,
        card = card,
        priority = priority,
      )
    runCatching {
      NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
  }
}
