package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CityLocation
import com.example.data.model.KpForecastResult
import com.example.data.model.MainTab
import com.example.data.model.MoonPhaseEvent
import com.example.data.model.SnowMode
import com.example.data.model.TempUnit
import com.example.data.model.ThemePreference
import com.example.data.model.UserSettings
import com.example.data.model.WeatherEnsemble
import com.example.data.model.WeatherEventItem
import com.example.data.model.isRainCode
import com.example.data.model.isSnowCode
import com.example.data.model.isStormCode
import com.example.data.repository.SettingsStore
import com.example.data.repository.WeatherDiskCache
import com.example.data.repository.WeatherRepository
import com.example.notifications.NotificationScheduler
import com.example.notifications.WeatherNotificationManager
import com.example.widgets.DEST_EVENTS
import com.example.widgets.DEST_STORMS
import com.example.widgets.DEST_WEATHER
import com.example.widgets.WidgetSnapshotStore
import com.example.widgets.WidgetSyncScheduler
import com.example.ui.audio.GlassSoundPlayer
import com.example.ui.audio.UiSound
import com.example.ui.haptic.GlassHapticPlayer
import com.example.ui.haptic.UiHaptic
import com.example.update.AppReleaseInfo
import com.example.update.AppUpdateChecker
import com.example.update.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

sealed interface WeatherUiState {
  data object Loading : WeatherUiState
  data class Success(val ensemble: WeatherEnsemble) : WeatherUiState
  data class Error(val message: String) : WeatherUiState
}

sealed interface KpUiState {
  data object Loading : KpUiState
  data class Success(val forecast: KpForecastResult) : KpUiState
  data class Error(val message: String) : KpUiState
}

data class AppUiState(
  val settings: UserSettings = UserSettings(),
  val weatherState: WeatherUiState = WeatherUiState.Loading,
  val kpState: KpUiState = KpUiState.Loading,
  val isKpRefreshing: Boolean = false,
  val isRefreshing: Boolean = false,
  val activeTab: MainTab = MainTab.WEATHER,
  val events: List<WeatherEventItem> = emptyList(),
  val shakenCardIds: Set<String> = emptySet(),
  val snowGeneration: Long = 1L,
  val selectedDayIndex: Int? = null,
  val selectedEvent: WeatherEventItem? = null,
  val showMagneticStormSheet: Boolean = false,
  val showCityPicker: Boolean = false,
  val cityPickerForced: Boolean = false,
  val citySearchQuery: String = "",
  val citySearchResults: List<CityLocation> = emptyList(),
  val isSearchingCities: Boolean = false,
  val citySearchError: String? = null,
  val tutorialStep: Int? = null,
  val showNotificationSetupSheet: Boolean = false,
  val pendingNotificationPermissionRequest: Boolean = false,
  val hasNotificationPermission: Boolean = true,
  val isBatteryUnrestricted: Boolean = false,
  val showWidgetGallery: Boolean = false,
  val availableUpdate: AppReleaseInfo? = null,
  val isCheckingUpdate: Boolean = false,
  val updateStatusMessage: String? = null,
) {
  val effectiveWeatherCode: Int?
    get() {
      val s = (weatherState as? WeatherUiState.Success)?.ensemble
      return s?.hours?.getOrNull(s.currentHourIndex)?.weatherCode
    }

  val effectiveTempC: Double?
    get() {
      val s = (weatherState as? WeatherUiState.Success)?.ensemble
      return s?.hours?.getOrNull(s.currentHourIndex)?.tempC
    }

  val effectiveCloudCover: Double?
    get() {
      val s = (weatherState as? WeatherUiState.Success)?.ensemble
      return s?.hours?.getOrNull(s.currentHourIndex)?.cloudCover
    }

  val effectiveWindKmh: Double?
    get() {
      val s = (weatherState as? WeatherUiState.Success)?.ensemble
      return s?.hours?.getOrNull(s.currentHourIndex)?.windSpeedKmh
    }

  val effectiveIsDay: Boolean?
    get() {
      val s = (weatherState as? WeatherUiState.Success)?.ensemble
      val isDayInt = s?.hours?.getOrNull(s.currentHourIndex)?.isDay
      return isDayInt?.let { it == 1 }
    }

  val isFrostActive: Boolean
    get() {
      if (!settings.weatherFxEnabled) return false
      return (effectiveTempC ?: 99.0) <= -5.0
    }

  val hasModalOpen: Boolean
    get() =
      selectedDayIndex != null ||
        selectedEvent != null ||
        showMagneticStormSheet ||
        showCityPicker ||
        tutorialStep != null ||
        showNotificationSetupSheet ||
        showWidgetGallery ||
        availableUpdate != null

  val isSnowActive: Boolean
    get() {
      if (hasModalOpen) return false
      return when (settings.snowMode) {
        SnowMode.OFF -> false
        SnowMode.ALWAYS -> true
        SnowMode.WEATHER -> isSnowCode(effectiveWeatherCode)
      }
    }
}

