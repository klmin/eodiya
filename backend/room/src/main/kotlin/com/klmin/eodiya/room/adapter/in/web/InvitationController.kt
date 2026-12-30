package com.klmin.eodiya.room.adapter.`in`.web

import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/invitations/{code}")
class InvitationController(private val joinRoomUseCase: JoinRoomUseCase) {

    @GetMapping
    fun get(@PathVariable code: String): InvitationResponse = InvitationResponse.from(joinRoomUseCase.getInvitation(code))

    @PostMapping("/participants")
    fun join(@CurrentMemberId memberId: UUID, @PathVariable code: String): RoomResponse = RoomResponse.from(joinRoomUseCase.join(code, memberId))
}
