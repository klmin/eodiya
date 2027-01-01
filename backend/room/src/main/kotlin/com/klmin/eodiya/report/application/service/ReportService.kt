package com.klmin.eodiya.report.application.service

import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.ViewPhotoUseCase
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.common.id.newId
import com.klmin.eodiya.report.application.ReportedMessageNotFoundException
import com.klmin.eodiya.report.application.port.`in`.DeliverReportsUseCase
import com.klmin.eodiya.report.application.port.`in`.ReportCommand
import com.klmin.eodiya.report.application.port.`in`.ReportTarget
import com.klmin.eodiya.report.application.port.`in`.ReportUseCase
import com.klmin.eodiya.report.application.port.out.ReportPort
import com.klmin.eodiya.report.application.port.out.SendReportPort
import com.klmin.eodiya.report.domain.Person
import com.klmin.eodiya.report.domain.Report
import com.klmin.eodiya.report.domain.ReportedMessage
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

/** 사진을 받는 동안 데이터베이스 연결을 잡고 있지 않게, 트랜잭션은 필요한 곳에만 짧게 둔다. */
@Service
class ReportService(
    private val getRoomUseCase: GetRoomUseCase,
    private val readMessagesUseCase: ReadMessagesUseCase,
    private val viewPhotoUseCase: ViewPhotoUseCase,
    private val reportPort: ReportPort,
    private val sendReportPort: SendReportPort,
    private val clock: Clock,
) : ReportUseCase,
    DeliverReportsUseCase {

    override fun report(command: ReportCommand) = with(command) {
        val nicknames = getRoomUseCase.getRoom(roomId, reporterId).nicknames
        // 받는 사람이 없는데 받았다고 하지 않는다
        if (!sendReportPort.enabled) throw UnavailableException("지금은 신고를 받을 수 없습니다.", "report email is not set")
        val (reported, message) = when (target) {
            is ReportTarget.Participant -> Person(target.memberId, nicknames[target.memberId] ?: throw DomainValidationException("방에 없는 사람입니다.")) to null
            is ReportTarget.Message -> findMessage(roomId, target.seq, reporterId)
        }
        val reporter = Person(reporterId, nicknames.getValue(reporterId))
        reportPort.save(Report.of(newId(), roomId, reporter, reported, reason, detail, clock.instant(), message))
    }

    // 보내다 실패하면 다음에 다시 한다. 보내고 적기 전에 멈추면 두 번 갈 수 있다. 빠지는 것보다 낫다
    @Transactional
    override fun deliverNext(): Boolean {
        if (!sendReportPort.enabled) return false
        val report = reportPort.findNextForUpdate() ?: return false
        sendReportPort.send(report)
        reportPort.markMailed(report.id, clock.instant())
        return true
    }

    private fun findMessage(roomId: UUID, seq: Long, reporterId: UUID): Pair<Person, ReportedMessage> {
        val found = readMessagesUseCase.find(roomId, seq, reporterId)?.takeUnless { it.hidden } ?: throw ReportedMessageNotFoundException()
        return with(found.message) {
            Person(senderId, found.senderNickname) to ReportedMessage(seq, text, sentAt, photoId?.let { viewPhotoUseCase.viewPhoto(roomId, seq, reporterId) })
        }
    }
}
