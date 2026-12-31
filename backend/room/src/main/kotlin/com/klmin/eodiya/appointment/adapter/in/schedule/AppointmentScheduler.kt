package com.klmin.eodiya.appointment.adapter.`in`.schedule

import com.klmin.eodiya.appointment.application.port.`in`.FollowAppointmentsUseCase
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/** 약속마다 트랜잭션을 따로 끝내, 하나가 실패해도 앞에서 알린 것은 남는다. */
@Component
class AppointmentScheduler(private val followAppointmentsUseCase: FollowAppointmentsUseCase) {

    @Scheduled(fixedDelay = EVERY_MS)
    fun remind() {
        var reminded = 0
        while (followAppointmentsUseCase.remindNext()) reminded++
        if (reminded > 0) log.info("appointments reminded: count={}", reminded)
    }

    // 알리기가 실패해도 지우기는 멈추지 않게 따로 돈다
    @Scheduled(fixedDelay = EVERY_MS)
    fun forgetOver() = followAppointmentsUseCase.forgetOver()

    private companion object {
        private val log = LoggerFactory.getLogger(AppointmentScheduler::class.java)
        const val EVERY_MS = 30_000L
    }
}

@Configuration(proxyBeanMethods = false)
@EnableScheduling
class AppointmentScheduleConfig
