package com.klmin.eodiya.report.adapter.`in`.schedule

import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.report.application.port.`in`.DeliverReportsUseCase
import com.klmin.eodiya.report.application.port.`in`.HandleReportsUseCase
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/** 하나마다 트랜잭션을 따로 끝내, 하나가 실패해도 앞에서 보낸 것은 다시 보내지 않는다. */
@Component
class ReportScheduler(private val deliverReportsUseCase: DeliverReportsUseCase, private val handleReportsUseCase: HandleReportsUseCase) {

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

    @Scheduled(fixedDelay = FORGET_EVERY_MS)
    fun forgetOld() {
        val forgotten = handleReportsUseCase.forgetOld()
        if (forgotten > 0) log.info("old reports deleted: count={}", forgotten)
    }

    private companion object {
        private val log = LoggerFactory.getLogger(ReportScheduler::class.java)
        const val EVERY_MS = 10_000L
        const val FORGET_EVERY_MS = 3_600_000L
    }
}
