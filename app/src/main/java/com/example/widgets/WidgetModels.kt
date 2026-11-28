package com.example.widgets

import com.example.data.model.CityLocation
import com.example.data.model.KpForecastResult
import com.example.data.model.TempUnit
import com.example.data.model.WeatherEnsemble
import com.example.data.model.formatPrecip
import com.example.data.model.formatTemp
import com.example.data.model.formatWind
import com.example.data.model.isRainCode
import com.example.data.model.isSnowCode
import com.example.data.model.isStormCode
import com.example.data.model.weatherVisual
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class WidgetKind(
  val key: String,
  val title: String,
  val subtitle: String,
  val previewEmoji: String,
) {
  ATMOSPHERE(
    key = "atmosphere",
    title = "Ветер и влажность",
    subtitle = "Круговой компас ветра и дуга влажности",
    previewEmoji = "💨",
  ),
  MAGNETIC_STORM(
    key = "magnetic_storm",
    title = "Магнитные бури (Kp)",
    subtitle = "Индекс Kp NOAA, макс/мин и плавный график",
    previewEmoji = "🧲",
  ),
  TEMP_WEATHER(
    key = "temp_weather",
    title = "Погода и температура",
    subtitle = "Горная дымка, контурная иконка и 5 часов",
    previewEmoji = "🌤",
  ),
  MOON_PHASE(
    key = "moon_phase",
    title = "Фазы луны и свет",
    subtitle = "Орбитальное кольцо Луны, % света, восход и закат",
    previewEmoji = "🌔",
  ),
  ALL_IN_ONE(
    key = "all_in_one",
    title = "Всё сразу",
    subtitle = "Температура, ветер, влага, Kp и лента часов",
    previewEmoji = "✨",
  ),
  HOURLY_PRECIP(
    key = "hourly_precip",
    title = "Почасовой прогноз",
    subtitle = "Капсула «Сейчас», кривая и плашка осадков",
    previewEmoji = "🌧",
  );

  companion object {
    fun fromKey(key: String?): WidgetKind =
      entries.firstOrNull { it.key == key } ?: TEMP_WEATHER
  }
}

enum class WidgetGlassStyle(
  val key: String,
  val label: String,
  val description: String,
) {
  ULTRA_LIGHT("ultra", "Ультра-лёгкое", "Максимальная прозрачность поверх обоев"),
  SMOKY("smoky", "Дымчатое", "Полупрозрачное дымчатое стекло с мягкой рамкой"),
  FROSTED("frosted", "Матовое", "Повышенный контраст для ярких обоев");

  companion object {
    fun fromKey(key: String?): WidgetGlassStyle =
      entries.firstOrNull { it.key == key } ?: SMOKY
  }
}

enum class WidgetTapAction(
  val key: String,
  val label: String,
  val description: String,
) {
  REFRESH("refresh", "Обновлять по тапу", "Обновляет погоду прямо на виджете без лишних кнопок"),
  OPEN_APP("open_app", "Открывать приложение", "Открывает нужный экран и синхронизирует данные");

  companion object {
    fun fromKey(key: String?): WidgetTapAction =
      entries.firstOrNull { it.key == key } ?: REFRESH
  }
}

fun defaultShowCityForKind(kind: WidgetKind): Boolean =
  when (kind) {
    WidgetKind.ATMOSPHERE -> true
    else -> false
  }

data class WidgetGlassTint(
  val id: String,
  val name: String,
  val swatchArgb: Int,
  val tintTopArgb: Int,
  val tintBottomArgb: Int,
  val accentArgb: Int,
  val rimArgb: Int,
)

const val DEFAULT_WIDGET_TINT_ID = "smoky_graphite"

