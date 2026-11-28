package com.example.widgets

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.example.data.model.CityLocation
import com.example.data.model.DEFAULT_CITY
import com.example.data.model.TempUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class WidgetPinCallbackReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val appWidgetId =
      intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
    val kind = WidgetKind.fromKey(intent.getStringExtra(EXTRA_PIN_KIND))
    val tintId = intent.getStringExtra(EXTRA_PIN_TINT_ID)
      ?: WidgetSnapshotStore.getDefaultTintIdForKind(context, kind)
    val style = WidgetGlassStyle.fromKey(
      intent.getStringExtra(EXTRA_PIN_STYLE)
        ?: WidgetSnapshotStore.getDefaultGlassStyleForKind(context, kind).key
    )
    val vividTint =
      if (intent.hasExtra(EXTRA_PIN_VIVID)) {
        intent.getBooleanExtra(EXTRA_PIN_VIVID, false)
      } else {
        WidgetSnapshotStore.getDefaultVividTintForKind(context, kind)
      }
    val cfg =
      WidgetInstanceConfig(
        appWidgetId = appWidgetId,
        glassStyle = style,
        tintId = findWidgetTint(tintId).id,
        showCity = defaultShowCityForKind(kind),
        showUpdatedTime = false,
        tapAction = WidgetTapAction.REFRESH,
        vividTint = vividTint,
      )
    WidgetSnapshotStore.saveWidgetConfig(context, cfg)
    val pendingResult: PendingResult? = runCatching { goAsync() }.getOrNull()
    CoroutineScope(Dispatchers.Default).launch {
      try {
        runCatching {
          val manager = GlanceAppWidgetManager(context)
          val glanceId = runCatching { manager.getGlanceIdBy(appWidgetId) }.getOrNull()
          if (glanceId != null) {
            WidgetSyncScheduler.updateSingleWidget(context, kind, glanceId)
          } else {
            WidgetSyncScheduler.updateAllPlacedWidgets(context)
          }
          WidgetSyncScheduler.schedulePeriodicSync(context)
          WidgetSyncScheduler.enqueueImmediateSync(context)
        }
      } finally {
        runCatching { pendingResult?.finish() }
      }
    }
  }

  companion object {
    const val EXTRA_PIN_KIND = "extra_pin_kind"
    const val EXTRA_PIN_TINT_ID = "extra_pin_tint_id"
    const val EXTRA_PIN_STYLE = "extra_pin_style"
    const val EXTRA_PIN_VIVID = "extra_pin_vivid"
  }
}

object WidgetSnapshotStore {

  private const val PREFS_NAME = "weather_glass_widgets_v1"
  private const val KEY_ACTIVE_CITY = "active_city_json"
  private const val KEY_UNIT = "active_unit"
  private const val KEY_REFRESHING = "is_refreshing_global"
  private const val KEY_DEFAULT_STYLE = "default_glass_style"
  private const val KEY_DEFAULT_TINT = "default_glass_tint"
  private const val KEY_DEFAULT_VIVID = "default_glass_vivid"
  private const val KEY_KIND_STYLE_PREFIX = "kind_style_"
  private const val KEY_KIND_TINT_PREFIX = "kind_tint_"
  private const val KEY_KIND_VIVID_PREFIX = "kind_vivid_"
  private const val KEY_SNAPSHOT_PREFIX = "snapshot_"
  private const val KEY_CONFIG_PREFIX = "widget_cfg_"

  @Volatile private var lastPrefsIdentity: Int = 0
  @Volatile private var cachedActiveCity: CityLocation? = null
  @Volatile private var cachedUnit: TempUnit? = null
  @Volatile private var cachedRefreshing: Boolean? = null
  @Volatile private var cachedDefaultStyle: WidgetGlassStyle? = null
  @Volatile private var cachedDefaultTintId: String? = null
  @Volatile private var cachedDefaultVividTint: Boolean? = null
  private val snapshotCache = ConcurrentHashMap<String, WidgetSnapshot>()
  private val configCache = ConcurrentHashMap<Int, WidgetInstanceConfig>()
  private val kindStyleCache = ConcurrentHashMap<String, WidgetGlassStyle>()
  private val kindTintCache = ConcurrentHashMap<String, String>()
  private val kindVividCache = ConcurrentHashMap<String, Boolean>()

