package com.example.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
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
import androidx.work.workDataOf
import com.example.data.model.CityLocation
import com.example.data.model.KpForecastResult
import com.example.data.model.TempUnit
import com.example.data.model.WeatherEnsemble
import com.example.data.repository.SettingsStore
import com.example.data.repository.WeatherRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

object WidgetPrefsKeys {
  val REVISION = intPreferencesKey("widget_revision")
}

object WidgetSyncScheduler {
  private const val PERIODIC_WORK_NAME = "weather_widgets_periodic_15m"
  private const val IMMEDIATE_WORK_NAME = "weather_widgets_manual_sync"
  internal const val KEY_MANUAL_REFRESH = "manual_refresh"

  private val RECEIVER_CLASSES =
    listOf(
      WeatherTempWidgetReceiver::class.java,
      MagneticStormWidgetReceiver::class.java,
      MoonPhaseWidgetReceiver::class.java,
      AllInOneWidgetReceiver::class.java,
      HourlyPrecipWidgetReceiver::class.java,
      AtmosphereWidgetReceiver::class.java,
    )

  fun hasAnyPlacedWidgets(context: Context): Boolean {
    val appCtx = context.applicationContext
    val awm = runCatching { AppWidgetManager.getInstance(appCtx) }.getOrNull() ?: return false
    return RECEIVER_CLASSES.any { cls ->
      val ids = runCatching { awm.getAppWidgetIds(ComponentName(appCtx, cls)) }.getOrNull()
      ids != null && ids.isNotEmpty()
    }
  }

  fun schedulePeriodicSync(context: Context, onlyIfPlaced: Boolean = false) {
    val appCtx = context.applicationContext
    if (onlyIfPlaced && !hasAnyPlacedWidgets(appCtx)) {
      cancelPeriodicSync(appCtx)
      return
    }
    val constraints =
      Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    val request =
      PeriodicWorkRequestBuilder<WidgetSyncWorker>(15, TimeUnit.MINUTES)
        .setConstraints(constraints)
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
        .build()

    WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
      PERIODIC_WORK_NAME,
      ExistingPeriodicWorkPolicy.KEEP,
      request,
    )
  }

  fun cancelPeriodicSync(context: Context) {
    runCatching {
      WorkManager.getInstance(context.applicationContext).cancelUniqueWork(PERIODIC_WORK_NAME)
    }
  }

  fun cancelPeriodicSyncIfNoWidgets(context: Context) {
    val appCtx = context.applicationContext
    if (!hasAnyPlacedWidgets(appCtx)) {
      cancelPeriodicSync(appCtx)
    }
  }

  fun enqueueImmediateSync(context: Context, forceRefresh: Boolean = false) {
    val request =
      OneTimeWorkRequestBuilder<WidgetSyncWorker>()
        .setInputData(workDataOf(KEY_MANUAL_REFRESH to forceRefresh))
        .build()

    WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
      IMMEDIATE_WORK_NAME,
      ExistingWorkPolicy.REPLACE,
      request,
    )
  }

  suspend fun pushAppWeatherToWidgets(
    context: Context,
    city: CityLocation,
    unit: TempUnit,
    ensemble: WeatherEnsemble?,
    kpForecast: KpForecastResult?,
  ) {
    val appCtx = context.applicationContext
    WidgetSnapshotStore.saveActiveCity(appCtx, city, unit)
    val existing = WidgetSnapshotStore.getSnapshot(appCtx, city)
    val snapshot =
      buildWidgetSnapshot(
        city = city,
        ensemble = ensemble,
        kpForecast = kpForecast,
        existing = existing,
      )
    WidgetSnapshotStore.saveSnapshot(appCtx, city, snapshot)
    WidgetSnapshotStore.setRefreshing(appCtx, false)
    if (hasAnyPlacedWidgets(appCtx)) {
      updateAllPlacedWidgets(appCtx)
    }
  }

  suspend fun updateAllPlacedWidgets(context: Context) {
    val appCtx = context.applicationContext
    val manager = GlanceAppWidgetManager(appCtx)
    val widgets: List<GlanceAppWidget> =
      listOf(
        WeatherTempGlanceWidget(),
        MagneticStormGlanceWidget(),
        MoonPhaseGlanceWidget(),
        AllInOneGlanceWidget(),
        HourlyPrecipGlanceWidget(),
        AtmosphereGlanceWidget(),
      )

    coroutineScope {
      for (widget in widgets) {
        val ids: List<GlanceId> =
          runCatching { manager.getGlanceIds(widget::class.java) }.getOrDefault(emptyList())
        if (ids.isEmpty()) continue
        for (glanceId in ids) {
          launch {
            updateAppWidgetState(appCtx, glanceId) { prefs ->
              prefs[WidgetPrefsKeys.REVISION] = (prefs[WidgetPrefsKeys.REVISION] ?: 0) + 1
            }
            runCatching { widget.update(appCtx, glanceId) }
          }
        }
      }
    }
  }

  suspend fun updateSingleWidget(context: Context, kind: WidgetKind, glanceId: GlanceId) {
    val appCtx = context.applicationContext
    val widget: GlanceAppWidget = widgetForKind(kind)
    updateAppWidgetState(appCtx, glanceId) { prefs ->
      prefs[WidgetPrefsKeys.REVISION] = (prefs[WidgetPrefsKeys.REVISION] ?: 0) + 1
    }
    runCatching { widget.update(appCtx, glanceId) }
  }

  fun widgetForKind(kind: WidgetKind): GlanceAppWidget =
    when (kind) {
      WidgetKind.TEMP_WEATHER -> WeatherTempGlanceWidget()
      WidgetKind.MAGNETIC_STORM -> MagneticStormGlanceWidget()
      WidgetKind.MOON_PHASE -> MoonPhaseGlanceWidget()
      WidgetKind.ALL_IN_ONE -> AllInOneGlanceWidget()
      WidgetKind.HOURLY_PRECIP -> HourlyPrecipGlanceWidget()
      WidgetKind.ATMOSPHERE -> AtmosphereGlanceWidget()
    }
}

class WidgetSyncWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val context = applicationContext
    val isManual = inputData.getBoolean(WidgetSyncScheduler.KEY_MANUAL_REFRESH, false)
    if (!isManual && !WidgetSyncScheduler.hasAnyPlacedWidgets(context)) {
      WidgetSyncScheduler.cancelPeriodicSync(context)
      return Result.success()
    }

    val settings = runCatching { SettingsStore(context).settingsFlow.first() }.getOrNull()
    val activeCity = settings?.city ?: WidgetSnapshotStore.getActiveCity(context)
    val activeUnit = settings?.unit ?: WidgetSnapshotStore.getUnit(context)
    val models = settings?.selectedModels ?: com.example.data.model.DEFAULT_MODELS
    WidgetSnapshotStore.saveActiveCity(context, activeCity, activeUnit)

    val repo = WeatherRepository()
    val citiesToRefresh = WidgetSnapshotStore.getAllConfiguredCities(context)

    val (kpResult, cityEnsembles) = coroutineScope {
      val kpDeferred = async { runCatching { repo.fetchKpForecast(forceRefresh = isManual) }.getOrNull() }
      val weatherDeferreds =
        citiesToRefresh.map { city ->
          async {
            city to runCatching { repo.fetchEnsemble(city, models, forceRefresh = isManual) }.getOrNull()
          }
        }
      kpDeferred.await() to weatherDeferreds.awaitAll()
    }

    var anyWeatherSuccess = false
    for ((city, ensemble) in cityEnsembles) {
      if (ensemble != null) anyWeatherSuccess = true
      val existing = WidgetSnapshotStore.getSnapshot(context, city)
      val merged =
        buildWidgetSnapshot(
          city = city,
          ensemble = ensemble,
          kpForecast = kpResult,
          existing = existing,
        )
      WidgetSnapshotStore.saveSnapshot(context, city, merged)
    }

    WidgetSnapshotStore.setRefreshing(context, false)
    if (WidgetSyncScheduler.hasAnyPlacedWidgets(context)) {
      WidgetSyncScheduler.updateAllPlacedWidgets(context)
    }
    return if (anyWeatherSuccess || kpResult != null || citiesToRefresh.isEmpty()) {
      Result.success()
    } else {
      Result.retry()
    }
  }
}
