package com.example.notifications

import com.example.data.model.KpForecastResult
import com.example.data.model.MoonPhaseEvent
import com.example.data.model.UserSettings
import com.example.data.model.WeatherEnsemble
import com.example.data.model.classifyKp
import com.example.data.model.formatKp
import com.example.data.model.formatTemp
import com.example.data.model.formatWind
import com.example.data.model.isRainCode
import com.example.data.model.isSnowCode
import com.example.data.model.isStormCode
import com.example.data.model.weatherVisual
import com.example.data.repository.WeatherRepository
import com.example.widgets.MoonPhaseCalculator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

enum class NotificationChipTone {
  NEUTRAL,
  FROST,
  STORM,
  RAIN,
}

data class NotificationChip(
  val label: String,
  val value: String,
  val tone: NotificationChipTone = NotificationChipTone.NEUTRAL,
)

data class NotificationVisualCard(
  val emoji: String,
  val heroMetric: String,
  val headerTitle: String,
  val headerSubtitle: String,
  val tagLabel: String,
  val compactSubtitle: String,
  val body: String,
  val heroTone: NotificationChipTone,
  val chips: List<NotificationChip>,
)

data class FrostNotificationPayload(
  val title: String,
  val body: String,
  val variantIndex: Int,
  val card: NotificationVisualCard,
)

data class StormNotificationPayload(
  val title: String,
  val body: String,
  val card: NotificationVisualCard,
)

data class DailyReportPayload(
  val title: String,
  val body: String,
  val card: NotificationVisualCard,
)

data class EventNotificationPayload(
  val eventKey: String,
  val channelId: String,
  val notificationId: Int,
  val title: String,
  val body: String,
  val card: NotificationVisualCard,
)

object NotificationContentBuilder {

  private val FROST_TEMPLATES: List<(city: String, tempStr: String) -> Pair<String, String>> =
    listOf(
      { city, temp ->
        "Мороз в городе $city · $temp" to
          "На улице уже $temp — самое время надеть тёплую куртку, шапку и прихватить перчатки."
      },
      { city, temp ->
        "Похолодание в $city · $temp" to
          "Температура опустилась до $temp. Стоит одеться теплее: многослойная одежда и шарф сегодня точно пригодятся."
      },
      { city, temp ->
        "Холодно в $city · $temp" to
          "За окном около $temp. Не выходите налегке — тёплая обувь и капюшон помогут сохранить тепло."
      },
      { city, temp ->
        "Заморозки в $city · $temp" to
          "Ожидается около $temp. Если планируете дела на улице, запаситесь тёплой одеждой и варежками."
      },
      { city, temp ->
        "Утепляйтесь в $city · $temp" to
          "На термометре $temp. Выбирайте непродуваемую куртку и тёплый свитер, чтобы не продрогнуть по дороге."
      },
      { city, temp ->
        "Морозный воздух · $temp" to
          "В $city температура держится около $temp. Лучше одеться с запасом тепла, особенно если на улице ветрено."
      },
    )