val WIDGET_GLASS_PALETTE: List<WidgetGlassTint> =
  listOf(
    // 1
    WidgetGlassTint("smoky_graphite", "Графитовый дым", 0xFF526075.toInt(), 0xFF283447.toInt(), 0xFF141C28.toInt(), 0xFF9EC0EB.toInt(), 0xFFD2E2F5.toInt()),
    // 2
    WidgetGlassTint("arctic_blue", "Арктический синий", 0xFF38BDF8.toInt(), 0xFF1A4E78.toInt(), 0xFF0E2C47.toInt(), 0xFF7DD3FC.toInt(), 0xFFBAE6FD.toInt()),
    // 3
    WidgetGlassTint("midnight_indigo", "Ночной индиго", 0xFF6366F1.toInt(), 0xFF32397A.toInt(), 0xFF1A1E47.toInt(), 0xFFA5ADFF.toInt(), 0xFFD2D7FF.toInt()),
    // 4
    WidgetGlassTint("cobalt", "Глубокий кобальт", 0xFF3B82F6.toInt(), 0xFF1D498C.toInt(), 0xFF0F274F.toInt(), 0xFF84BAFF.toInt(), 0xFFC7E0FF.toInt()),
    // 5
    WidgetGlassTint("ice_cyan", "Ледяной циан", 0xFF22D3EE.toInt(), 0xFF165B6E.toInt(), 0xFF0B323D.toInt(), 0xFF67E8F9.toInt(), 0xFFA5F3FC.toInt()),
    // 6
    WidgetGlassTint("turquoise", "Морская бирюза", 0xFF14B8A6.toInt(), 0xFF155E5C.toInt(), 0xFF0B3636.toInt(), 0xFF5EEAD4.toInt(), 0xFF99F6E4.toInt()),
    // 7
    WidgetGlassTint("emerald_mist", "Изумрудный туман", 0xFF10B981.toInt(), 0xFF145C46.toInt(), 0xFF0B3629.toInt(), 0xFF6EE7B7.toInt(), 0xFFA7F3D0.toInt()),
    // 8
    WidgetGlassTint("mint_frost", "Мятный иней", 0xFF34D399.toInt(), 0xFF216652.toInt(), 0xFF113B2F.toInt(), 0xFF86EFAC.toInt(), 0xFFBBF7D0.toInt()),
    // 9
    WidgetGlassTint("pine_shadow", "Хвойная тень", 0xFF16A34A.toInt(), 0xFF1C5433.toInt(), 0xFF0E2E1B.toInt(), 0xFF74DC96.toInt(), 0xFFB0ECC4.toInt()),
    // 10
    WidgetGlassTint("olive_smoke", "Оливковый дым", 0xFF84CC16.toInt(), 0xFF3F591B.toInt(), 0xFF22300D.toInt(), 0xFFBEF264.toInt(), 0xFFD9F99D.toInt()),
    // 11
    WidgetGlassTint("lavender", "Нежная лаванда", 0xFFA78BFA.toInt(), 0xFF47377D.toInt(), 0xFF251B47.toInt(), 0xFFC4B5FD.toInt(), 0xFFDDD6FE.toInt()),
    // 12
    WidgetGlassTint("violet_dusk", "Сумеречный фиолет", 0xFF8B5CF6.toInt(), 0xFF432B82.toInt(), 0xFF24164A.toInt(), 0xFFB794FF.toInt(), 0xFFD8C6FF.toInt()),
    // 13
    WidgetGlassTint("amethyst", "Аметист", 0xFFC084FC.toInt(), 0xFF572D7D.toInt(), 0xFF301647.toInt(), 0xFFD8B4FE.toInt(), 0xFFE9D5FF.toInt()),
    // 14
    WidgetGlassTint("plum_glass", "Сливовое стекло", 0xFFD946EF.toInt(), 0xFF632470.toInt(), 0xFF36113E.toInt(), 0xFFF0ABFC.toInt(), 0xFFF5D0FE.toInt()),
    // 15
    WidgetGlassTint("rose_quartz", "Розовый кварц", 0xFFF472B6.toInt(), 0xFF732E5A.toInt(), 0xFF3E1630.toInt(), 0xFFF9A8D4.toInt(), 0xFFFCE7F3.toInt()),
    // 16
    WidgetGlassTint("raspberry_mist", "Малиновая дымка", 0xFFEC4899.toInt(), 0xFF75214E.toInt(), 0xFF40102A.toInt(), 0xFFF472B6.toInt(), 0xFFFBCFE8.toInt()),
    // 17
    WidgetGlassTint("ruby_tint", "Рубиновый оттенок", 0xFFF43F5E.toInt(), 0xFF782239.toInt(), 0xFF42101D.toInt(), 0xFFFDA4AF.toInt(), 0xFFFFCDD5.toInt()),
    // 18
    WidgetGlassTint("coral_glow", "Коралловый блик", 0xFFFB7185.toInt(), 0xFF782E3B.toInt(), 0xFF42171F.toInt(), 0xFFFCA5A5.toInt(), 0xFFFEE2E2.toInt()),
    // 19
    WidgetGlassTint("amber_smoke", "Янтарный дым", 0xFFF59E0B.toInt(), 0xFF6E4B17.toInt(), 0xFF3B270B.toInt(), 0xFFFCD34D.toInt(), 0xFFFEF08A.toInt()),
    // 20
    WidgetGlassTint("warm_gold", "Тёплое золото", 0xFFEAB308.toInt(), 0xFF695216.toInt(), 0xFF382B0B.toInt(), 0xFFFDE047.toInt(), 0xFFFEF9C3.toInt()),
    // 21
    WidgetGlassTint("bronze_haze", "Бронзовая дымка", 0xFFD97706.toInt(), 0xFF66401B.toInt(), 0xFF36210D.toInt(), 0xFFFBBF24.toInt(), 0xFFFDE68A.toInt()),
    // 22
    WidgetGlassTint("terracotta", "Терракота", 0xFFEA580C.toInt(), 0xFF70321C.toInt(), 0xFF3D190D.toInt(), 0xFFFDBA74.toInt(), 0xFFFED7AA.toInt()),
    // 23
    WidgetGlassTint("peach_glass", "Персиковое стекло", 0xFFFB923C.toInt(), 0xFF784021.toInt(), 0xFF422110.toInt(), 0xFFFED7AA.toInt(), 0xFFFFEDD5.toInt()),
    // 24
    WidgetGlassTint("aurora_teal", "Полярное сияние", 0xFF2DD4BF.toInt(), 0xFF1A615E.toInt(), 0xFF0D3636.toInt(), 0xFF5EEAD4.toInt(), 0xFFCCFBF1.toInt()),
    // 25
    WidgetGlassTint("petrol", "Глубокий петроль", 0xFF0284C7.toInt(), 0xFF154E70.toInt(), 0xFF0B2A3D.toInt(), 0xFF7DD3FC.toInt(), 0xFFBAE6FD.toInt()),
    // 26
    WidgetGlassTint("pearl_mist", "Жемчужный туман", 0xFFCBD5E1.toInt(), 0xFF556378.toInt(), 0xFF303A4A.toInt(), 0xFFE2E8F0.toInt(), 0xFFF8FAFC.toInt()),
    // 27
    WidgetGlassTint("titanium", "Холодный титан", 0xFF64748B.toInt(), 0xFF394759.toInt(), 0xFF1E2633.toInt(), 0xFF94A3B8.toInt(), 0xFFCBD5E1.toInt()),
    // 28
    WidgetGlassTint("moon_silver", "Лунное серебро", 0xFF94A3B8.toInt(), 0xFF48576B.toInt(), 0xFF26303D.toInt(), 0xFFD2DCE8.toInt(), 0xFFEFF4FA.toInt()),
    // 29
    WidgetGlassTint("obsidian", "Тёмный обсидиан", 0xFF1E293B.toInt(), 0xFF1A202B.toInt(), 0xFF0C0F16.toInt(), 0xFF8FA7C4.toInt(), 0xFFB8C7D9.toInt()),
  )

