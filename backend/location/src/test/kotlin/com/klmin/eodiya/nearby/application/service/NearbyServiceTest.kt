package com.klmin.eodiya.nearby.application.service

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.location.application.port.`in`.ViewLiveRoomUseCase
import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.LiveLocation
import com.klmin.eodiya.location.domain.LiveView
import com.klmin.eodiya.location.domain.RoomState
import com.klmin.eodiya.location.domain.VisibleParticipant
import com.klmin.eodiya.nearby.application.port.`in`.FindNearbyQuery
import com.klmin.eodiya.nearby.application.port.`in`.SearchPlacesQuery
import com.klmin.eodiya.nearby.application.port.out.FindPlacesPort
import com.klmin.eodiya.nearby.application.port.out.GetWeatherPort
import com.klmin.eodiya.nearby.domain.PlaceCategory
import com.klmin.eodiya.nearby.domain.Point
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class NearbyServiceTest {

    private val viewLiveRoom = mockk<ViewLiveRoomUseCase>()
    private val places = mockk<FindPlacesPort> { every { find(any(), any()) } returns emptyList() }
    private val weather = mockk<GetWeatherPort> { every { getWeather(any()) } returns null }
    private val service = NearbyService(viewLiveRoom, places, weather)
    private val query = FindNearbyQuery(UUID.randomUUID(), UUID.randomUUID(), PlaceCategory.FOOD)

    @Test
    fun sendsOnlyTheRoundedMidpointOutside() {
        visible(sharing = true, Point(37.49791, 127.02761), null, Point(37.50052, 127.03642))

        val result = service.find(query)

        assertThat(result.center).isEqualTo(Point(37.499, 127.032))
        assertThat(result.peopleCount).isEqualTo(2)
        assertThat(result.weather).isNull()
        verify { places.find(Point(37.499, 127.032), PlaceCategory.FOOD) }
        verify { weather.getWeather(Point(37.499, 127.032)) }
    }

    @Test
    fun needsMySharingAndMyLocation() {
        visible(sharing = false, null, null)
        assertThatThrownBy { service.find(query) }.isInstanceOf(ConflictException::class.java)
        // 친구만 위치가 있을 때 구하면 친구의 위치가 그대로 밖으로 나간다
        visible(sharing = true, null, Point(37.5, 127.0))
        assertThatThrownBy { service.find(query) }.isInstanceOf(ConflictException::class.java)

        verify(exactly = 0) { places.find(any(), any()) }
        verify(exactly = 0) { weather.getWeather(any()) }
    }

    // 밖의 서비스를 기다리는 사이에 동의가 바뀐 경우
    @Test
    fun stopsWhenSomeoneStopsSharingWhileWaiting() {
        val me = Point(37.5, 127.0)
        val friend = Point(37.6, 127.1)

        visible(sharing = true, me, friend)
        every { weather.getWeather(any()) } answers {
            visible(sharing = true, me, null)
            null
        }
        assertThatThrownBy { service.find(query) }.isInstanceOf(ConflictException::class.java)
        verify(exactly = 0) { places.find(any(), any()) }

        visible(sharing = true, me, friend)
        every { weather.getWeather(any()) } returns null
        every { places.find(any(), any()) } answers {
            visible(sharing = false, null, null)
            emptyList()
        }
        assertThatThrownBy { service.find(query) }.isInstanceOf(ConflictException::class.java)
    }

    @Test
    fun searchesByNameOnlyWhileSharing() {
        every { places.search("강남역") } returns emptyList()
        visible(sharing = true, null)
        assertThat(service.search(SearchPlacesQuery(query.roomId, query.memberId, " 강남역 "))).isEmpty()

        visible(sharing = false, null)
        assertThatThrownBy { service.search(SearchPlacesQuery(query.roomId, query.memberId, "강남역")) }.isInstanceOf(ConflictException::class.java)
        verify(exactly = 1) { places.search(any()) }
    }

    private val friends = List(2) { UUID.randomUUID() }

    private fun visible(sharing: Boolean, vararg points: Point?) {
        val participants = points.mapIndexed { index, point ->
            VisibleParticipant(if (index == 0) query.memberId else friends[index - 1], point != null, point?.let { LiveLocation(Coordinate(it.latitude, it.longitude, 10.0), Instant.EPOCH, Instant.MAX) })
        }
        every { viewLiveRoom.view(query.roomId, query.memberId) } returns LiveView(sharing, null, RoomState("방", 0, 0, null), participants)
    }
}