  fun todayIsoDate(nowMillis: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))

  fun evaluateFrostAlert(
    ensemble: WeatherEnsemble,
    settings: UserSettings,
    todayIso: String = todayIsoDate(),
  ): FrostNotificationPayload? {
    if (!settings.frostAlertEnabled) return null
    if (settings.lastFrostAlertDate == todayIso) return null

    val currentHour = ensemble.hours.getOrNull(ensemble.currentHourIndex)
    val upcomingHours = ensemble.hours.drop(ensemble.currentHourIndex).take(6)
    val currentTemp = currentHour?.tempC
    val upcomingMin = upcomingHours.mapNotNull { it.tempC }.minOrNull()
    val candidateTemp = listOfNotNull(currentTemp, upcomingMin).minOrNull() ?: return null

    val thresholdC = settings.frostThresholdC.toDouble()
    if (candidateTemp > thresholdC) return null

    val displayTemp =
      if (currentTemp != null && currentTemp <= thresholdC) currentTemp else candidateTemp
    val tempStr = formatTemp(displayTemp, settings.unit)
    val nextVariant = (settings.lastFrostVariantIndex + 1).mod(FROST_TEMPLATES.size)
    val (title, body) = FROST_TEMPLATES[nextVariant](settings.city.name, tempStr)

    val feelsLikeStr =
      currentHour?.apparentTempC?.let { formatTemp(it, settings.unit) }
        ?: formatTemp(thresholdC, settings.unit)
    val feelsLikeLabel = if (currentHour?.apparentTempC != null) "Ощущается" else "Порог"
    val windStr = formatWind(currentHour?.windSpeedKmh)
    val thresholdStr = formatTemp(thresholdC, settings.unit)

    val card =
      NotificationVisualCard(
        emoji = "🧊",
        heroMetric = tempStr,
        headerTitle = "Морозное предупреждение",
        headerSubtitle = settings.city.name,
        tagLabel = "Ниже $thresholdStr",
        compactSubtitle = body,
        body = body,
        heroTone = NotificationChipTone.FROST,
        chips =
          listOf(
            NotificationChip("Температура", tempStr, NotificationChipTone.FROST),
            NotificationChip(feelsLikeLabel, feelsLikeStr, NotificationChipTone.NEUTRAL),
            NotificationChip("Ветер", windStr, NotificationChipTone.NEUTRAL),
          ),
      )

    return FrostNotificationPayload(
      title = title,
      body = body,
      variantIndex = nextVariant,
      card = card,
    )
  }

  fun evaluateStormAlert(
    kpForecast: KpForecastResult,
    settings: UserSettings,
    todayIso: String = todayIsoDate(),
  ): StormNotificationPayload? {
    if (!settings.stormAlertEnabled) return null
    if (settings.lastStormAlertDate == todayIso) return null

    val todayMaxKp =
      kpForecast.days.firstOrNull { it.isoDate == todayIso }?.maxKp
        ?: kpForecast.days.firstOrNull()?.maxKp
    val activeKp = listOfNotNull(kpForecast.currentKp, todayMaxKp).maxOrNull() ?: return null
    if (activeKp < settings.stormThresholdKp.toDouble()) return null

    val info = classifyKp(activeKp)
    val kpLabel = formatKp(activeKp)
    val title = "Магнитная буря · Kp $kpLabel (${info.scale})"
    val body =
      "Геомагнитная активность достигла Kp $kpLabel (${info.title.lowercase(Locale("ru"))}). " +
        "У людей с повышенной чувствительностью к бурям возможно ухудшение самочувствия, " +
        "усталость или головная боль — снизьте нагрузку и пейте больше воды."

    val card =
      NotificationVisualCard(
        emoji = "🧲",
        heroMetric = "Kp $kpLabel",
        headerTitle = info.title,
        headerSubtitle = "Геомагнитная обстановка",
        tagLabel = info.scale,
        compactSubtitle = "Возможен дискомфорт у метеочувствительных",
        body = body,
        heroTone = NotificationChipTone.STORM,
        chips =
          listOf(
            NotificationChip("Индекс", "Kp $kpLabel", NotificationChipTone.STORM),
            NotificationChip("Шкала", info.scale, NotificationChipTone.NEUTRAL),
            NotificationChip("Совет", "Больше отдыха", NotificationChipTone.NEUTRAL),
          ),
      )

    return StormNotificationPayload(title = title, body = body, card = card)
  }

  fun buildDailyWeatherReport(
    ensemble: WeatherEnsemble,
    settings: UserSettings,
    todayIso: String = todayIsoDate(),
  ): DailyReportPayload? {
    if (!settings.dailyReportEnabled) return null
    if (settings.lastDailyReportDate == todayIso) return null

    val currentHour = ensemble.hours.getOrNull(ensemble.currentHourIndex)
    val today =
      ensemble.days.firstOrNull { it.isoDate == todayIso }
        ?: ensemble.days.firstOrNull()
    val todayHours =
      ensemble.hours.filter { it.isoTime.startsWith(todayIso) }
        .ifEmpty { ensemble.hours.drop(ensemble.currentHourIndex).take(14) }
    val currentIso = currentHour?.isoTime
    val remainingHours =
      if (currentIso != null) {
        todayHours.filter { it.isoTime >= currentIso }.ifEmpty { todayHours }
      } else {
        todayHours
      }

    val nowTempVal = currentHour?.tempC ?: today?.tempMaxC ?: today?.tempMinC
    val nowTemp = formatTemp(nowTempVal, settings.unit)
    val minTemp = formatTemp(today?.tempMinC ?: todayHours.mapNotNull { it.tempC }.minOrNull(), settings.unit)
    val maxTemp = formatTemp(today?.tempMaxC ?: todayHours.mapNotNull { it.tempC }.maxOrNull(), settings.unit)
    val visual = weatherVisual(currentHour?.weatherCode ?: today?.weatherCode, isNight = false)

    val rainHour =
      remainingHours.firstOrNull { h ->
        isRainCode(h.weatherCode) ||
          isStormCode(h.weatherCode) ||
          (!isSnowCode(h.weatherCode) && (h.precipitationMm ?: 0.0) >= 0.2)
      }
    val snowHour =
      if (rainHour == null) {
        remainingHours.firstOrNull { h ->
          isSnowCode(h.weatherCode) || (isSnowCode(today?.weatherCode) && (h.precipitationMm ?: 0.0) >= 0.2)
        }
      } else null

    val maxWind =
      today?.windMaxKmh
        ?: remainingHours.mapNotNull { it.windSpeedKmh }.maxOrNull()
        ?: currentHour?.windSpeedKmh
    val windLabel = formatWind(maxWind)

    val title = "${visual.emoji} Погода в ${settings.city.name}: сейчас $nowTemp"
    val body =
      when {
        rainHour != null -> {
          val rainStart = rainHour.isoTime.drop(11).take(5).ifBlank { "днём" }
          val rainWind = formatWind(rainHour.windSpeedKmh ?: maxWind)
          "${visual.label}, днём от $minTemp до $maxTemp. Дождь ожидается с $rainStart, ветер около $rainWind — пригодится зонт."
        }
        snowHour != null -> {
          val snowStart = snowHour.isoTime.drop(11).take(5).ifBlank { "днём" }
          "${visual.label}, днём от $minTemp до $maxTemp. Снег прогнозируется с $snowStart, ветер до $windLabel."
        }
        else -> {
          "${visual.label}, днём от $minTemp до $maxTemp. Без заметных осадков, ветер до $windLabel."
        }
      }

    val precipChip =
      when {
        rainHour != null -> {
          val rainStart = rainHour.isoTime.drop(11).take(5).ifBlank { "днём" }
          NotificationChip("Дождь", "с $rainStart", NotificationChipTone.RAIN)
        }
        snowHour != null -> {
          val snowStart = snowHour.isoTime.drop(11).take(5).ifBlank { "днём" }
          NotificationChip("Снег", "с $snowStart", NotificationChipTone.FROST)
        }
        else -> NotificationChip("Осадки", "Не ожидаются", NotificationChipTone.NEUTRAL)
      }

    val compactSub =
      when {
        rainHour != null -> {
          val rainStart = rainHour.isoTime.drop(11).take(5).ifBlank { "днём" }
          "Дождь с $rainStart · ветер $windLabel"
        }
        snowHour != null -> {
          val snowStart = snowHour.isoTime.drop(11).take(5).ifBlank { "днём" }
          "Снег с $snowStart · ветер $windLabel"
        }
        else -> "Днём $minTemp..$maxTemp · ветер $windLabel"
      }

    val card =
      NotificationVisualCard(
        emoji = visual.emoji,
        heroMetric = nowTemp,
        headerTitle = visual.label,
        headerSubtitle = "${settings.city.name} · отчёт на день",
        tagLabel = "Сегодня",
        compactSubtitle = compactSub,
        body = body,
        heroTone =
          when {
            rainHour != null -> NotificationChipTone.RAIN
            (nowTempVal ?: 99.0) <= -5.0 -> NotificationChipTone.FROST
            else -> NotificationChipTone.NEUTRAL
          },
        chips =
          listOf(
            NotificationChip("Температура", "$minTemp .. $maxTemp", NotificationChipTone.NEUTRAL),
            precipChip,
            NotificationChip("Ветер", windLabel, NotificationChipTone.NEUTRAL),
          ),
      )

    return DailyReportPayload(title = title, body = body, card = card)
  }

  fun evaluateUpcomingEvents(
    kpForecast: KpForecastResult?,
    moonPhases: List<MoonPhaseEvent>,
    settings: UserSettings,
    todayIso: String = todayIsoDate(),
    nowMillis: Long = System.currentTimeMillis(),
  ): List<EventNotificationPayload> {
    val leadDays = settings.eventLeadDays.coerceIn(1, 7)
    val dailyCountdown = settings.dailyCountdownEnabled
    val sentMap = settings.sentEventAlerts
    val results = mutableListOf<EventNotificationPayload>()

    fun shouldNotify(eventKey: String, diffDays: Int): Boolean {
      if (diffDays !in 0..leadDays) return false
      return if (dailyCountdown) {
        sentMap[eventKey] != todayIso
      } else {
        !sentMap.containsKey(eventKey)
      }
    }

    // 1. Advance Magnetic Storm warnings (days 1..leadDays; day 0 handled immediately by evaluateStormAlert)
    if (settings.stormAlertEnabled && kpForecast != null) {
      val thresholdKp = settings.stormThresholdKp.toDouble()
      val candidate =
        kpForecast.days
          .mapNotNull { day ->
            if (day.maxKp < thresholdKp) return@mapNotNull null
            val diff = daysBetweenIsoDates(todayIso, day.isoDate) ?: return@mapNotNull null
            if (diff in 1..leadDays) day to diff else null
          }
          .minByOrNull { it.second }

      if (candidate != null) {
        val (day, diff) = candidate
        val eventKey = "storm_${day.isoDate}"
        if (shouldNotify(eventKey, diff)) {
          val info = classifyKp(day.maxKp)
          val kpStr = formatKp(day.maxKp)
          val dayStr = formatRuDate(day.isoDate)
          val whenLabel = countdownPhrase(diff)
          val title = "🧲 Магнитная буря $whenLabel · Kp $kpStr"
          val body =
            "По прогнозу NOAA $dayStr ожидается геомагнитная буря (${info.scale}, Kp $kpStr). " +
              "Осталось ${daysPlural(diff)}. Метеочувствительным стоит заранее планировать спокойный режим."
          results +=
            EventNotificationPayload(
              eventKey = eventKey,
              channelId = WeatherNotificationManager.CHANNEL_STORMS,
              notificationId = 1007,
              title = title,
              body = body,
              card =
                NotificationVisualCard(
                  emoji = "🧲",
                  heroMetric = "Kp $kpStr",
                  headerTitle = "Буря $whenLabel",
                  headerSubtitle = "$dayStr · ${info.scale}",
                  tagLabel = if (diff == 0) "Сегодня" else "Через $diff дн.",
                  compactSubtitle = "NOAA Kp $kpStr · осталось ${daysPlural(diff)}",
                  body = body,
                  heroTone = NotificationChipTone.STORM,
                  chips =
                    listOf(
                      NotificationChip("До начала", whenLabel, NotificationChipTone.STORM),
                      NotificationChip("Уровень", "${info.scale} · Kp $kpStr", NotificationChipTone.NEUTRAL),
                      NotificationChip("Дата", dayStr, NotificationChipTone.NEUTRAL),
                    ),
                ),
            )
        }
      }
    }

    // 2. Real Moon Phases (USNO API phases with astronomical fallback if offline)
    if (settings.moonPhaseAlertEnabled) {
      val moonCandidates: List<MoonPhaseEvent> =
        moonPhases
          .filter { it.phaseType == "Full Moon" || it.phaseType == "New Moon" }
          .ifEmpty { buildFallbackMoonPhaseEvents(nowMillis) }

      val upcomingMoon =
        moonCandidates
          .mapNotNull { ev ->
            val localIso = toLocalIsoDate(ev.timeMillis)
            val diff = daysBetweenIsoDates(todayIso, localIso) ?: return@mapNotNull null
            if (diff in 0..leadDays) Triple(ev, localIso, diff) else null
          }
          .minByOrNull { it.third }

      if (upcomingMoon != null) {
        val (ev, localIso, diff) = upcomingMoon
        val isFull = ev.phaseType == "Full Moon"
        val emoji = if (isFull) "🌕" else "🌑"
        val phaseRu = if (isFull) "Полнолуние" else "Новолуние"
        val eventKey = "moon_${if (isFull) "full" else "new"}_$localIso"
        if (shouldNotify(eventKey, diff)) {
          val whenLabel = countdownPhrase(diff)
          val dateRu = formatRuDate(localIso)
          val sourceLabel = if (ev.isFromApi) "USNO · ${ev.timeUtc} UTC" else "Астрономический расчёт"
          val moonCalc = MoonPhaseCalculator.calculate(ev.timeMillis)
          val illumLabel = if (isFull) "99–100%" else "${moonCalc.illuminationPercent}%"
          val title = "$emoji $phaseRu $whenLabel"
          val body =
            if (diff == 0) {
              "Сегодня ($dateRu) наступает $phaseRu ($sourceLabel). Освещённость Луны: $illumLabel."
            } else {
              "$phaseRu ожидается $dateRu ($sourceLabel) — осталось ${daysPlural(diff)}."
            }
          results +=
            EventNotificationPayload(
              eventKey = eventKey,
              channelId = WeatherNotificationManager.CHANNEL_ASTRONOMY,
              notificationId = 1004,
              title = title,
              body = body,
              card =
                NotificationVisualCard(
                  emoji = emoji,
                  heroMetric = illumLabel,
                  headerTitle = phaseRu,
                  headerSubtitle = "$dateRu · $whenLabel",
                  tagLabel = if (ev.isFromApi) "USNO API" else "Цикл Луны",
                  compactSubtitle = "$phaseRu $whenLabel · $sourceLabel",
                  body = body,
                  heroTone = NotificationChipTone.NEUTRAL,
                  chips =
                    listOf(
                      NotificationChip("Событие", whenLabel, NotificationChipTone.NEUTRAL),
                      NotificationChip("Фаза", phaseRu, NotificationChipTone.NEUTRAL),
                      NotificationChip("Источник", if (ev.isFromApi) "USNO" else "Астро", NotificationChipTone.NEUTRAL),
                    ),
                ),
            )
        }
      }
    }

    // 3. Eclipses (NASA 2026-2029 catalog)
    if (settings.eclipseAlertEnabled) {
      val todayStartMs = isoToUtcMidnightMillis(todayIso) ?: nowMillis
      val upcomingEclipse =
        WeatherRepository.upcomingEclipses(todayStartMs)
          .mapNotNull { e ->
            val diff = daysBetweenIsoDates(todayIso, e.date) ?: return@mapNotNull null
            if (diff in 0..leadDays) e to diff else null
          }
          .minByOrNull { it.second }

      if (upcomingEclipse != null) {
        val (e, diff) = upcomingEclipse
        val eventKey = "eclipse_${e.date}"
        if (shouldNotify(eventKey, diff)) {
          val whenLabel = countdownPhrase(diff)
          val dateRu = formatRuDate(e.date)
          val title = "${e.emoji} ${e.title} · $whenLabel"
          val body =
            if (diff == 0) {
              "Сегодня ($dateRu): ${e.detail}."
            } else {
              "${e.detail}. Осталось ${daysPlural(diff)} (видимость зависит от региона)."
            }
          results +=
            EventNotificationPayload(
              eventKey = eventKey,
              channelId = WeatherNotificationManager.CHANNEL_ASTRONOMY,
              notificationId = 1005,
              title = title,
              body = body,
              card =
                NotificationVisualCard(
                  emoji = e.emoji,
                  heroMetric = if (diff == 0) "Сегодня" else "${diff}д",
                  headerTitle = e.title,
                  headerSubtitle = "$dateRu · NASA",
                  tagLabel = whenLabel,
                  compactSubtitle = "${e.title} · осталось ${daysPlural(diff)}",
                  body = body,
                  heroTone = NotificationChipTone.STORM,
                  chips =
                    listOf(
                      NotificationChip("До события", whenLabel, NotificationChipTone.STORM),
                      NotificationChip("Дата", dateRu, NotificationChipTone.NEUTRAL),
                      NotificationChip("Каталог", "NASA", NotificationChipTone.NEUTRAL),
                    ),
                ),
            )
        }
      }
    }

    // 4. Meteor Showers
    if (settings.meteorAlertEnabled) {
      val upcomingShower =
        WeatherRepository.upcomingMeteorShowers(nowMillis)
          .mapNotNull { m ->
            val iso = toLocalIsoDate(m.peakMillis)
            val diff = daysBetweenIsoDates(todayIso, iso) ?: return@mapNotNull null
            if (diff in 0..leadDays) Triple(m, iso, diff) else null
          }
          .minByOrNull { it.third }

      if (upcomingShower != null) {
        val (m, iso, diff) = upcomingShower
        val eventKey = "${m.id}_$iso"
        if (shouldNotify(eventKey, diff)) {
          val whenLabel = countdownPhrase(diff)
          val dateRu = formatRuDate(iso)
          val title = "🌠 Метеорный поток ${m.title} · $whenLabel"
          val body =
            if (diff == 0) {
              "Сегодня ($dateRu) пик потока ${m.title} (${m.rate}). Лучшее время для наблюдений — после полуночи при ясном небе."
            } else {
              "Пик метеорного потока ${m.title} ($dateRu, ${m.rate}) — осталось ${daysPlural(diff)}."
            }
          results +=
            EventNotificationPayload(
              eventKey = eventKey,
              channelId = WeatherNotificationManager.CHANNEL_ASTRONOMY,
              notificationId = 1006,
              title = title,
              body = body,
              card =
                NotificationVisualCard(
                  emoji = "🌠",
                  heroMetric = if (diff == 0) "Пик" else "${diff}д",
                  headerTitle = "Поток ${m.title}",
                  headerSubtitle = "$dateRu · ${m.rate}",
                  tagLabel = whenLabel,
                  compactSubtitle = "Пик ${m.title} $whenLabel · ${m.rate}",
                  body = body,
                  heroTone = NotificationChipTone.NEUTRAL,
                  chips =
                    listOf(
                      NotificationChip("До пика", whenLabel, NotificationChipTone.NEUTRAL),
                      NotificationChip("Интенсивность", m.rate, NotificationChipTone.NEUTRAL),
                      NotificationChip("Дата", dateRu, NotificationChipTone.NEUTRAL),
                    ),
                ),
            )
        }
      }
    }

    return results
  }

  private fun buildFallbackMoonPhaseEvents(nowMillis: Long): List<MoonPhaseEvent> {
    val calc = MoonPhaseCalculator.calculate(nowMillis)
    val dayMs = 86_400_000L
    val fullMillis = nowMillis + calc.daysToFullMoon * dayMs
    val newMillis = nowMillis + calc.daysToNewMoon * dayMs
    val utcTimeFmt =
      SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    return listOf(
      MoonPhaseEvent(
        phaseType = "Full Moon",
        isoDate = toLocalIsoDate(fullMillis),
        timeUtc = utcTimeFmt.format(Date(fullMillis)),
        timeMillis = fullMillis,
        isFromApi = false,
      ),
      MoonPhaseEvent(
        phaseType = "New Moon",
        isoDate = toLocalIsoDate(newMillis),
        timeUtc = utcTimeFmt.format(Date(newMillis)),
        timeMillis = newMillis,
        isFromApi = false,
      ),
    )
  }

  internal fun daysBetweenIsoDates(fromIso: String, toIso: String): Int? {
    val start = isoToUtcMidnightMillis(fromIso) ?: return null
    val end = isoToUtcMidnightMillis(toIso) ?: return null
    return ((end - start).toDouble() / 86_400_000.0).roundToInt()
  }

  private fun isoToUtcMidnightMillis(iso: String): Long? =
    runCatching {
      SimpleDateFormat("yyyy-MM-dd", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .parse(iso)
        ?.time
    }.getOrNull()

  private fun toLocalIsoDate(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

  private fun formatRuDate(iso: String): String =
    runCatching {
      val parsed =
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
          .apply { timeZone = TimeZone.getTimeZone("UTC") }
          .parse(iso)
      if (parsed != null) {
        SimpleDateFormat("d MMM", Locale("ru"))
          .apply { timeZone = TimeZone.getTimeZone("UTC") }
          .format(parsed)
      } else {
        iso
      }
    }.getOrDefault(iso)

  private fun countdownPhrase(diffDays: Int): String =
    when (diffDays) {
      0 -> "сегодня"
      1 -> "завтра"
      else -> "через ${daysPlural(diffDays)}"
    }

  private fun daysPlural(days: Int): String {
    val mod100 = days % 100
    val mod10 = days % 10
    val unit =
      when {
        mod100 in 11..14 -> "дней"
        mod10 == 1 -> "день"
        mod10 in 2..4 -> "дня"
        else -> "дней"
      }
    return "$days $unit"
  }
}