  private fun prefs(context: Context): SharedPreferences {
    val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val identity = System.identityHashCode(p)
    if (identity != lastPrefsIdentity) {
      synchronized(this) {
        if (identity != lastPrefsIdentity) {
          cachedActiveCity = null
          cachedUnit = null
          cachedRefreshing = null
          cachedDefaultStyle = null
          cachedDefaultTintId = null
          cachedDefaultVividTint = null
          snapshotCache.clear()
          configCache.clear()
          kindStyleCache.clear()
          kindTintCache.clear()
          kindVividCache.clear()
          lastPrefsIdentity = identity
        }
      }
    }
    return p
  }

  fun cityKey(city: CityLocation): String =
    String.format(
      java.util.Locale.US,
      "%.3f_%.3f",
      city.latitude,
      city.longitude,
    )

  fun saveActiveCity(context: Context, city: CityLocation, unit: TempUnit) {
    val cityJson =
      JSONObject().apply {
        put("name", city.name)
        put("lat", city.latitude)
        put("lon", city.longitude)
      }.toString()
    prefs(context).edit()
      .putString(KEY_ACTIVE_CITY, cityJson)
      .putString(KEY_UNIT, unit.key)
      .apply()
    cachedActiveCity = city
    cachedUnit = unit
  }

  fun getActiveCity(context: Context): CityLocation {
    val p = prefs(context)
    cachedActiveCity?.let { return it }
    val raw = p.getString(KEY_ACTIVE_CITY, null) ?: return DEFAULT_CITY.also { cachedActiveCity = it }
    val parsed =
      runCatching {
        val obj = JSONObject(raw)
        CityLocation(
          name = obj.optString("name", DEFAULT_CITY.name).ifBlank { DEFAULT_CITY.name },
          latitude = obj.optDouble("lat", DEFAULT_CITY.latitude),
          longitude = obj.optDouble("lon", DEFAULT_CITY.longitude),
        )
      }.getOrDefault(DEFAULT_CITY)
    cachedActiveCity = parsed
    return parsed
  }

  fun getUnit(context: Context): TempUnit {
    val p = prefs(context)
    cachedUnit?.let { return it }
    return TempUnit.fromKey(p.getString(KEY_UNIT, TempUnit.CELSIUS.key)).also { cachedUnit = it }
  }

  fun saveDefaultAppearance(
    context: Context,
    style: WidgetGlassStyle,
    tintId: String,
    vividTint: Boolean = getDefaultVividTint(context),
  ) {
    val resolvedTint = findWidgetTint(tintId).id
    prefs(context).edit()
      .putString(KEY_DEFAULT_STYLE, style.key)
      .putString(KEY_DEFAULT_TINT, resolvedTint)
      .putBoolean(KEY_DEFAULT_VIVID, vividTint)
      .apply()
    cachedDefaultStyle = style
    cachedDefaultTintId = resolvedTint
    cachedDefaultVividTint = vividTint
    configCache.clear()
  }

  fun saveDefaultAppearanceForKind(
    context: Context,
    kind: WidgetKind,
    style: WidgetGlassStyle,
    tintId: String,
    vividTint: Boolean = getDefaultVividTintForKind(context, kind),
  ) {
    val resolvedTint = findWidgetTint(tintId).id
    prefs(context).edit()
      .putString(KEY_DEFAULT_STYLE, style.key)
      .putString(KEY_DEFAULT_TINT, resolvedTint)
      .putBoolean(KEY_DEFAULT_VIVID, vividTint)
      .putString(KEY_KIND_STYLE_PREFIX + kind.key, style.key)
      .putString(KEY_KIND_TINT_PREFIX + kind.key, resolvedTint)
      .putBoolean(KEY_KIND_VIVID_PREFIX + kind.key, vividTint)
      .apply()
    cachedDefaultStyle = style
    cachedDefaultTintId = resolvedTint
    cachedDefaultVividTint = vividTint
    kindStyleCache[kind.key] = style
    kindTintCache[kind.key] = resolvedTint
    kindVividCache[kind.key] = vividTint
    configCache.clear()
  }

  fun getDefaultGlassStyle(context: Context): WidgetGlassStyle {
    val p = prefs(context)
    cachedDefaultStyle?.let { return it }
    return WidgetGlassStyle.fromKey(p.getString(KEY_DEFAULT_STYLE, WidgetGlassStyle.SMOKY.key))
      .also { cachedDefaultStyle = it }
  }

