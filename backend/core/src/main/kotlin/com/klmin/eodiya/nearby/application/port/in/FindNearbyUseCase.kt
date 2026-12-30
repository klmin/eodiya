package com.klmin.eodiya.nearby.application.port.`in`

import com.klmin.eodiya.nearby.domain.Place
import com.klmin.eodiya.nearby.domain.PlaceCategory
import com.klmin.eodiya.nearby.domain.Point
import com.klmin.eodiya.nearby.domain.Weather
import java.util.UUID

interface FindNearbyUseCase {
    /** 이 방에서 서로 위치를 켠 사람들의 가운데 지점과 그 주변. 내가 공유를 켜지 않았으면 409. */
    fun find(query: FindNearbyQuery): NearbyResult
}

data class FindNearbyQuery(val roomId: UUID, val memberId: UUID, val category: PlaceCategory)

/** 날씨나 장소를 지금 가져올 수 없으면 null. 하나가 안 돼도 나머지는 보여 준다. */
data class NearbyResult(val center: Point, val peopleCount: Int, val weather: Weather?, val places: List<Place>?)
