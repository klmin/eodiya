package com.klmin.eodiya.appointment.application.service

import com.klmin.eodiya.appointment.application.port.`in`.AnswerAppointmentCommand
import com.klmin.eodiya.appointment.application.port.`in`.AppointmentResult
import com.klmin.eodiya.appointment.application.port.`in`.FollowAppointmentsUseCase
import com.klmin.eodiya.appointment.application.port.`in`.ManageAppointmentUseCase
import com.klmin.eodiya.appointment.application.port.`in`.MoveAppointmentCommand
import com.klmin.eodiya.appointment.application.port.`in`.SetAppointmentCommand
import com.klmin.eodiya.appointment.application.port.`in`.SkipAppointmentCommand
import com.klmin.eodiya.appointment.application.port.out.AppointmentAnswerPort
import com.klmin.eodiya.appointment.application.port.out.AppointmentPort
import com.klmin.eodiya.appointment.application.port.out.PublishAppointmentPort
import com.klmin.eodiya.appointment.domain.Appointment
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.room.application.port.`in`.GetRoomAudienceUseCase
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.MessageSequenceUseCase
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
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
    private val answerPort: AppointmentAnswerPort,
    private val getRoomUseCase: GetRoomUseCase,
    private val publishAppointmentPort: PublishAppointmentPort,
    private val messageSequenceUseCase: MessageSequenceUseCase,
    private val sendMessageUseCase: SendMessageUseCase,
    private val getRoomAudienceUseCase: GetRoomAudienceUseCase,
    private val clock: Clock,
) : ManageAppointmentUseCase,
    FollowAppointmentsUseCase {

    // 참여자인지와 약속, 답을 한 시점에서 읽는다
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    override fun get(roomId: UUID, memberId: UUID): AppointmentResult? {
        val room = getRoomUseCase.getRoom(roomId, memberId).room
        val stored = appointmentPort.find(roomId)
        val appointment = stored?.at(clock.instant()) ?: return null
        // 아직 다음 것으로 넘기지 않았으면 남아 있는 답은 끝난 것에 한 답이다
        val answers = if (appointment.isSameMeeting(stored)) answerPort.findAll(roomId) else emptyMap()
        return AppointmentResult(room.name, appointment, answers.filterKeys(room.participants.map { it.memberId }.toSet()::contains))
    }

    // 방을 먼저 잠가 참여자인지 보고, 겹친 변경과 방 없애기를 기다리게 한다
    @Transactional
    override fun set(command: SetAppointmentCommand) {
        val (roomId, memberId, place, startsAt, repeat, timeZone, until) = command
        val zone = zoneOf(timeZone)
        messageSequenceUseCase.hold(roomId, memberId)
        val before = settle(roomId)
        // 저장한 뒤 다시 읽은 것과 비교할 수 있게 DB 가 담는 만큼만 둔다
        val appointment = Appointment.set(roomId, place, startsAt.truncatedTo(ChronoUnit.MICROS), repeat, zone, clock.instant(), before, until)
        if (before?.isSameAs(appointment) == true) return
        appointmentPort.save(appointment)
        if (before?.isSameMeeting(appointment) != true) answerPort.clear(roomId)
        say(roomId, memberId, "📅 약속을 ${if (before == null) "정했어요" else "바꿨어요"}: ${appointment.describe()}")
    }

    @Transactional
    override fun cancel(roomId: UUID, memberId: UUID) {
        messageSequenceUseCase.hold(roomId, memberId)
        if (settle(roomId) == null) return
        appointmentPort.delete(roomId)
        say(roomId, memberId, "📅 약속을 취소했어요.")
    }

    @Transactional
    override fun skip(command: SkipAppointmentCommand) = with(command) {
        messageSequenceUseCase.hold(roomId, memberId)
        val skipped = settle(roomId)?.takeIf { it.startsAt == startsAt && it.repeat != null } ?: throw changed()
        val next = skipped.next(clock.instant())
        if (next != null) moveTo(next) else appointmentPort.delete(roomId)
        say(roomId, memberId, "📅 이번 약속은 건너뛰어요. ${next?.let { "다음 약속: ${it.describe()}" } ?: "마지막 약속이라 더는 없어요."}")
    }

    @Transactional
    override fun move(command: MoveAppointmentCommand): Unit = with(command) {
        messageSequenceUseCase.hold(roomId, memberId)
        val before = settle(roomId)?.takeIf { it.startsAt == startsAt } ?: throw changed()
        val moved = before.move(to.truncatedTo(ChronoUnit.MICROS), clock.instant()) ?: throw changed()
        if (moved === before) return
        moveTo(moved)
        say(roomId, memberId, "📅 이번 약속만 시각을 바꿨어요: ${moved.describe()}")
    }

    @Transactional
    override fun answer(command: AnswerAppointmentCommand) = with(command) {
        messageSequenceUseCase.hold(roomId, memberId)
        settle(roomId)?.takeIf { it.place == place && it.startsAt == startsAt } ?: throw changed()
        if (answerPort.save(roomId, memberId, going)) say(roomId, memberId, if (going) "🙋 약속에 갈게요." else "🙅 약속에 못 가요.")
    }

    @Transactional
    override fun remindNext(): Boolean {
        val now = clock.instant()
        val appointment = appointmentPort.findToRemindForUpdate(now) ?: return false
        appointmentPort.save(appointment.remind(now))
        // 서버가 멈춰 있던 사이에 시작했으면 이제 와서 곧이라고 알리지 않는다
        if (!appointment.hasStarted(now)) {
            val audience = getRoomAudienceUseCase.getAudience(appointment.roomId)
            // 못 간다고 한 사람에게는 알리지 않는다
            val declined = answerPort.findAll(appointment.roomId).filterValues { !it }.keys
            val due = appointment.dueReminders(now)
            val recipientIds = audience.members.filterValues { it in due }.keys - declined
            if (recipientIds.isNotEmpty()) publishAppointmentPort.soon(appointment, audience.roomName, recipientIds.toList())
        }
        return true
    }

    @Transactional
    override fun repeatNext(): Boolean {
        val now = clock.instant()
        val over = appointmentPort.findToRepeatForUpdate(now - Appointment.KEPT_AFTER_START) ?: return false
        val next = over.next(now)
        if (next != null) moveTo(next) else appointmentPort.delete(over.roomId)
        return true
    }

    @Transactional
    override fun forgetOver() = appointmentPort.deleteOnceStartedUntil(clock.instant() - Appointment.KEPT_AFTER_START)

    @Transactional
    override fun roomClosed(roomId: UUID) = appointmentPort.delete(roomId)

    private fun zoneOf(timeZone: String): ZoneId = try {
        ZoneId.of(timeZone)
    } catch (_: DateTimeException) {
        throw DomainValidationException("시간대가 올바르지 않습니다.")
    }

    /** 바꾸기 전에 지금의 약속을 잠그고 읽는다. 끝난 것을 스케줄러가 아직 넘기지 않았으면 여기서 넘긴다. */
    private fun settle(roomId: UUID): Appointment? {
        val stored = appointmentPort.findForUpdate(roomId)
        return stored?.at(clock.instant())?.also { if (!it.isSameMeeting(stored)) moveTo(it) }
    }

    /** 답은 그날 그 시각의 것이라 다시 묻는다. */
    private fun moveTo(next: Appointment) {
        appointmentPort.save(next)
        answerPort.clear(next.roomId)
    }

    private fun changed() = ConflictException("그사이 약속이 바뀌었어요. 확인하고 다시 해 주세요.")

    // 보통의 메시지라 알림과 안 읽은 수가 따라오고, 열려 있는 화면은 새 메시지 신호로 약속을 다시 읽는다
    private fun say(roomId: UUID, memberId: UUID, text: String) {
        sendMessageUseCase.send(SendMessageCommand(roomId, memberId, text))
    }
}
