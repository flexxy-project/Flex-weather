package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.CityLocation
import com.example.data.model.DailyForecast
import com.example.data.model.HourlyForecast
import com.example.data.model.KpDayForecast
import com.example.data.model.KpForecastResult
import com.example.data.model.KpThreeHourPoint
import com.example.data.model.ModelDaySnapshot
import com.example.data.model.MoonPhaseEvent
import com.example.data.model.WeatherEnsemble
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object WeatherDiskCache {

  private const val PREFS_NAME = "weather_glass_forecast_cache_v1"
  private const val KEY_CACHED_KEYS = "cached_city_keys"
  private const val KEY_ENSEMBLE_PREFIX = "ensemble_"
  private const val KEY_KP = "kp_forecast"
  private const val KEY_MOON_PREFIX = "moon_phases_"
  private const val MAX_CACHED_CITIES = 5
  private const val MAX_ENSEMBLE_AGE_MS = 72 * 60 * 60 * 1000L
  private const val MAX_KP_AGE_MS = 72 * 60 * 60 * 1000L
  private const val MAX_MOON_AGE_MS = 30L * 24 * 60 * 60 * 1000L

  private fun prefs(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private fun cityKey(city: CityLocation): String =
    String.format(Locale.US, "%.3f_%.3f", city.latitude, city.longitude)

  fun saveEnsemble(context: Context, city: CityLocation, ensemble: WeatherEnsemble) {
    val cKey = cityKey(city)
    val encoded = encodeEnsemble(ensemble) ?: return
    val p = prefs(context)
    val existingKeys =
      runCatching {
        val arr = JSONArray(p.getString(KEY_CACHED_KEYS, null) ?: "[]")
        MutableList(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }.toMutableList()
      }.getOrDefault(mutableListOf())
    existingKeys.removeAll { it == cKey }
    existingKeys.add(0, cKey)
    val evicted =
      if (existingKeys.size > MAX_CACHED_CITIES) {
        val drop = existingKeys.drop(MAX_CACHED_CITIES)
        drop
      } else {
        emptyList()
      }
    val kept = existingKeys.take(MAX_CACHED_CITIES)
    p.edit().apply {
      evicted.forEach { remove(KEY_ENSEMBLE_PREFIX + it) }
      putString(KEY_CACHED_KEYS, JSONArray(kept).toString())
      putString(KEY_ENSEMBLE_PREFIX + cKey, encoded)
    }.apply()
  }

  fun loadEnsemble(context: Context, city: CityLocation): WeatherEnsemble? {
    val cKey = cityKey(city)
    val raw = prefs(context).getString(KEY_ENSEMBLE_PREFIX + cKey, null) ?: return null
    val loaded = decodeEnsemble(raw) ?: return null
    if (System.currentTimeMillis() - loaded.updatedAtMillis > MAX_ENSEMBLE_AGE_MS) return null
    val alignedHourIdx =
      WeatherRepository.findClosestHourIndex(
        times = loaded.hours.map { it.isoTime },
        utcOffsetSeconds = loaded.utcOffsetSeconds,
      )
    return loaded.copy(currentHourIndex = alignedHourIdx)
  }

  fun saveKpForecast(context: Context, kp: KpForecastResult) {
    val encoded = encodeKp(kp) ?: return
    prefs(context).edit().putString(KEY_KP, encoded).apply()
  }

  fun loadKpForecast(context: Context): KpForecastResult? {
    val raw = prefs(context).getString(KEY_KP, null) ?: return null
    val loaded = decodeKp(raw) ?: return null
    if (System.currentTimeMillis() - loaded.updatedAtMillis > MAX_KP_AGE_MS) return null
    return loaded
  }

  fun saveMoonPhases(context: Context, year: Int, phases: List<MoonPhaseEvent>) {
    if (phases.isEmpty()) return
    val arr = JSONArray()
    phases.forEach { p ->
      arr.put(
        JSONObject().apply {
          put("pt", p.phaseType)
          put("d", p.isoDate)
          put("t", p.timeUtc)
          put("ms", p.timeMillis)
          put("api", p.isFromApi)
        }
      )
    }
    val wrapper =
      JSONObject().apply {
        put("upd", System.currentTimeMillis())
        put("items", arr)
      }
    prefs(context).edit().putString("$KEY_MOON_PREFIX$year", wrapper.toString()).apply()
  }

  fun loadMoonPhases(context: Context, year: Int): List<MoonPhaseEvent>? {
    val raw = prefs(context).getString("$KEY_MOON_PREFIX$year", null) ?: return null
    return runCatching {
      val obj = JSONObject(raw)
      val upd = obj.optLong("upd", 0L)
      if (System.currentTimeMillis() - upd > MAX_MOON_AGE_MS) return null
      val arr = obj.optJSONArray("items") ?: return null
      buildList {
        for (i in 0 until arr.length()) {
          val item = arr.optJSONObject(i) ?: continue
          val pt = item.optString("pt")
          val d = item.optString("d")
          val t = item.optString("t")
          val ms = item.optLong("ms", 0L)
          if (pt.isNotBlank() && d.isNotBlank() && ms > 0L) {
            add(
              MoonPhaseEvent(
                phaseType = pt,
                isoDate = d,
                timeUtc = t,
                timeMillis = ms,
                isFromApi = item.optBoolean("api", true),
              )
            )
          }
        }
      }.takeIf { it.isNotEmpty() }
    }.getOrNull()
  }

  fun clear(context: Context) {
    prefs(context).edit().clear().commit()
  }

  private fun JSONObject.putOptDouble(key: String, value: Double?) {
    if (value != null && value.isFinite()) put(key, value)
  }

  private fun JSONObject.optNullableDouble(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    val v = optDouble(key, Double.NaN)
    return if (v.isFinite()) v else null
  }

  private fun JSONObject.optNullableInt(key: String): Int? =
    if (has(key) && !isNull(key)) optInt(key) else null

  private fun JSONObject.optNullableString(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null

  private fun encodeEnsemble(e: WeatherEnsemble): String? =
    runCatching {
      JSONObject().apply {
        put("models", JSONArray(e.activeModels))
        val scoresObj = JSONObject()
        e.modelScores.forEach { (k, v) -> scoresObj.put(k, v) }
        put("scores", scoresObj)
        put("ci", e.currentHourIndex)
        put("upd", e.updatedAtMillis)
        put("fb", e.isBestMatchFallback)
        put("utcOff", e.utcOffsetSeconds)

        val hoursArr = JSONArray()
        e.hours.forEach { h ->
          hoursArr.put(
            JSONObject().apply {
              put("t", h.isoTime)
              putOptDouble("tc", h.tempC)
              putOptDouble("at", h.apparentTempC)
              putOptDouble("hm", h.humidity)
              putOptDouble("pr", h.precipitationMm)
              putOptDouble("ws", h.windSpeedKmh)
              h.weatherCode?.let { put("wc", it) }
              h.isDay?.let { put("id", it) }
              putOptDouble("cc", h.cloudCover)
              putOptDouble("wd", h.windDirectionDeg)
            }
          )
        }
        put("hours", hoursArr)

        val daysArr = JSONArray()
        e.days.forEach { d ->
          daysArr.put(
            JSONObject().apply {
              put("d", d.isoDate)
              putOptDouble("tx", d.tempMaxC)
              putOptDouble("tn", d.tempMinC)
              putOptDouble("pr", d.precipitationMm)
              putOptDouble("wx", d.windMaxKmh)
              d.weatherCode?.let { put("wc", it) }
              putOptDouble("uv", d.uvIndexMax)
              d.sunriseIso?.let { put("sr", it) }
              d.sunsetIso?.let { put("ss", it) }
              val bmArr = JSONArray()
              d.byModel.forEach { m ->
                bmArr.put(
                  JSONObject().apply {
                    put("id", m.modelId)
                    put("nm", m.modelName)
                    putOptDouble("tx", m.tempMaxC)
                    putOptDouble("tn", m.tempMinC)
                    putOptDouble("pr", m.precipitationMm)
                    putOptDouble("wx", m.windMaxKmh)
                    m.weatherCode?.let { put("wc", it) }
                    put("sc", m.score)
                  }
                )
              }
              put("bm", bmArr)
            }
          )
        }
        put("days", daysArr)
      }.toString()
    }.getOrNull()

  private fun decodeEnsemble(raw: String): WeatherEnsemble? =
    runCatching {
      val obj = JSONObject(raw)
      val modelsArr = obj.optJSONArray("models") ?: JSONArray()
      val models = buildList {
        for (i in 0 until modelsArr.length()) {
          val v = modelsArr.optString(i)
          if (v.isNotBlank()) add(v)
        }
      }
      val scoresObj = obj.optJSONObject("scores") ?: JSONObject()
      val scores = buildMap {
        scoresObj.keys().forEach { k -> put(k, scoresObj.optInt(k, 70)) }
      }
      val hoursArr = obj.optJSONArray("hours") ?: JSONArray()
      val hours = buildList {
        for (i in 0 until hoursArr.length()) {
          val h = hoursArr.optJSONObject(i) ?: continue
          add(
            HourlyForecast(
              isoTime = h.optString("t"),
              tempC = h.optNullableDouble("tc"),
              apparentTempC = h.optNullableDouble("at"),
              humidity = h.optNullableDouble("hm"),
              precipitationMm = h.optNullableDouble("pr"),
              windSpeedKmh = h.optNullableDouble("ws"),
              weatherCode = h.optNullableInt("wc"),
              isDay = h.optNullableInt("id"),
              cloudCover = h.optNullableDouble("cc"),
              windDirectionDeg = h.optNullableDouble("wd"),
            )
          )
        }
      }
      val daysArr = obj.optJSONArray("days") ?: JSONArray()
      val days = buildList {
        for (i in 0 until daysArr.length()) {
          val d = daysArr.optJSONObject(i) ?: continue
          val bmArr = d.optJSONArray("bm") ?: JSONArray()
          val byModel = buildList {
            for (j in 0 until bmArr.length()) {
              val m = bmArr.optJSONObject(j) ?: continue
              add(
                ModelDaySnapshot(
                  modelId = m.optString("id"),
                  modelName = m.optString("nm"),
                  tempMaxC = m.optNullableDouble("tx"),
                  tempMinC = m.optNullableDouble("tn"),
                  precipitationMm = m.optNullableDouble("pr"),
                  windMaxKmh = m.optNullableDouble("wx"),
                  weatherCode = m.optNullableInt("wc"),
                  score = m.optInt("sc", 70),
                )
              )
            }
          }
          add(
            DailyForecast(
              isoDate = d.optString("d"),
              tempMaxC = d.optNullableDouble("tx"),
              tempMinC = d.optNullableDouble("tn"),
              precipitationMm = d.optNullableDouble("pr"),
              windMaxKmh = d.optNullableDouble("wx"),
              weatherCode = d.optNullableInt("wc"),
              uvIndexMax = d.optNullableDouble("uv"),
              sunriseIso = d.optNullableString("sr"),
              sunsetIso = d.optNullableString("ss"),
              byModel = byModel,
            )
          )
        }
      }
      if (hours.isEmpty()) return null
      WeatherEnsemble(
        activeModels = models,
        modelScores = scores,
        hours = hours,
        days = days,
        currentHourIndex = obj.optInt("ci", 0).coerceIn(0, hours.lastIndex),
        updatedAtMillis = obj.optLong("upd", System.currentTimeMillis()),
        isBestMatchFallback = obj.optBoolean("fb", false),
        utcOffsetSeconds = obj.optInt("utcOff", 0),
      )
    }.getOrNull()

  private fun encodeKp(kp: KpForecastResult): String? =
    runCatching {
      JSONObject().apply {
        put("maxKp", kp.maxKp)
        put("peakMs", kp.peakTimeMillis)
        putOptDouble("curKp", kp.currentKp)
        put("upd", kp.updatedAtMillis)
        val daysArr = JSONArray()
        kp.days.forEach { d ->
          daysArr.put(
            JSONObject().apply {
              put("d", d.isoDate)
              put("ms", d.dateMillis)
              put("mk", d.maxKp)
              d.aIndex?.let { put("ai", it) }
              d.radioFlux?.let { put("rf", it) }
              val ptsArr = JSONArray()
              d.hourlyPoints.forEach { pt ->
                ptsArr.put(
                  JSONObject().apply {
                    put("ms", pt.timeMillis)
                    put("kp", pt.kp)
                    put("st", pt.status)
                    pt.noaaScale?.let { put("ns", it) }
                  }
                )
              }
              put("pts", ptsArr)
            }
          )
        }
        put("days", daysArr)
      }.toString()
    }.getOrNull()

  private fun decodeKp(raw: String): KpForecastResult? =
    runCatching {
      val obj = JSONObject(raw)
      val daysArr = obj.optJSONArray("days") ?: JSONArray()
      val days = buildList {
        for (i in 0 until daysArr.length()) {
          val d = daysArr.optJSONObject(i) ?: continue
          val ptsArr = d.optJSONArray("pts") ?: JSONArray()
          val pts = buildList {
            for (j in 0 until ptsArr.length()) {
              val pt = ptsArr.optJSONObject(j) ?: continue
              add(
                KpThreeHourPoint(
                  timeMillis = pt.optLong("ms"),
                  kp = pt.optDouble("kp", 0.0),
                  status = pt.optString("st", "predicted"),
                  noaaScale = pt.optNullableString("ns"),
                )
              )
            }
          }
          add(
            KpDayForecast(
              isoDate = d.optString("d"),
              dateMillis = d.optLong("ms"),
              maxKp = d.optDouble("mk", 0.0),
              aIndex = d.optNullableInt("ai"),
              radioFlux = d.optNullableInt("rf"),
              hourlyPoints = pts,
            )
          )
        }
      }
      KpForecastResult(
        maxKp = obj.optDouble("maxKp", 0.0),
        peakTimeMillis = obj.optLong("peakMs"),
        currentKp = obj.optNullableDouble("curKp"),
        days = days,
        updatedAtMillis = obj.optLong("upd", System.currentTimeMillis()),
      )
    }.getOrNull()
}
