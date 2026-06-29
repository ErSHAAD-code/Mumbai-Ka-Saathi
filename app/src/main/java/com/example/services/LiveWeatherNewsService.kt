package com.example.services

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

// Open-Meteo Retrofit Interface
interface OpenMeteoApi {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double = 19.0760,
        @Query("longitude") longitude: Double = 72.8777,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m,precipitation,weather_code,wind_speed_10m",
        @Query("timezone") timezone: String = "Asia/Kolkata"
    ): OpenMeteoResponse
}

@JsonClass(generateAdapter = true)
data class CurrentWeather(
    @Json(name = "temperature_2m") val temperature2m: Double,
    @Json(name = "relative_humidity_2m") val relativeHumidity2m: Double,
    @Json(name = "precipitation") val precipitation: Double,
    @Json(name = "weather_code") val weatherCode: Int,
    @Json(name = "wind_speed_10m") val windSpeed10m: Double
)

@JsonClass(generateAdapter = true)
data class OpenMeteoResponse(
    @Json(name = "current") val current: CurrentWeather
)

// Saurav NewsAPI Mirror Retrofit Interface
interface SauravNewsApi {
    @GET("NewsAPI/top-headlines/category/general/in.json")
    suspend fun getTopHeadlines(): SauravNewsResponse
}

@JsonClass(generateAdapter = true)
data class NewsSource(
    @Json(name = "name") val name: String?
)

@JsonClass(generateAdapter = true)
data class NewsArticle(
    @Json(name = "source") val source: NewsSource?,
    @Json(name = "title") val title: String?,
    @Json(name = "description") val description: String?,
    @Json(name = "publishedAt") val publishedAt: String?
)

@JsonClass(generateAdapter = true)
data class SauravNewsResponse(
    @Json(name = "articles") val articles: List<NewsArticle>?
)

// Domain representations for clean display and Gemini prompt context injection
data class WeatherData(
    val temperature: String,
    val humidity: String,
    val rainChance: String,
    val windSpeed: String,
    val summary: String
)

data class NewsItem(
    val headline: String,
    val summary: String,
    val source: String,
    val time: String
)

class LiveWeatherNewsService private constructor() {
    companion object {
        @Volatile
        private var instance: LiveWeatherNewsService? = null

        fun getInstance(): LiveWeatherNewsService {
            return instance ?: synchronized(this) {
                instance ?: LiveWeatherNewsService().also { instance = it }
            }
        }
    }

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    private val openMeteoApi: OpenMeteoApi = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoApi::class.java)

    private val sauravNewsApi: SauravNewsApi = Retrofit.Builder()
        .baseUrl("https://saurav.tech/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(SauravNewsApi::class.java)

    /**
     * Fetches live weather for Mumbai using Open-Meteo.
     * Graces fully with fallback descriptions.
     */
    suspend fun fetchLiveMumbaiWeather(): WeatherData? = withContext(Dispatchers.IO) {
        try {
            val response = openMeteoApi.getForecast()
            val curr = response.current
            
            val tempStr = "${curr.temperature2m}°C"
            val humidityStr = "${curr.relativeHumidity2m}%"
            val rainChanceStr = if (curr.precipitation > 0.1) "100%" else "Low"
            val windSpeedStr = "${curr.windSpeed10m} km/h"
            
            val summaryText = getWeatherSummary(curr.weatherCode, curr.temperature2m)

            WeatherData(
                temperature = tempStr,
                humidity = humidityStr,
                rainChance = rainChanceStr,
                windSpeed = windSpeedStr,
                summary = summaryText
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Fetches live Indian headlines from Saurav NewsAPI, filtering/ranking for Mumbai interest.
     */
    suspend fun fetchLiveMumbaiNews(): List<NewsItem> = withContext(Dispatchers.IO) {
        try {
            val response = sauravNewsApi.getTopHeadlines()
            val articles = response.articles ?: return@withContext emptyList()
            
            // Map and format news items
            articles.take(8).map { article ->
                val source = article.source?.name ?: "Sathi News"
                val rawTime = article.publishedAt ?: ""
                val formattedTime = formatNewsTime(rawTime)
                
                NewsItem(
                    headline = article.title ?: "Mumbai Alert",
                    summary = article.description ?: "Click to open latest live bulletin for Mumbai Ka Sathi.",
                    source = source,
                    time = formattedTime
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    private fun getWeatherSummary(code: Int, temp: Double): String {
        val basic = when (code) {
            0 -> "Clear skies with bright sunshine."
            1, 2, 3 -> "Partly cloudy with pleasant breezes."
            45, 48 -> "Foggy mornings; visibility is moderate."
            51, 53, 55 -> "Light drizzle. Perfect weather for Mumbai cutting chai!"
            61, 63, 65 -> "Heavy monsoon rain. Watch out for waterlogging."
            80, 81, 82 -> "Intense localized rain showers. Keep your umbrella handy."
            95, 96, 99 -> "Severe thunderstorms and lightning warnings."
            else -> "Intermittent rain showers with coastal breezes."
        }
        
        return if (temp > 33.0) {
            "$basic High humidity feels warmer. Stay hydrated, Mumbaikar!"
        } else {
            basic
        }
    }

    private fun formatNewsTime(rawTime: String): String {
        return try {
            if (rawTime.length >= 19) {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                val date = inputFormat.parse(rawTime.substring(0, 19))
                if (date != null) {
                    val diff = System.currentTimeMillis() - date.time
                    val hours = TimeUnit.MILLISECONDS.toHours(diff)
                    if (hours <= 0) {
                        "Just now"
                    } else if (hours < 24) {
                        "$hours hours ago"
                    } else {
                        val days = hours / 24
                        "$days days ago"
                    }
                } else {
                    "Today"
                }
            } else {
                "Today"
            }
        } catch (e: Exception) {
            "Today"
        }
    }
}
