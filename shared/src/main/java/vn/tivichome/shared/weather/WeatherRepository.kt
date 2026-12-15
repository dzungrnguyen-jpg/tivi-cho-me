package vn.tivichome.shared.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import vn.tivichome.shared.calendar.VietnameseLunarCalendar
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class DailyForecast(
    val dayLabel: String,
    val maxTemp: Int,
    val minTemp: Int,
    val weatherCode: Int
)

data class WeatherSnapshot(
    val currentTemp: Int,
    val todayMax: Int,
    val todayMin: Int,
    val weatherCode: Int,
    val forecast4Days: List<DailyForecast>,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Lấy dữ liệu thời tiết miễn phí không cần API key từ Open-Meteo.
 */
class WeatherRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchWeather(latitude: Double, longitude: Double): WeatherSnapshot? =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=$latitude" +
                    "&longitude=$longitude" +
                    "&current=temperature_2m,weather_code" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
                    "&timezone=Asia%2FHo_Chi_Minh" +
                    "&forecast_days=5"

                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body?.string() ?: return@withContext null
                    parseWeatherJson(body)
                }
            } catch (_: Exception) {
                null
            }
        }

    private fun parseWeatherJson(raw: String): WeatherSnapshot? {
        val root = JSONObject(raw)
        val current = root.optJSONObject("current") ?: return null
        val daily = root.optJSONObject("daily") ?: return null

        val currentTemp = current.optDouble("temperature_2m", 24.0).roundToInt()
        val currentCode = current.optInt("weather_code", 0)

        val times = daily.optJSONArray("time") ?: return null
        val maxArr = daily.optJSONArray("temperature_2m_max") ?: return null
        val minArr = daily.optJSONArray("temperature_2m_min") ?: return null
        val codeArr = daily.optJSONArray("weather_code") ?: return null

        val todayMax = if (maxArr.length() > 0) maxArr.optDouble(0, currentTemp.toDouble()).roundToInt() else currentTemp
        val todayMin = if (minArr.length() > 0) minArr.optDouble(0, currentTemp.toDouble()).roundToInt() else currentTemp

        val forecasts = mutableListOf<DailyForecast>()
        val limit = minOf(times.length(), 5)
        for (i in 1 until limit) {
            val dateStr = times.optString(i, "")
            val dayLabel = try {
                VietnameseLunarCalendar.getShortVietnameseDayOfWeek(LocalDate.parse(dateStr))
            } catch (_: Exception) {
                "N+$i"
            }
            forecasts.add(
                DailyForecast(
                    dayLabel = dayLabel,
                    maxTemp = maxArr.optDouble(i, 24.0).roundToInt(),
                    minTemp = minArr.optDouble(i, 18.0).roundToInt(),
                    weatherCode = codeArr.optInt(i, 0)
                )
            )
        }

        return WeatherSnapshot(
            currentTemp = currentTemp,
            todayMax = todayMax,
            todayMin = todayMin,
            weatherCode = currentCode,
            forecast4Days = forecasts
        )
    }

    companion object {
        fun weatherEmoji(code: Int): String = when (code) {
            0 -> "☀️"
            1, 2 -> "⛅"
            3 -> "☁️"
            45, 48 -> "🌫️"
            51, 53, 55, 61, 63, 65, 80, 81, 82 -> "🌧️"
            71, 73, 75 -> "❄️"
            95, 96, 99 -> "⛈️"
            else -> "⛅"
        }
    }
}
