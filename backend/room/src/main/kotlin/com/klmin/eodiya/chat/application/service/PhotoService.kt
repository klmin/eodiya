package com.klmin.eodiya.chat.application.service

import com.klmin.eodiya.chat.application.MessageNotFoundException
import com.klmin.eodiya.chat.application.port.`in`.DiscardPhotosUseCase
import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.MessageResult
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendPhotoCommand
import com.klmin.eodiya.chat.application.port.`in`.SendPhotoUseCase
import com.klmin.eodiya.chat.application.port.`in`.ViewPhotoUseCase
import com.klmin.eodiya.chat.application.port.out.PhotoStorePort
import com.klmin.eodiya.chat.application.port.out.PhotoTrashPort
import com.klmin.eodiya.chat.domain.ChatMessage
import com.klmin.eodiya.chat.domain.Photo
import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.room.application.port.`in`.MessageSequenceUseCase
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.util.UUID

/** 사진을 올리고 받는 동안 데이터베이스 연결이나 방을 잡고 있지 않게, 트랜잭션은 필요한 곳에만 짧게 둔다. */
@Service
class PhotoService(
    private val messageSequenceUseCase: MessageSequenceUseCase,
    private val sendMessageUseCase: SendMessageUseCase,
    private val readMessagesUseCase: ReadMessagesUseCase,
    private val photoStorePort: PhotoStorePort,
    private val photoTrashPort: PhotoTrashPort,
    private val clock: Clock,
) : SendPhotoUseCase,
    ViewPhotoUseCase,
    DiscardPhotosUseCase {

    override fun sendPhoto(command: SendPhotoCommand): MessageResult = with(command) {
        // 참여자가 아니면 올리기 전에 거절한다. 보낼 때 다시 확인한다
        messageSequenceUseCase.getRange(roomId, senderId)
        if (!photoStorePort.enabled) throw UnavailableException("지금은 사진을 보낼 수 없습니다.", "photo bucket is not set")
        val photo = Photo.clean(file)
        val photoId = UUID.randomUUID()
        photoTrashPort.put(photoId, clock.instant() + UPLOAD_TIME)
        photoStorePort.save(photoId, photo)
        // 이미 보낸 것이면 방금 올린 사진은 쓰이지 않고 지울 목록에 남아 지워진다
        sendMessageUseCase.send(SendMessageCommand(roomId, senderId, ChatMessage.PHOTO_TEXT, photoId, requestId = requestId))
    }

    // 대화에서 읽는 것과 같은 규칙과 스냅샷을 쓴다. 따로 확인하면 그 사이에 나간 사람이 볼 수 있다
    override fun viewPhoto(roomId: UUID, seq: Long, viewerId: UUID): ByteArray {
        // 번호는 1부터다
        if (seq <= 0) throw MessageNotFoundException()
        val seen = readMessagesUseCase.list(ListMessagesQuery(roomId, viewerId, MessageCursor.After(seq - 1), size = 1)).messages.singleOrNull()
        val photoId = seen?.takeIf { it.message.seq == seq && !it.blocked }?.message?.photoId
        return photoId?.let(photoStorePort::load) ?: throw MessageNotFoundException()
    }

    @Transactional
    override fun roomClosing(roomId: UUID) = photoTrashPort.putAllOf(roomId, clock.instant())

    // 지우다 실패하면 목록에 남아 다음에 다시 한다
    @Transactional
    override fun discardNext(): Boolean {
        if (!photoStorePort.enabled) return false
        val photoId = photoTrashPort.findNextForUpdate(clock.instant()) ?: return false
        photoStorePort.delete(photoId)
        photoTrashPort.remove(photoId)
        return true
    }

    private companion object {
        /** 올리고 메시지를 저장하기까지 넉넉한 시간. 지나면 버려진 것으로 본다. */
        val UPLOAD_TIME: Duration = Duration.ofMinutes(10)
    }
}
