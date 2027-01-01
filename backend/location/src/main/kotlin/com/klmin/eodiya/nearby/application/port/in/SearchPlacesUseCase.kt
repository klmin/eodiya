package com.klmin.eodiya.nearby.application.port.`in`

import com.klmin.eodiya.nearby.domain.Place
import java.util.UUID

interface SearchPlacesUseCase {
    /** 목적지로 정할 곳을 이름으로 찾는다. 지금 찾을 수 없으면 null. 내가 이 방에서 공유를 켜지 않았으면 409. */
    fun search(query: SearchPlacesQuery): List<Place>?
}

data class SearchPlacesQuery(val roomId: UUID, val memberId: UUID, val name: String) {
    override fun toString() = "SearchPlacesQuery(roomId=$roomId)"

    companion object {
        /** 약속 장소의 길이와 같다. */
        const val NAME_MAX_LENGTH = 50
    }
}
