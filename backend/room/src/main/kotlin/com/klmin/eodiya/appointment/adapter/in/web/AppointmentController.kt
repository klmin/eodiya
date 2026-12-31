package com.klmin.eodiya.appointment.adapter.`in`.web

import com.fasterxml.jackson.annotation.JsonInclude
import com.klmin.eodiya.appointment.application.port.`in`.ManageAppointmentUseCase
import com.klmin.eodiya.appointment.application.port.`in`.SetAppointmentCommand
import com.klmin.eodiya.appointment.domain.Appointment
import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@RestController
@RequestMapping("/api/rooms/{roomId}/appointment")
class AppointmentController(private val manageAppointmentUseCase: ManageAppointmentUseCase) {

    @GetMapping
    fun get(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID): RoomAppointmentResponse = RoomAppointmentResponse(manageAppointmentUseCase.get(roomId, memberId)?.let(AppointmentResponse::from))

    // 방에 메시지와 알림이 가므로 자주 바꾸지 못하게 한다
    @RateLimited("change-appointment", limit = 20, periodSeconds = 600)
    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun set(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @Valid @RequestBody request: SetAppointmentRequest) {
        manageAppointmentUseCase.set(SetAppointmentCommand(roomId, memberId, request.place!!, request.startsAt!!, request.timeZone!!))
    }

    @RateLimited("change-appointment", limit = 20, periodSeconds = 600)
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancel(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID) {
        manageAppointmentUseCase.cancel(roomId, memberId)
    }
}

data class SetAppointmentRequest(
    @field:NotBlank @field:Size(max = Appointment.PLACE_MAX_LENGTH)
    val place: String?,
    @field:NotNull
    val startsAt: Instant?,
    @field:NotBlank @field:Size(max = 64)
    val timeZone: String?,
) {
    override fun toString() = "SetAppointmentRequest(****)"
}

data class RoomAppointmentResponse(
    // $ref 로 나가는 객체는 스키마에 null 을 적을 수 없어, 없으면 필드를 뺀다
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "정한 약속이 없으면 없다")
    val appointment: AppointmentResponse?,
)

data class AppointmentResponse(
    @field:Schema(requiredMode = REQUIRED, description = "사람이 쓴 장소 이름") val place: String,
    @field:Schema(requiredMode = REQUIRED) val startsAt: Instant,
) {
    override fun toString() = "AppointmentResponse(****)"

    companion object {
        fun from(appointment: Appointment) = AppointmentResponse(appointment.place, appointment.startsAt)
    }
}
