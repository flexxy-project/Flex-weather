package com.example

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.MainTab
import com.example.data.model.ThemePreference
import com.example.data.model.isRainCode
import com.example.data.model.isStormCode
import com.example.notifications.WeatherNotificationManager
import com.example.ui.audio.LocalPlayUiSound
import com.example.ui.components.LiquidBottomBar
import com.example.ui.components.LocalAppBackdropState
import com.example.ui.components.LocalAppInForeground
import com.example.ui.components.WeatherFXBackground
import com.example.ui.components.WeatherForegroundFX
import com.example.ui.components.rememberAppBackdropState
import com.example.ui.haptic.LocalPlayUiHaptic
import com.example.ui.screens.CityPickerSheet
import com.example.ui.screens.DayDetailSheet
import com.example.ui.screens.EventDetailSheet
import com.example.ui.screens.EventsScreen
import com.example.ui.screens.MagneticStormSheet
import com.example.ui.screens.NotificationSetupSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TutorialDialog
import com.example.ui.screens.UpdateAvailableDialog
import com.example.ui.screens.WeatherScreen
import com.example.ui.theme.WeatherGlassTheme
import com.example.ui.viewmodel.WeatherUiState
import com.example.ui.viewmodel.WeatherViewModel
import com.example.widgets.EXTRA_WIDGET_DESTINATION
import com.example.widgets.WidgetGallerySheet
import com.example.widgets.buildWidgetSnapshot

class MainActivity : ComponentActivity() {
  private var latestDestinationState = mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    latestDestinationState.value = intent?.getStringExtra(EXTRA_WIDGET_DESTINATION)
    enableEdgeToEdge()
    setContent {
      WeatherAppRoot(widgetDestination = latestDestinationState.value) {
        latestDestinationState.value = null
      }
    }
  }

  override fun onNewIntent(intent: android.content.Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    latestDestinationState.value = intent.getStringExtra(EXTRA_WIDGET_DESTINATION)
  }
}

