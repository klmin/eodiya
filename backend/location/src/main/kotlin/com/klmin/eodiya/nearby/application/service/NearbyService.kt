package com.klmin.eodiya.nearby.application.service

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.location.application.port.`in`.ViewLiveRoomUseCase
import com.klmin.eodiya.location.domain.LiveView
import com.klmin.eodiya.nearby.application.port.`in`.FindNearbyQuery
import com.klmin.eodiya.nearby.application.port.`in`.FindNearbyUseCase
import com.klmin.eodiya.nearby.application.port.`in`.NearbyResult
import com.klmin.eodiya.nearby.application.port.`in`.SearchPlacesQuery
import com.klmin.eodiya.nearby.application.port.`in`.SearchPlacesUseCase
import com.klmin.eodiya.nearby.application.port.out.FindPlacesPort
import com.klmin.eodiya.nearby.application.port.out.GetWeatherPort
import com.klmin.eodiya.nearby.domain.Place
import com.klmin.eodiya.nearby.domain.Point
import org.springframework.stereotype.Service
import java.util.UUID

// 밖의 서비스를 기다리는 동안 DB 연결을 잡고 있지 않도록 트랜잭션을 열지 않는다
@Service
class NearbyService(
    private val viewLiveRoomUseCase: ViewLiveRoomUseCase,
    private val findPlacesPort: FindPlacesPort,
    private val getWeatherPort: GetWeatherPort,
) : FindNearbyUseCase,
    SearchPlacesUseCase {

    override fun find(query: FindNearbyQuery): NearbyResult {
        val locations = visibleLocations(query)
        // 혼자면 가운데가 곧 그 사람의 위치다. 밖으로 나가는 값이므로 여기서 뭉뚱그린다
        val center = Point.midpointOf(locations.values.toList()).rounded(CENTER_DIGITS)

        val weather = getWeatherPort.getWeather(center)
        requireStillVisible(query, locations.keys)
        val places = findPlacesPort.find(center, query.category)
        requireStillVisible(query, locations.keys)
        return NearbyResult(center, locations.size, weather, places)
    }

    // 목적지는 공유를 켠 동안만 정할 수 있다 (ADR 0009). 위치는 쓰지도 보내지도 않는다
    override fun search(query: SearchPlacesQuery): List<Place>? {
        sharingView(query.roomId, query.memberId)
        return findPlacesPort.search(query.name.trim())
    }

    private fun sharingView(roomId: UUID, memberId: UUID): LiveView = viewLiveRoomUseCase.view(roomId, memberId).also {
        if (!it.sharing) throw ConflictException("위치 공유를 켜야 볼 수 있습니다.")
    }

    /** 화면에 보이는 것과 같은 위치만 쓴다. 누구의 위치를 볼 수 있는지는 LiveRoom.viewedBy 가 정한다. */
    private fun visibleLocations(query: FindNearbyQuery): Map<UUID, Point> {
        val locations = sharingView(query.roomId, query.memberId).participants
            .mapNotNull { participant -> participant.location?.coordinate?.let { participant.memberId to Point(it.latitude, it.longitude) } }
            .toMap()
        // 내 위치 없이 구하면, 친구 한 명만 있을 때 그 친구의 위치가 밖으로 나간다
        if (query.memberId !in locations) throw ConflictException("내 위치를 아직 찾지 못했습니다. 잠시 뒤에 다시 눌러 주세요.")
        return locations
    }

    /** 밖의 서비스를 기다리는 동안 누가 공유를 끄거나 나갔으면, 그 위치로 구한 값을 더 내보내지 않는다. */
    private fun requireStillVisible(query: FindNearbyQuery, memberIds: Set<UUID>) {
        if (!visibleLocations(query).keys.containsAll(memberIds)) throw ConflictException("위치를 공유하는 사람이 바뀌었습니다. 다시 눌러 주세요.")
    }

    private companion object {
        const val CENTER_DIGITS = 3
    }
}
