package com.example.data.model

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt

@Immutable
data class CityLocation(
  val name: String,
  val latitude: Double,
  val longitude: Double,
  val subtitle: String = "",
)

enum class TempUnit(val key: String, val label: String) {
  CELSIUS("c", "°C"),
  FAHRENHEIT("f", "°F");

  companion object {
    fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: CELSIUS
  }
}

enum class ThemePreference(val key: String, val label: String) {
  AUTO("auto", "Авто"),
  LIGHT("light", "День"),
  DARK("dark", "Ночь");

  companion object {
    fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: AUTO
  }
}

enum class SnowMode(val key: String, val label: String) {
  WEATHER("weather", "По погоде"),
  ALWAYS("always", "Всегда"),
  OFF("off", "Выкл.");

  companion object {
    fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: WEATHER
  }
}

enum class MainTab(val label: String, val iconEmoji: String) {
  WEATHER("Погода", "🌤"),
  EVENTS("События", "✨"),
  SETTINGS("Настройки", "⚙️"),
}

@Immutable
data class WeatherProviderInfo(
  val id: String,
  val name: String,
  val org: String,
  val icon: String,
)

val WEATHER_PROVIDERS =
  listOf(
    WeatherProviderInfo(
      "ecmwf_ifs025",
      "ECMWF IFS",
      "European Centre for Medium-Range Weather Forecasts · Европа",
      "🇪🇺",
    ),
    WeatherProviderInfo(
      "gfs_seamless",
      "NOAA GFS",
      "National Weather Service / NOAA · США",
      "🇺🇸",
    ),
    WeatherProviderInfo(
      "icon_seamless",
      "DWD ICON",
      "Deutscher Wetterdienst · Германия",
      "🇩🇪",
    ),
    WeatherProviderInfo(
      "meteofrance_seamless",
      "Météo-France",
      "Météo-France · Франция",
      "🇫🇷",
    ),
    WeatherProviderInfo(
      "gem_seamless",
      "GEM",
      "Environment and Climate Change Canada · Канада",
      "🇨🇦",
    ),
    WeatherProviderInfo(
      "jma_seamless",
      "JMA",
      "Japan Meteorological Agency · Япония",
      "🇯🇵",
    ),
    WeatherProviderInfo(
      "ukmo_seamless",
      "UK Met Office",
      "Met Office · Великобритания",
      "🇬🇧",
    ),
    WeatherProviderInfo(
      "google_weathernext2",
      "Google WeatherNext 2",
      "Google DeepMind · через Open-Meteo",
      "G",
    ),
  )

val DEFAULT_MODELS =
  listOf(
    "ecmwf_ifs025",
    "gfs_seamless",
    "icon_seamless",
    "meteofrance_seamless",
    "google_weathernext2",
  )

val DEFAULT_CITY = CityLocation(name = "Москва", latitude = 55.75, longitude = 37.62)

@Immutable
data class UserSettings(
  val city: CityLocation = DEFAULT_CITY,
  val citySet: Boolean = false,
  val unit: TempUnit = TempUnit.CELSIUS,
  val theme: ThemePreference = ThemePreference.AUTO,
  val snowMode: SnowMode = SnowMode.ALWAYS,
  val weatherFxEnabled: Boolean = true,
  val soundsEnabled: Boolean = true,
  val hapticsEnabled: Boolean = true,
  val selectedModels: List<String> = DEFAULT_MODELS,
  val favorites: List<CityLocation> = emptyList(),
  val tutorialSeen: Boolean = false,
  val notificationSetupDone: Boolean = false,
  val frostAlertEnabled: Boolean = true,
  val frostThresholdC: Int = -5,
  val stormAlertEnabled: Boolean = true,
  val stormThresholdKp: Int = 5,
  val moonPhaseAlertEnabled: Boolean = true,
  val eclipseAlertEnabled: Boolean = true,
  val meteorAlertEnabled: Boolean = true,
  val eventLeadDays: Int = 3,
  val dailyCountdownEnabled: Boolean = false,
  val dailyReportEnabled: Boolean = true,
  val dailyReportHour: Int = 8,
  val dailyReportMinute: Int = 0,
  val lastFrostAlertDate: String = "",
  val lastFrostVariantIndex: Int = -1,
  val lastStormAlertDate: String = "",
  val lastDailyReportDate: String = "",
  val sentEventAlerts: Map<String, String> = emptyMap(),
)

@Immutable
data class MoonPhaseEvent(
  val phaseType: String,
  val isoDate: String,
  val timeUtc: String,
  val timeMillis: Long,
  val isFromApi: Boolean = true,
)

