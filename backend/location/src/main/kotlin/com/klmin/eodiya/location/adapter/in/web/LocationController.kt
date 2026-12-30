package com.klmin.eodiya.location.adapter.`in`.web

import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.common.security.Identity
import com.klmin.eodiya.location.application.port.`in`.ShareLocationUseCase
import com.klmin.eodiya.location.application.port.`in`.ViewLiveRoomUseCase
import io.swagger.v3.oas.annotations.Parameter
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api")
class LocationController(
    private val shareLocationUseCase: ShareLocationUseCase,
    private val viewLiveRoomUseCase: ViewLiveRoomUseCase,
) {

    @GetMapping("/rooms/{roomId}/live")
    fun live(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID): LiveRoomResponse = LiveRoomResponse.from(viewLiveRoomUseCase.view(roomId, memberId))

    @PutMapping("/rooms/{roomId}/sharing")
    fun startSharing(
        @CurrentMemberId memberId: UUID,
        @PathVariable roomId: UUID,
        @Valid @RequestBody request: StartSharingRequest,
    ): SharingResponse = SharingResponse.from(shareLocationUseCase.start(request.toCommand(roomId, memberId)))

    @DeleteMapping("/rooms/{roomId}/sharing")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun stopSharing(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID) {
        shareLocationUseCase.stop(roomId, memberId)
    }

    /** 도착하면 방에 알리고 공유를 끈다. 목적지는 나에게만 보인다. */
    @PutMapping("/rooms/{roomId}/sharing/destination")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun setDestination(@Parameter(hidden = true) identity: Identity, @PathVariable roomId: UUID, @Valid @RequestBody request: DestinationRequest) {
        shareLocationUseCase.setDestination(roomId, identity.principal, request.toDestination(identity.loginId))
    }

    @DeleteMapping("/rooms/{roomId}/sharing/destination")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun clearDestination(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID) {
        shareLocationUseCase.clearDestination(roomId, memberId)
    }

    // 켤 수 있는 방이 회원의 방 수로 제한되고 화면 어디서나 전부 필요해서 페이징하지 않는다
    @GetMapping("/me/sharings")
    fun mySharings(@CurrentMemberId memberId: UUID): SharingListResponse = SharingListResponse(shareLocationUseCase.getActiveSharings(memberId).map(SharingResponse::from))

    // 화면은 기기마다 5초에 한 번 보낸다. 기기 여러 대를 함께 써도 걸리지 않는 값이다
    @RateLimited("update-location", limit = 60, periodSeconds = 60)
    @PutMapping("/me/location")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun updateLocation(@Parameter(hidden = true) identity: Identity, @Valid @RequestBody request: UpdateLocationRequest) {
        shareLocationUseCase.updateLocation(identity.principal, identity.loginId, request.toCoordinate())
    }
}
