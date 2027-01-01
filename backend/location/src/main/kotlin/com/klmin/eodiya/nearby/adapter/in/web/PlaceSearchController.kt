package com.klmin.eodiya.nearby.adapter.`in`.web

import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.nearby.application.port.`in`.SearchPlacesQuery
import com.klmin.eodiya.nearby.application.port.`in`.SearchPlacesUseCase
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/rooms/{roomId}/places")
class PlaceSearchController(private val searchPlacesUseCase: SearchPlacesUseCase) {

    // 사람이 쓴 글이 접속 기록의 주소에 남지 않게 본문으로 받는다
    @RateLimited("search-places", limit = 20, periodSeconds = 60)
    @PostMapping("/search")
    fun search(
        @CurrentMemberId memberId: UUID,
        @PathVariable roomId: UUID,
        @Valid @RequestBody request: SearchPlacesRequest,
    ): PlaceListResponse = PlaceListResponse(searchPlacesUseCase.search(SearchPlacesQuery(roomId, memberId, request.name!!))?.map(PlaceResponse::from))
}

data class SearchPlacesRequest(
    @field:NotBlank @field:Size(max = SearchPlacesQuery.NAME_MAX_LENGTH)
    val name: String?,
) {
    override fun toString() = "SearchPlacesRequest(****)"
}
