package com.klmin.eodiya.nearby.adapter.out.http

import com.fasterxml.jackson.annotation.JsonProperty
import com.klmin.eodiya.nearby.application.port.out.GetWeatherPort
import com.klmin.eodiya.nearby.domain.Point
import com.klmin.eodiya.nearby.domain.Weather
import com.klmin.eodiya.nearby.domain.WeatherCondition
import org.springframework.web.client.RestClient
import org.springframework.web.client.requiredBody

/** Open-Meteo. 키가 필요 없다. 날씨는 1km 쯤 달라도 같으므로 좌표를 더 뭉뚱그려 보낸다. */
internal class OpenMeteoWeatherAdapter(private val restClient: RestClient) : GetWeatherPort {

    override fun getWeather(center: Point): Weather? = orNull("open-meteo") {
        val (latitude, longitude) = center.rounded(2)
        restClient.get()
            .uri(
                "https://api.open-meteo.com/v1/forecast?latitude={latitude}&longitude={longitude}" +
                    "&current=temperature_2m,apparent_temperature,weather_code&hourly=precipitation_probability&forecast_hours=3",
                latitude,
                longitude,
            )
            .retrieve()
            .requiredBody<Forecast>()
            .toWeather()
    }

    private data class Forecast(val current: Current, val hourly: Hourly) {
        fun toWeather() = Weather(
            conditionOf(current.weatherCode),
            current.temperature,
            current.apparentTemperature,
            hourly.precipitationProbability.filterNotNull().maxOrNull() ?: 0,
        )
    }

    private data class Current(
        @JsonProperty("temperature_2m") val temperature: Double,
        @JsonProperty("apparent_temperature") val apparentTemperature: Double,
        @JsonProperty("weather_code") val weatherCode: Int,
    )

    private data class Hourly(@JsonProperty("precipitation_probability") val precipitationProbability: List<Int?>)

    private companion object {
        // WMO 날씨 코드. 71~77, 85, 86 은 눈이고 51~67, 80~82 는 이슬비나 비다
        fun conditionOf(code: Int) = when (code) {
            0, 1 -> WeatherCondition.CLEAR
            2, 3 -> WeatherCondition.CLOUDY
            45, 48 -> WeatherCondition.FOG
            in 71..77, 85, 86 -> WeatherCondition.SNOW
            in 95..99 -> WeatherCondition.THUNDERSTORM
            else -> WeatherCondition.RAIN
        }
    }
}
