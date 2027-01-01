package com.klmin.eodiya.chat.application.port.out

import com.klmin.eodiya.chat.domain.DailyChat
import java.time.LocalDate
import java.time.ZoneId

interface ChatStatsPort {
    /** from 부터의 날마다 센다. 대화가 없던 날은 빠진다. */
    fun countDaily(from: LocalDate, zone: ZoneId): List<DailyChat>
}