  fun getDefaultTintId(context: Context): String {
    val p = prefs(context)
    cachedDefaultTintId?.let { return it }
    return findWidgetTint(p.getString(KEY_DEFAULT_TINT, DEFAULT_WIDGET_TINT_ID)).id
      .also { cachedDefaultTintId = it }
  }

  fun getDefaultVividTint(context: Context): Boolean {
    val p = prefs(context)
    cachedDefaultVividTint?.let { return it }
    return p.getBoolean(KEY_DEFAULT_VIVID, false).also { cachedDefaultVividTint = it }
  }

  fun getDefaultGlassStyleForKind(context: Context, kind: WidgetKind): WidgetGlassStyle {
    val p = prefs(context)
    kindStyleCache[kind.key]?.let { return it }
    val resolved =
      WidgetGlassStyle.fromKey(
        p.getString(KEY_KIND_STYLE_PREFIX + kind.key, null)
          ?: p.getString(KEY_DEFAULT_STYLE, WidgetGlassStyle.SMOKY.key)
      )
    kindStyleCache[kind.key] = resolved
    return resolved
  }

  fun getDefaultTintIdForKind(context: Context, kind: WidgetKind): String {
    val p = prefs(context)
    kindTintCache[kind.key]?.let { return it }
    val resolved =
      findWidgetTint(
        p.getString(KEY_KIND_TINT_PREFIX + kind.key, null)
          ?: p.getString(KEY_DEFAULT_TINT, DEFAULT_WIDGET_TINT_ID)
      ).id
    kindTintCache[kind.key] = resolved
    return resolved
  }

  fun getDefaultVividTintForKind(context: Context, kind: WidgetKind): Boolean {
    val p = prefs(context)
    kindVividCache[kind.key]?.let { return it }
    val resolved =
      if (p.contains(KEY_KIND_VIVID_PREFIX + kind.key)) {
        p.getBoolean(KEY_KIND_VIVID_PREFIX + kind.key, false)
      } else {
        p.getBoolean(KEY_DEFAULT_VIVID, false)
      }
    kindVividCache[kind.key] = resolved
    return resolved
  }

  fun setRefreshing(context: Context, refreshing: Boolean) {
    val p = prefs(context)
    if (cachedRefreshing == refreshing) return
    p.edit().putBoolean(KEY_REFRESHING, refreshing).apply()
    cachedRefreshing = refreshing
  }

  fun isRefreshing(context: Context): Boolean {
    val p = prefs(context)
    cachedRefreshing?.let { return it }
    return p.getBoolean(KEY_REFRESHING, false).also { cachedRefreshing = it }
  }

  fun saveSnapshot(context: Context, city: CityLocation, snapshot: WidgetSnapshot) {
    val cKey = cityKey(city)
    prefs(context).edit().putString(KEY_SNAPSHOT_PREFIX + cKey, snapshotToJson(snapshot)).apply()
    snapshotCache[cKey] = snapshot
  }

  fun getSnapshot(context: Context, city: CityLocation): WidgetSnapshot? {
    val p = prefs(context)
    val cKey = cityKey(city)
    snapshotCache[cKey]?.let { return it }
    val raw = p.getString(KEY_SNAPSHOT_PREFIX + cKey, null) ?: return null
    val parsed = snapshotFromJson(raw)
    if (parsed != null) {
      snapshotCache[cKey] = parsed
    }
    return parsed
  }

  fun getSnapshotForWidget(
    context: Context,
    appWidgetId: Int,
    kind: WidgetKind = WidgetKind.TEMP_WEATHER,
  ): Pair<WidgetInstanceConfig, WidgetSnapshot> {
    val config = getWidgetConfig(context, appWidgetId, kind)
    val custom = config.customCity
    val targetCity = custom ?: getActiveCity(context)
    val snapshot =
      getSnapshot(context, targetCity)
        ?: WidgetSnapshot(cityName = targetCity.name, latitude = targetCity.latitude, longitude = targetCity.longitude)
    return config to snapshot
  }

  fun saveWidgetConfig(context: Context, config: WidgetInstanceConfig) {
    val normalized = config.copy(tintId = findWidgetTint(config.tintId).id)
    val obj =
      JSONObject().apply {
        put("id", normalized.appWidgetId)
        put("style", normalized.glassStyle.key)
        put("tintId", normalized.tintId)
        put("showCity", normalized.showCity)
        put("showTime", normalized.showUpdatedTime)
        put("tapAction", normalized.tapAction.key)
        put("vividTint", normalized.vividTint)
        if (normalized.customCity != null) {
          put("cityName", normalized.customCity.name)
          put("cityLat", normalized.customCity.latitude)
          put("cityLon", normalized.customCity.longitude)
        }
      }
    prefs(context).edit()
      .putString(KEY_CONFIG_PREFIX + normalized.appWidgetId, obj.toString())
      .apply()
    if (normalized.appWidgetId > 0) {
      configCache[normalized.appWidgetId] = normalized
    }
  }