class WeatherViewModel(application: Application) : AndroidViewModel(application) {

  private val settingsStore = SettingsStore(application)
  private val repository = WeatherRepository()
  private val soundPlayer = GlassSoundPlayer(application)
  private val hapticPlayer = GlassHapticPlayer(application)

  private val initialSettingsSnapshot = settingsStore.readCachedSync()
  private val initialCachedEnsemble =
    if (initialSettingsSnapshot.citySet) {
      WeatherDiskCache.loadEnsemble(application, initialSettingsSnapshot.city)
    } else {
      null
    }
  private val initialCachedKp = WeatherDiskCache.loadKpForecast(application)
  private val initialCachedMoonPhases: List<MoonPhaseEvent> =
    run {
      val year = Calendar.getInstance().get(Calendar.YEAR)
      WeatherDiskCache.loadMoonPhases(application, year).orEmpty() +
        WeatherDiskCache.loadMoonPhases(application, year + 1).orEmpty()
    }

  private val weatherStateFlow =
    MutableStateFlow<WeatherUiState>(
      if (initialCachedEnsemble != null) WeatherUiState.Success(initialCachedEnsemble)
      else WeatherUiState.Loading
    )
  private val kpStateFlow =
    MutableStateFlow<KpUiState>(
      if (initialCachedKp != null) KpUiState.Success(initialCachedKp)
      else KpUiState.Loading
    )
  private val moonPhasesFlow = MutableStateFlow(initialCachedMoonPhases)
  private val ephemeralFlow =
    MutableStateFlow(
      EphemeralState(
        showCityPicker = !initialSettingsSnapshot.citySet,
        cityPickerForced = !initialSettingsSnapshot.citySet,
      )
    )

  private var loadJob: Job? = null
  private var kpLoadJob: Job? = null
  private var searchJob: Job? = null
  private var updateCheckJob: Job? = null
  @Volatile private var appInForeground: Boolean = true
  @Volatile private var lastWeatherSuccessMillis: Long = initialCachedEnsemble?.updatedAtMillis ?: 0L
  @Volatile private var lastKpSuccessMillis: Long = initialCachedKp?.updatedAtMillis ?: 0L
  @Volatile private var lastUpdateCheckAttemptMillis: Long = 0L
  @Volatile private var lastUpdateCheckSucceeded: Boolean = false

  private data class EphemeralState(
    val isRefreshing: Boolean = false,
    val isKpRefreshing: Boolean = false,
    val activeTab: MainTab = MainTab.WEATHER,
    val shakenCardIds: Set<String> = emptySet(),
    val snowGeneration: Long = 1L,
    val selectedDayIndex: Int? = null,
    val selectedEvent: WeatherEventItem? = null,
    val showMagneticStormSheet: Boolean = false,
    val showCityPicker: Boolean = false,
    val cityPickerForced: Boolean = false,
    val citySearchQuery: String = "",
    val citySearchResults: List<CityLocation> = emptyList(),
    val isSearchingCities: Boolean = false,
    val citySearchError: String? = null,
    val tutorialStep: Int? = null,
    val showNotificationSetupSheet: Boolean = false,
    val pendingNotificationPermissionRequest: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isBatteryUnrestricted: Boolean = false,
    val showWidgetGallery: Boolean = false,
    val availableUpdate: AppReleaseInfo? = null,
    val isCheckingUpdate: Boolean = false,
    val updateStatusMessage: String? = null,
  )

  private val eventsFlow: StateFlow<List<WeatherEventItem>> =
    combine(
      settingsStore.settingsFlow.map { it.unit }.distinctUntilChanged(),
      weatherStateFlow,
      kpStateFlow,
      moonPhasesFlow,
    ) { unit, weatherState, kpState, moonPhases ->
      val ensemble = (weatherState as? WeatherUiState.Success)?.ensemble
      val kp = (kpState as? KpUiState.Success)?.forecast
      repository.buildEvents(ensemble, kp, unit, moonPhases)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptyList(),
    )

