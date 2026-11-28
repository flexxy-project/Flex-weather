package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class OpenMeteoResponse(
  val timezone: String? = null,
  @Json(name = "utc_offset_seconds") val utcOffsetSeconds: Int? = null,
  val hourly: HourlyDto? = null,
  val daily: DailyDto? = null,
)

@JsonClass(generateAdapter = true)
data class HourlyDto(
  val time: List<String>? = null,
  @Json(name = "temperature_2m") val temperature2m: List<Double?>? = null,
  @Json(name = "apparent_temperature") val apparentTemperature: List<Double?>? = null,
  @Json(name = "relative_humidity_2m") val relativeHumidity2m: List<Double?>? = null,
  val precipitation: List<Double?>? = null,
  @Json(name = "wind_speed_10m") val windSpeed10m: List<Double?>? = null,
  @Json(name = "wind_direction_10m") val windDirection10m: List<Double?>? = null,
  @Json(name = "weather_code") val weatherCode: List<Int?>? = null,
  @Json(name = "is_day") val isDay: List<Int?>? = null,
  @Json(name = "cloud_cover") val cloudCover: List<Double?>? = null,
)

@JsonClass(generateAdapter = true)
data class DailyDto(
  val time: List<String>? = null,
  @Json(name = "temperature_2m_max") val temperature2mMax: List<Double?>? = null,
  @Json(name = "temperature_2m_min") val temperature2mMin: List<Double?>? = null,
  @Json(name = "precipitation_sum") val precipitationSum: List<Double?>? = null,
  @Json(name = "wind_speed_10m_max") val windSpeed10mMax: List<Double?>? = null,
  @Json(name = "weather_code") val weatherCode: List<Int?>? = null,
  val sunrise: List<String?>? = null,
  val sunset: List<String?>? = null,
  @Json(name = "uv_index_max") val uvIndexMax: List<Double?>? = null,
)

@JsonClass(generateAdapter = true)
data class GeocodingResponse(
  val results: List<GeocodingCityDto>? = null,
)

@JsonClass(generateAdapter = true)
data class GeocodingCityDto(
  val name: String,
  val latitude: Double,
  val longitude: Double,
  val admin1: String? = null,
  val country: String? = null,
)

interface OpenMeteoForecastApi {
  @GET("v1/forecast")
  suspend fun getForecast(
    @Query("latitude") latitude: Double,
    @Query("longitude") longitude: Double,
    @Query("models") models: String? = null,
    @Query("hourly")
    hourly: String =
      "temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,wind_speed_10m,wind_direction_10m,weather_code,is_day,cloud_cover",
    @Query("daily")
    daily: String =
      "temperature_2m_max,temperature_2m_min,precipitation_sum,wind_speed_10m_max,weather_code,sunrise,sunset,uv_index_max",
    @Query("timezone") timezone: String = "auto",
    @Query("forecast_days") forecastDays: Int = 7,
  ): OpenMeteoResponse

  @GET("v1/ensemble")
  suspend fun getEnsemble(
    @Query("latitude") latitude: Double,
    @Query("longitude") longitude: Double,
    @Query("models") models: String = "google_weathernext2_ensemble_mean",
    @Query("hourly")
    hourly: String =
      "temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,wind_speed_10m,wind_direction_10m,weather_code,is_day,cloud_cover",
    @Query("timezone") timezone: String = "auto",
    @Query("forecast_days") forecastDays: Int = 7,
  ): OpenMeteoResponse
}

interface OpenMeteoGeocodingApi {
  @GET("v1/search")
  suspend fun searchCity(
    @Query("name") name: String,
    @Query("count") count: Int = 8,
    @Query("language") language: String = "ru",
  ): GeocodingResponse
}

interface RawJsonApi {
  @retrofit2.http.Headers(
    "Cache-Control: no-cache, no-store",
    "Pragma: no-cache",
    "User-Agent: WeatherGlassAndroidUpdater/1.0",
  )
  @GET
  suspend fun getRaw(@Url url: String): ResponseBody

  @retrofit2.http.Headers(
    "Accept: application/vnd.github+json",
    "Cache-Control: no-cache, no-store",
    "Pragma: no-cache",
    "User-Agent: WeatherGlassAndroidUpdater/1.0",
  )
  @GET
  suspend fun getGitHubJson(@Url url: String): ResponseBody

  @retrofit2.http.Headers(
    "Accept: application/vnd.github.raw+json",
    "Cache-Control: no-cache, no-store",
    "Pragma: no-cache",
    "User-Agent: WeatherGlassAndroidUpdater/1.0",
  )
  @GET
  suspend fun getGitHubRawFile(@Url url: String): ResponseBody

  @retrofit2.http.Headers(
    "Cache-Control: no-cache, no-store",
    "Pragma: no-cache",
    "User-Agent: WeatherGlassAndroidUpdater/1.0",
  )
  @retrofit2.http.HEAD
  suspend fun headRedirect(@Url url: String): retrofit2.Response<Void>
}

object NetworkClient {
  private val okHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectionPool(ConnectionPool(5, 3, TimeUnit.MINUTES))
      .retryOnConnectionFailure(true)
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(12, TimeUnit.SECONDS)
      .writeTimeout(12, TimeUnit.SECONDS)
      .build()
  }

  private val moshiConverter: MoshiConverterFactory by lazy {
    MoshiConverterFactory.create(Moshi.Builder().build())
  }

  val forecastApi: OpenMeteoForecastApi by lazy {
    Retrofit.Builder()
      .baseUrl("https://api.open-meteo.com/")
      .client(okHttpClient)
      .addConverterFactory(moshiConverter)
      .build()
      .create(OpenMeteoForecastApi::class.java)
  }

  val geocodingApi: OpenMeteoGeocodingApi by lazy {
    Retrofit.Builder()
      .baseUrl("https://geocoding-api.open-meteo.com/")
      .client(okHttpClient)
      .addConverterFactory(moshiConverter)
      .build()
      .create(OpenMeteoGeocodingApi::class.java)
  }

  val rawJsonApi: RawJsonApi by lazy {
    Retrofit.Builder()
      .baseUrl("https://services.swpc.noaa.gov/")
      .client(okHttpClient)
      .build()
      .create(RawJsonApi::class.java)
  }
}
