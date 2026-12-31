package com.klmin.eodiya.room.adapter.`in`.web

import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.LeaveRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ListMyRoomsQuery
import com.klmin.eodiya.room.application.port.`in`.ManageRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.MuteRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.room.domain.RoomCursor
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.net.URI
import java.util.UUID

@RestController
@RequestMapping("/api/rooms")
class RoomController(
    private val openRoomUseCase: OpenRoomUseCase,
    private val getRoomUseCase: GetRoomUseCase,
    private val leaveRoomUseCase: LeaveRoomUseCase,
    private val manageRoomUseCase: ManageRoomUseCase,
    private val muteRoomUseCase: MuteRoomUseCase,
) {

    @RateLimited("open-room", limit = 30, periodSeconds = 3600)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun open(@CurrentMemberId memberId: UUID, @Valid @RequestBody request: OpenRoomRequest): ResponseEntity<RoomResponse> {
        val response = RoomResponse.from(openRoomUseCase.open(request.toCommand(memberId)))
        return ResponseEntity.created(URI.create("/api/rooms/${response.id}")).body(response)
    }

    @GetMapping
    fun list(
        @CurrentMemberId memberId: UUID,
        @RequestParam cursor: String?,
        @RequestParam(defaultValue = "20") @Min(1) @Max(ListMyRoomsQuery.MAX_SIZE.toLong()) size: Int,
    ): RoomListResponse = RoomListResponse.from(getRoomUseCase.listMyRooms(ListMyRoomsQuery(memberId, cursor?.let(RoomCursor::parse), size)))

    @GetMapping("/{id}")
    fun get(@CurrentMemberId memberId: UUID, @PathVariable id: UUID): RoomResponse = RoomResponse.from(getRoomUseCase.getRoom(id, memberId))

    @RateLimited("rename-room", limit = 30, periodSeconds = 3600)
    @PatchMapping("/{id}")
    fun rename(@CurrentMemberId memberId: UUID, @PathVariable id: UUID, @Valid @RequestBody request: RenameRoomRequest): RoomResponse = RoomResponse.from(manageRoomUseCase.rename(id, request.name!!, memberId))

    /** 방장을 넘긴다. */
    @RateLimited("hand-over-room", limit = 30, periodSeconds = 3600)
    @PutMapping("/{id}/owner")
    fun handOver(@CurrentMemberId memberId: UUID, @PathVariable id: UUID, @Valid @RequestBody request: HandOverRoomRequest): RoomResponse = RoomResponse.from(manageRoomUseCase.handOver(id, request.memberId!!, memberId))

    /** 나에게 오는 이 방의 새 메시지 알림. 기기마다가 아니라 내 모든 기기에 해당한다. */
    @PutMapping("/{id}/notifications")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun setMuted(@CurrentMemberId memberId: UUID, @PathVariable id: UUID, @Valid @RequestBody request: MuteRoomRequest) {
        muteRoomUseCase.setMuted(id, memberId, request.muted!!)
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@CurrentMemberId memberId: UUID, @PathVariable id: UUID) {
        manageRoomUseCase.delete(id, memberId)
    }

    @PostMapping("/{id}/invite-code")
    fun renewInviteCode(@CurrentMemberId memberId: UUID, @PathVariable id: UUID): RoomResponse = RoomResponse.from(manageRoomUseCase.renewInviteCode(id, memberId))

    /** 초대 링크가 바뀌므로 바뀐 방을 돌려준다. */
    @DeleteMapping("/{id}/participants/{participantId}")
    fun removeParticipant(
        @CurrentMemberId memberId: UUID,
        @PathVariable id: UUID,
        @PathVariable participantId: UUID,
    ): RoomResponse = RoomResponse.from(manageRoomUseCase.removeParticipant(id, participantId, memberId))

    @DeleteMapping("/{id}/participants/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun leave(@CurrentMemberId memberId: UUID, @PathVariable id: UUID) {
        leaveRoomUseCase.leave(id, memberId)
    }
}