  val uiState: StateFlow<AppUiState> =
    combine(
      settingsStore.settingsFlow,
      weatherStateFlow,
      kpStateFlow,
      eventsFlow,
      ephemeralFlow,
    ) { settings, weatherState, kpState, events, eph ->
      AppUiState(
        settings = settings,
        weatherState = weatherState,
        kpState = kpState,
        isKpRefreshing = eph.isKpRefreshing,
        isRefreshing = eph.isRefreshing,
        activeTab = eph.activeTab,
        events = events,
        shakenCardIds = eph.shakenCardIds,
        snowGeneration = eph.snowGeneration,
        selectedDayIndex = eph.selectedDayIndex,
        selectedEvent = eph.selectedEvent,
        showMagneticStormSheet = eph.showMagneticStormSheet,
        showCityPicker = eph.showCityPicker,
        cityPickerForced = eph.cityPickerForced,
        citySearchQuery = eph.citySearchQuery,
        citySearchResults = eph.citySearchResults,
        isSearchingCities = eph.isSearchingCities,
        citySearchError = eph.citySearchError,
        tutorialStep = eph.tutorialStep,
        showNotificationSetupSheet = eph.showNotificationSetupSheet,
        pendingNotificationPermissionRequest = eph.pendingNotificationPermissionRequest,
        hasNotificationPermission = eph.hasNotificationPermission,
        isBatteryUnrestricted = eph.isBatteryUnrestricted,
        showWidgetGallery = eph.showWidgetGallery,
        availableUpdate = eph.availableUpdate,
        isCheckingUpdate = eph.isCheckingUpdate,
        updateStatusMessage = eph.updateStatusMessage,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue =
        AppUiState(
          settings = initialSettingsSnapshot,
          weatherState = weatherStateFlow.value,
          kpState = kpStateFlow.value,
          events =
            repository.buildEvents(
              initialCachedEnsemble,
              initialCachedKp,
              initialSettingsSnapshot.unit,
              initialCachedMoonPhases,
            ),
          showCityPicker = !initialSettingsSnapshot.citySet,
          cityPickerForced = !initialSettingsSnapshot.citySet,
        ),
    )

  init {
    refreshSystemPermissionsState()
    runCatching { WidgetSyncScheduler.schedulePeriodicSync(getApplication(), onlyIfPlaced = true) }
    viewModelScope.launch {
      val initial = settingsStore.settingsFlow.first()
      if (!initial.citySet) {
        ephemeralFlow.update { it.copy(showCityPicker = true, cityPickerForced = true) }
      } else {
        ephemeralFlow.update { it.copy(showCityPicker = false, cityPickerForced = false) }
        if (initial.notificationSetupDone) {
          NotificationScheduler.syncSchedules(getApplication(), initial, runImmediateCheck = false)
        }
      }
    }

    loadWeather(showSpinner = initialCachedEnsemble == null)
    loadKpForecast()
    loadMoonPhases()

    if (AppUpdateChecker.shouldRunAutoCheck(getApplication())) {
      viewModelScope.launch {
        delay(800L)
        checkForUpdates(manual = false)
      }
    }

    // Periodic 15-minute refresh while app is in foreground
    viewModelScope.launch {
      while (isActive) {
        delay(15 * 60 * 1000L)
        if (appInForeground) {
          loadWeather(showSpinner = false)
          loadKpForecast(userInitiated = false)
        }
      }
    }
  }

  fun setAppInForeground(inForeground: Boolean) {
    val returningToForeground = inForeground && !appInForeground
    appInForeground = inForeground
    if (returningToForeground) {
      val now = System.currentTimeMillis()
      val staleThresholdMs = 12 * 60 * 1000L
      if (lastWeatherSuccessMillis > 0L && now - lastWeatherSuccessMillis >= staleThresholdMs) {
        loadWeather(showSpinner = false)
      }
      if (lastKpSuccessMillis > 0L && now - lastKpSuccessMillis >= staleThresholdMs) {
        loadKpForecast(userInitiated = false)
      }
      if (moonPhasesFlow.value.isEmpty()) {
        loadMoonPhases()
      }
      val autoUpdateIntervalMs = 2 * 60 * 1000L
      if (
        AppUpdateChecker.shouldRunAutoCheck(getApplication()) &&
        ephemeralFlow.value.availableUpdate == null &&
        (!lastUpdateCheckSucceeded || now - lastUpdateCheckAttemptMillis >= autoUpdateIntervalMs)
      ) {
        checkForUpdates(manual = false)
      }
    }
  }

  fun loadMoonPhases(forceRefresh: Boolean = false) {
    viewModelScope.launch {
      val phases =
        runCatching {
          repository.fetchUpcomingMoonPhasesCached(getApplication(), forceRefresh = forceRefresh)
        }.getOrNull()
      if (!phases.isNullOrEmpty()) {
        moonPhasesFlow.value = phases
      }
    }
  }

  fun playSound(effect: UiSound) {
    soundPlayer.play(effect, enabled = uiState.value.settings.soundsEnabled)
  }

  fun playHaptic(effect: UiHaptic) {
    hapticPlayer.play(effect, enabled = uiState.value.settings.hapticsEnabled)
  }

  fun playWeatherTextureFeedback() {
    val state = uiState.value
    val code = state.effectiveWeatherCode
    val haptic =
      when {
        isStormCode(code) -> UiHaptic.WEATHER_STORM
        isRainCode(code) -> UiHaptic.WEATHER_RAIN
        state.isFrostActive || isSnowCode(code) -> UiHaptic.WEATHER_FROST
        else -> UiHaptic.WEATHER_CLEAR
      }
    val sound =
      when {
        state.isSnowActive || state.isFrostActive -> UiSound.SNOW_SHED
        else -> UiSound.TAP
      }
    playHaptic(haptic)
    playSound(sound)
  }

  override fun onCleared() {
    soundPlayer.release()
    hapticPlayer.release()
    super.onCleared()
  }

  fun loadWeather(showSpinner: Boolean = true, userInitiated: Boolean = false) {
    if (userInitiated) {
      playHaptic(UiHaptic.REFRESH)
      playSound(UiSound.REFRESH)
    }
    loadJob?.cancel()
    loadJob =
      viewModelScope.launch {
        val currentSettings = settingsStore.settingsFlow.first()
        if (showSpinner || weatherStateFlow.value !is WeatherUiState.Success) {
          weatherStateFlow.value = WeatherUiState.Loading
        }
        ephemeralFlow.update {
          it.copy(
            isRefreshing = !showSpinner,
            shakenCardIds = emptySet(),
            snowGeneration = it.snowGeneration + 1L,
          )
        }
        runCatching {
          repository.fetchEnsemble(
            city = currentSettings.city,
            selectedModelIds = currentSettings.selectedModels,
            forceRefresh = userInitiated,
          )
        }.onSuccess { ensemble ->
          lastWeatherSuccessMillis = ensemble.updatedAtMillis
          weatherStateFlow.value = WeatherUiState.Success(ensemble)
          ephemeralFlow.update { it.copy(isRefreshing = false) }
          val kpForecast = (kpStateFlow.value as? KpUiState.Success)?.forecast
          withContext(Dispatchers.IO) {
            runCatching {
              WeatherDiskCache.saveEnsemble(getApplication(), currentSettings.city, ensemble)
            }
            runCatching {
              WidgetSyncScheduler.pushAppWeatherToWidgets(
                context = getApplication(),
                city = currentSettings.city,
                unit = currentSettings.unit,
                ensemble = ensemble,
                kpForecast = kpForecast,
              )
            }
          }
          if (userInitiated) {
            loadMoonPhases(forceRefresh = true)
          }
          if (
            !lastUpdateCheckSucceeded &&
            AppUpdateChecker.shouldRunAutoCheck(getApplication()) &&
            ephemeralFlow.value.availableUpdate == null &&
            System.currentTimeMillis() - lastUpdateCheckAttemptMillis >= 8_000L
          ) {
            checkForUpdates(manual = false)
          }
        }.onFailure { err ->
          ephemeralFlow.update { it.copy(isRefreshing = false) }
          if (weatherStateFlow.value !is WeatherUiState.Success) {
            weatherStateFlow.value =
              WeatherUiState.Error(err.message ?: "Ошибка загрузки данных")
          }
        }
      }
  }

  fun loadKpForecast(userInitiated: Boolean = false) {
    if (userInitiated) {
      playHaptic(UiHaptic.REFRESH)
      playSound(UiSound.REFRESH)
    }
    kpLoadJob?.cancel()
    kpLoadJob =
      viewModelScope.launch {
        val hasData = kpStateFlow.value is KpUiState.Success
        if (!hasData) {
          kpStateFlow.value = KpUiState.Loading
        }
        ephemeralFlow.update { it.copy(isKpRefreshing = hasData || userInitiated) }
        runCatching {
          repository.fetchKpForecastOrThrow(forceRefresh = userInitiated)
        }.onSuccess { result ->
          lastKpSuccessMillis = result.updatedAtMillis
          kpStateFlow.value = KpUiState.Success(result)
          ephemeralFlow.update { it.copy(isKpRefreshing = false) }
          val currentSettings = settingsStore.settingsFlow.first()
          val ensemble = (weatherStateFlow.value as? WeatherUiState.Success)?.ensemble
          withContext(Dispatchers.IO) {
            runCatching { WeatherDiskCache.saveKpForecast(getApplication(), result) }
            runCatching {
              WidgetSyncScheduler.pushAppWeatherToWidgets(
                context = getApplication(),
                city = currentSettings.city,
                unit = currentSettings.unit,
                ensemble = ensemble,
                kpForecast = result,
              )
            }
          }
        }.onFailure { err ->
          ephemeralFlow.update { it.copy(isKpRefreshing = false) }
          if (kpStateFlow.value !is KpUiState.Success) {
            kpStateFlow.value =
              KpUiState.Error(err.message ?: "Не удалось загрузить данные NOAA")
          }
        }
      }
  }

  fun openMagneticStorms() {
    playHaptic(UiHaptic.SHEET_OPEN)
    playSound(UiSound.SHEET_OPEN)
    ephemeralFlow.update { it.copy(showMagneticStormSheet = true) }
    if (kpStateFlow.value !is KpUiState.Success) {
      loadKpForecast(userInitiated = false)
    }
  }

  fun closeMagneticStorms() {
    if (ephemeralFlow.value.showMagneticStormSheet) {
      playHaptic(UiHaptic.SHEET_CLOSE)
      playSound(UiSound.SHEET_CLOSE)
    }
    ephemeralFlow.update { it.copy(showMagneticStormSheet = false) }
  }

  fun selectTab(tab: MainTab) {
    if (tab != ephemeralFlow.value.activeTab) {
      playHaptic(UiHaptic.TAB_SWITCH)
      playSound(UiSound.TAB_SWITCH)
    }
    ephemeralFlow.update {
      it.copy(
        activeTab = tab,
        shakenCardIds = emptySet(),
        snowGeneration = it.snowGeneration + 1L,
      )
    }
  }

  fun shedSnowOnCard(cardId: String) {
    val alreadyShaken = cardId in ephemeralFlow.value.shakenCardIds
    if (!alreadyShaken && uiState.value.isSnowActive) {
      soundPlayer.scheduleSnowShed(enabled = uiState.value.settings.soundsEnabled)
      hapticPlayer.scheduleSnowShed(enabled = uiState.value.settings.hapticsEnabled)
    }
    ephemeralFlow.update {
      if (cardId in it.shakenCardIds) it
      else it.copy(shakenCardIds = it.shakenCardIds + cardId)
    }
  }

  fun toggleFavorite(city: CityLocation) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      val current = settingsStore.settingsFlow.first().favorites
      val exists = current.any { it.name == city.name }
      val updated = if (exists) current.filterNot { it.name == city.name } else current + city
      settingsStore.updateFavorites(updated)
    }
  }

  fun selectCity(city: CityLocation) {
    playHaptic(UiHaptic.REFRESH)
    playSound(UiSound.REFRESH)
    viewModelScope.launch {
      val prev = settingsStore.settingsFlow.first()
      val isFirstCityPick = !prev.citySet
      settingsStore.updateCity(city, markSet = true)
      runCatching { WidgetSnapshotStore.saveActiveCity(getApplication(), city, prev.unit) }
      val cachedCityEnsemble = runCatching { WeatherDiskCache.loadEnsemble(getApplication(), city) }.getOrNull()
      if (cachedCityEnsemble != null) {
        weatherStateFlow.value = WeatherUiState.Success(cachedCityEnsemble)
      }
      val shouldPromptNotifications = isFirstCityPick && !prev.notificationSetupDone
      ephemeralFlow.update {
        it.copy(
          showCityPicker = false,
          cityPickerForced = false,
          citySearchQuery = "",
          citySearchResults = emptyList(),
          citySearchError = null,
          shakenCardIds = emptySet(),
          snowGeneration = it.snowGeneration + 1L,
          pendingNotificationPermissionRequest = shouldPromptNotifications,
        )
      }
      loadWeather(showSpinner = cachedCityEnsemble == null)
      val updated = settingsStore.settingsFlow.first()
      if (updated.notificationSetupDone) {
        NotificationScheduler.syncSchedules(getApplication(), updated, runImmediateCheck = true)
      }
    }
  }

  fun onNotificationPermissionResult(granted: Boolean, fromSettings: Boolean = false) {
    ephemeralFlow.update {
      it.copy(
        pendingNotificationPermissionRequest = false,
        hasNotificationPermission = granted,
      )
    }
    viewModelScope.launch {
      val current = settingsStore.settingsFlow.first()
      if (granted) {
        if (!current.notificationSetupDone) {
          ephemeralFlow.update { it.copy(showNotificationSetupSheet = true) }
        } else {
          NotificationScheduler.syncSchedules(getApplication(), current, runImmediateCheck = true)
        }
      } else {
        if (!current.notificationSetupDone) {
          settingsStore.markNotificationSetupDone()
        }
        if (fromSettings) {
          WeatherNotificationManager.openAppNotificationSettings(getApplication())
        }
      }
    }
  }

  fun completeNotificationSetup(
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
  ) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      settingsStore.saveNotificationSetup(
        frostEnabled = frostEnabled,
        frostThresholdC = frostThresholdC,
        stormEnabled = stormEnabled,
        stormThresholdKp = stormThresholdKp,
        moonPhaseEnabled = moonPhaseEnabled,
        eclipseEnabled = eclipseEnabled,
        meteorEnabled = meteorEnabled,
        eventLeadDays = eventLeadDays,
        dailyCountdownEnabled = dailyCountdownEnabled,
        dailyEnabled = dailyEnabled,
        dailyHour = dailyHour,
        dailyMinute = dailyMinute,
      )
      ephemeralFlow.update { it.copy(showNotificationSetupSheet = false) }
      val updated = settingsStore.settingsFlow.first()
      NotificationScheduler.syncSchedules(getApplication(), updated, runImmediateCheck = true)
    }
  }

  fun skipNotificationSetup() {
    playHaptic(UiHaptic.SHEET_CLOSE)
    playSound(UiSound.SHEET_CLOSE)
    viewModelScope.launch {
      settingsStore.saveNotificationSetup(
        frostEnabled = false,
        frostThresholdC = -5,
        stormEnabled = false,
        stormThresholdKp = 5,
        moonPhaseEnabled = false,
        eclipseEnabled = false,
        meteorEnabled = false,
        eventLeadDays = 3,
        dailyCountdownEnabled = false,
        dailyEnabled = false,
        dailyHour = 8,
        dailyMinute = 0,
      )
      ephemeralFlow.update { it.copy(showNotificationSetupSheet = false) }
      NotificationScheduler.cancelAll(getApplication())
    }
  }

  fun updateFrostAlert(enabled: Boolean, thresholdC: Int) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      settingsStore.updateFrostAlert(enabled, thresholdC)
      val updated = settingsStore.settingsFlow.first()
      NotificationScheduler.syncSchedules(getApplication(), updated, runImmediateCheck = enabled)
    }
  }

  fun updateStormAlert(enabled: Boolean, thresholdKp: Int) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      settingsStore.updateStormAlert(enabled, thresholdKp)
      val updated = settingsStore.settingsFlow.first()
      NotificationScheduler.syncSchedules(getApplication(), updated, runImmediateCheck = enabled)
    }
  }

  fun updateMoonPhaseAlertEnabled(enabled: Boolean) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      settingsStore.updateMoonPhaseAlertEnabled(enabled)
      val updated = settingsStore.settingsFlow.first()
      NotificationScheduler.syncSchedules(getApplication(), updated, runImmediateCheck = enabled)
    }
  }

  fun updateEclipseAlertEnabled(enabled: Boolean) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      settingsStore.updateEclipseAlertEnabled(enabled)
      val updated = settingsStore.settingsFlow.first()
      NotificationScheduler.syncSchedules(getApplication(), updated, runImmediateCheck = enabled)
    }
  }

  fun updateMeteorAlertEnabled(enabled: Boolean) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      settingsStore.updateMeteorAlertEnabled(enabled)
      val updated = settingsStore.settingsFlow.first()
      NotificationScheduler.syncSchedules(getApplication(), updated, runImmediateCheck = enabled)
    }
  }

  fun updateEventLeadDays(days: Int) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      settingsStore.updateEventLeadDays(days)
      val updated = settingsStore.settingsFlow.first()
      NotificationScheduler.syncSchedules(getApplication(), updated, runImmediateCheck = true)
    }
  }

  fun updateDailyCountdownEnabled(enabled: Boolean) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      settingsStore.updateDailyCountdownEnabled(enabled)
      val updated = settingsStore.settingsFlow.first()
      NotificationScheduler.syncSchedules(getApplication(), updated, runImmediateCheck = enabled)
    }
  }

  fun updateDailyReport(enabled: Boolean, hour: Int, minute: Int) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      settingsStore.updateDailyReport(enabled, hour, minute)
      val updated = settingsStore.settingsFlow.first()
      NotificationScheduler.syncSchedules(getApplication(), updated, runImmediateCheck = false)
    }
  }

  fun refreshSystemPermissionsState() {
    val app = getApplication<Application>()
    val hasPerm = WeatherNotificationManager.hasNotificationPermission(app)
    val batteryUnrestricted = WeatherNotificationManager.isIgnoringBatteryOptimizations(app)
    ephemeralFlow.update {
      it.copy(
        hasNotificationPermission = hasPerm,
        isBatteryUnrestricted = batteryUnrestricted,
      )
    }
    viewModelScope.launch {
      val settings = settingsStore.settingsFlow.first()
      if (hasPerm && settings.notificationSetupDone) {
        NotificationScheduler.syncSchedules(app, settings, runImmediateCheck = false)
      }
    }
  }

  fun openBatteryOptimizationSettings() {
    playHaptic(UiHaptic.TAP)
    playSound(UiSound.TAP)
    WeatherNotificationManager.openBatteryOptimizationSettings(getApplication())
  }

  fun openCityPicker(forced: Boolean = false) {
    playHaptic(UiHaptic.SHEET_OPEN)
    playSound(UiSound.SHEET_OPEN)
    ephemeralFlow.update {
      it.copy(
        showCityPicker = true,
        cityPickerForced = forced,
        citySearchQuery = "",
        citySearchResults = emptyList(),
        citySearchError = null,
      )
    }
  }

  fun closeCityPicker() {
    val cur = ephemeralFlow.value
    if (cur.cityPickerForced && !uiState.value.settings.citySet) return
    if (cur.showCityPicker) {
      playHaptic(UiHaptic.SHEET_CLOSE)
      playSound(UiSound.SHEET_CLOSE)
    }
    ephemeralFlow.update {
      it.copy(showCityPicker = false, cityPickerForced = false)
    }
  }

  fun updateCityQuery(query: String) {
    ephemeralFlow.update { it.copy(citySearchQuery = query, citySearchError = null) }
    searchJob?.cancel()
    if (query.trim().length < 2) {
      ephemeralFlow.update { it.copy(citySearchResults = emptyList(), isSearchingCities = false) }
      return
    }
    searchJob =
      viewModelScope.launch {
        delay(300)
        ephemeralFlow.update { it.copy(isSearchingCities = true) }
        runCatching { repository.searchCities(query) }
          .onSuccess { results ->
            ephemeralFlow.update {
              it.copy(
                citySearchResults = results,
                isSearchingCities = false,
                citySearchError = if (results.isEmpty()) "Ничего не найдено" else null,
              )
            }
          }
          .onFailure {
            ephemeralFlow.update {
              it.copy(
                citySearchResults = emptyList(),
                isSearchingCities = false,
                citySearchError = "Поиск временно недоступен",
              )
            }
          }
      }
  }

  fun openDayDetail(index: Int) {
    playHaptic(UiHaptic.SHEET_OPEN)
    playSound(UiSound.SHEET_OPEN)
    ephemeralFlow.update { it.copy(selectedDayIndex = index) }
  }

  fun closeDayDetail() {
    if (ephemeralFlow.value.selectedDayIndex != null) {
      playHaptic(UiHaptic.SHEET_CLOSE)
      playSound(UiSound.SHEET_CLOSE)
    }
    ephemeralFlow.update { it.copy(selectedDayIndex = null) }
  }

  fun openEventDetail(event: WeatherEventItem) {
    playHaptic(UiHaptic.SHEET_OPEN)
    playSound(UiSound.SHEET_OPEN)
    ephemeralFlow.update { it.copy(selectedEvent = event) }
  }

  fun closeEventDetail() {
    if (ephemeralFlow.value.selectedEvent != null) {
      playHaptic(UiHaptic.SHEET_CLOSE)
      playSound(UiSound.SHEET_CLOSE)
    }
    ephemeralFlow.update { it.copy(selectedEvent = null) }
  }

  fun startTutorial() {
    playHaptic(UiHaptic.SHEET_OPEN)
    playSound(UiSound.SHEET_OPEN)
    ephemeralFlow.update { it.copy(activeTab = MainTab.WEATHER, tutorialStep = 0) }
  }

  fun nextTutorialStep() {
    val current = ephemeralFlow.value.tutorialStep ?: return
    if (current < 3) {
      playHaptic(UiHaptic.TAP)
      playSound(UiSound.TAP)
      ephemeralFlow.update { it.copy(tutorialStep = current + 1) }
    } else {
      playHaptic(UiHaptic.SHEET_CLOSE)
      playSound(UiSound.SHEET_CLOSE)
      viewModelScope.launch {
        settingsStore.markTutorialSeen()
        ephemeralFlow.update { it.copy(tutorialStep = null) }
        if (weatherStateFlow.value !is WeatherUiState.Success) {
          loadWeather(showSpinner = true)
        }
      }
    }
  }

  fun setUnit(unit: TempUnit) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      settingsStore.updateUnit(unit)
      val settings = settingsStore.settingsFlow.first()
      val ensemble = (weatherStateFlow.value as? WeatherUiState.Success)?.ensemble
      val kpForecast = (kpStateFlow.value as? KpUiState.Success)?.forecast
      withContext(Dispatchers.IO) {
        runCatching {
          WidgetSyncScheduler.pushAppWeatherToWidgets(
            context = getApplication(),
            city = settings.city,
            unit = unit,
            ensemble = ensemble,
            kpForecast = kpForecast,
          )
        }
      }
    }
  }

  fun openWidgetGallery() {
    playHaptic(UiHaptic.SHEET_OPEN)
    playSound(UiSound.SHEET_OPEN)
    ephemeralFlow.update { it.copy(showWidgetGallery = true) }
  }

  fun closeWidgetGallery() {
    if (ephemeralFlow.value.showWidgetGallery) {
      playHaptic(UiHaptic.SHEET_CLOSE)
      playSound(UiSound.SHEET_CLOSE)
    }
    ephemeralFlow.update { it.copy(showWidgetGallery = false) }
  }

  fun handleWidgetDestination(destination: String?) {
    when (destination) {
      DEST_STORMS ->
        ephemeralFlow.update { it.copy(activeTab = MainTab.WEATHER, showMagneticStormSheet = true) }
      DEST_EVENTS ->
        ephemeralFlow.update { it.copy(activeTab = MainTab.EVENTS, showMagneticStormSheet = false) }
      DEST_WEATHER ->
        ephemeralFlow.update { it.copy(activeTab = MainTab.WEATHER, showMagneticStormSheet = false) }
    }
  }

  fun setTheme(theme: ThemePreference) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch { settingsStore.updateTheme(theme) }
  }

  fun setSnowMode(mode: SnowMode) {
    playHaptic(if (mode != SnowMode.OFF) UiHaptic.WEATHER_FROST else UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      settingsStore.updateSnowMode(mode)
      ephemeralFlow.update {
        it.copy(shakenCardIds = emptySet(), snowGeneration = it.snowGeneration + 1L)
      }
    }
  }

  fun setWeatherFx(enabled: Boolean) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch { settingsStore.updateWeatherFx(enabled) }
  }

  fun setSoundsEnabled(enabled: Boolean) {
    playHaptic(UiHaptic.TOGGLE)
    soundPlayer.play(UiSound.TOGGLE, enabled = enabled)
    viewModelScope.launch { settingsStore.updateSoundsEnabled(enabled) }
  }

  fun setHapticsEnabled(enabled: Boolean) {
    hapticPlayer.play(UiHaptic.TOGGLE, enabled = enabled)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch { settingsStore.updateHapticsEnabled(enabled) }
  }

  fun toggleModel(modelId: String, enabled: Boolean) {
    playHaptic(UiHaptic.TOGGLE)
    playSound(UiSound.TOGGLE)
    viewModelScope.launch {
      val current = settingsStore.settingsFlow.first().selectedModels
      val updated =
        if (enabled) (current + modelId).distinct()
        else current.filterNot { it == modelId }.ifEmpty { listOf("ecmwf_ifs025") }
      settingsStore.updateSelectedModels(updated)
      loadWeather(showSpinner = false)
    }
  }

  fun checkForUpdates(manual: Boolean) {
    if (!manual && ephemeralFlow.value.isCheckingUpdate) return
    if (manual) {
      updateCheckJob?.cancel()
      playHaptic(UiHaptic.TAP)
      playSound(UiSound.TAP)
    }
    lastUpdateCheckAttemptMillis = System.currentTimeMillis()
    updateCheckJob =
      viewModelScope.launch {
        ephemeralFlow.update {
          it.copy(
            isCheckingUpdate = true,
            updateStatusMessage = if (manual) "Проверяю обновления…" else it.updateStatusMessage,
          )
        }
        when (val result = AppUpdateChecker.checkLatestRelease(getApplication(), manual = manual)) {
          is UpdateCheckResult.UpdateAvailable -> {
            lastUpdateCheckSucceeded = true
            ephemeralFlow.update {
              it.copy(
                isCheckingUpdate = false,
                availableUpdate = result.release,
                updateStatusMessage = "Доступна версия ${result.release.versionName}",
              )
            }
          }
          is UpdateCheckResult.UpToDate -> {
            lastUpdateCheckSucceeded = true
            ephemeralFlow.update {
              it.copy(
                isCheckingUpdate = false,
                updateStatusMessage =
                  if (manual) "Установлена актуальная версия (v${result.currentVersion})"
                  else it.updateStatusMessage,
              )
            }
          }
          UpdateCheckResult.NotConfigured -> {
            lastUpdateCheckSucceeded = true
            ephemeralFlow.update {
              it.copy(
                isCheckingUpdate = false,
                updateStatusMessage = if (manual) "Репозиторий GitHub для автообновлений не подключён" else null,
              )
            }
          }
          is UpdateCheckResult.Error -> {
            lastUpdateCheckSucceeded = false
            ephemeralFlow.update {
              it.copy(
                isCheckingUpdate = false,
                updateStatusMessage =
                  if (manual) "${result.message} (локальная v${AppUpdateChecker.currentVersionName()})"
                  else it.updateStatusMessage,
              )
            }
          }
        }
      }
  }

  fun dismissUpdatePrompt() {
    if (ephemeralFlow.value.availableUpdate == null) return
    playHaptic(UiHaptic.SHEET_CLOSE)
    playSound(UiSound.SHEET_CLOSE)
    ephemeralFlow.update { it.copy(availableUpdate = null) }
  }

  fun downloadUpdate() {
    val current = ephemeralFlow.value.availableUpdate ?: return
    playHaptic(UiHaptic.REFRESH)
    playSound(UiSound.TAP)
    val targetUrl =
      current.releasePageUrl.ifBlank {
        val slug = AppUpdateChecker.configuredRepoSlug()
        if (AppUpdateChecker.isValidRepoSlug(slug)) "https://github.com/$slug" else current.downloadUrl
      }
    AppUpdateChecker.openDownloadUrl(getApplication(), targetUrl)
    ephemeralFlow.update { it.copy(availableUpdate = null) }
  }
}
