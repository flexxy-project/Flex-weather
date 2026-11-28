<div align="center">

# Flex Weather

**Android weather app featuring Liquid Glass UI, multi-model ensemble forecasting, space & astronomy events, and 2×2 Glance home-screen widgets.**

[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Material 3](https://img.shields.io/badge/Design-Liquid%20Glass%20M3-38BDF8?style=for-the-badge)](https://m3.material.io)
[![Releases](https://img.shields.io/badge/Releases-GitHub%20APK-181717?style=for-the-badge&logo=github)](https://github.com/flexxy-project/Flex-weather/releases)

</div>

---

## Weather Forecast & Liquid Glass Interface

Flex Weather combines real-time atmospheric scenes with translucent glass cards that react to temperature and precipitation:

- **Dynamic Weather Scenes:** Real-time sky gradients, sun glow, drifting clouds, rain streaks, lightning flashes, fog, twinkling night stars, and falling snow.
- **Interactive Snow Caps:** Cards and the floating bottom navigation bar collect snow on their top edges in freezing or snowy conditions — tap any card to shed the snow with sound and haptic feedback.
- **Hero Weather Card:** Quick refresh with timestamp, city selector and favorite toggle, geomagnetic **Kp** badge button, current conditions, feels-like/humidity/wind tiles, and a **Compare Sources** view.
- **Hourly & 7-Day Forecast:** 30-hour timeline plus a 7-day forecast with thermal gradient bars and per-model breakdown on tap.

<div align="center">
  <img src="docs/images/weather_screen.png" alt="Flex Weather main screen" width="75%" />
</div>

---

## Multi-Model Weather Ensemble

Instead of relying on a single weather source, the app queries multiple global weather models through **Open-Meteo** and builds a time-aligned consensus forecast:

- **ECMWF IFS** (European Centre for Medium-Range Weather Forecasts)
- **NOAA GFS** (United States)
- **DWD ICON** (Germany)
- **Météo-France** (France)
- **GEM** (Canada), **JMA** (Japan), **UK Met Office** (UK), **Google WeatherNext 2**

Each model's 48-hour agreement score is displayed in Settings, and tapping any day opens a side-by-side comparison across all active models.

---

## Special Events & Space Weather

The **Events** tab combines forecast-driven weather alerts with live astronomical and geomagnetic data:

- **Live Weather Alerts:** Rain, snow, strong wind, overcast skies, and frost derived strictly from the active forecast.
- **Geomagnetic Storms (NOAA SWPC):** 3-hour and 7-day **Kp** index forecast with G1–G5 storm levels.
- **Moon Phases (USNO API):** Exact upcoming new moons, full moons, and quarter phases.
- **Meteor Showers & Eclipses:** Calendar of major meteor showers and solar/lunar eclipses with countdowns.

<div align="center">
  <img src="docs/images/events_screen.png" alt="Flex Weather events and astronomy screen" width="75%" />
</div>

---

## 6 Customizable 2×2 Glass Widgets

All six Jetpack Glance home-screen widgets use a **2×2** baseline layout that scales cleanly across launcher grids and supports **29 glass tints**, three transparency styles (*Ultra-Light*, *Smoky*, *Frosted*), vivid saturation mode, per-widget city selection, and one-tap refresh:

1. **Wind & Humidity (`Atmosphere`)** — circular wind compass and humidity arc.
2. **Magnetic Storms (`Kp`)** — current Kp index, G-scale status, and smooth 7-day spline.
3. **Weather & Temperature** — alpine glass backdrop, vector weather icon, and 5-hour strip.
4. **Moon Phase & Daylight** — orbital moon ring, illumination %, sunrise, and sunset.
5. **All-in-One** — temperature, wind, humidity, Kp index, and hourly strip in one tile.
6. **Hourly & Precipitation** — temperature curve and upcoming rain/snow alert pill.

<div align="center">
  <img src="docs/images/widgets_showcase.png" alt="Flex Weather 6 glass widgets on home screen" width="75%" />
</div>

---

## Settings, Notifications & In-App Updates

- **Appearance & Feedback:** City picker, theme (*Auto / Day / Night*), temperature units (*°C / °F*), snow mode (*Weather / Always / Off*), weather FX toggle, UI sounds, and haptics.
- **Smart Alerts:** Configurable frost temperature and Kp storm thresholds, advance astronomical warnings (**1–7 days** ahead with optional daily countdown), and scheduled morning weather reports.
- **GitHub Update Checker:** Checks `releases/latest` and `version.json` on launch and prompts users when a newer version is available.

<div align="center">
  <img src="docs/images/settings_screen.png" alt="Flex Weather settings screen" width="75%" />
</div>

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Language & UI** | Kotlin, Jetpack Compose, Material 3, Custom Canvas & AGSL/RenderEffect |
| **Architecture** | MVVM (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`) |
| **Networking** | Retrofit, OkHttp, Moshi, KSP |
| **Storage & Background** | Jetpack DataStore, Disk LRU Cache, WorkManager, Jetpack Glance |
| **Data Sources** | Open-Meteo (forecast & geocoding), NOAA SWPC (`Kp`), USNO (moon phases), GitHub Releases API |
| **Testing** | JUnit 4, Robolectric, Compose UI Test, Glance Unit Testing |

---

## Building from Source

```bash
git clone https://github.com/flexxy-project/Flex-weather.git
cd Flex-weather
gradle :app:assembleDebug
```

Run unit and Robolectric tests:

```bash
gradle :app:testDebugUnitTest
```

> Release signing and GitHub Actions setup instructions are available in [`docs/PUBLISHING_GUIDE.md`](docs/PUBLISHING_GUIDE.md).

---

<div align="center">
<sub>Licensed under the <a href="LICENSE">MIT License</a>.</sub>
</div>