  fun getWidgetConfig(
    context: Context,
    appWidgetId: Int,
    kind: WidgetKind = WidgetKind.TEMP_WEATHER,
  ): WidgetInstanceConfig {
    val p = prefs(context)
    if (appWidgetId > 0) {
      configCache[appWidgetId]?.let { return it }
    }
    val defaultCfg =
      WidgetInstanceConfig(
        appWidgetId = appWidgetId,
        glassStyle = getDefaultGlassStyleForKind(context, kind),
        tintId = getDefaultTintIdForKind(context, kind),
        showCity = defaultShowCityForKind(kind),
        showUpdatedTime = false,
        tapAction = WidgetTapAction.REFRESH,
        vividTint = getDefaultVividTintForKind(context, kind),
      )
    if (appWidgetId <= 0) return defaultCfg
    val raw = p.getString(KEY_CONFIG_PREFIX + appWidgetId, null)
      ?: return defaultCfg
    val loaded =
      runCatching {
        val obj = JSONObject(raw)
        val cName = obj.optString("cityName", "")
        val customCity =
          if (cName.isNotBlank() && obj.has("cityLat") && obj.has("cityLon")) {
            CityLocation(
              name = cName,
              latitude = obj.getDouble("cityLat"),
              longitude = obj.getDouble("cityLon"),
            )
          } else {
            null
          }
        WidgetInstanceConfig(
          appWidgetId = appWidgetId,
          glassStyle = WidgetGlassStyle.fromKey(obj.optString("style")),
          tintId = findWidgetTint(obj.optString("tintId", defaultCfg.tintId)).id,
          customCity = customCity,
          showCity = obj.optBoolean("showCity", defaultCfg.showCity),
          showUpdatedTime = obj.optBoolean("showTime", false),
          tapAction = WidgetTapAction.fromKey(obj.optString("tapAction", WidgetTapAction.REFRESH.key)),
          vividTint = obj.optBoolean("vividTint", defaultCfg.vividTint),
        )
      }.getOrDefault(defaultCfg)
    configCache[appWidgetId] = loaded
    return loaded
  }

  fun deleteWidgetConfig(context: Context, appWidgetId: Int) {
    prefs(context).edit().remove(KEY_CONFIG_PREFIX + appWidgetId).apply()
    configCache.remove(appWidgetId)
  }

  fun getAllConfiguredCities(context: Context): List<CityLocation> {
    val all = prefs(context).all
    val cities = mutableListOf(getActiveCity(context))
    all.forEach { (k, v) ->
      if (k.startsWith(KEY_CONFIG_PREFIX) && v is String) {
        runCatching {
          val obj = JSONObject(v)
          val cName = obj.optString("cityName", "")
          if (cName.isNotBlank() && obj.has("cityLat") && obj.has("cityLon")) {
            cities += CityLocation(cName, obj.getDouble("cityLat"), obj.getDouble("cityLon"))
          }
        }
      }
    }
    return cities.distinctBy { cityKey(it) }
  }

