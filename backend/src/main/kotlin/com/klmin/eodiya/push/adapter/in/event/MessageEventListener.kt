package com.klmin.eodiya.push.adapter.`in`.event

import com.klmin.eodiya.chat.domain.MessageSent
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageUseCase
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

@Component
class MessageEventListener(private val notifyMessageUseCase: NotifyMessageUseCase) {

    // 푸시 서비스가 느려도 메시지를 보낸 사람이 기다리지 않는다
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun afterMessage(event: MessageSent) = notifyMessageUseCase.messageSent(event.roomId, event.senderId, event.text)
}
