package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.AlarmManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.model.UserSettings
import com.example.data.repository.SettingsStore
import com.example.data.repository.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit

object NotificationScheduler {

  private const val PERIODIC_ALERT_WORK_NAME = "weather_glass_periodic_alerts"
  private const val IMMEDIATE_ALERT_WORK_NAME = "weather_glass_immediate_alerts"
  private const val DAILY_REPORT_REQUEST_CODE = 7102

  fun syncSchedules(
    context: Context,
    settings: UserSettings,
    runImmediateCheck: Boolean = false,
  ) {
    val appContext = context.applicationContext
    WeatherNotificationManager.ensureChannels(appContext)

    if (!settings.notificationSetupDone || !WeatherNotificationManager.hasNotificationPermission(appContext)) {
      cancelAll(appContext)
      return
    }

    val workManager = runCatching { WorkManager.getInstance(appContext) }.getOrNull()
    val needsBackgroundMonitor =
      settings.frostAlertEnabled ||
        settings.stormAlertEnabled ||
        settings.dailyReportEnabled ||
        settings.moonPhaseAlertEnabled ||
        settings.eclipseAlertEnabled ||
        settings.meteorAlertEnabled

    if (workManager != null) {
      if (needsBackgroundMonitor) {
        val constraints =
          Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val periodicRequest =
          PeriodicWorkRequestBuilder<WeatherAlertWorker>(3, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(
          PERIODIC_ALERT_WORK_NAME,
          ExistingPeriodicWorkPolicy.KEEP,
          periodicRequest,
        )

        if (
          runImmediateCheck &&
            (settings.frostAlertEnabled ||
              settings.stormAlertEnabled ||
              settings.moonPhaseAlertEnabled ||
              settings.eclipseAlertEnabled ||
              settings.meteorAlertEnabled)
        ) {
          val oneTimeRequest =
            OneTimeWorkRequestBuilder<WeatherAlertWorker>()
              .setConstraints(constraints)
              .build()
          workManager.enqueueUniqueWork(
            IMMEDIATE_ALERT_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            oneTimeRequest,
          )
        }
      } else {
        workManager.cancelUniqueWork(PERIODIC_ALERT_WORK_NAME)
        workManager.cancelUniqueWork(IMMEDIATE_ALERT_WORK_NAME)
      }
    }

    if (settings.dailyReportEnabled) {
      scheduleDailyReportAlarm(appContext, settings.dailyReportHour, settings.dailyReportMinute)
    } else {
      cancelDailyReportAlarm(appContext)
    }
  }

  fun scheduleDailyReportAlarm(context: Context, hour: Int, minute: Int) {
    val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
    val triggerAtMillis = computeNextAlarmMillis(hour = hour, minute = minute)
    val pendingIntent = dailyReportPendingIntent(context)
    AlarmManagerCompat.setAndAllowWhileIdle(
      alarmManager,
      AlarmManager.RTC_WAKEUP,
      triggerAtMillis,
      pendingIntent,
    )
  }

  fun cancelDailyReportAlarm(context: Context) {
    val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
    alarmManager.cancel(dailyReportPendingIntent(context))
  }

  fun cancelAll(context: Context) {
    runCatching {
      val wm = WorkManager.getInstance(context.applicationContext)
      wm.cancelUniqueWork(PERIODIC_ALERT_WORK_NAME)
      wm.cancelUniqueWork(IMMEDIATE_ALERT_WORK_NAME)
    }
    cancelDailyReportAlarm(context)
  }

  internal fun computeNextAlarmMillis(
    hour: Int,
    minute: Int,
    nowMillis: Long = System.currentTimeMillis(),
  ): Long {
    val cal =
      Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
        set(Calendar.MINUTE, minute.coerceIn(0, 59))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    if (cal.timeInMillis <= nowMillis + 5_000L) {
      cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return cal.timeInMillis
  }

  private fun dailyReportPendingIntent(context: Context): PendingIntent {
    val intent = Intent(context.applicationContext, DailyReportAlarmReceiver::class.java)
    return PendingIntent.getBroadcast(
      context.applicationContext,
      DAILY_REPORT_REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}

class WeatherAlertWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val context = applicationContext
    if (!WeatherNotificationManager.hasNotificationPermission(context)) {
      return Result.success()
    }

    val settingsStore = SettingsStore(context)
    val settings = settingsStore.settingsFlow.first()
    if (!settings.notificationSetupDone) return Result.success()

    val repository = WeatherRepository()
    val todayIso = NotificationContentBuilder.todayIsoDate()
    val needsEnsemble = settings.frostAlertEnabled || settings.dailyReportEnabled
    val needsKp = settings.stormAlertEnabled
    val needsMoon = settings.moonPhaseAlertEnabled

    val (ensemble, kpForecast, moonPhases) = coroutineScope {
      val ensembleDeferred =
        if (needsEnsemble) {
          async { runCatching { repository.fetchEnsemble(settings.city, settings.selectedModels) }.getOrNull() }
        } else {
          null
        }
      val kpDeferred =
        if (needsKp) {
          async { runCatching { repository.fetchKpForecast() }.getOrNull() }
        } else {
          null
        }
      val moonDeferred =
        if (needsMoon) {
          async { runCatching { repository.fetchUpcomingMoonPhasesCached(context) }.getOrDefault(emptyList()) }
        } else {
          null
        }
      Triple(ensembleDeferred?.await(), kpDeferred?.await(), moonDeferred?.await().orEmpty())
    }

    if (ensemble != null) {
      NotificationContentBuilder.evaluateFrostAlert(ensemble, settings, todayIso)?.let { payload ->
        WeatherNotificationManager.postFrostNotification(context, payload)
        settingsStore.recordFrostAlertSent(todayIso, payload.variantIndex)
      }

      // Catch-up delivery if Balanced mode delayed AlarmManager past the chosen report time
      if (settings.dailyReportEnabled && settings.lastDailyReportDate != todayIso) {
        val nowCal = Calendar.getInstance()
        val nowMinutes = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
        val targetMinutes = settings.dailyReportHour * 60 + settings.dailyReportMinute
        if (nowMinutes >= targetMinutes) {
          NotificationContentBuilder.buildDailyWeatherReport(ensemble, settings, todayIso)?.let { report ->
            WeatherNotificationManager.postDailyReportNotification(context, report)
            settingsStore.recordDailyReportSent(todayIso)
          }
        }
      }
    }

    if (kpForecast != null) {
      NotificationContentBuilder.evaluateStormAlert(kpForecast, settings, todayIso)?.let { payload ->
        WeatherNotificationManager.postStormNotification(context, payload)
        settingsStore.recordStormAlertSent(todayIso)
      }
    }

    val eventPayloads =
      NotificationContentBuilder.evaluateUpcomingEvents(
        kpForecast = kpForecast,
        moonPhases = moonPhases,
        settings = settings,
        todayIso = todayIso,
      )
    if (eventPayloads.isNotEmpty()) {
      val sentUpdates = HashMap<String, String>(eventPayloads.size)
      eventPayloads.forEach { payload ->
        WeatherNotificationManager.postEventNotification(context, payload)
        sentUpdates[payload.eventKey] = todayIso
      }
      settingsStore.recordSentEventAlerts(sentUpdates)
    }

    return Result.success()
  }
}

class DailyReportAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val appContext = context.applicationContext
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val settingsStore = SettingsStore(appContext)
        val settings = settingsStore.settingsFlow.first()
        if (
          settings.notificationSetupDone &&
            settings.dailyReportEnabled &&
            WeatherNotificationManager.hasNotificationPermission(appContext)
        ) {
          val todayIso = NotificationContentBuilder.todayIsoDate()
          val ensemble =
            runCatching {
              WeatherRepository().fetchEnsemble(settings.city, settings.selectedModels)
            }.getOrNull()

          if (ensemble != null) {
            NotificationContentBuilder.buildDailyWeatherReport(ensemble, settings, todayIso)?.let { report ->
              WeatherNotificationManager.postDailyReportNotification(appContext, report)
              settingsStore.recordDailyReportSent(todayIso)
            }
          }
          NotificationScheduler.scheduleDailyReportAlarm(
            appContext,
            settings.dailyReportHour,
            settings.dailyReportMinute,
          )
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}

class BootRescheduleReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    if (
      action != Intent.ACTION_BOOT_COMPLETED &&
        action != Intent.ACTION_MY_PACKAGE_REPLACED
    ) {
      return
    }
    val appContext = context.applicationContext
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val settings = SettingsStore(appContext).settingsFlow.first()
        NotificationScheduler.syncSchedules(appContext, settings, runImmediateCheck = false)
        com.example.widgets.WidgetSyncScheduler.schedulePeriodicSync(appContext, onlyIfPlaced = true)
      } finally {
        pendingResult.finish()
      }
    }
  }
}
