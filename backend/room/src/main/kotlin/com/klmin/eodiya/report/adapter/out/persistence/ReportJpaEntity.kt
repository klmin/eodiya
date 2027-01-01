package com.klmin.eodiya.report.adapter.out.persistence

import com.klmin.eodiya.report.domain.ReportReason
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "reports")
internal class ReportJpaEntity(
    id: UUID,
    roomId: UUID,
    reporterId: UUID,
    reporterNickname: String,
    reportedId: UUID,
    reportedNickname: String,
    reason: ReportReason,
    detail: String,
    reportedAt: Instant,
    messageSeq: Long?,
    messageText: String?,
    messageSentAt: Instant?,
    photo: ByteArray?,
) {

    @Id
    var id: UUID = id
        protected set

    @Column(name = "room_id", nullable = false)
    var roomId: UUID = roomId
        protected set

    @Column(name = "reporter_id", nullable = false)
    var reporterId: UUID = reporterId
        protected set

    @Column(name = "reporter_nickname", nullable = false, length = 20)
    var reporterNickname: String = reporterNickname
        protected set

    @Column(name = "reported_id", nullable = false)
    var reportedId: UUID = reportedId
        protected set

    @Column(name = "reported_nickname", nullable = false, length = 20)
    var reportedNickname: String = reportedNickname
        protected set

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 20)
    var reason: ReportReason = reason
        protected set

    @Column(name = "detail", nullable = false, length = 500)
    var detail: String = detail
        protected set

    @Column(name = "reported_at", nullable = false)
    var reportedAt: Instant = reportedAt
        protected set

    @Column(name = "message_seq")
    var messageSeq: Long? = messageSeq
        protected set

    @Column(name = "message_text", length = 1000)
    var messageText: String? = messageText
        protected set

    @Column(name = "message_sent_at")
    var messageSentAt: Instant? = messageSentAt
        protected set

    @Column(name = "photo")
    var photo: ByteArray? = photo
        protected set

    @Column(name = "mailed_at")
    var mailedAt: Instant? = null
        protected set
}
