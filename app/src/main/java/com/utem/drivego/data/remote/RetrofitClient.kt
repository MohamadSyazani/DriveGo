package com.utem.drivego.data.remote

import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

/**
 * Module 5 (Member 5): API Configuration using Retrofit 2 + Gson
 * Integrates two free, no-API-key REST APIs:
 * 1. Frankfurter API (Live MYR -> USD & SGD exchange rates)
 * 2. Open-Meteo API (Live weather at UTeM / Melaka pickup hub)
 */

data class ExchangeRateResponse(
    val amount: Double,
    val base: String,
    val date: String,
    val rates: Map<String, Double>
)

data class WeatherResponse(
    @SerializedName("current_weather")
    val currentWeather: CurrentWeather?
)

data class CurrentWeather(
    val temperature: Double,
    val windspeed: Double,
    val weathercode: Int
)

interface CurrencyApiService {
    @GET("latest")
    suspend fun getLatestRates(
        @Query("from") base: String = "MYR",
        @Query("to") targets: String = "USD,SGD"
    ): ExchangeRateResponse
}

interface WeatherApiService {
    @GET("v1/forecast")
    suspend fun getMelakaWeather(
        @Query("latitude") latitude: Double = 2.3138,
        @Query("longitude") longitude: Double = 102.3211,
        @Query("current_weather") currentWeather: Boolean = true
    ): WeatherResponse
}

object RetrofitClient {
    private const val CURRENCY_BASE_URL = "https://api.frankfurter.app/"
    private const val WEATHER_BASE_URL = "https://api.open-meteo.com/"

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    val currencyApi: CurrencyApiService by lazy {
        Retrofit.Builder()
            .baseUrl(CURRENCY_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(CurrencyApiService::class.java)
    }

    val weatherApi: WeatherApiService by lazy {
        Retrofit.Builder()
            .baseUrl(WEATHER_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(WeatherApiService::class.java)
    }

    fun weatherCodeToLabel(code: Int): String {
        return when (code) {
            0 -> "Clear Sky"
            1, 2, 3 -> "Partly Cloudy"
            45, 48 -> "Foggy"
            51, 53, 55, 61, 63, 65 -> "Rainy"
            80, 81, 82 -> "Rain Showers"
            95, 96, 99 -> "Thunderstorm"
            else -> "Fair"
        }
    }
}
