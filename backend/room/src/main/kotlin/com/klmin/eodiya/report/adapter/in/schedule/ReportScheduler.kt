package com.klmin.eodiya.report.adapter.`in`.schedule

import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.report.application.port.`in`.DeliverReportsUseCase
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/** 하나마다 트랜잭션을 따로 끝내, 하나가 실패해도 앞에서 보낸 것은 다시 보내지 않는다. */
@Component
class ReportScheduler(private val deliverReportsUseCase: DeliverReportsUseCase) {

    @Scheduled(fixedDelay = EVERY_MS)
    fun deliver() {
        var delivered = 0
        try {
            while (deliverReportsUseCase.deliverNext()) delivered++
        } catch (e: UnavailableException) {
            log.warn("reports not delivered, will retry: {}", e.reason)
        }
        if (delivered > 0) log.info("reports delivered: count={}", delivered)
    }

    private companion object {
        private val log = LoggerFactory.getLogger(ReportScheduler::class.java)
        const val EVERY_MS = 10_000L
    }
}
