package com.klmin.eodiya.location.application.port.`in`

import com.klmin.eodiya.location.domain.SharingPeriod
import java.util.UUID

/** timeZone 은 "오늘까지"의 자정을 정하는 데 쓴다. 예) Asia/Seoul */
data class StartSharingCommand(val roomId: UUID, val memberId: UUID, val period: SharingPeriod, val timeZone: String)
