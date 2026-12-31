package com.klmin.eodiya.report.application.port.`in`

interface DeliverReportsUseCase {
    /** 가장 오래된 신고 하나를 운영자에게 보내고 지운다. 없으면 false. 보내지 못하면 UnavailableException 이고 신고는 남는다. */
    fun deliverNext(): Boolean
}