@Immutable
data class HourlyForecast(
  val isoTime: String,
  val tempC: Double?,
  val apparentTempC: Double?,
  val humidity: Double?,
  val precipitationMm: Double?,
  val windSpeedKmh: Double?,
  val weatherCode: Int?,
  val isDay: Int?,
  val cloudCover: Double?,
  val windDirectionDeg: Double? = null,
)

@Immutable
data class ModelDaySnapshot(
  val modelId: String,
  val modelName: String,
  val tempMaxC: Double?,
  val tempMinC: Double?,
  val precipitationMm: Double?,
  val windMaxKmh: Double?,
  val weatherCode: Int?,
  val score: Int,
)

@Immutable
data class DailyForecast(
  val isoDate: String,
  val tempMaxC: Double?,
  val tempMinC: Double?,
  val precipitationMm: Double?,
  val windMaxKmh: Double?,
  val weatherCode: Int?,
  val uvIndexMax: Double?,
  val sunriseIso: String?,
  val sunsetIso: String?,
  val byModel: List<ModelDaySnapshot>,
)

@Immutable
data class WeatherEnsemble(
  val activeModels: List<String>,
  val modelScores: Map<String, Int>,
  val hours: List<HourlyForecast>,
  val days: List<DailyForecast>,
  val currentHourIndex: Int,
  val updatedAtMillis: Long,
  val isBestMatchFallback: Boolean = false,
  val utcOffsetSeconds: Int = 0,
)

@Immutable
data class WeatherEventItem(
  val id: String,
  val emoji: String,
  val title: String,
  val subtitle: String,
  val detail: String,
  val dateMillis: Long? = null,
)

@Immutable
data class KpThreeHourPoint(
  val timeMillis: Long,
  val kp: Double,
  val status: String = "predicted",
  val noaaScale: String? = null,
)

@Immutable
data class KpDayForecast(
  val isoDate: String,
  val dateMillis: Long,
  val maxKp: Double,
  val aIndex: Int? = null,
  val radioFlux: Int? = null,
  val hourlyPoints: List<KpThreeHourPoint> = emptyList(),
)

