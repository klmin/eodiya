package com.klmin.eodiya.testing

import java.nio.file.Path
import java.time.Instant
import java.util.UUID
import kotlin.io.path.readText

/** events/ 의 예시에서 id 만 바꾼다. 보내는 쪽과 받는 쪽 테스트가 같이 쓴다. */
object EventExamples {
    private val messageSent = read("message-sent.v1.json")
    private val messageDeleted = read("message-deleted.v1.json")
    private val messagesRead = read("messages-read.v1.json")
    private val reactionsChanged = read("reactions-changed.v1.json")
    private val appointmentSoon = read("appointment-soon.v1.json")
    private val loginEnded = read("login-ended.v1.json")
    private val participantJoined = read("participant-joined.v1.json")
    private val memberSaved = read("member-saved.v1.json")
    private val memberWithdrawn = read("member-withdrawn.v1.json")
    private val participantsLeft = read("participants-left.v1.json")
    private val roomRenamed = read("room-renamed.v1.json")
    private val roomOwnerChanged = read("room-owner-changed.v1.json")
    private val visibilityChanged = read("visibility-changed.v1.json")

    fun messageSent(roomId: UUID, sender: UUID, recipients: List<UUID>, seq: Long = 12, preview: String = "어디야?", mentioned: List<UUID> = emptyList()): String = messageSent
        .replace("019b0000-0000-7000-8000-000000000001", roomId.toString())
        .replace("019b0000-0000-7000-8000-000000000002", sender.toString())
        .replace("\"019b0000-0000-7000-8000-000000000003\"", recipients.joinToString { "\"$it\"" })
        .replace("\"019b0000-0000-7000-8000-000000000004\"", mentioned.joinToString { "\"$it\"" })
        .replace("\"seq\": 12", "\"seq\": $seq")
        .replace("어디야?", preview)

    fun messagesRead(roomId: UUID): String = messagesRead.replace("019b0000-0000-7000-8000-000000000001", roomId.toString())

    fun reactionsChanged(roomId: UUID): String = reactionsChanged.replace("019b0000-0000-7000-8000-000000000001", roomId.toString())

    fun messageDeleted(roomId: UUID, seq: Long = 12): String = messageDeleted
        .replace("019b0000-0000-7000-8000-000000000001", roomId.toString())
        .replace("\"seq\": 12", "\"seq\": $seq")

    fun appointmentSoon(roomId: UUID, startsAt: Instant, recipients: List<UUID>): String = appointmentSoon
        .replace("019b0000-0000-7000-8000-000000000001", roomId.toString())
        .replace("2026-12-31T10:00:00Z", startsAt.toString())
        .replace("\"019b0000-0000-7000-8000-000000000003\"", recipients.joinToString { "\"$it\"" })

    fun loginEnded(memberId: UUID, loginIds: List<String>): String = loginEnded
        .replace("019b0000-0000-7000-8000-000000000003", memberId.toString())
        .replace("\"${"1".padStart(64, '0')}\"", loginIds.joinToString { "\"$it\"" })

    fun participantJoined(roomId: UUID, memberId: UUID): String = participantJoined
        .replace("019b0000-0000-7000-8000-000000000001", roomId.toString())
        .replace("019b0000-0000-7000-8000-000000000003", memberId.toString())

    fun participantsLeft(roomId: UUID, memberId: UUID, joinedAt: Instant): String = participantsLeft
        .replace("019b0000-0000-7000-8000-000000000001", roomId.toString())
        .replace("019b0000-0000-7000-8000-000000000003", memberId.toString())
        .replace("2026-12-30T10:00:00.123456Z", joinedAt.toString())

    fun roomOwnerChanged(roomId: UUID): String = roomOwnerChanged.replace("019b0000-0000-7000-8000-000000000001", roomId.toString())

    fun roomRenamed(roomId: UUID): String = roomRenamed.replace("019b0000-0000-7000-8000-000000000001", roomId.toString())

    fun visibilityChanged(roomId: UUID): String = visibilityChanged.replace("019b0000-0000-7000-8000-000000000001", roomId.toString())

    fun memberSaved(memberId: UUID, nickname: String): String = memberSaved
        .replace("019b0000-0000-7000-8000-000000000003", memberId.toString())
        .replace("친구", nickname)

    fun memberWithdrawn(memberId: UUID): String = memberWithdrawn.replace("019b0000-0000-7000-8000-000000000003", memberId.toString())

    private fun read(name: String) = Path.of("..", "..", "events", name).readText()
}
