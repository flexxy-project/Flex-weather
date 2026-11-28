package com.example.data.repository

import android.util.LruCache
import com.example.data.model.CityLocation
import com.example.data.model.DailyForecast
import com.example.data.model.HourlyForecast
import com.example.data.model.KpDayForecast
import com.example.data.model.KpForecastResult
import com.example.data.model.KpThreeHourPoint
import com.example.data.model.ModelDaySnapshot
import com.example.data.model.MoonPhaseEvent
import com.example.data.model.TempUnit
import com.example.data.model.WEATHER_PROVIDERS
import com.example.data.model.WeatherEnsemble
import com.example.data.model.WeatherEventItem
import com.example.data.model.formatPrecip
import com.example.data.model.formatTemp
import com.example.data.model.formatWind
import com.example.data.model.isRainCode
import com.example.data.model.isSnowCode
import com.example.data.remote.NetworkClient
import com.example.data.remote.OpenMeteoResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Arrays
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class WeatherRepository {

  private val forecastApi = NetworkClient.forecastApi
  private val geocodingApi = NetworkClient.geocodingApi
  private val rawJsonApi = NetworkClient.rawJsonApi

  suspend fun fetchEnsemble(
    city: CityLocation,
    selectedModelIds: List<String>,
    forceRefresh: Boolean = false,
  ): WeatherEnsemble =
    withContext(Dispatchers.IO) {
      val requestedIds =
        selectedModelIds.filter { it in VALID_PROVIDER_IDS }.distinct().ifEmpty { listOf("ecmwf_ifs025") }
      val cacheKey = ensembleCacheKey(city, requestedIds)
      val nowMs = System.currentTimeMillis()
      if (!forceRefresh) {
        val cached = ensembleCache[cacheKey]
        if (cached != null && nowMs - cached.storedAtMillis < ENSEMBLE_CACHE_TTL_MS) {
          return@withContext cached.value
        }
      }

      val fetchedModels = coroutineScope {
        requestedIds
          .map { id ->
            async {
              val res =
                runCatching {
                  if (id == "google_weathernext2") {
                    forecastApi.getEnsemble(
                      latitude = city.latitude,
                      longitude = city.longitude,
                      models = "google_weathernext2_ensemble_mean",
                    )
                  } else {
                    forecastApi.getForecast(
                      latitude = city.latitude,
                      longitude = city.longitude,
                      models = id,
                    )
                  }
                }
              id to res.getOrNull()
            }
          }
          .awaitAll()
          .mapNotNull { (id, resp) -> if (resp != null) id to resp else null }
          .toMap()
      }

      var isFallback = false
      var modelMap: Map<String, OpenMeteoResponse> =
        if (fetchedModels.isNotEmpty()) {
          fetchedModels
        } else {
          isFallback = true
          val fallback =
            forecastApi.getForecast(
              latitude = city.latitude,
              longitude = city.longitude,
              models = null,
            )
          mapOf("best_match" to fallback)
        }

      // If only ensemble model succeeded (which has hourly but no daily), supplement with best_match
      if (modelMap.values.none { !it.daily?.time.isNullOrEmpty() }) {
        runCatching {
          forecastApi.getForecast(
            latitude = city.latitude,
            longitude = city.longitude,
            models = null,
          )
        }.getOrNull()?.let { best ->
          modelMap = modelMap + ("best_match" to best)
        }
      }

      val activeIds = modelMap.keys.toList()
      val baseHours =
        activeIds.firstNotNullOfOrNull { id ->
          modelMap[id]?.hourly?.time?.takeIf { it.isNotEmpty() }
        }.orEmpty()
      val baseDays =
        activeIds.firstNotNullOfOrNull { id ->
          modelMap[id]?.daily?.time?.takeIf { it.isNotEmpty() }
        }.orEmpty()
      val hourlyIndexByModel =
        activeIds.associateWith { id ->
          val times = modelMap[id]?.hourly?.time
          if (times == null || times == baseHours) null
          else times.withIndex().associate { (i, t) -> t to i }
        }
      val dailyIndexByModel =
        activeIds.associateWith { id ->
          val times = modelMap[id]?.daily?.time
          if (times == null || times == baseDays) null
          else times.withIndex().associate { (i, t) -> t to i }
        }
      val scores = scoreModels(modelMap, baseHours, hourlyIndexByModel)
      val utcOffset =
        activeIds.firstNotNullOfOrNull { id -> modelMap[id]?.utcOffsetSeconds } ?: 0

      val hours =
        baseHours.mapIndexed { baseIdx, isoTime ->
          fun hIdx(id: String): Int =
            hourlyIndexByModel[id]?.let { it[isoTime] ?: -1 } ?: baseIdx
          HourlyForecast(
            isoTime = isoTime,
            tempC = blendDouble(activeIds, scores) { id ->
              val i = hIdx(id)
              if (i >= 0) modelMap[id]?.hourly?.temperature2m?.getOrNull(i) else null
            },
            apparentTempC =
              blendDouble(activeIds, scores) { id ->
                val i = hIdx(id)
                if (i >= 0) modelMap[id]?.hourly?.apparentTemperature?.getOrNull(i) else null
              },
            humidity =
              blendDouble(activeIds, scores) { id ->
                val i = hIdx(id)
                if (i >= 0) modelMap[id]?.hourly?.relativeHumidity2m?.getOrNull(i) else null
              },
            precipitationMm =
              blendDouble(activeIds, scores) { id ->
                val i = hIdx(id)
                if (i >= 0) modelMap[id]?.hourly?.precipitation?.getOrNull(i) else null
              },
            windSpeedKmh =
              blendDouble(activeIds, scores) { id ->
                val i = hIdx(id)
                if (i >= 0) modelMap[id]?.hourly?.windSpeed10m?.getOrNull(i) else null
              },
            weatherCode =
              weightedModeInt(activeIds, scores) { id ->
                val i = hIdx(id)
                if (i >= 0) modelMap[id]?.hourly?.weatherCode?.getOrNull(i) else null
              },
            isDay =
              weightedModeInt(activeIds, scores) { id ->
                val i = hIdx(id)
                if (i >= 0) modelMap[id]?.hourly?.isDay?.getOrNull(i) else null
              },
            cloudCover =
              blendDouble(activeIds, scores) { id ->
                val i = hIdx(id)
                if (i >= 0) modelMap[id]?.hourly?.cloudCover?.getOrNull(i) else null
              },
            windDirectionDeg =
              blendDouble(activeIds, scores) { id ->
                val i = hIdx(id)
                if (i >= 0) modelMap[id]?.hourly?.windDirection10m?.getOrNull(i) else null
              },
          )
        }

      val providerNames = WEATHER_PROVIDERS.associate { it.id to it.name }
      val days =
        baseDays.mapIndexed { baseIdx, isoDate ->
          fun dIdx(id: String): Int =
            dailyIndexByModel[id]?.let { it[isoDate] ?: -1 } ?: baseIdx
          val snapshots =
            activeIds.map { id ->
              val d = modelMap[id]?.daily
              val i = dIdx(id)
              ModelDaySnapshot(
                modelId = id,
                modelName =
                  if (id == "best_match") "Open-Meteo Best Match"
                  else providerNames[id] ?: id,
                tempMaxC = if (i >= 0) d?.temperature2mMax?.getOrNull(i) else null,
                tempMinC = if (i >= 0) d?.temperature2mMin?.getOrNull(i) else null,
                precipitationMm = if (i >= 0) d?.precipitationSum?.getOrNull(i) else null,
                windMaxKmh = if (i >= 0) d?.windSpeed10mMax?.getOrNull(i) else null,
                weatherCode = if (i >= 0) d?.weatherCode?.getOrNull(i) else null,
                score = scores[id] ?: 70,
              )
            }
          DailyForecast(
            isoDate = isoDate,
            tempMaxC = blendDouble(activeIds, scores) { id ->
              val i = dIdx(id)
              if (i >= 0) modelMap[id]?.daily?.temperature2mMax?.getOrNull(i) else null
            },
            tempMinC = blendDouble(activeIds, scores) { id ->
              val i = dIdx(id)
              if (i >= 0) modelMap[id]?.daily?.temperature2mMin?.getOrNull(i) else null
            },
            precipitationMm =
              blendDouble(activeIds, scores) { id ->
                val i = dIdx(id)
                if (i >= 0) modelMap[id]?.daily?.precipitationSum?.getOrNull(i) else null
              },
            windMaxKmh =
              blendDouble(activeIds, scores) { id ->
                val i = dIdx(id)
                if (i >= 0) modelMap[id]?.daily?.windSpeed10mMax?.getOrNull(i) else null
              },
            weatherCode =
              weightedModeInt(activeIds, scores) { id ->
                val i = dIdx(id)
                if (i >= 0) modelMap[id]?.daily?.weatherCode?.getOrNull(i) else null
              },
            uvIndexMax =
              blendDouble(activeIds, scores) { id ->
                val i = dIdx(id)
                if (i >= 0) modelMap[id]?.daily?.uvIndexMax?.getOrNull(i) else null
              },
            sunriseIso =
              activeIds.firstNotNullOfOrNull { id ->
                val i = dIdx(id)
                if (i >= 0) modelMap[id]?.daily?.sunrise?.getOrNull(i) else null
              },
            sunsetIso =
              activeIds.firstNotNullOfOrNull { id ->
                val i = dIdx(id)
                if (i >= 0) modelMap[id]?.daily?.sunset?.getOrNull(i) else null
              },
            byModel = snapshots,
          )
        }

      val ci = findClosestHourIndex(baseHours, utcOffset)
      val result =
        WeatherEnsemble(
          activeModels = activeIds,
          modelScores = scores,
          hours = hours,
          days = days,
          currentHourIndex = ci,
          updatedAtMillis = System.currentTimeMillis(),
          isBestMatchFallback = isFallback,
          utcOffsetSeconds = utcOffset,
        )
      ensembleCache[cacheKey] = CacheEntry(result, result.updatedAtMillis)
      if (ensembleCache.size > MAX_ENSEMBLE_CACHE_ENTRIES) {
        trimEnsembleCache()
      }
      result
    }

  suspend fun searchCities(query: String): List<CityLocation> =
    withContext(Dispatchers.IO) {
      val trimmed = query.trim()
      if (trimmed.length < 2) return@withContext emptyList()
      val cacheKey = trimmed.lowercase(Locale.ROOT)
      citySearchCache.get(cacheKey)?.let { return@withContext it }
      val response = geocodingApi.searchCity(name = trimmed)
      val mapped =
        response.results.orEmpty().map { dto ->
          CityLocation(
            name = dto.name,
            latitude = dto.latitude,
            longitude = dto.longitude,
            subtitle = listOfNotNull(dto.admin1, dto.country).filter { it.isNotBlank() }.joinToString(", "),
          )
        }
      citySearchCache.put(cacheKey, mapped)
      mapped
    }

  suspend fun fetchKpForecast(forceRefresh: Boolean = false): KpForecastResult? =
    runCatching { fetchKpForecastOrThrow(forceRefresh = forceRefresh) }.getOrNull()

  suspend fun fetchKpForecastOrThrow(
    nowMillis: Long = System.currentTimeMillis(),
    forceRefresh: Boolean = false,
  ): KpForecastResult =
    withContext(Dispatchers.IO) {
      if (!forceRefresh) {
        val cached = kpCache
        if (cached != null && nowMillis - cached.storedAtMillis < KP_CACHE_TTL_MS) {
          return@withContext cached.value
        }
      }
      coroutineScope {
        val threeDayDeferred = async {
          runCatching {
            rawJsonApi
              .getRaw("https://services.swpc.noaa.gov/products/noaa-planetary-k-index-forecast.json")
              .string()
          }.getOrNull()
        }
        val outlookDeferred = async {
          runCatching {
            rawJsonApi
              .getRaw("https://services.swpc.noaa.gov/text/27-day-outlook.txt")
              .string()
          }.getOrNull()
        }

        val threeDayRaw = threeDayDeferred.await()
        val outlookRaw = outlookDeferred.await()

        val points = threeDayRaw?.let { parseKpThreeHourJson(it) }.orEmpty()
        val outlookDays = outlookRaw?.let { parse27DayOutlook(it) }.orEmpty()

        if (points.isEmpty() && outlookDays.isEmpty()) {
          error("Не удалось получить данные геомагнитной активности NOAA")
        }

        val result = buildKpForecastResult(points, outlookDays, nowMillis)
        kpCache = CacheEntry(result, nowMillis)
        result
      }
    }

  suspend fun fetchMoonPhasesForYear(year: Int, forceRefresh: Boolean = false): List<MoonPhaseEvent> =
    withContext(Dispatchers.IO) {
      val nowMs = System.currentTimeMillis()
      if (!forceRefresh) {
        val cached = moonPhasesCache[year]
        if (cached != null && nowMs - cached.storedAtMillis < MOON_CACHE_TTL_MS) {
          return@withContext cached.value
        }
      }
      val raw =
        runCatching {
          rawJsonApi
            .getRaw("https://aa.usno.navy.mil/api/moon/phases/year?year=$year")
            .string()
        }.getOrNull() ?: return@withContext emptyList()
      val parsed = parseUsnoMoonPhasesJson(raw)
      if (parsed.isNotEmpty()) {
        moonPhasesCache[year] = CacheEntry(parsed, nowMs)
      }
      parsed
    }

  suspend fun fetchUpcomingMoonPhases(
    nowMillis: Long = System.currentTimeMillis(),
    forceRefresh: Boolean = false,
  ): List<MoonPhaseEvent> =
    withContext(Dispatchers.IO) {
      val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = nowMillis }
      val year = cal.get(Calendar.YEAR)
      val month = cal.get(Calendar.MONTH)
      coroutineScope {
        val currentYearDef = async { fetchMoonPhasesForYear(year, forceRefresh) }
        val nextYearDef =
          if (month >= Calendar.NOVEMBER) async { fetchMoonPhasesForYear(year + 1, forceRefresh) }
          else null
        val combined = currentYearDef.await() + (nextYearDef?.await() ?: emptyList())
        combined.filter { it.timeMillis >= nowMillis - 12 * 3600_000L }.sortedBy { it.timeMillis }
      }
    }

  suspend fun fetchUpcomingMoonPhasesCached(
    context: android.content.Context,
    nowMillis: Long = System.currentTimeMillis(),
    forceRefresh: Boolean = false,
  ): List<MoonPhaseEvent> =
    withContext(Dispatchers.IO) {
      val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = nowMillis }
      val year = cal.get(Calendar.YEAR)
      val years =
        if (cal.get(Calendar.MONTH) >= Calendar.NOVEMBER) listOf(year, year + 1)
        else listOf(year)
      val appCtx = context.applicationContext
      val all = ArrayList<MoonPhaseEvent>(112)
      for (y in years) {
        val diskCached = if (!forceRefresh) WeatherDiskCache.loadMoonPhases(appCtx, y) else null
        val list =
          if (!diskCached.isNullOrEmpty()) {
            diskCached
          } else {
            val fresh = fetchMoonPhasesForYear(y, forceRefresh = forceRefresh)
            if (fresh.isNotEmpty()) {
              WeatherDiskCache.saveMoonPhases(appCtx, y, fresh)
              fresh
            } else {
              WeatherDiskCache.loadMoonPhases(appCtx, y).orEmpty()
            }
          }
        all += list
      }
      all.filter { it.timeMillis >= nowMillis - 12 * 3600_000L }.sortedBy { it.timeMillis }
    }

  fun buildEvents(
    ensemble: WeatherEnsemble?,
    kpForecast: KpForecastResult?,
    unit: TempUnit,
    moonPhases: List<MoonPhaseEvent> = emptyList(),
  ): List<WeatherEventItem> {
    val list = mutableListOf<WeatherEventItem>()
    val now = System.currentTimeMillis()
    val current = ensemble?.hours?.getOrNull(ensemble.currentHourIndex)

    if (current != null) {
      val code = current.weatherCode
      if (isSnowCode(code)) {
        list +=
          WeatherEventItem(
            id = "wx_snow",
            emoji = "❄️",
            title = "Снег",
            subtitle = "Прогноз сейчас: ${formatTemp(current.tempC, unit)}, осадки ${formatPrecip(current.precipitationMm)}.",
            detail =
              "Это не астрономическое событие, а реальное погодное условие из текущего прогноза. Оно появляется только когда код погоды указывает снег.",
          )
      }
      if (isRainCode(code)) {
        list +=
          WeatherEventItem(
            id = "wx_rain",
            emoji = "🌧️",
            title = "Дождь",
            subtitle = "Осадки ${formatPrecip(current.precipitationMm)} · ветер ${formatWind(current.windSpeedKmh)}.",
            detail =
              "Событие появляется только при текущем коде дождя или ливня. Данные берутся из выбранного погодного ансамбля.",
          )
      }
      val isCloudyOrOvercast =
        (code != null && code in 2..3) || (current.cloudCover ?: 0.0) >= 50.0
      if (isCloudyOrOvercast) {
        val cloudPct = current.cloudCover?.roundToInt()
        val subtitle =
          when {
            cloudPct != null -> "Облачность около $cloudPct% · ${if (code == 3 || cloudPct >= 75) "пасмурно" else "переменная облачность"}."
            code == 3 -> "Пасмурное небо по текущему прогнозу."
            else -> "На небе преобладает облачность."
          }
        list +=
          WeatherEventItem(
            id = "wx_clouds",
            emoji = "☁️",
            title = "Облачно",
            subtitle = subtitle,
            detail =
              "Реальное состояние неба из погодного ансамбля. При пасмурной или облачной погоде фон затемняется, а на небе плывут облака вместо яркого солнца.",
          )
      }
      if ((current.windSpeedKmh ?: 0.0) >= 35.0) {
        list +=
          WeatherEventItem(
            id = "wx_wind",
            emoji = "💨",
            title = "Сильный ветер",
            subtitle = "Сейчас около ${formatWind(current.windSpeedKmh)}.",
            detail =
              "Это реальное погодное условие из прогноза. В приложении сильным ветром считается скорость от 35 км/ч.",
          )
      }
      if (code == 95 || code == 96 || code == 99) {
        list +=
          WeatherEventItem(
            id = "wx_storm",
            emoji = "⛈️",
            title = "Гроза",
            subtitle = "Грозовой код погоды · ${formatTemp(current.tempC, unit)}.",
            detail =
              "Гроза показывается только при соответствующем коду погоды условии, а не создаётся вручную.",
          )
      }
      if ((current.tempC ?: 99.0) <= -5.0) {
        list +=
          WeatherEventItem(
            id = "wx_frost",
            emoji = "🧊",
            title = "Мороз",
            subtitle = "Температура ${formatTemp(current.tempC, unit)}.",
            detail =
              "Мороз показывается только когда фактический текущий прогноз достигает −5 °C или ниже.",
          )
      }
      if (code != null && code in 45..49) {
        list +=
          WeatherEventItem(
            id = "wx_fog",
            emoji = "🌫️",
            title = "Туман",
            subtitle = "Погодный код указывает туман.",
            detail = "Туман появляется только при соответствующем погодном коде.",
          )
      }
    }

    if (kpForecast != null) {
      val kpStr = String.format(Locale.US, "%.1f", kpForecast.maxKp)
      if (kpForecast.maxKp >= 5.0) {
        list +=
          WeatherEventItem(
            id = "kp_storm",
            emoji = "🧲",
            title = "Геомагнитная буря",
            subtitle = "NOAA · Kp $kpStr",
            detail = "Это реальное геомагнитное предупреждение NOAA. Текущий прогноз достигает Kp $kpStr.",
            dateMillis = kpForecast.peakTimeMillis,
          )
      } else {
        list +=
          WeatherEventItem(
            id = "kp_calm",
            emoji = "🧲",
            title = "Геомагнитная активность",
            subtitle = "NOAA · максимум Kp $kpStr",
            detail = "По прогнозу NOAA сильной геомагнитной бури сейчас не ожидается.",
            dateMillis = kpForecast.peakTimeMillis,
          )
      }
    }

    val upcomingPhases = moonPhases.filter { it.timeMillis >= now - 6 * 3600_000L }
    val apiFull = upcomingPhases.firstOrNull { it.phaseType == "Full Moon" }
    val apiNew = upcomingPhases.firstOrNull { it.phaseType == "New Moon" }
    val apiQuarter =
      upcomingPhases.firstOrNull {
        it.phaseType == "First Quarter" || it.phaseType == "Last Quarter"
      }

    // Lunar cycle fallback (synodic epoch 2000-01-06 18:14 UTC) if USNO API isn't loaded yet
    val synodicPeriodDays = 29.530588853
    val dayMs = 86_400_000.0
    val phase = (((now - LUNAR_EPOCH_UTC_MILLIS) / dayMs) % synodicPeriodDays + synodicPeriodDays) % synodicPeriodDays
    val fullMoonOffset = ((synodicPeriodDays / 2.0 - phase + synodicPeriodDays) % synodicPeriodDays) * dayMs
    val newMoonOffset = ((synodicPeriodDays - phase + synodicPeriodDays) % synodicPeriodDays) * dayMs

    val fullMs = apiFull?.timeMillis ?: (now + fullMoonOffset.toLong())
    val fullSrc = if (apiFull != null) "USNO Astronomical API · ${apiFull.timeUtc} UTC" else "Расчёт по астрономическому циклу"
    list +=
      WeatherEventItem(
        id = "moon_full",
        emoji = "🌕",
        title = "Полнолуние",
        subtitle = fullSrc,
        detail =
          if (apiFull != null) "Точная дата полнолуния по данным USNO (${apiFull.isoDate}, ${apiFull.timeUtc} UTC). Вблизи полнолуния Луна освещена на 98–100%."
          else "Расчёт фазы Луны по астрономическому циклу. Вблизи полнолуния Луна будет ярче обычного.",
        dateMillis = fullMs,
      )

    val newMs = apiNew?.timeMillis ?: (now + newMoonOffset.toLong())
    val newSrc = if (apiNew != null) "USNO Astronomical API · ${apiNew.timeUtc} UTC" else "Расчёт по астрономическому циклу"
    list +=
      WeatherEventItem(
        id = "moon_new",
        emoji = "🌑",
        title = "Новолуние",
        subtitle = newSrc,
        detail =
          if (apiNew != null) "Точная дата новолуния по данным USNO (${apiNew.isoDate}, ${apiNew.timeUtc} UTC). Вблизи новолуния лунный свет минимален."
          else "Расчёт фазы Луны по астрономическому циклу. Вблизи новолуния лунный свет минимален.",
        dateMillis = newMs,
      )

    if (apiQuarter != null) {
      val isFirst = apiQuarter.phaseType == "First Quarter"
      list +=
        WeatherEventItem(
          id = "moon_quarter_${apiQuarter.isoDate}",
          emoji = if (isFirst) "🌓" else "🌗",
          title = if (isFirst) "Первая четверть Луны" else "Последняя четверть Луны",
          subtitle = "USNO Astronomical API · ${apiQuarter.timeUtc} UTC",
          detail = "Точное время фазы по данным Военно-морской обсерватории США (USNO): ${apiQuarter.isoDate}, ${apiQuarter.timeUtc} UTC.",
          dateMillis = apiQuarter.timeMillis,
        )
    }

    val todayStart =
      Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }.timeInMillis

    upcomingMeteorShowers(now).forEach { (id, title, rate, peakMs) ->
      list +=
        WeatherEventItem(
          id = id,
          emoji = "🌠",
          title = title,
          subtitle = "Пик метеорного потока · $rate",
          detail =
            "Ежегодный метеорный поток $title. Дата пика взята из астрономического календаря; реальная видимость зависит от облачности, засветки и положения Луны.",
          dateMillis = peakMs,
        )
    }

    upcomingEclipses(todayStart).forEach { e ->
      list +=
        WeatherEventItem(
          id = "eclipse_${e.date}",
          emoji = e.emoji,
          title = e.title,
          subtitle = "Астрономическое событие · NASA",
          detail =
            "${e.detail}. Видимость зависит от географического положения; приложение не утверждает, что событие будет видно из текущего города.",
          dateMillis = e.noonUtcMillis,
        )
    }

    return list.sortedBy { it.dateMillis ?: now }
  }

  internal fun scoreModels(
    data: Map<String, OpenMeteoResponse>,
    baseHours: List<String> = emptyList(),
    hourlyIndexByModel: Map<String, Map<String, Int>?> = emptyMap(),
  ): Map<String, Int> {
    val ids = data.keys.toList()
    val modelCount = ids.size
    if (modelCount < 2) return ids.associateWith { 100 }
    val tempLists = Array(modelCount) { idx -> data[ids[idx]]?.hourly?.temperature2m }
    val resolvedHours =
      if (baseHours.isNotEmpty()) baseHours
      else ids.firstNotNullOfOrNull { id -> data[id]?.hourly?.time?.takeIf { it.isNotEmpty() } }.orEmpty()
    val resolvedMaps =
      if (hourlyIndexByModel.isNotEmpty() || resolvedHours.isEmpty()) {
        hourlyIndexByModel
      } else {
        ids.associateWith { id ->
          val times = data[id]?.hourly?.time
          if (times == null || times == resolvedHours) null
          else times.withIndex().associate { (i, t) -> t to i }
        }
      }
    var minHours = 48
    if (resolvedHours.isNotEmpty()) {
      minHours = min(48, resolvedHours.size)
    } else {
      for (idx in 0 until modelCount) {
        val sz = tempLists[idx]?.size ?: 0
        if (sz < minHours) minHours = sz
      }
    }
    if (minHours <= 0) return ids.associateWith { 70 }

    val buf = DoubleArray(modelCount)
    val scores = LinkedHashMap<String, Int>(modelCount)
    for (mIdx in 0 until modelCount) {
      val mId = ids[mIdx]
      val tempsM = tempLists[mIdx]
      val mapM = resolvedMaps[mId]
      var err = 0.0
      var count = 0
      for (h in 0 until minHours) {
        val tmIdx = if (mapM != null && h < resolvedHours.size) mapM[resolvedHours[h]] ?: -1 else h
        val tm = if (tmIdx >= 0) tempsM?.getOrNull(tmIdx) else null
        if (tm == null || !tm.isFinite()) continue
        var otherCount = 0
        for (oIdx in 0 until modelCount) {
          if (oIdx == mIdx) continue
          val oId = ids[oIdx]
          val mapO = resolvedMaps[oId]
          val voIdx = if (mapO != null && h < resolvedHours.size) mapO[resolvedHours[h]] ?: -1 else h
          val v = if (voIdx >= 0) tempLists[oIdx]?.getOrNull(voIdx) else null
          if (v != null && v.isFinite()) {
            buf[otherCount++] = v
          }
        }
        if (otherCount == 0) continue
        Arrays.sort(buf, 0, otherCount)
        val mid = otherCount / 2
        val med = if (otherCount % 2 == 1) buf[mid] else (buf[mid - 1] + buf[mid]) * 0.5
        err += abs(tm - med)
        count++
      }
      scores[mId] =
        if (count > 0) {
          max(1, min(99, (100.0 * exp(-(err / count) / 3.2)).roundToInt()))
        } else {
          70
        }
    }
    return scores
  }

  private inline fun blendDouble(
    ids: List<String>,
    scores: Map<String, Int>,
    selector: (String) -> Double?,
  ): Double? {
    var sum = 0.0
    var weightSum = 0.0
    for (id in ids) {
      val v = selector(id)
      if (v != null && v.isFinite()) {
        val w = max(1, scores[id] ?: 50).toDouble()
        sum += v * w
        weightSum += w
      }
    }
    return if (weightSum > 0.0) sum / weightSum else null
  }

  private inline fun weightedModeInt(
    ids: List<String>,
    scores: Map<String, Int>,
    selector: (String) -> Int?,
  ): Int? {
    val votes = LinkedHashMap<Int, Int>()
    for (id in ids) {
      val v = selector(id) ?: continue
      val w = max(1, scores[id] ?: 50)
      votes[v] = (votes[v] ?: 0) + w
    }
    return votes.maxByOrNull { it.value }?.key
  }

  companion object {
    internal fun findClosestHourIndex(times: List<String>, utcOffsetSeconds: Int): Int {
      if (times.isEmpty()) return 0
      val parser = HOURLY_ISO_FORMATTER.get()!!
      val localNowMillis = System.currentTimeMillis() + utcOffsetSeconds * 1000L
      var bestIndex = 0
      var bestDist = Long.MAX_VALUE
      for (i in times.indices) {
        val parsed = runCatching { parser.parse(times[i])?.time }.getOrNull() ?: continue
        val dist = abs(parsed - localNowMillis)
        if (dist < bestDist) {
          bestDist = dist
          bestIndex = i
        }
      }
      return bestIndex
    }
    private const val ENSEMBLE_CACHE_TTL_MS = 2 * 60 * 1000L
    private const val KP_CACHE_TTL_MS = 5 * 60 * 1000L
    private const val MOON_CACHE_TTL_MS = 12 * 60 * 60 * 1000L
    private const val MAX_ENSEMBLE_CACHE_ENTRIES = 12

    private data class CacheEntry<T>(
      val value: T,
      val storedAtMillis: Long,
    )

    private val VALID_PROVIDER_IDS: Set<String> = WEATHER_PROVIDERS.mapTo(HashSet()) { it.id }
    private val ensembleCache = ConcurrentHashMap<String, CacheEntry<WeatherEnsemble>>()
    @Volatile private var kpCache: CacheEntry<KpForecastResult>? = null
    private val moonPhasesCache = ConcurrentHashMap<Int, CacheEntry<List<MoonPhaseEvent>>>()
    private val citySearchCache = LruCache<String, List<CityLocation>>(24)

    fun clearInMemoryCaches() {
      ensembleCache.clear()
      kpCache = null
      moonPhasesCache.clear()
      citySearchCache.evictAll()
    }

    private fun ensembleCacheKey(city: CityLocation, modelIds: List<String>): String =
      String.format(
        Locale.US,
        "%.3f_%.3f:%s",
        city.latitude,
        city.longitude,
        modelIds.joinToString(","),
      )

    private fun trimEnsembleCache() {
      val now = System.currentTimeMillis()
      val iterator = ensembleCache.entries.iterator()
      while (iterator.hasNext()) {
        val entry = iterator.next()
        if (now - entry.value.storedAtMillis >= ENSEMBLE_CACHE_TTL_MS) {
          iterator.remove()
        }
      }
      if (ensembleCache.size > MAX_ENSEMBLE_CACHE_ENTRIES) {
        ensembleCache.entries
          .sortedBy { it.value.storedAtMillis }
          .take(ensembleCache.size - MAX_ENSEMBLE_CACHE_ENTRIES)
          .forEach { ensembleCache.remove(it.key) }
      }
    }

    private val HOURLY_ISO_FORMATTER =
      ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }
      }

    private val KP_ISO_FORMATTER =
      ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }
      }

    private val KP_ALT_FORMATTER =
      ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }
      }

    private val LUNAR_EPOCH_UTC_MILLIS: Long by lazy {
      Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        set(2000, Calendar.JANUARY, 6, 18, 14, 0)
        set(Calendar.MILLISECOND, 0)
      }.timeInMillis
    }

    private data class MeteorShower(val name: String, val month: Int, val day: Int, val rate: String)
    internal data class EclipseData(
      val date: String,
      val emoji: String,
      val title: String,
      val detail: String,
      val noonUtcMillis: Long,
    )

    internal data class MeteorOccurrence(
      val id: String,
      val title: String,
      val rate: String,
      val peakMillis: Long,
    )

    private val METEOR_SHOWERS =
      listOf(
        MeteorShower("Квадрантиды", 1, 3, "до 80 метеоров в час"),
        MeteorShower("Лириды", 4, 22, "до 18 метеоров в час"),
        MeteorShower("Эта-Аквариды", 5, 6, "до 50 метеоров в час"),
        MeteorShower("Персеиды", 8, 12, "до 100 метеоров в час"),
        MeteorShower("Ориониды", 10, 21, "до 20 метеоров в час"),
        MeteorShower("Леониды", 11, 17, "до 15 метеоров в час"),
        MeteorShower("Геминиды", 12, 14, "до 150 метеоров в час"),
        MeteorShower("Урсиды", 12, 22, "до 10 метеоров в час"),
      )

    internal fun upcomingMeteorShowers(nowMillis: Long = System.currentTimeMillis()): List<MeteorOccurrence> {
      val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
      val currentYear = calNow.get(Calendar.YEAR)
      val todayStart =
        Calendar.getInstance().apply {
          timeInMillis = nowMillis
          set(Calendar.HOUR_OF_DAY, 0)
          set(Calendar.MINUTE, 0)
          set(Calendar.SECOND, 0)
          set(Calendar.MILLISECOND, 0)
        }.timeInMillis
      val reusableCal = Calendar.getInstance()
      return METEOR_SHOWERS.map { (name, month, day, rate) ->
        reusableCal.set(currentYear, month - 1, day, 12, 0, 0)
        reusableCal.set(Calendar.MILLISECOND, 0)
        if (reusableCal.timeInMillis < todayStart) {
          reusableCal.set(Calendar.YEAR, currentYear + 1)
        }
        MeteorOccurrence(
          id = "meteor_$name",
          title = name,
          rate = rate,
          peakMillis = reusableCal.timeInMillis,
        )
      }
    }

    private val NASA_ECLIPSES: List<EclipseData> by lazy {
      val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
      val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
      fun utcMillis(date: String, hour: Int = 12, minute: Int = 0): Long =
        fmt.parse(date)?.let { d ->
          cal.time = d
          cal.set(Calendar.HOUR_OF_DAY, hour)
          cal.set(Calendar.MINUTE, minute)
          cal.set(Calendar.SECOND, 0)
          cal.set(Calendar.MILLISECOND, 0)
          cal.timeInMillis
        } ?: 0L

      listOf(
        EclipseData("2026-02-17", "🌘", "Кольцеобразное солнечное затмение", "NASA: кольцеобразное солнечное затмение 17 февраля 2026 года", utcMillis("2026-02-17", 12, 12)),
        EclipseData("2026-03-03", "🌑", "Полное лунное затмение", "NASA: полное лунное затмение 3 марта 2026 года", utcMillis("2026-03-03", 11, 34)),
        EclipseData("2026-08-12", "🌒", "Полное солнечное затмение", "NASA: полное солнечное затмение 12 августа 2026 года", utcMillis("2026-08-12", 17, 33)),
        EclipseData("2026-08-28", "🌘", "Частное лунное затмение", "NASA: частное лунное затмение 28 августа 2026 года", utcMillis("2026-08-28", 4, 13)),
        EclipseData("2027-02-06", "🌘", "Кольцеобразное солнечное затмение", "NASA: кольцеобразное солнечное затмение 6 февраля 2027 года", utcMillis("2027-02-06", 16, 0)),
        EclipseData("2027-02-20", "🌑", "Полутеневое лунное затмение", "NASA: полутеневое лунное затмение 20 февраля 2027 года", utcMillis("2027-02-20", 23, 13)),
        EclipseData("2027-07-18", "🌑", "Полутеневое лунное затмение", "NASA: полутеневое лунное затмение 18 июля 2027 года", utcMillis("2027-07-18", 16, 3)),
        EclipseData("2027-08-02", "🌒", "Полное солнечное затмение", "NASA: полное солнечное затмение 2 августа 2027 года", utcMillis("2027-08-02", 10, 7)),
        EclipseData("2027-08-17", "🌑", "Полутеневое лунное затмение", "NASA: полутеневое лунное затмение 17 августа 2027 года", utcMillis("2027-08-17", 7, 14)),
        EclipseData("2028-01-12", "🌘", "Частное лунное затмение", "NASA: частное лунное затмение 12 января 2028 года", utcMillis("2028-01-12", 4, 13)),
        EclipseData("2028-01-26", "🌘", "Кольцеобразное солнечное затмение", "NASA: кольцеобразное солнечное затмение 26 января 2028 года", utcMillis("2028-01-26", 15, 8)),
        EclipseData("2028-07-06", "🌘", "Частное лунное затмение", "NASA: частное лунное затмение 6 июля 2028 года", utcMillis("2028-07-06", 18, 23)),
        EclipseData("2028-07-22", "🌒", "Полное солнечное затмение", "NASA: полное солнечное затмение 22 июля 2028 года", utcMillis("2028-07-22", 2, 56)),
        EclipseData("2028-12-31", "🌑", "Полное лунное затмение", "NASA: полное лунное затмение 31 декабря 2028 года", utcMillis("2028-12-31", 16, 52)),
        EclipseData("2029-01-14", "🌘", "Частное солнечное затмение", "NASA: частное солнечное затмение 14 января 2029 года", utcMillis("2029-01-14", 17, 13)),
        EclipseData("2029-06-12", "🌘", "Частное солнечное затмение", "NASA: частное солнечное затмение 12 июня 2029 года", utcMillis("2029-06-12", 4, 5)),
        EclipseData("2029-06-26", "🌑", "Полное лунное затмение", "NASA: полное лунное затмение 26 июня 2029 года", utcMillis("2029-06-26", 3, 22)),
        EclipseData("2029-07-11", "🌘", "Частное солнечное затмение", "NASA: частное солнечное затмение 11 июля 2029 года", utcMillis("2029-07-11", 15, 37)),
        EclipseData("2029-12-05", "🌘", "Частное солнечное затмение", "NASA: частное солнечное затмение 5 декабря 2029 года", utcMillis("2029-12-05", 16, 14)),
        EclipseData("2029-12-20", "🌑", "Полное лунное затмение", "NASA: полное лунное затмение 20 декабря 2029 года", utcMillis("2029-12-20", 22, 42)),
      )
    }

    internal fun upcomingEclipses(todayStartMillis: Long): List<EclipseData> =
      NASA_ECLIPSES.filter { it.noonUtcMillis >= todayStartMillis }

    internal fun parseUsnoMoonPhasesJson(rawJson: String): List<MoonPhaseEvent> {
      val root = runCatching { org.json.JSONObject(rawJson) }.getOrNull() ?: return emptyList()
      val arr = root.optJSONArray("phasedata") ?: return emptyList()
      val utcFmt =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }
      val out = ArrayList<MoonPhaseEvent>(arr.length())
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val phaseType = obj.optString("phase").trim()
        val year = obj.optInt("year", 0)
        val month = obj.optInt("month", 0)
        val day = obj.optInt("day", 0)
        val isoDateFromField = obj.optString("date").trim()
        val timeUtc = obj.optString("time").trim().ifBlank { "12:00" }

        val isoDate =
          when {
            year in 2000..2100 && month in 1..12 && day in 1..31 ->
              String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
            Regex("""^\d{4}-\d{2}-\d{2}$""").matches(isoDateFromField) -> isoDateFromField
            else -> continue
          }
        if (phaseType.isBlank()) continue
        val millis =
          runCatching { utcFmt.parse("$isoDate $timeUtc")?.time }.getOrNull() ?: continue
        out +=
          MoonPhaseEvent(
            phaseType = phaseType,
            isoDate = isoDate,
            timeUtc = timeUtc,
            timeMillis = millis,
            isFromApi = true,
          )
      }
      return out.sortedBy { it.timeMillis }
    }

    internal data class OutlookRow(
      val isoDate: String,
      val radioFlux: Int?,
      val aIndex: Int?,
      val largestKp: Double,
    )

    private val MONTH_MAP =
      mapOf(
        "jan" to 1,
        "feb" to 2,
        "mar" to 3,
        "apr" to 4,
        "may" to 5,
        "jun" to 6,
        "jul" to 7,
        "aug" to 8,
        "sep" to 9,
        "oct" to 10,
        "nov" to 11,
        "dec" to 12,
      )

    private val OUTLOOK_LINE_REGEX =
      Regex("""^\s*(\d{4})\s+([A-Za-z]{3})\s+(\d{1,2})\s+(-?\d+)\s+(-?\d+)\s+(\d+(?:\.\d+)?)\s*$""")

    internal fun parseKpThreeHourJson(body: String): List<KpThreeHourPoint> {
      val arr = runCatching { JSONArray(body) }.getOrNull() ?: return emptyList()
      val isoParser = KP_ISO_FORMATTER.get()!!
      val altParser = KP_ALT_FORMATTER.get()!!

      val points = ArrayList<KpThreeHourPoint>(arr.length())
      for (i in 0 until arr.length()) {
        val item = arr.opt(i) ?: continue
        var timeTag: String? = null
        var kpVal: Double? = null
        var status = "predicted"
        var noaaScale: String? = null
        when (item) {
          is JSONArray -> {
            timeTag = item.optString(0)
            kpVal = item.optString(1).toDoubleOrNull() ?: item.optDouble(1, Double.NaN)
            status = item.optString(2).ifBlank { "predicted" }
            val rawScale = if (item.isNull(3)) null else item.optString(3)
            noaaScale = rawScale?.takeIf { it.isNotBlank() && it != "null" }
          }
          is org.json.JSONObject -> {
            timeTag = item.optString("time_tag")
            kpVal = item.optString("kp").toDoubleOrNull() ?: item.optDouble("kp", Double.NaN)
            status = item.optString("observed").ifBlank { "predicted" }
            val rawScale = if (item.isNull("noaa_scale")) null else item.optString("noaa_scale")
            noaaScale = rawScale?.takeIf { it.isNotBlank() && it != "null" }
          }
        }
        if (timeTag.isNullOrBlank() || kpVal == null || !kpVal.isFinite()) continue
        val normalized = timeTag.trim().replace(' ', 'T').let { if (it.endsWith("Z")) it else "${it}Z" }
        val millis =
          runCatching { isoParser.parse(normalized)?.time }.getOrNull()
            ?: runCatching { altParser.parse(timeTag.trim())?.time }.getOrNull()
            ?: continue
        points += KpThreeHourPoint(
          timeMillis = millis,
          kp = kpVal.coerceIn(0.0, 9.0),
          status = status,
          noaaScale = noaaScale,
        )
      }
      return points.sortedBy { it.timeMillis }
    }

    internal fun parse27DayOutlook(body: String): List<OutlookRow> {
      val rows = ArrayList<OutlookRow>(27)
      body.lineSequence().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(":")) return@forEach
        val match = OUTLOOK_LINE_REGEX.matchEntire(trimmed) ?: return@forEach
        val year = match.groupValues[1].toIntOrNull() ?: return@forEach
        val month = MONTH_MAP[match.groupValues[2].lowercase(Locale.US)] ?: return@forEach
        val day = match.groupValues[3].toIntOrNull() ?: return@forEach
        val flux = match.groupValues[4].toIntOrNull()
        val aIdx = match.groupValues[5].toIntOrNull()
        val kp = match.groupValues[6].toDoubleOrNull()?.coerceIn(0.0, 9.0) ?: return@forEach
        val isoDate = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
        rows += OutlookRow(isoDate = isoDate, radioFlux = flux, aIndex = aIdx, largestKp = kp)
      }
      return rows
    }

    internal fun buildKpForecastResult(
      points: List<KpThreeHourPoint>,
      outlookRows: List<OutlookRow>,
      nowMillis: Long = System.currentTimeMillis(),
      timeZone: TimeZone = TimeZone.getDefault(),
    ): KpForecastResult {
      val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
      val pointsByDate = points.groupBy { dateFmt.format(it.timeMillis) }
      val outlookByDate = outlookRows.associateBy { it.isoDate }

      val days = ArrayList<KpDayForecast>(7)
      val cal = Calendar.getInstance(timeZone).apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }

      for (offset in 0 until 7) {
        val dayMillis = cal.timeInMillis
        val isoDate = dateFmt.format(dayMillis)
        val dayPoints = pointsByDate[isoDate].orEmpty()
        val outlook = outlookByDate[isoDate]
        val hourlyMax = dayPoints.maxOfOrNull { it.kp }
        val outlookMax = outlook?.largestKp
        val maxKp = listOfNotNull(hourlyMax, outlookMax).maxOrNull()
        if (maxKp != null) {
          days += KpDayForecast(
            isoDate = isoDate,
            dateMillis = dayMillis,
            maxKp = maxKp,
            aIndex = outlook?.aIndex,
            radioFlux = outlook?.radioFlux,
            hourlyPoints = dayPoints,
          )
        }
        cal.add(Calendar.DAY_OF_YEAR, 1)
      }

      // Current Kp: latest point that started at or before now (or earliest point if all in future)
      val currentPoint =
        points.lastOrNull { it.timeMillis <= nowMillis }
          ?: points.minByOrNull { abs(it.timeMillis - nowMillis) }

      val upcomingPoints = points.filter { it.timeMillis > nowMillis - 3 * 3600_000L }
      val bestThreeHour = upcomingPoints.maxByOrNull { it.kp }
      val bestDay = days.maxByOrNull { it.maxKp }

      val overallMaxKp: Double
      val overallPeakMillis: Long
      if (bestDay != null && (bestThreeHour == null || bestDay.maxKp > bestThreeHour.kp)) {
        overallMaxKp = bestDay.maxKp
        overallPeakMillis = bestDay.hourlyPoints.maxByOrNull { it.kp }?.timeMillis ?: bestDay.dateMillis
      } else if (bestThreeHour != null) {
        overallMaxKp = bestThreeHour.kp
        overallPeakMillis = bestThreeHour.timeMillis
      } else {
        overallMaxKp = currentPoint?.kp ?: 0.0
        overallPeakMillis = nowMillis
      }

      return KpForecastResult(
        maxKp = overallMaxKp,
        peakTimeMillis = overallPeakMillis,
        currentKp = currentPoint?.kp ?: days.firstOrNull()?.maxKp,
        days = days,
        updatedAtMillis = nowMillis,
      )
    }
  }
}
