package com.klmin.eodiya.chat.application.port.`in`

import java.util.UUID

interface SendPhotoUseCase {
    /** 사진을 메시지로 보낸다. 찍은 곳 같은 딸린 정보는 지운다. requestId 는 메시지를 보낼 때와 같다. */
    fun sendPhoto(command: SendPhotoCommand): MessageResult
}

class SendPhotoCommand(val roomId: UUID, val senderId: UUID, val file: ByteArray, val requestId: UUID? = null) {
    override fun toString() = "SendPhotoCommand(roomId=$roomId, senderId=$senderId)"
}

interface ViewPhotoUseCase {
    /** 메시지를 볼 수 있는 사람만 본다. 차단한 사람의 것이거나 지운 것이면 MessageNotFoundException. */
    fun viewPhoto(roomId: UUID, seq: Long, viewerId: UUID): ByteArray
}

interface DiscardPhotosUseCase {
    /** 방이 없어진다. 메시지가 지워지기 전에 부른다. */
    fun roomClosing(roomId: UUID)

    /** 지울 사진 하나를 저장소에서 지운다. 없으면 false. */
    fun discardNext(): Boolean
}