@Composable
fun WeatherAppRoot(
  viewModel: WeatherViewModel = viewModel(),
  widgetDestination: String? = null,
  onConsumeWidgetDestination: () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  LaunchedEffect(widgetDestination) {
    if (widgetDestination != null) {
      viewModel.handleWidgetDestination(widgetDestination)
      onConsumeWidgetDestination()
    }
  }
  val systemDark = isSystemInDarkTheme()

  val isNightScene =
    when {
      uiState.settings.theme == ThemePreference.DARK -> true
      uiState.settings.theme == ThemePreference.LIGHT -> false
      uiState.effectiveIsDay != null -> !uiState.effectiveIsDay!!
      else -> systemDark
    }

  val fxEnabled = uiState.settings.weatherFxEnabled
  val code = uiState.effectiveWeatherCode
  val skyDarkened = fxEnabled && (isStormCode(code) || isRainCode(code))
  // Guarantee theme polarity matches sky brightness so white text never sits on a bright sky
  val effectiveDarkTheme = isNightScene || skyDarkened

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      val useLightSystemBars = !effectiveDarkTheme
      controller.isAppearanceLightStatusBars = useLightSystemBars
      controller.isAppearanceLightNavigationBars = useLightSystemBars
    }
  }

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var appInForeground by remember { mutableStateOf(true) }
  var permissionRequestFromSettings by remember { mutableStateOf(false) }
  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      val fromSettings = permissionRequestFromSettings
      permissionRequestFromSettings = false
      viewModel.onNotificationPermissionResult(granted = granted, fromSettings = fromSettings)
    }

  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        when (event) {
          Lifecycle.Event.ON_START -> {
            appInForeground = true
            viewModel.setAppInForeground(true)
          }
          Lifecycle.Event.ON_STOP -> {
            appInForeground = false
            viewModel.setAppInForeground(false)
          }
          Lifecycle.Event.ON_RESUME -> viewModel.refreshSystemPermissionsState()
          else -> Unit
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(uiState.pendingNotificationPermissionRequest) {
    if (uiState.pendingNotificationPermissionRequest) {
      if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          !WeatherNotificationManager.hasNotificationPermission(context)
      ) {
        permissionRequestFromSettings = false
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      } else {
        viewModel.onNotificationPermissionResult(granted = true, fromSettings = false)
      }
    }
  }

  val backdropState = rememberAppBackdropState()
  val weatherListState = rememberLazyListState()
  val eventsListState = rememberLazyListState()
  val settingsListState = rememberLazyListState()

  // Ensure ON_START triggers a clean backdrop re-capture if GPU caches were evicted in background
  DisposableEffect(lifecycleOwner, backdropState) {
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_START && backdropState.enabled) {
          backdropState.resumeNonce++
          backdropState.screensVersion++
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Smoothly refresh bottom bar backdrop during the 240ms tab Crossfade, then stay 0-cost idle
  if (backdropState.enabled) {
    LaunchedEffect(uiState.activeTab) {
      val startNs = withFrameNanos { it }
      while (true) {
        val nowNs = withFrameNanos { it }
        backdropState.screensVersion++
        if (nowNs - startNs >= 320_000_000L) break
      }
    }
    LaunchedEffect(
      uiState.weatherState,
      uiState.events,
      uiState.settings,
      uiState.hasModalOpen,
      uiState.isRefreshing,
      uiState.shakenCardIds,
    ) {
      backdropState.screensVersion++
    }
  }

  WeatherGlassTheme(
    darkTheme = effectiveDarkTheme,
    isFrost = uiState.isFrostActive,
  ) {
    CompositionLocalProvider(
      LocalAppInForeground provides appInForeground,
      LocalAppBackdropState provides backdropState,
      LocalPlayUiSound provides { sound -> viewModel.playSound(sound) },
      LocalPlayUiHaptic provides { haptic -> viewModel.playHaptic(haptic) },
    ) {
      // System back from secondary tabs returns cleanly to Weather tab
      BackHandler(enabled = uiState.activeTab != MainTab.WEATHER && !uiState.hasModalOpen) {
        viewModel.selectTab(MainTab.WEATHER)
      }

      Box(modifier = Modifier.fillMaxSize()) {
        WeatherFXBackground(
            weatherCode = code,
            isNight = isNightScene,
            cloudCover = uiState.effectiveCloudCover,
            windKmh = uiState.effectiveWindKmh,
            weatherFxEnabled = fxEnabled,
            isFrostActive = uiState.isFrostActive,
          )

          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .drawWithContent {
                  @Suppress("UNUSED_VARIABLE")
                  val screensVer = backdropState.screensVersion
                  val screensLayer = backdropState.screensLayer
                  if (backdropState.enabled && screensLayer != null && size.width >= 1f && size.height >= 1f) {
                    screensLayer.record {
                      this@drawWithContent.drawContent()
                    }
                    if (!backdropState.screensReady) {
                      backdropState.screensReady = true
                    }
                    drawLayer(screensLayer)
                  } else {
                    drawContent()
                  }
                },
          ) {
            Crossfade(
              targetState = uiState.activeTab,
              animationSpec = tween(durationMillis = 240),
              label = "tab_crossfade",
            ) { tab ->
              when (tab) {
                MainTab.WEATHER ->
                  WeatherScreen(
                    uiState = uiState,
                    onRefresh = { viewModel.loadWeather(showSpinner = false, userInitiated = true) },
                    onOpenCityPicker = { viewModel.openCityPicker(forced = false) },
                    onSelectFavorite = { viewModel.selectCity(it) },
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    onOpenDayDetail = { viewModel.openDayDetail(it) },
                    onShedSnow = { viewModel.shedSnowOnCard(it) },
                    onOpenMagneticStorms = { viewModel.openMagneticStorms() },
                    onWeatherInteract = { viewModel.playWeatherTextureFeedback() },
                    listState = weatherListState,
                    isNightScene = isNightScene,
                  )

                MainTab.EVENTS ->
                  EventsScreen(
                    uiState = uiState,
                    onEventClick = { viewModel.openEventDetail(it) },
                    onShedSnow = { viewModel.shedSnowOnCard(it) },
                    listState = eventsListState,
                  )

                MainTab.SETTINGS ->
                  SettingsScreen(
                    uiState = uiState,
                    onOpenCityPicker = { viewModel.openCityPicker(forced = false) },
                    onSelectTheme = { viewModel.setTheme(it) },
                    onSelectUnit = { viewModel.setUnit(it) },
                    onSelectSnowMode = { viewModel.setSnowMode(it) },
                    onToggleWeatherFx = { viewModel.setWeatherFx(it) },
                    onToggleSounds = { viewModel.setSoundsEnabled(it) },
                    onToggleHaptics = { viewModel.setHapticsEnabled(it) },
                    onRequestNotificationPermission = {
                      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionRequestFromSettings = true
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                      } else {
                        viewModel.onNotificationPermissionResult(granted = true, fromSettings = true)
                      }
                    },
                    onUpdateFrostAlert = { enabled, threshold ->
                      viewModel.updateFrostAlert(enabled, threshold)
                    },
                    onUpdateStormAlert = { enabled, kp ->
                      viewModel.updateStormAlert(enabled, kp)
                    },
                    onUpdateMoonPhaseAlert = { enabled ->
                      viewModel.updateMoonPhaseAlertEnabled(enabled)
                    },
                    onUpdateEclipseAlert = { enabled ->
                      viewModel.updateEclipseAlertEnabled(enabled)
                    },
                    onUpdateMeteorAlert = { enabled ->
                      viewModel.updateMeteorAlertEnabled(enabled)
                    },
                    onUpdateEventLeadDays = { days ->
                      viewModel.updateEventLeadDays(days)
                    },
                    onUpdateDailyCountdown = { enabled ->
                      viewModel.updateDailyCountdownEnabled(enabled)
                    },
                    onUpdateDailyReport = { enabled, hour, minute ->
                      viewModel.updateDailyReport(enabled, hour, minute)
                    },
                    onOpenBatterySettings = { viewModel.openBatteryOptimizationSettings() },
                    onOpenWidgetGallery = { viewModel.openWidgetGallery() },
                    onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
                    onToggleModel = { id, enabled -> viewModel.toggleModel(id, enabled) },
                    onShowTutorial = { viewModel.startTutorial() },
                    onShedSnow = { viewModel.shedSnowOnCard(it) },
                    listState = settingsListState,
                  )
              }
            }
          }

          // Foreground particle layer: 3-layer snow + falling rain + random UI splash shatters
          WeatherForegroundFX(
            isSnowActive = uiState.isSnowActive,
            isRainActive = fxEnabled && !uiState.hasModalOpen && isRainCode(code),
            isStormActive = fxEnabled && !uiState.hasModalOpen && isStormCode(code),
            windKmh = uiState.effectiveWindKmh,
            modifier = Modifier.fillMaxSize(),
          )

          val activeListState =
            when (uiState.activeTab) {
              MainTab.WEATHER -> weatherListState
              MainTab.EVENTS -> eventsListState
              MainTab.SETTINGS -> settingsListState
            }
          LiquidBottomBar(
            activeTab = uiState.activeTab,
            onSelectTab = { viewModel.selectTab(it) },
            isSnowActive = uiState.isSnowActive,
            shakenCardIds = uiState.shakenCardIds,
            snowGeneration = uiState.snowGeneration,
            onShedSnow = { viewModel.shedSnowOnCard(it) },
            modifier = Modifier.align(Alignment.BottomCenter),
            activeListState = activeListState,
          )

        val dayIdx = uiState.selectedDayIndex
        val ensemble = (uiState.weatherState as? WeatherUiState.Success)?.ensemble
        if (dayIdx != null && ensemble != null) {
          val day = ensemble.days.getOrNull(dayIdx)
          if (day != null) {
            DayDetailSheet(
              cityName = uiState.settings.city.name,
              dayIndex = dayIdx,
              day = day,
              dayHours = ensemble.hours.filter { it.isoTime.startsWith(day.isoDate) },
              unit = uiState.settings.unit,
              onDismiss = { viewModel.closeDayDetail() },
            )
          }
        }

        uiState.selectedEvent?.let { event ->
          EventDetailSheet(
            event = event,
            onDismiss = { viewModel.closeEventDetail() },
          )
        }

        if (uiState.showMagneticStormSheet) {
          MagneticStormSheet(
            kpState = uiState.kpState,
            isRefreshing = uiState.isKpRefreshing,
            onRefresh = { viewModel.loadKpForecast(userInitiated = true) },
            onDismiss = { viewModel.closeMagneticStorms() },
          )
        }

        if (uiState.showCityPicker) {
          CityPickerSheet(
            query = uiState.citySearchQuery,
            results = uiState.citySearchResults,
            isSearching = uiState.isSearchingCities,
            errorText = uiState.citySearchError,
            forced = uiState.cityPickerForced,
            onQueryChange = { viewModel.updateCityQuery(it) },
            onSelectCity = { viewModel.selectCity(it) },
            onDismiss = { viewModel.closeCityPicker() },
          )
        }

        if (uiState.showNotificationSetupSheet) {
          NotificationSetupSheet(
            cityName = uiState.settings.city.name,
            unit = uiState.settings.unit,
            isBatteryUnrestricted = uiState.isBatteryUnrestricted,
            onOpenBatterySettings = { viewModel.openBatteryOptimizationSettings() },
            onSave = {
              frostOn,
              frostC,
              stormOn,
              stormKp,
              moonOn,
              eclipseOn,
              meteorOn,
              leadDays,
              countdownOn,
              dailyOn,
              hour,
              minute,
              ->
              viewModel.completeNotificationSetup(
                frostEnabled = frostOn,
                frostThresholdC = frostC,
                stormEnabled = stormOn,
                stormThresholdKp = stormKp,
                moonPhaseEnabled = moonOn,
                eclipseEnabled = eclipseOn,
                meteorEnabled = meteorOn,
                eventLeadDays = leadDays,
                dailyCountdownEnabled = countdownOn,
                dailyEnabled = dailyOn,
                dailyHour = hour,
                dailyMinute = minute,
              )
            },
            onSkip = { viewModel.skipNotificationSetup() },
          )
        }

        uiState.tutorialStep?.let { step ->
          TutorialDialog(
            step = step,
            onNext = { viewModel.nextTutorialStep() },
          )
        }

        if (uiState.showWidgetGallery) {
          val kpForecast = (uiState.kpState as? com.example.ui.viewmodel.KpUiState.Success)?.forecast
          val gallerySnapshot =
            remember(uiState.settings.city, ensemble, kpForecast) {
              buildWidgetSnapshot(
                city = uiState.settings.city,
                ensemble = ensemble,
                kpForecast = kpForecast,
              )
            }
          WidgetGallerySheet(
            snapshot = gallerySnapshot,
            unit = uiState.settings.unit,
            onDismiss = { viewModel.closeWidgetGallery() },
          )
        }

        uiState.availableUpdate?.let { release ->
          UpdateAvailableDialog(
            release = release,
            currentVersion = com.example.update.AppUpdateChecker.currentVersionName(),
            onDownload = { viewModel.downloadUpdate() },
            onDismiss = { viewModel.dismissUpdatePrompt() },
          )
        }
      }
    }
  }
}
