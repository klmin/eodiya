package com.klmin.eodiya.chat.adapter.`in`.schedule

import com.klmin.eodiya.chat.application.port.`in`.DiscardPhotosUseCase
import com.klmin.eodiya.common.error.UnavailableException
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/** 하나마다 트랜잭션을 따로 끝내, 하나가 실패해도 앞에서 지운 것은 남는다. */
@Component
class PhotoScheduler(private val discardPhotosUseCase: DiscardPhotosUseCase) {

    @Scheduled(fixedDelay = EVERY_MS)
    fun discard() {
        var discarded = 0
        try {
            while (discardPhotosUseCase.discardNext()) discarded++
        } catch (e: UnavailableException) {
            log.warn("photos not discarded, will retry: {}", e.reason)
        }
        if (discarded > 0) log.info("photos discarded: count={}", discarded)
    }

    private companion object {
        private val log = LoggerFactory.getLogger(PhotoScheduler::class.java)
        const val EVERY_MS = 10_000L
    }
}
