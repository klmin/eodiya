package com.klmin.eodiya.appointment.adapter.`in`.web

import com.fasterxml.jackson.annotation.JsonInclude
import com.klmin.eodiya.appointment.application.AppointmentNotFoundException
import com.klmin.eodiya.appointment.application.port.`in`.AnswerAppointmentCommand
import com.klmin.eodiya.appointment.application.port.`in`.AppointmentResult
import com.klmin.eodiya.appointment.application.port.`in`.ManageAppointmentUseCase
import com.klmin.eodiya.appointment.application.port.`in`.MoveAppointmentCommand
import com.klmin.eodiya.appointment.application.port.`in`.SetAppointmentCommand
import com.klmin.eodiya.appointment.application.port.`in`.SkipAppointmentCommand
import com.klmin.eodiya.appointment.domain.Appointment
import com.klmin.eodiya.appointment.domain.Repeat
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
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@RestController
@RequestMapping("/api/rooms/{roomId}/appointment")
class AppointmentController(private val manageAppointmentUseCase: ManageAppointmentUseCase, private val clock: Clock) {

    @GetMapping
    fun get(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID): RoomAppointmentResponse = RoomAppointmentResponse(manageAppointmentUseCase.get(roomId, memberId)?.let(AppointmentResponse::from))

    /** 받아서 여는 캘린더 파일(.ics). 정한 약속이 없으면 404. */
    @GetMapping("/calendar.ics", produces = [AppointmentCalendar.MEDIA_TYPE])
    fun calendar(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID): String = manageAppointmentUseCase.get(roomId, memberId)
        ?.let { AppointmentCalendar.write(it.roomName, it.appointment, clock.instant()) }
        ?: throw AppointmentNotFoundException()

    // 방에 메시지와 알림이 가므로 자주 바꾸지 못하게 한다
    @RateLimited("change-appointment", limit = 20, periodSeconds = 600)
    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun set(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @Valid @RequestBody request: SetAppointmentRequest) {
        manageAppointmentUseCase.set(SetAppointmentCommand(roomId, memberId, request.place!!, request.startsAt!!, request.repeat, request.timeZone!!, request.until))
    }

    @RateLimited("change-appointment", limit = 20, periodSeconds = 600)
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancel(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID) {
        manageAppointmentUseCase.cancel(roomId, memberId)
    }

    @RateLimited("change-appointment", limit = 20, periodSeconds = 600)
    @PostMapping("/skip")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun skip(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @Valid @RequestBody request: SkipAppointmentRequest) {
        manageAppointmentUseCase.skip(SkipAppointmentCommand(roomId, memberId, request.startsAt!!))
    }

    @RateLimited("change-appointment", limit = 20, periodSeconds = 600)
    @PostMapping("/move")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun move(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @Valid @RequestBody request: MoveAppointmentRequest) {
        manageAppointmentUseCase.move(MoveAppointmentCommand(roomId, memberId, request.startsAt!!, request.to!!))
    }

    @RateLimited("answer-appointment", limit = 20, periodSeconds = 600)
    @PutMapping("/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun answer(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @Valid @RequestBody request: AnswerAppointmentRequest) {
        manageAppointmentUseCase.answer(AnswerAppointmentCommand(roomId, memberId, request.place!!, request.startsAt!!, request.going!!))
    }
}

data class SetAppointmentRequest(
    @field:NotBlank @field:Size(max = Appointment.PLACE_MAX_LENGTH)
    val place: String?,
    @field:NotNull
    val startsAt: Instant?,
    @field:NotBlank @field:Size(max = 64)
    val timeZone: String?,
    @field:Schema(types = ["string", "null"], description = "없으면 한 번뿐이다")
    val repeat: Repeat?,
    @field:Schema(types = ["string", "null"], format = "date", description = "되풀이하는 마지막 날. 없으면 취소할 때까지 이어진다")
    val until: LocalDate? = null,
) {
    override fun toString() = "SetAppointmentRequest(****)"
}

/** startsAt 은 건너뛰려고 본 약속의 시각이다. 그사이 바뀌었으면 409 다. */
data class SkipAppointmentRequest(@field:NotNull val startsAt: Instant?)

/** startsAt 은 옮기려고 본 약속의 시각이다. 그사이 바뀌었으면 409 다. to 는 다음 약속 3시간 30분 전까지다. */
data class MoveAppointmentRequest(@field:NotNull val startsAt: Instant?, @field:NotNull val to: Instant?)

/** place 와 startsAt 은 보고 답한 약속이다. 그사이 바뀌었으면 409 다. */
data class AnswerAppointmentRequest(
    @field:NotBlank @field:Size(max = Appointment.PLACE_MAX_LENGTH)
    val place: String?,
    @field:NotNull
    val startsAt: Instant?,
    @field:NotNull
    val going: Boolean?,
) {
    override fun toString() = "AnswerAppointmentRequest(****)"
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
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "되풀이하지 않으면 없다") val repeat: Repeat?,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "되풀이하는 마지막 날. 정하지 않았으면 없다") val until: LocalDate?,
    @field:Schema(requiredMode = REQUIRED, description = "답한 사람만 있다") val answers: List<AppointmentAnswerResponse>,
) {
    override fun toString() = "AppointmentResponse(****)"

    companion object {
        fun from(result: AppointmentResult) = with(result) { AppointmentResponse(appointment.place, appointment.startsAt, appointment.repeat, appointment.until, answers.map { (memberId, going) -> AppointmentAnswerResponse(memberId, going) }) }
    }
}

data class AppointmentAnswerResponse(
    @field:Schema(requiredMode = REQUIRED) val memberId: UUID,
    @field:Schema(requiredMode = REQUIRED) val going: Boolean,
)
