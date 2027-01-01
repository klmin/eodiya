package com.klmin.eodiya.report.application.port.`in`

interface DeliverReportsUseCase {
    /** 가장 오래된 신고 하나를 운영자에게 메일로 보낸다. 보낼 것이 없으면 false. 보내지 못하면 UnavailableException 이고 다음에 다시 보낸다. */
    fun deliverNext(): Boolean
}
