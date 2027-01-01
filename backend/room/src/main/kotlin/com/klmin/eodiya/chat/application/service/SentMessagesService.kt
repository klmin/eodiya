package com.klmin.eodiya.chat.application.service

import com.klmin.eodiya.chat.application.port.`in`.ListSentMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.ListSentMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SentMessageListResult
import com.klmin.eodiya.chat.application.port.out.ChatMessagePort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class SentMessagesService(private val chatMessagePort: ChatMessagePort) : ListSentMessagesUseCase {

    override fun listSent(query: ListSentMessagesQuery): SentMessageListResult {
        // 한 개 더 읽어서 다음 페이지가 있는지 본다
        val found = chatMessagePort.findSent(query.senderId, query.cursor, query.size + 1)
        val page = found.take(query.size)
        return SentMessageListResult(page, page.lastOrNull()?.id?.takeIf { found.size > query.size })
    }
}
