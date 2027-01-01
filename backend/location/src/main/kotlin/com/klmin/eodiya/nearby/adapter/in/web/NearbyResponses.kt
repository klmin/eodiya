package com.klmin.eodiya.nearby.adapter.`in`.web

import com.fasterxml.jackson.annotation.JsonInclude
import com.klmin.eodiya.nearby.application.port.`in`.NearbyResult
import com.klmin.eodiya.nearby.domain.Place
import com.klmin.eodiya.nearby.domain.Weather
import com.klmin.eodiya.nearby.domain.WeatherCondition
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED

// 객체와 배열은 스키마에 null 을 적을 수 없어, 없으면 필드를 뺀다
data class NearbyResponse(
    @field:Schema(requiredMode = REQUIRED) val latitude: Double,
    @field:Schema(requiredMode = REQUIRED) val longitude: Double,
    @field:Schema(requiredMode = REQUIRED, description = "가운데를 구하는 데 쓴 사람 수. 1이면 내 주변이다") val peopleCount: Int,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "지금 가져올 수 없으면 없다") val weather: WeatherResponse?,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:ArraySchema(arraySchema = Schema(description = "지금 찾을 수 없으면 없다. 주변에 없으면 빈 목록")) val places: List<PlaceResponse>?,
) {
    override fun toString() = "NearbyResponse(****)"

    companion object {
        fun from(result: NearbyResult) = with(result) {
            NearbyResponse(center.latitude, center.longitude, peopleCount, weather?.let(WeatherResponse::from), places?.map(PlaceResponse::from))
        }
    }
}

data class WeatherResponse(
    @field:Schema(requiredMode = REQUIRED) val condition: WeatherCondition,
    @field:Schema(requiredMode = REQUIRED) val temperature: Double,
    @field:Schema(requiredMode = REQUIRED) val feelsLike: Double,
    @field:Schema(requiredMode = REQUIRED, description = "3시간 안에 비나 눈이 올 확률(%)") val rainChance: Int,
) {
    companion object {
        fun from(weather: Weather) = with(weather) { WeatherResponse(condition, temperature, feelsLike, rainChance) }
    }
}

data class PlaceListResponse(
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:ArraySchema(arraySchema = Schema(description = "지금 찾을 수 없으면 없다. 맞는 곳이 없으면 빈 목록")) val places: List<PlaceResponse>?,
)

data class PlaceResponse(
    @field:Schema(requiredMode = REQUIRED) val name: String,
    @field:Schema(requiredMode = REQUIRED) val category: String,
    @field:Schema(requiredMode = REQUIRED) val address: String,
    @field:Schema(requiredMode = REQUIRED) val latitude: Double,
    @field:Schema(requiredMode = REQUIRED) val longitude: Double,
    @field:Schema(types = ["integer", "null"], format = "int32", description = "가운데 지점에서의 미터. 이름으로 찾았으면 null") val distance: Int?,
    @field:Schema(requiredMode = REQUIRED) val url: String,
) {
    companion object {
        fun from(place: Place) = with(place) { PlaceResponse(name, category, address, location.latitude, location.longitude, distance, url) }
    }
}