fun findWidgetTint(tintId: String?): WidgetGlassTint =
  WIDGET_GLASS_PALETTE.firstOrNull { it.id == tintId } ?: WIDGET_GLASS_PALETTE.first()

data class WidgetInstanceConfig(
  val appWidgetId: Int,
  val glassStyle: WidgetGlassStyle = WidgetGlassStyle.SMOKY,
  val tintId: String = DEFAULT_WIDGET_TINT_ID,
  val customCity: CityLocation? = null,
  val showCity: Boolean = true,
  val showUpdatedTime: Boolean = true,
  val tapAction: WidgetTapAction = WidgetTapAction.REFRESH,
  val vividTint: Boolean = false,
)

data class WidgetHourSlot(
  val hourLabel: String,
  val tempC: Double?,
  val weatherCode: Int?,
  val isDay: Int?,
  val precipMm: Double?,
)

data class WidgetKpDaySlot(
  val dayLabel: String,
  val maxKp: Double,
)

data class WidgetSnapshot(
  val cityName: String = "Москва",
  val latitude: Double = 55.75,
  val longitude: Double = 37.62,
  val updatedAtMillis: Long = 0L,
  val tempC: Double? = null,
  val apparentTempC: Double? = null,
  val tempMinC: Double? = null,
  val tempMaxC: Double? = null,
  val weatherCode: Int? = null,
  val isDay: Boolean = true,
  val humidityPercent: Int? = null,
  val windKmh: Double? = null,
  val windDirectionDeg: Double? = null,
  val uvIndex: Double? = null,
  val sunriseTime: String = "",
  val sunsetTime: String = "",
  val daylightDurationText: String = "",
  val precipAlertText: String = "",
  val hourlySlots: List<WidgetHourSlot> = emptyList(),
  val currentKp: Double? = null,
  val maxKp7d: Double? = null,
  val kpDays: List<WidgetKpDaySlot> = emptyList(),
  val kpCurvePoints: List<Double> = emptyList(),
  val hasWeatherData: Boolean = false,
  val hasKpData: Boolean = false,
)

