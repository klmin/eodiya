package com.klmin.eodiya.appointment.application.service

import com.klmin.eodiya.appointment.application.port.`in`.FollowAppointmentsUseCase
import com.klmin.eodiya.appointment.application.port.`in`.ManageAppointmentUseCase
import com.klmin.eodiya.appointment.application.port.`in`.SetAppointmentCommand
import com.klmin.eodiya.appointment.application.port.out.AppointmentPort
import com.klmin.eodiya.appointment.application.port.out.PublishAppointmentPort
import com.klmin.eodiya.appointment.domain.Appointment
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.room.application.port.`in`.GetRoomAudienceUseCase
import com.klmin.eodiya.room.application.port.`in`.MessageSequenceUseCase
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.DateTimeException
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
@Transactional(readOnly = true)
class AppointmentService(
    private val appointmentPort: AppointmentPort,
    private val publishAppointmentPort: PublishAppointmentPort,
    private val messageSequenceUseCase: MessageSequenceUseCase,
    private val sendMessageUseCase: SendMessageUseCase,
    private val getRoomAudienceUseCase: GetRoomAudienceUseCase,
    private val clock: Clock,
) : ManageAppointmentUseCase,
    FollowAppointmentsUseCase {

    override fun get(roomId: UUID, memberId: UUID): Appointment? {
        messageSequenceUseCase.getRange(roomId, memberId)
        return current(roomId)
    }

    // 방을 먼저 잠가 참여자인지 보고, 겹친 변경과 방 없애기를 기다리게 한다
    @Transactional
    override fun set(command: SetAppointmentCommand) {
        val (roomId, memberId, place, startsAt, timeZone) = command
        val zone = zoneOf(timeZone)
        messageSequenceUseCase.hold(roomId, memberId)
        val before = current(roomId)
        // 저장한 뒤 다시 읽은 것과 비교할 수 있게 DB 가 담는 만큼만 둔다
        val appointment = Appointment.set(roomId, place, startsAt.truncatedTo(ChronoUnit.MICROS), clock.instant(), before)
        if (before?.isSameAs(appointment) == true) return
        appointmentPort.save(appointment)
        say(roomId, memberId, "📅 약속을 ${if (before == null) "정했어요" else "바꿨어요"}: ${appointment.describe(zone)}")
    }

    @Transactional
    override fun cancel(roomId: UUID, memberId: UUID) {
        messageSequenceUseCase.hold(roomId, memberId)
        if (current(roomId) == null) return
        appointmentPort.delete(roomId)
        say(roomId, memberId, "📅 약속을 취소했어요.")
    }

    @Transactional
    override fun remindNext(): Boolean {
        val now = clock.instant()
        val appointment = appointmentPort.findToRemindForUpdate(now + Appointment.REMIND_BEFORE) ?: return false
        appointmentPort.save(appointment.remind())
        // 서버가 멈춰 있던 사이에 시작했으면 이제 와서 곧이라고 알리지 않는다
        if (!appointment.hasStarted(now)) {
            val audience = getRoomAudienceUseCase.getAudience(appointment.roomId)
            publishAppointmentPort.soon(appointment, audience.roomName, audience.memberIds)
        }
        return true
    }

    @Transactional
    override fun forgetOver() = appointmentPort.deleteStartedUntil(clock.instant() - Appointment.KEPT_AFTER_START)

    @Transactional
    override fun roomClosed(roomId: UUID) = appointmentPort.delete(roomId)

    private fun zoneOf(timeZone: String): ZoneId = try {
        ZoneId.of(timeZone)
    } catch (_: DateTimeException) {
        throw DomainValidationException("시간대가 올바르지 않습니다.")
    }

    private fun current(roomId: UUID) = appointmentPort.find(roomId)?.takeUnless { it.isOver(clock.instant()) }

    // 보통의 메시지라 알림과 안 읽은 수가 따라오고, 열려 있는 화면은 새 메시지 신호로 약속을 다시 읽는다
    private fun say(roomId: UUID, memberId: UUID, text: String) {
        sendMessageUseCase.send(SendMessageCommand(roomId, memberId, text))
    }
}
