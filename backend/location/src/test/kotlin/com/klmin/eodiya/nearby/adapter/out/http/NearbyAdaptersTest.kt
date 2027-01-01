package com.klmin.eodiya.nearby.adapter.out.http

import com.klmin.eodiya.nearby.domain.Place
import com.klmin.eodiya.nearby.domain.PlaceCategory
import com.klmin.eodiya.nearby.domain.Point
import com.klmin.eodiya.nearby.domain.Weather
import com.klmin.eodiya.nearby.domain.WeatherCondition
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.startsWith
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withException
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import java.io.IOException

@ExtendWith(OutputCaptureExtension::class)
class NearbyAdaptersTest {

    private val builder = RestClient.builder()
    private val server = MockRestServiceServer.bindTo(builder).build()
    private val center = Point(37.499, 127.032)

    @Test
    fun readsKakaoPlaces() {
        server.expect(requestTo(startsWith("https://dapi.kakao.com/v2/local/search/category.json")))
            .andExpect(header("Authorization", "KakaoAK key"))
            .andExpect(queryParam("category_group_code", "FD6"))
            .andExpect(queryParam("x", "127.032"))
            .andExpect(queryParam("y", "37.499"))
            .andRespond(
                withSuccess(
                    """
                    {"meta":{"total_count":1,"is_end":true},"documents":[{"id":"123","place_name":"강남국밥","category_name":"음식점 > 한식 > 국밥",
                    "category_group_code":"FD6","phone":"","address_name":"서울 강남구 역삼동 1","road_address_name":"","x":"127.0321","y":"37.4992",
                    "place_url":"http://place.map.kakao.com/123","distance":"42"}]}
                    """,
                    MediaType.APPLICATION_JSON,
                ),
            )

        assertThat(KakaoPlaceAdapter(builder.build(), "key").find(center, PlaceCategory.FOOD))
            .containsExactly(Place("강남국밥", "국밥", "서울 강남구 역삼동 1", Point(37.4992, 127.0321), 42, "https://place.map.kakao.com/123"))
    }

    @Test
    fun searchesKakaoPlacesByName() {
        server.expect(requestTo(startsWith("https://dapi.kakao.com/v2/local/search/keyword.json")))
            .andExpect(header("Authorization", "KakaoAK key"))
            .andExpect(queryParam("query", "%EA%B0%95%EB%82%A8%26x%3D1"))
            .andRespond(
                withSuccess(
                    """
                    {"documents":[{"id":"7","place_name":"강남역 2호선","category_name":"교통,수송 > 지하철,전철 > 수도권2호선",
                    "address_name":"서울 강남구 역삼동 858","road_address_name":"","x":"127.028","y":"37.498","distance":""}]}
                    """,
                    MediaType.APPLICATION_JSON,
                ),
            )

        assertThat(KakaoPlaceAdapter(builder.build(), "key").search("강남&x=1"))
            .containsExactly(Place("강남역 2호선", "수도권2호선", "서울 강남구 역삼동 858", Point(37.498, 127.028), null, "https://place.map.kakao.com/7"))
    }

    @Test
    fun readsWeatherForARoughArea() {
        server.expect(requestTo(startsWith("https://api.open-meteo.com/v1/forecast")))
            .andExpect(queryParam("latitude", "37.5"))
            .andExpect(queryParam("longitude", "127.03"))
            .andRespond(
                withSuccess(
                    """
                    {"latitude":37.5,"longitude":127.0,"current":{"time":"2026-12-30T23:45","temperature_2m":0.9,"apparent_temperature":-2.2,"weather_code":73},
                    "hourly":{"time":["a","b","c"],"precipitation_probability":[10,60,null]}}
                    """,
                    MediaType.APPLICATION_JSON,
                ),
            )

        assertThat(OpenMeteoWeatherAdapter(builder.build()).getWeather(center)).isEqualTo(Weather(WeatherCondition.SNOW, 0.9, -2.2, 60))
    }

    // 연결 실패 예외의 메시지에는 좌표가 든 주소가 있다
    @Test
    fun failuresBecomeNullWithoutLoggingCoordinates(output: CapturedOutput) {
        server.expect(requestTo(startsWith("https://dapi"))).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS))
        server.expect(requestTo(startsWith("https://api"))).andRespond(withException(IOException("down")))
        server.expect(requestTo(startsWith("https://api"))).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON))

        server.expect(requestTo(startsWith("https://api"))).andRespond(withStatus(HttpStatus.NO_CONTENT))

        assertThat(KakaoPlaceAdapter(builder.build(), "key").find(center, PlaceCategory.CAFE)).isNull()
        assertThat(OpenMeteoWeatherAdapter(builder.build()).getWeather(center)).isNull()
        assertThat(OpenMeteoWeatherAdapter(builder.build()).getWeather(center)).isNull()
        assertThat(OpenMeteoWeatherAdapter(builder.build()).getWeather(center)).isNull()

        assertThat(output.all).contains("kakao local failed: 429", "open-meteo failed").doesNotContain("${center.latitude}", "${center.longitude}")
    }
}