fun buildWidgetSnapshot(
  city: CityLocation,
  ensemble: WeatherEnsemble?,
  kpForecast: KpForecastResult?,
  existing: WidgetSnapshot? = null,
): WidgetSnapshot {
  val now = System.currentTimeMillis()
  val curHour = ensemble?.hours?.getOrNull(ensemble.currentHourIndex)
  val today = ensemble?.days?.firstOrNull()

  val sunrise = extractTimeHHmm(today?.sunriseIso) ?: existing?.sunriseTime.orEmpty()
  val sunset = extractTimeHHmm(today?.sunsetIso) ?: existing?.sunsetTime.orEmpty()
  val daylight =
    computeDaylightDuration(sunrise, sunset)
      ?: existing?.daylightDurationText.orEmpty()

  val hourlySlots =
    if (ensemble != null && ensemble.hours.isNotEmpty()) {
      val start = ensemble.currentHourIndex.coerceIn(0, ensemble.hours.lastIndex)
      ensemble.hours.drop(start).take(6).map { h ->
        WidgetHourSlot(
          hourLabel = h.isoTime.substringAfter('T', "").take(5).ifBlank { "—" },
          tempC = h.tempC,
          weatherCode = h.weatherCode,
          isDay = h.isDay,
          precipMm = h.precipitationMm,
        )
      }
    } else {
      existing?.hourlySlots.orEmpty()
    }

  val precipText =
    if (ensemble != null && ensemble.hours.isNotEmpty()) {
      computeNextPrecipStatus(ensemble)
    } else {
      existing?.precipAlertText.orEmpty()
    }

  val kpDays =
    if (kpForecast != null && kpForecast.days.isNotEmpty()) {
      val dayFmt = SimpleDateFormat("EE", Locale("ru"))
      kpForecast.days.take(6).mapIndexed { idx, day ->
        val label =
          if (idx == 0) "Сег."
          else dayFmt.format(Date(day.dateMillis)).replaceFirstChar { it.uppercaseChar() }.take(2)
        WidgetKpDaySlot(dayLabel = label, maxKp = day.maxKp)
      }
    } else {
      existing?.kpDays.orEmpty()
    }

  val kpCurve =
    if (kpForecast != null && kpForecast.days.isNotEmpty()) {
      val hourlyPts = kpForecast.days.flatMap { it.hourlyPoints }.map { it.kp }
      if (hourlyPts.size >= 4) hourlyPts.take(16)
      else kpForecast.days.map { it.maxKp }
    } else {
      existing?.kpCurvePoints.orEmpty()
    }

  return WidgetSnapshot(
    cityName = city.name,
    latitude = city.latitude,
    longitude = city.longitude,
    updatedAtMillis = maxOf(ensemble?.updatedAtMillis ?: 0L, kpForecast?.updatedAtMillis ?: 0L).takeIf { it > 0L } ?: now,
    tempC = curHour?.tempC ?: existing?.tempC,
    apparentTempC = curHour?.apparentTempC ?: existing?.apparentTempC,
    tempMinC = today?.tempMinC ?: existing?.tempMinC,
    tempMaxC = today?.tempMaxC ?: existing?.tempMaxC,
    weatherCode = curHour?.weatherCode ?: existing?.weatherCode,
    isDay = curHour?.isDay?.let { it == 1 } ?: existing?.isDay ?: true,
    humidityPercent = curHour?.humidity?.roundToInt() ?: existing?.humidityPercent,
    windKmh = curHour?.windSpeedKmh ?: existing?.windKmh,
    windDirectionDeg = curHour?.windDirectionDeg ?: existing?.windDirectionDeg,
    uvIndex = today?.uvIndexMax ?: existing?.uvIndex,
    sunriseTime = sunrise,
    sunsetTime = sunset,
    daylightDurationText = daylight,
    precipAlertText = precipText,
    hourlySlots = hourlySlots,
    currentKp = kpForecast?.currentKp ?: existing?.currentKp,
    maxKp7d = kpForecast?.maxKp ?: existing?.maxKp7d,
    kpDays = kpDays,
    kpCurvePoints = kpCurve,
    hasWeatherData = ensemble != null || existing?.hasWeatherData == true,
    hasKpData = kpForecast != null || existing?.hasKpData == true,
  )
}

