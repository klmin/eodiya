package com.klmin.eodiya.nearby.application.service

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.location.application.port.`in`.ViewLiveRoomUseCase
import com.klmin.eodiya.nearby.application.port.`in`.FindNearbyQuery
import com.klmin.eodiya.nearby.application.port.`in`.FindNearbyUseCase
import com.klmin.eodiya.nearby.application.port.`in`.NearbyResult
import com.klmin.eodiya.nearby.application.port.out.FindPlacesPort
import com.klmin.eodiya.nearby.application.port.out.GetWeatherPort
import com.klmin.eodiya.nearby.domain.Point
import org.springframework.stereotype.Service

// 밖의 서비스를 기다리는 동안 DB 연결을 잡고 있지 않도록 트랜잭션을 열지 않는다
@Service
class NearbyService(
    private val viewLiveRoomUseCase: ViewLiveRoomUseCase,
    private val findPlacesPort: FindPlacesPort,
    private val getWeatherPort: GetWeatherPort,
) : FindNearbyUseCase {

    override fun find(query: FindNearbyQuery): NearbyResult {
        // 화면에 보이는 것과 같은 위치만 쓴다. 누구의 위치를 볼 수 있는지는 LiveRoom.viewedBy 가 정한다
        val view = viewLiveRoomUseCase.view(query.roomId, query.memberId)
        if (!view.sharing) throw ConflictException("위치 공유를 켜야 볼 수 있습니다.")
        val located = view.participants.filter { it.location != null }
        // 내 위치 없이 구하면, 친구 한 명만 있을 때 그 친구의 위치가 밖으로 나간다
        if (located.none { it.memberId == query.memberId }) throw ConflictException("내 위치를 아직 찾지 못했습니다. 잠시 뒤에 다시 눌러 주세요.")
        val points = located.mapNotNull { it.location?.coordinate }.map { Point(it.latitude, it.longitude) }

        // 혼자면 가운데가 곧 그 사람의 위치다. 밖으로 나가는 값이므로 여기서 뭉뚱그린다
        val center = Point.midpointOf(points).rounded(CENTER_DIGITS)
        return NearbyResult(center, points.size, getWeatherPort.getWeather(center), findPlacesPort.find(center, query.category))
    }

    private companion object {
        const val CENTER_DIGITS = 3
    }
}
