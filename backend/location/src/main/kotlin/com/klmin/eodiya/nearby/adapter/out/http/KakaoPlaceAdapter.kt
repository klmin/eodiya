package com.klmin.eodiya.nearby.adapter.out.http

import com.fasterxml.jackson.annotation.JsonProperty
import com.klmin.eodiya.nearby.application.port.out.FindPlacesPort
import com.klmin.eodiya.nearby.domain.Place
import com.klmin.eodiya.nearby.domain.PlaceCategory
import com.klmin.eodiya.nearby.domain.Point
import org.springframework.http.HttpHeaders
import org.springframework.web.client.RestClient
import org.springframework.web.client.requiredBody

/** 카카오 로컬 API 의 카테고리 검색과 이름 검색. 국내만 찾는다. */
internal class KakaoPlaceAdapter(private val restClient: RestClient, private val apiKey: String) : FindPlacesPort {

    override fun find(center: Point, category: PlaceCategory): List<Place>? = get(
        "category.json?category_group_code={code}&x={x}&y={y}&radius={radius}&sort=distance&size=15",
        category.code,
        center.longitude,
        center.latitude,
        RADIUS_METERS,
    )

    override fun search(name: String): List<Place>? = get("keyword.json?query={name}&size=5", name)

    private fun get(path: String, vararg values: Any): List<Place>? = orNull("kakao local") {
        restClient.get()
            .uri("https://dapi.kakao.com/v2/local/search/$path", *values)
            .header(HttpHeaders.AUTHORIZATION, "KakaoAK $apiKey")
            .retrieve()
            .requiredBody<KakaoResponse>()
            .documents.map { it.toPlace() }
    }

    private val PlaceCategory.code
        get() = when (this) {
            PlaceCategory.FOOD -> "FD6"
            PlaceCategory.CAFE -> "CE7"
            PlaceCategory.SUBWAY -> "SW8"
        }

    private data class KakaoResponse(val documents: List<KakaoPlace>)

    /** x 는 경도, y 는 위도. 숫자도 모두 문자열로 온다. 이름으로 찾으면 distance 가 비어 있다. */
    private data class KakaoPlace(
        val id: String,
        @JsonProperty("place_name") val placeName: String,
        @JsonProperty("category_name") val categoryName: String,
        @JsonProperty("address_name") val addressName: String,
        @JsonProperty("road_address_name") val roadAddressName: String,
        val x: Double,
        val y: Double,
        val distance: Int?,
    ) {
        // category_name 은 "음식점 > 한식 > 국밥" 처럼 온다
        fun toPlace() = Place(
            placeName,
            categoryName.substringAfterLast("> "),
            roadAddressName.ifEmpty { addressName },
            Point(y, x),
            distance,
            "https://place.map.kakao.com/$id",
        )
    }

    private companion object {
        const val RADIUS_METERS = 1000
    }
}