@Immutable
data class KpForecastResult(
  val maxKp: Double,
  val peakTimeMillis: Long,
  val currentKp: Double? = null,
  val days: List<KpDayForecast> = emptyList(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Immutable
data class KpLevelInfo(
  val scale: String,
  val title: String,
  val summary: String,
  val severityLevel: Int,
)

fun classifyKp(kp: Double): KpLevelInfo =
  when {
    kp >= 8.5 ->
      KpLevelInfo(
        scale = "G5",
        title = "Экстремальная буря",
        summary = "Экстремальное возмущение магнитосферы. Возможны перебои связи и яркие сияния даже в низких широтах.",
        severityLevel = 5,
      )
    kp >= 7.5 ->
      KpLevelInfo(
        scale = "G4",
        title = "Очень сильная буря",
        summary = "Сильная магнитная буря. Метеозависимым людям стоит снизить нагрузки и больше отдыхать.",
        severityLevel = 4,
      )
    kp >= 6.5 ->
      KpLevelInfo(
        scale = "G3",
        title = "Сильная буря",
        summary = "Заметная геомагнитная буря. Возможны перепады самочувствия и полярные сияния в средних широтах.",
        severityLevel = 3,
      )
    kp >= 5.5 ->
      KpLevelInfo(
        scale = "G2",
        title = "Умеренная буря",
        summary = "Умеренная магнитная буря. У чувствительных людей возможна лёгкая усталость или головная боль.",
        severityLevel = 2,
      )
    kp >= 4.67 ->
      KpLevelInfo(
        scale = "G1",
        title = "Слабая буря",
        summary = "Небольшая геомагнитная буря. Для большинства людей проходит почти незаметно.",
        severityLevel = 1,
      )
    kp >= 3.67 ->
      KpLevelInfo(
        scale = "Kp 4",
        title = "Возмущения",
        summary = "Повышенная геомагнитная активность на границе бури, магнитосфера слегка возбуждена.",
        severityLevel = 0,
      )
    else ->
      KpLevelInfo(
        scale = "G0",
        title = "Спокойно",
        summary = "Магнитное поле Земли спокойное. Геомагнитных бурь не ожидается.",
        severityLevel = -1,
      )
  }

fun formatKp(kp: Double): String {
  val rounded = (kp * 10.0).roundToInt() / 10.0
  return if (rounded % 1.0 == 0.0) "${rounded.toInt()}" else String.format(java.util.Locale.US, "%.1f", rounded)
}

data class WeatherVisual(val emoji: String, val label: String)

fun weatherVisual(code: Int?, isNight: Boolean = false): WeatherVisual {
  if (code == null) return WeatherVisual(if (isNight) "🌙" else "🌤", "Нет данных")
  if (isNight) {
    return when {
      code == 0 -> WeatherVisual("🌙", "Ночь · Ясно")
      code == 1 -> WeatherVisual("🌙", "Ночь · Малооблачно")
      code == 2 -> WeatherVisual("☁️🌙", "Ночь · Облачно")
      code == 3 -> WeatherVisual("☁️", "Ночь · Пасмурно")
      code < 50 -> WeatherVisual("🌫", "Ночь · Туман")
      code < 60 -> WeatherVisual("🌧", "Ночь · Морось")
      code < 70 -> WeatherVisual("🌧", "Ночь · Дождливо")
      code < 78 -> WeatherVisual("🌨", "Ночь · Снег")
      code < 85 -> WeatherVisual("🌧", "Ночь · Ливень")
      code < 90 -> WeatherVisual("🌨", "Ночь · Снегопад")
      else -> WeatherVisual("⛈", "Ночь · Гроза")
    }
  }
  return when {
    code == 0 -> WeatherVisual("☀️", "Ясно")
    code == 1 -> WeatherVisual("🌤", "Малооблачно")
    code == 2 -> WeatherVisual("⛅", "Переменная облачность")
    code == 3 -> WeatherVisual("☁️", "Пасмурно")
    code < 50 -> WeatherVisual("🌫", "Туман")
    code < 60 -> WeatherVisual("🌦", "Морось")
    code < 70 -> WeatherVisual("🌧", "Дождь")
    code < 78 -> WeatherVisual("🌨", "Снег")
    code < 85 -> WeatherVisual("🌧", "Ливень")
    code < 90 -> WeatherVisual("🌨", "Снегопад")
    else -> WeatherVisual("⛈", "Гроза")
  }
}

fun isSnowCode(code: Int?): Boolean {
  if (code == null) return false
  return (code in 71..77) || code == 85 || code == 86
}

fun isRainCode(code: Int?): Boolean {
  if (code == null) return false
  return (code in 51..67) || (code in 80..82)
}

fun isStormCode(code: Int?): Boolean {
  if (code == null) return false
  return code >= 95
}

fun isFogCode(code: Int?): Boolean {
  if (code == null) return false
  return code in 45..49
}

fun formatTemp(tempC: Double?, unit: TempUnit): String {
  if (tempC == null || !tempC.isFinite()) return "–"
  val converted = if (unit == TempUnit.FAHRENHEIT) tempC * 9.0 / 5.0 + 32.0 else tempC
  return "${converted.roundToInt()}°"
}

fun formatWind(windKmh: Double?): String {
  if (windKmh == null || !windKmh.isFinite()) return "–"
  return "${windKmh.roundToInt()} км/ч"
}

fun formatPrecip(precipMm: Double?): String {
  if (precipMm == null || !precipMm.isFinite()) return "–"
  val rounded = (precipMm * 10.0).roundToInt() / 10.0
  return if (rounded % 1.0 == 0.0) "${rounded.toInt()} мм" else "$rounded мм"
}

fun simpleWeatherSummary(
  code: Int?,
  hiC: Double?,
  loC: Double?,
  windKmh: Double?,
  unit: TempUnit,
): String {
  val hiStr = formatTemp(hiC, unit)
  val loStr = formatTemp(loC, unit)
  return when {
    isSnowCode(code) ->
      "ожидается снег, температура около $hiStr днём и $loStr ночью. Если собираетесь выходить, лучше учитывать скользкие участки."
    isRainCode(code) ->
      "ожидаются осадки. Возьмите что-то от дождя; ветер до ${formatWind(windKmh)}."
    code != null && code in 45..49 ->
      "будет туманно — видимость может быть хуже обычного."
    code != null && code in 3..49 ->
      "облачно или пасмурно, но без сильных осадков по этому прогнозу."
    hiC != null && hiC >= 28.0 ->
      "жарко: днём около $hiStr. Лучше не забыть про воду и защиту от солнца."
    loC != null && loC <= 0.0 ->
      "холодно: ночью около $loStr. Возможен гололёд на холодных поверхностях."
    else ->
      "погода спокойная: днём около $hiStr, ночью около $loStr."
  }
}