  private fun snapshotToJson(s: WidgetSnapshot): String =
    JSONObject().apply {
      put("cityName", s.cityName)
      put("lat", s.latitude)
      put("lon", s.longitude)
      put("updatedAt", s.updatedAtMillis)
      s.tempC?.let { put("tempC", it) }
      s.apparentTempC?.let { put("apparentTempC", it) }
      s.tempMinC?.let { put("tempMinC", it) }
      s.tempMaxC?.let { put("tempMaxC", it) }
      s.weatherCode?.let { put("weatherCode", it) }
      put("isDay", s.isDay)
      s.humidityPercent?.let { put("humidity", it) }
      s.windKmh?.let { put("windKmh", it) }
      s.windDirectionDeg?.let { put("windDir", it) }
      s.uvIndex?.let { put("uv", it) }
      put("sunrise", s.sunriseTime)
      put("sunset", s.sunsetTime)
      put("daylight", s.daylightDurationText)
      put("precipAlert", s.precipAlertText)
      s.currentKp?.let { put("currentKp", it) }
      s.maxKp7d?.let { put("maxKp7d", it) }
      put("hasWeather", s.hasWeatherData)
      put("hasKp", s.hasKpData)

      val hoursArr = JSONArray()
      s.hourlySlots.forEach { slot ->
        hoursArr.put(
          JSONObject().apply {
            put("h", slot.hourLabel)
            slot.tempC?.let { put("t", it) }
            slot.weatherCode?.let { put("c", it) }
            slot.isDay?.let { put("d", it) }
            slot.precipMm?.let { put("p", it) }
          }
        )
      }
      put("hours", hoursArr)

      val kpArr = JSONArray()
      s.kpDays.forEach { day ->
        kpArr.put(
          JSONObject().apply {
            put("d", day.dayLabel)
            put("k", day.maxKp)
          }
        )
      }
      put("kpDays", kpArr)

      val kpPtsArr = JSONArray()
      s.kpCurvePoints.forEach { kpPtsArr.put(it) }
      put("kpPts", kpPtsArr)
    }.toString()

  private fun snapshotFromJson(raw: String): WidgetSnapshot? =
    runCatching {
      val obj = JSONObject(raw)
      val hoursArr = obj.optJSONArray("hours") ?: JSONArray()
      val hours =
        buildList {
          for (i in 0 until hoursArr.length()) {
            val item = hoursArr.optJSONObject(i) ?: continue
            add(
              WidgetHourSlot(
                hourLabel = item.optString("h", "—"),
                tempC = if (item.has("t")) item.optDouble("t") else null,
                weatherCode = if (item.has("c")) item.optInt("c") else null,
                isDay = if (item.has("d")) item.optInt("d") else null,
                precipMm = if (item.has("p")) item.optDouble("p") else null,
              )
            )
          }
        }
      val kpArr = obj.optJSONArray("kpDays") ?: JSONArray()
      val kpDays =
        buildList {
          for (i in 0 until kpArr.length()) {
            val item = kpArr.optJSONObject(i) ?: continue
            add(
              WidgetKpDaySlot(
                dayLabel = item.optString("d", "—"),
                maxKp = item.optDouble("k", 0.0),
              )
            )
          }
        }
      val kpPtsArr = obj.optJSONArray("kpPts") ?: JSONArray()
      val kpCurve =
        buildList {
          for (i in 0 until kpPtsArr.length()) {
            val v = kpPtsArr.optDouble(i, Double.NaN)
            if (v.isFinite()) add(v)
          }
        }
      WidgetSnapshot(
        cityName = obj.optString("cityName", DEFAULT_CITY.name),
        latitude = obj.optDouble("lat", DEFAULT_CITY.latitude),
        longitude = obj.optDouble("lon", DEFAULT_CITY.longitude),
        updatedAtMillis = obj.optLong("updatedAt", 0L),
        tempC = if (obj.has("tempC")) obj.optDouble("tempC") else null,
        apparentTempC = if (obj.has("apparentTempC")) obj.optDouble("apparentTempC") else null,
        tempMinC = if (obj.has("tempMinC")) obj.optDouble("tempMinC") else null,
        tempMaxC = if (obj.has("tempMaxC")) obj.optDouble("tempMaxC") else null,
        weatherCode = if (obj.has("weatherCode")) obj.optInt("weatherCode") else null,
        isDay = obj.optBoolean("isDay", true),
        humidityPercent = if (obj.has("humidity")) obj.optInt("humidity") else null,
        windKmh = if (obj.has("windKmh")) obj.optDouble("windKmh") else null,
        windDirectionDeg = if (obj.has("windDir")) obj.optDouble("windDir") else null,
        uvIndex = if (obj.has("uv")) obj.optDouble("uv") else null,
        sunriseTime = obj.optString("sunrise", ""),
        sunsetTime = obj.optString("sunset", ""),
        daylightDurationText = obj.optString("daylight", ""),
        precipAlertText = obj.optString("precipAlert", ""),
        hourlySlots = hours,
        currentKp = if (obj.has("currentKp")) obj.optDouble("currentKp") else null,
        maxKp7d = if (obj.has("maxKp7d")) obj.optDouble("maxKp7d") else null,
        kpDays = kpDays,
        kpCurvePoints = kpCurve,
        hasWeatherData = obj.optBoolean("hasWeather", false),
        hasKpData = obj.optBoolean("hasKp", false),
      )
    }.getOrNull()
}
