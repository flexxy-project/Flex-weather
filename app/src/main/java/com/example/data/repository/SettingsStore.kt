package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CityLocation
import com.example.data.model.DEFAULT_CITY
import com.example.data.model.DEFAULT_MODELS
import com.example.data.model.SnowMode
import com.example.data.model.TempUnit
import com.example.data.model.ThemePreference
import com.example.data.model.UserSettings
import com.example.data.model.WEATHER_PROVIDERS
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "weather_glass_prefs")

class SettingsStore(private val context: Context) {

  private val syncPrefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)

  private object Keys {
    val CITY_NAME = stringPreferencesKey("city_name")
    val CITY_LAT = doublePreferencesKey("city_lat")
    val CITY_LON = doublePreferencesKey("city_lon")
    val CITY_SET = booleanPreferencesKey("city_set")
    val UNIT = stringPreferencesKey("unit")
    val THEME = stringPreferencesKey("theme")
    val SNOW_MODE = stringPreferencesKey("snow_mode")
    val WEATHER_FX = booleanPreferencesKey("weather_fx")
    val SOUNDS_ENABLED = booleanPreferencesKey("sounds_enabled")
    val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    val MODELS_JSON = stringPreferencesKey("models_json")
    val FAVORITES_JSON = stringPreferencesKey("favorites_json")
    val TUTORIAL_SEEN = booleanPreferencesKey("tutorial_seen")
    val NOTIFICATION_SETUP_DONE = booleanPreferencesKey("notification_setup_done")
    val FROST_ALERT_ENABLED = booleanPreferencesKey("frost_alert_enabled")
    val FROST_THRESHOLD_C = intPreferencesKey("frost_threshold_c")
    val STORM_ALERT_ENABLED = booleanPreferencesKey("storm_alert_enabled")
    val STORM_THRESHOLD_KP = intPreferencesKey("storm_threshold_kp")
    val MOON_PHASE_ALERT_ENABLED = booleanPreferencesKey("moon_phase_alert_enabled")
    val ECLIPSE_ALERT_ENABLED = booleanPreferencesKey("eclipse_alert_enabled")
    val METEOR_ALERT_ENABLED = booleanPreferencesKey("meteor_alert_enabled")
    val EVENT_LEAD_DAYS = intPreferencesKey("event_lead_days")
    val DAILY_COUNTDOWN_ENABLED = booleanPreferencesKey("daily_countdown_enabled")
    val DAILY_REPORT_ENABLED = booleanPreferencesKey("daily_report_enabled")
    val DAILY_REPORT_HOUR = intPreferencesKey("daily_report_hour")
    val DAILY_REPORT_MINUTE = intPreferencesKey("daily_report_minute")
    val LAST_FROST_ALERT_DATE = stringPreferencesKey("last_frost_alert_date")
    val LAST_FROST_VARIANT_INDEX = intPreferencesKey("last_frost_variant_index")
    val LAST_STORM_ALERT_DATE = stringPreferencesKey("last_storm_alert_date")
    val LAST_DAILY_REPORT_DATE = stringPreferencesKey("last_daily_report_date")
    val SENT_EVENT_ALERTS_JSON = stringPreferencesKey("sent_event_alerts_json")
  }

  private val validModels = WEATHER_PROVIDERS.map { it.id }.toSet()

  fun readCachedSync(): UserSettings {
    val cityName = syncPrefs.getString(Keys.CITY_NAME.name, null) ?: DEFAULT_CITY.name
    val cityLat = syncPrefs.getString(Keys.CITY_LAT.name, null)?.toDoubleOrNull() ?: DEFAULT_CITY.latitude
    val cityLon = syncPrefs.getString(Keys.CITY_LON.name, null)?.toDoubleOrNull() ?: DEFAULT_CITY.longitude
    val models =
      parseStringList(syncPrefs.getString(Keys.MODELS_JSON.name, null))
        .filter { it in validModels }
        .ifEmpty { DEFAULT_MODELS }

    return UserSettings(
      city = CityLocation(cityName, cityLat, cityLon),
      citySet = syncPrefs.getBoolean(Keys.CITY_SET.name, false),
      unit = TempUnit.fromKey(syncPrefs.getString(Keys.UNIT.name, null)),
      theme = ThemePreference.fromKey(syncPrefs.getString(Keys.THEME.name, null)),
      snowMode = syncPrefs.getString(Keys.SNOW_MODE.name, null)?.let { SnowMode.fromKey(it) } ?: SnowMode.ALWAYS,
      weatherFxEnabled = syncPrefs.getBoolean(Keys.WEATHER_FX.name, true),
      soundsEnabled = syncPrefs.getBoolean(Keys.SOUNDS_ENABLED.name, true),
      hapticsEnabled = syncPrefs.getBoolean(Keys.HAPTICS_ENABLED.name, true),
      selectedModels = models,
      favorites = parseFavorites(syncPrefs.getString(Keys.FAVORITES_JSON.name, null)),
      tutorialSeen = syncPrefs.getBoolean(Keys.TUTORIAL_SEEN.name, false),
      notificationSetupDone = syncPrefs.getBoolean(Keys.NOTIFICATION_SETUP_DONE.name, false),
      frostAlertEnabled = syncPrefs.getBoolean(Keys.FROST_ALERT_ENABLED.name, true),
      frostThresholdC = syncPrefs.getInt(Keys.FROST_THRESHOLD_C.name, -5).coerceIn(-30, 5),
      stormAlertEnabled = syncPrefs.getBoolean(Keys.STORM_ALERT_ENABLED.name, true),
      stormThresholdKp = syncPrefs.getInt(Keys.STORM_THRESHOLD_KP.name, 5).coerceIn(4, 8),
      moonPhaseAlertEnabled = syncPrefs.getBoolean(Keys.MOON_PHASE_ALERT_ENABLED.name, true),
      eclipseAlertEnabled = syncPrefs.getBoolean(Keys.ECLIPSE_ALERT_ENABLED.name, true),
      meteorAlertEnabled = syncPrefs.getBoolean(Keys.METEOR_ALERT_ENABLED.name, true),
      eventLeadDays = syncPrefs.getInt(Keys.EVENT_LEAD_DAYS.name, 3).coerceIn(1, 7),
      dailyCountdownEnabled = syncPrefs.getBoolean(Keys.DAILY_COUNTDOWN_ENABLED.name, false),
      dailyReportEnabled = syncPrefs.getBoolean(Keys.DAILY_REPORT_ENABLED.name, true),
      dailyReportHour = syncPrefs.getInt(Keys.DAILY_REPORT_HOUR.name, 8).coerceIn(0, 23),
      dailyReportMinute = syncPrefs.getInt(Keys.DAILY_REPORT_MINUTE.name, 0).coerceIn(0, 59),
      lastFrostAlertDate = syncPrefs.getString(Keys.LAST_FROST_ALERT_DATE.name, null).orEmpty(),
      lastFrostVariantIndex = syncPrefs.getInt(Keys.LAST_FROST_VARIANT_INDEX.name, -1),
      lastStormAlertDate = syncPrefs.getString(Keys.LAST_STORM_ALERT_DATE.name, null).orEmpty(),
      lastDailyReportDate = syncPrefs.getString(Keys.LAST_DAILY_REPORT_DATE.name, null).orEmpty(),
      sentEventAlerts = parseStringMap(syncPrefs.getString(Keys.SENT_EVENT_ALERTS_JSON.name, null)),
    )
  }

  val settingsFlow: Flow<UserSettings> =
    context.dataStore.data.map { prefs ->
      val syncSnapshot = readCachedSync()
      val dsCitySet = prefs[Keys.CITY_SET]
      if (dsCitySet == null && syncSnapshot.citySet) {
        // Recover immediately from synchronous mirror if DataStore missed a flush
        return@map syncSnapshot
      }
      val resolved = mapFromDataStore(prefs)
      if (resolved.citySet && !syncPrefs.getBoolean(Keys.CITY_SET.name, false)) {
        mirrorAllToSyncPrefs(resolved)
      }
      resolved
    }

  private fun mapFromDataStore(prefs: Preferences): UserSettings {
    val cityName = prefs[Keys.CITY_NAME] ?: DEFAULT_CITY.name
    val cityLat = prefs[Keys.CITY_LAT] ?: DEFAULT_CITY.latitude
    val cityLon = prefs[Keys.CITY_LON] ?: DEFAULT_CITY.longitude
    val models =
      parseStringList(prefs[Keys.MODELS_JSON])
        .filter { it in validModels }
        .ifEmpty { DEFAULT_MODELS }

    return UserSettings(
      city = CityLocation(cityName, cityLat, cityLon),
      citySet = prefs[Keys.CITY_SET] ?: false,
      unit = TempUnit.fromKey(prefs[Keys.UNIT]),
      theme = ThemePreference.fromKey(prefs[Keys.THEME]),
      snowMode = prefs[Keys.SNOW_MODE]?.let { SnowMode.fromKey(it) } ?: SnowMode.ALWAYS,
      weatherFxEnabled = prefs[Keys.WEATHER_FX] ?: true,
      soundsEnabled = prefs[Keys.SOUNDS_ENABLED] ?: true,
      hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
      selectedModels = models,
      favorites = parseFavorites(prefs[Keys.FAVORITES_JSON]),
      tutorialSeen = prefs[Keys.TUTORIAL_SEEN] ?: false,
      notificationSetupDone = prefs[Keys.NOTIFICATION_SETUP_DONE] ?: false,
      frostAlertEnabled = prefs[Keys.FROST_ALERT_ENABLED] ?: true,
      frostThresholdC = (prefs[Keys.FROST_THRESHOLD_C] ?: -5).coerceIn(-30, 5),
      stormAlertEnabled = prefs[Keys.STORM_ALERT_ENABLED] ?: true,
      stormThresholdKp = (prefs[Keys.STORM_THRESHOLD_KP] ?: 5).coerceIn(4, 8),
      moonPhaseAlertEnabled = prefs[Keys.MOON_PHASE_ALERT_ENABLED] ?: true,
      eclipseAlertEnabled = prefs[Keys.ECLIPSE_ALERT_ENABLED] ?: true,
      meteorAlertEnabled = prefs[Keys.METEOR_ALERT_ENABLED] ?: true,
      eventLeadDays = (prefs[Keys.EVENT_LEAD_DAYS] ?: 3).coerceIn(1, 7),
      dailyCountdownEnabled = prefs[Keys.DAILY_COUNTDOWN_ENABLED] ?: false,
      dailyReportEnabled = prefs[Keys.DAILY_REPORT_ENABLED] ?: true,
      dailyReportHour = (prefs[Keys.DAILY_REPORT_HOUR] ?: 8).coerceIn(0, 23),
      dailyReportMinute = (prefs[Keys.DAILY_REPORT_MINUTE] ?: 0).coerceIn(0, 59),
      lastFrostAlertDate = prefs[Keys.LAST_FROST_ALERT_DATE].orEmpty(),
      lastFrostVariantIndex = prefs[Keys.LAST_FROST_VARIANT_INDEX] ?: -1,
      lastStormAlertDate = prefs[Keys.LAST_STORM_ALERT_DATE].orEmpty(),
      lastDailyReportDate = prefs[Keys.LAST_DAILY_REPORT_DATE].orEmpty(),
      sentEventAlerts = parseStringMap(prefs[Keys.SENT_EVENT_ALERTS_JSON]),
    )
  }

  private fun mirrorAllToSyncPrefs(s: UserSettings) {
    val modelsJson = JSONArray(s.selectedModels).toString()
    val favJson = encodeFavorites(s.favorites)
    val sentObj = encodeStringMap(s.sentEventAlerts)
    writeSync(commit = true) {
      putString(Keys.CITY_NAME.name, s.city.name)
      putString(Keys.CITY_LAT.name, s.city.latitude.toString())
      putString(Keys.CITY_LON.name, s.city.longitude.toString())
      putBoolean(Keys.CITY_SET.name, s.citySet)
      putString(Keys.UNIT.name, s.unit.key)
      putString(Keys.THEME.name, s.theme.key)
      putString(Keys.SNOW_MODE.name, s.snowMode.key)
      putBoolean(Keys.WEATHER_FX.name, s.weatherFxEnabled)
      putBoolean(Keys.SOUNDS_ENABLED.name, s.soundsEnabled)
      putBoolean(Keys.HAPTICS_ENABLED.name, s.hapticsEnabled)
      putString(Keys.MODELS_JSON.name, modelsJson)
      putString(Keys.FAVORITES_JSON.name, favJson)
      putBoolean(Keys.TUTORIAL_SEEN.name, s.tutorialSeen)
      putBoolean(Keys.NOTIFICATION_SETUP_DONE.name, s.notificationSetupDone)
      putBoolean(Keys.FROST_ALERT_ENABLED.name, s.frostAlertEnabled)
      putInt(Keys.FROST_THRESHOLD_C.name, s.frostThresholdC)
      putBoolean(Keys.STORM_ALERT_ENABLED.name, s.stormAlertEnabled)
      putInt(Keys.STORM_THRESHOLD_KP.name, s.stormThresholdKp)
      putBoolean(Keys.MOON_PHASE_ALERT_ENABLED.name, s.moonPhaseAlertEnabled)
      putBoolean(Keys.ECLIPSE_ALERT_ENABLED.name, s.eclipseAlertEnabled)
      putBoolean(Keys.METEOR_ALERT_ENABLED.name, s.meteorAlertEnabled)
      putInt(Keys.EVENT_LEAD_DAYS.name, s.eventLeadDays)
      putBoolean(Keys.DAILY_COUNTDOWN_ENABLED.name, s.dailyCountdownEnabled)
      putBoolean(Keys.DAILY_REPORT_ENABLED.name, s.dailyReportEnabled)
      putInt(Keys.DAILY_REPORT_HOUR.name, s.dailyReportHour)
      putInt(Keys.DAILY_REPORT_MINUTE.name, s.dailyReportMinute)
      putString(Keys.LAST_FROST_ALERT_DATE.name, s.lastFrostAlertDate)
      putInt(Keys.LAST_FROST_VARIANT_INDEX.name, s.lastFrostVariantIndex)
      putString(Keys.LAST_STORM_ALERT_DATE.name, s.lastStormAlertDate)
      putString(Keys.LAST_DAILY_REPORT_DATE.name, s.lastDailyReportDate)
      putString(Keys.SENT_EVENT_ALERTS_JSON.name, sentObj)
    }
  }

  private inline fun writeSync(commit: Boolean = false, block: SharedPreferences.Editor.() -> Unit) {
    val ed = syncPrefs.edit()
    ed.block()
    if (commit) ed.commit() else ed.apply()
  }

  suspend fun updateCity(city: CityLocation, markSet: Boolean = true) {
    writeSync(commit = true) {
      putString(Keys.CITY_NAME.name, city.name)
      putString(Keys.CITY_LAT.name, city.latitude.toString())
      putString(Keys.CITY_LON.name, city.longitude.toString())
      if (markSet) putBoolean(Keys.CITY_SET.name, true)
    }
    context.dataStore.edit { prefs ->
      prefs[Keys.CITY_NAME] = city.name
      prefs[Keys.CITY_LAT] = city.latitude
      prefs[Keys.CITY_LON] = city.longitude
      if (markSet) prefs[Keys.CITY_SET] = true
    }
  }

  suspend fun updateUnit(unit: TempUnit) {
    writeSync(commit = true) { putString(Keys.UNIT.name, unit.key) }
    context.dataStore.edit { it[Keys.UNIT] = unit.key }
  }

  suspend fun updateTheme(theme: ThemePreference) {
    writeSync { putString(Keys.THEME.name, theme.key) }
    context.dataStore.edit { it[Keys.THEME] = theme.key }
  }

  suspend fun updateSnowMode(mode: SnowMode) {
    writeSync { putString(Keys.SNOW_MODE.name, mode.key) }
    context.dataStore.edit { it[Keys.SNOW_MODE] = mode.key }
  }

  suspend fun updateWeatherFx(enabled: Boolean) {
    writeSync { putBoolean(Keys.WEATHER_FX.name, enabled) }
    context.dataStore.edit { it[Keys.WEATHER_FX] = enabled }
  }

  suspend fun updateSoundsEnabled(enabled: Boolean) {
    writeSync { putBoolean(Keys.SOUNDS_ENABLED.name, enabled) }
    context.dataStore.edit { it[Keys.SOUNDS_ENABLED] = enabled }
  }

  suspend fun updateHapticsEnabled(enabled: Boolean) {
    writeSync { putBoolean(Keys.HAPTICS_ENABLED.name, enabled) }
    context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
  }

  suspend fun updateSelectedModels(models: List<String>) {
    val clean = models.distinct().ifEmpty { listOf("ecmwf_ifs025") }
    val json = JSONArray(clean).toString()
    writeSync(commit = true) { putString(Keys.MODELS_JSON.name, json) }
    context.dataStore.edit { it[Keys.MODELS_JSON] = json }
  }

  suspend fun updateFavorites(favorites: List<CityLocation>) {
    val json = encodeFavorites(favorites)
    writeSync(commit = true) { putString(Keys.FAVORITES_JSON.name, json) }
    context.dataStore.edit { it[Keys.FAVORITES_JSON] = json }
  }

  suspend fun markTutorialSeen() {
    writeSync(commit = true) { putBoolean(Keys.TUTORIAL_SEEN.name, true) }
    context.dataStore.edit { it[Keys.TUTORIAL_SEEN] = true }
  }

  suspend fun saveNotificationSetup(
    frostEnabled: Boolean,
    frostThresholdC: Int,
    stormEnabled: Boolean,
    stormThresholdKp: Int,
    dailyEnabled: Boolean,
    dailyHour: Int,
    dailyMinute: Int,
    moonPhaseEnabled: Boolean = true,
    eclipseEnabled: Boolean = true,
    meteorEnabled: Boolean = true,
    eventLeadDays: Int = 3,
    dailyCountdownEnabled: Boolean = false,
  ) {
    val frostC = frostThresholdC.coerceIn(-30, 5)
    val stormKp = stormThresholdKp.coerceIn(4, 8)
    val dHour = dailyHour.coerceIn(0, 23)
    val dMin = dailyMinute.coerceIn(0, 59)
    val lead = eventLeadDays.coerceIn(1, 7)
    writeSync(commit = true) {
      putBoolean(Keys.NOTIFICATION_SETUP_DONE.name, true)
      putBoolean(Keys.FROST_ALERT_ENABLED.name, frostEnabled)
      putInt(Keys.FROST_THRESHOLD_C.name, frostC)
      putBoolean(Keys.STORM_ALERT_ENABLED.name, stormEnabled)
      putInt(Keys.STORM_THRESHOLD_KP.name, stormKp)
      putBoolean(Keys.MOON_PHASE_ALERT_ENABLED.name, moonPhaseEnabled)
      putBoolean(Keys.ECLIPSE_ALERT_ENABLED.name, eclipseEnabled)
      putBoolean(Keys.METEOR_ALERT_ENABLED.name, meteorEnabled)
      putInt(Keys.EVENT_LEAD_DAYS.name, lead)
      putBoolean(Keys.DAILY_COUNTDOWN_ENABLED.name, dailyCountdownEnabled)
      putBoolean(Keys.DAILY_REPORT_ENABLED.name, dailyEnabled)
      putInt(Keys.DAILY_REPORT_HOUR.name, dHour)
      putInt(Keys.DAILY_REPORT_MINUTE.name, dMin)
    }
    context.dataStore.edit { prefs ->
      prefs[Keys.NOTIFICATION_SETUP_DONE] = true
      prefs[Keys.FROST_ALERT_ENABLED] = frostEnabled
      prefs[Keys.FROST_THRESHOLD_C] = frostC
      prefs[Keys.STORM_ALERT_ENABLED] = stormEnabled
      prefs[Keys.STORM_THRESHOLD_KP] = stormKp
      prefs[Keys.MOON_PHASE_ALERT_ENABLED] = moonPhaseEnabled
      prefs[Keys.ECLIPSE_ALERT_ENABLED] = eclipseEnabled
      prefs[Keys.METEOR_ALERT_ENABLED] = meteorEnabled
      prefs[Keys.EVENT_LEAD_DAYS] = lead
      prefs[Keys.DAILY_COUNTDOWN_ENABLED] = dailyCountdownEnabled
      prefs[Keys.DAILY_REPORT_ENABLED] = dailyEnabled
      prefs[Keys.DAILY_REPORT_HOUR] = dHour
      prefs[Keys.DAILY_REPORT_MINUTE] = dMin
    }
  }

  suspend fun markNotificationSetupDone() {
    writeSync(commit = true) { putBoolean(Keys.NOTIFICATION_SETUP_DONE.name, true) }
    context.dataStore.edit { it[Keys.NOTIFICATION_SETUP_DONE] = true }
  }

  suspend fun updateFrostAlert(enabled: Boolean, thresholdC: Int) {
    val frostC = thresholdC.coerceIn(-30, 5)
    writeSync {
      putBoolean(Keys.NOTIFICATION_SETUP_DONE.name, true)
      putBoolean(Keys.FROST_ALERT_ENABLED.name, enabled)
      putInt(Keys.FROST_THRESHOLD_C.name, frostC)
    }
    context.dataStore.edit { prefs ->
      prefs[Keys.NOTIFICATION_SETUP_DONE] = true
      prefs[Keys.FROST_ALERT_ENABLED] = enabled
      prefs[Keys.FROST_THRESHOLD_C] = frostC
    }
  }

  suspend fun updateStormAlert(enabled: Boolean, thresholdKp: Int) {
    val stormKp = thresholdKp.coerceIn(4, 8)
    writeSync {
      putBoolean(Keys.NOTIFICATION_SETUP_DONE.name, true)
      putBoolean(Keys.STORM_ALERT_ENABLED.name, enabled)
      putInt(Keys.STORM_THRESHOLD_KP.name, stormKp)
    }
    context.dataStore.edit { prefs ->
      prefs[Keys.NOTIFICATION_SETUP_DONE] = true
      prefs[Keys.STORM_ALERT_ENABLED] = enabled
      prefs[Keys.STORM_THRESHOLD_KP] = stormKp
    }
  }

  suspend fun updateDailyReport(enabled: Boolean, hour: Int, minute: Int) {
    val dHour = hour.coerceIn(0, 23)
    val dMin = minute.coerceIn(0, 59)
    writeSync {
      putBoolean(Keys.NOTIFICATION_SETUP_DONE.name, true)
      putBoolean(Keys.DAILY_REPORT_ENABLED.name, enabled)
      putInt(Keys.DAILY_REPORT_HOUR.name, dHour)
      putInt(Keys.DAILY_REPORT_MINUTE.name, dMin)
    }
    context.dataStore.edit { prefs ->
      prefs[Keys.NOTIFICATION_SETUP_DONE] = true
      prefs[Keys.DAILY_REPORT_ENABLED] = enabled
      prefs[Keys.DAILY_REPORT_HOUR] = dHour
      prefs[Keys.DAILY_REPORT_MINUTE] = dMin
    }
  }

  suspend fun recordFrostAlertSent(isoDate: String, variantIndex: Int) {
    writeSync {
      putString(Keys.LAST_FROST_ALERT_DATE.name, isoDate)
      putInt(Keys.LAST_FROST_VARIANT_INDEX.name, variantIndex)
    }
    context.dataStore.edit { prefs ->
      prefs[Keys.LAST_FROST_ALERT_DATE] = isoDate
      prefs[Keys.LAST_FROST_VARIANT_INDEX] = variantIndex
    }
  }

  suspend fun recordStormAlertSent(isoDate: String) {
    writeSync { putString(Keys.LAST_STORM_ALERT_DATE.name, isoDate) }
    context.dataStore.edit { it[Keys.LAST_STORM_ALERT_DATE] = isoDate }
  }

  suspend fun updateMoonPhaseAlertEnabled(enabled: Boolean) {
    writeSync {
      putBoolean(Keys.NOTIFICATION_SETUP_DONE.name, true)
      putBoolean(Keys.MOON_PHASE_ALERT_ENABLED.name, enabled)
    }
    context.dataStore.edit { prefs ->
      prefs[Keys.NOTIFICATION_SETUP_DONE] = true
      prefs[Keys.MOON_PHASE_ALERT_ENABLED] = enabled
    }
  }

  suspend fun updateEclipseAlertEnabled(enabled: Boolean) {
    writeSync {
      putBoolean(Keys.NOTIFICATION_SETUP_DONE.name, true)
      putBoolean(Keys.ECLIPSE_ALERT_ENABLED.name, enabled)
    }
    context.dataStore.edit { prefs ->
      prefs[Keys.NOTIFICATION_SETUP_DONE] = true
      prefs[Keys.ECLIPSE_ALERT_ENABLED] = enabled
    }
  }

  suspend fun updateMeteorAlertEnabled(enabled: Boolean) {
    writeSync {
      putBoolean(Keys.NOTIFICATION_SETUP_DONE.name, true)
      putBoolean(Keys.METEOR_ALERT_ENABLED.name, enabled)
    }
    context.dataStore.edit { prefs ->
      prefs[Keys.NOTIFICATION_SETUP_DONE] = true
      prefs[Keys.METEOR_ALERT_ENABLED] = enabled
    }
  }

  suspend fun updateEventLeadDays(days: Int) {
    val clamped = days.coerceIn(1, 7)
    writeSync {
      putBoolean(Keys.NOTIFICATION_SETUP_DONE.name, true)
      putInt(Keys.EVENT_LEAD_DAYS.name, clamped)
    }
    context.dataStore.edit { prefs ->
      prefs[Keys.NOTIFICATION_SETUP_DONE] = true
      prefs[Keys.EVENT_LEAD_DAYS] = clamped
    }
  }

  suspend fun updateDailyCountdownEnabled(enabled: Boolean) {
    writeSync {
      putBoolean(Keys.NOTIFICATION_SETUP_DONE.name, true)
      putBoolean(Keys.DAILY_COUNTDOWN_ENABLED.name, enabled)
    }
    context.dataStore.edit { prefs ->
      prefs[Keys.NOTIFICATION_SETUP_DONE] = true
      prefs[Keys.DAILY_COUNTDOWN_ENABLED] = enabled
    }
  }

  suspend fun recordDailyReportSent(isoDate: String) {
    writeSync { putString(Keys.LAST_DAILY_REPORT_DATE.name, isoDate) }
    context.dataStore.edit { it[Keys.LAST_DAILY_REPORT_DATE] = isoDate }
  }

  suspend fun recordSentEventAlerts(updates: Map<String, String>) {
    if (updates.isEmpty()) return
    context.dataStore.edit { prefs ->
      val merged = parseStringMap(prefs[Keys.SENT_EVENT_ALERTS_JSON]).toMutableMap()
      merged.putAll(updates)
      // Keep the map compact by dropping oldest entries if it exceeds 80
      val trimmed =
        if (merged.size > 80) {
          merged.entries.sortedByDescending { it.value }.take(80).associate { it.key to it.value }
        } else {
          merged
        }
      val json = encodeStringMap(trimmed)
      prefs[Keys.SENT_EVENT_ALERTS_JSON] = json
      writeSync { putString(Keys.SENT_EVENT_ALERTS_JSON.name, json) }
    }
  }

  private fun encodeFavorites(favorites: List<CityLocation>): String {
    val arr = JSONArray()
    favorites.forEach { city ->
      arr.put(
        JSONObject().apply {
          put("n", city.name)
          put("la", city.latitude)
          put("lo", city.longitude)
        }
      )
    }
    return arr.toString()
  }

  private fun encodeStringMap(map: Map<String, String>): String =
    JSONObject().apply { map.forEach { (k, v) -> put(k, v) } }.toString()

  private fun parseStringList(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val v = arr.optString(i)
          if (v.isNotBlank()) add(v)
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun parseFavorites(raw: String?): List<CityLocation> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val name = obj.optString("n")
          val lat = obj.optDouble("la", Double.NaN)
          val lon = obj.optDouble("lo", Double.NaN)
          if (name.isNotBlank() && lat.isFinite() && lon.isFinite()) {
            add(CityLocation(name = name, latitude = lat, longitude = lon))
          }
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun parseStringMap(raw: String?): Map<String, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      buildMap {
        obj.keys().forEach { key ->
          val value = obj.optString(key)
          if (value.isNotBlank()) put(key, value)
        }
      }
    }.getOrDefault(emptyMap())
  }

  companion object {
    private const val SYNC_PREFS_NAME = "weather_glass_sync_prefs"
  }
}