private fun extractTimeHHmm(iso: String?): String? {
  if (iso.isNullOrBlank()) return null
  val timePart = iso.substringAfter('T', "").take(5)
  return if (timePart.length == 5 && timePart[2] == ':') timePart else null
}

private fun computeDaylightDuration(sunrise: String, sunset: String): String? {
  val riseMins = parseMinutes(sunrise) ?: return null
  val setMins = parseMinutes(sunset) ?: return null
  val diff = (setMins - riseMins).let { if (it < 0) it + 24 * 60 else it }
  val h = diff / 60
  val m = diff % 60
  return "${h}ч ${m}м"
}

private fun parseMinutes(hhMm: String): Int? {
  val parts = hhMm.split(':')
  if (parts.size != 2) return null
  val h = parts[0].toIntOrNull() ?: return null
  val m = parts[1].toIntOrNull() ?: return null
  return h * 60 + m
}

private fun computeNextPrecipStatus(ensemble: WeatherEnsemble): String {
  val start = ensemble.currentHourIndex.coerceIn(0, ensemble.hours.lastIndex)
  val upcoming = ensemble.hours.drop(start).take(12)
  val firstPrecipIdx =
    upcoming.indexOfFirst { h ->
      val p = h.precipitationMm ?: 0.0
      p >= 0.15 || isRainCode(h.weatherCode) || isSnowCode(h.weatherCode) || isStormCode(h.weatherCode)
    }
  if (firstPrecipIdx < 0) return "Без осадков 12ч"
  val slot = upcoming[firstPrecipIdx]
  val time = slot.isoTime.substringAfter('T', "").take(5)
  val kind =
    when {
      isSnowCode(slot.weatherCode) -> "Снег"
      isStormCode(slot.weatherCode) -> "Гроза"
      else -> "Дождь"
    }
  return if (firstPrecipIdx == 0) {
    "$kind сейчас · ${formatPrecip(slot.precipitationMm)}"
  } else {
    "$kind с $time"
  }
}

fun formatWidgetUpdatedTime(updatedAtMillis: Long): String {
  if (updatedAtMillis <= 0L) return "—"
  val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
  return fmt.format(Date(updatedAtMillis))
}

fun uvLevelLabel(uv: Double?): String =
  when {
    uv == null || !uv.isFinite() -> "—"
    uv < 3.0 -> "Низкий"
    uv < 6.0 -> "Умер."
    uv < 8.0 -> "Высок."
    else -> "Очен. выс."
  }

fun compactTempDisplay(tempC: Double?, unit: TempUnit): String = formatTemp(tempC, unit)

fun compactWindDisplay(windKmh: Double?): String = formatWind(windKmh)

fun conditionLabelForWidget(code: Int?, isNight: Boolean): String =
  weatherVisual(code, isNight).label
