package com.klmin.eodiya.nearby.adapter.`in`.web

import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.nearby.application.port.`in`.FindNearbyQuery
import com.klmin.eodiya.nearby.application.port.`in`.FindNearbyUseCase
import com.klmin.eodiya.nearby.domain.PlaceCategory
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/rooms/{roomId}/nearby")
class NearbyController(private val findNearbyUseCase: FindNearbyUseCase) {

    // 밖의 서비스에도 하루 한도가 있다
    @RateLimited("nearby", limit = 20, periodSeconds = 60)
    @GetMapping
    fun nearby(
        @CurrentMemberId memberId: UUID,
        @PathVariable roomId: UUID,
        @RequestParam category: PlaceCategory,
    ): NearbyResponse = NearbyResponse.from(findNearbyUseCase.find(FindNearbyQuery(roomId, memberId, category)))
}
