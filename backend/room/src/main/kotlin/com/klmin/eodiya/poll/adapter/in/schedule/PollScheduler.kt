package com.klmin.eodiya.poll.adapter.`in`.schedule

import com.klmin.eodiya.poll.application.port.`in`.PollUseCase
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/** 투표마다 트랜잭션을 따로 끝내, 하나가 실패해도 앞에서 마감한 것은 남는다. */
@Component
class PollScheduler(private val pollUseCase: PollUseCase) {

    @Scheduled(fixedDelay = EVERY_MS)
    fun closeDue() {
        var closed = 0
        while (pollUseCase.closeNextDue()) closed++
        if (closed > 0) log.info("polls closed at the deadline: count={}", closed)
    }

    @Scheduled(fixedDelay = FORGET_EVERY_MS)
    fun forgetOver() = pollUseCase.forgetOver()

    private companion object {
        private val log = LoggerFactory.getLogger(PollScheduler::class.java)
        const val EVERY_MS = 10_000L
        const val FORGET_EVERY_MS = 600_000L
    }
}
