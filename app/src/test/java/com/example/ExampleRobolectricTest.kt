package com.example

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DailyForecast
import com.example.data.model.HourlyForecast
import com.example.data.model.MainTab
import com.example.data.model.SnowMode
import com.example.data.model.TempUnit
import com.example.data.model.UserSettings
import com.example.data.model.WeatherEnsemble
import com.example.data.model.formatTemp
import com.example.data.model.isSnowCode
import com.example.data.model.weatherVisual
import com.example.ui.components.LiquidBottomBar
import com.example.ui.screens.WeatherScreen
import com.example.ui.theme.WeatherGlassTheme
import com.example.ui.viewmodel.AppUiState
import com.example.ui.viewmodel.WeatherUiState
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasClickAction
import androidx.glance.testing.unit.hasContentDescriptionEqualTo
import androidx.glance.testing.unit.hasText as glanceHasText
import com.example.widgets.AllInOneWidgetContent
import com.example.widgets.AtmosphereWidgetContent
import com.example.widgets.HourlyPrecipWidgetContent
import com.example.widgets.MagneticStormWidgetContent
import com.example.widgets.MoonPhaseCalculator
import com.example.widgets.MoonPhaseWidgetContent
import com.example.widgets.WIDGET_GLASS_PALETTE
import com.example.widgets.WeatherIconCategory
import com.example.widgets.WeatherTempWidgetContent
import com.example.widgets.WidgetConfigScreen
import com.example.widgets.WidgetGallerySheet
import com.example.widgets.WidgetGlassStyle
import com.example.widgets.WidgetHourSlot
import com.example.widgets.WidgetInstanceConfig
import com.example.widgets.WidgetKind
import com.example.widgets.WidgetKpDaySlot
import com.example.widgets.WidgetPinCallbackReceiver
import com.example.widgets.WidgetSizing
import com.example.widgets.WidgetSnapshot
import com.example.widgets.WidgetSnapshotStore
import com.example.widgets.WidgetTapAction
import com.example.widgets.WidgetVectorArtwork
import com.example.widgets.buildWidgetSnapshot
import com.example.widgets.findWidgetTint
import com.example.widgets.resolveWeatherIconCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Flex Weather", appName)
  }

  @Test
  fun `snow weather codes and temperature formatting work`() {
    assertTrue(isSnowCode(71))
    assertTrue(isSnowCode(75))
    assertTrue(isSnowCode(85))
    assertFalse(isSnowCode(61))
    assertEquals("🌨", weatherVisual(75).emoji)
    assertEquals("0°", formatTemp(0.0, TempUnit.CELSIUS))
    assertEquals("32°", formatTemp(0.0, TempUnit.FAHRENHEIT))
  }

  @Test
  fun `bottom bar has non-collapsed clickable tabs`() {
    var selectedTab by mutableStateOf(MainTab.WEATHER)
    composeTestRule.setContent {
      WeatherGlassTheme {
        LiquidBottomBar(
          activeTab = selectedTab,
          onSelectTab = { selectedTab = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("tab_weather").assertIsDisplayed().assertWidthIsAtLeast(60.dp)
    composeTestRule.onNodeWithTag("tab_events").assertIsDisplayed().assertWidthIsAtLeast(60.dp)
    composeTestRule.onNodeWithTag("tab_settings").assertIsDisplayed().assertWidthIsAtLeast(60.dp)

    composeTestRule.onNodeWithTag("tab_events").performClick()
    assertEquals(MainTab.EVENTS, selectedTab)

    composeTestRule.onNodeWithTag("tab_settings").performClick()
    assertEquals(MainTab.SETTINGS, selectedTab)
  }

  @Test
  fun `weather screen displays temperature humidity and wind speed`() {
    val sampleEnsemble =
      WeatherEnsemble(
        activeModels = listOf("ecmwf_ifs025"),
        modelScores = mapOf("ecmwf_ifs025" to 96),
        hours =
          listOf(
            HourlyForecast(
              isoTime = "2026-11-27T12:00",
              tempC = -3.0,
              apparentTempC = -7.0,
              humidity = 84.0,
              precipitationMm = 1.2,
              windSpeedKmh = 18.0,
              weatherCode = 73,
              isDay = 1,
              cloudCover = 90.0,
            )
          ),
        days =
          listOf(
            DailyForecast(
              isoDate = "2026-11-27",
              tempMaxC = -1.0,
              tempMinC = -6.0,
              precipitationMm = 2.4,
              windMaxKmh = 22.0,
              weatherCode = 73,
              uvIndexMax = 1.0,
              sunriseIso = "2026-11-27T08:25",
              sunsetIso = "2026-11-27T16:02",
              byModel = emptyList(),
            )
          ),
        currentHourIndex = 0,
        updatedAtMillis = 1795811279516L,
      )

    val state =
      AppUiState(
        settings = UserSettings(snowMode = SnowMode.ALWAYS),
        weatherState = WeatherUiState.Success(sampleEnsemble),
      )

    composeTestRule.setContent {
      WeatherGlassTheme {
        WeatherScreen(
          uiState = state,
          onRefresh = {},
          onOpenCityPicker = {},
          onSelectFavorite = {},
          onToggleFavorite = {},
          onOpenDayDetail = {},
          onShedSnow = {},
        )
      }
    }

    composeTestRule.onAllNodesWithText("-3°").onFirst().assertIsDisplayed()
    composeTestRule.onNodeWithText("84%").assertIsDisplayed()
    composeTestRule.onNodeWithText("18 км/ч").assertIsDisplayed()
  }

  @Test
  fun `combinable weather fx background and foreground render cleanly`() {
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.setContent {
      WeatherGlassTheme(darkTheme = false, isFrost = true) {
        androidx.compose.foundation.layout.Box {
          com.example.ui.components.WeatherFXBackground(
            weatherCode = 0,
            isNight = false,
            cloudCover = 10.0,
            windKmh = 45.0,
            weatherFxEnabled = true,
            isFrostActive = true,
            forceSnow = true,
            forceRain = false,
          )
          com.example.ui.components.WeatherForegroundFX(
            isSnowActive = true,
            isRainActive = false,
            isStormActive = false,
            windKmh = 45.0,
          )
        }
      }
    }
    composeTestRule.mainClock.advanceTimeByFrame()
    composeTestRule.mainClock.advanceTimeBy(32)
  }

  @Test
  fun `settings screen hides developer mode and updates astronomy lead days and countdown`() {
    var updatedLeadDays = -1
    var updatedCountdown: Boolean? = null
    var updatedMoonAlert: Boolean? = null
    val state = AppUiState(settings = UserSettings(eventLeadDays = 3, dailyCountdownEnabled = false))
    composeTestRule.setContent {
      WeatherGlassTheme {
        com.example.ui.screens.SettingsScreen(
          uiState = state,
          onOpenCityPicker = {},
          onSelectTheme = {},
          onSelectUnit = {},
          onSelectSnowMode = {},
          onToggleWeatherFx = {},
          onUpdateMoonPhaseAlert = { updatedMoonAlert = it },
          onUpdateEventLeadDays = { updatedLeadDays = it },
          onUpdateDailyCountdown = { updatedCountdown = it },
          onToggleModel = { _, _ -> },
          onShowTutorial = {},
          onShedSnow = {},
        )
      }
    }

    composeTestRule
      .onNode(hasScrollAction())
      .performScrollToNode(androidx.compose.ui.test.hasTestTag("event_lead_plus"))
    composeTestRule.onNodeWithTag("event_lead_plus").performClick()
    assertEquals(4, updatedLeadDays)

    composeTestRule
      .onNode(hasScrollAction())
      .performScrollToNode(androidx.compose.ui.test.hasTestTag("daily_countdown_switch"))
    composeTestRule.onNodeWithTag("daily_countdown_switch").performClick()
    assertEquals(true, updatedCountdown)

    composeTestRule
      .onNode(hasScrollAction())
      .performScrollToNode(androidx.compose.ui.test.hasTestTag("moon_alert_switch"))
    composeTestRule.onNodeWithTag("moon_alert_switch").performClick()
    assertEquals(false, updatedMoonAlert)

    assertEquals(0, composeTestRule.onAllNodesWithText("Предпросмотр погодных сцен").fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodesWithText("Режим разработчика").fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodesWithText("Дополнительные поставщики").fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodesWithText("Ключи API (необязательно)").fetchSemanticsNodes().size)
  }

  @Test
  fun `ui sounds switch toggles and glass sound player is safe`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val player = com.example.ui.audio.GlassSoundPlayer(context)
    com.example.ui.audio.UiSound.entries.forEach { player.play(it, enabled = true) }
    player.scheduleSnowShed(enabled = true)
    player.release()

    var soundsToggled: Boolean? = null
    val state = AppUiState(settings = UserSettings(soundsEnabled = true))
    composeTestRule.setContent {
      WeatherGlassTheme {
        com.example.ui.screens.SettingsScreen(
          uiState = state,
          onOpenCityPicker = {},
          onSelectTheme = {},
          onSelectUnit = {},
          onSelectSnowMode = {},
          onToggleWeatherFx = {},
          onToggleSounds = { soundsToggled = it },
          onToggleModel = { _, _ -> },
          onShowTutorial = {},
          onShedSnow = {},
        )
      }
    }

    composeTestRule
      .onNode(hasScrollAction())
      .performScrollToNode(androidx.compose.ui.test.hasTestTag("ui_sounds_switch"))
    composeTestRule.onNodeWithTag("ui_sounds_switch").assertIsDisplayed().performClick()
    assertEquals(false, soundsToggled)
  }

  @Test
  fun `haptics switch works`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val hapticPlayer = com.example.ui.haptic.GlassHapticPlayer(context)
    com.example.ui.haptic.UiHaptic.entries.forEach { hapticPlayer.play(it, enabled = true) }
    hapticPlayer.scheduleSnowShed(enabled = true)
    hapticPlayer.release()

    var hapticsToggled: Boolean? = null
    val state = AppUiState(settings = UserSettings(hapticsEnabled = true))
    composeTestRule.setContent {
      WeatherGlassTheme {
        com.example.ui.screens.SettingsScreen(
          uiState = state,
          onOpenCityPicker = {},
          onSelectTheme = {},
          onSelectUnit = {},
          onSelectSnowMode = {},
          onToggleWeatherFx = {},
          onToggleSounds = {},
          onToggleHaptics = { hapticsToggled = it },
          onToggleModel = { _, _ -> },
          onShowTutorial = {},
          onShedSnow = {},
        )
      }
    }

    composeTestRule
      .onNode(hasScrollAction())
      .performScrollToNode(androidx.compose.ui.test.hasTestTag("haptics_switch"))
    composeTestRule.onNodeWithTag("haptics_switch").assertIsDisplayed().performClick()
    assertEquals(false, hapticsToggled)
  }

  @Test
  fun `night weather visuals and hero refresh button work`() {
    assertEquals("🌙", weatherVisual(0, isNight = true).emoji)
    assertEquals("Ночь · Ясно", weatherVisual(0, isNight = true).label)
    assertEquals("Ночь · Облачно", weatherVisual(2, isNight = true).label)
    assertEquals("Ночь · Дождливо", weatherVisual(61, isNight = true).label)

    val sampleEnsemble =
      WeatherEnsemble(
        activeModels = listOf("ecmwf_ifs025"),
        modelScores = mapOf("ecmwf_ifs025" to 96),
        hours =
          listOf(
            HourlyForecast(
              isoTime = "2026-11-28T01:16",
              tempC = -4.0,
              apparentTempC = -8.0,
              humidity = 80.0,
              precipitationMm = 0.0,
              windSpeedKmh = 13.0,
              weatherCode = 2,
              isDay = 0,
              cloudCover = 65.0,
            )
          ),
        days =
          listOf(
            DailyForecast(
              isoDate = "2026-11-28",
              tempMaxC = -2.0,
              tempMinC = -5.0,
              precipitationMm = 0.0,
              windMaxKmh = 18.0,
              weatherCode = 2,
              uvIndexMax = 0.0,
              sunriseIso = "2026-11-28T08:30",
              sunsetIso = "2026-11-28T16:20",
              byModel = emptyList(),
            )
          ),
        currentHourIndex = 0,
        updatedAtMillis = 1795811279516L,
      )

    var refreshCount = 0
    composeTestRule.setContent {
      WeatherGlassTheme(darkTheme = true) {
        WeatherScreen(
          uiState = AppUiState(weatherState = WeatherUiState.Success(sampleEnsemble)),
          onRefresh = { refreshCount++ },
          onOpenCityPicker = {},
          onSelectFavorite = {},
          onToggleFavorite = {},
          onOpenDayDetail = {},
          onShedSnow = {},
          isNightScene = true,
        )
      }
    }

    composeTestRule.onNodeWithText("Ночь · Облачно").assertIsDisplayed()
    composeTestRule.onNodeWithTag("hero_refresh_button").assertIsDisplayed().performClick()
    assertEquals(1, refreshCount)
  }

  @Test
  fun `hero magnet button and 7-day magnetic storm parser and sheet work`() {
    val sampleJson = """
      [
        ["time_tag","kp","observed","noaa_scale"],
        ["2026-11-27 00:00:00","2.33","observed",null],
        ["2026-11-27 03:00:00","4.67","predicted","G1"],
        ["2026-11-28 06:00:00","5.33","predicted","G1"]
      ]
    """.trimIndent()
    val sampleOutlook = """
      # UTC                      Radio Flux Planetary  Largest
      # Date                      10.7 cm   A Index   Kp Index
      2026 Nov 27                  140        14         5
      2026 Nov 28                  142        18         5
      2026 Nov 29                  138        10         4
      2026 Nov 30                  135         8         3
      2026 Dec 01                  132         5         2
      2026 Dec 02                  130         6         2
      2026 Dec 03                  128        12         4
    """.trimIndent()

    val points = com.example.data.repository.WeatherRepository.parseKpThreeHourJson(sampleJson)
    val outlook = com.example.data.repository.WeatherRepository.parse27DayOutlook(sampleOutlook)
    assertEquals(3, points.size)
    assertEquals(7, outlook.size)

    val tz = java.util.TimeZone.getTimeZone("UTC")
    val nowCal = java.util.Calendar.getInstance(tz).apply {
      set(2026, java.util.Calendar.NOVEMBER, 27, 2, 0, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val kpResult =
      com.example.data.repository.WeatherRepository.buildKpForecastResult(
        points = points,
        outlookRows = outlook,
        nowMillis = nowCal.timeInMillis,
        timeZone = tz,
      )
    assertEquals(7, kpResult.days.size)
    assertEquals(5.33, kpResult.maxKp, 0.01)
    assertEquals("G1", com.example.data.model.classifyKp(5.33).scale)

    var magnetClicked = 0
    val sampleEnsemble =
      WeatherEnsemble(
        activeModels = listOf("ecmwf_ifs025"),
        modelScores = mapOf("ecmwf_ifs025" to 96),
        hours =
          listOf(
            HourlyForecast(
              isoTime = "2026-11-27T12:00",
              tempC = 14.0,
              apparentTempC = 13.0,
              humidity = 55.0,
              precipitationMm = 0.0,
              windSpeedKmh = 10.0,
              weatherCode = 0,
              isDay = 1,
              cloudCover = 10.0,
            )
          ),
        days = emptyList(),
        currentHourIndex = 0,
        updatedAtMillis = nowCal.timeInMillis,
      )

    composeTestRule.setContent {
      WeatherGlassTheme {
        WeatherScreen(
          uiState =
            AppUiState(
              weatherState = WeatherUiState.Success(sampleEnsemble),
              kpState = com.example.ui.viewmodel.KpUiState.Success(kpResult),
            ),
          onRefresh = {},
          onOpenCityPicker = {},
          onSelectFavorite = {},
          onToggleFavorite = {},
          onOpenDayDetail = {},
          onShedSnow = {},
          onOpenMagneticStorms = { magnetClicked++ },
        )
      }
    }

    composeTestRule.onNodeWithTag("hero_magnet_button").assertIsDisplayed().performClick()
    assertEquals(1, magnetClicked)
  }

  @Test
  fun `sunny to rainy weather transition blends background and foreground smoothly`() {
    composeTestRule.mainClock.autoAdvance = false
    var isRain by mutableStateOf(false)
    composeTestRule.setContent {
      WeatherGlassTheme(darkTheme = isRain) {
        androidx.compose.foundation.layout.Box {
          com.example.ui.components.WeatherFXBackground(
            weatherCode = if (isRain) 61 else 0,
            isNight = false,
            cloudCover = if (isRain) 92.0 else 10.0,
            windKmh = if (isRain) 28.0 else 8.0,
            weatherFxEnabled = true,
            isFrostActive = false,
            forceSnow = false,
            forceRain = isRain,
          )
          com.example.ui.components.WeatherForegroundFX(
            isSnowActive = false,
            isRainActive = isRain,
            isStormActive = false,
            windKmh = if (isRain) 28.0 else 8.0,
          )
        }
      }
    }
    composeTestRule.mainClock.advanceTimeByFrame()
    isRain = true
    composeTestRule.mainClock.advanceTimeBy(450)
    composeTestRule.mainClock.advanceTimeBy(450)
  }

  @Test
  fun `frost storm and daily report notification builders respect thresholds dedup and varied copy`() {
    val today = "2026-11-27"
    val ensemble =
      WeatherEnsemble(
        activeModels = listOf("ecmwf_ifs025"),
        modelScores = mapOf("ecmwf_ifs025" to 96),
        hours =
          listOf(
            HourlyForecast(
              isoTime = "2026-11-27T08:00",
              tempC = -7.0,
              apparentTempC = -12.0,
              humidity = 80.0,
              precipitationMm = 0.0,
              windSpeedKmh = 14.0,
              weatherCode = 2,
              isDay = 1,
              cloudCover = 50.0,
            ),
            HourlyForecast(
              isoTime = "2026-11-27T14:00",
              tempC = -6.0,
              apparentTempC = -10.0,
              humidity = 88.0,
              precipitationMm = 1.6,
              windSpeedKmh = 26.0,
              weatherCode = 61,
              isDay = 1,
              cloudCover = 95.0,
            ),
          ),
        days =
          listOf(
            DailyForecast(
              isoDate = today,
              tempMaxC = -4.0,
              tempMinC = -9.0,
              precipitationMm = 1.6,
              windMaxKmh = 26.0,
              weatherCode = 61,
              uvIndexMax = 1.0,
              sunriseIso = "2026-11-27T08:25",
              sunsetIso = "2026-11-27T16:02",
              byModel = emptyList(),
            )
          ),
        currentHourIndex = 0,
        updatedAtMillis = 1795811279516L,
      )

    val baseSettings = UserSettings(notificationSetupDone = true)
    val frost1 = com.example.notifications.NotificationContentBuilder.evaluateFrostAlert(ensemble, baseSettings, today)
    assertTrue(frost1 != null)
    assertEquals(0, frost1!!.variantIndex)
    assertTrue(frost1.title.contains("-7°"))

    // Varied copy on another day & dedup on same day
    val frostSameDay =
      com.example.notifications.NotificationContentBuilder.evaluateFrostAlert(
        ensemble,
        baseSettings.copy(lastFrostAlertDate = today, lastFrostVariantIndex = frost1.variantIndex),
        today,
      )
    assertEquals(null, frostSameDay)

    val frostNextDay =
      com.example.notifications.NotificationContentBuilder.evaluateFrostAlert(
        ensemble,
        baseSettings.copy(lastFrostAlertDate = "2026-11-26", lastFrostVariantIndex = frost1.variantIndex),
        today,
      )
    assertTrue(frostNextDay != null)
    assertEquals(1, frostNextDay!!.variantIndex)
    assertTrue(frostNextDay.body != frost1.body)

    val kpResult =
      com.example.data.model.KpForecastResult(
        maxKp = 5.67,
        peakTimeMillis = 1795811279516L,
        currentKp = 5.33,
        days =
          listOf(
            com.example.data.model.KpDayForecast(
              isoDate = today,
              dateMillis = 1795811279516L,
              maxKp = 5.67,
            )
          ),
      )
    val storm = com.example.notifications.NotificationContentBuilder.evaluateStormAlert(kpResult, baseSettings, today)
    assertTrue(storm != null)
    assertTrue(storm!!.body.contains("чувствительностью"))
    val stormSameDay =
      com.example.notifications.NotificationContentBuilder.evaluateStormAlert(
        kpResult,
        baseSettings.copy(lastStormAlertDate = today),
        today,
      )
    assertEquals(null, stormSameDay)

    val report = com.example.notifications.NotificationContentBuilder.buildDailyWeatherReport(ensemble, baseSettings, today)
    assertTrue(report != null)
    assertTrue(report!!.body.contains("14:00"))
    assertTrue(report.body.contains("26 км/ч"))
  }

  @Test
  fun `notification setup sheet saves defaults and battery button works`() {
    var savedArgs: List<Any>? = null
    var batteryClicks = 0
    composeTestRule.setContent {
      WeatherGlassTheme {
        com.example.ui.screens.NotificationSetupSheet(
          cityName = "Казань",
          unit = TempUnit.CELSIUS,
          isBatteryUnrestricted = false,
          onOpenBatterySettings = { batteryClicks++ },
          onSave = { fOn, fC, sOn, sKp, mOn, eOn, metOn, lead, cntOn, dOn, h, m ->
            savedArgs = listOf(fOn, fC, sOn, sKp, mOn, eOn, metOn, lead, cntOn, dOn, h, m)
          },
          onSkip = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("notification_setup_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithText("-5°").assertIsDisplayed()
    composeTestRule.onNodeWithText("Kp 5").assertIsDisplayed()
    composeTestRule.onNodeWithText("08:00").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("onboarding_battery_settings_button").performScrollTo().performClick()
    assertEquals(1, batteryClicks)

    composeTestRule.onNodeWithTag("notification_setup_save_button").performScrollTo().performClick()
    assertEquals(listOf(true, -5, true, 5, true, true, true, 3, false, true, 8, 0), savedArgs)
  }

  @Test
  fun `settings screen shows notification controls and battery optimization action`() {
    var batteryClicked = 0
    var permClicked = 0
    val state =
      AppUiState(
        settings = UserSettings(notificationSetupDone = true),
        hasNotificationPermission = false,
        isBatteryUnrestricted = false,
      )
    composeTestRule.setContent {
      WeatherGlassTheme {
        com.example.ui.screens.SettingsScreen(
          uiState = state,
          onOpenCityPicker = {},
          onSelectTheme = {},
          onSelectUnit = {},
          onSelectSnowMode = {},
          onToggleWeatherFx = {},
          onRequestNotificationPermission = { permClicked++ },
          onOpenBatterySettings = { batteryClicked++ },
          onToggleModel = { _, _ -> },
          onShowTutorial = {},
          onShedSnow = {},
        )
      }
    }

    composeTestRule
      .onNode(hasScrollAction())
      .performScrollToNode(androidx.compose.ui.test.hasTestTag("request_notifications_button"))
    composeTestRule.onNodeWithTag("request_notifications_button").performClick()
    assertEquals(1, permClicked)

    composeTestRule
      .onNode(hasScrollAction())
      .performScrollToNode(androidx.compose.ui.test.hasTestTag("settings_battery_button"))
    composeTestRule.onNodeWithTag("settings_battery_button").performClick()
    assertEquals(1, batteryClicked)
  }

  @Test
  fun `tapping snow capped glass card triggers shed callback immediately`() {
    var shedCardId = ""
    composeTestRule.setContent {
      WeatherGlassTheme {
        com.example.ui.components.LiquidGlassCard(
          cardId = "test_snow_card",
          isSnowActive = true,
          isShaken = false,
          snowGeneration = 1L,
          onShedSnow = { shedCardId = it },
          modifier = androidx.compose.ui.Modifier.testTag("test_snow_card"),
        ) {
          androidx.compose.material3.Text("Снежная карточка")
        }
      }
    }

    composeTestRule.onNodeWithTag("test_snow_card").performClick()
    composeTestRule.waitForIdle()
    assertEquals("test_snow_card", shedCardId)
  }

  @Test
  fun `custom notification layouts with pill cards inflate cleanly for all categories`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val today = "2026-11-27"
    val ensemble =
      WeatherEnsemble(
        activeModels = listOf("ecmwf_ifs025"),
        modelScores = mapOf("ecmwf_ifs025" to 96),
        hours =
          listOf(
            HourlyForecast(
              isoTime = "2026-11-27T08:00",
              tempC = -8.0,
              apparentTempC = -13.0,
              humidity = 82.0,
              precipitationMm = 0.0,
              windSpeedKmh = 15.0,
              weatherCode = 2,
              isDay = 1,
              cloudCover = 50.0,
            ),
            HourlyForecast(
              isoTime = "2026-11-27T15:00",
              tempC = -6.0,
              apparentTempC = -11.0,
              humidity = 88.0,
              precipitationMm = 1.4,
              windSpeedKmh = 24.0,
              weatherCode = 61,
              isDay = 1,
              cloudCover = 92.0,
            ),
          ),
        days =
          listOf(
            DailyForecast(
              isoDate = today,
              tempMaxC = -5.0,
              tempMinC = -10.0,
              precipitationMm = 1.4,
              windMaxKmh = 24.0,
              weatherCode = 61,
              uvIndexMax = 1.0,
              sunriseIso = "2026-11-27T08:25",
              sunsetIso = "2026-11-27T16:02",
              byModel = emptyList(),
            )
          ),
        currentHourIndex = 0,
        updatedAtMillis = 1795811279516L,
      )
    val settings = UserSettings(notificationSetupDone = true)
    val report = com.example.notifications.NotificationContentBuilder.buildDailyWeatherReport(ensemble, settings, today)!!
    val frost = com.example.notifications.NotificationContentBuilder.evaluateFrostAlert(ensemble, settings, today)!!
    val kp =
      com.example.data.model.KpForecastResult(
        maxKp = 6.0,
        peakTimeMillis = 1795811279516L,
        currentKp = 6.0,
        days = listOf(com.example.data.model.KpDayForecast(today, 1795811279516L, 6.0)),
      )
    val storm = com.example.notifications.NotificationContentBuilder.evaluateStormAlert(kp, settings, today)!!

    listOf(
      Triple(com.example.notifications.WeatherNotificationManager.CHANNEL_DAILY, report.title to report.body, report.card),
      Triple(com.example.notifications.WeatherNotificationManager.CHANNEL_FROST, frost.title to frost.body, frost.card),
      Triple(com.example.notifications.WeatherNotificationManager.CHANNEL_STORMS, storm.title to storm.body, storm.card),
    ).forEachIndexed { idx, (channel, textPair, card) ->
      val notification =
        com.example.notifications.WeatherNotificationManager.buildStyledNotification(
          context = context,
          channelId = channel,
          notificationId = 2000 + idx,
          title = textPair.first,
          body = textPair.second,
          card = card,
          priority = androidx.core.app.NotificationCompat.PRIORITY_HIGH,
        )
      @Suppress("DEPRECATION")
      val compact = notification.contentView.apply(context, android.widget.FrameLayout(context))
      @Suppress("DEPRECATION")
      val expanded = notification.bigContentView.apply(context, android.widget.FrameLayout(context))
      assertEquals(card.heroMetric, compact.findViewById<android.widget.TextView>(R.id.notif_compact_metric).text.toString())
      assertEquals(card.chips[0].value, expanded.findViewById<android.widget.TextView>(R.id.notif_chip_1_value).text.toString())
      assertEquals(card.chips[1].value, expanded.findViewById<android.widget.TextView>(R.id.notif_chip_2_value).text.toString())
      assertEquals(card.chips[2].value, expanded.findViewById<android.widget.TextView>(R.id.notif_chip_3_value).text.toString())
    }
  }

  @Test
  fun `moon phase calculator computes valid cycle metrics and compact bitmap`() {
    val info = MoonPhaseCalculator.calculate(1795811279516L)
    assertTrue(info.illuminationPercent in 0..100)
    assertTrue(info.phaseName.isNotBlank())
    assertTrue(info.emoji.isNotBlank())
    val bmp = MoonPhaseCalculator.renderMoonBitmap(info.phaseFraction, sizePx = 96)
    assertEquals(96, bmp.width)
    assertEquals(96, bmp.height)
  }

  @Test
  fun `widget snapshot store persists snapshots and per widget glass config`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val city = com.example.data.model.CityLocation("Казань", 55.79, 49.12)
    val snapshot =
      WidgetSnapshot(
        cityName = "Казань",
        latitude = 55.79,
        longitude = 49.12,
        updatedAtMillis = 1795811279516L,
        tempC = -6.0,
        apparentTempC = -10.0,
        tempMinC = -9.0,
        tempMaxC = -3.0,
        weatherCode = 71,
        isDay = false,
        humidityPercent = 84,
        windKmh = 18.0,
        uvIndex = 1.0,
        sunriseTime = "07:55",
        sunsetTime = "15:20",
        daylightDurationText = "7ч 25м",
        precipAlertText = "Снег с 16:00",
        hourlySlots = listOf(WidgetHourSlot("16:00", -6.0, 71, 0, 0.8)),
        currentKp = 5.3,
        maxKp7d = 6.0,
        kpDays = listOf(WidgetKpDaySlot("Сег.", 5.3)),
        hasWeatherData = true,
        hasKpData = true,
      )
    WidgetSnapshotStore.saveActiveCity(context, city, TempUnit.CELSIUS)
    WidgetSnapshotStore.saveSnapshot(context, city, snapshot)
    WidgetSnapshotStore.saveWidgetConfig(
      context,
      WidgetInstanceConfig(
        appWidgetId = 42,
        glassStyle = WidgetGlassStyle.ULTRA_LIGHT,
        customCity = city,
        showCity = true,
        showUpdatedTime = false,
      ),
    )

    val (loadedCfg, loadedSnap) = WidgetSnapshotStore.getSnapshotForWidget(context, 42)
    assertEquals(WidgetGlassStyle.ULTRA_LIGHT, loadedCfg.glassStyle)
    assertFalse(loadedCfg.showUpdatedTime)
    assertEquals("Казань", loadedSnap.cityName)
    assertEquals(-6.0, loadedSnap.tempC!!, 0.01)
    assertEquals(5.3, loadedSnap.currentKp!!, 0.01)
  }

  @Test
  fun `all six glance widgets render cleanly from 1x2 to 4x4 with glass refresh button`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cfg = WidgetInstanceConfig(appWidgetId = 7, glassStyle = WidgetGlassStyle.SMOKY)
    val snap =
      WidgetSnapshot(
        cityName = "Москва",
        updatedAtMillis = 1795811279516L,
        tempC = -4.0,
        apparentTempC = -9.0,
        tempMinC = -7.0,
        tempMaxC = -1.0,
        weatherCode = 3,
        isDay = true,
        humidityPercent = 78,
        windKmh = 14.0,
        uvIndex = 2.0,
        sunriseTime = "08:25",
        sunsetTime = "16:02",
        daylightDurationText = "7ч 37м",
        precipAlertText = "Дождь с 18:00",
        hourlySlots =
          listOf(
            WidgetHourSlot("15:00", -4.0, 3, 1, 0.0),
            WidgetHourSlot("16:00", -4.0, 61, 1, 0.7),
            WidgetHourSlot("17:00", -5.0, 3, 0, 0.0),
            WidgetHourSlot("18:00", -6.0, 71, 0, 1.1),
          ),
        currentKp = 5.3,
        maxKp7d = 6.0,
        kpDays = listOf(WidgetKpDaySlot("Сег.", 5.3), WidgetKpDaySlot("Сб", 4.7)),
        hasWeatherData = true,
        hasKpData = true,
      )
    val moon = MoonPhaseCalculator.calculate(1795811279516L)
    val moonBmp = MoonPhaseCalculator.renderMoonBitmap(moon.phaseFraction, 96)

    // 1. Weather & Temp in 1x2
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(WidgetSizing.SIZE_1x2)
      provideComposable {
        WeatherTempWidgetContent(context, cfg, snap, TempUnit.CELSIUS, isRefreshing = false)
      }
      onNode(hasContentDescriptionEqualTo("-4°")).assertExists()
      onAllNodes(glanceHasText("-4°")).assertCountEquals(2)
      onNode(hasContentDescriptionEqualTo("Обновить виджет") and hasClickAction()).assertExists()
    }

    // 2. Magnetic Storms in 4x4
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(WidgetSizing.SIZE_4x4)
      provideComposable {
        MagneticStormWidgetContent(context, cfg, snap, isRefreshing = false)
      }
      onNode(glanceHasText("Kp 5.3")).assertExists()
      onNode(glanceHasText("Kp 6")).assertExists()
      onNode(hasContentDescriptionEqualTo("Обновить виджет") and hasClickAction()).assertExists()
    }

    // 3. Moon Phase in 4x4
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(WidgetSizing.SIZE_4x4)
      provideComposable {
        MoonPhaseWidgetContent(context, cfg, snap, moon, moonBmp, isRefreshing = false)
      }
      onNode(glanceHasText(moon.phaseName)).assertExists()
      onNode(glanceHasText("7ч 37м")).assertExists()
      onNode(hasContentDescriptionEqualTo("Обновить виджет") and hasClickAction()).assertExists()
    }

    // 4. All-in-One in 2x2
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(WidgetSizing.SIZE_2x2)
      provideComposable {
        AllInOneWidgetContent(context, cfg, snap, TempUnit.CELSIUS, moon, isRefreshing = false)
      }
      onAllNodes(glanceHasText("-4°")).assertCountEquals(3)
      onNode(glanceHasText("Kp 5.3")).assertExists()
      onNode(hasContentDescriptionEqualTo("Обновить виджет") and hasClickAction()).assertExists()
    }

    // 5. Hourly & Precip in 4x4
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(WidgetSizing.SIZE_4x4)
      provideComposable {
        HourlyPrecipWidgetContent(context, cfg, snap, TempUnit.CELSIUS, isRefreshing = false)
      }
      onNode(glanceHasText("Дождь с 18:00")).assertExists()
      onNode(glanceHasText("16:00")).assertExists()
      onNode(hasContentDescriptionEqualTo("Обновить виджет") and hasClickAction()).assertExists()
    }

    // 6. Atmosphere in 2x2
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(WidgetSizing.SIZE_2x2)
      provideComposable {
        AtmosphereWidgetContent(context, cfg, snap, TempUnit.CELSIUS, isRefreshing = false)
      }
      onNode(glanceHasText("14 км/ч")).assertExists()
      onNode(glanceHasText("78%")).assertExists()
      onNode(hasContentDescriptionEqualTo("Обновить виджет") and hasClickAction()).assertExists()
    }
  }

  @Test
  fun `widget config screen selects glass style and saves configuration`() {
    var saved: WidgetInstanceConfig? = null
    val city = com.example.data.model.CityLocation("Москва", 55.75, 37.62)
    composeTestRule.setContent {
      WeatherGlassTheme(darkTheme = true) {
        WidgetConfigScreen(
          kind = WidgetKind.ALL_IN_ONE,
          initialConfig = WidgetInstanceConfig(appWidgetId = 99),
          activeCity = city,
          favorites = emptyList(),
          snapshot = WidgetSnapshot(cityName = "Москва", tempC = -3.0, hasWeatherData = true),
          unit = TempUnit.CELSIUS,
          onCancel = {},
          onSave = { saved = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("widget_glass_ultra").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("widget_cfg_save_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertNotNull(saved)
    assertEquals(WidgetGlassStyle.ULTRA_LIGHT, saved?.glassStyle)
    assertEquals(99, saved?.appWidgetId)
  }

  @Test
  fun `settings screen shows widget gallery trigger`() {
    var galleryOpened = 0
    val state = AppUiState(settings = UserSettings(notificationSetupDone = true))
    composeTestRule.setContent {
      WeatherGlassTheme {
        com.example.ui.screens.SettingsScreen(
          uiState = state,
          onOpenCityPicker = {},
          onSelectTheme = {},
          onSelectUnit = {},
          onSelectSnowMode = {},
          onToggleWeatherFx = {},
          onOpenWidgetGallery = { galleryOpened++ },
          onToggleModel = { _, _ -> },
          onShowTutorial = {},
          onShedSnow = {},
        )
      }
    }

    composeTestRule
      .onNode(hasScrollAction())
      .performScrollToNode(androidx.compose.ui.test.hasTestTag("open_widget_gallery_button"))
    composeTestRule.onNodeWithTag("open_widget_gallery_button").performClick()
    assertEquals(1, galleryOpened)
  }

  @Test
  fun `29 glass color tints and dynamic vector weather icons render within safe bounds`() {
    assertEquals(29, WIDGET_GLASS_PALETTE.size)
    assertEquals(29, WIDGET_GLASS_PALETTE.map { it.id }.distinct().size)
    assertEquals(29, WIDGET_GLASS_PALETTE.map { it.name }.distinct().size)

    assertEquals(WeatherIconCategory.CLEAR_DAY, resolveWeatherIconCategory(0, isDay = true))
    assertEquals(WeatherIconCategory.CLEAR_NIGHT, resolveWeatherIconCategory(0, isDay = false))
    assertEquals(WeatherIconCategory.PARTLY_CLOUDY_DAY, resolveWeatherIconCategory(2, isDay = true))
    assertEquals(WeatherIconCategory.PARTLY_CLOUDY_NIGHT, resolveWeatherIconCategory(2, isDay = false))
    assertEquals(WeatherIconCategory.CLOUDY, resolveWeatherIconCategory(3, isDay = true))
    assertEquals(WeatherIconCategory.FOG, resolveWeatherIconCategory(45, isDay = true))
    assertEquals(WeatherIconCategory.RAIN, resolveWeatherIconCategory(61, isDay = true))
    assertEquals(WeatherIconCategory.SNOW, resolveWeatherIconCategory(71, isDay = false))
    assertEquals(WeatherIconCategory.STORM, resolveWeatherIconCategory(95, isDay = true))

    val sampleTint = findWidgetTint("arctic_blue")
    val backdrop = WidgetVectorArtwork.renderTintedGlassBackdropBitmap(sampleTint, WidgetGlassStyle.SMOKY, WidgetKind.TEMP_WEATHER)
    assertTrue(backdrop.width <= 256 && backdrop.height <= 256)
    val vividBackdrop = WidgetVectorArtwork.renderTintedGlassBackdropBitmap(sampleTint, WidgetGlassStyle.FROSTED, WidgetKind.TEMP_WEATHER, vividTint = true)
    assertEquals(256, vividBackdrop.width)
    assertEquals(256, vividBackdrop.height)
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val heroTempBmp = WidgetVectorArtwork.renderHeroTempBitmap(ctx, "-14°", sampleTint)
    assertEquals(220, heroTempBmp.width)
    assertEquals(92, heroTempBmp.height)

    val codes = listOf(0 to true, 0 to false, 2 to true, 2 to false, 3 to true, 45 to true, 61 to true, 73 to false, 95 to true)
    codes.forEach { (code, isDay) ->
      val icon = WidgetVectorArtwork.renderWeatherGlassIconBitmap(code, isDay, sampleTint, sizePx = 84)
      assertEquals(84, icon.width)
      assertEquals(84, icon.height)
    }

    val compass = WidgetVectorArtwork.renderWindCompassBitmap(13.0, 270.0, sampleTint)
    val arc = WidgetVectorArtwork.renderHumidityArcBitmap(83, sampleTint)
    val spline = WidgetVectorArtwork.renderKpSplineBitmap(listOf(2.0, 3.3, 4.7, 3.0, 2.0), sampleTint)
    val moon = WidgetVectorArtwork.renderOrbitalMoonBitmap(0.47, 47, sampleTint)
    val curve = WidgetVectorArtwork.renderHourlyCurveBitmap(listOf(-4.0, -4.0, -5.0, -6.0), sampleTint)

    assertTrue(compass.width <= 220 && arc.width <= 160 && spline.width <= 240 && moon.width <= 200 && curve.width <= 240)
  }

  @Test
  fun `widget config screen selects from 29 glass tints and toggles vivid saturation`() {
    var saved: WidgetInstanceConfig? = null
    val city = com.example.data.model.CityLocation("Москва", 55.75, 37.62)
    composeTestRule.setContent {
      WeatherGlassTheme(darkTheme = true) {
        WidgetConfigScreen(
          kind = WidgetKind.TEMP_WEATHER,
          initialConfig = WidgetInstanceConfig(appWidgetId = 101, vividTint = false),
          activeCity = city,
          favorites = emptyList(),
          snapshot = WidgetSnapshot(cityName = "Москва", tempC = -4.0, weatherCode = 71, hasWeatherData = true),
          unit = TempUnit.CELSIUS,
          onCancel = {},
          onSave = { saved = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("widget_tint_arctic_blue").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("widget_cfg_vivid_switch").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("widget_glass_frosted").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("widget_cfg_save_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertNotNull(saved)
    assertEquals("arctic_blue", saved?.tintId)
    assertEquals(true, saved?.vividTint)
    assertEquals(WidgetGlassStyle.FROSTED, saved?.glassStyle)
  }

  @Test
  fun `widget gallery sheet follows two-step variant then 29 color picker and saturation toggle flow`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.setContent {
      WeatherGlassTheme(darkTheme = true) {
        WidgetGallerySheet(
          snapshot = WidgetSnapshot(cityName = "Брест", tempC = -4.0, weatherCode = 71, windKmh = 13.0, humidityPercent = 83, hasWeatherData = true),
          unit = TempUnit.CELSIUS,
          onDismiss = {},
        )
      }
    }

    // Step 1: pick one of the 6 widget variations first
    composeTestRule.onNodeWithTag("widget_variant_temp_weather").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // Step 2: 29-color glass tint picker + vivid saturation switch for that widget
    composeTestRule.onNodeWithTag("widget_tint_emerald_mist").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("widget_gallery_vivid_switch").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("emerald_mist", WidgetSnapshotStore.getDefaultTintIdForKind(context, WidgetKind.TEMP_WEATHER))
    assertEquals("emerald_mist", WidgetSnapshotStore.getDefaultTintId(context))
    assertTrue(WidgetSnapshotStore.getDefaultVividTintForKind(context, WidgetKind.TEMP_WEATHER))
    assertTrue(WidgetSnapshotStore.getDefaultVividTint(context))

    // Can return back to Step 1
    composeTestRule.onNodeWithTag("widget_step_back").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("widget_variant_moon_phase").assertExists()
  }

  @Test
  fun `widget pin callback persists vivid tint and tall 2x2 launcher cell renders square widget`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val receiver = WidgetPinCallbackReceiver()
    val pinIntent =
      Intent(context, WidgetPinCallbackReceiver::class.java).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 512)
        putExtra(WidgetPinCallbackReceiver.EXTRA_PIN_KIND, WidgetKind.TEMP_WEATHER.key)
        putExtra(WidgetPinCallbackReceiver.EXTRA_PIN_TINT_ID, "rose_quartz")
        putExtra(WidgetPinCallbackReceiver.EXTRA_PIN_STYLE, WidgetGlassStyle.FROSTED.key)
        putExtra(WidgetPinCallbackReceiver.EXTRA_PIN_VIVID, true)
      }
    receiver.onReceive(context, pinIntent)

    val loaded = WidgetSnapshotStore.getWidgetConfig(context, 512, WidgetKind.TEMP_WEATHER)
    assertEquals("rose_quartz", loaded.tintId)
    assertEquals(WidgetGlassStyle.FROSTED, loaded.glassStyle)
    assertTrue(loaded.vividTint)
    assertEquals(WidgetTapAction.REFRESH, loaded.tapAction)

    // Render TEMP_WEATHER under a tall 2x2 launcher grid cell (165.dp x 225.dp) to verify exact square rendering path
    val snap =
      WidgetSnapshot(
        cityName = "Брест",
        tempC = -4.0,
        weatherCode = 71,
        isDay = false,
        hourlySlots =
          listOf(
            WidgetHourSlot("Сейчас", -4.0, 71, 0, 0.2),
            WidgetHourSlot("04:00", -4.0, 71, 0, 0.1),
            WidgetHourSlot("05:00", -4.0, 71, 0, 0.1),
            WidgetHourSlot("06:00", -5.0, 3, 0, 0.0),
            WidgetHourSlot("07:00", -5.0, 3, 0, 0.0),
          ),
        hasWeatherData = true,
      )
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(androidx.compose.ui.unit.DpSize(165.dp, 225.dp))
      provideComposable {
        WeatherTempWidgetContent(context, loaded, snap, TempUnit.CELSIUS, isRefreshing = false)
      }
      onNode(hasContentDescriptionEqualTo("-4°")).assertExists()
      onAllNodes(glanceHasText("-4°")).assertCountEquals(3)
      onNode(glanceHasText("07:00")).assertExists()
    }

    val grayTint = findWidgetTint("smoky_graphite")
    val rubyTint = findWidgetTint("ruby_tint")
    assertTrue(android.graphics.Color.red(rubyTint.tintTopArgb) > android.graphics.Color.red(grayTint.tintTopArgb) + 40)
    assertTrue(android.graphics.Color.red(rubyTint.swatchArgb) > android.graphics.Color.red(grayTint.swatchArgb) + 40)

    val grayBmp =
      WidgetVectorArtwork.renderTintedGlassBackdropBitmap(
        grayTint,
        WidgetGlassStyle.SMOKY,
        WidgetKind.TEMP_WEATHER,
        120,
        120,
        vividTint = false,
      )
    val rubyBmp =
      WidgetVectorArtwork.renderTintedGlassBackdropBitmap(
        rubyTint,
        WidgetGlassStyle.FROSTED,
        WidgetKind.TEMP_WEATHER,
        120,
        120,
        vividTint = true,
      )
    assertEquals(120, grayBmp.width)
    assertEquals(120, rubyBmp.height)
  }

  @Test
  fun `model scoring ranks consistent ensemble models higher than outlier`() {
    val repo = com.example.data.repository.WeatherRepository()
    val single =
      mapOf(
        "ecmwf_ifs025" to
          com.example.data.remote.OpenMeteoResponse(
            hourly = com.example.data.remote.HourlyDto(temperature2m = listOf(-2.0, -1.0, 0.0)),
          )
      )
    assertEquals(mapOf("ecmwf_ifs025" to 100), repo.scoreModels(single))

    val multi =
      mapOf(
        "m1" to
          com.example.data.remote.OpenMeteoResponse(
            hourly = com.example.data.remote.HourlyDto(temperature2m = listOf(-2.0, -1.0, 0.0, 1.0)),
          ),
        "m2" to
          com.example.data.remote.OpenMeteoResponse(
            hourly = com.example.data.remote.HourlyDto(temperature2m = listOf(-2.0, -1.0, 0.0, 1.0)),
          ),
        "m3" to
          com.example.data.remote.OpenMeteoResponse(
            hourly = com.example.data.remote.HourlyDto(temperature2m = listOf(14.0, 15.0, 16.0, 17.0)),
          ),
      )
    val scores = repo.scoreModels(multi)
    assertEquals(scores["m1"], scores["m2"])
    assertTrue((scores["m1"] ?: 0) > (scores["m3"] ?: 100))
  }

  @Test
  fun `artwork and moon caches reuse bitmaps cleanly and snapshot store cache stays coherent`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tint = findWidgetTint("arctic_blue")

    val moon1 = MoonPhaseCalculator.renderMoonBitmap(0.47, sizePx = 96)
    val moon2 = MoonPhaseCalculator.renderMoonBitmap(0.47, sizePx = 96)
    assertSame(moon1, moon2)

    val bg1 = WidgetVectorArtwork.renderTintedGlassBackdropBitmap(tint, WidgetGlassStyle.FROSTED, WidgetKind.TEMP_WEATHER, 128, 128, vividTint = true)
    val bg2 = WidgetVectorArtwork.renderTintedGlassBackdropBitmap(tint, WidgetGlassStyle.FROSTED, WidgetKind.TEMP_WEATHER, 128, 128, vividTint = true)
    assertSame(bg1, bg2)

    val temp1 = WidgetVectorArtwork.renderHeroTempBitmap(context, "-4°", tint)
    val temp2 = WidgetVectorArtwork.renderHeroTempBitmap(context, "-4°", tint)
    assertSame(temp1, temp2)

    val rain1 = WidgetVectorArtwork.renderWeatherGlassIconBitmap(61, true, tint, 84)
    val rain2 = WidgetVectorArtwork.renderWeatherGlassIconBitmap(63, true, tint, 84)
    assertSame(rain1, rain2)

    val city = com.example.data.model.CityLocation("Сочи", 43.58, 39.72)
    WidgetSnapshotStore.saveActiveCity(context, city, TempUnit.FAHRENHEIT)
    assertEquals("Сочи", WidgetSnapshotStore.getActiveCity(context).name)
    assertEquals(TempUnit.FAHRENHEIT, WidgetSnapshotStore.getUnit(context))

    WidgetSnapshotStore.saveDefaultAppearanceForKind(context, WidgetKind.TEMP_WEATHER, WidgetGlassStyle.ULTRA_LIGHT, "ruby_tint", vividTint = true)
    WidgetSnapshotStore.saveWidgetConfig(
      context,
      WidgetInstanceConfig(appWidgetId = 777, glassStyle = WidgetGlassStyle.SMOKY, tintId = "arctic_blue", vividTint = false),
    )
    val cfgLoaded = WidgetSnapshotStore.getWidgetConfig(context, 777, WidgetKind.TEMP_WEATHER)
    assertEquals("arctic_blue", cfgLoaded.tintId)
    assertFalse(cfgLoaded.vividTint)

    WidgetSnapshotStore.deleteWidgetConfig(context, 777)
    val cfgReverted = WidgetSnapshotStore.getWidgetConfig(context, 777, WidgetKind.TEMP_WEATHER)
    assertEquals("ruby_tint", cfgReverted.tintId)
    assertTrue(cfgReverted.vividTint)
    assertEquals(WidgetGlassStyle.ULTRA_LIGHT, cfgReverted.glassStyle)
  }

  @Test
  fun `repository buildEvents cache clear and widget placed check work safely`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = com.example.data.repository.WeatherRepository()
    val ensemble =
      WeatherEnsemble(
        activeModels = listOf("ecmwf_ifs025"),
        modelScores = mapOf("ecmwf_ifs025" to 95),
        hours =
          listOf(
            HourlyForecast(
              isoTime = "2026-11-27T12:00",
              tempC = -6.0,
              apparentTempC = -10.0,
              humidity = 80.0,
              precipitationMm = 0.0,
              windSpeedKmh = 38.0,
              weatherCode = 73,
              isDay = 1,
              cloudCover = 85.0,
            )
          ),
        days = emptyList(),
        currentHourIndex = 0,
        updatedAtMillis = 1795811279516L,
      )
    val kp =
      com.example.data.model.KpForecastResult(
        maxKp = 5.5,
        peakTimeMillis = 1795811279516L,
        currentKp = 5.5,
        days = emptyList(),
      )
    val events = repo.buildEvents(ensemble, kp, TempUnit.CELSIUS)
    assertTrue(events.any { it.id == "wx_snow" })
    assertTrue(events.any { it.id == "wx_wind" })
    assertTrue(events.any { it.id == "wx_frost" })
    assertTrue(events.any { it.id == "kp_storm" })
    assertTrue(events.any { it.id == "moon_full" })

    com.example.data.repository.WeatherRepository.clearInMemoryCaches()
    assertFalse(com.example.widgets.WidgetSyncScheduler.hasAnyPlacedWidgets(context))
    com.example.widgets.WidgetSyncScheduler.cancelPeriodicSyncIfNoWidgets(context)
  }

  @Test
  fun `first launch city settings and forecast cache persist cleanly across restarts`() =
    kotlinx.coroutines.runBlocking {
      val app = ApplicationProvider.getApplicationContext<android.app.Application>()
      val store1 = com.example.data.repository.SettingsStore(app)
      val city = com.example.data.model.CityLocation("Брест", 52.097, 23.734)

      store1.updateCity(city, markSet = true)
      store1.updateUnit(TempUnit.FAHRENHEIT)
      store1.updateFavorites(listOf(city))
      store1.markTutorialSeen()
      store1.saveNotificationSetup(
        frostEnabled = true,
        frostThresholdC = -8,
        stormEnabled = true,
        stormThresholdKp = 6,
        dailyEnabled = true,
        dailyHour = 7,
        dailyMinute = 30,
      )

      val sampleEnsemble =
        WeatherEnsemble(
          activeModels = listOf("ecmwf_ifs025"),
          modelScores = mapOf("ecmwf_ifs025" to 96),
          hours =
            listOf(
              HourlyForecast(
                isoTime = "2026-11-27T12:00",
                tempC = -3.0,
                apparentTempC = -7.0,
                humidity = 84.0,
                precipitationMm = 0.0,
                windSpeedKmh = 14.0,
                weatherCode = 2,
                isDay = 1,
                cloudCover = 60.0,
              )
            ),
          days =
            listOf(
              DailyForecast(
                isoDate = "2026-11-27",
                tempMaxC = -1.0,
                tempMinC = -5.0,
                precipitationMm = 0.0,
                windMaxKmh = 18.0,
                weatherCode = 2,
                uvIndexMax = 1.0,
                sunriseIso = "2026-11-27T08:25",
                sunsetIso = "2026-11-27T16:02",
                byModel = emptyList(),
              )
            ),
          currentHourIndex = 0,
          updatedAtMillis = System.currentTimeMillis(),
          utcOffsetSeconds = 10800,
        )
      val sampleKp =
        com.example.data.model.KpForecastResult(
          maxKp = 5.3,
          peakTimeMillis = System.currentTimeMillis(),
          currentKp = 4.7,
          days = listOf(com.example.data.model.KpDayForecast("2026-11-27", System.currentTimeMillis(), 5.3)),
        )
      com.example.data.repository.WeatherDiskCache.saveEnsemble(app, city, sampleEnsemble)
      com.example.data.repository.WeatherDiskCache.saveKpForecast(app, sampleKp)

      // Simulate cold app restart with fresh SettingsStore + WeatherViewModel
      val store2 = com.example.data.repository.SettingsStore(app)
      val syncRead = store2.readCachedSync()
      assertTrue(syncRead.citySet)
      assertEquals("Брест", syncRead.city.name)
      assertEquals(TempUnit.FAHRENHEIT, syncRead.unit)
      assertTrue(syncRead.tutorialSeen)
      assertTrue(syncRead.notificationSetupDone)
      assertEquals(1, syncRead.favorites.size)

      val vm = com.example.ui.viewmodel.WeatherViewModel(app)
      val initialUi = vm.uiState.value
      assertFalse(initialUi.showCityPicker)
      assertFalse(initialUi.cityPickerForced)
      assertEquals("Брест", initialUi.settings.city.name)
      assertTrue(initialUi.weatherState is WeatherUiState.Success)
      assertTrue(initialUi.kpState is com.example.ui.viewmodel.KpUiState.Success)

      com.example.data.repository.WeatherDiskCache.clear(app)
    }

  @Test
  fun `usno moon phases parser and upcoming event advance lead days with daily countdown work`() {
    val usnoJson = """
      {
        "apiversion": "4.0.1",
        "phasedata": [
          {"phase": "Full Moon", "year": 2026, "month": 8, "day": 10, "time": "05:12"},
          {"phase": "Last Quarter", "year": 2026, "month": 8, "day": 17, "time": "12:00"},
          {"phase": "New Moon", "year": 2026, "month": 8, "day": 25, "time": "18:45"}
        ]
      }
    """.trimIndent()

    val moonPhases = com.example.data.repository.WeatherRepository.parseUsnoMoonPhasesJson(usnoJson)
    assertEquals(3, moonPhases.size)
    assertEquals("Full Moon", moonPhases[0].phaseType)
    assertEquals("2026-08-10", moonPhases[0].isoDate)
    assertTrue(moonPhases[0].isFromApi)

    // 2026-08-08: 2 days before USNO Full Moon (2026-08-10), 4 days before NASA Total Solar Eclipse (2026-08-12),
    // 4 days before Perseids meteor shower (2026-08-12), and 3 days before forecast storm (2026-08-11)
    val tz = java.util.TimeZone.getTimeZone("UTC")
    val cal = java.util.Calendar.getInstance(tz).apply {
      set(2026, java.util.Calendar.AUGUST, 8, 9, 0, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val today = "2026-08-08"
    val nextDay = "2026-08-09"
    val kp =
      com.example.data.model.KpForecastResult(
        maxKp = 6.0,
        peakTimeMillis = cal.timeInMillis + 3 * 86_400_000L,
        currentKp = 3.0,
        days =
          listOf(
            com.example.data.model.KpDayForecast("2026-08-08", cal.timeInMillis, 3.0),
            com.example.data.model.KpDayForecast("2026-08-11", cal.timeInMillis + 3 * 86_400_000L, 6.0),
          ),
      )

    // With leadDays = 2: only Full Moon (2 days away) should trigger; storm (3d), eclipse (4d), meteor (4d) are out of range
    val lead2Settings =
      UserSettings(
        notificationSetupDone = true,
        eventLeadDays = 2,
        dailyCountdownEnabled = false,
      )
    val lead2Alerts =
      com.example.notifications.NotificationContentBuilder.evaluateUpcomingEvents(
        kpForecast = kp,
        moonPhases = moonPhases,
        settings = lead2Settings,
        todayIso = today,
        nowMillis = cal.timeInMillis,
      )
    assertEquals(1, lead2Alerts.size)
    assertTrue(lead2Alerts[0].title.contains("Полнолуние"))
    assertTrue(lead2Alerts[0].body.contains("USNO"))

    // With leadDays = 5 & dailyCountdownEnabled = false: all 4 event classes trigger once
    val lead5Settings =
      UserSettings(
        notificationSetupDone = true,
        eventLeadDays = 5,
        dailyCountdownEnabled = false,
      )
    val allFour =
      com.example.notifications.NotificationContentBuilder.evaluateUpcomingEvents(
        kpForecast = kp,
        moonPhases = moonPhases,
        settings = lead5Settings,
        todayIso = today,
        nowMillis = cal.timeInMillis,
      )
    assertEquals(4, allFour.size)

    // Recording sent alerts blocks re-firing on next day when dailyCountdownEnabled = false
    val sentMap = allFour.associate { it.eventKey to today }
    val suppressedNextDay =
      com.example.notifications.NotificationContentBuilder.evaluateUpcomingEvents(
        kpForecast = kp,
        moonPhases = moonPhases,
        settings = lead5Settings.copy(sentEventAlerts = sentMap),
        todayIso = nextDay,
        nowMillis = cal.timeInMillis + 86_400_000L,
      )
    assertEquals(0, suppressedNextDay.size)

    // With dailyCountdownEnabled = true: same-day is suppressed, next-day fires with updated countdown
    val sameDayCountdown =
      com.example.notifications.NotificationContentBuilder.evaluateUpcomingEvents(
        kpForecast = kp,
        moonPhases = moonPhases,
        settings = lead5Settings.copy(dailyCountdownEnabled = true, sentEventAlerts = sentMap),
        todayIso = today,
        nowMillis = cal.timeInMillis,
      )
    assertEquals(0, sameDayCountdown.size)

    val nextDayCountdown =
      com.example.notifications.NotificationContentBuilder.evaluateUpcomingEvents(
        kpForecast = kp,
        moonPhases = moonPhases,
        settings = lead5Settings.copy(dailyCountdownEnabled = true, sentEventAlerts = sentMap),
        todayIso = nextDay,
        nowMillis = cal.timeInMillis + 86_400_000L,
      )
    assertEquals(4, nextDayCountdown.size)
    assertTrue(nextDayCountdown.any { it.title.contains("завтра") })
  }

  @Test
  fun `widgets render honest empty state without fabricated numbers when no api data cached`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cfg = WidgetInstanceConfig(appWidgetId = 303, glassStyle = WidgetGlassStyle.SMOKY)
    val emptySnap = WidgetSnapshot(cityName = "Омск", hasWeatherData = false, hasKpData = false)
    val sampleTint = findWidgetTint("arctic_blue")

    // No fake slots or curves
    assertTrue(com.example.widgets.fallbackHourlySlots(emptySnap).isEmpty())
    val emptyCompass = WidgetVectorArtwork.renderWindCompassBitmap(null, null, sampleTint)
    val emptySpline = WidgetVectorArtwork.renderKpSplineBitmap(emptyList(), sampleTint)
    val emptyCurve = WidgetVectorArtwork.renderHourlyCurveBitmap(emptyList(), sampleTint)
    assertTrue(emptyCompass.width > 0 && emptySpline.width > 0 && emptyCurve.width > 0)

    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(WidgetSizing.SIZE_2x2)
      provideComposable {
        WeatherTempWidgetContent(context, cfg, emptySnap, TempUnit.CELSIUS, isRefreshing = false)
      }
      onNode(hasContentDescriptionEqualTo("–")).assertExists()
      onNode(glanceHasText("Нажмите для обновления")).assertExists()
    }

    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(WidgetSizing.SIZE_2x2)
      provideComposable {
        MagneticStormWidgetContent(context, cfg, emptySnap, isRefreshing = false)
      }
      onNode(glanceHasText("Kp –")).assertExists()
      onNode(glanceHasText("Ожидание NOAA")).assertExists()
    }
  }

  @Test
  fun `overcast cloudy fog and null scenes hide sun and emit cloudy event`() {
    val overcastByCode =
      com.example.ui.components.resolveWeatherSceneFlags(
        weatherCode = 3,
        isNight = false,
        cloudCover = 20.0,
        windKmh = 10.0,
        weatherFxEnabled = true,
        forceSnow = false,
        forceRain = false,
      )
    assertTrue(overcastByCode.isOvercast)
    assertTrue(overcastByCode.showClouds)
    assertFalse(overcastByCode.showSun)

    val overcastByCover =
      com.example.ui.components.resolveWeatherSceneFlags(
        weatherCode = 2,
        isNight = false,
        cloudCover = 75.0,
        windKmh = 10.0,
        weatherFxEnabled = true,
        forceSnow = false,
        forceRain = false,
      )
    assertTrue(overcastByCover.isOvercast)
    assertTrue(overcastByCover.showClouds)
    assertFalse(overcastByCover.showSun)

    val fogFlags =
      com.example.ui.components.resolveWeatherSceneFlags(
        weatherCode = 45,
        isNight = false,
        cloudCover = 40.0,
        windKmh = 10.0,
        weatherFxEnabled = true,
        forceSnow = false,
        forceRain = false,
      )
    assertTrue(fogFlags.showFog)
    assertTrue(fogFlags.showClouds)
    assertFalse(fogFlags.showSun)

    val nullFlags =
      com.example.ui.components.resolveWeatherSceneFlags(
        weatherCode = null,
        isNight = false,
        cloudCover = null,
        windKmh = 10.0,
        weatherFxEnabled = true,
        forceSnow = false,
        forceRain = false,
      )
    assertFalse(nullFlags.showSun)

    val sunnyFlags =
      com.example.ui.components.resolveWeatherSceneFlags(
        weatherCode = 0,
        isNight = false,
        cloudCover = 10.0,
        windKmh = 10.0,
        weatherFxEnabled = true,
        forceSnow = false,
        forceRain = false,
      )
    assertTrue(sunnyFlags.showSun)
    assertFalse(sunnyFlags.isOvercast)

    val partlyCloudyFlags =
      com.example.ui.components.resolveWeatherSceneFlags(
        weatherCode = 2,
        isNight = false,
        cloudCover = 45.0,
        windKmh = 10.0,
        weatherFxEnabled = true,
        forceSnow = false,
        forceRain = false,
      )
    assertTrue(partlyCloudyFlags.showSun)
    assertTrue(partlyCloudyFlags.showClouds)

    val repo = com.example.data.repository.WeatherRepository()
    val ensembleOvercastNullCover =
      WeatherEnsemble(
        activeModels = listOf("ecmwf_ifs025"),
        modelScores = mapOf("ecmwf_ifs025" to 95),
        hours =
          listOf(
            HourlyForecast(
              isoTime = "2026-11-28T13:00",
              tempC = 2.0,
              apparentTempC = 0.0,
              humidity = 80.0,
              precipitationMm = 0.0,
              windSpeedKmh = 11.0,
              weatherCode = 3,
              isDay = 1,
              cloudCover = null,
            )
          ),
        days = emptyList(),
        currentHourIndex = 0,
        updatedAtMillis = 1795811279516L,
      )
    val eventsOvercast = repo.buildEvents(ensembleOvercastNullCover, kpForecast = null, unit = TempUnit.CELSIUS)
    val cloudEvent = eventsOvercast.firstOrNull { it.id == "wx_clouds" }
    assertNotNull(cloudEvent)
    assertEquals("Облачно", cloudEvent?.title)

    val ensembleCloudCover =
      ensembleOvercastNullCover.copy(
        hours =
          listOf(
            ensembleOvercastNullCover.hours[0].copy(weatherCode = 1, cloudCover = 55.0)
          )
      )
    val eventsCover = repo.buildEvents(ensembleCloudCover, kpForecast = null, unit = TempUnit.CELSIUS)
    assertNotNull(eventsCover.firstOrNull { it.id == "wx_clouds" })
  }

  @Test
  fun `model scoring aligns by iso timestamp across offset model arrays`() {
    val repo = com.example.data.repository.WeatherRepository()
    val modelA =
      com.example.data.remote.OpenMeteoResponse(
        hourly =
          com.example.data.remote.HourlyDto(
            time = listOf("2026-11-28T12:00", "2026-11-28T13:00"),
            temperature2m = listOf(4.0, 5.0),
          )
      )
    // Shifted by 1 hour at the front, matching temperatures on matching ISO times
    val modelB =
      com.example.data.remote.OpenMeteoResponse(
        hourly =
          com.example.data.remote.HourlyDto(
            time = listOf("2026-11-28T11:00", "2026-11-28T12:00", "2026-11-28T13:00"),
            temperature2m = listOf(2.0, 4.0, 5.0),
          )
      )
    // Strong outlier on overlapping timestamps
    val modelC =
      com.example.data.remote.OpenMeteoResponse(
        hourly =
          com.example.data.remote.HourlyDto(
            time = listOf("2026-11-28T12:00", "2026-11-28T13:00"),
            temperature2m = listOf(18.0, 19.0),
          )
      )
    val scores =
      repo.scoreModels(
        mapOf("a" to modelA, "b" to modelB, "c" to modelC)
      )
    assertTrue((scores["a"] ?: 0) > (scores["c"] ?: 0))
    assertTrue((scores["b"] ?: 0) > (scores["c"] ?: 0))
  }

  @Test
  fun `widget snapshot store isolates uncached custom city and disk cache keeps multiple cities`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cityA = com.example.data.model.CityLocation("Москва", 55.75, 37.62)
    val cityB = com.example.data.model.CityLocation("Казань", 55.79, 49.12)
    val snapA = WidgetSnapshot(cityName = "Москва", latitude = 55.75, longitude = 37.62, tempC = 7.0, hasWeatherData = true)

    WidgetSnapshotStore.saveActiveCity(context, cityA, TempUnit.CELSIUS)
    WidgetSnapshotStore.saveSnapshot(context, cityA, snapA)
    WidgetSnapshotStore.saveWidgetConfig(
      context,
      WidgetInstanceConfig(appWidgetId = 777, customCity = cityB),
    )

    val (_, customSnap) = WidgetSnapshotStore.getSnapshotForWidget(context, 777)
    assertEquals("Казань", customSnap.cityName)
    assertFalse(customSnap.hasWeatherData)
    assertEquals(null, customSnap.tempC)

    val ensA =
      WeatherEnsemble(
        activeModels = listOf("ecmwf_ifs025"),
        modelScores = mapOf("ecmwf_ifs025" to 92),
        hours =
          listOf(
            HourlyForecast(
              isoTime = "2026-11-28T12:00",
              tempC = 1.0,
              apparentTempC = 0.0,
              humidity = 70.0,
              precipitationMm = 0.0,
              windSpeedKmh = 10.0,
              weatherCode = 1,
              isDay = 1,
              cloudCover = 20.0,
            )
          ),
        days = emptyList(),
        currentHourIndex = 0,
        updatedAtMillis = System.currentTimeMillis(),
      )
    val ensB =
      ensA.copy(
        hours = listOf(ensA.hours[0].copy(tempC = -5.0)),
      )
    com.example.data.repository.WeatherDiskCache.saveEnsemble(context, cityA, ensA)
    com.example.data.repository.WeatherDiskCache.saveEnsemble(context, cityB, ensB)

    val loadedA = com.example.data.repository.WeatherDiskCache.loadEnsemble(context, cityA)
    val loadedB = com.example.data.repository.WeatherDiskCache.loadEnsemble(context, cityB)
    assertNotNull(loadedA)
    assertNotNull(loadedB)
    assertEquals(1.0, loadedA!!.hours[0].tempC!!, 0.01)
    assertEquals(-5.0, loadedB!!.hours[0].tempC!!, 0.01)
  }

  @Test
  fun `github release parser and version comparator validate apk assets and https urls`() {
    assertTrue(com.example.update.AppUpdateChecker.isValidRepoSlug("owner-1/weather_app.2"))
    assertFalse(com.example.update.AppUpdateChecker.isValidRepoSlug(""))
    assertFalse(com.example.update.AppUpdateChecker.isValidRepoSlug("invalid_repo"))
    assertFalse(com.example.update.AppUpdateChecker.isValidRepoSlug("a/b/c"))

    assertTrue(com.example.update.AppUpdateChecker.isRemoteVersionNewer("v1.0.1", "1.0.0"))
    assertTrue(com.example.update.AppUpdateChecker.isRemoteVersionNewer("1.2", "1.0.9"))
    assertFalse(com.example.update.AppUpdateChecker.isRemoteVersionNewer("v1.0", "1.0.0"))
    assertFalse(com.example.update.AppUpdateChecker.isRemoteVersionNewer("0.9.9", "1.0.0"))

    val releaseJson =
      """
      {
        "tag_name": "v1.0.2",
        "draft": false,
        "prerelease": false,
        "html_url": "https://github.com/user/repo/releases/tag/v1.0.2",
        "body": "Исправлены облака и ускорен рендер.",
        "assets": [
          {
            "name": "version.json",
            "browser_download_url": "https://github.com/user/repo/releases/download/v1.0.2/version.json"
          },
          {
            "name": "app-v1.0.2.apk",
            "browser_download_url": "https://github.com/user/repo/releases/download/v1.0.2/app-v1.0.2.apk"
          }
        ]
      }
      """.trimIndent()
    val parsed = com.example.update.AppUpdateChecker.parseGitHubReleaseJson(releaseJson)
    assertNotNull(parsed)
    assertEquals("v1.0.2", parsed?.tagName)
    assertEquals("1.0.2", parsed?.versionName)
    assertEquals("https://github.com/user/repo/releases/download/v1.0.2/app-v1.0.2.apk", parsed?.downloadUrl)

    val draftJson =
      """
      {
        "tag_name": "v1.0.3",
        "draft": true,
        "html_url": "https://github.com/user/repo/releases/tag/v1.0.3"
      }
      """.trimIndent()
    assertEquals(null, com.example.update.AppUpdateChecker.parseGitHubReleaseJson(draftJson))

    val versionJson =
      "\uFEFF" +
        """
        {
          "versionName": "1.0.5",
          "versionCode": 6,
          "changelog": "Обновление через файл version.json"
        }
        """.trimIndent()
    val parsedFile = com.example.update.AppUpdateChecker.parseVersionJson(versionJson, "user/repo")
    assertNotNull(parsedFile)
    assertEquals("v1.0.5", parsedFile?.tagName)
    assertEquals("1.0.5", parsedFile?.versionName)
    assertEquals(6, parsedFile?.versionCode)
    assertEquals("https://github.com/user/repo", parsedFile?.releasePageUrl)

    assertTrue(com.example.update.AppUpdateChecker.isRemoteVersionNewer("release-1.0.2", "1.0.0"))
    assertTrue(com.example.update.AppUpdateChecker.isRemoteVersionNewer("v1.0.3-beta", "1.0.2"))
    assertTrue(
      com.example.update.AppUpdateChecker.isRemoteVersionNewer(
        remoteTagOrVersion = "1.0.0",
        currentVersion = "1.0.0",
        remoteVersionCode = 2,
        currentVersionCode = 1,
      )
    )

    val releasesArrayJson =
      """
      [
        {
          "tag_name": "v1.0.1",
          "draft": false,
          "prerelease": true,
          "html_url": "https://github.com/user/repo/releases/tag/v1.0.1",
          "body": "Предрелизный патч"
        }
      ]
      """.trimIndent()
    val parsedPre = com.example.update.AppUpdateChecker.parseGitHubReleasesArrayJson(releasesArrayJson)
    assertEquals("1.0.1", parsedPre?.versionName)

    val tagsJson = """[{"name":"v1.0.0"},{"name":"v1.0.4"}]"""
    val parsedTag = com.example.update.AppUpdateChecker.parseGitHubTagsArrayJson(tagsJson, "user/repo")
    assertEquals("1.0.4", parsedTag?.versionName)
    assertEquals("https://github.com/user/repo/releases/tag/v1.0.4", parsedTag?.releasePageUrl)

    val parsedRedirect =
      com.example.update.AppUpdateChecker.parseReleaseRedirectUrl(
        "https://github.com/user/repo/releases/tag/v1.2.0",
        "user/repo",
      )
    assertEquals("1.2.0", parsedRedirect?.versionName)
  }

  @Test
  fun `settings update card triggers manual check without exposing app brand text`() {
    var checkClicks = 0
    val state = AppUiState(settings = UserSettings(notificationSetupDone = true))
    composeTestRule.setContent {
      WeatherGlassTheme {
        com.example.ui.screens.SettingsScreen(
          uiState = state,
          onOpenCityPicker = {},
          onSelectTheme = {},
          onSelectUnit = {},
          onSelectSnowMode = {},
          onToggleWeatherFx = {},
          onCheckUpdates = { checkClicks++ },
          onToggleModel = { _, _ -> },
          onShowTutorial = {},
          onShedSnow = {},
        )
      }
    }

    composeTestRule
      .onNode(hasScrollAction())
      .performScrollToNode(androidx.compose.ui.test.hasTestTag("check_updates_button"))
    composeTestRule.onNodeWithTag("check_updates_button").performClick()
    assertEquals(1, checkClicks)
    assertEquals(0, composeTestRule.onAllNodesWithText("Flex Weather", substring = true).fetchSemanticsNodes().size)
  }

  @Test
  fun `update dialog displays release details and triggers repository open or later`() {
    var downloaded = 0
    var dismissed = 0
    val sampleRelease =
      com.example.update.AppReleaseInfo(
        tagName = "v1.1.0",
        versionName = "1.1.0",
        changelog = "Новые виджеты и исправления.",
        downloadUrl = "https://github.com/user/repo/releases/download/v1.1.0/app.apk",
        releasePageUrl = "https://github.com/user/repo/releases/tag/v1.1.0",
      )
    composeTestRule.setContent {
      WeatherGlassTheme {
        com.example.ui.screens.UpdateAvailableDialog(
          release = sampleRelease,
          currentVersion = "1.0.0",
          onDownload = { downloaded++ },
          onDismiss = { dismissed++ },
        )
      }
    }

    composeTestRule.onNodeWithTag("update_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("Обновите приложение").assertIsDisplayed()
    composeTestRule.onNodeWithText("Перейти в репозиторий").assertIsDisplayed()
    composeTestRule.onNodeWithText("Позже").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_download_button").performClick()
    composeTestRule.onNodeWithTag("update_later_button").performClick()
    assertEquals(1, downloaded)
    assertEquals(1, dismissed)
  }

  @Test
  fun `events screen cards and bottom bar scroll cleanly with synchronized backdrop state`() {
    var clickedEventId = ""
    val listState = androidx.compose.foundation.lazy.LazyListState()
    val events =
      List(5) { idx ->
        com.example.data.model.WeatherEventItem(
          id = "ev_$idx",
          emoji = "🌕",
          title = "Событие $idx",
          subtitle = "Описание $idx",
          detail = "Подробности события $idx",
          dateMillis = 1_795_824_000_000L + idx * 86_400_000L,
        )
      }
    val state =
      AppUiState(
        activeTab = MainTab.EVENTS,
        events = events,
        settings = UserSettings(notificationSetupDone = true),
      )

    composeTestRule.setContent {
      WeatherGlassTheme(darkTheme = true) {
        androidx.compose.foundation.layout.Box(
          modifier = androidx.compose.ui.Modifier.fillMaxSize(),
        ) {
          com.example.ui.screens.EventsScreen(
            uiState = state,
            onEventClick = { clickedEventId = it.id },
            onShedSnow = {},
            listState = listState,
          )
          LiquidBottomBar(
            activeTab = state.activeTab,
            onSelectTab = {},
            modifier = androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
            activeListState = listState,
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("event_card_ev_0").performClick()
    assertEquals("ev_0", clickedEventId)

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasTestTag("event_card_ev_4"))
    composeTestRule.onNodeWithTag("event_card_ev_4").performClick()
    assertEquals("ev_4", clickedEventId)
  }
}
