package com.klmin.eodiya.chat.application.service

import com.klmin.eodiya.chat.application.port.`in`.CountChatUseCase
import com.klmin.eodiya.chat.application.port.out.ChatStatsPort
import com.klmin.eodiya.chat.domain.DailyChat
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.ZoneId

@Service
@Transactional(readOnly = true)
class ChatStatsService(private val chatStatsPort: ChatStatsPort, private val clock: Clock) : CountChatUseCase {

    override fun countDaily(days: Int): List<DailyChat> {
        val today = clock.instant().atZone(SEOUL).toLocalDate()
        val counted = chatStatsPort.countDaily(today.minusDays(days - 1L), SEOUL).associateBy { it.date }
        return List(days) { today.minusDays(it.toLong()) }.map { counted[it] ?: DailyChat(it, 0, 0, 0) }
    }

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
